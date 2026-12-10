"use strict";

const test = require("node:test");
const assert = require("node:assert/strict");
const {
  getPlatformControlData,
  adminUpdateUserModeration,
  adminUpdateAbuseReport,
  adminUpdateSystemConfig,
  adminRevokeInviteToken,
} = require("../platformAdminService");

function createFakeRtdb(initialData = {}) {
  const data = structuredClone(initialData);

  function getAt(pathStr) {
    if (!pathStr) return data;
    const parts = pathStr.split("/").filter(Boolean);
    let cur = data;
    for (const p of parts) {
      if (cur == null || typeof cur !== "object") return undefined;
      cur = cur[p];
    }
    return cur;
  }

  function setAt(pathStr, val) {
    const parts = pathStr.split("/").filter(Boolean);
    if (parts.length === 0) return;
    let cur = data;
    for (let i = 0; i < parts.length - 1; i++) {
      const p = parts[i];
      if (!cur[p] || typeof cur[p] !== "object") cur[p] = {};
      cur = cur[p];
    }
    cur[parts[parts.length - 1]] = structuredClone(val);
  }

  function makeRef(pathStr = "") {
    return {
      orderByChild() {
        return this;
      },
      limitToLast() {
        return this;
      },
      async once() {
        const val = getAt(pathStr);
        return {
          exists: () => val !== undefined && val !== null,
          val: () => (val === undefined ? null : structuredClone(val)),
        };
      },
      async set(val) {
        setAt(pathStr, val);
      },
      async update(patch) {
        if (!pathStr) {
          for (const [k, v] of Object.entries(patch)) {
            setAt(k, v);
          }
          return;
        }
        const existing = getAt(pathStr) || {};
        setAt(pathStr, { ...existing, ...patch });
      },
      push() {
        const id = `push_${Date.now()}_${Math.random().toString(16).slice(2, 6)}`;
        const childPath = pathStr ? `${pathStr}/${id}` : id;
        return {
          key: id,
          async set(val) {
            setAt(childPath, val);
          },
        };
      },
    };
  }

  return {
    ref: (p = "") => makeRef(p),
    _raw: data,
  };
}

function createFakeFirestore() {
  const docs = new Map();
  return {
    doc(path) {
      return {
        async set(val) {
          docs.set(path, structuredClone(val));
        },
      };
    },
    collectionGroup(name) {
      return {
        async get() {
          const out = [];
          for (const [p, v] of docs.entries()) {
            const parts = p.split("/");
            if (parts.length >= 2 && parts[parts.length - 2] === name) {
              out.push({ id: parts[parts.length - 1], data: () => structuredClone(v) });
            }
          }
          return { docs: out };
        },
      };
    },
    _docs: docs,
  };
}

test("getPlatformControlData aggregates users, invites, reports, config, and activity", async () => {
  const now = 1_750_000_000_000;
  const rtdb = createFakeRtdb({
    system: { config: { maintenanceMode: false, requireProForApp: false, announcementText: "Welcome", announcementLevel: "INFO" } },
    users: { u1: { name: "Alice", email: "alice@test.com", connectId: "alice_id" } },
    presence: { u1: { online: true, lastSeen: now } },
    userStats: { u1: { messagesSentCount: 12, callsStartedCount: 2 } },
    reports: { r1: { id: "r1", reporterUid: "u2", reportedUid: "u1", reason: "Spam", status: "OPEN", createdAt: now } },
    inviteTokens: {
      tok1: { inviteId: "inv1", tokenHash: "tok1", codeHash: "code1", inviterUid: "u1", inviterName: "Alice", maxUses: 5, usedCount: 1, createdAt: now, expiresAt: now + 86_400_000, status: "ACTIVE" },
      tok2: { inviteId: "inv2", tokenHash: "tok2", codeHash: "code2", inviterUid: "u1", inviterName: "Alice", maxUses: 1, usedCount: 0, createdAt: now - 10_000, expiresAt: now - 1000, status: "ACTIVE" },
    },
    activity: { a1: { id: "a1", uid: "u1", action: "SIGNED_IN", detail: "OK", timestamp: now } },
  });
  const firestore = createFakeFirestore();
  await firestore.doc("users/u1/monetization/entitlements").set({ uid: "u1", tier: "PRO", status: "ACTIVE", source: "PLAY_BILLING", adFree: true });

  const out = await getPlatformControlData({
    firestore,
    rtdb,
    actor: { uid: "admin1", role: "super_admin", super_admin: true },
    now,
  });

  assert.equal(out.users.length, 1);
  assert.equal(out.users[0].tier, "PRO");
  assert.equal(out.users[0].messagesSentCount, 12);
  assert.equal(out.inviteSummary.total, 2);
  assert.equal(out.inviteSummary.active, 1);
  assert.equal(out.inviteSummary.expired, 1);
  assert.equal(out.reports.length, 1);
  assert.equal(out.systemConfig.announcementText, "Welcome");
  assert.equal(out.systemConfig.messagingEnabled, true);
  assert.equal(out.systemConfig.vaultEnabled, true);
  assert.equal(out.systemConfig.smartRepliesEnabled, true);
  assert.equal(out.systemConfig.businessFeaturesEnabled, true);
});

test("adminUpdateUserModeration, adminUpdateAbuseReport, adminUpdateSystemConfig, and adminRevokeInviteToken enforce super_admin and mutate RTDB", async () => {
  const now = 1_750_000_000_000;
  const rtdb = createFakeRtdb({
    reports: { r1: { id: "r1", status: "OPEN" } },
    inviteTokens: { tok1: { inviteId: "inv1", tokenHash: "tok1", codeHash: "code1", inviterUid: "u1", inviterName: "Alice", status: "ACTIVE" } },
    referralCodes: { code1: { inviteId: "inv1", status: "ACTIVE" } },
    userInvites: { u1: { inv1: { inviteId: "inv1", status: "ACTIVE" } } },
  });
  const firestore = createFakeFirestore();
  const nonAdmin = { uid: "u2", role: "finance_readonly", super_admin: false };
  const superAdmin = { uid: "admin1", role: "super_admin", super_admin: true };

  await assert.rejects(() => adminUpdateUserModeration({ firestore, rtdb, actor: nonAdmin, targetUid: "u1", isSuspended: true, now }));

  const modOut = await adminUpdateUserModeration({
    firestore,
    rtdb,
    actor: superAdmin,
    targetUid: "u1",
    isSuspended: true,
    canSendMessages: false,
    forceDisconnect: true,
    reason: "Abuse",
    now,
  });
  assert.equal(modOut.moderation.isSuspended, true);
  assert.equal(modOut.moderation.forceDisconnectAt, now);

  const repOut = await adminUpdateAbuseReport({ firestore, rtdb, actor: superAdmin, reportId: "r1", status: "RESOLVED", adminNotes: "Handled", now });
  assert.equal(repOut.status, "RESOLVED");

  const sysOut = await adminUpdateSystemConfig({
    firestore,
    rtdb,
    actor: superAdmin,
    config: {
      maintenanceMode: true,
      maintenanceMessage: "Upgrading",
      announcementText: "Alert",
      announcementLevel: "CRITICAL",
      requireProForApp: true,
      vaultEnabled: false,
      smartRepliesEnabled: false,
    },
    now,
  });
  assert.equal(sysOut.systemConfig.maintenanceMode, true);
  assert.equal(sysOut.systemConfig.announcementLevel, "CRITICAL");
  assert.equal(sysOut.systemConfig.vaultEnabled, false);
  assert.equal(sysOut.systemConfig.smartRepliesEnabled, false);
  assert.equal(sysOut.systemConfig.messagingEnabled, true);

  // Partial update preserves existing disabled feature flags while toggling another
  const partialSysOut = await adminUpdateSystemConfig({
    firestore,
    rtdb,
    actor: superAdmin,
    config: {
      smartRepliesEnabled: true,
      callsEnabled: false,
    },
    now: now + 1000,
  });
  assert.equal(partialSysOut.systemConfig.maintenanceMode, true);
  assert.equal(partialSysOut.systemConfig.vaultEnabled, false);
  assert.equal(partialSysOut.systemConfig.smartRepliesEnabled, true);
  assert.equal(partialSysOut.systemConfig.callsEnabled, false);

  const invOut = await adminRevokeInviteToken({ firestore, rtdb, actor: superAdmin, tokenHash: "tok1", reason: "Abuse", now });
  assert.equal(invOut.revoked, true);
  assert.equal(rtdb._raw.inviteTokens.tok1.status, "REVOKED");
  assert.equal(rtdb._raw.referralCodes.code1.status, "REVOKED");
  assert.equal(rtdb._raw.userInvites.u1.inv1.status, "REVOKED");
});
