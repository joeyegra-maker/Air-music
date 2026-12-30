const { setCanvasPublic, notifyDiscord, getMaintenance, isScheduledPublic, UTC_OFFSET_HOURS, PUBLIC_FROM_HOUR } = require("./_maintenance");

module.exports = async (req, res) => {
  res.setHeader("Cache-Control", "no-store");
  const secret = process.env.CRON_SECRET;
  if (!secret || req.headers.authorization !== "Bearer " + secret) {
    res.status(401).json({ error: "unauthorized" });
    return;
  }
  const maintenance = (await getMaintenance(true)).on;
  const isPublic = !maintenance && isScheduledPublic();
  await fetch("https://ljckgisqhlypvszlckvf.supabase.co/rest/v1/ping?select=id&limit=1", {
    headers: { apikey: "sb_publishable_FYDrANBKImrFKNoYpQI0MQ_MqMA-Jhr" },
    signal: AbortSignal.timeout(8000)
  }).catch((error) => console.error("ping", error));
  const ok = await setCanvasPublic(isPublic);
  if (ok && !maintenance) {
    await notifyDiscord({ embed: isPublic ? reopenedEmbed() : pausedEmbed() });
  }
  res.status(ok ? 200 : 502).json({ ok, public: isPublic });
};

function pausedEmbed() {
  const reopen = new Date();
  reopen.setUTCHours((PUBLIC_FROM_HOUR - UTC_OFFSET_HOURS + 24) % 24, 0, 0, 0);
  if (reopen <= new Date()) reopen.setUTCDate(reopen.getUTCDate() + 1);
  const now = Math.floor(Date.now() / 1000);
  const back = Math.floor(reopen.getTime() / 1000);
  return {
    title: "\uD83C\uDF19 Zenith Canvas is taking a nightly break",
    description: "Canvas and community artwork are paused as of <t:" + now + ":t>, so they may not load for now.\n\n" +
      "\u23F0 **Back around <t:" + back + ":t>** (<t:" + back + ":R>)\n\nThanks for your patience!",
    color: 0xf59e0b
  };
}

function reopenedEmbed() {
  return {
    title: "\u2600\uFE0F Zenith Canvas is back",
    description: "Canvas and community artwork are available again. Enjoy your music! \uD83C\uDFB6",
    color: 0x22c55e
  };
}