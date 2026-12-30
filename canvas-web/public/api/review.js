const crypto = require("crypto");
const { guard } = require("./_guard");
const { googleToken, readSession, isAdminUid, signForOwner, setMaintenance } = require("./_maintenance");
const { reviewItem, notifyReviewed } = require("./_review");

async function weeklyRecap() {
  const headers = { Authorization: "Bearer " + (await googleToken()), "Content-Type": "application/json" };
  const since = new Date(Date.now() - 7 * 24 * 60 * 60 * 1000).toISOString();
  const load = async (coll) => {
    const res = await fetch(FS + ":runQuery", {
      method: "POST",
      headers,
      body: JSON.stringify({
        structuredQuery: {
          from: [{ collectionId: coll }],
          where: { fieldFilter: { field: { fieldPath: "createdAt" }, op: "GREATER_THAN_OR_EQUAL", value: { timestampValue: since } } },
          limit: 1000
        }
      }),
      signal: AbortSignal.timeout(8000)
    });
    if (!res.ok) throw new Error("firestore query " + res.status);
    return (await res.json())
      .map((row) => row.document && row.document.fields)
      .filter((f) => f && f.status && f.status.stringValue === "approved");
  };
  const [canvases, artworks] = await Promise.all([load("canvases"), load("artworks")]);
  const text = (f, key) => (f[key] && f[key].stringValue) || "";
  const likes = (f) => Number((f.likes && f.likes.integerValue) || 0);
  const users = new Map();
  for (const f of canvases.concat(artworks)) {
    const uid = text(f, "uid");
    const user = users.get(uid) || { uid, name: text(f, "uname"), count: 0 };
    user.count += 1;
    users.set(uid, user);
  }
  const best = canvases.filter((f) => likes(f) > 0).sort((a, b) => likes(b) - likes(a))[0];
  return {
    canvases: canvases.length,
    artworks: artworks.length,
    top: [...users.values()].sort((a, b) => b.count - a.count).slice(0, 3),
    topLogos: [...artworks.reduce((map, f) => {
      const uid = text(f, "uid");
      const user = map.get(uid) || { uid, name: text(f, "uname"), count: 0 };
      user.count += 1;
      return map.set(uid, user);
    }, new Map()).values()].sort((a, b) => b.count - a.count).slice(0, 3),
    best: best ? { song: text(best, "song"), artist: text(best, "artist"), uid: text(best, "uid"), uname: text(best, "uname"), likes: likes(best) } : null
  };
}

async function botReview(req, res) {
  const want = Buffer.from(String(process.env.SHEXII_NOTIFY_SECRET || ""));
  const got = Buffer.from(String(req.headers["x-notify-secret"] || ""));
  if (!want.length || got.length !== want.length || !crypto.timingSafeEqual(got, want)) {
    res.status(403).json({ error: "forbidden" });
    return;
  }
  const body = req.body && typeof req.body === "object" ? req.body : {};
  if (body.action === "recap") {
    try {
      res.status(200).json(await weeklyRecap());
    } catch (error) {
      console.error("weekly recap", error);
      res.status(502).json({ error: "server_error" });
    }
    return;
  }
  if (body.action === "maintenance") {
    if (typeof body.on !== "boolean") {
      res.status(400).json({ error: "bad_state" });
      return;
    }
    try {
      const state = await setMaintenance(body.on, String(body.message || ""), "Zee via Xii");
      res.status(200).json({ ok: true, maintenance: state.on, bucketOk: state.bucketOk });
    } catch (error) {
      console.error("bot maintenance", error);
      res.status(502).json({ error: "server_error" });
    }
    return;
  }
  if (body.action === "bonus") {
    const uid = String(body.uid || "");
    const amount = Number(body.amount);
    if (!/^\d{1,20}$/.test(uid) || !Number.isInteger(amount) || amount < 1 || amount > 20) {
      res.status(400).json({ error: "bad_bonus" });
      return;
    }
    try {
      const commit = await fetch(FS + ":commit", {
        method: "POST",
        headers: { Authorization: "Bearer " + (await googleToken()), "Content-Type": "application/json" },
        body: JSON.stringify({
          writes: [{
            transform: {
              document: "projects/" + PROJECT_ID + "/databases/(default)/documents/bonusUploads/" + uid,
              fieldTransforms: [{ fieldPath: body.kind === "canvas" ? "canvasCredits" : "credits", increment: { integerValue: String(amount) } }]
            }
          }]
        }),
        signal: AbortSignal.timeout(8000)
      });
      if (!commit.ok) throw new Error("firestore bonus " + commit.status);
      const done = await commit.json();
      res.status(200).json({ ok: true, balance: Number(done.writeResults[0].transformResults[0].integerValue) });
    } catch (error) {
      console.error("bot bonus", error);
      res.status(502).json({ error: "server_error" });
    }
    return;
  }
  const id = String(body.id || "");
  const coll = body.coll === "artworks" ? "artworks" : "canvases";
  const approve = body.approve === true;
  if (!/^[A-Za-z0-9]{10,40}$/.test(id)) {
    res.status(400).json({ error: "bad_id" });
    return;
  }
  try {
    const result = await reviewItem(coll, id, approve, "Zee via Xii");
    if (result.error) {
      res.status(result.error === "not_found" ? 404 : 409).json(result);
      return;
    }
    await notifyReviewed(id, coll, result.fields, approve, String(body.reason || "").slice(0, 200));
    res.status(200).json({ ok: true });
  } catch (error) {
    console.error("bot review", error);
    res.status(502).json({ error: "server_error" });
  }
}

const PROJECT_ID = "zenith-canvas-17133";
const FS = "https://firestore.googleapis.com/v1/projects/" + PROJECT_ID + "/databases/(default)/documents";

// The link in the Telegram notification is signed, so only that link opens a pending artwork.
function signed(id, sig) {
  const want = Buffer.from(crypto.createHmac("sha256", process.env.SESSION_SECRET).update("review:" + id).digest("base64url"));
  const got = Buffer.from(sig);
  return got.length === want.length && crypto.timingSafeEqual(got, want);
}

module.exports = async (req, res) => {
  res.setHeader("Cache-Control", "no-store");
  if (!(await guard(req, res, "review", 30, 60 * 1000))) return;
  if (req.method === "POST") {
    await botReview(req, res);
    return;
  }
  if (req.method !== "GET") {
    res.status(405).json({ error: "method_not_allowed" });
    return;
  }
  if (!process.env.SESSION_SECRET || !process.env.FIREBASE_SERVICE_ACCOUNT) {
    res.status(500).json({ error: "not_configured" });
    return;
  }
  const id = String((req.query && req.query.id) || "");
  if (!/^[A-Za-z0-9_-]{1,128}$/.test(id) || !signed(id, String((req.query && req.query.sig) || ""))) {
    res.status(403).json({ error: "bad_link" });
    return;
  }
  const session = readSession(req);
  if (!session || !(await isAdminUid(session.uid))) {
    res.status(403).json({ error: "admin_only" });
    return;
  }
  try {
    const token = await googleToken();
    const found = await fetch(FS + "/artworks/" + id, {
      headers: { Authorization: "Bearer " + token },
      signal: AbortSignal.timeout(8000)
    });
    if (found.status === 404) {
      res.status(404).json({ error: "not_found" });
      return;
    }
    if (!found.ok) throw new Error("firestore get " + found.status);
    const f = (await found.json()).fields || {};
    const text = (key) => (f[key] && f[key].stringValue) || "";
    const media = { url: text("url") };
    await signForOwner(session.uid, [media]);
    res.status(200).json({
      kind: text("kind"),
      style: text("style"),
      artist: text("artist"),
      album: text("album"),
      url: media.url,
      format: text("format"),
      accent: text("accent"),
      pageColor: text("pageColor"),
      appleId: Number((f.appleId && f.appleId.integerValue) || 0),
      cover: text("cover"),
      albumColors: text("albumColors"),
      status: text("status"),
      width: Number((f.width && f.width.integerValue) || 0),
      height: Number((f.height && f.height.integerValue) || 0)
    });
  } catch (error) {
    res.status(502).json({ error: "lookup_failed" });
  }
};