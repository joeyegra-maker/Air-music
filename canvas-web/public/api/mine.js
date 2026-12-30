const crypto = require("crypto");
const { guard } = require("./_guard");
const { isMaintenance, isTestUser, googleToken, readSession, signForOwner, isOwnerUid, signUrl, makeAppToken, readAppToken } = require("./_maintenance");

const PROJECT_ID = "zenith-canvas-17133";
const FS = "https://firestore.googleapis.com/v1/projects/" + PROJECT_ID + "/databases/(default)/documents";
const SUPABASE_URL = "https://ljckgisqhlypvszlckvf.supabase.co";
async function isAdmin(userId) {
  if (!process.env.TELEGRAM_BOT_TOKEN || !process.env.TELEGRAM_CHAT_ID) return false;
  const url = "https://api.telegram.org/bot" + process.env.TELEGRAM_BOT_TOKEN + "/getChatMember?chat_id=" +
    encodeURIComponent(process.env.TELEGRAM_CHAT_ID) + "&user_id=" + encodeURIComponent(userId);
  const res = await fetch(url, { signal: AbortSignal.timeout(8000) });
  const json = await res.json();
  if (!json.ok) return false;
  const status = json.result.status;
  if (status !== "creator" && status !== "administrator") return false;
  return !(await isTestUser(userId));
}

function str(field) {
  return field && field.stringValue !== undefined ? field.stringValue : "";
}

function fold(text) {
  return String(text || "").normalize("NFD").replace(/[\u0300-\u036f]/g, "").toLowerCase()
    .replace(/[^\p{L}\p{N}]/gu, "");
}

const CANVAS_DAILY_LIMIT = 3;
const ART_DAILY_LIMIT = 5;
function dayKey(offsetDays) {
  return new Date(Date.now() + 7 * 60 * 60 * 1000 + (offsetDays || 0) * 24 * 60 * 60 * 1000).toISOString().slice(0, 10);
}

async function countUploads(token, uid) {
  const r = await fetch(FS + ":runQuery", {
    method: "POST",
    headers: { Authorization: "Bearer " + token, "Content-Type": "application/json" },
    body: JSON.stringify({
      structuredQuery: {
        from: [{ collectionId: "uploadLog" }],
        where: { fieldFilter: { field: { fieldPath: "uid" }, op: "EQUAL", value: { stringValue: uid } } },
        limit: 200
      }
    }),
    signal: AbortSignal.timeout(8000)
  });
  if (!r.ok) throw new Error("firestore query " + r.status);
  const since = Date.now() - 24 * 60 * 60 * 1000;
  const out = { canvas: 0, art: 0 };
  for (const row of await r.json()) {
    const f = row.document && row.document.fields;
    if (!f) continue;
    const at = f.at && f.at.timestampValue ? Date.parse(f.at.timestampValue) : 0;
    if (at < since) continue;
    if (f.paid && f.paid.booleanValue) continue;
    if (str(f.type) === "art") out.art += 1;
    else out.canvas += 1;
  }
  return out;
}

async function bonusOf(token, uid) {
  const r = await fetch(FS + "/bonusUploads/" + uid, {
    headers: { Authorization: "Bearer " + token },
    signal: AbortSignal.timeout(8000)
  });
  const empty = { credits: 0, canvasCredits: 0, streak: 0, best: 0, wins: 0 };
  if (!r.ok) return empty;
  const f = (await r.json()).fields || {};
  const num = (field) => (field && field.integerValue ? Math.max(0, parseInt(field.integerValue, 10) || 0) : 0);
  const lastDay = f.lastDay && f.lastDay.stringValue ? f.lastDay.stringValue : "";
  const alive = lastDay === dayKey(0) || lastDay === dayKey(-1);
  return { credits: num(f.credits), canvasCredits: num(f.canvasCredits), streak: alive ? num(f.streak) : 0, best: num(f.bestStreak), wins: num(f.wins) };
}

const findCache = new Map();

async function loadAll(token, coll) {
  const hit = findCache.get(coll);
  if (hit && Date.now() - hit.at < 10 * 60 * 1000) return hit.rows;
  const rows = [];
  let last = "";
  for (let page = 0; page < 10; page++) {
    const query = { from: [{ collectionId: coll }], orderBy: [{ field: { fieldPath: "__name__" } }], limit: 1000 };
    if (last) query.startAt = { values: [{ referenceValue: last }], before: false };
    const r = await fetch(FS + ":runQuery", {
      method: "POST",
      headers: { Authorization: "Bearer " + token, "Content-Type": "application/json" },
      body: JSON.stringify({ structuredQuery: query }),
      signal: AbortSignal.timeout(8000)
    });
    if (!r.ok) throw new Error("firestore query " + r.status);
    const found = (await r.json()).filter((row) => row.document);
    for (const row of found) {
      rows.push({ id: row.document.name.split("/").pop(), f: row.document.fields || {} });
    }
    if (found.length < 1000) break;
    last = found[found.length - 1].document.name;
  }
  findCache.set(coll, { at: Date.now(), rows });
  return rows;
}

module.exports = async (req, res) => {
  res.setHeader("Cache-Control", "no-store");
  if (req.method === "GET") {
    if (!(await guard(req, res, "media", 300, 60 * 1000))) return;
    const uid = readAppToken(req);
    if (!uid || !(await isOwnerUid(uid))) {
      res.status(403).json({ error: "forbidden" });
      return;
    }
    const bucket = String((req.query && req.query.b) || "");
    const file = String((req.query && req.query.f) || "");
    if (!/^(canvas|artwork)$/.test(bucket) || !/^[A-Za-z0-9_-]+\.[A-Za-z0-9]+$/.test(file)) {
      res.status(400).json({ error: "bad_file" });
      return;
    }
    const url = SUPABASE_URL + "/storage/v1/object/public/" + bucket + "/" + file;
    res.setHeader("Location", await signUrl(url, 7 * 24 * 60 * 60));
    res.status(302).end();
    return;
  }
  if (!(await guard(req, res, "mine", 30, 60 * 1000))) return;
  if (await isMaintenance(req)) {
    res.status(503).json({ error: "maintenance" });
    return;
  }
  if (req.method !== "POST") {
    res.status(405).json({ error: "method_not_allowed" });
    return;
  }
  const needed = ["SESSION_SECRET", "FIREBASE_SERVICE_ACCOUNT"];
  if (needed.some((key) => !process.env[key])) {
    res.status(500).json({ error: "not_configured" });
    return;
  }
  const session = readSession(req);
  if (!session) {
    res.status(401).json({ error: "login_required" });
    return;
  }
  try {
    const token = await googleToken();
    const body = req.body && typeof req.body === "object" ? req.body : {};
    if (body.action === "role") {
      res.status(200).json({ admin: await isAdmin(session.uid), owner: await isOwnerUid(session.uid) });
      return;
    }
    if (body.action === "appLink") {
      if (!(await isOwnerUid(session.uid))) {
        res.status(403).json({ error: "forbidden" });
        return;
      }
      res.status(200).json({ token: makeAppToken(session.uid) });
      return;
    }
    if (body.action === "browse") {
      if (!(await isAdmin(session.uid))) {
        res.status(403).json({ error: "forbidden" });
        return;
      }
      const feed = await fetch(FS + ":runQuery", {
        method: "POST",
        headers: { Authorization: "Bearer " + token, "Content-Type": "application/json" },
        body: JSON.stringify({
          structuredQuery: {
            from: [{ collectionId: "canvases" }],
            where: { fieldFilter: { field: { fieldPath: "status" }, op: "EQUAL", value: { stringValue: "approved" } } },
            limit: 50
          }
        }),
        signal: AbortSignal.timeout(8000)
      });
      if (!feed.ok) throw new Error("firestore query " + feed.status);
      const items = [];
      for (const row of await feed.json()) {
        if (!row.document) continue;
        const f = row.document.fields || {};
        items.push({
          id: row.document.name.split("/").pop(),
          data: {
            song: str(f.song),
            artist: str(f.artist),
            album: str(f.album),
            url: str(f.url),
            uid: str(f.uid),
            uname: str(f.uname),
            likes: Number((f.likes && f.likes.integerValue) || 0)
          }
        });
      }
      await signForOwner(session.uid, items.map((item) => item.data));
      res.status(200).json({ items });
      return;
    }
    if (body.action === "quota") {
      const me = String(session.uid);
      const admin = await isAdmin(me);
      let target = me;
      if (body.uid !== undefined && String(body.uid) !== me) {
        if (!/^\d{1,20}$/.test(String(body.uid))) {
          res.status(400).json({ error: "bad_uid" });
          return;
        }
        if (!admin) {
          res.status(403).json({ error: "forbidden" });
          return;
        }
        target = String(body.uid);
      }
      const unlimited = target === me ? admin : await isAdmin(target);
      const used = await countUploads(token, target);
      const bonus = await bonusOf(token, target);
      res.status(200).json({
        unlimited,
        canvas: { used: used.canvas, limit: CANVAS_DAILY_LIMIT, bonus: bonus.canvasCredits },
        art: { used: used.art, limit: ART_DAILY_LIMIT, bonus: bonus.credits },
        streak: { current: bonus.streak, best: bonus.best, wins: bonus.wins }
      });
      return;
    }
    if (body.action === "find") {
      if (!(await isAdmin(session.uid))) {
        res.status(403).json({ error: "forbidden" });
        return;
      }
      const type = String(body.type || "");
      const q = fold(String(body.q || "").slice(0, 80));
      if (type === "signature" || type === "album") {
        const out = [];
        for (const r of await loadAll(token, "artworks")) {
          const f = r.f;
          if (str(f.kind) !== type) continue;
          if (q && !(fold(str(f.artist)).includes(q) || fold(str(f.album)).includes(q) || fold(str(f.uname)).includes(q))) continue;
          out.push({
            id: r.id,
            kind: str(f.kind),
            artist: str(f.artist),
            album: str(f.album),
            url: str(f.url),
            status: str(f.status),
            uid: str(f.uid),
            uname: str(f.uname),
            createdAt: f.createdAt && f.createdAt.timestampValue ? f.createdAt.timestampValue : ""
          });
        }
        out.sort((a, b) => String(b.createdAt).localeCompare(String(a.createdAt)));
        const top = out.slice(0, 60);
        await signForOwner(session.uid, top);
        res.status(200).json({ items: top });
        return;
      }
      if (type === "user") {
        const users = new Map();
        for (const coll of ["canvases", "artworks"]) {
          for (const r of await loadAll(token, coll)) {
            const uid = str(r.f.uid);
            if (!uid) continue;
            const u = users.get(uid) || { uid, name: "", canvases: 0, artworks: 0 };
            if (!u.name) u.name = str(r.f.uname);
            u[coll] += 1;
            users.set(uid, u);
          }
        }
        const out = [...users.values()].filter((u) => !q || fold(u.name).includes(q) || u.uid.includes(q));
        out.sort((a, b) => (b.canvases + b.artworks) - (a.canvases + a.artworks));
        res.status(200).json({ items: out.slice(0, 60) });
        return;
      }
      res.status(400).json({ error: "bad_type" });
      return;
    }
    let queryUid = String(session.uid);
    if (body.action === "user" || (body.action === "artworks" && body.uid)) {
      const target = String(body.uid || "");
      if (!/^\d{1,20}$/.test(target)) {
        res.status(400).json({ error: "bad_uid" });
        return;
      }
      if (!(await isAdmin(session.uid))) {
        res.status(403).json({ error: "forbidden" });
        return;
      }
      queryUid = target;
    }
    if (body.action === "delete") {
      const id = String(body.id || "");
      const coll = body.coll === "artworks" ? "artworks" : "canvases";
      if (!/^[A-Za-z0-9]{10,40}$/.test(id) || !process.env.SUPABASE_SECRET_KEY) {
        res.status(400).json({ error: "bad_id" });
        return;
      }
      const dh = { Authorization: "Bearer " + token, "Content-Type": "application/json" };
      const found = await fetch(FS + "/" + coll + "/" + id, { headers: dh, signal: AbortSignal.timeout(8000) });
      if (found.status === 404) {
        res.status(404).json({ error: "not_found" });
        return;
      }
      if (!found.ok) throw new Error("firestore get " + found.status);
      const doc = await found.json();
      const df = doc.fields || {};
      if (str(df.uid) !== String(session.uid) && !(await isAdmin(session.uid))) {
        res.status(403).json({ error: "forbidden" });
        return;
      }
      const root = "projects/" + PROJECT_ID + "/databases/(default)/documents/";
      const gone = await fetch(FS + ":commit", {
        method: "POST",
        headers: dh,
        body: JSON.stringify({
          writes: [
            { delete: root + coll + "/" + id, currentDocument: { updateTime: doc.updateTime } },
            {
              update: { name: root + "meta/" + coll, fields: { v: { stringValue: String(Date.now()) } } },
              updateMask: { fieldPaths: ["v"] }
            }
          ]
        }),
        signal: AbortSignal.timeout(8000)
      });
      if (!gone.ok) throw new Error("firestore delete " + gone.status);
      findCache.clear();
      const fileName = str(df.url).split("/").pop();
      if (/^\d+-[0-9a-f-]{36}\.(mp4|png|gif|webp)$/.test(fileName)) {
        await fetch(SUPABASE_URL + "/storage/v1/object/" + (coll === "artworks" ? "artwork" : "canvas") + "/" + fileName, {
          method: "DELETE",
          headers: { apikey: process.env.SUPABASE_SECRET_KEY },
          signal: AbortSignal.timeout(8000)
        });
      }
      res.status(200).json({ ok: true });
      return;
    }
    if (body.action === "artworks") {
      const ar = await fetch(FS + ":runQuery", {
        method: "POST",
        headers: { Authorization: "Bearer " + token, "Content-Type": "application/json" },
        body: JSON.stringify({
          structuredQuery: {
            from: [{ collectionId: "artworks" }],
            where: { fieldFilter: { field: { fieldPath: "uid" }, op: "EQUAL", value: { stringValue: queryUid } } },
            limit: 100
          }
        }),
        signal: AbortSignal.timeout(8000)
      });
      if (!ar.ok) throw new Error("firestore query " + ar.status);
      const arows = await ar.json();
      const mineArt = [];
      for (const row of arows) {
        if (!row.document) continue;
        const f = row.document.fields || {};
        mineArt.push({
          id: row.document.name.split("/").pop(),
          kind: str(f.kind),
          artist: str(f.artist),
          album: str(f.album),
          url: str(f.url),
          status: str(f.status),
          createdAt: f.createdAt && f.createdAt.timestampValue ? f.createdAt.timestampValue : ""
        });
      }
      mineArt.sort((a, b) => String(b.createdAt).localeCompare(String(a.createdAt)));
      await signForOwner(session.uid, mineArt);
      res.status(200).json({ items: mineArt });
      return;
    }
    const r = await fetch(FS + ":runQuery", {
      method: "POST",
      headers: { Authorization: "Bearer " + token, "Content-Type": "application/json" },
      body: JSON.stringify({
        structuredQuery: {
          from: [{ collectionId: "canvases" }],
          where: { fieldFilter: { field: { fieldPath: "uid" }, op: "EQUAL", value: { stringValue: queryUid } } },
          limit: 100
        }
      }),
      signal: AbortSignal.timeout(8000)
    });
    if (!r.ok) throw new Error("firestore query " + r.status);
    const rows = await r.json();
    const items = [];
    for (const row of rows) {
      if (!row.document) continue;
      const f = row.document.fields || {};
      const likes = f.likes && f.likes.integerValue !== undefined ? Number(f.likes.integerValue) : 0;
      items.push({
        id: row.document.name.split("/").pop(),
        song: str(f.song),
        artist: str(f.artist),
        album: str(f.album),
        url: str(f.url),
        status: str(f.status),
        uid: str(f.uid),
        uname: str(f.uname),
        likes,
        createdAt: f.createdAt && f.createdAt.timestampValue ? f.createdAt.timestampValue : ""
      });
    }
    items.sort((a, b) => String(b.createdAt).localeCompare(String(a.createdAt)));
    await signForOwner(session.uid, items);
    res.status(200).json({ items });
  } catch (error) {
    res.status(502).json({ error: "server_error" });
  }
};