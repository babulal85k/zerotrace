"use strict";

const crypto = require("crypto");
const { makeError } = require("../monetization/monetizationService");
const {
  ACTION_TYPES,
  BOT_STATUS,
  BOT_TYPES,
  GROUP_STATUS,
  MENTION_BEHAVIORS,
  TRIGGER_TYPES,
} = require("./botConstants");
const { assertActiveAdminActor, getGlobalBotPolicy } = require("./botAdmin");
const { incrementBotUsage, writeBotAuditLog } = require("./botAudit");
const { assertCanAccessBot } = require("./botConfiguration");
const {
  checkAndConsumeBotRateLimit,
  checkBotLoopSafety,
  claimEventDeduplication,
  isWithinQuietHours,
} = require("./botRateLimits");
const { assertNoScriptContent, claimIdempotencyKey, defaultBotConfiguration, saveIdempotencyResult } = require("./botValidation");
const { deliverGroupMessageFanout } = require("./groupRelayHelper");

function matchesKeywordRule(rule, text) {
  if (!rule || rule.enabled === false) return false;
  const needle = String(rule.keyword || "").toLowerCase();
  const hay = String(text || "").toLowerCase();
  if (!needle || !hay) return false;
  switch (rule.matchMode) {
    case "EXACT":
      return hay.trim() === needle;
    case "PREFIX":
      return hay.trim().startsWith(needle);
    case "CONTAINS":
    default:
      return hay.includes(needle);
  }
}

function interpolateTemplate(template, { group, bot, triggerContext = {} }) {
  const safeName = String(triggerContext.memberName || triggerContext.senderName || "Member");
  const safeGroup = String(group?.name || "ZeroTrace Group");
  const safeBot = String(bot?.displayName || "Bot");
  const count = String(group?.memberCount || 1);
  return String(template || "")
    .replace(/\{\{\s*memberName\s*\}\}/gi, safeName)
    .replace(/\{\{\s*groupName\s*\}\}/gi, safeGroup)
    .replace(/\{\{\s*botName\s*\}\}/gi, safeBot)
    .replace(/\{\{\s*memberCount\s*\}\}/gi, count)
    .slice(0, 4000);
}

function resolveControlledActionText({ bot, config, group, triggerType, triggerContext = {}, actionType, explicitText = "", templateKey = "" }) {
  const chosenAction = actionType || ACTION_TYPES.SEND_CONFIGURED_RESPONSE;
  if (!Object.values(ACTION_TYPES).includes(chosenAction)) {
    throw makeError(`Unsupported bot action type: ${chosenAction}`, 400, "UNSUPPORTED_BOT_ACTION");
  }

  switch (chosenAction) {
    case ACTION_TYPES.SEND_TEXT: {
      const clean = String(explicitText || "").trim();
      assertNoScriptContent(clean, "messageText");
      if (!clean) {
        throw makeError("Message text is required for SEND_TEXT.", 400, "EMPTY_BOT_MESSAGE");
      }
      return clean.slice(0, 4000);
    }

    case ACTION_TYPES.SEND_WELCOME_MESSAGE: {
      const tpl = config.welcomeMessage || config.responseTemplates?.welcome || `Welcome to ${group.name}, {{memberName}}!`;
      return interpolateTemplate(tpl, { group, bot, triggerContext });
    }

    case ACTION_TYPES.SEND_GROUP_INFORMATION: {
      const desc = group.description ? `\n${group.description}` : "";
      return `${group.name} (${group.memberCount || 1} members)${desc}`.slice(0, 4000);
    }

    case ACTION_TYPES.ADMIN_APPROVED_CUSTOM_ACTION: {
      const key = String(templateKey || triggerContext.templateKey || "custom").trim();
      const tpl = config.responseTemplates?.[key];
      if (!tpl) return "";
      return interpolateTemplate(tpl, { group, bot, triggerContext });
    }

    case ACTION_TYPES.SEND_CONFIGURED_RESPONSE:
    default: {
      if (triggerType === TRIGGER_TYPES.KEYWORD_MATCH && triggerContext.matchedRule?.response) {
        return interpolateTemplate(triggerContext.matchedRule.response, { group, bot, triggerContext });
      }
      if (triggerType === TRIGGER_TYPES.BOT_MENTIONED) {
        if (config.mentionBehavior === MENTION_BEHAVIORS.IGNORE) return "";
        if (config.mentionBehavior === MENTION_BEHAVIORS.SEND_GROUP_INFO) {
          return `${group.name} (${group.memberCount || 1} members)`;
        }
        const tpl = config.responseTemplates?.mention || config.responseTemplates?.default || `${bot.displayName} here.`;
        return interpolateTemplate(tpl, { group, bot, triggerContext });
      }
      const key = templateKey || triggerContext.templateKey || "default";
      const tpl = config.responseTemplates?.[key] || config.responseTemplates?.default || "";
      return tpl ? interpolateTemplate(tpl, { group, bot, triggerContext }) : "";
    }
  }
}

async function emitServerBotGroupMessage({
  firestore,
  rtdb,
  bot,
  group,
  text,
  replyToMessageId = "",
  replySenderName = "",
  replyPreview = "",
  loopHopCount = 1,
  now = Date.now(),
}) {
  const msgId = `bmsg_${now}_${crypto.randomBytes(5).toString("hex")}`;
  const messageDoc = {
    id: msgId,
    groupId: group.groupId,
    conversationId: group.groupId,
    isGroup: true,
    senderId: bot.botId,
    senderDisplayName: bot.displayName,
    senderName: bot.displayName,
    senderHandle: `@${bot.username}`,
    senderType: "BOT",
    botId: bot.botId,
    botOwnerAdminId: bot.ownerAdminId,
    type: "TEXT",
    content: text,
    timestamp: now,
    isAnnouncement: false,
    replyToMessageId: String(replyToMessageId || ""),
    replySenderName: String(replySenderName || ""),
    replyPreview: String(replyPreview || ""),
    replyType: replyToMessageId ? "TEXT" : "",
    loopHopCount,
    deletedForEveryone: false,
    reactions: {},
  };

  await firestore.doc(`groups/${group.groupId}/messages/${msgId}`).set(messageDoc);
  await firestore.doc(`groups/${group.groupId}`).set({
    ...group,
    lastMessageText: `${bot.displayName}: ${text}`.slice(0, 180),
    lastMessageAt: now,
    updatedAt: now,
  });

  const fanout = await deliverGroupMessageFanout({
    firestore,
    rtdb,
    group,
    messageDoc,
    now,
  });

  return { message: messageDoc, deliveredCount: fanout.deliveredCount };
}

async function sendManualBotMessage({
  firestore,
  rtdb,
  actor,
  botId,
  groupId,
  text = "",
  actionType = ACTION_TYPES.SEND_TEXT,
  templateKey = "",
  replyToMessageId = "",
  idempotencyKey = "",
  requestId = "",
  now = Date.now(),
}) {
  assertActiveAdminActor(actor);
  const cleanBotId = String(botId || "").trim();
  const cleanGroupId = String(groupId || "").trim();
  if (!cleanBotId || !cleanGroupId) {
    throw makeError("botId and groupId are required.", 400, "MISSING_BOT_OR_GROUP");
  }

  const idem = await claimIdempotencyKey({
    firestore,
    scope: `manualSend:${cleanBotId}:${cleanGroupId}`,
    actorUid: actor.uid,
    idempotencyKey,
    now,
  });
  if (!idem.claimed && idem.cachedResult) {
    return idem.cachedResult;
  }

  const botSnap = await firestore.doc(`bots/${cleanBotId}`).get();
  if (!botSnap.exists) throw makeError("Bot not found.", 404, "BOT_NOT_FOUND");
  const bot = botSnap.data() || {};
  assertCanAccessBot(actor, bot);

  if (bot.status !== BOT_STATUS.ACTIVE) {
    throw makeError(`Bot cannot send messages while status is ${bot.status}.`, 409, "BOT_NOT_ACTIVE");
  }

  const groupSnap = await firestore.doc(`groups/${cleanGroupId}`).get();
  if (!groupSnap.exists || groupSnap.data()?.status === GROUP_STATUS.DELETED) {
    throw makeError("Group not found.", 404, "GROUP_NOT_FOUND");
  }
  const group = groupSnap.data() || {};
  if (!group.settings?.botsEnabled) {
    throw makeError("Bots are disabled in this group.", 403, "GROUP_BOTS_DISABLED");
  }

  const botMemberSnap = await firestore.doc(`groups/${cleanGroupId}/botMembers/${cleanBotId}`).get();
  if (!botMemberSnap.exists || botMemberSnap.data()?.status !== "ACTIVE") {
    throw makeError("Bot is not an active member of the target group.", 403, "BOT_NOT_IN_GROUP");
  }

  const cfgSnap = await firestore.doc(`bots/${cleanBotId}/configuration/default`).get();
  const config = cfgSnap.exists
    ? { ...defaultBotConfiguration(bot.botType), ...(cfgSnap.data() || {}) }
    : defaultBotConfiguration(bot.botType);

  if (Array.isArray(config.allowedGroupIds) && config.allowedGroupIds.length > 0 && !config.allowedGroupIds.includes(cleanGroupId)) {
    throw makeError("Target group is not in this bot's allowedGroupIds.", 403, "GROUP_NOT_ALLOWED_FOR_BOT");
  }

  const policy = await getGlobalBotPolicy({ firestore });
  const rateCheck = await checkAndConsumeBotRateLimit({ firestore, bot, config, policy, now });
  if (!rateCheck.allowed) {
    await incrementBotUsage({ firestore, botId: cleanBotId, ownerAdminId: bot.ownerAdminId, increments: { rateLimitCount: 1 }, now });
    throw makeError(`Bot rate limited (${rateCheck.reason}).`, 429, rateCheck.reason);
  }

  const resolvedText = resolveControlledActionText({
    bot,
    config,
    group,
    triggerType: TRIGGER_TYPES.ADMIN_COMMAND,
    actionType,
    explicitText: text,
    templateKey,
  });

  if (!resolvedText) {
    throw makeError("Resolved bot message is empty.", 400, "EMPTY_BOT_MESSAGE");
  }

  const delivered = await emitServerBotGroupMessage({
    firestore,
    rtdb,
    bot,
    group,
    text: resolvedText,
    replyToMessageId,
    loopHopCount: 1,
    now,
  });

  await incrementBotUsage({
    firestore,
    botId: cleanBotId,
    ownerAdminId: bot.ownerAdminId,
    increments: { messageCount: 1, responseCount: 1 },
    now,
  });

  await writeBotAuditLog({
    firestore,
    actorUid: actor.uid,
    actorRole: actor.role,
    action: "BOT_MANUAL_MESSAGE_SENT",
    botId: cleanBotId,
    ownerAdminId: bot.ownerAdminId,
    groupId: cleanGroupId,
    requestId,
    metadata: { actionType, messageId: delivered.message.id, deliveredCount: delivered.deliveredCount },
    now,
  });

  const result = {
    sent: true,
    message: delivered.message,
    deliveredCount: delivered.deliveredCount,
  };
  await saveIdempotencyResult({ firestore, keyHash: idem.keyHash, result, now });
  return result;
}

async function executeBotAction({
  firestore,
  rtdb,
  bot,
  config,
  policy,
  group,
  triggerType,
  triggerContext = {},
  actionType,
  payload = {},
  now = Date.now(),
}) {
  if (!bot || bot.status !== BOT_STATUS.ACTIVE) {
    return { executed: false, reason: "BOT_NOT_ACTIVE" };
  }
  if (!config || config.enabled === false) {
    return { executed: false, reason: "BOT_CONFIG_DISABLED" };
  }
  if (Array.isArray(config.allowedGroupIds) && config.allowedGroupIds.length > 0 && !config.allowedGroupIds.includes(group.groupId)) {
    return { executed: false, reason: "GROUP_NOT_ALLOWED" };
  }
  if (isWithinQuietHours(config.quietHours, now)) {
    return { executed: false, reason: "QUIET_HOURS_ACTIVE" };
  }

  const loop = checkBotLoopSafety({ bot, config, policy, triggerContext });
  if (!loop.allowed) {
    await writeBotAuditLog({
      firestore,
      actorUid: bot.ownerAdminId,
      actorRole: "system",
      action: "BOT_TRIGGER_BLOCKED",
      botId: bot.botId,
      ownerAdminId: bot.ownerAdminId,
      groupId: group.groupId,
      outcome: "BLOCKED",
      metadata: { reason: loop.reason, triggerType },
      now,
    });
    return { executed: false, reason: loop.reason };
  }

  const eventKey = triggerContext.eventId ? `${triggerType}:${triggerContext.eventId}` : "";
  if (eventKey) {
    const dedup = await claimEventDeduplication({ firestore, botId: bot.botId, eventKey, now });
    if (!dedup.claimed) {
      return { executed: false, reason: "DUPLICATE_EVENT" };
    }
  }

  const rateCheck = await checkAndConsumeBotRateLimit({ firestore, bot, config, policy, now });
  if (!rateCheck.allowed) {
    await incrementBotUsage({ firestore, botId: bot.botId, ownerAdminId: bot.ownerAdminId, increments: { rateLimitCount: 1 }, now });
    return { executed: false, reason: rateCheck.reason };
  }

  const text = resolveControlledActionText({
    bot,
    config,
    group,
    triggerType,
    triggerContext,
    actionType,
    explicitText: payload.text || "",
    templateKey: payload.templateKey || "",
  });

  if (!text) {
    return { executed: false, reason: "EMPTY_ACTION_OUTPUT" };
  }

  const delivered = await emitServerBotGroupMessage({
    firestore,
    rtdb,
    bot,
    group,
    text,
    replyToMessageId: triggerContext.messageId || "",
    replySenderName: triggerContext.senderName || "",
    replyPreview: String(triggerContext.messageText || "").slice(0, 120),
    loopHopCount: loop.nextHopCount,
    now,
  });

  await incrementBotUsage({
    firestore,
    botId: bot.botId,
    ownerAdminId: bot.ownerAdminId,
    increments: { triggerCount: 1, messageCount: 1, responseCount: 1 },
    now,
  });

  await writeBotAuditLog({
    firestore,
    actorUid: bot.ownerAdminId,
    actorRole: "system",
    action: "BOT_AUTOMATIC_RESPONSE_SENT",
    botId: bot.botId,
    ownerAdminId: bot.ownerAdminId,
    groupId: group.groupId,
    metadata: { triggerType, actionType, messageId: delivered.message.id },
    now,
  });

  return {
    executed: true,
    botId: bot.botId,
    message: delivered.message,
    deliveredCount: delivered.deliveredCount,
  };
}

async function processBotTrigger({
  firestore,
  rtdb,
  actor = null,
  groupId,
  triggerType,
  triggerContext = {},
  targetBotId = "",
  now = Date.now(),
}) {
  const cleanGroupId = String(groupId || "").trim();
  const cleanTrigger = String(triggerType || "").trim().toUpperCase();
  if (!cleanGroupId || !Object.values(TRIGGER_TYPES).includes(cleanTrigger)) {
    throw makeError("Valid groupId and triggerType are required.", 400, "INVALID_TRIGGER_INPUT");
  }

  const policy = await getGlobalBotPolicy({ firestore });
  if (cleanTrigger === TRIGGER_TYPES.SCHEDULED_EVENT && !policy.scheduledTriggersEnabled) {
    throw makeError("Scheduled bot triggers are disabled by Super Admin.", 403, "SCHEDULED_TRIGGERS_DISABLED");
  }

  const groupSnap = await firestore.doc(`groups/${cleanGroupId}`).get();
  if (!groupSnap.exists || groupSnap.data()?.status === GROUP_STATUS.DELETED) {
    return { results: [], skippedReason: "GROUP_NOT_FOUND" };
  }
  const group = groupSnap.data() || {};
  if (!group.settings?.botsEnabled) {
    return { results: [], skippedReason: "GROUP_BOTS_DISABLED" };
  }

  const botMembersSnap = await firestore.collection(`groups/${cleanGroupId}/botMembers`).get();
  const results = [];

  for (const bmDoc of botMembersSnap.docs) {
    const bm = bmDoc.data() || {};
    const botId = bm.botId || bmDoc.id;
    if (bm.status !== "ACTIVE") continue;
    if (targetBotId && botId !== targetBotId) continue;

    const botSnap = await firestore.doc(`bots/${botId}`).get();
    if (!botSnap.exists) continue;
    const bot = botSnap.data() || {};
    if (bot.status !== BOT_STATUS.ACTIVE) continue;
    if (bot.botType !== BOT_TYPES.AUTOMATIC && cleanTrigger !== TRIGGER_TYPES.ADMIN_COMMAND) {
      continue;
    }

    if (cleanTrigger === TRIGGER_TYPES.ADMIN_COMMAND && actor) {
      if (!actor.isSuperAdmin && bot.ownerAdminId !== actor.uid) continue;
    }

    const cfgSnap = await firestore.doc(`bots/${botId}/configuration/default`).get();
    const config = cfgSnap.exists
      ? { ...defaultBotConfiguration(bot.botType), ...(cfgSnap.data() || {}) }
      : defaultBotConfiguration(bot.botType);

    if (!Array.isArray(config.enabledTriggers) || !config.enabledTriggers.includes(cleanTrigger)) {
      continue;
    }

    let actionType = ACTION_TYPES.SEND_CONFIGURED_RESPONSE;
    const ctx = { ...triggerContext };

    if (cleanTrigger === TRIGGER_TYPES.KEYWORD_MATCH) {
      const matched = (config.keywordRules || []).find((r) => matchesKeywordRule(r, ctx.messageText));
      if (!matched) continue;
      ctx.matchedRule = matched;
    } else if (cleanTrigger === TRIGGER_TYPES.BOT_MENTIONED) {
      const lowerText = String(ctx.messageText || "").toLowerCase();
      const mentionToken = `@${String(bot.usernameLower || "").toLowerCase()}`;
      const mentionedExplicitly = Array.isArray(ctx.mentionedBotIds) && ctx.mentionedBotIds.includes(botId);
      if (!mentionedExplicitly && (!mentionToken || !lowerText.includes(mentionToken))) {
        continue;
      }
    } else if (cleanTrigger === TRIGGER_TYPES.NEW_MEMBER_JOINED) {
      actionType = ACTION_TYPES.SEND_WELCOME_MESSAGE;
    }

    const out = await executeBotAction({
      firestore,
      rtdb,
      bot,
      config,
      policy,
      group,
      triggerType: cleanTrigger,
      triggerContext: ctx,
      actionType,
      now,
    });
    results.push({ botId, ...out });
  }

  return { results };
}

async function getBotActivity({ firestore, actor, botId, limit = 50 }) {
  assertActiveAdminActor(actor);
  const cleanBotId = String(botId || "").trim();
  const botSnap = await firestore.doc(`bots/${cleanBotId}`).get();
  if (!botSnap.exists) throw makeError("Bot not found.", 404, "BOT_NOT_FOUND");
  assertCanAccessBot(actor, botSnap.data());

  const logsSnap = await firestore
    .collection("botAuditLogs")
    .where("botId", "==", cleanBotId)
    .get();
  const logs = logsSnap.docs
    .map((d) => d.data() || {})
    .sort((a, b) => Number(b.timestamp || 0) - Number(a.timestamp || 0))
    .slice(0, Math.min(100, Math.max(1, Number(limit || 50))));

  return { botId: cleanBotId, logs };
}

module.exports = {
  matchesKeywordRule,
  resolveControlledActionText,
  sendManualBotMessage,
  executeBotAction,
  processBotTrigger,
  getBotActivity,
};
