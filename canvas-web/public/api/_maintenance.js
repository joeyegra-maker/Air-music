const crypto = require("crypto");

const PROJECT_ID = "zenith-canvas-17133";
const FS = "https://firestore.googleapis.com/v1/projects/" + PROJECT_ID + "/databases/(default)/documents";
const DOC_URL = FS + "/config/maintenance";
const CACHE_MS = 5000;
const tokenCache = { value: "", exp: 0 };
let stateCache = { value: { on: false, message: "", by: "" }, exp: 0 };

function b64u(obj) {
  return Buffer.from(JSON.stringify(obj)).toString("base64url");
}

async function googleToken() {
  const now = Math.floor(Date.now() / 1000);
  if (tokenCache.value && tokenCache.exp - 60 > now) return tokenCache.value;
  const sa = JSON.parse(process.env.FIREBASE_SERVICE_ACCOUNT);
  const head = b64u({ alg: "RS256", typ: "JWT" });
  const claim = b64u({
    iss: sa.client_email,
    scope: "https://www.googleapis.com/auth/datastore",
    aud: "https://oauth2.googleapis.com/token",
    iat: now,
    exp: now + 3600
  });
  const sig = crypto.createSign("RSA-SHA256").update(head + "." + claim).sign(sa.private_key).toString("base64url");
  const res = await fetch("https://oauth2.googleapis.com/token", {
    method: "POST",
    headers: { "Content-Type": "application/x-www-form-urlencoded" },
    body: new URLSearchParams({
      grant_type: "urn:ietf:params:oauth:grant-type:jwt-bearer",
      assertion: head + "." + claim + "." + sig
    }),
    signal: AbortSignal.timeout(8000)
  });
  const json = await res.json();
  if (!res.ok || !json.access_token) throw new Error("google token " + res.status);
  tokenCache.value = json.access_token;
  tokenCache.exp = now + (json.expires_in || 3600);
  return tokenCache.value;
}

function parse(doc) {
  const f = (doc && doc.fields) || {};
  return {
    on: !!(f.enabled && f.enabled.booleanValue === true),
    message: f.message && f.message.stringValue ? f.message.stringValue : "",
    by: f.by && f.by.stringValue ? f.by.stringValue : ""
  };
}

async function getMaintenance(fresh) {
  const now = Date.now();
  if (!fresh && now < stateCache.exp) return stateCache.value;
  try {
    const token = await googleToken();
    const res = await fetch(DOC_URL, {
      headers: { Authorization: "Bearer " + token },
      signal: AbortSignal.timeout(5000)
    });
    let value = null;
    if (res.status === 404) value = { on: false, message: "", by: "" };
    else if (res.ok) value = parse(await res.json());
    if (value) {
      stateCache = { value, exp: now + CACHE_MS };
      return value;
    }
  } catch (error) {}
  return stateCache.value;
}

async function setMaintenance(on, message, by) {
  const token = await googleToken();
  const cleanMessage = String(message || "").trim().slice(0, 200);
  const cleanBy = String(by || "").slice(0, 100);
  const res = await fetch(
    DOC_URL + "?updateMask.fieldPaths=enabled&updateMask.fieldPaths=message&updateMask.fieldPaths=by&updateMask.fieldPaths=updatedAt",
    {
      method: "PATCH",
      headers: { Authorization: "Bearer " + token, "Content-Type": "application/json" },
      body: JSON.stringify({
        fields: {
          enabled: { booleanValue: !!on },
          message: { stringValue: cleanMessage },
          by: { stringValue: cleanBy },
          updatedAt: { timestampValue: new Date().toISOString() }
        }
      }),
      signal: AbortSignal.timeout(8000)
    }
  );
  if (!res.ok) throw new Error("firestore patch " + res.status);
  const value = { on: !!on, message: cleanMessage, by: cleanBy };
  stateCache = { value, exp: Date.now() + CACHE_MS };
  return value;
}

function readSession(req) {
  if (!process.env.SESSION_SECRET) return null;
  const header = String(req.headers.authorization || "");
  const token = header.startsWith("Bearer ") ? header.slice(7) : "";
  const parts = token.split(".");
  if (parts.length !== 2) return null;
  const want = crypto.createHmac("sha256", process.env.SESSION_SECRET).update(parts[0]).digest("base64url");
  const a = Buffer.from(parts[1]);
  const b = Buffer.from(want);
  if (a.length !== b.length || !crypto.timingSafeEqual(a, b)) return null;
  try {
    const payload = JSON.parse(Buffer.from(parts[0], "base64url").toString());
    return payload.uid && payload.exp > Date.now() / 1000 ? payload : null;
  } catch (error) {
    return null;
  }
}

const adminCache = new Map();

async function isAdminUid(uid) {
  const key = String(uid);
  const now = Date.now();
  const hit = adminCache.get(key);
  if (hit && now < hit.exp) return hit.value;
  let value = false;
  try {
    if (process.env.TELEGRAM_BOT_TOKEN && process.env.TELEGRAM_CHAT_ID) {
      const url = "https://api.telegram.org/bot" + process.env.TELEGRAM_BOT_TOKEN + "/getChatMember?chat_id=" +
        encodeURIComponent(process.env.TELEGRAM_CHAT_ID) + "&user_id=" + encodeURIComponent(key);
      const res = await fetch(url, { signal: AbortSignal.timeout(5000) });
      const json = await res.json();
      value = !!(json.ok && (json.result.status === "creator" || json.result.status === "administrator"));
    }
  } catch (error) {
    return false;
  }
  adminCache.set(key, { value, exp: now + 60000 });
  if (adminCache.size > 500) {
    for (const [k, v] of adminCache) if (now > v.exp) adminCache.delete(k);
  }
  return value;
}

async function isMaintenance(req) {
  if (!process.env.FIREBASE_SERVICE_ACCOUNT) return false;
  const state = await getMaintenance(false);
  if (!state.on) return false;
  if (req) {
    const session = readSession(req);
    if (session && (await isAdminUid(session.uid))) return false;
  }
  return true;
}

module.exports = { getMaintenance, setMaintenance, isMaintenance, readSession, isAdminUid };