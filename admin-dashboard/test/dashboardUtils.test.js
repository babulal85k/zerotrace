import test from "node:test";
import assert from "node:assert/strict";
import {
  buildCsv,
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

test("formatCurrencyInr formats INR numbers cleanly", () => {
  const formatted = formatCurrencyInr(1999);
  assert.ok(formatted.includes("1,999"));
});
