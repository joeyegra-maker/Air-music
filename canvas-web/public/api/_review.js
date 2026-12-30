const { googleToken } = require("./_maintenance");

const ROOT = "projects/zenith-canvas-17133/databases/(default)/documents";
const FS = "https://firestore.googleapis.com/v1/" + ROOT;

async function reviewItem(coll, id, approve, by) {
  const headers = { Authorization: "Bearer " + (await googleToken()), "Content-Type": "application/json" };
  const found = await fetch(FS + "/" + coll + "/" + id, { headers, signal: AbortSignal.timeout(8000) });
  if (found.status === 404) return { error: "not_found" };
  if (!found.ok) throw new Error("firestore get " + found.status);
  const doc = await found.json();
  const fields = doc.fields || {};
  const current = fields.status ? fields.status.stringValue : "";
  if (current !== "pending") return { error: "already_processed", status: current };
  const commit = await fetch(FS + ":commit", {
    method: "POST",
    headers,
    body: JSON.stringify({
      writes: [
        {
          update: {
            name: ROOT + "/" + coll + "/" + id,
            fields: {
              status: { stringValue: approve ? "approved" : "rejected" },
              reviewedBy: { stringValue: by }
            }
          },
          updateMask: { fieldPaths: ["status", "reviewedBy"] },
          currentDocument: { updateTime: doc.updateTime }
        },
        {
          update: { name: ROOT + "/meta/" + coll, fields: { v: { stringValue: String(Date.now()) } } },
          updateMask: { fieldPaths: ["v"] }
        }
      ]
    }),
    signal: AbortSignal.timeout(8000)
  });
  if (!commit.ok) {
    if ((await commit.text()).includes("FAILED_PRECONDITION")) return { error: "already_processed" };
    throw new Error("firestore commit " + commit.status);
  }
  return { fields };
}

async function notifyReviewed(id, coll, fields, approve, reason) {
  const url = process.env.SHEXII_NOTIFY_URL;
  const secret = process.env.SHEXII_NOTIFY_SECRET;
  if (!url || !secret) return;
  const text = (key) => (fields[key] && fields[key].stringValue) || "";
  try {
    const res = await fetch(url, {
      method: "POST",
      headers: { "Content-Type": "application/json", "X-Notify-Secret": secret },
      body: JSON.stringify({
        event: "reviewed",
        id,
        coll,
        status: approve ? "approved" : "rejected",
        reason,
        kind: text("kind"),
        style: text("style"),
        artist: text("artist"),
        album: text("album"),
        song: text("song"),
        uid: text("uid"),
        uname: text("uname")
      }),
      signal: AbortSignal.timeout(8000)
    });
    if (!res.ok) console.error("shexii review notify", res.status);
  } catch (error) {
    console.error("shexii review notify", error);
  }
}

module.exports = { reviewItem, notifyReviewed };