const crypto = require("crypto");
const { googleToken, getMaintenance, setMaintenance, isTestUser, setTestUser } = require("./_maintenance");
const { notifyReviewed } = require("./_review");

const PROJECT_ID = "zenith-canvas-17133";
const FS = "https://firestore.googleapis.com/v1/projects/" + PROJECT_ID + "/databases/(default)/documents";
async function tg(method, body) {
  const res = await fetch("https://api.telegram.org/bot" + process.env.TELEGRAM_BOT_TOKEN + "/" + method, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(body),
    signal: AbortSignal.timeout(8000)
  });
  return res.json();
}

function secretOk(req) {
  const want = String(process.env.TELEGRAM_WEBHOOK_SECRET || "");
  const got = String(req.headers["x-telegram-bot-api-secret-token"] || "");
  if (!want) return false;
  const a = Buffer.from(got);
  const b = Buffer.from(want);
  return a.length === b.length && crypto.timingSafeEqual(a, b);
}

async function handleStart(msg) {
  const reply = (text) => tg("sendMessage", { chat_id: msg.chat.id, text });
  const m = /^\/start(?:@\w+)?\s+([A-Za-z0-9_-]{8,40})$/.exec(String(msg.text || "").trim());
  if (!m || !msg.from || !msg.chat || msg.chat.type !== "private") return;
  const member = await tg("getChatMember", { chat_id: process.env.TELEGRAM_CHAT_ID, user_id: msg.from.id });
  if (!member.ok) {
    await reply("Failed to verify account.");
    return;
  }
  const status = member.result.status;
  const isMember = status === "creator" || status === "administrator" || status === "member" ||
    (status === "restricted" && member.result.is_member === true);
  if (!isMember) {
    const link = process.env.TELEGRAM_GROUP_LINK;
    const extra = link ? { reply_markup: { inline_keyboard: [[{ text: "Join Zenith Group", url: link }]] } } : {};
    await tg("sendMessage", Object.assign({
      chat_id: msg.chat.id,
      text: "Your account is not a member of the Zenith group. Join the group first, then sign in again from the website."
    }, extra));
    return;
  }
  const token = await googleToken();
  const headers = { Authorization: "Bearer " + token, "Content-Type": "application/json" };
  const code = m[1];
  const found = await fetch(FS + "/logins/" + code, { headers, signal: AbortSignal.timeout(8000) });
  if (!found.ok) {
    await reply("Login code is invalid or expired.");
    return;
  }
  const doc = await found.json();
  const f = doc.fields || {};
  const created = f.createdAt && f.createdAt.timestampValue ? Date.parse(f.createdAt.timestampValue) : 0;
  if (!f.status || f.status.stringValue !== "pending" || !(Date.now() - created < 5 * 60 * 1000)) {
    await reply("Login code is invalid or expired.");
    return;
  }
  await tg("sendMessage", {
    chat_id: msg.chat.id,
    text: "Login request for the Zenith Canvas website.\nCode: " + code.slice(-4).toUpperCase() + "\n\nOnly confirm if YOU just tapped Sign in and the same code is shown on the website. If someone else sent you this link, press Cancel: confirming would sign THEM in as you.",
    reply_markup: { inline_keyboard: [[{ text: "Confirm login", callback_data: "lg:" + code }, { text: "Cancel", callback_data: "lx:" + code }]] }
  });
}

async function handleLogin(cb) {
  const answer = (text) => tg("answerCallbackQuery", { callback_query_id: cb.id, text, show_alert: false });
  const m = /^(lg|lx):([A-Za-z0-9_-]{8,40})$/.exec(String(cb.data || ""));
  const msg = cb.message;
  if (!m || !msg || !msg.chat || msg.chat.type !== "private" || String(msg.chat.id) !== String(cb.from.id)) {
    await answer("Invalid action.");
    return;
  }
  const finish = (text) => tg("editMessageText", { chat_id: msg.chat.id, message_id: msg.message_id, text, reply_markup: { inline_keyboard: [] } });
  const code = m[2];
  const token = await googleToken();
  const headers = { Authorization: "Bearer " + token, "Content-Type": "application/json" };
  if (m[1] === "lx") {
    await fetch(FS + "/logins/" + code, { method: "DELETE", headers, signal: AbortSignal.timeout(8000) });
    await answer("Cancelled.");
    await finish("Login cancelled.");
    return;
  }
  const member = await tg("getChatMember", { chat_id: process.env.TELEGRAM_CHAT_ID, user_id: cb.from.id });
  if (!member.ok) {
    await answer("Failed to verify account.");
    return;
  }
  const status = member.result.status;
  const isMember = status === "creator" || status === "administrator" || status === "member" ||
    (status === "restricted" && member.result.is_member === true);
  if (!isMember) {
    await answer("You are not a member of the Zenith group.");
    return;
  }
  const found = await fetch(FS + "/logins/" + code, { headers, signal: AbortSignal.timeout(8000) });
  if (!found.ok) {
    await answer("Login code is invalid or expired.");
    await finish("Login code is invalid or expired.");
    return;
  }
  const doc = await found.json();
  const f = doc.fields || {};
  const created = f.createdAt && f.createdAt.timestampValue ? Date.parse(f.createdAt.timestampValue) : 0;
  if (!f.status || f.status.stringValue !== "pending" || !(Date.now() - created < 5 * 60 * 1000)) {
    await answer("Login code is invalid or expired.");
    await finish("Login code is invalid or expired.");
    return;
  }
  const name = String(cb.from.first_name || cb.from.username || "user").slice(0, 60);
  const patch = await fetch(
    FS + "/logins/" + code + "?updateMask.fieldPaths=status&updateMask.fieldPaths=uid&updateMask.fieldPaths=name&currentDocument.exists=true",
    {
      method: "PATCH",
      headers,
      body: JSON.stringify({
        fields: {
          status: { stringValue: "done" },
          uid: { stringValue: String(cb.from.id) },
          name: { stringValue: name }
        }
      }),
      signal: AbortSignal.timeout(8000)
    }
  );
  if (!patch.ok) throw new Error("firestore patch " + patch.status);
  await answer("Login confirmed.");
  await finish("Login successful. Return to the Zenith Canvas page.");
}

async function handle(cb) {
  const answer = (text) => tg("answerCallbackQuery", { callback_query_id: cb.id, text, show_alert: false });
  const m = /^(ok|no)(a?):([A-Za-z0-9]{10,40})$/.exec(String(cb.data || ""));
  const msg = cb.message;
  if (!m || !msg || String(msg.chat.id) !== String(process.env.TELEGRAM_CHAT_ID)) {
    await answer("Invalid action.");
    return;
  }
  const member = await tg("getChatMember", { chat_id: process.env.TELEGRAM_CHAT_ID, user_id: cb.from.id });
  if (!member.ok) {
    await answer("Failed to verify account.");
    return;
  }
  const status = member.result.status;
  const isAdmin = status === "creator" || status === "administrator";
  const isMember = isAdmin || status === "member" || (status === "restricted" && member.result.is_member === true);
  if (!isMember || (process.env.TELEGRAM_APPROVE_ADMIN_ONLY === "1" && !isAdmin)) {
    await answer("You don't have permission.");
    return;
  }
  const approve = m[1] === "ok";
  const id = m[3];
  const bestKeyboard = [[{ text: "\uD83C\uDFC6 Best of the Day", callback_data: "bd:" + id }]];
  const coll = m[2] ? "artworks" : "canvases";
  const token = await googleToken();
  const headers = { Authorization: "Bearer " + token, "Content-Type": "application/json" };
  const found = await fetch(FS + "/" + coll + "/" + id, { headers, signal: AbortSignal.timeout(8000) });
  if (found.status === 404) {
    await answer("Canvas not found.");
    return;
  }
  if (!found.ok) throw new Error("firestore get " + found.status);
  const doc = await found.json();
  const current = doc.fields && doc.fields.status ? doc.fields.status.stringValue : "";
  const by = [cb.from.first_name, cb.from.username ? "@" + cb.from.username : ""].filter(Boolean).join(" ");
  const original = String(msg.caption !== undefined ? msg.caption : msg.text || "");
  const edit = (suffix, keyboard) => {
    const body = { chat_id: msg.chat.id, message_id: msg.message_id, reply_markup: { inline_keyboard: keyboard || [] } };
    if (msg.caption !== undefined) return tg("editMessageCaption", Object.assign(body, { caption: original + "\n\n" + suffix, caption_entities: msg.caption_entities }));
    return tg("editMessageText", Object.assign(body, { text: original + "\n\n" + suffix, entities: msg.entities }));
  };
  if (current !== "pending") {
    await answer("Already processed.");
    await edit("Status: " + current, current === "approved" && coll === "artworks" ? bestKeyboard : []);
    return;
  }
  const root = "projects/" + PROJECT_ID + "/databases/(default)/documents/";
  const commit = await fetch(FS + ":commit", {
    method: "POST",
    headers,
    body: JSON.stringify({
      writes: [
        {
          update: {
            name: root + coll + "/" + id,
            fields: {
              status: { stringValue: approve ? "approved" : "rejected" },
              reviewedBy: { stringValue: by.slice(0, 100) }
            }
          },
          updateMask: { fieldPaths: ["status", "reviewedBy"] },
          currentDocument: { updateTime: doc.updateTime }
        },
        {
          update: { name: root + "meta/" + coll, fields: { v: { stringValue: String(Date.now()) } } },
          updateMask: { fieldPaths: ["v"] }
        }
      ]
    }),
    signal: AbortSignal.timeout(8000)
  });
  if (!commit.ok) {
    const detail = await commit.text();
    if (detail.includes("FAILED_PRECONDITION")) {
      await answer("Already processed by someone else.");
      return;
    }
    throw new Error("firestore commit " + commit.status);
  }
  await answer(approve ? "Canvas approved." : "Canvas rejected.");
  await edit((approve ? "\u2705 Approved by " : "\u274C Rejected by ") + by, approve && coll === "artworks" ? bestKeyboard : []);
  await notifyReviewed(id, coll, doc.fields || {}, approve, "");
}

function dayKey(offsetDays) {
  return new Date(Date.now() + 7 * 60 * 60 * 1000 + (offsetDays || 0) * 24 * 60 * 60 * 1000).toISOString().slice(0, 10);
}

function streakBar(n) {
  const filled = ((Math.max(1, n) - 1) % 7) + 1;
  return "\u25B0".repeat(filled) + "\u25B1".repeat(7 - filled);
}

function esc(text) {
  return String(text).replace(/&/g, "&amp;").replace(/</g, "&lt;").replace(/>/g, "&gt;");
}

async function handleBest(cb) {
  const answer = (text) => tg("answerCallbackQuery", { callback_query_id: cb.id, text, show_alert: false });
  const m = /^bd:([A-Za-z0-9]{10,40})$/.exec(String(cb.data || ""));
  const msg = cb.message;
  if (!m || !msg || !msg.chat || String(msg.chat.id) !== String(process.env.TELEGRAM_CHAT_ID)) {
    await answer("Invalid action.");
    return;
  }
  if (!(await isChatAdmin(cb.from.id))) {
    await answer("Only group admins can do this.");
    return;
  }
  const id = m[1];
  const token = await googleToken();
  const headers = { Authorization: "Bearer " + token, "Content-Type": "application/json" };
  const found = await fetch(FS + "/artworks/" + id, { headers, signal: AbortSignal.timeout(8000) });
  if (found.status === 404) {
    await answer("Logo not found.");
    return;
  }
  if (!found.ok) throw new Error("firestore get " + found.status);
  const f = (await found.json()).fields || {};
  const uid = f.uid && f.uid.stringValue ? f.uid.stringValue : "";
  if (!f.status || f.status.stringValue !== "approved") {
    await answer("Only approved logos can be picked.");
    return;
  }
  if (!/^\d{1,20}$/.test(uid)) {
    await answer("Uploader not found.");
    return;
  }
  if (f.bestOfDay) {
    await answer("This logo already won.");
    return;
  }
  const day = dayKey();
  const by = displayName(cb.from);
  const now = Date.now();
  const lock = await fetch(FS + "/bestOfDay?documentId=" + day, {
    method: "POST",
    headers,
    body: JSON.stringify({
      fields: {
        artworkId: { stringValue: id },
        uid: { stringValue: uid },
        by: { stringValue: by.slice(0, 100) },
        at: { timestampValue: new Date(now).toISOString() }
      }
    }),
    signal: AbortSignal.timeout(8000)
  });
  if (lock.status === 409) {
    await answer("Today's winner is already chosen.");
    return;
  }
  if (!lock.ok) throw new Error("firestore lock " + lock.status);
  let credits = 5;
  let wins = 1;
  let streak = 1;
  let best = 1;
  try {
    const prev = await fetch(FS + "/bonusUploads/" + uid, { headers, signal: AbortSignal.timeout(8000) });
    let old = {};
    if (prev.ok) old = (await prev.json()).fields || {};
    else if (prev.status !== 404) throw new Error("firestore bonus get " + prev.status);
    const num = (field) => (field && field.integerValue ? Math.max(0, parseInt(field.integerValue, 10) || 0) : 0);
    const lastDay = old.lastDay && old.lastDay.stringValue ? old.lastDay.stringValue : "";
    streak = lastDay === dayKey(-1) ? num(old.streak) + 1 : 1;
    best = Math.max(num(old.bestStreak), streak);
    const commit = await fetch(FS + ":commit", {
      method: "POST",
      headers,
      body: JSON.stringify({
        writes: [{
          update: {
            name: "projects/" + PROJECT_ID + "/databases/(default)/documents/bonusUploads/" + uid,
            fields: {
              streak: { integerValue: String(streak) },
              bestStreak: { integerValue: String(best) },
              lastDay: { stringValue: day },
              lastArtworkId: { stringValue: id }
            }
          },
          updateMask: { fieldPaths: ["streak", "bestStreak", "lastDay", "lastArtworkId"] },
          updateTransforms: [
            { fieldPath: "credits", increment: { integerValue: "5" } },
            { fieldPath: "wins", increment: { integerValue: "1" } }
          ]
        }]
      }),
      signal: AbortSignal.timeout(8000)
    });
    if (!commit.ok) throw new Error("firestore bonus " + commit.status);
    const done = await commit.json();
    const tr = done.writeResults && done.writeResults[0] && done.writeResults[0].transformResults ? done.writeResults[0].transformResults : [];
    if (tr[0] && tr[0].integerValue !== undefined) credits = parseInt(tr[0].integerValue, 10);
    if (tr[1] && tr[1].integerValue !== undefined) wins = parseInt(tr[1].integerValue, 10);
  } catch (error) {
    await fetch(FS + "/bestOfDay/" + day, { method: "DELETE", headers, signal: AbortSignal.timeout(8000) }).catch(() => {});
    throw error;
  }
  await fetch(FS + "/artworks/" + id + "?updateMask.fieldPaths=bestOfDay&currentDocument.exists=true", {
    method: "PATCH",
    headers,
    body: JSON.stringify({ fields: { bestOfDay: { stringValue: day } } }),
    signal: AbortSignal.timeout(8000)
  }).catch(() => {});
  await answer("Best of the Day awarded.");
  const uname = String(f.uname && f.uname.stringValue ? f.uname.stringValue : "user").slice(0, 60);
  const artist = String(f.artist && f.artist.stringValue ? f.artist.stringValue : "-").slice(0, 120);
  try {
    await tg("sendMessage", {
      chat_id: msg.chat.id,
      parse_mode: "HTML",
      text: "\uD83C\uDFC6 <b>Best Logo of the Day</b>\n\n" +
        '<a href="tg://user?id=' + uid + '">' + esc(uname) + "</a> wins with <code>" + esc(artist) + "</code>.\n\n" +
        "\uD83D\uDD25 <b>Win streak: " + streak + (streak === 1 ? " day" : " days") + "</b>\n" +
        "<code>" + streakBar(streak) + "</code>\n" +
        "Best streak: " + best + " \u00B7 Total wins: " + wins + "\n\n" +
        "\uD83C\uDF81 <b>+5 logo uploads</b> added \u00B7 Balance: " + credits + "\n" +
        "Bonus uploads never expire until used.\n\nCongratulations!",
      reply_parameters: { message_id: msg.message_id, allow_sending_without_reply: true }
    });
  } catch (error) {}
  try {
    const original = String(msg.caption !== undefined ? msg.caption : msg.text || "");
    const suffix = "\uD83C\uDFC6 Best of the Day (" + by + ")";
    const body = { chat_id: msg.chat.id, message_id: msg.message_id, reply_markup: { inline_keyboard: [] } };
    if (msg.caption !== undefined) await tg("editMessageCaption", Object.assign(body, { caption: original + "\n\n" + suffix, caption_entities: msg.caption_entities }));
    else await tg("editMessageText", Object.assign(body, { text: original + "\n\n" + suffix, entities: msg.entities }));
  } catch (error) {}
}

async function isChatAdmin(userId) {
  const member = await tg("getChatMember", { chat_id: process.env.TELEGRAM_CHAT_ID, user_id: userId });
  if (!member.ok) return false;
  const status = member.result.status;
  return status === "creator" || status === "administrator";
}

function displayName(from) {
  return [from.first_name, from.username ? "@" + from.username : ""].filter(Boolean).join(" ");
}

function maintenancePanel(state) {
  const text = (state.on
    ? "\uD83D\uDEE0 Zenith Canvas server: STOPPED\nVisitors only see the maintenance page. Admins can still use the website."
    : "\uD83D\uDEE0 Zenith Canvas server: RUNNING\nVisitors can use the website normally.") +
    (state.by ? "\n\nLast change: " + state.by : "") +
    (state.bucketOk === false ? "\n\n\u26A0\uFE0F Storage bucket visibility failed to update." : "");
  const button = state.on
    ? { text: "\u2705 Start server", callback_data: "mt:off" }
    : { text: "\u26D4 Stop server", callback_data: "mt:on" };
  return { text, reply_markup: { inline_keyboard: [[button]] } };
}

async function handleMaintenanceCommand(msg) {
  const m = /^\/maintenance(?:@\w+)?(?:\s+(on|off))?(?:\s+([\s\S]{1,200}))?$/i.exec(String(msg.text || "").trim());
  if (!m || !msg.from || !msg.chat) return;
  if (!(await isChatAdmin(msg.from.id))) {
    await tg("sendMessage", Object.assign({ chat_id: msg.chat.id, text: "Only group admins can use this command." }, msg.message_thread_id ? { message_thread_id: msg.message_thread_id } : {}));
    return;
  }
  try {
    const state = m[1]
      ? await setMaintenance(m[1].toLowerCase() === "on", m[2] || "", displayName(msg.from))
      : await getMaintenance(true);
    await tg("sendMessage", Object.assign({ chat_id: msg.chat.id }, msg.message_thread_id ? { message_thread_id: msg.message_thread_id } : {}, maintenancePanel(state)));
  } catch (error) {
    await tg("sendMessage", Object.assign({ chat_id: msg.chat.id, text: "Failed to update server status." }, msg.message_thread_id ? { message_thread_id: msg.message_thread_id } : {}));
  }
}

async function handleTestUserCommand(msg) {
  const m = /^\/testuser(?:@\w+)?(?:\s+(on|off))?\s*$/i.exec(String(msg.text || "").trim());
  if (!m || !msg.from || !msg.chat) return;
  const extra = msg.message_thread_id ? { message_thread_id: msg.message_thread_id } : {};
  if (!(await isChatAdmin(msg.from.id))) {
    await tg("sendMessage", Object.assign({ chat_id: msg.chat.id, text: "Only group admins can use this command." }, extra));
    return;
  }
  try {
    const was = await isTestUser(msg.from.id);
    const on = m[1] ? m[1].toLowerCase() === "on" : !was;
    await setTestUser(msg.from.id, on);
    const text = on
      ? "\uD83E\uDDEA Test mode: ON\nThe website now treats you as a regular user. Reload the website to apply.\n\nSend /testuser off to get admin access back."
      : "\uD83E\uDDEA Test mode: OFF\nThe website treats you as admin again. Reload the website to apply.";
    await tg("sendMessage", Object.assign({ chat_id: msg.chat.id, text }, extra));
  } catch (error) {
    await tg("sendMessage", Object.assign({ chat_id: msg.chat.id, text: "Failed to update test mode." }, extra));
  }
}

function ghVariableRequest(method, path, body) {
  const repo = process.env.GH_REPO;
  const token = process.env.GH_ACTIONS_TOKEN;
  if (!repo || !token) throw new Error("github not configured");
  return fetch("https://api.github.com/repos/" + repo + "/actions/variables" + path, {
    method,
    headers: {
      Authorization: "Bearer " + token,
      Accept: "application/vnd.github+json",
      "X-GitHub-Api-Version": "2022-11-28",
      "Content-Type": "application/json"
    },
    body: body ? JSON.stringify(body) : undefined,
    signal: AbortSignal.timeout(8000)
  });
}

async function getPushNotify() {
  const res = await ghVariableRequest("GET", "/PUSH_NOTIFY");
  if (res.status === 404) return true;
  if (!res.ok) throw new Error("github get " + res.status);
  const json = await res.json();
  return json.value !== "off";
}

async function setPushNotify(on) {
  const body = { name: "PUSH_NOTIFY", value: on ? "on" : "off" };
  let res = await ghVariableRequest("PATCH", "/PUSH_NOTIFY", body);
  if (res.status === 404) res = await ghVariableRequest("POST", "", body);
  if (!res.ok) throw new Error("github set " + res.status);
  return on;
}

async function handlePushNotifyCommand(msg) {
  const m = /^\/pushnotify(?:@\w+)?(?:\s+(on|off))?\s*$/i.exec(String(msg.text || "").trim());
  if (!m || !msg.from || !msg.chat) return;
  const extra = msg.message_thread_id ? { message_thread_id: msg.message_thread_id } : {};
  if (!(await isChatAdmin(msg.from.id))) {
    await tg("sendMessage", Object.assign({ chat_id: msg.chat.id, text: "Only group admins can use this command." }, extra));
    return;
  }
  try {
    const on = m[1] ? await setPushNotify(m[1].toLowerCase() === "on") : await getPushNotify();
    const text = on
      ? "\uD83D\uDD14 Push notifications: ON\nEvery push to the repository is sent here.\n\nSend /pushnotify off to mute them."
      : "\uD83D\uDD15 Push notifications: OFF\nBranch pushes are no longer sent here. Tags and other events still are.\n\nSend /pushnotify on to turn them back on.";
    await tg("sendMessage", Object.assign({ chat_id: msg.chat.id, text }, extra));
  } catch (error) {
    await tg("sendMessage", Object.assign({ chat_id: msg.chat.id, text: "Failed to update push notifications." }, extra));
  }
}

async function menuState(userId) {
  const [maint, push, test] = await Promise.all([
    getMaintenance(true).catch(() => null),
    getPushNotify().catch(() => null),
    isTestUser(userId).catch(() => null)
  ]);
  return { maint, push, test };
}

function menuPanel(s) {
  const unknown = "\u2753 Unknown";
  const server = s.maint ? (s.maint.on ? "\uD83D\uDD34 Stopped (maintenance)" : "\uD83D\uDFE2 Running") : unknown;
  const push = s.push === null ? unknown : s.push ? "\uD83D\uDD14 On" : "\uD83D\uDD15 Muted";
  const test = s.test === null ? unknown : s.test ? "\uD83D\uDFE1 On (website treats you as a user)" : "\u26AA Off (you are admin)";
  let text = "\uD83C\uDF9B <b>Zenith Control Panel</b>\n" + "\u2501".repeat(15) + "\n\n" +
    "\uD83D\uDEE0 <b>Canvas server</b>\n" + server + "\n";
  if (s.maint && s.maint.on && s.maint.message) text += "\uD83D\uDCAC " + esc(s.maint.message) + "\n";
  if (s.maint && s.maint.by) text += "<i>Last change: " + esc(s.maint.by) + "</i>\n";
  text += "\n\uD83D\uDCE3 <b>Push alerts</b>\n" + push +
    "\n\n\uD83E\uDDEA <b>Test mode</b> (you)\n" + test +
    "\n\n<i>Tip: /maintenance on &lt;message&gt; sets a custom notice.</i>";
  const keyboard = [
    [
      s.maint && s.maint.on
        ? { text: "\u2705 Start server", callback_data: "mn:srv" }
        : { text: "\u26D4 Stop server", callback_data: "mn:srv" },
      s.push === false
        ? { text: "\uD83D\uDD14 Unmute pushes", callback_data: "mn:push" }
        : { text: "\uD83D\uDD15 Mute pushes", callback_data: "mn:push" }
    ],
    [
      { text: s.test ? "\uD83E\uDDEA Test mode: ON" : "\uD83E\uDDEA Test mode: OFF", callback_data: "mn:test" },
      { text: "\uD83D\uDCD6 Commands", callback_data: "mn:help" }
    ],
    [
      { text: "\uD83D\uDD04 Refresh", callback_data: "mn:ref" },
      { text: "\u2716 Close", callback_data: "mn:x" }
    ]
  ];
  return { text, reply_markup: { inline_keyboard: keyboard } };
}

function menuHelp() {
  const text = "\uD83D\uDCD6 <b>Commands</b>\n" + "\u2501".repeat(15) + "\n\n" +
    "/menu \u2014 open the control panel\n\n" +
    "/maintenance on|off [message] \u2014 stop or start the server, with an optional notice\n\n" +
    "/pushnotify on|off \u2014 mute or unmute push alerts\n\n" +
    "/testuser on|off \u2014 preview the website as a regular user";
  return { text, reply_markup: { inline_keyboard: [[{ text: "\u2B05 Back", callback_data: "mn:back" }]] } };
}

async function handleMenuCommand(msg) {
  if (!/^\/(?:menu|panel)(?:@\w+)?\s*$/i.test(String(msg.text || "").trim()) || !msg.from || !msg.chat) return;
  const extra = msg.message_thread_id ? { message_thread_id: msg.message_thread_id } : {};
  if (!(await isChatAdmin(msg.from.id))) {
    await tg("sendMessage", Object.assign({ chat_id: msg.chat.id, text: "Only group admins can use this command." }, extra));
    return;
  }
  try {
    const panel = menuPanel(await menuState(msg.from.id));
    await tg("sendMessage", Object.assign({ chat_id: msg.chat.id, parse_mode: "HTML", disable_web_page_preview: true }, extra, panel));
  } catch (error) {
    await tg("sendMessage", Object.assign({ chat_id: msg.chat.id, text: "Failed to open the control panel." }, extra));
  }
}

async function handleMenu(cb) {
  const answer = (text) => tg("answerCallbackQuery", { callback_query_id: cb.id, text: text || "", show_alert: false });
  const m = /^mn:(srv|push|test|ref|help|back|x)$/.exec(String(cb.data || ""));
  const msg = cb.message;
  if (!m || !msg || !msg.chat) {
    await answer("Invalid action.");
    return;
  }
  if (!(await isChatAdmin(cb.from.id))) {
    await answer("Only group admins can do this.");
    return;
  }
  const edit = (panel) => tg("editMessageText", Object.assign({
    chat_id: msg.chat.id,
    message_id: msg.message_id,
    parse_mode: "HTML",
    disable_web_page_preview: true
  }, panel));
  const action = m[1];
  if (action === "x") {
    await answer();
    await tg("deleteMessage", { chat_id: msg.chat.id, message_id: msg.message_id });
    return;
  }
  if (action === "help") {
    await answer();
    await edit(menuHelp());
    return;
  }
  let note = "";
  try {
    if (action === "srv") {
      const now = await getMaintenance(true);
      const result = await setMaintenance(!now.on, "", displayName(cb.from));
      note = (now.on ? "Server started." : "Server stopped.") +
        (result.bucketOk ? "" : " Bucket update failed.");
    } else if (action === "push") {
      const now = await getPushNotify();
      await setPushNotify(!now);
      note = now ? "Push alerts muted." : "Push alerts on.";
    } else if (action === "test") {
      const now = await isTestUser(cb.from.id);
      await setTestUser(cb.from.id, !now);
      note = now ? "Test mode off." : "Test mode on. Reload the website.";
    } else if (action === "ref") {
      note = "Refreshed.";
    }
  } catch (error) {
    note = "Something went wrong.";
  }
  await answer(note);
  try {
    await edit(menuPanel(await menuState(cb.from.id)));
  } catch (error) {}
}

async function handleMaintenance(cb) {
  const answer = (text) => tg("answerCallbackQuery", { callback_query_id: cb.id, text, show_alert: false });
  const m = /^mt:(on|off)$/.exec(String(cb.data || ""));
  const msg = cb.message;
  if (!m || !msg) {
    await answer("Invalid action.");
    return;
  }
  if (!(await isChatAdmin(cb.from.id))) {
    await answer("Only group admins can do this.");
    return;
  }
  const on = m[1] === "on";
  const state = await setMaintenance(on, "", displayName(cb.from));
  await answer((on ? "Server stopped." : "Server started.") + (state.bucketOk ? "" : " Bucket update failed."));
  await tg("editMessageText", Object.assign({ chat_id: msg.chat.id, message_id: msg.message_id }, maintenancePanel(state)));
}

module.exports = async (req, res) => {
  res.setHeader("Cache-Control", "no-store");
  if (req.method !== "POST") {
    res.status(405).json({ error: "method_not_allowed" });
    return;
  }
  const needed = ["TELEGRAM_BOT_TOKEN", "TELEGRAM_CHAT_ID", "TELEGRAM_WEBHOOK_SECRET", "FIREBASE_SERVICE_ACCOUNT"];
  if (needed.some((key) => !process.env[key])) {
    res.status(500).json({ error: "not_configured" });
    return;
  }
  if (!secretOk(req)) {
    res.status(401).json({ error: "unauthorized" });
    return;
  }
  const message = req.body && typeof req.body === "object" ? req.body.message : null;
  if (message) {
    try {
      await handleStart(message);
      await handleMaintenanceCommand(message);
      await handleTestUserCommand(message);
      await handlePushNotifyCommand(message);
      await handleMenuCommand(message);
    } catch (error) {
      console.error("webhook message", error);
    }
  }
  const cb = req.body && typeof req.body === "object" ? req.body.callback_query : null;
  if (cb) {
    try {
      const data = String(cb.data || "");
      if (/^mt:(on|off)$/.test(data)) await handleMaintenance(cb);
      else if (/^l[gx]:/.test(data)) await handleLogin(cb);
      else if (/^bd:/.test(data)) await handleBest(cb);
      else if (/^mn:/.test(data)) await handleMenu(cb);
      else await handle(cb);
    } catch (error) {
      console.error("webhook callback", error);
      try {
        await tg("answerCallbackQuery", { callback_query_id: cb.id, text: "A server error occurred." });
      } catch (e) {}
    }
  }
  res.status(200).json({ ok: true });
};