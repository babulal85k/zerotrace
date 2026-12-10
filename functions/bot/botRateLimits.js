"use strict";

const { makeError } = require("../monetization/monetizationService");
const { BOT_STATUS, dateKeyUtc } = require("./botConstants");
const { hashToken } = require("./botValidation");

async function enforceAdminBotQuotas({ firestore, actor, policy, mode = "CREATE", excludeBotId = "" }) {
  const effectiveMaxBots = Number(
    actor?.quotaOverride?.maxBotsPerAdmin ?? policy.maxBotsPerAdminDefault ?? 500
  );
  const effectiveMaxActive = Number(
    actor?.quotaOverride?.maxActiveBots ?? policy.maxActiveBotsDefault ?? 200
  );

  const snap = await firestore
    .collection("bots")
    .where("ownerAdminId", "==", actor.uid)
    .get();

  let totalOwned = 0;
  let activeOwned = 0;
  for (const doc of snap.docs) {
    const b = doc.data() || {};
    const id = b.botId || doc.id;
    if (excludeBotId && id === excludeBotId) continue;
    if (b.status === BOT_STATUS.DELETED) continue;
    totalOwned += 1;
    if (b.status === BOT_STATUS.ACTIVE) {
      activeOwned += 1;
    }
  }

  if (mode === "CREATE" && totalOwned >= effectiveMaxBots) {
    throw makeError(
      `Admin bot creation quota reached (${totalOwned}/${effectiveMaxBots}).`,
      429,
      "BOT_QUOTA_EXCEEDED"
    );
  }

  if ((mode === "CREATE" || mode === "RESUME") && activeOwned >= effectiveMaxActive) {
    throw makeError(
      `Admin active bot limit reached (${activeOwned}/${effectiveMaxActive}).`,
      429,
      "ACTIVE_BOT_QUOTA_EXCEEDED"
    );
  }

  return {
    totalOwned,
    activeOwned,
    effectiveMaxBots,
    effectiveMaxActive,
  };
}

function isWithinQuietHours(quietHours, now = Date.now()) {
  if (!quietHours || !quietHours.enabled) return false;
  const hourUtc = new Date(now).getUTCHours();
  const start = Number(quietHours.startHourUtc ?? 22);
  const end = Number(quietHours.endHourUtc ?? 6);
  if (start === end) return true;
  if (start < end) {
    return hourUtc >= start && hourUtc < end;
  }
  return hourUtc >= start || hourUtc < end;
}

function checkBotLoopSafety({ bot, config, policy, triggerContext = {} }) {
  const botId = bot.botId;
  const senderId = String(triggerContext.senderId || "");
  const senderType = String(triggerContext.senderType || "HUMAN").toUpperCase();
  const hopCount = Number(triggerContext.loopHopCount || 0);

  if (senderId && senderId === botId) {
    return { allowed: false, reason: "SELF_TRIGGER_BLOCKED" };
  }

  if (senderType === "BOT") {
    const allowBotMessages = Boolean(config?.allowBotMessages) && Boolean(policy?.allowBotToBotDefault || config?.allowBotMessages);
    if (!allowBotMessages) {
      return { allowed: false, reason: "BOT_TO_BOT_DISABLED" };
    }
    const maxHops = Math.min(
      Number(config?.botLoopMaxHops ?? policy?.maxBotLoopHops ?? 2),
      Number(policy?.maxBotLoopHops ?? 2)
    );
    if (hopCount >= maxHops) {
      return { allowed: false, reason: "BOT_LOOP_MAX_HOPS_EXCEEDED" };
    }
  }

  return { allowed: true, reason: "OK", nextHopCount: senderType === "BOT" ? hopCount + 1 : 1 };
}

async function checkAndConsumeBotRateLimit({
  firestore,
  bot,
  config,
  policy,
  now = Date.now(),
}) {
  const botId = bot.botId;
  const cooldownMs = Math.max(0, Number(config?.cooldownSeconds ?? policy?.defaultCooldownSeconds ?? 5)) * 1000;
  const maxPerMinute = Math.min(
    Number(config?.maximumResponsesPerWindow ?? policy?.maxMessagesPerMinutePerBot ?? 30),
    Number(policy?.maxMessagesPerMinutePerBot ?? 30)
  );
  const maxPerHour = Number(policy?.maxMessagesPerHourPerBot ?? 500);

  const stateRef = firestore.doc(`botRateLimits/${botId}`);
  const snap = await stateRef.get();
  const state = snap.exists ? snap.data() || {} : {};

  const lastMessageAt = Number(state.lastMessageAt || 0);
  if (cooldownMs > 0 && lastMessageAt > 0 && now - lastMessageAt < cooldownMs) {
    const retryAfterMs = cooldownMs - (now - lastMessageAt);
    return {
      allowed: false,
      reason: "BOT_COOLDOWN_ACTIVE",
      retryAfterMs,
    };
  }

  const oneMinuteAgo = now - 60_000;
  const oneHourAgo = now - 3600_000;
  const minuteWindow = (Array.isArray(state.minuteTimestamps) ? state.minuteTimestamps : [])
    .filter((ts) => Number(ts) > oneMinuteAgo);
  const hourWindow = (Array.isArray(state.hourTimestamps) ? state.hourTimestamps : [])
    .filter((ts) => Number(ts) > oneHourAgo);

  if (minuteWindow.length >= maxPerMinute) {
    return {
      allowed: false,
      reason: "BOT_PER_MINUTE_LIMIT_EXCEEDED",
      retryAfterMs: Math.max(1000, 60_000 - (now - minuteWindow[0])),
    };
  }

  if (hourWindow.length >= maxPerHour) {
    return {
      allowed: false,
      reason: "BOT_PER_HOUR_LIMIT_EXCEEDED",
      retryAfterMs: Math.max(5000, 3600_000 - (now - hourWindow[0])),
    };
  }

  minuteWindow.push(now);
  hourWindow.push(now);

  await stateRef.set({
    botId,
    date: dateKeyUtc(now),
    lastMessageAt: now,
    minuteTimestamps: minuteWindow,
    hourTimestamps: hourWindow,
    updatedAt: now,
  });

  return {
    allowed: true,
    reason: "OK",
    remainingMinute: Math.max(0, maxPerMinute - minuteWindow.length),
    remainingHour: Math.max(0, maxPerHour - hourWindow.length),
  };
}

async function claimEventDeduplication({ firestore, botId, eventKey, now = Date.now(), ttlMs = 300_000 }) {
  const cleanEventKey = String(eventKey || "").trim();
  if (!cleanEventKey) return { claimed: true };
  const dedupId = hashToken(`${botId}:${cleanEventKey}`);
  const ref = firestore.doc(`botDeduplication/${dedupId}`);
  const snap = await ref.get();
  if (snap.exists) {
    const data = snap.data() || {};
    if (Number(data.expiresAt || 0) > now) {
      return { claimed: false, dedupId };
    }
  }
  await ref.set({
    dedupId,
    botId,
    eventKey: cleanEventKey.slice(0, 128),
    createdAt: now,
    expiresAt: now + ttlMs,
  });
  return { claimed: true, dedupId };
}

async function checkUserRateLimit({ firestore, scope, uid, maxCount = 20, windowMs = 3600_000, now = Date.now() }) {
  const key = hashToken(`${scope}:${uid}`);
  const ref = firestore.doc(`botRateLimits/user_${key}`);
  const snap = await ref.get();
  const data = snap.exists ? snap.data() || {} : {};
  const cutoff = now - windowMs;
  const timestamps = (Array.isArray(data.timestamps) ? data.timestamps : []).filter((ts) => Number(ts) > cutoff);
  if (timestamps.length >= maxCount) {
    throw makeError(
      `Rate limit exceeded for ${scope}. Please wait before trying again.`,
      429,
      "RATE_LIMIT_EXCEEDED"
    );
  }
  timestamps.push(now);
  await ref.set({
    scope,
    uid,
    timestamps,
    updatedAt: now,
  });
  return { remaining: Math.max(0, maxCount - timestamps.length) };
}

module.exports = {
  enforceAdminBotQuotas,
  isWithinQuietHours,
  checkBotLoopSafety,
  checkAndConsumeBotRateLimit,
  claimEventDeduplication,
  checkUserRateLimit,
};
