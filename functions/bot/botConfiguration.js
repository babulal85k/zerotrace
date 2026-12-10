"use strict";

const { makeError } = require("../monetization/monetizationService");
const { BOT_STATUS } = require("./botConstants");
const { assertActiveAdminActor, getGlobalBotPolicy } = require("./botAdmin");
const { writeBotAuditLog } = require("./botAudit");
const { defaultBotConfiguration, validateAndSanitizeConfiguration } = require("./botValidation");

function assertCanAccessBot(actor, bot) {
  if (!bot || bot.status === BOT_STATUS.DELETED) {
    throw makeError("Bot not found.", 404, "BOT_NOT_FOUND");
  }
  if (actor.isSuperAdmin) return;
  assertActiveAdminActor(actor);
  if (bot.ownerAdminId !== actor.uid) {
    throw makeError("You do not own this bot.", 403, "FORBIDDEN_BOT_OWNERSHIP");
  }
}

async function getBotConfiguration({ firestore, actor, botId }) {
  assertActiveAdminActor(actor);
  const cleanBotId = String(botId || "").trim();
  if (!cleanBotId) throw makeError("botId is required.", 400, "MISSING_BOT_ID");

  const botSnap = await firestore.doc(`bots/${cleanBotId}`).get();
  if (!botSnap.exists) throw makeError("Bot not found.", 404, "BOT_NOT_FOUND");
  const bot = botSnap.data() || {};
  assertCanAccessBot(actor, bot);

  const cfgSnap = await firestore.doc(`bots/${cleanBotId}/configuration/default`).get();
  const configuration = cfgSnap.exists
    ? { ...defaultBotConfiguration(bot.botType), ...(cfgSnap.data() || {}) }
    : defaultBotConfiguration(bot.botType);

  return {
    botId: cleanBotId,
    configurationVersion: Number(bot.configurationVersion || 1),
    configuration,
  };
}

async function updateBotConfiguration({
  firestore,
  actor,
  botId,
  configuration: rawConfig,
  requestId = "",
  now = Date.now(),
}) {
  assertActiveAdminActor(actor);
  const cleanBotId = String(botId || "").trim();
  if (!cleanBotId) throw makeError("botId is required.", 400, "MISSING_BOT_ID");
  if (!rawConfig || typeof rawConfig !== "object") {
    throw makeError("configuration object is required.", 400, "MISSING_CONFIGURATION");
  }

  const botRef = firestore.doc(`bots/${cleanBotId}`);
  const botSnap = await botRef.get();
  if (!botSnap.exists) throw makeError("Bot not found.", 404, "BOT_NOT_FOUND");
  const bot = botSnap.data() || {};
  assertCanAccessBot(actor, bot);

  if (bot.status === BOT_STATUS.DELETION_PENDING) {
    throw makeError("Cannot update configuration while bot deletion is pending.", 409, "BOT_DELETION_PENDING");
  }

  const policy = await getGlobalBotPolicy({ firestore });
  const cfgRef = firestore.doc(`bots/${cleanBotId}/configuration/default`);
  const existingCfgSnap = await cfgRef.get();
  const existingCfg = existingCfgSnap.exists
    ? existingCfgSnap.data() || {}
    : defaultBotConfiguration(bot.botType);

  const sanitized = validateAndSanitizeConfiguration(rawConfig, existingCfg, policy);
  const nextVersion = Number(bot.configurationVersion || 1) + 1;
  const finalCfg = {
    ...sanitized,
    configurationVersion: nextVersion,
    updatedAt: now,
    updatedBy: actor.uid,
  };

  await cfgRef.set(finalCfg);
  await botRef.set({
    ...bot,
    configurationVersion: nextVersion,
    updatedAt: now,
    updatedBy: actor.uid,
  });

  await writeBotAuditLog({
    firestore,
    actorUid: actor.uid,
    actorRole: actor.role,
    action: "BOT_CONFIG_UPDATED",
    botId: cleanBotId,
    ownerAdminId: bot.ownerAdminId,
    requestId,
    metadata: {
      configurationVersion: nextVersion,
      triggersCount: finalCfg.enabledTriggers.length,
      keywordRulesCount: finalCfg.keywordRules.length,
    },
    now,
  });

  return {
    botId: cleanBotId,
    configurationVersion: nextVersion,
    configuration: finalCfg,
  };
}

module.exports = {
  assertCanAccessBot,
  getBotConfiguration,
  updateBotConfiguration,
};
