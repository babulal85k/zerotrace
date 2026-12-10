"use strict";

const test = require("node:test");
const assert = require("node:assert/strict");
const crypto = require("node:crypto");
const { AccessToken, TokenVerifier, TrackSource } = require("livekit-server-sdk");
const {
  createGroupCall,
  inviteGroupCallParticipant,
  joinGroupCall,
  issueLiveKitToken,
  leaveGroupCall,
  endGroupCall,
  removeCallParticipant,
  updateCallPermissions,
  getGroupCallState,
  listGroupCallHistory,
  handleLiveKitWebhook,
} = require("../calls/groupCallService");
const {
  CALL_ROLES,
  CALL_STATUS,
  CALL_TYPES,
  MAX_GROUP_CALL_PARTICIPANTS,
  PARTICIPANT_STATES,
} = require("../calls/callConstants");
const { createGroup } = require("../bot/botMembership");

const TEST_LIVEKIT_CONFIG = {
  url: "wss://zerotrace-dev.livekit.local",
  apiKey: "dev_api_key_12345",
  apiSecret: "dev_api_secret_very_long_secret_key_for_hmac_sha256",
};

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
          filters.every(({ field, op, value }) => (op === "==" ? d?.[field] === value : false))
        );
        const docs = entries.map(([p, v]) => makeSnap(p.split("/").pop(), p, v));
        return { empty: docs.length === 0, size: docs.length, docs };
      },
    };
  }
  let txChain = Promise.resolve();
  async function runTransaction(updateFn) {
    const run = txChain.then(async () => {
      let wrote = false;
      const stagedWrites = [];
      const tx = {
        async get(refOrQuery) {
          if (wrote) {
            throw new Error("Firestore transactions require all reads to be executed before all writes.");
          }
          return refOrQuery.get();
        },
        set(ref, val) {
          wrote = true;
          stagedWrites.push({ type: "set", path: ref.path, val: structuredClone(val) });
        },
        delete(ref) {
          wrote = true;
          stagedWrites.push({ type: "delete", path: ref.path });
        },
      };
      const result = await updateFn(tx);
      for (const op of stagedWrites) {
        if (op.type === "set") store.set(op.path, op.val);
        else store.delete(op.path);
      }
      return result;
    });
    txChain = run.catch(() => {});
    return run;
  }
  return { _store: store, doc, collection: (baseCol) => makeQuery(baseCol), runTransaction };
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
        async remove() {
          setAt(path, null);
        },
      };
    },
  };
}

function createMockRoomServiceFactory() {
  const events = [];
  const factory = () => ({
    async createRoom(opts) {
      events.push({ action: "createRoom", opts });
      return { name: opts.name };
    },
    async deleteRoom(room) {
      events.push({ action: "deleteRoom", room });
    },
    async removeParticipant(room, identity, options) {
      events.push({ action: "removeParticipant", room, identity, options });
    },
    async updateParticipant(room, identity, options) {
      events.push({ action: "updateParticipant", room, identity, options });
    },
  });
  factory.events = events;
  return factory;
}

async function setupGroupWithMembers(memberCount = 12) {
  const users = {};
  const memberUids = [];
  for (let i = 1; i <= memberCount; i++) {
    const uid = `u_${i}`;
    users[uid] = { name: `Member ${i}`, username: `member${i}`, avatarSeed: `seed_${i}` };
    if (i > 1) memberUids.push(uid);
  }
  const rtdb = createFakeRtdb({
    users,
    system: {
      config: {
        maintenanceMode: false,
        callsEnabled: true,
        videoCallsEnabled: true,
      },
    },
    moderation: {},
  });
  const firestore = createFakeFirestore();
  const ownerActor = { uid: "u_1", displayName: "Member 1", isSuperAdmin: false, isAdmin: false };
  const { group } = await createGroup({
    firestore,
    rtdb,
    actor: ownerActor,
    payload: {
      name: "Core Squad",
      description: "Group call testing",
      memberUids,
    },
  });
  return { firestore, rtdb, group, ownerActor };
}

async function signWebhook(bodyString, apiKey, apiSecret, ttl = "5m") {
  const sha256 = crypto.createHash("sha256").update(bodyString, "utf8").digest("base64");
  const at = new AccessToken(apiKey, apiSecret, { ttl });
  at.sha256 = sha256;
  return at.toJwt();
}

test("Authenticated call creation issues verifiable short-lived LiveKit token and blocks disabled/suspended/non-members", async () => {
  const { firestore, rtdb, group, ownerActor } = await setupGroupWithMembers(4);
  const roomServiceFactory = createMockRoomServiceFactory();
  const now = 1_750_000_000_000;

  const created = await createGroupCall({
    firestore,
    rtdb,
    actor: ownerActor,
    groupId: group.groupId,
    callType: CALL_TYPES.VIDEO,
    inviteMemberUids: ["u_2"],
    idempotencyKey: "req_1",
    livekitConfig: TEST_LIVEKIT_CONFIG,
    roomServiceFactory,
    now,
  });

  assert.equal(created.call.status, CALL_STATUS.RINGING);
  assert.equal(created.call.maxParticipants, MAX_GROUP_CALL_PARTICIPANTS);
  assert.equal(created.participant.callRole, CALL_ROLES.HOST);
  assert.equal(created.livekit.serverUrl, TEST_LIVEKIT_CONFIG.url);
  assert.ok(created.livekit.ttlSeconds <= 900);

  // Verify LiveKit JWT claims using official TokenVerifier
  const verifier = new TokenVerifier(TEST_LIVEKIT_CONFIG.apiKey, TEST_LIVEKIT_CONFIG.apiSecret);
  const claims = await verifier.verify(created.livekit.token);
  assert.equal(claims.sub, "u_1");
  assert.equal(claims.video.room, created.call.roomName);
  assert.equal(claims.video.roomJoin, true);
  assert.equal(claims.video.roomAdmin, true);
  assert.ok(claims.video.canPublishSources.includes("microphone"));
  assert.ok(claims.video.canPublishSources.includes("camera"));

  // Invited user received RTDB signal
  assert.equal(rtdb._root.groupCallSignals.u_2[created.call.callId].callId, created.call.callId);

  // Non-member cannot create or join a call
  await assert.rejects(
    () =>
      createGroupCall({
        firestore,
        rtdb,
        actor: { uid: "outsider_99" },
        groupId: group.groupId,
        livekitConfig: TEST_LIVEKIT_CONFIG,
        now: now + 100,
      }),
    (err) => err.statusCode === 403 && err.code === "NOT_GROUP_MEMBER"
  );

  await assert.rejects(
    () =>
      joinGroupCall({
        firestore,
        rtdb,
        actor: { uid: "outsider_99" },
        callId: created.call.callId,
        livekitConfig: TEST_LIVEKIT_CONFIG,
        now: now + 200,
      }),
    (err) => err.statusCode === 403 && err.code === "NOT_GROUP_MEMBER"
  );

  // Suspended user blocked from joining
  rtdb._root.moderation.u_3 = { isSuspended: true, canMakeCalls: true };
  await assert.rejects(
    () =>
      joinGroupCall({
        firestore,
        rtdb,
        actor: { uid: "u_3" },
        callId: created.call.callId,
        livekitConfig: TEST_LIVEKIT_CONFIG,
        now: now + 300,
      }),
    (err) => err.statusCode === 403 && err.code === "ACCOUNT_SUSPENDED"
  );
});

test("Capacity limit enforces maximum 10 participants across invites and joins, and blocks duplicate invites", async () => {
  const { firestore, rtdb, group, ownerActor } = await setupGroupWithMembers(12);
  const now = 1_750_000_000_000;

  // Reject creating call directly with > 9 invitees (total > 10)
  await assert.rejects(
    () =>
      createGroupCall({
        firestore,
        rtdb,
        actor: ownerActor,
        groupId: group.groupId,
        inviteMemberUids: ["u_2", "u_3", "u_4", "u_5", "u_6", "u_7", "u_8", "u_9", "u_10", "u_11"],
        livekitConfig: TEST_LIVEKIT_CONFIG,
        now,
      }),
    (err) => err.statusCode === 409 && err.code === "CALL_CAPACITY_REACHED"
  );

  // Create with host only
  const { call } = await createGroupCall({
    firestore,
    rtdb,
    actor: ownerActor,
    groupId: group.groupId,
    callType: CALL_TYPES.AUDIO,
    livekitConfig: TEST_LIVEKIT_CONFIG,
    now,
  });

  // Users 2..10 join (total = 10)
  for (let i = 2; i <= 10; i++) {
    const joined = await joinGroupCall({
      firestore,
      rtdb,
      actor: { uid: `u_${i}` },
      callId: call.callId,
      livekitConfig: TEST_LIVEKIT_CONFIG,
      now: now + i * 100,
    });
    assert.equal(joined.call.activeParticipantCount, i);
  }

  // 11th member cannot join
  await assert.rejects(
    () =>
      joinGroupCall({
        firestore,
        rtdb,
        actor: { uid: "u_11" },
        callId: call.callId,
        livekitConfig: TEST_LIVEKIT_CONFIG,
        now: now + 2000,
      }),
    (err) => err.statusCode === 409 && err.code === "CALL_CAPACITY_REACHED"
  );

  // 11th member cannot be invited while at 10 capacity
  await assert.rejects(
    () =>
      inviteGroupCallParticipant({
        firestore,
        rtdb,
        actor: ownerActor,
        callId: call.callId,
        targetUid: "u_11",
        livekitConfig: TEST_LIVEKIT_CONFIG,
        now: now + 2100,
      }),
    (err) => err.statusCode === 409 && err.code === "CALL_CAPACITY_REACHED"
  );

  // One leaves -> slot opens -> invite u_11 -> duplicate invite fails
  await leaveGroupCall({
    firestore,
    rtdb,
    actor: { uid: "u_10" },
    callId: call.callId,
    livekitConfig: TEST_LIVEKIT_CONFIG,
    now: now + 2200,
  });

  await inviteGroupCallParticipant({
    firestore,
    rtdb,
    actor: ownerActor,
    callId: call.callId,
    targetUid: "u_11",
    livekitConfig: TEST_LIVEKIT_CONFIG,
    now: now + 2300,
  });

  await assert.rejects(
    () =>
      inviteGroupCallParticipant({
        firestore,
        rtdb,
        actor: ownerActor,
        callId: call.callId,
        targetUid: "u_11",
        livekitConfig: TEST_LIVEKIT_CONFIG,
        now: now + 2400,
      }),
    (err) => err.statusCode === 409 && err.code === "DUPLICATE_INVITE"
  );
});

test("Moderator permissions, single screen-share lock, removed member blocking, token revocation, and ended/expired call locks", async () => {
  const { firestore, rtdb, group, ownerActor } = await setupGroupWithMembers(5);
  const roomServiceFactory = createMockRoomServiceFactory();
  const now = 1_750_000_000_000;

  const { call } = await createGroupCall({
    firestore,
    rtdb,
    actor: ownerActor,
    groupId: group.groupId,
    callType: CALL_TYPES.VIDEO,
    livekitConfig: TEST_LIVEKIT_CONFIG,
    roomServiceFactory,
    now,
  });

  await joinGroupCall({
    firestore,
    rtdb,
    actor: { uid: "u_2" },
    callId: call.callId,
    livekitConfig: TEST_LIVEKIT_CONFIG,
    roomServiceFactory,
    now: now + 500,
  });
  await joinGroupCall({
    firestore,
    rtdb,
    actor: { uid: "u_3" },
    callId: call.callId,
    livekitConfig: TEST_LIVEKIT_CONFIG,
    roomServiceFactory,
    now: now + 600,
  });

  // Regular participant u_2 cannot update moderator permissions or remove members or end call
  await assert.rejects(
    () =>
      updateCallPermissions({
        firestore,
        rtdb,
        actor: { uid: "u_2" },
        callId: call.callId,
        body: { targetUid: "u_3", canPublishAudio: false },
        livekitConfig: TEST_LIVEKIT_CONFIG,
        now: now + 650,
      }),
    (err) => err.statusCode === 403 && err.code === "FORBIDDEN_CALL_MODERATOR"
  );

  await assert.rejects(
    () =>
      removeCallParticipant({
        firestore,
        rtdb,
        actor: { uid: "u_2" },
        callId: call.callId,
        targetUid: "u_3",
        livekitConfig: TEST_LIVEKIT_CONFIG,
        now: now + 660,
      }),
    (err) => err.statusCode === 403 && err.code === "FORBIDDEN_CALL_MODERATOR"
  );

  await assert.rejects(
    () =>
      endGroupCall({
        firestore,
        rtdb,
        actor: { uid: "u_2" },
        callId: call.callId,
        livekitConfig: TEST_LIVEKIT_CONFIG,
        now: now + 670,
      }),
    (err) => err.statusCode === 403 && err.code === "FORBIDDEN_CALL_MODERATOR"
  );

  // Single screen-share publisher lock: u_2 acquires -> u_3 gets 409 SCREEN_SHARE_BUSY -> u_2 releases -> u_3 acquires
  await updateCallPermissions({
    firestore,
    rtdb,
    actor: { uid: "u_2" },
    callId: call.callId,
    body: { requestScreenShare: true },
    livekitConfig: TEST_LIVEKIT_CONFIG,
    now: now + 700,
  });

  await assert.rejects(
    () =>
      updateCallPermissions({
        firestore,
        rtdb,
        actor: { uid: "u_3" },
        callId: call.callId,
        body: { requestScreenShare: true },
        livekitConfig: TEST_LIVEKIT_CONFIG,
        now: now + 800,
      }),
    (err) => err.statusCode === 409 && err.code === "SCREEN_SHARE_BUSY"
  );

  // Moderator removes u_2 -> releases u_2's screen share, calls LiveKit removeParticipant with revokeTokenTs, blocks rejoin/token refresh
  await removeCallParticipant({
    firestore,
    rtdb,
    actor: ownerActor,
    callId: call.callId,
    targetUid: "u_2",
    livekitConfig: TEST_LIVEKIT_CONFIG,
    roomServiceFactory,
    now: now + 900,
  });

  assert.ok(
    roomServiceFactory.events.some(
      (e) =>
        e.action === "removeParticipant" &&
        e.identity === "u_2" &&
        typeof e.options?.revokeTokenTs === "bigint"
    )
  );

  await assert.rejects(
    () =>
      joinGroupCall({
        firestore,
        rtdb,
        actor: { uid: "u_2" },
        callId: call.callId,
        livekitConfig: TEST_LIVEKIT_CONFIG,
        now: now + 1000,
      }),
    (err) => err.statusCode === 403 && err.code === "PARTICIPANT_REMOVED"
  );

  await assert.rejects(
    () =>
      issueLiveKitToken({
        firestore,
        rtdb,
        actor: { uid: "u_2" },
        callId: call.callId,
        livekitConfig: TEST_LIVEKIT_CONFIG,
        now: now + 1000,
      }),
    (err) => err.statusCode === 403 && err.code === "PARTICIPANT_REMOVED"
  );

  // Screen share slot is now free for u_3
  const shareRes = await updateCallPermissions({
    firestore,
    rtdb,
    actor: { uid: "u_3" },
    callId: call.callId,
    body: { requestScreenShare: true },
    livekitConfig: TEST_LIVEKIT_CONFIG,
    now: now + 1100,
  });
  assert.equal(shareRes.call.activeScreenShareUid, "u_3");

  // Token refresh rejects negative TTL and stale tokenVersion
  await assert.rejects(
    () =>
      issueLiveKitToken({
        firestore,
        rtdb,
        actor: { uid: "u_3" },
        callId: call.callId,
        ttlSeconds: -5,
        livekitConfig: TEST_LIVEKIT_CONFIG,
        now: now + 1200,
      }),
    (err) => err.statusCode === 400 && err.code === "INVALID_TOKEN_TTL"
  );

  await assert.rejects(
    () =>
      issueLiveKitToken({
        firestore,
        rtdb,
        actor: { uid: "u_3" },
        callId: call.callId,
        expectedTokenVersion: 99,
        livekitConfig: TEST_LIVEKIT_CONFIG,
        now: now + 1200,
      }),
    (err) => err.statusCode === 403 && err.code === "TOKEN_REVOKED"
  );

  // Host ends call -> idempotent and cannot be reactivated
  const ended = await endGroupCall({
    firestore,
    rtdb,
    actor: ownerActor,
    callId: call.callId,
    livekitConfig: TEST_LIVEKIT_CONFIG,
    roomServiceFactory,
    now: now + 2000,
  });
  assert.equal(ended.call.status, CALL_STATUS.ENDED);
  assert.ok(roomServiceFactory.events.some((e) => e.action === "deleteRoom" && e.room === call.roomName));

  await assert.rejects(
    () =>
      joinGroupCall({
        firestore,
        rtdb,
        actor: { uid: "u_4" },
        callId: call.callId,
        livekitConfig: TEST_LIVEKIT_CONFIG,
        now: now + 2100,
      }),
    (err) => err.statusCode === 410 && err.code === "CALL_ALREADY_ENDED"
  );

  // History returns the ended call for group members
  const hist = await listGroupCallHistory({ firestore, actor: { uid: "u_3" }, groupId: group.groupId });
  assert.equal(hist.calls.length, 1);
  assert.equal(hist.calls[0].callId, call.callId);
});

test("Expired call automatically closes and refuses token issuance, and LiveKit webhook signature verification works", async () => {
  const { firestore, rtdb, group, ownerActor } = await setupGroupWithMembers(3);
  const now = 1_750_000_000_000;

  const { call } = await createGroupCall({
    firestore,
    rtdb,
    actor: ownerActor,
    groupId: group.groupId,
    callType: CALL_TYPES.AUDIO,
    livekitConfig: TEST_LIVEKIT_CONFIG,
    now,
  });

  await joinGroupCall({
    firestore,
    rtdb,
    actor: { uid: "u_2" },
    callId: call.callId,
    livekitConfig: TEST_LIVEKIT_CONFIG,
    now: now + 500,
  });

  // Invalid webhook signature is rejected
  const participantLeftPayload = JSON.stringify({
    id: "evt_1",
    event: "participant_left",
    room: { name: call.roomName },
    participant: { identity: "u_2" },
  });

  await assert.rejects(
    () =>
      handleLiveKitWebhook({
        firestore,
        rtdb,
        rawBody: participantLeftPayload,
        authHeader: "invalid.jwt.signature",
        livekitConfig: TEST_LIVEKIT_CONFIG,
        now: now + 1000,
      }),
    (err) => err.statusCode === 401 && err.code === "INVALID_WEBHOOK_SIGNATURE"
  );

  // Valid signed webhook reconciles participant_left
  const validAuth = await signWebhook(
    participantLeftPayload,
    TEST_LIVEKIT_CONFIG.apiKey,
    TEST_LIVEKIT_CONFIG.apiSecret
  );
  const hookRes = await handleLiveKitWebhook({
    firestore,
    rtdb,
    rawBody: participantLeftPayload,
    authHeader: validAuth,
    livekitConfig: TEST_LIVEKIT_CONFIG,
    now: now + 1100,
  });
  assert.equal(hookRes.processed, true);
  assert.equal(hookRes.duplicate, false);

  const stateAfterLeave = await getGroupCallState({
    firestore,
    rtdb,
    actor: ownerActor,
    callId: call.callId,
    livekitConfig: TEST_LIVEKIT_CONFIG,
    now: now + 1200,
  });
  const p2 = stateAfterLeave.participants.find((p) => p.uid === "u_2");
  assert.equal(p2.state, PARTICIPANT_STATES.LEFT);
  assert.equal(stateAfterLeave.call.activeParticipantCount, 1);

  // Duplicate webhook event id is ignored idempotently
  const dupRes = await handleLiveKitWebhook({
    firestore,
    rtdb,
    rawBody: participantLeftPayload,
    authHeader: validAuth,
    livekitConfig: TEST_LIVEKIT_CONFIG,
    now: now + 1250,
  });
  assert.equal(dupRes.duplicate, true);

  // Advancing past expiresAt automatically expires the call and rejects token issuance
  await assert.rejects(
    () =>
      issueLiveKitToken({
        firestore,
        rtdb,
        actor: ownerActor,
        callId: call.callId,
        livekitConfig: TEST_LIVEKIT_CONFIG,
        now: call.expiresAt + 1000,
      }),
    (err) => err.statusCode === 410 && err.code === "CALL_ALREADY_ENDED"
  );

  const expiredState = await getGroupCallState({
    firestore,
    rtdb,
    actor: ownerActor,
    callId: call.callId,
    livekitConfig: TEST_LIVEKIT_CONFIG,
    now: call.expiresAt + 1500,
  });
  assert.equal(expiredState.call.status, CALL_STATUS.EXPIRED);
});

test("Unauthenticated HTTP call creation returns 401 and feature flags reject disabled calls/video with 503", async () => {
  const { createGroupCall: createGroupCallEndpoint } = require("../index");
  const headers = {};
  let statusCode = 0;
  let jsonBody = null;
  const req = {
    method: "POST",
    body: { groupId: "grp_1", callType: "AUDIO" },
    get(name) {
      return name.toLowerCase() === "authorization" ? "" : "";
    },
  };
  const res = {
    set(k, v) {
      headers[k] = v;
    },
    status(code) {
      statusCode = code;
      return this;
    },
    json(payload) {
      jsonBody = payload;
      return this;
    },
    send(payload) {
      jsonBody = payload;
      return this;
    },
  };

  await createGroupCallEndpoint(req, res);
  assert.equal(statusCode, 401);
  assert.match(jsonBody?.error || "", /Bearer/i);

  const { firestore, rtdb, group, ownerActor } = await setupGroupWithMembers(3);

  rtdb._root.system.config.videoCallsEnabled = false;
  await assert.rejects(
    () =>
      createGroupCall({
        firestore,
        rtdb,
        actor: ownerActor,
        groupId: group.groupId,
        callType: CALL_TYPES.VIDEO,
        livekitConfig: TEST_LIVEKIT_CONFIG,
      }),
    (err) => err.statusCode === 503 && err.code === "VIDEO_CALLS_DISABLED"
  );

  rtdb._root.system.config.callsEnabled = false;
  await assert.rejects(
    () =>
      createGroupCall({
        firestore,
        rtdb,
        actor: ownerActor,
        groupId: group.groupId,
        callType: CALL_TYPES.AUDIO,
        livekitConfig: TEST_LIVEKIT_CONFIG,
      }),
    (err) => err.statusCode === 503 && err.code === "FEATURE_DISABLED"
  );
});

test("Host/moderator contract: hostSpeakingOnly, lockScreenShareToModerators, and muteAllParticipants synchronize server, LiveKit grants, and Android snapshot", async () => {
  const { firestore, rtdb, group, ownerActor } = await setupGroupWithMembers(4);
  const roomServiceFactory = createMockRoomServiceFactory();
  const verifier = new TokenVerifier(TEST_LIVEKIT_CONFIG.apiKey, TEST_LIVEKIT_CONFIG.apiSecret);
  const now = 1_750_000_000_000;

  const { call } = await createGroupCall({
    firestore,
    rtdb,
    actor: ownerActor,
    groupId: group.groupId,
    callType: CALL_TYPES.VIDEO,
    livekitConfig: TEST_LIVEKIT_CONFIG,
    roomServiceFactory,
    now,
  });
  assert.equal(call.hostSpeakingOnly, false);
  assert.equal(call.lockScreenShareToModerators, false);

  await joinGroupCall({
    firestore,
    rtdb,
    actor: { uid: "u_2" },
    callId: call.callId,
    livekitConfig: TEST_LIVEKIT_CONFIG,
    roomServiceFactory,
    now: now + 100,
  });
  await joinGroupCall({
    firestore,
    rtdb,
    actor: { uid: "u_3" },
    callId: call.callId,
    livekitConfig: TEST_LIVEKIT_CONFIG,
    roomServiceFactory,
    now: now + 200,
  });

  // Promote u_3 to moderator so moderator vs regular participant distinction is tested
  await updateCallPermissions({
    firestore,
    rtdb,
    actor: ownerActor,
    callId: call.callId,
    body: { targetUid: "u_3", callRole: CALL_ROLES.MODERATOR },
    livekitConfig: TEST_LIVEKIT_CONFIG,
    roomServiceFactory,
    now: now + 300,
  });

  // u_2 acquires screen share initially
  await updateCallPermissions({
    firestore,
    rtdb,
    actor: { uid: "u_2" },
    callId: call.callId,
    body: { requestScreenShare: true },
    livekitConfig: TEST_LIVEKIT_CONFIG,
    roomServiceFactory,
    now: now + 400,
  });

  // Enable hostSpeakingOnly -> u_2 loses MICROPHONE in token & RoomServiceClient, host/u_3 keep MICROPHONE
  const hostSpeakRes = await updateCallPermissions({
    firestore,
    rtdb,
    actor: ownerActor,
    callId: call.callId,
    body: { hostSpeakingOnly: true },
    livekitConfig: TEST_LIVEKIT_CONFIG,
    roomServiceFactory,
    now: now + 500,
  });
  assert.equal(hostSpeakRes.call.hostSpeakingOnly, true);
  assert.ok(Array.isArray(hostSpeakRes.participants) && hostSpeakRes.participants.length === 3);

  const u2Token = await issueLiveKitToken({
    firestore,
    rtdb,
    actor: { uid: "u_2" },
    callId: call.callId,
    livekitConfig: TEST_LIVEKIT_CONFIG,
    now: now + 510,
  });
  const u2Claims = await verifier.verify(u2Token.livekit.token);
  assert.ok(!u2Claims.video.canPublishSources.includes("microphone"));

  const u3Token = await issueLiveKitToken({
    firestore,
    rtdb,
    actor: { uid: "u_3" },
    callId: call.callId,
    livekitConfig: TEST_LIVEKIT_CONFIG,
    now: now + 520,
  });
  const u3Claims = await verifier.verify(u3Token.livekit.token);
  assert.ok(u3Claims.video.canPublishSources.includes("microphone"));

  // Enable lockScreenShareToModerators -> clears non-moderator u_2 activeScreenShareUid, blocks u_2 from requesting, allows moderator u_3
  const lockScreenRes = await updateCallPermissions({
    firestore,
    rtdb,
    actor: ownerActor,
    callId: call.callId,
    body: { lockScreenShareToModerators: true },
    livekitConfig: TEST_LIVEKIT_CONFIG,
    roomServiceFactory,
    now: now + 600,
  });
  assert.equal(lockScreenRes.call.lockScreenShareToModerators, true);
  assert.equal(lockScreenRes.call.activeScreenShareUid, "");

  const u2LockedToken = await issueLiveKitToken({
    firestore,
    rtdb,
    actor: { uid: "u_2" },
    callId: call.callId,
    livekitConfig: TEST_LIVEKIT_CONFIG,
    now: now + 610,
  });
  const u2LockedClaims = await verifier.verify(u2LockedToken.livekit.token);
  assert.ok(!u2LockedClaims.video.canPublishSources.includes("screen_share"));

  await assert.rejects(
    () =>
      updateCallPermissions({
        firestore,
        rtdb,
        actor: { uid: "u_2" },
        callId: call.callId,
        body: { requestScreenShare: true },
        livekitConfig: TEST_LIVEKIT_CONFIG,
        now: now + 620,
      }),
    (err) => err.statusCode === 403 && err.code === "SCREEN_SHARE_FORBIDDEN"
  );

  const u3ShareRes = await updateCallPermissions({
    firestore,
    rtdb,
    actor: { uid: "u_3" },
    callId: call.callId,
    body: { requestScreenShare: true },
    livekitConfig: TEST_LIVEKIT_CONFIG,
    now: now + 630,
  });
  assert.equal(u3ShareRes.call.activeScreenShareUid, "u_3");

  // muteAllParticipants mutes all non-host / non-actor participants and returns updated participants
  const muteAllRes = await updateCallPermissions({
    firestore,
    rtdb,
    actor: ownerActor,
    callId: call.callId,
    body: { muteAllParticipants: true },
    livekitConfig: TEST_LIVEKIT_CONFIG,
    roomServiceFactory,
    now: now + 700,
  });
  const pHost = muteAllRes.participants.find((p) => p.uid === "u_1");
  const p2 = muteAllRes.participants.find((p) => p.uid === "u_2");
  const p3 = muteAllRes.participants.find((p) => p.uid === "u_3");
  assert.equal(pHost.canPublishAudio, true);
  assert.equal(p2.canPublishAudio, false);
  assert.equal(p2.isMutedByMod, true);
  assert.equal(p3.canPublishAudio, false);
  assert.equal(p3.isMutedByMod, true);
});

test("Concurrent joins at capacity limit 10 and concurrent screen-share acquisitions are transactionally serialized", async () => {
  const { firestore, rtdb, group, ownerActor } = await setupGroupWithMembers(12);
  const now = 1_750_000_000_000;

  const { call } = await createGroupCall({
    firestore,
    rtdb,
    actor: ownerActor,
    groupId: group.groupId,
    callType: CALL_TYPES.VIDEO,
    livekitConfig: TEST_LIVEKIT_CONFIG,
    now,
  });

  // Fill to 9 participants sequentially
  for (let i = 2; i <= 9; i++) {
    await joinGroupCall({
      firestore,
      rtdb,
      actor: { uid: `u_${i}` },
      callId: call.callId,
      livekitConfig: TEST_LIVEKIT_CONFIG,
      now: now + i * 10,
    });
  }

  // Concurrently race u_10 and u_11 for the single remaining 10th slot
  const raceResults = await Promise.allSettled([
    joinGroupCall({
      firestore,
      rtdb,
      actor: { uid: "u_10" },
      callId: call.callId,
      livekitConfig: TEST_LIVEKIT_CONFIG,
      now: now + 500,
    }),
    joinGroupCall({
      firestore,
      rtdb,
      actor: { uid: "u_11" },
      callId: call.callId,
      livekitConfig: TEST_LIVEKIT_CONFIG,
      now: now + 500,
    }),
  ]);
  const fulfilledJoins = raceResults.filter((r) => r.status === "fulfilled");
  const rejectedJoins = raceResults.filter((r) => r.status === "rejected");
  assert.equal(fulfilledJoins.length, 1);
  assert.equal(rejectedJoins.length, 1);
  assert.equal(rejectedJoins[0].reason.statusCode, 409);
  assert.equal(rejectedJoins[0].reason.code, "CALL_CAPACITY_REACHED");

  // Concurrently race u_2 and u_3 for the single screen-share publisher slot
  const shareRace = await Promise.allSettled([
    updateCallPermissions({
      firestore,
      rtdb,
      actor: { uid: "u_2" },
      callId: call.callId,
      body: { requestScreenShare: true },
      livekitConfig: TEST_LIVEKIT_CONFIG,
      now: now + 600,
    }),
    updateCallPermissions({
      firestore,
      rtdb,
      actor: { uid: "u_3" },
      callId: call.callId,
      body: { requestScreenShare: true },
      livekitConfig: TEST_LIVEKIT_CONFIG,
      now: now + 600,
    }),
  ]);
  const shareFulfilled = shareRace.filter((r) => r.status === "fulfilled");
  const shareRejected = shareRace.filter((r) => r.status === "rejected");
  assert.equal(shareFulfilled.length, 1);
  assert.equal(shareRejected.length, 1);
  assert.equal(shareRejected[0].reason.statusCode, 409);
  assert.equal(shareRejected[0].reason.code, "SCREEN_SHARE_BUSY");

  const winnerUid = shareFulfilled[0].value.call.activeScreenShareUid;
  const loserUid = winnerUid === "u_2" ? "u_3" : "u_2";

  // Loser attempting release cannot clobber winner's screen-share lock
  const staleRelease = await updateCallPermissions({
    firestore,
    rtdb,
    actor: { uid: loserUid },
    callId: call.callId,
    body: { requestScreenShare: false },
    livekitConfig: TEST_LIVEKIT_CONFIG,
    now: now + 650,
  });
  assert.equal(staleRelease.call.activeScreenShareUid, winnerUid);

  // Winner releases -> loser can now acquire
  await updateCallPermissions({
    firestore,
    rtdb,
    actor: { uid: winnerUid },
    callId: call.callId,
    body: { requestScreenShare: false },
    livekitConfig: TEST_LIVEKIT_CONFIG,
    now: now + 700,
  });
  const afterRelease = await updateCallPermissions({
    firestore,
    rtdb,
    actor: { uid: loserUid },
    callId: call.callId,
    body: { requestScreenShare: true },
    livekitConfig: TEST_LIVEKIT_CONFIG,
    now: now + 750,
  });
  assert.equal(afterRelease.call.activeScreenShareUid, loserUid);
});

test("Firestore transaction contention ABORTED errors retry cleanly and map exhausted contention to 409", async () => {
  const { firestore, rtdb, group, ownerActor } = await setupGroupWithMembers(4);
  const now = 1_750_000_000_000;

  const { call } = await createGroupCall({
    firestore,
    rtdb,
    actor: ownerActor,
    groupId: group.groupId,
    callType: CALL_TYPES.AUDIO,
    livekitConfig: TEST_LIVEKIT_CONFIG,
    now,
  });

  const baseRunTx = firestore.runTransaction;
  let observedMaxAttempts = null;
  let remainingContentionFailures = 3;
  firestore.runTransaction = async function (updateFn, txOptions) {
    observedMaxAttempts = txOptions?.maxAttempts;
    if (remainingContentionFailures > 0) {
      remainingContentionFailures -= 1;
      const aborted = new Error("10 ABORTED: Too much contention on these documents.");
      aborted.code = 10;
      throw aborted;
    }
    return baseRunTx(updateFn);
  };

  const joinRes = await joinGroupCall({
    firestore,
    rtdb,
    actor: { uid: "u_2" },
    callId: call.callId,
    livekitConfig: TEST_LIVEKIT_CONFIG,
    now: now + 100,
  });
  assert.equal(observedMaxAttempts, 15);
  assert.equal(remainingContentionFailures, 0);
  assert.equal(joinRes.call.activeParticipantCount, 2);

  // Persistent contention across all retries yields 409 CALL_CONCURRENCY_BUSY instead of 500
  firestore.runTransaction = async function (_updateFn, _txOptions) {
    const aborted = new Error("10 ABORTED: lock timeout");
    aborted.code = 10;
    throw aborted;
  };
  await assert.rejects(
    () =>
      joinGroupCall({
        firestore,
        rtdb,
        actor: { uid: "u_3" },
        callId: call.callId,
        livekitConfig: TEST_LIVEKIT_CONFIG,
        now: now + 200,
      }),
    (err) => err.statusCode === 409 && err.code === "CALL_CONCURRENCY_BUSY"
  );
});
