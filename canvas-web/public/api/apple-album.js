const { guard } = require("./_guard");

// Album counterpart of apple-artist.js. iTunes search finds the album for the
// pasted artist and album name, the lookup endpoint gives its track list, and
// the album's music.apple.com page is read (best effort) for Apple's own colour.
// The web preview is drawn from this the way the app draws AlbumHero.
const UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Safari/537.36";
const COVER_PX = 1000;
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

async function getText(url) {
  const r = await fetch(url, { headers: { "User-Agent": UA }, signal: AbortSignal.timeout(8000) });
  if (!r.ok) return null;
  return r.text();
}

function coverUrl(url) {
  const s = String(url || "");
  const re = /\d+x\d+bb\.(jpg|png)$/;
  return re.test(s) ? s.replace(re, COVER_PX + "x" + COVER_PX + "bb.jpg") : "";
}

// Apple's colours are six hex digits with no prefix.
function hex(s) {
  return /^[0-9a-fA-F]{6}$/.test(String(s || "")) ? "#" + String(s).toLowerCase() : null;
}

function findColours(node) {
  if (Array.isArray(node)) {
    for (const v of node) {
      const f = findColours(v);
      if (f) return f;
    }
  } else if (node && typeof node === "object") {
    const d = node.artwork && node.artwork.dictionary;
    if (d && hex(d.bgColor)) return { bg: hex(d.bgColor), key: hex(d.textColor1) };
    for (const k of Object.keys(node)) {
      const f = findColours(node[k]);
      if (f) return f;
    }
  }
  return null;
}

// Motion cover, read the way the app does (AppleMusicCanvas.motionUrls): the
// square clip first, then the raw one, then the tall one.
const MOTION_KEYS = ["motionDetailSquare", "motionSquareVideo1x1", "motionDetailRaw", "motionDetailTall", "motionTallVideo3x4"];

function findMotion(node) {
  if (Array.isArray(node)) {
    for (const v of node) {
      const f = findMotion(v);
      if (f) return f;
    }
  } else if (node && typeof node === "object") {
    if (MOTION_KEYS.some((k) => node[k] && typeof node[k] === "object")) return node;
    for (const k of Object.keys(node)) {
      const f = findMotion(node[k]);
      if (f) return f;
    }
  }
  return null;
}

function motionLink(video, key) {
  const asset = video && video[key];
  if (!asset || typeof asset !== "object") return null;
  const u = asset.video || asset.videoUrl || asset.hlsUrl || asset.url;
  return typeof u === "string" && u.startsWith("http") ? u : null;
}

function motionUrl(video) {
  for (const key of ["motionDetailSquare", "motionSquareVideo1x1", "motionDetailRaw", "motionDetailTall", "motionTallVideo3x4"]) {
    const u = motionLink(video, key);
    if (u) return u;
  }
  return null;
}

// The album page's own data (no token needed): Apple's colours and, when the
// album has one, its motion cover.
async function pageOf(link) {
  try {
    const page = String(link || "").split("?")[0];
    if (!/^https:\/\/music\.apple\.com\//.test(page)) return null;
    const html = await getText(page);
    if (!html) return null;
    const marker = html.indexOf('id="serialized-server-data"');
    if (marker < 0) return null;
    const start = html.indexOf(">", marker) + 1;
    const end = html.indexOf("</script>", start);
    if (start <= 0 || end < 0) return null;
    const data = JSON.parse(html.slice(start, end));
    const motion = findMotion(data);
    return { colours: findColours(data), videoUrl: motion ? motionUrl(motion) : null };
  } catch (error) {
    return null;
  }
}

// Fallback like the app's searchAlbumCatalog: the catalogue API lists the clip
// as editorialVideo. Its bearer token is the one the Apple Music web player
// ships in its JS bundle, picked by issuer and kept until shortly before expiry.
const AMP = "https://amp-api.music.apple.com/v1/catalog/us";
const WEB_PLAYER = "https://music.apple.com/us/browse";
const TOKEN_RETRY_MS = 30 * 60 * 1000;
const rejected = new Set();
let token = null;
let tokenExp = 0;
let tokenRetry = 0;

function jwtPart(jwt, i) {
  try {
    return Buffer.from(String(jwt).split(".")[i], "base64url").toString("utf8");
  } catch (error) {
    return "";
  }
}

function jwtExpiry(jwt) {
  const m = /"exp"\s*:\s*(\d+)/.exec(jwtPart(jwt, 1));
  return m ? Number(m[1]) * 1000 : null;
}

async function bearer() {
  const now = Date.now();
  if (token && now < tokenExp - 60000) return token;
  if (now < tokenRetry) return null;
  try {
    const html = await getText(WEB_PLAYER);
    const scripts = [...new Set((html || "").match(/\/assets\/index(?:-legacy)?[~-][A-Za-z0-9_-]+\.js/g) || [])];
    for (const path of scripts) {
      const js = await getText("https://music.apple.com" + path);
      if (!js) continue;
      const found = [...new Set(js.match(/ey[A-Za-z0-9_-]+\.ey[A-Za-z0-9_-]+\.[A-Za-z0-9_-]+/g) || [])]
        .filter((j) => !rejected.has(j))
        .map((j) => ({ j, exp: jwtExpiry(j) }))
        .filter((c) => c.exp && c.exp > now);
      if (!found.length) continue;
      const pick = found.find((c) => jwtPart(c.j, 0).includes("WebPlayKid") || jwtPart(c.j, 1).includes("AMPWebPlay")) || found[0];
      token = pick.j;
      tokenExp = pick.exp;
      return token;
    }
  } catch (error) {
    // falls through to the back-off below
  }
  tokenRetry = now + TOKEN_RETRY_MS;
  return null;
}

async function catalogMotion(id) {
  const work = (async () => {
    try {
      const t = await bearer();
      if (!t) return null;
      const r = await fetch(AMP + "/albums/" + id + "?extend=editorialVideo", {
        headers: { Authorization: "Bearer " + t, Origin: "https://music.apple.com", Referer: "https://music.apple.com/", "User-Agent": UA },
        signal: AbortSignal.timeout(8000)
      });
      if (r.status === 401) {
        rejected.add(t);
        token = null;
        tokenExp = 0;
        return null;
      }
      if (!r.ok) return null;
      const body = await r.json();
      const first = body && body.data && body.data[0];
      return motionUrl(first && first.attributes && first.attributes.editorialVideo);
    } catch (error) {
      return null;
    }
  })();
  const cap = new Promise((resolve) => setTimeout(() => resolve(null), 6000));
  return Promise.race([work, cap]);
}

async function tracksOf(id) {
  try {
    const text = await getText("https://itunes.apple.com/lookup?id=" + id + "&entity=song&limit=200");
    if (!text) return [];
    return (JSON.parse(text).results || [])
      .filter((r) => r.wrapperType === "track" && r.trackName)
      .sort((a, b) => (a.discNumber || 1) - (b.discNumber || 1) || (a.trackNumber || 0) - (b.trackNumber || 0))
      .slice(0, 8)
      .map((r) => ({ name: String(r.trackName), explicit: r.trackExplicitness === "explicit" }));
  } catch (error) {
    return [];
  }
}

async function lookup(artist, album, wantId) {
  const ak = matchKey(artist);
  const bk = matchKey(album);
  const text = await getText(
    "https://itunes.apple.com/search?term=" + encodeURIComponent(artist + " " + album) + "&entity=album&limit=15"
  );
  if (!text) throw new Error("search_failed");
  const results = JSON.parse(text).results || [];
  const ranked = [];
  for (const r of results) {
    if (r.wrapperType !== "collection" || !(Number(r.collectionId) > 0)) continue;
    const rk = matchKey(r.artistName);
    const nk = matchKey(r.collectionName);
    if (!ak || !bk || !rk || !(rk.includes(ak) || ak.includes(rk))) continue;
    let rank = -1;
    if (nk === bk) rank = 0;
    else if (Math.min(nk.length, bk.length) >= 4 && (nk.startsWith(bk) || bk.startsWith(nk))) rank = 1;
    if (rank >= 0) ranked.push({ rank, r });
  }
  ranked.sort((a, b) => a.rank - b.rank);
  const candidates = ranked.slice(0, 5).map(({ r }) => ({
    id: Number(r.collectionId),
    name: r.collectionName,
    artist: r.artistName,
    genre: r.primaryGenreName || "",
    year: String(r.releaseDate || "").slice(0, 4),
    cover: coverUrl(r.artworkUrl100),
    link: r.collectionViewUrl || ""
  }));
  if (!candidates.length) return { candidates: [], idx: -1, art: null };

  const idx = wantId ? Math.max(0, candidates.findIndex((c) => c.id === wantId)) : 0;
  const pick = candidates[idx];
  if (!pick.cover) return { candidates, idx, art: null };
  const [tracks, page] = await Promise.all([tracksOf(pick.id), pageOf(pick.link)]);
  const colours = page && page.colours;
  const videoUrl = (page && page.videoUrl) || (await catalogMotion(pick.id));
  return {
    candidates,
    idx,
    art: {
      cover: pick.cover,
      bg: colours ? colours.bg : null,
      key: colours ? colours.key : null,
      tracks,
      videoUrl: videoUrl || null
    }
  };
}

module.exports = async (req, res) => {
  res.setHeader("Cache-Control", "no-store");
  if (!(await guard(req, res, "apple-album", 30, 60 * 1000))) return;
  if (req.method !== "GET") {
    res.status(405).json({ error: "method_not_allowed" });
    return;
  }
  const artist = String((req.query && req.query.artist) || "").trim().slice(0, 120);
  const album = String((req.query && req.query.album) || "").trim().slice(0, 160);
  const wantId = Number((req.query && req.query.id) || 0) || 0;
  if (!artist || !album) {
    res.status(400).json({ error: "name_required" });
    return;
  }
  const id = matchKey(artist) + "|" + matchKey(album) + "|" + wantId;
  const hit = cache.get(id);
  if (hit && Date.now() - hit.at < TTL) {
    res.status(200).json({ ok: true, ...hit.data });
    return;
  }
  try {
    const data = await lookup(artist, album, wantId);
    const out = {
      idx: data.idx,
      candidates: data.candidates.map((c) => ({
        id: c.id, name: c.name, artist: c.artist, genre: c.genre, year: c.year
      })),
      art: data.art
    };
    cache.set(id, { at: Date.now(), data: out });
    if (cache.size > 300) cache.delete(cache.keys().next().value);
    res.status(200).json({ ok: true, ...out });
  } catch (error) {
    res.status(502).json({ error: "lookup_failed" });
  }
};