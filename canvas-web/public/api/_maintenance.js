const crypto = require("crypto");

const PROJECT_ID = "zenith-canvas-17133";
const FS = "https://firestore.googleapis.com/v1/projects/" + PROJECT_ID + "/databases/(default)/documents";
const DOC_URL = FS + "/config/maintenance";
const CACHE_MS = 5000;
const STATE_CACHE_MS = 3000;
// Jadwal tutup malam: bucket publik hanya dari PUBLIC_FROM_HOUR sampai PRIVATE_FROM_MINUTE.
const UTC_OFFSET_HOURS = 8;
const PRIVATE_FROM_MINUTE = 23 * 60;
const PUBLIC_FROM_HOUR = 5;
const TEST_URL = FS + "/config/testuser_";
const testCache = new Map();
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
      stateCache = { value, exp: now + STATE_CACHE_MS };
      return value;
    }
  } catch (error) {}
  return stateCache.value;
}

async function notifyDiscord(state) {
  const url = process.env.DISCORD_STATUS_WEBHOOK_URL;
  if (!url) {
    console.error("DISCORD_STATUS_WEBHOOK_URL is not set");
    return;
  }
  const embed = state.embed || (state.on
    ? {
        title: "\uD83D\uDEE0 Server maintenance",
        description: state.message || "Zenith Canvas is under maintenance. We will be back soon.",
        color: 0xf59e0b
      }
    : {
        title: "\u2705 Server is back online",
        description: "Zenith Canvas is up and running again. Thanks for your patience!",
        color: 0x22c55e
      });
  embed.timestamp = new Date().toISOString();
  try {
    const res = await fetch(url, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({
        username: process.env.DISCORD_STATUS_USERNAME || "Zenith Canvas",
        content: state.embed ? undefined : "@everyone",
        embeds: [embed],
        allowed_mentions: { parse: state.embed ? [] : ["everyone"] }
      }),
      signal: AbortSignal.timeout(5000)
    });
    if (!res.ok) console.error("discord status webhook", res.status, await res.text());
  } catch (error) {
    console.error("discord status webhook", error);
  }
}

async function setBucketPublic(bucket, isPublic) {
  try {
    const res = await fetch("https://ljckgisqhlypvszlckvf.supabase.co/storage/v1/bucket/" + bucket, {
      method: "PUT",
      headers: { apikey: process.env.SUPABASE_SECRET_KEY, "Content-Type": "application/json" },
      body: JSON.stringify({ public: isPublic }),
      signal: AbortSignal.timeout(8000)
    });
    if (!res.ok) console.error(bucket + " bucket visibility", res.status, await res.text());
    return res.ok;
  } catch (error) {
    console.error(bucket + " bucket visibility", error);
    return false;
  }
}

async function setCanvasPublic(isPublic) {
  if (!process.env.SUPABASE_SECRET_KEY) return false;
  const results = await Promise.all(["canvas", "artwork"].map((bucket) => setBucketPublic(bucket, isPublic)));
  return results.every(Boolean);
}

function isScheduledPublic() {
  const now = new Date();
  const minute = (now.getUTCHours() * 60 + now.getUTCMinutes() + UTC_OFFSET_HOURS * 60) % 1440;
  return minute >= PUBLIC_FROM_HOUR * 60 && minute < PRIVATE_FROM_MINUTE;
}

async function setMaintenance(on, message, by) {
  const token = await googleToken();
  const previous = await getMaintenance(true);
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
  stateCache = { value, exp: Date.now() + STATE_CACHE_MS };
  // Maintenance menutup bucket; saat dibuka lagi tetap mengikuti jadwal malam.
  const bucketOk = await setCanvasPublic(!value.on && isScheduledPublic());
  closedCache = { value: false, exp: 0 };
  if (previous.on !== value.on || (value.on && previous.message !== value.message)) {
    await notifyDiscord(value);
  }
  return { ...value, bucketOk };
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

const APP_TOKEN_SECONDS = 365 * 24 * 60 * 60;

function appSignature(body) {
  return crypto.createHmac("sha256", process.env.SESSION_SECRET).update("app:" + body).digest("base64url");
}

function makeAppToken(uid) {
  const exp = Math.floor(Date.now() / 1000) + APP_TOKEN_SECONDS;
  const body = Buffer.from(JSON.stringify({ uid: String(uid), exp })).toString("base64url");
  return body + "." + appSignature(body);
}

function readAppToken(req) {
  if (!process.env.SESSION_SECRET) return null;
  const header = String(req.headers.authorization || "");
  const parts = (header.startsWith("Bearer ") ? header.slice(7) : "").split(".");
  if (parts.length !== 2) return null;
  const want = Buffer.from(appSignature(parts[0]));
  const got = Buffer.from(parts[1]);
  if (got.length !== want.length || !crypto.timingSafeEqual(got, want)) return null;
  try {
    const payload = JSON.parse(Buffer.from(parts[0], "base64url").toString());
    return payload.uid && payload.exp > Date.now() / 1000 ? payload.uid : null;
  } catch (error) {
    return null;
  }
}

const SUPABASE_URL = "https://ljckgisqhlypvszlckvf.supabase.co";
const SIGNED_URL_SECONDS = 60 * 60;
let closedCache = { value: false, exp: 0 };

async function isOwnerUid(uid) {
  const owner = String(process.env.OWNER_UID || "").trim();
  if (!owner || String(uid) !== owner) return false;
  return !(await isTestUser(uid));
}

async function isBucketClosed() {
  if (!process.env.SUPABASE_SECRET_KEY) return false;
  const now = Date.now();
  if (now < closedCache.exp) return closedCache.value;
  try {
    const res = await fetch(SUPABASE_URL + "/storage/v1/bucket/canvas", {
      headers: { apikey: process.env.SUPABASE_SECRET_KEY },
      signal: AbortSignal.timeout(5000)
    });
    if (res.ok) closedCache = { value: (await res.json()).public === false, exp: now + CACHE_MS };
  } catch (error) {
    console.error("bucket state", error);
  }
  return closedCache.value;
}

async function signUrl(url, seconds = SIGNED_URL_SECONDS) {
  const match = String(url || "").match(/\/storage\/v1\/object\/public\/(canvas|artwork)\/([^?#]+)$/);
  if (!match) return url;
  try {
    const res = await fetch(SUPABASE_URL + "/storage/v1/object/sign/" + match[1] + "/" + match[2], {
      method: "POST",
      headers: { apikey: process.env.SUPABASE_SECRET_KEY, "Content-Type": "application/json" },
      body: JSON.stringify({ expiresIn: seconds }),
      signal: AbortSignal.timeout(8000)
    });
    if (!res.ok) return url;
    const data = await res.json();
    return data.signedURL ? SUPABASE_URL + "/storage/v1" + data.signedURL : url;
  } catch (error) {
    console.error("sign url", error);
    return url;
  }
}

async function signForOwner(uid, items) {
  if (!(await isOwnerUid(uid)) || !(await isBucketClosed())) return;
  await Promise.all(items.map(async (item) => {
    item.url = await signUrl(item.url);
  }));
}

async function isTestUser(uid) {
  const key = String(uid);
  const now = Date.now();
  const hit = testCache.get(key);
  if (hit && now < hit.exp) return hit.value;
  let value = false;
  try {
    const token = await googleToken();
    const res = await fetch(TEST_URL + encodeURIComponent(key), {
      headers: { Authorization: "Bearer " + token },
      signal: AbortSignal.timeout(5000)
    });
    if (res.ok) {
      const doc = await res.json();
      value = !!(doc.fields && doc.fields.enabled && doc.fields.enabled.booleanValue === true);
    } else if (res.status !== 404) {
      return false;
    }
  } catch (error) {
    return false;
  }
  testCache.set(key, { value, exp: now + CACHE_MS });
  return value;
}

async function setTestUser(uid, on) {
  const key = String(uid);
  const token = await googleToken();
  const res = await fetch(
    TEST_URL + encodeURIComponent(key) + "?updateMask.fieldPaths=enabled&updateMask.fieldPaths=updatedAt",
    {
      method: "PATCH",
      headers: { Authorization: "Bearer " + token, "Content-Type": "application/json" },
      body: JSON.stringify({
        fields: {
          enabled: { booleanValue: !!on },
          updatedAt: { timestampValue: new Date().toISOString() }
        }
      }),
      signal: AbortSignal.timeout(8000)
    }
  );
  if (!res.ok) throw new Error("firestore patch " + res.status);
  testCache.set(key, { value: !!on, exp: Date.now() + CACHE_MS });
  return !!on;
}

async function isAdminUid(uid) {
  if (!(await isRealAdminUid(uid))) return false;
  return !(await isTestUser(uid));
}

async function isRealAdminUid(uid) {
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
      if (!json.ok && (json.error_code === 429 || json.error_code >= 500)) throw new Error("telegram busy");
      value = !!(json.ok && (json.result.status === "creator" || json.result.status === "administrator"));
    }
  } catch (error) {
    return hit ? hit.value : false;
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

module.exports = { googleToken, getMaintenance, setMaintenance, isMaintenance, readSession, isAdminUid, isTestUser, setTestUser, setCanvasPublic, notifyDiscord, isOwnerUid, isBucketClosed, signUrl, signForOwner, makeAppToken, readAppToken, isScheduledPublic, UTC_OFFSET_HOURS, PUBLIC_FROM_HOUR };