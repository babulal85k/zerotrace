"use strict";

const ROLES = Object.freeze({
  SUPER_ADMIN: "super_admin",
  ADMIN: "admin",
  USER: "user",
});

const ADMIN_STATUS = Object.freeze({
  ACTIVE: "ACTIVE",
  SUSPENDED: "SUSPENDED",
  REMOVED: "REMOVED",
});

const BOT_TYPES = Object.freeze({
  MANUAL: "MANUAL",
  AUTOMATIC: "AUTOMATIC",
});

const BOT_STATUS = Object.freeze({
  ACTIVE: "ACTIVE",
  PAUSED: "PAUSED",
  SUSPENDED: "SUSPENDED",
  DELETION_PENDING: "DELETION_PENDING",
  DELETED: "DELETED",
});

const TRIGGER_TYPES = Object.freeze({
  MESSAGE_RECEIVED: "MESSAGE_RECEIVED",
  KEYWORD_MATCH: "KEYWORD_MATCH",
  BOT_MENTIONED: "BOT_MENTIONED",
  NEW_MEMBER_JOINED: "NEW_MEMBER_JOINED",
  ADMIN_COMMAND: "ADMIN_COMMAND",
  SCHEDULED_EVENT: "SCHEDULED_EVENT",
});

const ALL_TRIGGER_TYPES = new Set(Object.values(TRIGGER_TYPES));

const ACTION_TYPES = Object.freeze({
  SEND_TEXT: "SEND_TEXT",
  SEND_WELCOME_MESSAGE: "SEND_WELCOME_MESSAGE",
  SEND_CONFIGURED_RESPONSE: "SEND_CONFIGURED_RESPONSE",
  SEND_GROUP_INFORMATION: "SEND_GROUP_INFORMATION",
  ADMIN_APPROVED_CUSTOM_ACTION: "ADMIN_APPROVED_CUSTOM_ACTION",
});

const ALL_ACTION_TYPES = new Set(Object.values(ACTION_TYPES));

const KEYWORD_MATCH_MODES = new Set(["CONTAINS", "EXACT", "PREFIX"]);

const MENTION_BEHAVIORS = Object.freeze({
  REPLY_WITH_TEMPLATE: "REPLY_WITH_TEMPLATE",
  SEND_GROUP_INFO: "SEND_GROUP_INFO",
  IGNORE: "IGNORE",
});

const GROUP_ROLES = Object.freeze({
  OWNER: "OWNER",
  ADMIN: "ADMIN",
  MEMBER: "MEMBER",
});

const GROUP_PERMISSION_LEVELS = Object.freeze({
  OWNER_ONLY: "OWNER_ONLY",
  ADMINS_ONLY: "ADMINS_ONLY",
  ALL_MEMBERS: "ALL_MEMBERS",
});

const ALL_GROUP_PERMISSION_LEVELS = new Set(Object.values(GROUP_PERMISSION_LEVELS));

const GROUP_STATUS = Object.freeze({
  ACTIVE: "ACTIVE",
  DELETED: "DELETED",
});

const NOTIFICATION_PREFS = new Set(["ALL", "MENTIONS_ONLY", "MUTED"]);

const JOB_STATUS = Object.freeze({
  PENDING: "PENDING",
  RUNNING: "RUNNING",
  COMPLETED: "COMPLETED",
  FAILED: "FAILED",
  CANCELED: "CANCELED",
});

const DEFAULT_GLOBAL_POLICY = Object.freeze({
  policyId: "global",
  botCreationEnabled: true,
  maxBotsPerAdminDefault: 500,
  maxActiveBotsDefault: 200,
  maxMessagesPerMinutePerBot: 30,
  maxMessagesPerHourPerBot: 500,
  maxGroupsPerBot: 100,
  defaultCooldownSeconds: 5,
  allowBotToBotDefault: false,
  maxBotLoopHops: 2,
  scheduledTriggersEnabled: false,
  deletionBatchSize: 25,
  maxGroupMembersDefault: 256,
  updatedAt: 0,
  updatedBy: "",
});

const BOT_ID_PREFIX = "bot_";
const GROUP_ID_PREFIX = "grp_";

function dateKeyUtc(now = Date.now()) {
  return new Date(now).toISOString().slice(0, 10);
}

module.exports = {
  ROLES,
  ADMIN_STATUS,
  BOT_TYPES,
  BOT_STATUS,
  TRIGGER_TYPES,
  ALL_TRIGGER_TYPES,
  ACTION_TYPES,
  ALL_ACTION_TYPES,
  KEYWORD_MATCH_MODES,
  MENTION_BEHAVIORS,
  GROUP_ROLES,
  GROUP_PERMISSION_LEVELS,
  ALL_GROUP_PERMISSION_LEVELS,
  GROUP_STATUS,
  NOTIFICATION_PREFS,
  JOB_STATUS,
  DEFAULT_GLOBAL_POLICY,
  BOT_ID_PREFIX,
  GROUP_ID_PREFIX,
  dateKeyUtc,
};
