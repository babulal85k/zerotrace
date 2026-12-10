"use strict";

const { makeError } = require("../monetization/monetizationService");
const { ADMIN_STATUS, BOT_STATUS, BOT_TYPES, DEFAULT_GLOBAL_POLICY, dateKeyUtc } = require("./botConstants");
const {
  assertActiveAdminActor,
  assertSuperAdminActor,
  getGlobalBotPolicy,
} = require("./botAdmin");
const { writeBotAuditLog } = require("./botAudit");
const { assertCanAccessBot } = require("./botConfiguration");
const { deleteSingleBotResources } = require("./botDeletion");
const { enforceAdminBotQuotas } = require("./botRateLimits");
const {
  claimIdempotencyKey,
  defaultBotConfiguration,
  generateUniqueBotId,
  sanitizeAvatarUrl,
  sanitizeBotUsername,
  sanitizeDescription,
  sanitizeDisplayName,
  saveIdempotencyResult,
  validateAndSanitizeConfiguration,
  validateBotType,
  validateInitialBotStatus,
} = require("./botValidation");

async function createBot({
  firestore,
  rtdb,
  actor,
  payload = {},
  requestId = "",
  now = Date.now(),
}) {
  assertActiveAdminActor(actor);

  const idem = await claimIdempotencyKey({
    firestore,
    scope: "createBot",
    actorUid: actor.uid,
    idempotencyKey: payload.idempotencyKey,
    now,
  });
  if (!idem.claimed && idem.cachedResult) {
    return idem.cachedResult;
  }

  const policy = await getGlobalBotPolicy({ firestore });
  if (!policy.botCreationEnabled && !actor.isSuperAdmin) {
    throw makeError("Bot creation is currently disabled by Super Admin.", 403, "BOT_CREATION_DISABLED");
  }

  const initialStatus = validateInitialBotStatus(payload.status);
  await enforceAdminBotQuotas({
    firestore,
    actor,
    policy,
    mode: initialStatus === BOT_STATUS.ACTIVE ? "CREATE" : "CREATE_PAUSED",
  });

  const displayName = sanitizeDisplayName(payload.displayName, "displayName", 64);
  const { username, usernameLower } = sanitizeBotUsername(payload.username);
  const description = sanitizeDescription(payload.description || "", 280);
  const avatarUrl = sanitizeAvatarUrl(payload.avatarUrl || "");
  const botType = validateBotType(payload.botType || BOT_TYPES.MANUAL);

  // Enforce global uniqueness across botUsernames and RTDB users
  const unameRef = firestore.doc(`botUsernames/${usernameLower}`);
  const unameSnap = await unameRef.get();
  if (unameSnap.exists) {
    throw makeError(`Bot username '@${username}' is already taken.`, 409, "BOT_USERNAME_TAKEN");
  }

  const botId = await generateUniqueBotId({ firestore, rtdb });
  const baseCfg = defaultBotConfiguration(botType);
  const sanitizedCfg = payload.configuration
    ? validateAndSanitizeConfiguration(payload.configuration, baseCfg, policy)
    : baseCfg;

  const botRecord = {
    botId,
    ownerAdminId: actor.uid,
    displayName,
    username,
    usernameLower,
    description,
    avatarUrl,
    botType,
    status: initialStatus,
    configurationVersion: 1,
    createdAt: now,
    updatedAt: now,
    createdBy: actor.uid,
    updatedBy: actor.uid,
    suspensionReason: "",
    groupIds: [],
  };

  const finalCfg = {
    ...sanitizedCfg,
    configurationVersion: 1,
    updatedAt: now,
    updatedBy: actor.uid,
  };

  await unameRef.set({
    usernameLower,
    username,
    botId,
    ownerAdminId: actor.uid,
    createdAt: now,
  });
  await firestore.doc(`bots/${botId}`).set(botRecord);
  await firestore.doc(`bots/${botId}/configuration/default`).set(finalCfg);

  await writeBotAuditLog({
    firestore,
    actorUid: actor.uid,
    actorRole: actor.role,
    action: "BOT_CREATED",
    botId,
    ownerAdminId: actor.uid,
    requestId,
    metadata: { botType, status: initialStatus, username },
    now,
  });

  const result = { bot: botRecord, configuration: finalCfg };
  await saveIdempotencyResult({ firestore, keyHash: idem.keyHash, result, now });
  return result;
}

async function getOwnedBots({
  firestore,
  actor,
  query = "",
  status = "",
  botType = "",
  sortBy = "updatedAt",
  pageSize = 25,
  offset = 0,
}) {
  assertActiveAdminActor(actor);

  const snap = await firestore
    .collection("bots")
    .where("ownerAdminId", "==", actor.uid)
    .get();

  const q = String(query || "").trim().toLowerCase();
  const statusFilter = String(status || "").trim().toUpperCase();
  const typeFilter = String(botType || "").trim().toUpperCase();

  let items = snap.docs
    .map((d) => d.data() || {})
    .filter((b) => b.status !== BOT_STATUS.DELETED);

  const stats = {
    total: items.length,
    active: items.filter((b) => b.status === BOT_STATUS.ACTIVE).length,
    paused: items.filter((b) => b.status === BOT_STATUS.PAUSED).length,
    suspended: items.filter((b) => b.status === BOT_STATUS.SUSPENDED).length,
    deletionPending: items.filter((b) => b.status === BOT_STATUS.DELETION_PENDING).length,
    manual: items.filter((b) => b.botType === BOT_TYPES.MANUAL).length,
    automatic: items.filter((b) => b.botType === BOT_TYPES.AUTOMATIC).length,
  };

  if (q) {
    items = items.filter(
      (b) =>
        String(b.displayName || "").toLowerCase().includes(q) ||
        String(b.username || "").toLowerCase().includes(q) ||
        String(b.botId || "").toLowerCase().includes(q) ||
        String(b.description || "").toLowerCase().includes(q)
    );
  }
  if (statusFilter) {
    items = items.filter((b) => b.status === statusFilter);
  }
  if (typeFilter) {
    items = items.filter((b) => b.botType === typeFilter);
  }

  if (sortBy === "name") {
    items.sort((a, b) => String(a.displayName || "").localeCompare(String(b.displayName || "")));
  } else if (sortBy === "createdAt") {
    items.sort((a, b) => Number(b.createdAt || 0) - Number(a.createdAt || 0));
  } else {
    items.sort((a, b) => Number(b.updatedAt || 0) - Number(a.updatedAt || 0));
  }

  const safeOffset = Math.max(0, Number(offset || 0));
  const safeLimit = Math.min(100, Math.max(1, Number(pageSize || 25)));
  const paged = items.slice(safeOffset, safeOffset + safeLimit);

  return {
    bots: paged,
    totalMatched: items.length,
    nextOffset: safeOffset + paged.length < items.length ? safeOffset + paged.length : null,
    stats,
  };
}

async function getBotDetails({ firestore, actor, botId, now = Date.now() }) {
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

  const groupsSnap = await firestore.collection(`botGroupIndex/${cleanBotId}/groups`).get();
  const assignedGroups = groupsSnap.docs.map((d) => d.data() || {});

  const usageSnap = await firestore.doc(`botUsage/${cleanBotId}/daily/${dateKeyUtc(now)}`).get();
  const todayUsage = usageSnap.exists
    ? usageSnap.data()
    : { botId: cleanBotId, date: dateKeyUtc(now), messageCount: 0, triggerCount: 0, responseCount: 0, failureCount: 0, rateLimitCount: 0 };

  return {
    bot,
    configuration,
    assignedGroups,
    todayUsage,
  };
}

async function updateBotProfile({
  firestore,
  actor,
  botId,
  updates = {},
  requestId = "",
  now = Date.now(),
}) {
  assertActiveAdminActor(actor);
  const cleanBotId = String(botId || "").trim();
  if (!cleanBotId) throw makeError("botId is required.", 400, "MISSING_BOT_ID");

  // Immutable ownership protection: client cannot overwrite ownerAdminId via updateBotProfile
  if (updates.ownerAdminId !== undefined || updates.createdBy !== undefined) {
    throw makeError(
      "Bot ownership cannot be modified directly. Use transferBotOwnership.",
      403,
      "IMMUTABLE_OWNERSHIP"
    );
  }

  const botRef = firestore.doc(`bots/${cleanBotId}`);
  const botSnap = await botRef.get();
  if (!botSnap.exists) throw makeError("Bot not found.", 404, "BOT_NOT_FOUND");
  const bot = botSnap.data() || {};
  assertCanAccessBot(actor, bot);

  if (bot.status === BOT_STATUS.DELETION_PENDING) {
    throw makeError("Cannot update bot while deletion is pending.", 409, "BOT_DELETION_PENDING");
  }

  const next = { ...bot };
  if (updates.displayName !== undefined) {
    next.displayName = sanitizeDisplayName(updates.displayName, "displayName", 64);
  }
  if (updates.description !== undefined) {
    next.description = sanitizeDescription(updates.description, 280);
  }
  if (updates.avatarUrl !== undefined) {
    next.avatarUrl = sanitizeAvatarUrl(updates.avatarUrl);
  }
  if (updates.botType !== undefined) {
    next.botType = validateBotType(updates.botType);
  }
  if (updates.username !== undefined) {
    const { username, usernameLower } = sanitizeBotUsername(updates.username);
    if (usernameLower !== bot.usernameLower) {
      const unameRef = firestore.doc(`botUsernames/${usernameLower}`);
      const existingUname = await unameRef.get();
      if (existingUname.exists) {
        throw makeError(`Bot username '@${username}' is already taken.`, 409, "BOT_USERNAME_TAKEN");
      }
      if (bot.usernameLower) {
        await firestore.doc(`botUsernames/${bot.usernameLower}`).delete().catch(() => {});
      }
      await unameRef.set({
        usernameLower,
        username,
        botId: cleanBotId,
        ownerAdminId: bot.ownerAdminId,
        createdAt: now,
      });
      next.username = username;
      next.usernameLower = usernameLower;
    }
  }

  next.updatedAt = now;
  next.updatedBy = actor.uid;
  await botRef.set(next);

  await writeBotAuditLog({
    firestore,
    actorUid: actor.uid,
    actorRole: actor.role,
    action: "BOT_UPDATED",
    botId: cleanBotId,
    ownerAdminId: bot.ownerAdminId,
    requestId,
    metadata: { botType: next.botType, username: next.username },
    now,
  });

  return { bot: next };
}

async function pauseBot({ firestore, actor, botId, requestId = "", now = Date.now() }) {
  assertActiveAdminActor(actor);
  const cleanBotId = String(botId || "").trim();
  const botRef = firestore.doc(`bots/${cleanBotId}`);
  const botSnap = await botRef.get();
  if (!botSnap.exists) throw makeError("Bot not found.", 404, "BOT_NOT_FOUND");
  const bot = botSnap.data() || {};
  assertCanAccessBot(actor, bot);

  if (bot.status === BOT_STATUS.SUSPENDED) {
    throw makeError("Suspended bots cannot be paused by Admin; contact Super Admin.", 409, "BOT_SUSPENDED");
  }
  if (bot.status === BOT_STATUS.DELETION_PENDING) {
    throw makeError("Bot deletion is already pending.", 409, "BOT_DELETION_PENDING");
  }

  const next = { ...bot, status: BOT_STATUS.PAUSED, updatedAt: now, updatedBy: actor.uid };
  await botRef.set(next);
  await writeBotAuditLog({
    firestore,
    actorUid: actor.uid,
    actorRole: actor.role,
    action: "BOT_PAUSED",
    botId: cleanBotId,
    ownerAdminId: bot.ownerAdminId,
    requestId,
    now,
  });
  return { bot: next };
}

async function resumeBot({ firestore, actor, botId, requestId = "", now = Date.now() }) {
  assertActiveAdminActor(actor);
  const cleanBotId = String(botId || "").trim();
  const botRef = firestore.doc(`bots/${cleanBotId}`);
  const botSnap = await botRef.get();
  if (!botSnap.exists) throw makeError("Bot not found.", 404, "BOT_NOT_FOUND");
  const bot = botSnap.data() || {};
  assertCanAccessBot(actor, bot);

  if (bot.status === BOT_STATUS.SUSPENDED) {
    throw makeError("Bot is suspended by Super Admin and cannot be resumed.", 403, "BOT_SUSPENDED");
  }
  if (bot.status === BOT_STATUS.DELETION_PENDING) {
    throw makeError("Bot deletion is pending.", 409, "BOT_DELETION_PENDING");
  }

  const policy = await getGlobalBotPolicy({ firestore });
  await enforceAdminBotQuotas({
    firestore,
    actor: { ...actor, uid: bot.ownerAdminId },
    policy,
    mode: "RESUME",
    excludeBotId: cleanBotId,
  });

  const next = { ...bot, status: BOT_STATUS.ACTIVE, updatedAt: now, updatedBy: actor.uid };
  await botRef.set(next);
  await writeBotAuditLog({
    firestore,
    actorUid: actor.uid,
    actorRole: actor.role,
    action: "BOT_RESUMED",
    botId: cleanBotId,
    ownerAdminId: bot.ownerAdminId,
    requestId,
    now,
  });
  return { bot: next };
}

async function deleteBot({ firestore, actor, botId, requestId = "", now = Date.now() }) {
  assertActiveAdminActor(actor);
  const cleanBotId = String(botId || "").trim();
  if (!cleanBotId) throw makeError("botId is required.", 400, "MISSING_BOT_ID");

  const botRef = firestore.doc(`bots/${cleanBotId}`);
  const botSnap = await botRef.get();
  if (!botSnap.exists) throw makeError("Bot not found.", 404, "BOT_NOT_FOUND");
  const bot = botSnap.data() || {};
  assertCanAccessBot(actor, bot);

  await botRef.set({
    ...bot,
    status: BOT_STATUS.DELETION_PENDING,
    updatedAt: now,
    updatedBy: actor.uid,
  });

  await deleteSingleBotResources({ firestore, bot, actorUid: actor.uid, now });

  await writeBotAuditLog({
    firestore,
    actorUid: actor.uid,
    actorRole: actor.role,
    action: "BOT_DELETED",
    botId: cleanBotId,
    ownerAdminId: bot.ownerAdminId,
    requestId,
    now,
  });

  return { deleted: true, botId: cleanBotId };
}

// =========================================================================
// SUPER ADMIN BOT GOVERNANCE
// =========================================================================

async function listAllBots({
  firestore,
  actor,
  ownerAdminId = "",
  status = "",
  botType = "",
  query = "",
  pageSize = 50,
  offset = 0,
}) {
  assertSuperAdminActor(actor);
  const snap = await firestore.collection("bots").get();
  let items = snap.docs
    .map((d) => d.data() || {})
    .filter((b) => b.status !== BOT_STATUS.DELETED);

  if (ownerAdminId) {
    items = items.filter((b) => b.ownerAdminId === String(ownerAdminId).trim());
  }
  if (status) {
    items = items.filter((b) => b.status === String(status).trim().toUpperCase());
  }
  if (botType) {
    items = items.filter((b) => b.botType === String(botType).trim().toUpperCase());
  }
  if (query) {
    const q = String(query).trim().toLowerCase();
    items = items.filter(
      (b) =>
        String(b.displayName || "").toLowerCase().includes(q) ||
        String(b.username || "").toLowerCase().includes(q) ||
        String(b.botId || "").toLowerCase().includes(q) ||
        String(b.ownerAdminId || "").toLowerCase().includes(q)
    );
  }
  items.sort((a, b) => Number(b.updatedAt || 0) - Number(a.updatedAt || 0));

  const safeOffset = Math.max(0, Number(offset || 0));
  const safeLimit = Math.min(200, Math.max(1, Number(pageSize || 50)));
  const paged = items.slice(safeOffset, safeOffset + safeLimit);
  return {
    bots: paged,
    totalMatched: items.length,
    nextOffset: safeOffset + paged.length < items.length ? safeOffset + paged.length : null,
  };
}

async function suspendAnyBot({ firestore, actor, botId, reason = "", requestId = "", now = Date.now() }) {
  assertSuperAdminActor(actor);
  const cleanBotId = String(botId || "").trim();
  const botRef = firestore.doc(`bots/${cleanBotId}`);
  const snap = await botRef.get();
  if (!snap.exists || snap.data()?.status === BOT_STATUS.DELETED) {
    throw makeError("Bot not found.", 404, "BOT_NOT_FOUND");
  }
  const bot = snap.data() || {};
  const next = {
    ...bot,
    status: BOT_STATUS.SUSPENDED,
    suspensionReason: String(reason || "Suspended by Super Admin").trim().slice(0, 240),
    suspendedAt: now,
    suspendedBy: actor.uid,
    updatedAt: now,
    updatedBy: actor.uid,
  };
  await botRef.set(next);
  await writeBotAuditLog({
    firestore,
    actorUid: actor.uid,
    actorRole: actor.role,
    action: "SUPER_ADMIN_BOT_SUSPENDED",
    botId: cleanBotId,
    ownerAdminId: bot.ownerAdminId,
    requestId,
    metadata: { reason: next.suspensionReason },
    now,
  });
  return { bot: next };
}

async function unsuspendAnyBot({ firestore, actor, botId, requestId = "", now = Date.now() }) {
  assertSuperAdminActor(actor);
  const cleanBotId = String(botId || "").trim();
  const botRef = firestore.doc(`bots/${cleanBotId}`);
  const snap = await botRef.get();
  if (!snap.exists || snap.data()?.status === BOT_STATUS.DELETED) {
    throw makeError("Bot not found.", 404, "BOT_NOT_FOUND");
  }
  const bot = snap.data() || {};
  const next = {
    ...bot,
    status: BOT_STATUS.ACTIVE,
    suspensionReason: "",
    updatedAt: now,
    updatedBy: actor.uid,
  };
  await botRef.set(next);
  await writeBotAuditLog({
    firestore,
    actorUid: actor.uid,
    actorRole: actor.role,
    action: "SUPER_ADMIN_BOT_UNSUSPENDED",
    botId: cleanBotId,
    ownerAdminId: bot.ownerAdminId,
    requestId,
    now,
  });
  return { bot: next };
}

async function transferBotOwnership({
  firestore,
  actor,
  botId,
  newOwnerAdminId,
  requestId = "",
  now = Date.now(),
}) {
  assertSuperAdminActor(actor);
  const cleanBotId = String(botId || "").trim();
  const cleanNewOwner = String(newOwnerAdminId || "").trim();
  if (!cleanBotId || !cleanNewOwner) {
    throw makeError("botId and newOwnerAdminId are required.", 400, "MISSING_PARAMETERS");
  }

  const botRef = firestore.doc(`bots/${cleanBotId}`);
  const botSnap = await botRef.get();
  if (!botSnap.exists || botSnap.data()?.status === BOT_STATUS.DELETED) {
    throw makeError("Bot not found.", 404, "BOT_NOT_FOUND");
  }
  const bot = botSnap.data() || {};

  const targetAdminSnap = await firestore.doc(`admins/${cleanNewOwner}`).get();
  const isTargetSuper = cleanNewOwner === actor.uid;
  if (!isTargetSuper && (!targetAdminSnap.exists || targetAdminSnap.data()?.status !== ADMIN_STATUS.ACTIVE)) {
    throw makeError("Target owner must be an ACTIVE administrator.", 400, "INVALID_TARGET_ADMIN");
  }

  const previousOwner = bot.ownerAdminId;
  const next = {
    ...bot,
    ownerAdminId: cleanNewOwner,
    updatedAt: now,
    updatedBy: actor.uid,
  };
  await botRef.set(next);

  if (bot.usernameLower) {
    const unameRef = firestore.doc(`botUsernames/${bot.usernameLower}`);
    const uSnap = await unameRef.get();
    if (uSnap.exists) {
      await unameRef.set({ ...(uSnap.data() || {}), ownerAdminId: cleanNewOwner });
    }
  }

  await writeBotAuditLog({
    firestore,
    actorUid: actor.uid,
    actorRole: actor.role,
    action: "BOT_OWNERSHIP_TRANSFERRED",
    botId: cleanBotId,
    ownerAdminId: cleanNewOwner,
    requestId,
    metadata: { previousOwner, newOwnerAdminId: cleanNewOwner },
    now,
  });

  return { bot: next };
}

async function updateGlobalBotPolicy({ firestore, actor, policyUpdates = {}, requestId = "", now = Date.now() }) {
  assertSuperAdminActor(actor);
  const current = await getGlobalBotPolicy({ firestore });
  const next = { ...DEFAULT_GLOBAL_POLICY, ...current };

  const boolKeys = ["botCreationEnabled", "allowBotToBotDefault", "scheduledTriggersEnabled"];
  for (const k of boolKeys) {
    if (policyUpdates[k] !== undefined) next[k] = Boolean(policyUpdates[k]);
  }
  const intKeys = [
    ["maxBotsPerAdminDefault", 1, 10000],
    ["maxActiveBotsDefault", 1, 10000],
    ["maxMessagesPerMinutePerBot", 1, 500],
    ["maxMessagesPerHourPerBot", 1, 10000],
    ["maxGroupsPerBot", 1, 5000],
    ["defaultCooldownSeconds", 0, 3600],
    ["maxBotLoopHops", 1, 5],
    ["deletionBatchSize", 1, 100],
    ["maxGroupMembersDefault", 2, 1024],
  ];
  for (const [key, min, max] of intKeys) {
    if (policyUpdates[key] !== undefined) {
      const val = Number(policyUpdates[key]);
      if (!Number.isInteger(val) || val < min || val > max) {
        throw makeError(`${key} must be an integer ${min}..${max}.`, 400, "INVALID_POLICY_VALUE");
      }
      next[key] = val;
    }
  }

  next.updatedAt = now;
  next.updatedBy = actor.uid;

  await firestore.doc("botPolicies/global").set(next);
  await writeBotAuditLog({
    firestore,
    actorUid: actor.uid,
    actorRole: actor.role,
    action: "GLOBAL_BOT_POLICY_UPDATED",
    requestId,
    metadata: { botCreationEnabled: next.botCreationEnabled, maxBotsPerAdminDefault: next.maxBotsPerAdminDefault },
    now,
  });

  return { policy: next };
}

async function setAdminBotQuota({
  firestore,
  actor,
  targetAdminUid,
  maxBotsPerAdmin = null,
  maxActiveBots = null,
  requestId = "",
  now = Date.now(),
}) {
  assertSuperAdminActor(actor);
  const uid = String(targetAdminUid || "").trim();
  if (!uid) throw makeError("targetAdminUid is required.", 400, "MISSING_TARGET_UID");

  const ref = firestore.doc(`admins/${uid}`);
  const snap = await ref.get();
  if (!snap.exists) throw makeError("Admin not found.", 404, "ADMIN_NOT_FOUND");
  const existing = snap.data() || {};

  const override = { ...(existing.quotaOverride || {}) };
  if (maxBotsPerAdmin !== null && maxBotsPerAdmin !== undefined) {
    const val = Number(maxBotsPerAdmin);
    if (!Number.isInteger(val) || val < 1 || val > 50000) {
      throw makeError("maxBotsPerAdmin must be 1..50000.", 400, "INVALID_QUOTA");
    }
    override.maxBotsPerAdmin = val;
  }
  if (maxActiveBots !== null && maxActiveBots !== undefined) {
    const val = Number(maxActiveBots);
    if (!Number.isInteger(val) || val < 1 || val > 50000) {
      throw makeError("maxActiveBots must be 1..50000.", 400, "INVALID_QUOTA");
    }
    override.maxActiveBots = val;
  }

  const updated = { ...existing, quotaOverride: override, updatedAt: now, updatedBy: actor.uid };
  await ref.set(updated);

  await writeBotAuditLog({
    firestore,
    actorUid: actor.uid,
    actorRole: actor.role,
    action: "ADMIN_BOT_QUOTA_UPDATED",
    ownerAdminId: uid,
    requestId,
    metadata: override,
    now,
  });

  return { admin: updated };
}

async function viewBotAuditLogs({
  firestore,
  actor,
  botId = "",
  ownerAdminId = "",
  action = "",
  limit = 100,
}) {
  assertSuperAdminActor(actor);
  const snap = await firestore.collection("botAuditLogs").get();
  let logs = snap.docs.map((d) => d.data() || {});
  if (botId) logs = logs.filter((l) => l.botId === String(botId).trim());
  if (ownerAdminId) logs = logs.filter((l) => l.ownerAdminId === String(ownerAdminId).trim());
  if (action) logs = logs.filter((l) => l.action === String(action).trim().toUpperCase());
  logs.sort((a, b) => Number(b.timestamp || 0) - Number(a.timestamp || 0));
  return { logs: logs.slice(0, Math.min(250, Math.max(1, Number(limit || 100)))) };
}

async function viewBotUsage({ firestore, actor, botId = "", date = "", now = Date.now() }) {
  assertActiveAdminActor(actor);
  const dateKey = date || dateKeyUtc(now);
  if (botId) {
    const botSnap = await firestore.doc(`bots/${botId}`).get();
    if (!botSnap.exists) throw makeError("Bot not found.", 404, "BOT_NOT_FOUND");
    assertCanAccessBot(actor, botSnap.data());
    const snap = await firestore.doc(`botUsage/${botId}/daily/${dateKey}`).get();
    return {
      date: dateKey,
      usage: snap.exists ? [snap.data()] : [],
    };
  }

  assertSuperAdminActor(actor);
  const botsSnap = await firestore.collection("bots").get();
  const usageList = [];
  for (const doc of botsSnap.docs) {
    const b = doc.data() || {};
    if (b.status === BOT_STATUS.DELETED) continue;
    const uSnap = await firestore.doc(`botUsage/${b.botId}/daily/${dateKey}`).get();
    if (uSnap.exists) {
      usageList.push(uSnap.data());
    }
  }
  return { date: dateKey, usage: usageList };
}

module.exports = {
  createBot,
  getOwnedBots,
  getBotDetails,
  updateBotProfile,
  pauseBot,
  resumeBot,
  deleteBot,
  listAllBots,
  suspendAnyBot,
  unsuspendAnyBot,
  transferBotOwnership,
  updateGlobalBotPolicy,
  setAdminBotQuota,
  viewBotAuditLogs,
  viewBotUsage,
};
