import test from "node:test";
import assert from "node:assert/strict";
import {
  buildCsv,
  buildEnableAllFeaturesPayload,
  buildFeatureTogglePayload,
  buildGlobalDisableConfigPayload,
  DEFAULT_APP_DISABLED_MESSAGE,
  DEFAULT_MAINTENANCE_MESSAGE,
  extractFeatureFlags,
  FEATURE_DEFINITIONS,
  FEATURE_FLAG_KEYS,
  filterPlatformUsers,
  filterRowsByQuery,
  formatCurrencyInr,
  validateAdConfigInput,
  validatePromoGrantInput,
  validateSystemConfigInput
} from "../src/utils/dashboardUtils.js";

test("buildCsv escapes quotes and commas cleanly", () => {
  const csv = buildCsv(["name", "note"], [["ZeroTrace, Inc.", 'Say "hello"']]);
  assert.equal(csv, '"name","note"\n"ZeroTrace, Inc.","Say ""hello"""');
});

test("filterRowsByQuery matches across specified fields", () => {
  const rows = [
    { uid: "u1", tier: "PLUS", name: "Alice" },
    { uid: "u2", tier: "BUSINESS", name: "Acme Corp" }
  ];
  assert.equal(filterRowsByQuery(rows, "acme", ["uid", "name", "tier"]).length, 1);
  assert.equal(filterRowsByQuery(rows, "", ["uid", "name", "tier"]).length, 2);
});

test("filterPlatformUsers supports online, tier, and suspended filters", () => {
  const users = [
    { uid: "u1", name: "Alice", isOnline: true, tier: "PRO", isSuspended: false, canSendMessages: true, canMakeCalls: true, canPostStatus: true },
    { uid: "u2", name: "Bob", isOnline: false, tier: "FREE", isSuspended: true, canSendMessages: false, canMakeCalls: true, canPostStatus: true }
  ];
  assert.equal(filterPlatformUsers(users, "", "ONLINE").length, 1);
  assert.equal(filterPlatformUsers(users, "", "PRO").length, 1);
  assert.equal(filterPlatformUsers(users, "", "SUSPENDED").length, 1);
  assert.equal(filterPlatformUsers(users, "", "RESTRICTED").length, 1);
  assert.equal(filterPlatformUsers(users, "bob", "ALL").length, 1);
});

test("validatePromoGrantInput rejects invalid inputs and accepts valid grant", () => {
  assert.ok(validatePromoGrantInput({ targetUid: "", tier: "PRO", durationDays: 30, reason: "test" }));
  assert.ok(validatePromoGrantInput({ targetUid: "u1", tier: "FREE", durationDays: 30, reason: "test" }));
  assert.equal(validatePromoGrantInput({ targetUid: "u1", tier: "PRO", durationDays: 30, reason: "Partner" }), null);
});

test("validateAdConfigInput validates cap and interval bounds", () => {
  assert.ok(validateAdConfigInput({ frequencyCapPerHour: 0, minIntervalSeconds: 45 }));
  assert.ok(validateAdConfigInput({ frequencyCapPerHour: 6, minIntervalSeconds: 5 }));
  assert.equal(validateAdConfigInput({ frequencyCapPerHour: 6, minIntervalSeconds: 45 }), null);
});

test("validateSystemConfigInput enforces maintenance message and valid announcement level", () => {
  assert.ok(validateSystemConfigInput({ maintenanceMode: true, maintenanceMessage: "", announcementLevel: "INFO" }));
  assert.ok(validateSystemConfigInput({ maintenanceMode: false, maintenanceMessage: "ok", announcementLevel: "BOGUS" }));
  assert.equal(validateSystemConfigInput({ maintenanceMode: true, maintenanceMessage: "Upgrading", announcementLevel: "CRITICAL" }), null);
});

test("buildGlobalDisableConfigPayload toggles maintenanceMode cleanly while preserving settings and feature flags", () => {
  const initial = {
    maintenanceMode: false,
    maintenanceMessage: DEFAULT_MAINTENANCE_MESSAGE,
    announcementText: "Notice",
    announcementLevel: "WARNING",
    requireProForApp: true,
    subscriptionsMenuEnabled: false,
    vaultEnabled: false,
    smartRepliesEnabled: false
  };
  const disabled = buildGlobalDisableConfigPayload(initial, true);
  assert.equal(disabled.maintenanceMode, true);
  assert.equal(disabled.maintenanceMessage, DEFAULT_APP_DISABLED_MESSAGE);
  assert.equal(disabled.announcementText, "Notice");
  assert.equal(disabled.announcementLevel, "WARNING");
  assert.equal(disabled.requireProForApp, true);
  assert.equal(disabled.subscriptionsMenuEnabled, false);
  assert.equal(disabled.vaultEnabled, false);
  assert.equal(disabled.smartRepliesEnabled, false);
  assert.equal(disabled.messagingEnabled, true);

  const reenabled = buildGlobalDisableConfigPayload(disabled, false);
  assert.equal(reenabled.maintenanceMode, false);
  assert.equal(reenabled.maintenanceMessage, DEFAULT_MAINTENANCE_MESSAGE);
  assert.equal(reenabled.requireProForApp, true);
  assert.equal(reenabled.subscriptionsMenuEnabled, false);
  assert.equal(reenabled.vaultEnabled, false);
  assert.equal(reenabled.smartRepliesEnabled, false);
});

test("feature flags default to true and toggle / enable-all helpers preserve unrelated config", () => {
  assert.equal(FEATURE_DEFINITIONS.length, 17);
  assert.equal(FEATURE_FLAG_KEYS.length, 17);

  const extracted = extractFeatureFlags({ vaultEnabled: false });
  assert.equal(extracted.vaultEnabled, false);
  assert.equal(extracted.messagingEnabled, true);
  assert.equal(extracted.callsEnabled, true);

  const base = {
    maintenanceMode: false,
    maintenanceMessage: DEFAULT_MAINTENANCE_MESSAGE,
    announcementText: "Stay safe",
    announcementLevel: "INFO",
    requireProForApp: false,
    vaultEnabled: false
  };
  const afterToggle = buildFeatureTogglePayload(base, "smartRepliesEnabled", false);
  assert.equal(afterToggle.smartRepliesEnabled, false);
  assert.equal(afterToggle.vaultEnabled, false);
  assert.equal(afterToggle.announcementText, "Stay safe");

  const afterEnableAll = buildEnableAllFeaturesPayload(afterToggle);
  for (const key of FEATURE_FLAG_KEYS) {
    assert.equal(afterEnableAll[key], true);
  }
  assert.equal(afterEnableAll.announcementText, "Stay safe");
});

test("formatCurrencyInr formats INR numbers cleanly", () => {
  const formatted = formatCurrencyInr(1999);
  assert.ok(formatted.includes("1,999"));
});
