"use strict";

const test = require("node:test");
const fs = require("node:fs");
const path = require("node:path");
const { initializeTestEnvironment, assertFails, assertSucceeds } = require("@firebase/rules-unit-testing");

const PROJECT_ID = "connect-cd680";
const RTDB_RULES_PATH = path.resolve(__dirname, "../../database.rules.json");
const FIRESTORE_RULES_PATH = path.resolve(__dirname, "../../firestore.rules");

function parseHostPort(envVar, fallbackHost, fallbackPort) {
  const raw = process.env[envVar];
  if (!raw) return { host: fallbackHost, port: fallbackPort };
  const [host, portStr] = raw.split(":");
  return { host: host || fallbackHost, port: Number(portStr) || fallbackPort };
}

test("Firestore & RTDB Rules prevent bot/admin/group privilege escalation and spoofing", async (t) => {
  const dbHostPort = parseHostPort("FIREBASE_DATABASE_EMULATOR_HOST", "127.0.0.1", 9000);
  const fsHostPort = parseHostPort("FIRESTORE_EMULATOR_HOST", "127.0.0.1", 8080);

  const testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    database: {
      host: dbHostPort.host,
      port: dbHostPort.port,
      rules: fs.readFileSync(RTDB_RULES_PATH, "utf8"),
    },
    firestore: {
      host: fsHostPort.host,
      port: fsHostPort.port,
      rules: fs.readFileSync(FIRESTORE_RULES_PATH, "utf8"),
    },
  });

  t.after(async () => {
    await testEnv.cleanup();
  });

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const fsDb = ctx.firestore();
    await fsDb.doc("admins/admin_1").set({ uid: "admin_1", role: "admin", status: "ACTIVE" });
    await fsDb.doc("bots/bot_1").set({ botId: "bot_1", ownerAdminId: "admin_1", status: "ACTIVE" });
    await fsDb.doc("groups/grp_1").set({ groupId: "grp_1", name: "Ops", ownerUid: "admin_1", status: "ACTIVE" });
    await fsDb.doc("groups/grp_1/members/admin_1").set({ uid: "admin_1", role: "OWNER", status: "ACTIVE" });
    await fsDb.doc("groups/grp_1/members/user_1").set({ uid: "user_1", role: "MEMBER", status: "ACTIVE" });
    await fsDb.doc("groupCalls/gcall_1").set({
      callId: "gcall_1",
      groupId: "grp_1",
      status: "ACTIVE",
      hostUid: "admin_1",
    });
    await fsDb.doc("groupCalls/gcall_1/participants/user_1").set({
      uid: "user_1",
      callRole: "PARTICIPANT",
      state: "JOINED",
    });
  });

  const admin1Fs = testEnv.authenticatedContext("admin_1", { role: "admin" }).firestore();
  const user1Fs = testEnv.authenticatedContext("user_1").firestore();
  const outsiderFs = testEnv.authenticatedContext("outsider_1").firestore();
  const user1Rtdb = testEnv.authenticatedContext("user_1").database();
  const outsiderRtdb = testEnv.authenticatedContext("outsider_1").database();

  // Direct client writes to server-managed collections are always denied
  await assertFails(user1Fs.doc("admins/user_1").set({ uid: "user_1", role: "admin", status: "ACTIVE" }));
  await assertFails(admin1Fs.doc("bots/bot_fake").set({ botId: "bot_fake", ownerAdminId: "admin_1" }));
  await assertFails(user1Fs.doc("groups/grp_1/messages/m1").set({ id: "m1", content: "hi" }));
  await assertFails(user1Fs.doc("groupCalls/gcall_fake").set({ callId: "gcall_fake", groupId: "grp_1" }));
  await assertFails(user1Fs.doc("groupCalls/gcall_1/participants/user_1").set({ uid: "user_1", callRole: "HOST" }));

  // Owning active admin can read own bot, regular user/other user cannot
  await assertSucceeds(admin1Fs.doc("bots/bot_1").get());
  await assertFails(user1Fs.doc("bots/bot_1").get());

  // Group member can read group, messages, and groupCalls; non-member cannot
  await assertSucceeds(user1Fs.doc("groups/grp_1").get());
  await assertFails(outsiderFs.doc("groups/grp_1").get());
  await assertSucceeds(user1Fs.doc("groupCalls/gcall_1").get());
  await assertSucceeds(user1Fs.doc("groupCalls/gcall_1/participants/user_1").get());
  await assertFails(outsiderFs.doc("groupCalls/gcall_1").get());
  await assertFails(outsiderFs.doc("groupCalls/gcall_1/participants/user_1").get());

  // RTDB groupCallSignals & userGroupActiveCalls: server-write-only, owner-read-only
  await assertSucceeds(user1Rtdb.ref("groupCallSignals/user_1").get());
  await assertFails(outsiderRtdb.ref("groupCallSignals/user_1").get());
  await assertFails(user1Rtdb.ref("groupCallSignals/user_1/gcall_fake").set({ callId: "gcall_fake" }));
  await assertSucceeds(user1Rtdb.ref("userGroupActiveCalls/user_1").get());
  await assertFails(outsiderRtdb.ref("userGroupActiveCalls/user_1").get());
  await assertFails(user1Rtdb.ref("userGroupActiveCalls/user_1/grp_1").set({ callId: "gcall_fake" }));

  // RTDB transit: client CANNOT spoof senderType=BOT or botId
  await assertFails(
    user1Rtdb.ref("transit/admin_1/spoof_1").set({
      id: "spoof_1",
      conversationId: "grp_1",
      senderId: "user_1",
      receiverId: "admin_1",
      content: "Fake bot msg",
      type: "TEXT",
      senderType: "BOT",
      botId: "bot_1",
      timestamp: Date.now(),
    })
  );

  // Normal 1:1 human RTDB transit write still succeeds
  await assertSucceeds(
    user1Rtdb.ref("transit/admin_1/human_1").set({
      id: "human_1",
      conversationId: "conv_1",
      senderId: "user_1",
      receiverId: "admin_1",
      content: "Legit 1:1 msg",
      type: "TEXT",
      timestamp: Date.now(),
    })
  );
});
