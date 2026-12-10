"use strict";

const test = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const path = require("node:path");
const { initializeTestEnvironment } = require("@firebase/rules-unit-testing");
const { TokenVerifier } = require("livekit-server-sdk");

const PROJECT_ID = "connect-cd680";
const RTDB_RULES_PATH = path.resolve(__dirname, "../../database.rules.json");
const FIRESTORE_RULES_PATH = path.resolve(__dirname, "../../firestore.rules");

function parseHostPort(envVar, fallbackHost, fallbackPort) {
  const raw = process.env[envVar];
  if (!raw) return { host: fallbackHost, port: fallbackPort };
  const [host, portStr] = raw.split(":");
  return { host: host || fallbackHost, port: Number(portStr) || fallbackPort };
}

test("Firebase Emulator HTTP integration for Group Call endpoints, concurrency, and revocation", async (t) => {
  const dbHostPort = parseHostPort("FIREBASE_DATABASE_EMULATOR_HOST", "127.0.0.1", 9000);
  const fsHostPort = parseHostPort("FIRESTORE_EMULATOR_HOST", "127.0.0.1", 8080);
  const functionsHost = process.env.FUNCTIONS_EMULATOR_HOST || "127.0.0.1:5001";
  const authHost = process.env.FIREBASE_AUTH_EMULATOR_HOST || "127.0.0.1:9099";
  const fnBaseUrl = `http://${functionsHost}/${PROJECT_ID}/asia-southeast1`;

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

  async function createEmulatorUserAndToken(email) {
    const signUpRes = await fetch(
      `http://${authHost}/identitytoolkit.googleapis.com/v1/accounts:signUp?key=fake-api-key`,
      {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ email, password: "Password123!", returnSecureToken: true }),
      }
    );
    const data = await signUpRes.json();
    if (data.idToken) return { idToken: data.idToken, uid: data.localId };

    const signInRes = await fetch(
      `http://${authHost}/identitytoolkit.googleapis.com/v1/accounts:signInWithPassword?key=fake-api-key`,
      {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ email, password: "Password123!", returnSecureToken: true }),
      }
    );
    const signInData = await signInRes.json();
    return { idToken: signInData.idToken, uid: signInData.localId };
  }

  async function postFn(name, body, idToken) {
    const headers = { "Content-Type": "application/json" };
    if (idToken) {
      headers.Authorization = `Bearer ${idToken}`;
    }
    const res = await fetch(`${fnBaseUrl}/${name}`, {
      method: "POST",
      headers,
      body: JSON.stringify(body || {}),
    });
    const text = await res.text();
    let json = null;
    try {
      json = text ? JSON.parse(text) : null;
    } catch {
      json = { raw: text };
    }
    return { status: res.status, json };
  }

  // Create 11 group members + 1 outsider in Firebase Auth Emulator
  const runSuffix = Date.now();
  const members = [];
  for (let i = 1; i <= 11; i++) {
    const user = await createEmulatorUserAndToken(`em_gc_${i}_${runSuffix}@example.com`);
    assert.ok(user.idToken && user.uid, `Expected Auth emulator token for member ${i}`);
    members.push({ ...user, name: `Member ${i}` });
  }
  const outsider = await createEmulatorUserAndToken(`em_gc_outsider_${runSuffix}@example.com`);
  assert.ok(outsider.idToken && outsider.uid, "Expected Auth emulator token for outsider");

  const host = members[0];
  const groupId = `grp_em_call_${runSuffix}`;

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const fsDb = ctx.firestore();
    const rtdb = ctx.database();

    await rtdb.ref("system/config").set({
      maintenanceMode: false,
      callsEnabled: true,
      videoCallsEnabled: true,
    });

    await fsDb.doc(`groups/${groupId}`).set({
      groupId,
      name: "Emulator Call Group",
      ownerUid: host.uid,
      status: "ACTIVE",
      memberCount: members.length,
      activeCallId: "",
      activeCallStatus: "",
      activeCallType: "",
      activeCallHostUid: "",
      activeCallParticipantCount: 0,
      createdAt: Date.now(),
      updatedAt: Date.now(),
    });

    await Promise.all(
      members.map(async (m, idx) => {
        const role = idx === 0 ? "OWNER" : "MEMBER";
        await fsDb.doc(`groups/${groupId}/members/${m.uid}`).set({
          uid: m.uid,
          role,
          status: "ACTIVE",
          displayName: m.name,
          joinedAt: Date.now(),
        });
        await fsDb.doc(`users/${m.uid}`).set({
          uid: m.uid,
          name: m.name,
          username: `em_gc_${idx + 1}`,
          avatarSeed: m.uid,
        });
        await rtdb.ref(`users/${m.uid}`).set({
          uid: m.uid,
          name: m.name,
          username: `em_gc_${idx + 1}`,
          avatarSeed: m.uid,
        });
        await rtdb.ref(`moderation/${m.uid}`).remove();
      })
    );
  });

  // 1. Unauthenticated request must return 401
  const unauthRes = await postFn("createGroupCall", { groupId, callType: "VIDEO" }, null);
  assert.equal(unauthRes.status, 401);

  // 2. Non-member cannot create group call (403)
  const outsiderRes = await postFn("createGroupCall", { groupId, callType: "VIDEO" }, outsider.idToken);
  assert.equal(outsiderRes.status, 403);

  // 3. Host creates group call over real Functions HTTP endpoint
  const createRes = await postFn(
    "createGroupCall",
    { groupId, callType: "VIDEO", idempotencyKey: `idem_${runSuffix}` },
    host.idToken
  );
  assert.equal(createRes.status, 200, JSON.stringify(createRes.json));
  const callId = createRes.json.call.callId;
  assert.ok(callId, "Expected generated callId");
  assert.equal(createRes.json.call.status, "RINGING");
  assert.equal(createRes.json.call.activeParticipantCount, 1);
  assert.equal(createRes.json.call.maxParticipants, 10);
  assert.ok(createRes.json.livekit?.token, "Expected LiveKit JWT");
  assert.ok(createRes.json.livekit?.serverUrl, "Expected LiveKit serverUrl");

  // 4. Concurrent 10-participant capacity race over real HTTP + Firestore transaction
  const concurrentJoiners = members.slice(1); // 10 additional members attempting to join
  const joinResults = await Promise.all(
    concurrentJoiners.map((m) =>
      postFn("joinGroupCall", { callId }, m.idToken).then((r) => ({ member: m, ...r }))
    )
  );
  const joinedOk = joinResults.filter((r) => r.status === 200);
  const joinRejected = joinResults.filter((r) => r.status === 409);
  assert.equal(joinedOk.length, 9, `Expected 9 joiners to succeed, got ${joinedOk.length}: ${JSON.stringify(joinResults.map((r) => r.status))}`);
  assert.equal(joinRejected.length, 1);
  assert.equal(joinRejected[0].json.code, "CALL_CAPACITY_REACHED");

  // Verify authoritative Firestore call document reflects exact count = 10
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const snap = await ctx.firestore().doc(`groupCalls/${callId}`).get();
    assert.equal(snap.data().activeParticipantCount, 10);
  });

  // 5. Concurrent screen-share lock acquisition over real HTTP + Firestore transaction
  const sharerA = joinedOk[0].member;
  const sharerB = joinedOk[1].member;
  const [ssA, ssB] = await Promise.all([
    postFn("updateCallPermissions", { callId, requestScreenShare: true }, sharerA.idToken),
    postFn("updateCallPermissions", { callId, requestScreenShare: true }, sharerB.idToken),
  ]);
  const ssSuccesses = [
    { who: sharerA, res: ssA },
    { who: sharerB, res: ssB },
  ].filter((x) => x.res.status === 200);
  const ssConflicts = [ssA, ssB].filter((r) => r.status === 409);
  assert.equal(ssSuccesses.length, 1, "Only one participant may acquire screen share lock");
  assert.equal(ssConflicts.length, 1);
  assert.equal(ssConflicts[0].json.code, "SCREEN_SHARE_BUSY");

  const lockHolder = ssSuccesses[0].who;
  const lockLoser = lockHolder.uid === sharerA.uid ? sharerB : sharerA;

  // Non-holder calling requestScreenShare=false is a no-op and MUST NOT clear holder's lock
  const unauthorizedRelease = await postFn(
    "updateCallPermissions",
    { callId, requestScreenShare: false },
    lockLoser.idToken
  );
  assert.equal(unauthorizedRelease.status, 200);
  assert.equal(unauthorizedRelease.json.call.activeScreenShareUid, lockHolder.uid);

  // Holder releases lock cleanly
  const cleanRelease = await postFn(
    "updateCallPermissions",
    { callId, requestScreenShare: false },
    lockHolder.idToken
  );
  assert.equal(cleanRelease.status, 200);
  assert.equal(cleanRelease.json.call.activeScreenShareUid, "");

  // 6. Moderator controls: hostSpeakingOnly + lockScreenShareToModerators + muteAllParticipants
  const modUpdateRes = await postFn(
    "updateCallPermissions",
    {
      callId,
      hostSpeakingOnly: true,
      lockScreenShareToModerators: true,
      muteAllParticipants: true,
    },
    host.idToken
  );
  assert.equal(modUpdateRes.status, 200, JSON.stringify(modUpdateRes.json));
  assert.equal(modUpdateRes.json.call.hostSpeakingOnly, true);
  assert.equal(modUpdateRes.json.call.lockScreenShareToModerators, true);
  assert.ok(Array.isArray(modUpdateRes.json.participants));

  // Regular member cannot acquire screen share when lockScreenShareToModerators is enabled
  const lockedShareAttempt = await postFn(
    "updateCallPermissions",
    { callId, requestScreenShare: true },
    sharerA.idToken
  );
  assert.equal(lockedShareAttempt.status, 403);
  assert.equal(lockedShareAttempt.json.code, "SCREEN_SHARE_FORBIDDEN");

  // Verify issued LiveKit JWT for regular member omits MICROPHONE & SCREEN_SHARE grants
  const refreshMemberRes = await postFn("issueLiveKitToken", { callId }, sharerA.idToken);
  assert.equal(refreshMemberRes.status, 200);
  const apiKey = process.env.LIVEKIT_API_KEY;
  const apiSecret = process.env.LIVEKIT_API_SECRET;
  if (apiKey && apiSecret) {
    const verifier = new TokenVerifier(apiKey, apiSecret);
    const claims = await verifier.verify(refreshMemberRes.json.livekit.token);
    const sources = claims.video.canPublishSources || [];
    assert.equal(sources.includes("microphone"), false);
    assert.equal(sources.includes("screen_share"), false);
    assert.equal(sources.includes("screen_share_audio"), false);
    assert.equal(sources.includes("camera"), true);
  }

  // 7. Remove participant & enforce token revocation / no rejoin
  const removedUser = joinedOk[2].member;
  const removeRes = await postFn(
    "removeCallParticipant",
    { callId, targetUid: removedUser.uid },
    host.idToken
  );
  assert.equal(removeRes.status, 200, JSON.stringify(removeRes.json));

  const revokedTokenRes = await postFn("issueLiveKitToken", { callId }, removedUser.idToken);
  assert.equal(revokedTokenRes.status, 403);
  assert.ok(
    ["PARTICIPANT_REMOVED", "TOKEN_REVOKED"].includes(revokedTokenRes.json.code),
    `Expected revocation code, got ${revokedTokenRes.json.code}`
  );

  const revokedJoinRes = await postFn("joinGroupCall", { callId }, removedUser.idToken);
  assert.equal(revokedJoinRes.status, 403);
  assert.equal(revokedJoinRes.json.code, "PARTICIPANT_REMOVED");

  // 8. End call & enforce terminal call lock
  const endRes = await postFn("endGroupCall", { callId }, host.idToken);
  assert.equal(endRes.status, 200);
  assert.equal(endRes.json.call.status, "ENDED");

  const postEndTokenRes = await postFn("issueLiveKitToken", { callId }, host.idToken);
  assert.equal(postEndTokenRes.status, 410);
  assert.equal(postEndTokenRes.json.code, "CALL_ALREADY_ENDED");
});
