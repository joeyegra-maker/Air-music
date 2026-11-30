const crypto = require("crypto");
const { getMaintenance, setMaintenance } = require("./_maintenance");

const PROJECT_ID = "zenith-canvas-17133";
const FS = "https://firestore.googleapis.com/v1/projects/" + PROJECT_ID + "/databases/(default)/documents";
const tokenCache = { value: "", exp: 0 };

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
  const edit = (suffix) => {
    const body = { chat_id: msg.chat.id, message_id: msg.message_id, reply_markup: { inline_keyboard: [] } };
    if (msg.caption !== undefined) return tg("editMessageCaption", Object.assign(body, { caption: original + "\n\n" + suffix }));
    return tg("editMessageText", Object.assign(body, { text: original + "\n\n" + suffix }));
  };
  if (current !== "pending") {
    await answer("Already processed.");
    await edit("Status: " + current);
    return;
  }
  const patch = await fetch(
    FS + "/" + coll + "/" + id + "?updateMask.fieldPaths=status&updateMask.fieldPaths=reviewedBy&currentDocument.exists=true",
    {
      method: "PATCH",
      headers,
      body: JSON.stringify({
        fields: {
          status: { stringValue: approve ? "approved" : "rejected" },
          reviewedBy: { stringValue: by.slice(0, 100) }
        }
      }),
      signal: AbortSignal.timeout(8000)
    }
  );
  if (!patch.ok) throw new Error("firestore patch " + patch.status);
  if (coll === "artworks") {
    await fetch(FS + "/meta/artworks?updateMask.fieldPaths=v", {
      method: "PATCH",
      headers,
      body: JSON.stringify({ fields: { v: { stringValue: String(Date.now()) } } }),
      signal: AbortSignal.timeout(8000)
    }).catch(() => {});
  }
  await answer(approve ? "Canvas approved." : "Canvas rejected.");
  await edit((approve ? "\u2705 Approved by " : "\u274C Rejected by ") + by);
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
    (state.by ? "\n\nLast change: " + state.by : "");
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
  await answer(on ? "Server stopped." : "Server started.");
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
    } catch (error) {}
  }
  const cb = req.body && typeof req.body === "object" ? req.body.callback_query : null;
  if (cb) {
    try {
      const data = String(cb.data || "");
      if (/^mt:(on|off)$/.test(data)) await handleMaintenance(cb);
      else if (/^l[gx]:/.test(data)) await handleLogin(cb);
      else await handle(cb);
    } catch (error) {
      try {
        await tg("answerCallbackQuery", { callback_query_id: cb.id, text: "A server error occurred." });
      } catch (e) {}
    }
  }
  res.status(200).json({ ok: true });
};