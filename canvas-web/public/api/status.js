const { guard } = require("./_guard");
const { getMaintenance, readSession, isAdminUid, isBucketClosed } = require("./_maintenance");

module.exports = async (req, res) => {
  res.setHeader("Cache-Control", "no-store");
  if (!(await guard(req, res, "status", 120, 60 * 1000))) return;
  if (req.method !== "GET") {
    res.status(405).json({ error: "method_not_allowed" });
    return;
  }
  if (!process.env.FIREBASE_SERVICE_ACCOUNT) {
    res.status(200).json({ maintenance: false, message: "" });
    return;
  }
  const state = await getMaintenance(false);
  const session = readSession(req);
  const admin = !!(session && (await isAdminUid(session.uid)));
  res.status(200).json({ maintenance: !!state.on, message: state.message || "", admin, closed: await isBucketClosed() });
};