const crypto = require("crypto");

const SUPABASE_URL = "https://ljckgisqhlypvszlckvf.supabase.co";
const hits = new Map();

function limited(res, seconds) {
  res.setHeader("Retry-After", String(seconds));
  res.status(429).json({ error: "rate_limited" });
  return false;
}

// Seconds to wait, shared by every instance. 0 when allowed or when Supabase cannot answer.
async function sharedWait(id, max, windowMs) {
  const secret = process.env.SUPABASE_SECRET_KEY;
  if (!secret) return 0;
  try {
    const res = await fetch(SUPABASE_URL + "/rest/v1/rpc/hit_rate_limit", {
      method: "POST",
      headers: { apikey: secret, "Content-Type": "application/json" },
      body: JSON.stringify({
        p_id: crypto.createHash("sha256").update(id).digest("hex"),
        p_max: max,
        p_window_ms: windowMs
      }),
      signal: AbortSignal.timeout(2000)
    });
    if (!res.ok) {
      console.warn("rate limit", res.status);
      return 0;
    }
    return Number(await res.json()) || 0;
  } catch (error) {
    console.warn("rate limit", error.message);
    return 0;
  }
}

async function guard(req, res, key, max, windowMs) {
  res.setHeader("X-Content-Type-Options", "nosniff");
  res.setHeader("X-Frame-Options", "DENY");
  res.setHeader("Referrer-Policy", "no-referrer");

  const origin = String(req.headers.origin || "");
  if (req.method !== "GET" && origin) {
    let host = "";
    try { host = new URL(origin).host; } catch (error) { host = ""; }
    if (host !== String(req.headers.host || "")) {
      res.status(403).json({ error: "bad_origin" });
      return false;
    }
  }

  const forwarded = String(req.headers["x-forwarded-for"] || "").split(",")[0].trim();
  const ip = forwarded || (req.socket && req.socket.remoteAddress) || "unknown";
  const now = Date.now();
  const id = key + ":" + ip;
  const entry = hits.get(id);
  if (!entry || now > entry.reset) {
    hits.set(id, { count: 1, reset: now + windowMs });
  } else {
    entry.count += 1;
    if (entry.count > max) return limited(res, Math.ceil((entry.reset - now) / 1000));
  }
  if (hits.size > 5000) {
    for (const [k, v] of hits) if (now > v.reset) hits.delete(k);
  }
  const wait = await sharedWait(id, max, windowMs);
  if (wait > 0) return limited(res, wait);
  return true;
}

module.exports = { guard };