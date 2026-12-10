"use strict";

const test = require("node:test");
const assert = require("node:assert/strict");
const {
  resolveAuthenticatedActor,
  createAdmin,
  suspendAdmin,
  reactivateAdmin,
  removeAdminRole,
  listAdmins,
} = require("../bot/botAdmin");
const {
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
} = require("../bot/botManagement");
const { updateBotConfiguration, getBotConfiguration } = require("../bot/botConfiguration");
const {
  requestDeleteAllOwnedBots,
  processBotDeletionJob,
  cancelBotDeletionJob,
} = require("../bot/botDeletion");
const { sendManualBotMessage, processBotTrigger } = require("../bot/botExecution");
const {
  createGroup,
  listMyGroups,
  getGroupDetails,
  addGroupMembers,
  removeGroupMember,
  promoteGroupAdmin,
  demoteGroupAdmin,
  transferGroupOwnership,
  leaveGroup,
  createGroupInvitation,
  previewGroupInvitation,
  joinGroup,
  approveGroupJoin,
  sendGroupMessage,
  listGroupMessages,
  editGroupMessage,
  deleteGroupMessage,
  pinGroupMessage,
  addGroupReaction,
  acknowledgeAnnouncement,
  addBotToGroup,
  removeBotFromGroup,
} = require("../bot/botMembership");

function createFakeFirestore(initialDocs = {}) {
  const store = new Map();
  for (const [p, v] of Object.entries(initialDocs)) {
    store.set(p, structuredClone(v));
  }
  const clone = (v) => (v === undefined ? null : structuredClone(v));
  const makeSnap = (id, path, data) => ({
    id,
    ref: doc(path),
    exists: data !== undefined,
    data: () => clone(data),
  });
  function doc(path) {
    const id = path.split("/").pop();
    return {
      id,
      path,
      async get() {
        return makeSnap(id, path, store.get(path));
      },
      async set(val) {
        store.set(path, structuredClone(val));
      },
      async delete() {
        store.delete(path);
      },
    };
  }
  function makeQuery(baseCol, filters = []) {
    return {
      where(field, op, value) {
        return makeQuery(baseCol, [...filters, { field, op, value }]);
      },
      async get() {
        const prefix = `${baseCol}/`;
        let entries = [];
        for (const [p, v] of store.entries()) {
          if (p.startsWith(prefix)) {
            const rem = p.slice(prefix.length);
            if (!rem.includes("/")) entries.push([p, v]);
          }
        }
        entries = entries.filter(([, d]) =>
          filters.every(({ field, op, value }) => {
            if (op === "==") return d?.[field] === value;
            return false;
          })
        );
        const docs = entries.map(([p, v]) => makeSnap(p.split("/").pop(), p, v));
        return { empty: docs.length === 0, size: docs.length, docs };
      },
    };
  }
  return {
    _store: store,
    doc,
    collection: (baseCol) => makeQuery(baseCol),
  };
}

function createFakeRtdb(initialData = {}) {
  const root = structuredClone(initialData);
  function getAt(path) {
    if (!path) return root;
    const parts = path.split("/").filter(Boolean);
    let cur = root;
    for (const part of parts) {
      if (cur == null || typeof cur !== "object") return undefined;
      cur = cur[part];
    }
    return cur;
  }
  function setAt(path, val) {
    const parts = path.split("/").filter(Boolean);
    if (parts.length === 0) return;
    let cur = root;
    for (let i = 0; i < parts.length - 1; i++) {
      if (cur[parts[i]] == null || typeof cur[parts[i]] !== "object") {
        cur[parts[i]] = {};
      }
      cur = cur[parts[i]];
    }
    if (val === null || val === undefined) {
      delete cur[parts[parts.length - 1]];
    } else {
      cur[parts[parts.length - 1]] = structuredClone(val);
    }
  }
  return {
    _root: root,
    ref(path = "") {
      return {
        async once() {
          const val = getAt(path);
          return {
            exists: () => val !== undefined && val !== null,
            val: () => (val === undefined ? null : structuredClone(val)),
          };
        },
        async set(val) {
          setAt(path, val);
        },
      };
    },
  };
}

function createFakeAuth(users = {}) {
  const claims = new Map();
  const revoked = new Set();
  return {
    claims,
    revoked,
    async getUser(uid) {
      if (!users[uid]) throw new Error("User not found");
      return users[uid];
    },
    async getUserByEmail(email) {
      const found = Object.values(users).find((u) => u.email === email);
      if (!found) throw new Error("User not found");
      return found;
    },
    async setCustomUserClaims(uid, c) {
      claims.set(uid, c);
    },
    async revokeRefreshTokens(uid) {
      revoked.add(uid);
    },
  };
}

function setupEnv() {
  const firestore = createFakeFirestore();
  const rtdb = createFakeRtdb({
    system: {
      superAdmin: { uid: "super_1", email: "super@zerotrace.chat", displayName: "Root", locked: true },
      config: { maintenanceMode: false, messagingEnabled: true },
    },
    users: {
      super_1: { uid: "super_1", name: "Super Admin", username: "superadmin" },
      admin_1: { uid: "admin_1", name: "Alice Admin", username: "alice_admin", email: "alice@example.com" },
      admin_2: { uid: "admin_2", name: "Bob Admin", username: "bob_admin", email: "bob@example.com" },
      user_1: { uid: "user_1", name: "Charlie User", username: "charlie" },
      user_2: { uid: "user_2", name: "Dana User", username: "dana" },
    },
  });
  const auth = createFakeAuth({
    super_1: { uid: "super_1", email: "super@zerotrace.chat", displayName: "Super Admin" },
    admin_1: { uid: "admin_1", email: "alice@example.com", displayName: "Alice Admin" },
    admin_2: { uid: "admin_2", email: "bob@example.com", displayName: "Bob Admin" },
    user_1: { uid: "user_1", email: "charlie@example.com", displayName: "Charlie User" },
    user_2: { uid: "user_2", email: "dana@example.com", displayName: "Dana User" },
  });
  return { firestore, rtdb, auth };
}

test("Super Admin creates, suspends, reactivates, and removes Admins fail-closed", async () => {
  const { firestore, rtdb, auth } = setupEnv();
  const superActor = await resolveAuthenticatedActor({
    firestore,
    rtdb,
    decoded: { uid: "super_1", super_admin: true, role: "super_admin" },
  });
  assert.equal(superActor.isSuperAdmin, true);

  // Regular user cannot create an admin
  const normalActor = await resolveAuthenticatedActor({
    firestore,
    rtdb,
    decoded: { uid: "user_1" },
  });
  assert.equal(normalActor.isAdmin, false);
  await assert.rejects(
    () => createAdmin({ firestore, auth, rtdb, actor: normalActor, targetUid: "admin_1" }),
    (err) => err.statusCode === 403
  );

  // Super Admin creates admin_1
  const created = await createAdmin({ firestore, auth, rtdb, actor: superActor, targetUid: "admin_1" });
  assert.equal(created.admin.status, "ACTIVE");
  assert.equal(auth.claims.get("admin_1").role, "admin");

  const resolvedAdmin = await resolveAuthenticatedActor({
    firestore,
    rtdb,
    decoded: { uid: "admin_1", role: "admin" },
  });
  assert.equal(resolvedAdmin.isAdmin, true);

  // Suspend blocks immediately even if token still has role: 'admin'
  await suspendAdmin({ firestore, auth, actor: superActor, targetUid: "admin_1", reason: "Policy audit" });
  await assert.rejects(
    () => resolveAuthenticatedActor({ firestore, rtdb, decoded: { uid: "admin_1", role: "admin" } }),
    (err) => err.code === "ADMIN_SUSPENDED"
  );

  // Reactivate restores access
  await reactivateAdmin({ firestore, auth, actor: superActor, targetUid: "admin_1" });
  const restored = await resolveAuthenticatedActor({
    firestore,
    rtdb,
    decoded: { uid: "admin_1", role: "admin" },
  });
  assert.equal(restored.isAdmin, true);

  // Remove admin revokes access
  await removeAdminRole({ firestore, auth, actor: superActor, targetUid: "admin_1", reason: "Offboarded" });
  await assert.rejects(
    () => resolveAuthenticatedActor({ firestore, rtdb, decoded: { uid: "admin_1", role: "admin" } }),
    (err) => err.code === "ADMIN_REVOKED"
  );

  const list = await listAdmins({ firestore, actor: superActor });
  assert.equal(list.admins.length, 1);
});

test("Bot creation, ownership isolation, script blocking, quotas, and idempotency", async () => {
  const { firestore, rtdb, auth } = setupEnv();
  const superActor = await resolveAuthenticatedActor({ firestore, rtdb, decoded: { uid: "super_1", super_admin: true } });
  await createAdmin({ firestore, auth, rtdb, actor: superActor, targetUid: "admin_1" });
  await createAdmin({ firestore, auth, rtdb, actor: superActor, targetUid: "admin_2" });

  const admin1 = await resolveAuthenticatedActor({ firestore, rtdb, decoded: { uid: "admin_1", role: "admin" } });
  const admin2 = await resolveAuthenticatedActor({ firestore, rtdb, decoded: { uid: "admin_2", role: "admin" } });

  // Non-admin cannot create bot
  const user1 = await resolveAuthenticatedActor({ firestore, rtdb, decoded: { uid: "user_1" } });
  await assert.rejects(
    () => createBot({ firestore, rtdb, actor: user1, payload: { displayName: "UserBot", username: "userbot_1" } }),
    (err) => err.statusCode === 403
  );

  // Admin 1 creates a bot with idempotencyKey
  const created = await createBot({
    firestore,
    rtdb,
    actor: admin1,
    payload: {
      displayName: "ZeroHelper",
      username: "zero_helper_bot",
      botType: "AUTOMATIC",
      idempotencyKey: "create-helper-1",
    },
  });
  assert.ok(created.bot.botId.startsWith("bot_"));
  assert.equal(created.bot.ownerAdminId, "admin_1");

  // Retry with same idempotency key returns same bot without duplicate
  const retry = await createBot({
    firestore,
    rtdb,
    actor: admin1,
    payload: {
      displayName: "ZeroHelper",
      username: "zero_helper_bot",
      botType: "AUTOMATIC",
      idempotencyKey: "create-helper-1",
    },
  });
  assert.equal(retry.bot.botId, created.bot.botId);

  // Admin 2 cannot access, edit, pause, or delete Admin 1's bot
  await assert.rejects(() => getBotDetails({ firestore, actor: admin2, botId: created.bot.botId }), (e) => e.statusCode === 403);
  await assert.rejects(() => updateBotProfile({ firestore, actor: admin2, botId: created.bot.botId, updates: { displayName: "Hacked" } }), (e) => e.statusCode === 403);
  await assert.rejects(() => pauseBot({ firestore, actor: admin2, botId: created.bot.botId }), (e) => e.statusCode === 403);
  await assert.rejects(() => deleteBot({ firestore, actor: admin2, botId: created.bot.botId }), (e) => e.statusCode === 403);

  // Client cannot forge ownerAdminId via updateBotProfile
  await assert.rejects(
    () => updateBotProfile({ firestore, actor: admin1, botId: created.bot.botId, updates: { ownerAdminId: "admin_2" } }),
    (e) => e.code === "IMMUTABLE_OWNERSHIP"
  );

  // Arbitrary script content rejected in configuration
  await assert.rejects(
    () => updateBotConfiguration({
      firestore,
      actor: admin1,
      botId: created.bot.botId,
      configuration: {
        keywordRules: [{ keyword: "help", matchMode: "CONTAINS", response: "<script>alert(1)</script>" }],
      },
    }),
    (e) => e.code === "UNSAFE_CONFIGURATION_PAYLOAD"
  );

  // Quota enforcement
  await setAdminBotQuota({ firestore, actor: superActor, targetAdminUid: "admin_1", maxBotsPerAdmin: 1, maxActiveBots: 1 });
  const refreshedAdmin1 = await resolveAuthenticatedActor({ firestore, rtdb, decoded: { uid: "admin_1", role: "admin" } });
  await assert.rejects(
    () => createBot({ firestore, rtdb, actor: refreshedAdmin1, payload: { displayName: "SecondBot", username: "second_bot" } }),
    (e) => e.code === "BOT_QUOTA_EXCEEDED"
  );

  // Super Admin suspends & transfers ownership
  await suspendAnyBot({ firestore, actor: superActor, botId: created.bot.botId, reason: "Review" });
  await assert.rejects(() => resumeBot({ firestore, actor: refreshedAdmin1, botId: created.bot.botId }), (e) => e.code === "BOT_SUSPENDED");
  await unsuspendAnyBot({ firestore, actor: superActor, botId: created.bot.botId });
  await transferBotOwnership({ firestore, actor: superActor, botId: created.bot.botId, newOwnerAdminId: "admin_2" });

  const admin2Bots = await getOwnedBots({ firestore, actor: admin2 });
  assert.equal(admin2Bots.bots.length, 1);
  assert.equal(admin2Bots.bots[0].botId, created.bot.botId);

  const allBots = await listAllBots({ firestore, actor: superActor });
  assert.equal(allBots.bots.length, 1);

  const audit = await viewBotAuditLogs({ firestore, actor: superActor, botId: created.bot.botId });
  assert.ok(audit.logs.length >= 3);
});

test("Bulk DELETE ALL MY BOTS job execution, resumption, and cancellation", async () => {
  const { firestore, rtdb, auth } = setupEnv();
  const superActor = await resolveAuthenticatedActor({ firestore, rtdb, decoded: { uid: "super_1", super_admin: true } });
  await createAdmin({ firestore, auth, rtdb, actor: superActor, targetUid: "admin_1" });
  const admin1 = await resolveAuthenticatedActor({ firestore, rtdb, decoded: { uid: "admin_1", role: "admin" } });

  // Create 3 bots
  for (let i = 1; i <= 3; i++) {
    await createBot({ firestore, rtdb, actor: admin1, payload: { displayName: `Bot ${i}`, username: `bulk_bot_${i}` } });
  }

  // Must provide exact confirmPhrase
  await assert.rejects(
    () => requestDeleteAllOwnedBots({ firestore, actor: admin1, confirmPhrase: "wrong" }),
    (e) => e.code === "CONFIRMATION_REQUIRED"
  );

  // Set batchSize=1 so initial trigger deletes first batch and leaves job resumable, or test full completion across batches
  await updateGlobalBotPolicy({ firestore, actor: superActor, policyUpdates: { deletionBatchSize: 1 } });

  const started = await requestDeleteAllOwnedBots({
    firestore,
    actor: admin1,
    confirmPhrase: "DELETE ALL MY BOTS",
  });
  assert.equal(started.job.totalBots, 3);
  assert.equal(started.job.processedCount, 1);
  assert.equal(started.job.status, "RUNNING");

  // Resume job to completion
  const resumed = await processBotDeletionJob({
    firestore,
    actor: admin1,
    jobId: started.job.jobId,
    maxBatches: 10,
  });
  assert.equal(resumed.job.status, "COMPLETED");
  assert.equal(resumed.job.processedCount, 3);

  const remaining = await getOwnedBots({ firestore, actor: admin1 });
  assert.equal(remaining.bots.length, 0);

  // Test cancellation flow
  await createBot({ firestore, rtdb, actor: admin1, payload: { displayName: "CancelBot1", username: "cancel_bot_1" } });
  await createBot({ firestore, rtdb, actor: admin1, payload: { displayName: "CancelBot2", username: "cancel_bot_2" } });
  const job2 = await requestDeleteAllOwnedBots({ firestore, actor: admin1, confirmPhrase: "DELETE ALL MY BOTS" });
  const canceled = await cancelBotDeletionJob({ firestore, actor: superActor, jobId: job2.job.jobId });
  assert.equal(canceled.job.status, "CANCELED");
});

test("Complete Group Messaging, Roles, Invites, Bots-in-Group & Loop Prevention", async () => {
  const { firestore, rtdb, auth } = setupEnv();
  const superActor = await resolveAuthenticatedActor({ firestore, rtdb, decoded: { uid: "super_1", super_admin: true } });
  await createAdmin({ firestore, auth, rtdb, actor: superActor, targetUid: "admin_1" });
  const admin1 = await resolveAuthenticatedActor({ firestore, rtdb, decoded: { uid: "admin_1", role: "admin" } });
  const user1 = await resolveAuthenticatedActor({ firestore, rtdb, decoded: { uid: "user_1" } });
  const user2 = await resolveAuthenticatedActor({ firestore, rtdb, decoded: { uid: "user_2" } });

  // admin_1 creates group with user_1
  const createdGroup = await createGroup({
    firestore,
    rtdb,
    actor: admin1,
    payload: { name: "ZeroTrace Security Ops", description: "Ops channel", memberUids: ["user_1"] },
  });
  const groupId = createdGroup.group.groupId;
  assert.ok(groupId.startsWith("grp_"));

  // Non-owner cannot promote admin
  await assert.rejects(
    () => promoteGroupAdmin({ firestore, rtdb, actor: user1, groupId, targetUid: "user_1" }),
    (e) => e.statusCode === 403
  );

  // Owner promotes user_1 -> ADMIN, then user_1 still cannot remove OWNER!
  await promoteGroupAdmin({ firestore, rtdb, actor: admin1, groupId, targetUid: "user_1" });
  await assert.rejects(
    () => removeGroupMember({ firestore, rtdb, actor: user1, groupId, targetUid: "admin_1" }),
    (e) => e.code === "CANNOT_REMOVE_OWNER"
  );

  // Invitation + Approval flow for user_2
  const inv = await createGroupInvitation({
    firestore,
    actor: admin1,
    groupId,
    approvalRequired: true,
  });
  const preview = await previewGroupInvitation({ firestore, token: inv.invitation.rawToken });
  assert.equal(preview.groupId, groupId);
  assert.equal(preview.approvalRequired, true);

  const joinReq = await joinGroup({ firestore, rtdb, actor: user2, token: inv.invitation.rawToken });
  assert.equal(joinReq.status, "PENDING_APPROVAL");

  await approveGroupJoin({ firestore, rtdb, actor: admin1, groupId, targetUid: "user_2" });
  const user2Groups = await listMyGroups({ firestore, actor: user2 });
  assert.equal(user2Groups.groups.length, 1);

  // Create automatic bot & add to group
  const botRes = await createBot({
    firestore,
    rtdb,
    actor: admin1,
    payload: {
      displayName: "OpsResponder",
      username: "ops_bot",
      botType: "AUTOMATIC",
      configuration: {
        enabledTriggers: ["KEYWORD_MATCH", "BOT_MENTIONED", "NEW_MEMBER_JOINED"],
        keywordRules: [{ keyword: "status", matchMode: "CONTAINS", response: "All nodes green in {{groupName}}" }],
        responseTemplates: { mention: "Yes {{memberName}}, OpsResponder online!" },
        cooldownSeconds: 0,
        allowBotMessages: false,
      },
    },
  });
  const botId = botRes.bot.botId;

  // user_1 is group ADMIN, but does NOT own the bot -> cannot add admin_1's bot
  await assert.rejects(
    () => addBotToGroup({ firestore, rtdb, actor: user1, groupId, botId }),
    (e) => e.statusCode === 403
  );

  // admin_1 owns the bot AND owns the group -> succeeds
  await addBotToGroup({ firestore, rtdb, actor: admin1, groupId, botId });

  // Send human message triggering KEYWORD_MATCH -> delivers both human msg & bot reply into RTDB /transit/user_2
  const msgOut = await sendGroupMessage({
    firestore,
    rtdb,
    actor: user1,
    groupId,
    payload: { content: "Check system status please" },
  });
  assert.ok(msgOut.deliveredCount >= 2);
  assert.equal(msgOut.botResponses.length, 1);
  assert.equal(msgOut.botResponses[0].executed, true);
  assert.equal(msgOut.botResponses[0].message.senderType, "BOT");
  assert.equal(msgOut.botResponses[0].message.botId, botId);

  const transitUser2 = await rtdb.ref("transit/user_2").once();
  const transitValues = Object.values(transitUser2.val() || {});
  assert.ok(transitValues.some((m) => m.senderType === "BOT" && m.botId === botId && m.content.includes("All nodes green")));

  // Loop prevention: bot-originated message with allowBotMessages=false must be blocked
  const loopBlocked = await processBotTrigger({
    firestore,
    rtdb,
    groupId,
    triggerType: "KEYWORD_MATCH",
    triggerContext: {
      eventId: "loop_evt_1",
      senderId: "bot_other",
      senderType: "BOT",
      messageText: "status",
      loopHopCount: 1,
    },
  });
  assert.equal(loopBlocked.results[0].executed, false);
  assert.equal(loopBlocked.results[0].reason, "BOT_TO_BOT_DISABLED");

  // Manual bot message, edit, pin, reaction, announcement acknowledgement
  const manual = await sendManualBotMessage({
    firestore,
    rtdb,
    actor: admin1,
    botId,
    groupId,
    text: "Maintenance window complete.",
  });
  assert.equal(manual.sent, true);

  const ann = await sendGroupMessage({
    firestore,
    rtdb,
    actor: admin1,
    groupId,
    payload: { content: "Read the new security policy", isAnnouncement: true },
  });
  await pinGroupMessage({ firestore, actor: admin1, groupId, messageId: ann.message.id });
  await addGroupReaction({ firestore, rtdb, actor: user2, groupId, messageId: ann.message.id, emoji: "👍" });
  const ack = await acknowledgeAnnouncement({ firestore, actor: user2, groupId, messageId: ann.message.id });
  assert.equal(ack.acknowledgedCount, 2);

  await editGroupMessage({ firestore, rtdb, actor: user1, groupId, messageId: msgOut.message.id, newContent: "Edited status check" });
  await deleteGroupMessage({ firestore, rtdb, actor: admin1, groupId, messageId: msgOut.message.id, deleteForEveryone: true });

  const history = await listGroupMessages({ firestore, actor: user2, groupId, limit: 20 });
  assert.ok(history.messages.length >= 4);

  // Owner transfer & leave
  await assert.rejects(() => leaveGroup({ firestore, rtdb, actor: admin1, groupId }), (e) => e.code === "OWNER_MUST_TRANSFER_BEFORE_LEAVING");
  await demoteGroupAdmin({ firestore, rtdb, actor: admin1, groupId, targetUid: "user_1" });
  await transferGroupOwnership({ firestore, rtdb, actor: admin1, groupId, newOwnerUid: "user_2" });
  await removeBotFromGroup({ firestore, rtdb, actor: admin1, groupId, botId });
  const details = await getGroupDetails({ firestore, actor: user2, groupId });
  assert.equal(details.group.ownerUid, "user_2");
});
