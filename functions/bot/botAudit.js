"use strict";

const crypto = require("crypto");
const { dateKeyUtc } = require("./botConstants");

const REDACTED_KEYS = new Set([
  "content",
  "message",
  "text",
  "body",
  "password",
  "token",
  "secret",
  "mediaBase64",
  "privateKey",
]);

function sanitizeMetadata(metadata = {}) {
  if (!metadata || typeof metadata !== "object" || Array.isArray(metadata)) {
    return {};
  }
  const clean = {};
  for (const [key, value] of Object.entries(metadata)) {
    if (REDACTED_KEYS.has(key)) continue;
    if (value === undefined || value === null) continue;
    if (typeof value === "string") {
      clean[key] = value.slice(0, 180);
    } else if (typeof value === "number" || typeof value === "boolean") {
      clean[key] = value;
    } else if (Array.isArray(value)) {
      clean[key] = value.slice(0, 20).map((v) => String(v).slice(0, 64));
    }
  }
  return clean;
}

async function writeBotAuditLog({
  firestore,
  actorUid,
  actorRole,
  action,
  botId = "",
  ownerAdminId = "",
  groupId = "",
  jobId = "",
  outcome = "SUCCESS",
  requestId = "",
  metadata = {},
  now = Date.now(),
}) {
  if (!firestore) return null;
  const logId = `blog_${now}_${crypto.randomBytes(5).toString("hex")}`;
  const entry = {
    logId,
    actorUid: String(actorUid || ""),
    actorRole: String(actorRole || "user"),
    action: String(action || "UNKNOWN"),
    botId: String(botId || ""),
    ownerAdminId: String(ownerAdminId || ""),
    groupId: String(groupId || ""),
    jobId: String(jobId || ""),
    timestamp: now,
    outcome: String(outcome || "SUCCESS"),
    requestId: String(requestId || `req_${now}_${crypto.randomBytes(3).toString("hex")}`),
    metadata: sanitizeMetadata(metadata),
  };
  await firestore.doc(`botAuditLogs/${logId}`).set(entry);
  return entry;
}

async function incrementBotUsage({
  firestore,
  botId,
  ownerAdminId = "",
  increments = {},
  now = Date.now(),
}) {
  if (!firestore || !botId) return null;
  const dateKey = dateKeyUtc(now);
  const ref = firestore.doc(`botUsage/${botId}/daily/${dateKey}`);
  const snap = await ref.get();
  const existing = snap.exists ? snap.data() || {} : {};
  const next = {
    botId,
    ownerAdminId: ownerAdminId || existing.ownerAdminId || "",
    date: dateKey,
    messageCount: Number(existing.messageCount || 0) + Number(increments.messageCount || 0),
    triggerCount: Number(existing.triggerCount || 0) + Number(increments.triggerCount || 0),
    responseCount: Number(existing.responseCount || 0) + Number(increments.responseCount || 0),
    failureCount: Number(existing.failureCount || 0) + Number(increments.failureCount || 0),
    rateLimitCount: Number(existing.rateLimitCount || 0) + Number(increments.rateLimitCount || 0),
    updatedAt: now,
  };
  await ref.set(next);
  return next;
}

module.exports = {
  sanitizeMetadata,
  writeBotAuditLog,
  incrementBotUsage,
};
