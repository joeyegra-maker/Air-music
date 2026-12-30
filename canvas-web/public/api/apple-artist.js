const { guard } = require("./_guard");

// The same lookup the app makes for an artist's Apple Music header (see
// AppleArtistArtRepository): iTunes search for the artist id, then the artist's
// music.apple.com page, whose embedded JSON carries the hero photo, the title
// logo and Apple's own colours. The web preview is drawn from this.
const UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Safari/537.36";
const HERO_W = 1200;
const LOGO_W = 1000;
const TTL = 6 * 60 * 60 * 1000;
const cache = new Map();

// Case, accents and punctuation do not make two names different; "$" reads as "s".
function matchKey(name) {
  return String(name || "")
    .toLowerCase()
    .replace(/\$/g, "s")
    .normalize("NFD")
    .replace(/[^\p{L}\p{N}]/gu, "");
}

async function get(url) {
  const r = await fetch(url, { headers: { "User-Agent": UA }, signal: AbortSignal.timeout(8000) });
  if (!r.ok) return null;
  return r.text();
}

function findHeader(node) {
  if (Array.isArray(node)) {
    for (const v of node) {
      const f = findHeader(v);
      if (f) return f;
    }
  } else if (node && typeof node === "object") {
    if ("artistLogo" in node) return node;
    for (const k of Object.keys(node)) {
      const f = findHeader(node[k]);
      if (f) return f;
    }
  }
  return null;
}

function fill(url, w, h, format) {
  if (!url || !String(url).includes("{w}")) return null;
  return String(url)
    .replace(/\{w\}/g, String(w))
    .replace(/\{h\}/g, String(h))
    .replace(/\{c\}/g, "bb")
    .replace(/\{f\}/g, format);
}

// Apple's colours are six hex digits with no prefix.
function hex(s) {
  return /^[0-9a-fA-F]{6}$/.test(String(s || "")) ? "#" + String(s).toLowerCase() : null;
}

function parse(html) {
  const marker = html.indexOf('id="serialized-server-data"');
  if (marker < 0) return null;
  const start = html.indexOf(">", marker) + 1;
  const end = html.indexOf("</script>", start);
  if (start <= 0 || end < 0) return null;
  let data;
  try {
    data = JSON.parse(html.slice(start, end));
  } catch (error) {
    return null;
  }
  const header = findHeader(data);
  if (!header) return null;

  const logo = header.artistLogo && header.artistLogo.dictionary;
  const heroNode = header.artwork || header.colorBackdropArtwork;
  const hero = heroNode && heroNode.dictionary;
  if (!hero || !(hero.width > 0) || !(hero.height > 0)) return null;

  // Like the app: when the artist has a looping clip, its preview frame is the
  // picture on screen and carries its own colours.
  const clip = header.videoArtwork && header.videoArtwork.dictionary && header.videoArtwork.dictionary.motionArtistSquare1x1;
  const video = clip && typeof clip.video === "string" && clip.video.startsWith("http") ? clip.video : null;
  const frame = video && clip.previewFrame ? clip.previewFrame : null;
  const still = frame && frame.url && frame.width > 0 && frame.height > 0 ? frame : hero;
  const colours = frame || hero;

  const heroUrl = fill(still.url, HERO_W, Math.round((HERO_W * still.height) / still.width), "jpg");
  if (!heroUrl) return null;
  const logoUrl = logo && logo.width > 0 && logo.height > 0
    ? fill(logo.url, LOGO_W, Math.round((LOGO_W * logo.height) / logo.width), "png")
    : null;
  const bg = hex(colours.bgColor) || hex(hero.bgColor);
  if (!bg) return null;
  return {
    hero: heroUrl,
    logo: logoUrl,
    aspect: logoUrl ? logo.width / logo.height : 1,
    video: !!video,
    videoUrl: video,
    bg,
    accent: hex(colours.textColor1) || bg,
    key: hex(header.keyColor)
  };
}

async function artOf(candidate) {
  const link = candidate.link ? String(candidate.link).split("?")[0] : "";
  const page = link || "https://music.apple.com/us/artist/" + candidate.id;
  const html = await get(page);
  return html ? parse(html) : null;
}

async function lookup(name, wantId) {
  const key = matchKey(name);
  const search = await get(
    "https://itunes.apple.com/search?term=" + encodeURIComponent(name) + "&entity=musicArtist&limit=5"
  );
  if (!search) throw new Error("search_failed");
  const results = (JSON.parse(search).results || []);
  const candidates = results
    .filter((r) => matchKey(r.artistName) === key && Number(r.artistId) > 0)
    .map((r) => ({ id: Number(r.artistId), name: r.artistName, genre: r.primaryGenreName || "", link: r.artistLinkUrl || "" }));
  if (!candidates.length) return { candidates: [], idx: -1, art: null };

  // A name is not an identity: with no id asked for, the first candidate that
  // has art is taken, and the page offers the others.
  const order = wantId
    ? [candidates.findIndex((c) => c.id === wantId)].filter((i) => i >= 0)
    : candidates.map((c, i) => i);
  for (const i of order) {
    const art = await artOf(candidates[i]);
    if (art) return { candidates, idx: i, art };
  }
  return { candidates, idx: order.length ? order[0] : 0, art: null };
}

module.exports = async (req, res) => {
  res.setHeader("Cache-Control", "no-store");
  if (!(await guard(req, res, "apple-artist", 30, 60 * 1000))) return;
  if (req.method !== "GET") {
    res.status(405).json({ error: "method_not_allowed" });
    return;
  }
  const name = String((req.query && req.query.name) || "").trim().slice(0, 120);
  const wantId = Number((req.query && req.query.id) || 0) || 0;
  if (!name) {
    res.status(400).json({ error: "name_required" });
    return;
  }
  const id = matchKey(name) + "|" + wantId;
  const hit = cache.get(id);
  if (hit && Date.now() - hit.at < TTL) {
    res.status(200).json({ ok: true, ...hit.data });
    return;
  }
  try {
    const data = await lookup(name, wantId);
    const out = {
      idx: data.idx,
      candidates: data.candidates.map((c) => ({ id: c.id, name: c.name, genre: c.genre })),
      art: data.art
    };
    cache.set(id, { at: Date.now(), data: out });
    if (cache.size > 300) cache.delete(cache.keys().next().value);
    res.status(200).json({ ok: true, ...out });
  } catch (error) {
    res.status(502).json({ error: "lookup_failed" });
  }
};