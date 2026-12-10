"use strict";

const crypto = require("crypto");
const { makeError } = require("../monetization/monetizationService");
const {
  ALL_ACTION_TYPES,
  ALL_GROUP_PERMISSION_LEVELS,
  ALL_TRIGGER_TYPES,
  BOT_ID_PREFIX,
  BOT_STATUS,
  BOT_TYPES,
  GROUP_ID_PREFIX,
  GROUP_PERMISSION_LEVELS,
  KEYWORD_MATCH_MODES,
  MENTION_BEHAVIORS,
} = require("./botConstants");

const DISALLOWED_SCRIPT_PATTERNS = [
  /<\s*script\b/i,
  /\beval\s*\(/i,
  /\bnew\s+Function\b/i,
  /\brequire\s*\(/i,
  /\bprocess\.env\b/i,
];

function assertNoScriptContent(value, fieldName) {
  const str = String(value || "");
  for (const pat of DISALLOWED_SCRIPT_PATTERNS) {
    if (pat.test(str)) {
      throw makeError(
        `Executable code patterns are not permitted in ${fieldName}.`,
        400,
        "UNSAFE_CONFIGURATION_PAYLOAD"
      );
    }
  }
}

function sanitizeDisplayName(raw, fieldLabel = "displayName", maxLen = 64) {
  const val = String(raw || "").trim().replace(/\s+/g, " ");
  if (val.length < 1 || val.length > maxLen) {
    throw makeError(`${fieldLabel} must be 1-${maxLen} characters.`, 400, "INVALID_DISPLAY_NAME");
  }
  return val;
}

function sanitizeBotUsername(raw) {
  const clean = String(raw || "").trim().replace(/^@+/, "");
  if (!/^[A-Za-z0-9_.]{3,32}$/.test(clean)) {
    throw makeError(
      "Bot username must be 3-32 characters using letters, numbers, underscores, or periods.",
      400,
      "INVALID_BOT_USERNAME"
    );
  }
  return {
    username: clean,
    usernameLower: clean.toLowerCase(),
  };
}

function sanitizeDescription(raw, maxLen = 280) {
  const val = String(raw || "").trim();
  if (val.length > maxLen) {
    throw makeError(`Description must be at most ${maxLen} characters.`, 400, "INVALID_DESCRIPTION");
  }
  return val;
}

function sanitizeAvatarUrl(raw) {
  const val = String(raw || "").trim();
  if (!val) return "";
  if (val.length > 512) {
    throw makeError("Avatar URL must be at most 512 characters.", 400, "INVALID_AVATAR_URL");
  }
  const lower = val.toLowerCase();
  if (
    lower.startsWith("https://") ||
    lower.startsWith("http://") ||
    lower.startsWith("seed:") ||
    /^[a-z0-9_-]{3,64}$/i.test(val)
  ) {
    return val;
  }
  throw makeError("Invalid avatar URL or seed.", 400, "INVALID_AVATAR_URL");
}

function validateBotType(raw) {
  const val = String(raw || "").trim().toUpperCase();
  if (val !== BOT_TYPES.MANUAL && val !== BOT_TYPES.AUTOMATIC) {
    throw makeError("botType must be MANUAL or AUTOMATIC.", 400, "INVALID_BOT_TYPE");
  }
  return val;
}

function validateInitialBotStatus(raw) {
  if (!raw) return BOT_STATUS.ACTIVE;
  const val = String(raw).trim().toUpperCase();
  if (val !== BOT_STATUS.ACTIVE && val !== BOT_STATUS.PAUSED) {
    throw makeError("Initial bot status must be ACTIVE or PAUSED.", 400, "INVALID_BOT_STATUS");
  }
  return val;
}

function defaultBotConfiguration(botType = BOT_TYPES.MANUAL) {
  const isAuto = botType === BOT_TYPES.AUTOMATIC;
  return {
    enabled: true,
    enabledTriggers: isAuto ? ["KEYWORD_MATCH", "BOT_MENTIONED"] : [],
    enabledActions: isAuto ? ["SEND_CONFIGURED_RESPONSE", "SEND_TEXT"] : ["SEND_TEXT"],
    keywordRules: [],
    responseTemplates: {},
    welcomeMessage: "",
    mentionBehavior: MENTION_BEHAVIORS.REPLY_WITH_TEMPLATE,
    allowedGroupIds: [],
    quietHours: {
      enabled: false,
      startHourUtc: 22,
      endHourUtc: 6,
    },
    cooldownSeconds: 5,
    maximumResponsesPerWindow: 20,
    allowBotMessages: false,
    botLoopMaxHops: 2,
    updatedAt: 0,
  };
}

function validateAndSanitizeConfiguration(rawConfig = {}, existingConfig = null, globalPolicy = {}) {
  const base = existingConfig ? structuredClone(existingConfig) : defaultBotConfiguration();

  const enabled = rawConfig.enabled !== undefined ? Boolean(rawConfig.enabled) : Boolean(base.enabled);

  let enabledTriggers = base.enabledTriggers || [];
  if (rawConfig.enabledTriggers !== undefined || rawConfig.triggers !== undefined) {
    const src = rawConfig.enabledTriggers ?? rawConfig.triggers;
    if (!Array.isArray(src)) {
      throw makeError("enabledTriggers must be an array.", 400, "INVALID_TRIGGERS");
    }
    const dedup = new Set();
    for (const item of src) {
      const t = String(item || "").trim().toUpperCase();
      if (!ALL_TRIGGER_TYPES.has(t)) {
        throw makeError(`Unsupported trigger type: ${t}`, 400, "UNSUPPORTED_TRIGGER");
      }
      if (t === "SCHEDULED_EVENT" && !globalPolicy.scheduledTriggersEnabled) {
        throw makeError(
          "Scheduled triggers are currently disabled by Super Admin policy.",
          403,
          "SCHEDULED_TRIGGERS_DISABLED"
        );
      }
      dedup.add(t);
    }
    enabledTriggers = [...dedup];
  }

  let enabledActions = base.enabledActions || ["SEND_TEXT"];
  if (rawConfig.enabledActions !== undefined || rawConfig.actions !== undefined) {
    const src = rawConfig.enabledActions ?? rawConfig.actions;
    if (!Array.isArray(src)) {
      throw makeError("enabledActions must be an array.", 400, "INVALID_ACTIONS");
    }
    const dedup = new Set();
    for (const item of src) {
      const a = String(item || "").trim().toUpperCase();
      if (!ALL_ACTION_TYPES.has(a)) {
        throw makeError(`Unsupported action type: ${a}`, 400, "UNSUPPORTED_ACTION");
      }
      dedup.add(a);
    }
    enabledActions = [...dedup];
  }

  let keywordRules = base.keywordRules || [];
  if (rawConfig.keywordRules !== undefined) {
    if (!Array.isArray(rawConfig.keywordRules)) {
      throw makeError("keywordRules must be an array.", 400, "INVALID_KEYWORD_RULES");
    }
    if (rawConfig.keywordRules.length > 50) {
      throw makeError("Maximum 50 keyword rules per bot.", 400, "TOO_MANY_KEYWORD_RULES");
    }
    keywordRules = rawConfig.keywordRules.map((rule, idx) => {
      if (!rule || typeof rule !== "object") {
        throw makeError(`Invalid keyword rule at index ${idx}.`, 400, "INVALID_KEYWORD_RULE");
      }
      const keyword = String(rule.keyword || "").trim();
      const response = String(rule.response || "").trim();
      const matchMode = String(rule.matchMode || "CONTAINS").trim().toUpperCase();
      if (!keyword || keyword.length > 80) {
        throw makeError("Keyword must be 1-80 characters.", 400, "INVALID_KEYWORD");
      }
      if (!response || response.length > 1000) {
        throw makeError("Keyword response must be 1-1000 characters.", 400, "INVALID_RESPONSE");
      }
      if (!KEYWORD_MATCH_MODES.has(matchMode)) {
        throw makeError("matchMode must be CONTAINS, EXACT, or PREFIX.", 400, "INVALID_MATCH_MODE");
      }
      assertNoScriptContent(keyword, "keyword");
      assertNoScriptContent(response, "keyword response");
      return {
        ruleId: String(rule.ruleId || `rule_${idx + 1}`).slice(0, 48),
        keyword,
        matchMode,
        response,
        enabled: rule.enabled !== false,
      };
    });
  }

  let responseTemplates = base.responseTemplates || {};
  if (rawConfig.responseTemplates !== undefined) {
    if (!rawConfig.responseTemplates || typeof rawConfig.responseTemplates !== "object" || Array.isArray(rawConfig.responseTemplates)) {
      throw makeError("responseTemplates must be an object map.", 400, "INVALID_TEMPLATES");
    }
    const entries = Object.entries(rawConfig.responseTemplates);
    if (entries.length > 30) {
      throw makeError("Maximum 30 response templates per bot.", 400, "TOO_MANY_TEMPLATES");
    }
    const cleanMap = {};
    for (const [k, v] of entries) {
      const cleanKey = String(k || "").trim().slice(0, 64);
      const cleanVal = String(v || "").trim();
      if (!cleanKey || !cleanVal || cleanVal.length > 1500) {
        throw makeError(`Invalid response template for key '${cleanKey}'.`, 400, "INVALID_TEMPLATE");
      }
      assertNoScriptContent(cleanVal, `responseTemplates.${cleanKey}`);
      cleanMap[cleanKey] = cleanVal;
    }
    responseTemplates = cleanMap;
  }

  let welcomeMessage = base.welcomeMessage || "";
  if (rawConfig.welcomeMessage !== undefined) {
    welcomeMessage = String(rawConfig.welcomeMessage || "").trim();
    if (welcomeMessage.length > 1000) {
      throw makeError("welcomeMessage must be at most 1000 characters.", 400, "INVALID_WELCOME_MESSAGE");
    }
    assertNoScriptContent(welcomeMessage, "welcomeMessage");
  }

  let mentionBehavior = base.mentionBehavior || MENTION_BEHAVIORS.REPLY_WITH_TEMPLATE;
  if (rawConfig.mentionBehavior !== undefined) {
    const mb = String(rawConfig.mentionBehavior || "").trim().toUpperCase();
    if (!Object.values(MENTION_BEHAVIORS).includes(mb)) {
      throw makeError("Invalid mentionBehavior.", 400, "INVALID_MENTION_BEHAVIOR");
    }
    mentionBehavior = mb;
  }

  let allowedGroupIds = base.allowedGroupIds || [];
  if (rawConfig.allowedGroupIds !== undefined) {
    if (!Array.isArray(rawConfig.allowedGroupIds)) {
      throw makeError("allowedGroupIds must be an array.", 400, "INVALID_ALLOWED_GROUPS");
    }
    allowedGroupIds = [...new Set(rawConfig.allowedGroupIds.map((g) => String(g || "").trim()).filter(Boolean))].slice(0, 200);
  }

  let quietHours = base.quietHours || { enabled: false, startHourUtc: 22, endHourUtc: 6 };
  if (rawConfig.quietHours !== undefined) {
    const qh = rawConfig.quietHours || {};
    const startHour = Number(qh.startHourUtc ?? 22);
    const endHour = Number(qh.endHourUtc ?? 6);
    if (!Number.isInteger(startHour) || startHour < 0 || startHour > 23 || !Number.isInteger(endHour) || endHour < 0 || endHour > 23) {
      throw makeError("quietHours hours must be integers 0..23.", 400, "INVALID_QUIET_HOURS");
    }
    quietHours = {
      enabled: Boolean(qh.enabled),
      startHourUtc: startHour,
      endHourUtc: endHour,
    };
  }

  const cooldownSeconds = rawConfig.cooldownSeconds !== undefined
    ? Number(rawConfig.cooldownSeconds)
    : Number(base.cooldownSeconds ?? 5);
  if (!Number.isFinite(cooldownSeconds) || cooldownSeconds < 0 || cooldownSeconds > 86400) {
    throw makeError("cooldownSeconds must be between 0 and 86400.", 400, "INVALID_COOLDOWN");
  }

  const maxPerWindow = rawConfig.maximumResponsesPerWindow !== undefined
    ? Number(rawConfig.maximumResponsesPerWindow)
    : Number(base.maximumResponsesPerWindow ?? 20);
  if (!Number.isInteger(maxPerWindow) || maxPerWindow < 1 || maxPerWindow > 1000) {
    throw makeError("maximumResponsesPerWindow must be an integer 1..1000.", 400, "INVALID_WINDOW_LIMIT");
  }

  const allowBotMessages = rawConfig.allowBotMessages !== undefined
    ? Boolean(rawConfig.allowBotMessages)
    : Boolean(base.allowBotMessages);

  const botLoopMaxHops = rawConfig.botLoopMaxHops !== undefined
    ? Number(rawConfig.botLoopMaxHops)
    : Number(base.botLoopMaxHops ?? 2);
  if (!Number.isInteger(botLoopMaxHops) || botLoopMaxHops < 1 || botLoopMaxHops > 3) {
    throw makeError("botLoopMaxHops must be an integer 1..3.", 400, "INVALID_LOOP_HOPS");
  }

  return {
    enabled,
    enabledTriggers,
    enabledActions,
    keywordRules,
    responseTemplates,
    welcomeMessage,
    mentionBehavior,
    allowedGroupIds,
    quietHours,
    cooldownSeconds: Math.floor(cooldownSeconds),
    maximumResponsesPerWindow: maxPerWindow,
    allowBotMessages,
    botLoopMaxHops,
  };
}

function defaultGroupSettings() {
  return {
    whoCanSendMessages: GROUP_PERMISSION_LEVELS.ALL_MEMBERS,
    whoCanAddMembers: GROUP_PERMISSION_LEVELS.ADMINS_ONLY,
    whoCanEditInfo: GROUP_PERMISSION_LEVELS.ADMINS_ONLY,
    whoCanInvite: GROUP_PERMISSION_LEVELS.ADMINS_ONLY,
    whoCanPinAnnouncements: GROUP_PERMISSION_LEVELS.ADMINS_ONLY,
    botsEnabled: true,
    requireJoinApproval: false,
  };
}

function sanitizeGroupSettings(raw = {}, existing = null) {
  const base = existing ? { ...defaultGroupSettings(), ...existing } : defaultGroupSettings();
  const keys = [
    "whoCanSendMessages",
    "whoCanAddMembers",
    "whoCanEditInfo",
    "whoCanInvite",
    "whoCanPinAnnouncements",
  ];
  const next = { ...base };
  for (const key of keys) {
    if (raw[key] !== undefined) {
      const val = String(raw[key]).trim().toUpperCase();
      if (!ALL_GROUP_PERMISSION_LEVELS.has(val)) {
        throw makeError(`Invalid permission level for ${key}: ${val}`, 400, "INVALID_GROUP_PERMISSION");
      }
      next[key] = val;
    }
  }
  if (raw.botsEnabled !== undefined) next.botsEnabled = Boolean(raw.botsEnabled);
  if (raw.requireJoinApproval !== undefined) next.requireJoinApproval = Boolean(raw.requireJoinApproval);
  return next;
}

async function generateUniqueBotId({ firestore, rtdb }) {
  for (let attempt = 0; attempt < 10; attempt++) {
    const candidate = `${BOT_ID_PREFIX}${crypto.randomBytes(12).toString("hex")}`;
    const botSnap = await firestore.doc(`bots/${candidate}`).get();
    if (botSnap.exists) continue;
    if (rtdb) {
      const userSnap = await rtdb.ref(`users/${candidate}`).once("value");
      if (userSnap.exists()) continue;
    }
    return candidate;
  }
  throw makeError("Failed to allocate unique botId.", 500, "BOT_ID_ALLOCATION_FAILED");
}

async function generateUniqueGroupId({ firestore }) {
  for (let attempt = 0; attempt < 8; attempt++) {
    const candidate = `${GROUP_ID_PREFIX}${crypto.randomBytes(10).toString("hex")}`;
    const snap = await firestore.doc(`groups/${candidate}`).get();
    if (!snap.exists) return candidate;
  }
  throw makeError("Failed to allocate unique groupId.", 500, "GROUP_ID_ALLOCATION_FAILED");
}

function hashToken(rawToken) {
  return crypto.createHash("sha256").update(String(rawToken || "")).digest("hex");
}

async function claimIdempotencyKey({ firestore, scope, actorUid, idempotencyKey, now = Date.now(), ttlMs = 3600_000 }) {
  const cleanKey = String(idempotencyKey || "").trim();
  if (!cleanKey) return { claimed: true, cachedResult: null };
  if (cleanKey.length > 128) {
    throw makeError("idempotencyKey must be at most 128 characters.", 400, "INVALID_IDEMPOTENCY_KEY");
  }
  const keyHash = hashToken(`${scope}:${actorUid}:${cleanKey}`);
  const ref = firestore.doc(`botIdempotency/${keyHash}`);
  const snap = await ref.get();
  if (snap.exists) {
    const data = snap.data() || {};
    if (Number(data.expiresAt || 0) > now && data.status === "COMPLETED") {
      return { claimed: false, cachedResult: data.result || null, keyHash };
    }
  }
  await ref.set({
    keyHash,
    scope,
    actorUid,
    status: "IN_PROGRESS",
    createdAt: now,
    expiresAt: now + ttlMs,
  });
  return { claimed: true, cachedResult: null, keyHash };
}

async function saveIdempotencyResult({ firestore, keyHash, result, now = Date.now() }) {
  if (!keyHash) return;
  await firestore.doc(`botIdempotency/${keyHash}`).set({
    keyHash,
    status: "COMPLETED",
    result: result || {},
    completedAt: now,
    expiresAt: now + 3600_000,
  });
}

module.exports = {
  assertNoScriptContent,
  sanitizeDisplayName,
  sanitizeBotUsername,
  sanitizeDescription,
  sanitizeAvatarUrl,
  validateBotType,
  validateInitialBotStatus,
  defaultBotConfiguration,
  validateAndSanitizeConfiguration,
  defaultGroupSettings,
  sanitizeGroupSettings,
  generateUniqueBotId,
  generateUniqueGroupId,
  hashToken,
  claimIdempotencyKey,
  saveIdempotencyResult,
};
