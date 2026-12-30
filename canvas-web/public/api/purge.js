const { googleToken } = require("./_maintenance");
const { purgeStale } = require("./upload");

const FS = "https://firestore.googleapis.com/v1/projects/zenith-canvas-17133/databases/(default)/documents";
const LOGIN_MAX_AGE_MS = 60 * 60 * 1000;

async function purgeLogins() {
  const headers = { Authorization: "Bearer " + (await googleToken()), "Content-Type": "application/json" };
  const res = await fetch(FS + ":runQuery", {
    method: "POST",
    headers,
    body: JSON.stringify({
      structuredQuery: {
        from: [{ collectionId: "logins" }],
        where: {
          fieldFilter: {
            field: { fieldPath: "createdAt" },
            op: "LESS_THAN",
            value: { timestampValue: new Date(Date.now() - LOGIN_MAX_AGE_MS).toISOString() }
          }
        },
        limit: 300
      }
    }),
    signal: AbortSignal.timeout(8000)
  });
  if (!res.ok) throw new Error("firestore query " + res.status);
  for (const row of await res.json()) {
    if (!row.document) continue;
    await fetch("https://firestore.googleapis.com/v1/" + row.document.name, {
      method: "DELETE",
      headers,
      signal: AbortSignal.timeout(8000)
    });
  }
}

module.exports = async (req, res) => {
  res.setHeader("Cache-Control", "no-store");
  const secret = process.env.CRON_SECRET;
  if (!secret || req.headers.authorization !== "Bearer " + secret) {
    res.status(401).json({ error: "unauthorized" });
    return;
  }
  try {
    await purgeLogins();
    await purgeStale();
    res.status(200).json({ ok: true });
  } catch (error) {
    console.error("purge", error);
    res.status(500).json({ error: "purge_failed" });
  }
};