"use strict";

const crypto = require("crypto");
const { TrackSource } = require("livekit-server-sdk");
const { makeError } = require("../monetization/monetizationService");
const { GROUP_ROLES } = require("../bot/botConstants");
const {
  emitSystemGroupMessage,
  requireActiveGroupAndMember,
  resolveUserProfile,
} = require("../bot/botMembership");
const {
  CALL_ID_PREFIX,
  CALL_ROLES,
  CALL_STATUS,
  CALL_TYPES,
  DEFAULT_CALL_MAX_TTL_MS,
  DEFAULT_RING_INVITE_TTL_MS,
  INVITE_STATES,
  MAX_GROUP_CALL_PARTICIPANTS,
  PARTICIPANT_STATES,
  ROOM_NAME_PREFIX,
} = require("./callConstants");
const {
  buildPublishSources,
  createParticipantJwt,
  createRoomService,
  verifyLiveKitWebhook,
} = require("./livekitService");

function isTerminalCallStatus(status) {
  return status === CALL_STATUS.ENDED || status === CALL_STATUS.EXPIRED;
}

function isCallModeratorRole(callRole) {
  return callRole === CALL_ROLES.HOST || callRole === CALL_ROLES.MODERATOR;
}

function isGroupAdminRole(groupRole) {
  return groupRole === GROUP_ROLES.OWNER || groupRole === GROUP_ROLES.ADMIN;
}

function formatDurationShort(durationMs) {
  const totalSec = Math.max(0, Math.floor(durationMs / 1000));
  const mins = Math.floor(totalSec / 60);
  const secs = totalSec % 60;
  if (mins >= 60) {
    const hrs = Math.floor(mins / 60);
    const remMins = mins % 60;
    return `${hrs}h ${remMins}m`;
  }
  return mins > 0 ? `${mins}m ${secs}s` : `${secs}s`;
}

async function assertCallingSystemAllowed({ rtdb, uid, callType = CALL_TYPES.AUDIO }) {
  if (!rtdb) return;
  const [maintSnap, callsEnabledSnap, videoEnabledSnap, modSnap] = await Promise.all([
    rtdb.ref("system/config/maintenanceMode").once("value"),
    rtdb.ref("system/config/callsEnabled").once("value"),
    rtdb.ref("system/config/videoCallsEnabled").once("value"),
    rtdb.ref(`moderation/${uid}`).once("value"),
  ]);
  if (maintSnap.val() === true) {
    throw makeError("ZeroTrace is currently in maintenance mode.", 503, "APP_DISABLED");
  }
  if (callsEnabledSnap.val() === false) {
    throw makeError("Voice and video calling is temporarily disabled.", 503, "FEATURE_DISABLED");
  }
  if (callType === CALL_TYPES.VIDEO && videoEnabledSnap.val() === false) {
    throw makeError("Video calling is temporarily disabled.", 503, "VIDEO_CALLS_DISABLED");
  }
  const mod = modSnap.val() || {};
  if (mod.isSuspended === true) {
    throw makeError("Account is suspended from calling.", 403, "ACCOUNT_SUSPENDED");
  }
  if (mod.canMakeCalls === false) {
    throw makeError("Calling is restricted for this account.", 403, "CALLING_RESTRICTED");
  }
}

async function clearRtdbCallMirrors({ firestore, rtdb, call, participantUids = null }) {
  if (!rtdb || !call) return;
  const uids = new Set(Array.isArray(participantUids) ? participantUids : []);
  if (firestore && uids.size === 0) {
    const pSnap = await firestore.collection(`groupCalls/${call.callId}/participants`).get();
    for (const d of pSnap.docs) {
      uids.add(d.id);
    }
    const gMembersSnap = await firestore.collection(`groups/${call.groupId}/members`).get();
    for (const d of gMembersSnap.docs) {
      if (!d.id.startsWith("bot_")) uids.add(d.id);
    }
  }
  await Promise.all(
    Array.from(uids).flatMap((uid) => [
      rtdb.ref(`groupCallSignals/${uid}/${call.callId}`).remove().catch(() => {}),
      rtdb.ref(`userGroupActiveCalls/${uid}/${call.groupId}`).remove().catch(() => {}),
    ])
  );
}

async function syncRtdbGroupActiveCallBanner({ firestore, rtdb, call, targetUids = null }) {
  if (!rtdb || !call) return;
  if (isTerminalCallStatus(call.status)) {
    await clearRtdbCallMirrors({ firestore, rtdb, call, participantUids: targetUids });
    return;
  }
  let uids = Array.isArray(targetUids) ? targetUids : null;
  if (!uids && firestore) {
    const membersSnap = await firestore.collection(`groups/${call.groupId}/members`).get();
    uids = membersSnap.docs
      .map((d) => d.id)
      .filter((id) => id && !id.startsWith("bot_"))
      .slice(0, 100);
  }
  if (!uids || uids.length === 0) return;

  const banner = {
    callId: call.callId,
    groupId: call.groupId,
    groupName: call.groupName,
    callType: call.callType,
    status: call.status,
    hostUid: call.hostUid,
    hostName: call.hostName || "Member",
    activeParticipantCount: Number(call.activeParticipantCount || 0),
    maxParticipants: Number(call.maxParticipants || MAX_GROUP_CALL_PARTICIPANTS),
    activeScreenShareUid: String(call.activeScreenShareUid || ""),
    startedAt: Number(call.startedAt || call.createdAt || 0),
    expiresAt: Number(call.expiresAt || 0),
    updatedAt: Number(call.updatedAt || Date.now()),
  };
  await Promise.all(
    uids.map((uid) =>
      rtdb.ref(`userGroupActiveCalls/${uid}/${call.groupId}`).set(banner).catch(() => {})
    )
  );
}

async function pushRtdbCallSignal({ rtdb, targetUid, call, inviterName, expiresAt }) {
  if (!rtdb || !targetUid || !call) return;
  await rtdb.ref(`groupCallSignals/${targetUid}/${call.callId}`).set({
    callId: call.callId,
    groupId: call.groupId,
    groupName: call.groupName,
    callType: call.callType,
    inviterUid: call.hostUid,
    inviterName: String(inviterName || call.hostName || "ZeroTrace Member").slice(0, 80),
    status: call.status,
    createdAt: Number(call.createdAt || Date.now()),
    expiresAt: Number(expiresAt || Date.now() + DEFAULT_RING_INVITE_TTL_MS),
  });
}

async function finalizeCallTermination({
  firestore,
  rtdb,
  call,
  group = null,
  status = CALL_STATUS.ENDED,
  endedBy = "system",
  endReason = "ENDED",
  livekitConfig = {},
  roomServiceFactory = null,
  emitChatLog = true,
  now = Date.now(),
}) {
  if (!call) return null;
  if (isTerminalCallStatus(call.status)) {
    return call;
  }

  const finalCall = {
    ...call,
    status,
    endedAt: now,
    endedBy,
    endReason,
    activeParticipantCount: 0,
    activeScreenShareUid: "",
    updatedAt: now,
  };
  await firestore.doc(`groupCalls/${call.callId}`).set(finalCall);

  const [participantsSnap, invitesSnap] = await Promise.all([
    firestore.collection(`groupCalls/${call.callId}/participants`).get(),
    firestore.collection(`groupCalls/${call.callId}/invites`).get(),
  ]);

  await Promise.all([
    ...participantsSnap.docs.map(async (d) => {
      const p = d.data() || {};
      if (p.state === PARTICIPANT_STATES.JOINED || p.state === PARTICIPANT_STATES.INVITED) {
        const nextState =
          p.state === PARTICIPANT_STATES.INVITED
            ? PARTICIPANT_STATES.DECLINED
            : PARTICIPANT_STATES.LEFT;
        await d.ref.set({
          ...p,
          state: nextState,
          leftAt: p.state === PARTICIPANT_STATES.JOINED ? now : Number(p.leftAt || 0),
          tokenVersion: Number(p.tokenVersion || 1) + 1,
          updatedAt: now,
        });
      }
    }),
    ...invitesSnap.docs.map(async (d) => {
      const inv = d.data() || {};
      if (inv.status === INVITE_STATES.PENDING) {
        await d.ref.set({
          ...inv,
          status: status === CALL_STATUS.EXPIRED ? INVITE_STATES.EXPIRED : INVITE_STATES.CANCELLED,
          updatedAt: now,
        });
      }
    }),
  ]);

  const resolvedGroup = group || (await firestore.doc(`groups/${call.groupId}`).get()).data();
  if (resolvedGroup && resolvedGroup.activeCallId === call.callId) {
    await firestore.doc(`groups/${call.groupId}`).set({
      ...resolvedGroup,
      activeCallId: "",
      activeCallType: "",
      activeCallStartedAt: 0,
      activeCallParticipantCount: 0,
      updatedAt: now,
    });
  }

  await clearRtdbCallMirrors({ firestore, rtdb, call: finalCall });

  const roomService = createRoomService(livekitConfig, roomServiceFactory);
  if (roomService && typeof roomService.deleteRoom === "function") {
    await roomService.deleteRoom(call.roomName).catch(() => {});
  }

  if (emitChatLog && resolvedGroup) {
    const duration = formatDurationShort(Math.max(0, now - Number(call.startedAt || call.createdAt || now)));
    const label = call.callType === CALL_TYPES.VIDEO ? "video call" : "voice call";
    await emitSystemGroupMessage({
      firestore,
      rtdb,
      group: resolvedGroup,
      text: `Group ${label} ended (${duration})`,
      now,
    }).catch(() => {});
  }

  return finalCall;
}

async function expireCallIfNeeded({
  firestore,
  rtdb,
  call,
  group = null,
  livekitConfig = {},
  roomServiceFactory = null,
  now = Date.now(),
}) {
  if (!call) return null;
  if (isTerminalCallStatus(call.status)) return call;
  if (Number(call.expiresAt || 0) > 0 && now >= Number(call.expiresAt)) {
    return finalizeCallTermination({
      firestore,
      rtdb,
      call,
      group,
      status: CALL_STATUS.EXPIRED,
      endedBy: "system",
      endReason: "CALL_EXPIRED",
      livekitConfig,
      roomServiceFactory,
      now,
    });
  }
  return call;
}

async function requireCallDoc({
  firestore,
  rtdb,
  callId,
  livekitConfig = {},
  roomServiceFactory = null,
  now = Date.now(),
}) {
  const cleanCallId = String(callId || "").trim();
  if (!cleanCallId) {
    throw makeError("callId is required.", 400, "MISSING_CALL_ID");
  }
  const snap = await firestore.doc(`groupCalls/${cleanCallId}`).get();
  if (!snap.exists) {
    throw makeError("Group call not found.", 404, "CALL_NOT_FOUND");
  }
  const call = await expireCallIfNeeded({
    firestore,
    rtdb,
    call: snap.data(),
    livekitConfig,
    roomServiceFactory,
    now,
  });
  return call;
}

async function listJoinedParticipants(firestore, callId) {
  const snap = await firestore.collection(`groupCalls/${callId}/participants`).get();
  const all = snap.docs.map((d) => d.data() || {});
  const joined = all.filter((p) => p.state === PARTICIPANT_STATES.JOINED);
  const invited = all.filter((p) => p.state === PARTICIPANT_STATES.INVITED);
  return { all, joined, invited };
}

function isTransactionContentionError(err) {
  if (!err) return false;
  if (err.code === 10 || err.code === "aborted" || err.code === "ABORTED") return true;
  const msg = String(err.message || "");
  return /\b(aborted|contention|lock timeout|too much contention)\b/i.test(msg);
}

async function runFirestoreTransaction(firestore, fn, { maxOuterRetries = 8, maxAttempts = 15 } = {}) {
  if (firestore && typeof firestore.runTransaction === "function") {
    for (let attempt = 0; attempt <= maxOuterRetries; attempt += 1) {
      try {
        if (firestore.runTransaction.length >= 2) {
          return await firestore.runTransaction(fn, { maxAttempts });
        }
        return await firestore.runTransaction(fn);
      } catch (err) {
        if (!isTransactionContentionError(err)) {
          throw err;
        }
        if (attempt < maxOuterRetries) {
          const capMs = Math.min(200, 25 * Math.pow(1.4, attempt));
          const jitterMs = Math.floor(Math.random() * capMs) + 15;
          await new Promise((resolve) => setTimeout(resolve, jitterMs));
        }
      }
    }
    throw makeError(
      "Call room is busy; please retry.",
      409,
      "CALL_CONCURRENCY_BUSY"
    );
  }
  const tx = {
    get: (refOrQuery) => refOrQuery.get(),
    set: (ref, data) => ref.set(data),
    delete: (ref) => ref.delete(),
  };
  return fn(tx);
}

async function buildParticipantTokenOrNull({ call, participant, livekitConfig, ttlSeconds, now }) {
  return createParticipantJwt({ call, participant, livekitConfig, ttlSeconds, now });
}

// =========================================================================
// 1. CREATE GROUP CALL
// =========================================================================

async function createGroupCall({
  firestore,
  rtdb,
  actor,
  groupId,
  callType = CALL_TYPES.AUDIO,
  inviteMemberUids = [],
  idempotencyKey = "",
  livekitConfig = {},
  roomServiceFactory = null,
  now = Date.now(),
}) {
  const cleanType = String(callType || CALL_TYPES.AUDIO).trim().toUpperCase();
  if (cleanType !== CALL_TYPES.AUDIO && cleanType !== CALL_TYPES.VIDEO) {
    throw makeError("callType must be AUDIO or VIDEO.", 400, "INVALID_CALL_TYPE");
  }

  await assertCallingSystemAllowed({ rtdb, uid: actor.uid, callType: cleanType });
  const { group, member } = await requireActiveGroupAndMember({
    firestore,
    groupId,
    uid: actor.uid,
  });

  // Check idempotency key or existing active call in this group
  if (group.activeCallId) {
    const existingSnap = await firestore.doc(`groupCalls/${group.activeCallId}`).get();
    if (existingSnap.exists) {
      const existingCall = await expireCallIfNeeded({
        firestore,
        rtdb,
        call: existingSnap.data(),
        group,
        livekitConfig,
        roomServiceFactory,
        now,
      });
      if (existingCall && !isTerminalCallStatus(existingCall.status)) {
        const joinedRes = await joinGroupCall({
          firestore,
          rtdb,
          actor,
          callId: existingCall.callId,
          livekitConfig,
          roomServiceFactory,
          now,
        });
        return {
          ...joinedRes,
          reusedExistingCall: true,
        };
      }
    }
  }

  const cleanIdem = String(idempotencyKey || "").trim().slice(0, 128);
  if (cleanIdem) {
    const existingCallsSnap = await firestore
      .collection("groupCalls")
      .where("groupId", "==", group.groupId)
      .get();
    const matched = existingCallsSnap.docs
      .map((d) => d.data())
      .find((c) => c.idempotencyKey && c.idempotencyKey === cleanIdem);
    if (matched) {
      if (isTerminalCallStatus(matched.status)) {
        throw makeError("Call has already ended.", 410, "CALL_ALREADY_ENDED");
      }
      const pSnap = await firestore.doc(`groupCalls/${matched.callId}/participants/${actor.uid}`).get();
      const participant = pSnap.data();
      const livekit = await buildParticipantTokenOrNull({
        call: matched,
        participant,
        livekitConfig,
        now,
      });
      return {
        call: matched,
        participant,
        participants: [participant],
        livekit,
        reusedExistingCall: true,
      };
    }
  }

  const cleanInvitees = Array.from(
    new Set(
      (Array.isArray(inviteMemberUids) ? inviteMemberUids : [])
        .map((u) => String(u || "").trim())
        .filter((u) => u && u !== actor.uid && !u.startsWith("bot_"))
    )
  );
  if (1 + cleanInvitees.length > MAX_GROUP_CALL_PARTICIPANTS) {
    throw makeError(
      `Group calls support at most ${MAX_GROUP_CALL_PARTICIPANTS} participants including the caller.`,
      409,
      "CALL_CAPACITY_REACHED"
    );
  }

  // Validate all invited UIDs belong to this group on the server
  const validatedInvitees = [];
  for (const targetUid of cleanInvitees) {
    const targetMemberSnap = await firestore.doc(`groups/${group.groupId}/members/${targetUid}`).get();
    if (!targetMemberSnap.exists || targetMemberSnap.data()?.status !== "ACTIVE") {
      throw makeError(`User ${targetUid} is not an active member of this group.`, 403, "NOT_GROUP_MEMBER");
    }
    validatedInvitees.push(targetMemberSnap.data());
  }

  const hostProfile = await resolveUserProfile({ rtdb, uid: actor.uid });
  const callId = `${CALL_ID_PREFIX}${now}_${crypto.randomBytes(5).toString("hex")}`;
  const roomName = `${ROOM_NAME_PREFIX}${group.groupId}_${callId}`.slice(0, 120);
  const call = {
    callId,
    groupId: group.groupId,
    groupName: group.name,
    roomName,
    callType: cleanType,
    status: CALL_STATUS.RINGING,
    hostUid: actor.uid,
    hostName: member.displayName || hostProfile.displayName,
    moderatorUids: [actor.uid],
    removedUids: [],
    maxParticipants: MAX_GROUP_CALL_PARTICIPANTS,
    activeParticipantCount: 1,
    activeScreenShareUid: "",
    allowParticipantMic: true,
    allowParticipantCamera: true,
    allowParticipantScreenShare: true,
    hostSpeakingOnly: false,
    lockScreenShareToModerators: false,
    createdAt: now,
    startedAt: now,
    endedAt: 0,
    endedBy: "",
    endReason: "",
    expiresAt: now + DEFAULT_CALL_MAX_TTL_MS,
    updatedAt: now,
    idempotencyKey: cleanIdem,
  };

  const hostParticipant = {
    uid: actor.uid,
    callId,
    groupId: group.groupId,
    displayName: member.displayName || hostProfile.displayName,
    username: member.username || hostProfile.username || "",
    avatarSeed: member.avatarSeed || hostProfile.avatarSeed || actor.uid,
    groupRole: member.role || GROUP_ROLES.MEMBER,
    callRole: CALL_ROLES.HOST,
    state: PARTICIPANT_STATES.JOINED,
    canPublishAudio: true,
    canPublishVideo: cleanType === CALL_TYPES.VIDEO,
    canPublishScreen: true,
    canSendChat: true,
    isMutedByMod: false,
    isCameraDisabledByMod: false,
    isScreenShareRevokedByMod: false,
    tokenVersion: 1,
    invitedBy: actor.uid,
    invitedAt: now,
    joinedAt: now,
    leftAt: 0,
    removedAt: 0,
    removedBy: "",
    updatedAt: now,
  };

  const createdParticipants = [hostParticipant];
  const pendingInvites = [];
  for (const invMember of validatedInvitees) {
    const invitedParticipant = {
      uid: invMember.uid,
      callId,
      groupId: group.groupId,
      displayName: invMember.displayName || "ZeroTrace Member",
      username: invMember.username || "",
      avatarSeed: invMember.avatarSeed || invMember.uid,
      groupRole: invMember.role || GROUP_ROLES.MEMBER,
      callRole: isGroupAdminRole(invMember.role) ? CALL_ROLES.MODERATOR : CALL_ROLES.PARTICIPANT,
      state: PARTICIPANT_STATES.INVITED,
      canPublishAudio: true,
      canPublishVideo: true,
      canPublishScreen: true,
      canSendChat: true,
      isMutedByMod: false,
      isCameraDisabledByMod: false,
      isScreenShareRevokedByMod: false,
      tokenVersion: 1,
      invitedBy: actor.uid,
      invitedAt: now,
      joinedAt: 0,
      leftAt: 0,
      removedAt: 0,
      removedBy: "",
      updatedAt: now,
    };
    const inviteRecord = {
      callId,
      groupId: group.groupId,
      targetUid: invMember.uid,
      invitedBy: actor.uid,
      status: INVITE_STATES.PENDING,
      createdAt: now,
      updatedAt: now,
      expiresAt: now + DEFAULT_RING_INVITE_TTL_MS,
    };
    createdParticipants.push(invitedParticipant);
    pendingInvites.push({ invitedParticipant, inviteRecord });
  }

  const txOutcome = await runFirestoreTransaction(firestore, async (tx) => {
    const groupRef = firestore.doc(`groups/${group.groupId}`);
    const latestGroupSnap = await tx.get(groupRef);
    const latestGroup = latestGroupSnap.exists ? latestGroupSnap.data() : group;

    let activeCallSnap = null;
    if (latestGroup.activeCallId) {
      activeCallSnap = await tx.get(firestore.doc(`groupCalls/${latestGroup.activeCallId}`));
    }
    const idemCallsSnap = cleanIdem
      ? await tx.get(firestore.collection("groupCalls").where("groupId", "==", group.groupId))
      : null;

    if (activeCallSnap && activeCallSnap.exists) {
      const existingCall = activeCallSnap.data();
      const isExpired = Number(existingCall.expiresAt || 0) > 0 && now >= Number(existingCall.expiresAt);
      if (!isTerminalCallStatus(existingCall.status) && !isExpired) {
        return { reuseCallId: existingCall.callId };
      }
    }

    if (idemCallsSnap) {
      const matched = idemCallsSnap.docs
        .map((d) => d.data())
        .find((c) => c.idempotencyKey && c.idempotencyKey === cleanIdem);
      if (matched) {
        if (isTerminalCallStatus(matched.status)) {
          throw makeError("Call has already ended.", 410, "CALL_ALREADY_ENDED");
        }
        return { reuseCallId: matched.callId };
      }
    }

    const updatedGroup = {
      ...latestGroup,
      activeCallId: callId,
      activeCallType: cleanType,
      activeCallStartedAt: now,
      activeCallParticipantCount: 1,
      updatedAt: now,
    };

    tx.set(firestore.doc(`groupCalls/${callId}`), call);
    tx.set(firestore.doc(`groupCalls/${callId}/participants/${actor.uid}`), hostParticipant);
    for (const { invitedParticipant, inviteRecord } of pendingInvites) {
      tx.set(firestore.doc(`groupCalls/${callId}/participants/${invitedParticipant.uid}`), invitedParticipant);
      tx.set(firestore.doc(`groupCalls/${callId}/invites/${invitedParticipant.uid}`), inviteRecord);
    }
    tx.set(groupRef, updatedGroup);

    return { reuseCallId: "", updatedGroup };
  });

  if (txOutcome.reuseCallId) {
    const joinedRes = await joinGroupCall({
      firestore,
      rtdb,
      actor,
      callId: txOutcome.reuseCallId,
      livekitConfig,
      roomServiceFactory,
      now,
    });
    return {
      ...joinedRes,
      reusedExistingCall: true,
    };
  }

  for (const { invitedParticipant, inviteRecord } of pendingInvites) {
    await pushRtdbCallSignal({
      rtdb,
      targetUid: invitedParticipant.uid,
      call,
      inviterName: hostParticipant.displayName,
      expiresAt: inviteRecord.expiresAt,
    });
  }

  const updatedGroup = txOutcome.updatedGroup;
  await syncRtdbGroupActiveCallBanner({ firestore, rtdb, call });

  // Issue LiveKit room creation & host JWT
  const roomService = createRoomService(livekitConfig, roomServiceFactory);
  if (roomService && typeof roomService.createRoom === "function") {
    await roomService
      .createRoom({
        name: roomName,
        maxParticipants: MAX_GROUP_CALL_PARTICIPANTS,
        emptyTimeout: 300,
        departureTimeout: 45,
        metadata: JSON.stringify({ callId, groupId: group.groupId, callType: cleanType }),
      })
      .catch(() => {});
  }

  const livekit = await buildParticipantTokenOrNull({
    call,
    participant: hostParticipant,
    livekitConfig,
    now,
  });

  const callLabel = cleanType === CALL_TYPES.VIDEO ? "video call" : "voice call";
  await emitSystemGroupMessage({
    firestore,
    rtdb,
    group: updatedGroup,
    text: `${hostParticipant.displayName} started a group ${callLabel}`,
    now,
  }).catch(() => {});

  return {
    call,
    participant: hostParticipant,
    participants: createdParticipants,
    livekit,
    reusedExistingCall: false,
  };
}

// =========================================================================
// 2. INVITE GROUP CALL PARTICIPANT
// =========================================================================

async function inviteGroupCallParticipant({
  firestore,
  rtdb,
  actor,
  callId,
  targetUid,
  livekitConfig = {},
  roomServiceFactory = null,
  now = Date.now(),
}) {
  const cleanTarget = String(targetUid || "").trim();
  if (!cleanTarget || cleanTarget === actor.uid || cleanTarget.startsWith("bot_")) {
    throw makeError("Valid target member UID is required.", 400, "INVALID_TARGET_UID");
  }

  const preCall = await requireCallDoc({ firestore, rtdb, callId, livekitConfig, roomServiceFactory, now });
  if (isTerminalCallStatus(preCall.status)) {
    throw makeError("Cannot invite to an ended or expired call.", 410, "CALL_ALREADY_ENDED");
  }

  const { member: actorGroupMember } = await requireActiveGroupAndMember({
    firestore,
    groupId: preCall.groupId,
    uid: actor.uid,
  });

  // Validate target is active member of the group
  const targetGroupMemberSnap = await firestore.doc(`groups/${preCall.groupId}/members/${cleanTarget}`).get();
  if (!targetGroupMemberSnap.exists || targetGroupMemberSnap.data()?.status !== "ACTIVE") {
    throw makeError("Target user is not an active member of this group.", 403, "NOT_GROUP_MEMBER");
  }
  const targetGroupMember = targetGroupMemberSnap.data();

  await assertCallingSystemAllowed({ rtdb, uid: cleanTarget, callType: preCall.callType });

  const txResult = await runFirestoreTransaction(firestore, async (tx) => {
    const callRef = firestore.doc(`groupCalls/${preCall.callId}`);
    const actorPRef = firestore.doc(`groupCalls/${preCall.callId}/participants/${actor.uid}`);
    const targetPRef = firestore.doc(`groupCalls/${preCall.callId}/participants/${cleanTarget}`);
    const targetInvRef = firestore.doc(`groupCalls/${preCall.callId}/invites/${cleanTarget}`);
    const participantsCol = firestore.collection(`groupCalls/${preCall.callId}/participants`);

    const [callSnap, actorPSnap, existingTargetSnap, existingInviteSnap, allPSnap] = await Promise.all([
      tx.get(callRef),
      tx.get(actorPRef),
      tx.get(targetPRef),
      tx.get(targetInvRef),
      tx.get(participantsCol),
    ]);

    if (!callSnap.exists) {
      throw makeError("Group call not found.", 404, "CALL_NOT_FOUND");
    }
    const call = callSnap.data();
    if (isTerminalCallStatus(call.status)) {
      throw makeError("Cannot invite to an ended or expired call.", 410, "CALL_ALREADY_ENDED");
    }
    if (Number(call.expiresAt || 0) > 0 && now >= Number(call.expiresAt)) {
      return { expiredCall: call };
    }

    const actorParticipant = actorPSnap.data();
    const isMod = isCallModeratorRole(actorParticipant?.callRole) || isGroupAdminRole(actorGroupMember.role);
    if (!actorParticipant || (actorParticipant.state !== PARTICIPANT_STATES.JOINED && !isMod)) {
      throw makeError("You must join the call before inviting other members.", 403, "NOT_IN_CALL");
    }

    if (Array.isArray(call.removedUids) && call.removedUids.includes(cleanTarget)) {
      throw makeError("Removed participants cannot be re-invited to this call.", 403, "PARTICIPANT_REMOVED");
    }

    const existingTarget = existingTargetSnap.data();
    if (existingTarget?.state === PARTICIPANT_STATES.REMOVED) {
      throw makeError("Removed participants cannot be re-invited to this call.", 403, "PARTICIPANT_REMOVED");
    }
    if (existingTarget?.state === PARTICIPANT_STATES.JOINED) {
      throw makeError("User is already in the call.", 409, "DUPLICATE_INVITE");
    }

    const existingInvite = existingInviteSnap.data();
    if (
      existingInvite &&
      existingInvite.status === INVITE_STATES.PENDING &&
      now < Number(existingInvite.expiresAt || 0)
    ) {
      throw makeError("An active invitation is already pending for this member.", 409, "DUPLICATE_INVITE");
    }

    // Enforce 10-participant capacity atomically across currently joined + active pending invites
    const allParticipants = allPSnap.docs.map((d) => d.data() || {});
    const joined = allParticipants.filter((p) => p.state === PARTICIPANT_STATES.JOINED);
    const activeInvited = allParticipants.filter(
      (p) => p.state === PARTICIPANT_STATES.INVITED && p.uid !== cleanTarget
    );
    if (joined.length + activeInvited.length >= Number(call.maxParticipants || MAX_GROUP_CALL_PARTICIPANTS)) {
      throw makeError(
        `Group call capacity limit (${MAX_GROUP_CALL_PARTICIPANTS}) reached.`,
        409,
        "CALL_CAPACITY_REACHED"
      );
    }

    const inviteExpiresAt = now + DEFAULT_RING_INVITE_TTL_MS;
    const participant = {
      uid: cleanTarget,
      callId: call.callId,
      groupId: call.groupId,
      displayName: targetGroupMember.displayName || "ZeroTrace Member",
      username: targetGroupMember.username || "",
      avatarSeed: targetGroupMember.avatarSeed || cleanTarget,
      groupRole: targetGroupMember.role || GROUP_ROLES.MEMBER,
      callRole:
        existingTarget?.callRole ||
        (isGroupAdminRole(targetGroupMember.role) ? CALL_ROLES.MODERATOR : CALL_ROLES.PARTICIPANT),
      state: PARTICIPANT_STATES.INVITED,
      canPublishAudio: existingTarget ? existingTarget.canPublishAudio !== false : true,
      canPublishVideo: existingTarget ? existingTarget.canPublishVideo !== false : true,
      canPublishScreen: existingTarget ? existingTarget.canPublishScreen !== false : true,
      canSendChat: existingTarget ? existingTarget.canSendChat !== false : true,
      isMutedByMod: Boolean(existingTarget?.isMutedByMod),
      isCameraDisabledByMod: Boolean(existingTarget?.isCameraDisabledByMod),
      isScreenShareRevokedByMod: Boolean(existingTarget?.isScreenShareRevokedByMod),
      tokenVersion: Number(existingTarget?.tokenVersion || 1),
      invitedBy: actor.uid,
      invitedAt: now,
      joinedAt: Number(existingTarget?.joinedAt || 0),
      leftAt: Number(existingTarget?.leftAt || 0),
      removedAt: 0,
      removedBy: "",
      updatedAt: now,
    };

    const inviteRecord = {
      callId: call.callId,
      groupId: call.groupId,
      targetUid: cleanTarget,
      invitedBy: actor.uid,
      status: INVITE_STATES.PENDING,
      createdAt: now,
      updatedAt: now,
      expiresAt: inviteExpiresAt,
    };

    tx.set(targetPRef, participant);
    tx.set(targetInvRef, inviteRecord);

    return {
      call,
      invite: inviteRecord,
      participant,
      inviterName: actorParticipant.displayName || actorGroupMember.displayName,
      inviteExpiresAt,
    };
  });

  if (txResult.expiredCall) {
    await finalizeCallTermination({
      firestore,
      rtdb,
      call: txResult.expiredCall,
      status: CALL_STATUS.EXPIRED,
      endedBy: "system",
      endReason: "CALL_EXPIRED",
      livekitConfig,
      roomServiceFactory,
      now,
    });
    throw makeError("Cannot invite to an ended or expired call.", 410, "CALL_ALREADY_ENDED");
  }

  await pushRtdbCallSignal({
    rtdb,
    targetUid: cleanTarget,
    call: txResult.call,
    inviterName: txResult.inviterName,
    expiresAt: txResult.inviteExpiresAt,
  });

  return {
    call: txResult.call,
    invite: txResult.invite,
    participant: txResult.participant,
  };
}

// =========================================================================
// 3. JOIN GROUP CALL
// =========================================================================

async function joinGroupCall({
  firestore,
  rtdb,
  actor,
  callId,
  ttlSeconds,
  livekitConfig = {},
  roomServiceFactory = null,
  now = Date.now(),
}) {
  const preCall = await requireCallDoc({ firestore, rtdb, callId, livekitConfig, roomServiceFactory, now });
  if (isTerminalCallStatus(preCall.status)) {
    throw makeError("This group call has already ended or expired.", 410, "CALL_ALREADY_ENDED");
  }

  await assertCallingSystemAllowed({ rtdb, uid: actor.uid, callType: preCall.callType });
  const { group, member } = await requireActiveGroupAndMember({
    firestore,
    groupId: preCall.groupId,
    uid: actor.uid,
  });

  const profile = await resolveUserProfile({ rtdb, uid: actor.uid });

  const txResult = await runFirestoreTransaction(firestore, async (tx) => {
    const callRef = firestore.doc(`groupCalls/${preCall.callId}`);
    const groupRef = firestore.doc(`groups/${preCall.groupId}`);
    const pRef = firestore.doc(`groupCalls/${preCall.callId}/participants/${actor.uid}`);
    const invRef = firestore.doc(`groupCalls/${preCall.callId}/invites/${actor.uid}`);
    const participantsCol = firestore.collection(`groupCalls/${preCall.callId}/participants`);

    const [callSnap, groupSnap, existingSnap, inviteSnap, allPSnap] = await Promise.all([
      tx.get(callRef),
      tx.get(groupRef),
      tx.get(pRef),
      tx.get(invRef),
      tx.get(participantsCol),
    ]);

    if (!callSnap.exists) {
      throw makeError("Group call not found.", 404, "CALL_NOT_FOUND");
    }
    const call = callSnap.data();
    if (isTerminalCallStatus(call.status)) {
      throw makeError("This group call has already ended or expired.", 410, "CALL_ALREADY_ENDED");
    }
    if (Number(call.expiresAt || 0) > 0 && now >= Number(call.expiresAt)) {
      return { expiredCall: call, latestGroup: groupSnap.exists ? groupSnap.data() : group };
    }

    if (Array.isArray(call.removedUids) && call.removedUids.includes(actor.uid)) {
      throw makeError("You were removed from this call and cannot rejoin.", 403, "PARTICIPANT_REMOVED");
    }

    const existing = existingSnap.data();
    if (existing?.state === PARTICIPANT_STATES.REMOVED) {
      throw makeError("You were removed from this call and cannot rejoin.", 403, "PARTICIPANT_REMOVED");
    }

    const all = allPSnap.docs.map((d) => d.data() || {});
    const joined = all.filter((p) => p.state === PARTICIPANT_STATES.JOINED);
    const alreadyJoined = existing?.state === PARTICIPANT_STATES.JOINED;
    const maxParticipants = Number(call.maxParticipants || MAX_GROUP_CALL_PARTICIPANTS);
    if (!alreadyJoined && joined.length >= maxParticipants) {
      throw makeError(
        `This call already has the maximum ${maxParticipants} participants.`,
        409,
        "CALL_CAPACITY_REACHED"
      );
    }

    const resolvedRole = whenCallRoleForMember({ call, existing, groupMember: member, uid: actor.uid });
    const participant = {
      uid: actor.uid,
      callId: call.callId,
      groupId: call.groupId,
      displayName: member.displayName || profile.displayName,
      username: member.username || profile.username || "",
      avatarSeed: member.avatarSeed || profile.avatarSeed || actor.uid,
      groupRole: member.role || GROUP_ROLES.MEMBER,
      callRole: resolvedRole,
      state: PARTICIPANT_STATES.JOINED,
      canPublishAudio: existing ? existing.canPublishAudio !== false : call.allowParticipantMic !== false,
      canPublishVideo: existing ? existing.canPublishVideo !== false : call.allowParticipantCamera !== false,
      canPublishScreen: existing ? existing.canPublishScreen !== false : call.allowParticipantScreenShare !== false,
      canSendChat: existing ? existing.canSendChat !== false : true,
      isMutedByMod: Boolean(existing?.isMutedByMod),
      isCameraDisabledByMod: Boolean(existing?.isCameraDisabledByMod),
      isScreenShareRevokedByMod: Boolean(existing?.isScreenShareRevokedByMod),
      tokenVersion: Number(existing?.tokenVersion || 1),
      invitedBy: existing?.invitedBy || actor.uid,
      invitedAt: Number(existing?.invitedAt || now),
      joinedAt: alreadyJoined ? Number(existing?.joinedAt || now) : now,
      leftAt: 0,
      removedAt: 0,
      removedBy: "",
      updatedAt: now,
    };

    const nextParticipantsMap = new Map(all.map((p) => [p.uid, p]));
    nextParticipantsMap.set(participant.uid, participant);
    const nextParticipants = Array.from(nextParticipantsMap.values());
    const nextJoinedCount = nextParticipants.filter((p) => p.state === PARTICIPANT_STATES.JOINED).length;
    const nextMods = Array.from(
      new Set([
        ...(Array.isArray(call.moderatorUids) ? call.moderatorUids : []),
        ...(isCallModeratorRole(resolvedRole) ? [actor.uid] : []),
      ])
    );

    const updatedCall = {
      ...call,
      status: CALL_STATUS.ACTIVE,
      moderatorUids: nextMods,
      activeParticipantCount: nextJoinedCount,
      updatedAt: now,
    };

    const latestGroup = groupSnap.exists ? groupSnap.data() : group;
    const updatedGroup = {
      ...latestGroup,
      activeCallId: call.callId,
      activeCallType: call.callType,
      activeCallStartedAt: call.startedAt || call.createdAt,
      activeCallParticipantCount: nextJoinedCount,
      updatedAt: now,
    };

    tx.set(pRef, participant);
    if (inviteSnap.exists) {
      tx.set(invRef, {
        ...inviteSnap.data(),
        status: INVITE_STATES.ACCEPTED,
        updatedAt: now,
      });
    }
    tx.set(callRef, updatedCall);
    tx.set(groupRef, updatedGroup);

    return {
      updatedCall,
      participant,
      nextParticipants,
    };
  });

  if (txResult.expiredCall) {
    await finalizeCallTermination({
      firestore,
      rtdb,
      call: txResult.expiredCall,
      group: txResult.latestGroup,
      status: CALL_STATUS.EXPIRED,
      endedBy: "system",
      endReason: "CALL_EXPIRED",
      livekitConfig,
      roomServiceFactory,
      now,
    });
    throw makeError("This group call has already ended or expired.", 410, "CALL_ALREADY_ENDED");
  }

  if (rtdb) {
    await rtdb.ref(`groupCallSignals/${actor.uid}/${txResult.updatedCall.callId}`).remove().catch(() => {});
  }

  await syncRtdbGroupActiveCallBanner({ firestore, rtdb, call: txResult.updatedCall });

  const livekit = await buildParticipantTokenOrNull({
    call: txResult.updatedCall,
    participant: txResult.participant,
    livekitConfig,
    ttlSeconds,
    now,
  });

  return {
    call: txResult.updatedCall,
    participant: txResult.participant,
    participants: txResult.nextParticipants,
    livekit,
  };
}

function whenCallRoleForMember({ call, existing, groupMember, uid }) {
  if (uid === call.hostUid) return CALL_ROLES.HOST;
  if (existing?.callRole === CALL_ROLES.MODERATOR) return CALL_ROLES.MODERATOR;
  if (Array.isArray(call.moderatorUids) && call.moderatorUids.includes(uid)) return CALL_ROLES.MODERATOR;
  if (isGroupAdminRole(groupMember?.role)) return CALL_ROLES.MODERATOR;
  return CALL_ROLES.PARTICIPANT;
}

// =========================================================================
// 4. ISSUE LIVEKIT TOKEN
// =========================================================================

async function issueLiveKitToken({
  firestore,
  rtdb,
  actor,
  callId,
  ttlSeconds,
  expectedTokenVersion = null,
  livekitConfig = {},
  roomServiceFactory = null,
  now = Date.now(),
}) {
  const call = await requireCallDoc({ firestore, rtdb, callId, livekitConfig, roomServiceFactory, now });
  if (isTerminalCallStatus(call.status)) {
    throw makeError("Cannot issue token for an ended or expired call.", 410, "CALL_ALREADY_ENDED");
  }

  await assertCallingSystemAllowed({ rtdb, uid: actor.uid, callType: call.callType });
  await requireActiveGroupAndMember({
    firestore,
    groupId: call.groupId,
    uid: actor.uid,
  });

  if (Array.isArray(call.removedUids) && call.removedUids.includes(actor.uid)) {
    throw makeError("Participant was removed from this call.", 403, "PARTICIPANT_REMOVED");
  }

  const pSnap = await firestore.doc(`groupCalls/${call.callId}/participants/${actor.uid}`).get();
  if (!pSnap.exists) {
    throw makeError("You must join the call before requesting a room token.", 403, "NOT_IN_CALL");
  }
  const participant = pSnap.data();
  if (participant.state === PARTICIPANT_STATES.REMOVED) {
    throw makeError("Participant was removed from this call.", 403, "PARTICIPANT_REMOVED");
  }
  if (participant.state !== PARTICIPANT_STATES.JOINED) {
    throw makeError("Participant is not currently active in this call.", 403, "NOT_IN_CALL");
  }
  if (
    expectedTokenVersion !== null &&
    expectedTokenVersion !== undefined &&
    Number(expectedTokenVersion) !== Number(participant.tokenVersion || 1)
  ) {
    throw makeError("Call credentials have been revoked.", 403, "TOKEN_REVOKED");
  }

  const livekit = await buildParticipantTokenOrNull({
    call,
    participant,
    livekitConfig,
    ttlSeconds,
    now,
  });

  return {
    callId: call.callId,
    groupId: call.groupId,
    participant,
    livekit,
  };
}

// =========================================================================
// 5. LEAVE OR DECLINE GROUP CALL
// =========================================================================

async function leaveGroupCall({
  firestore,
  rtdb,
  actor,
  callId,
  decline = false,
  livekitConfig = {},
  roomServiceFactory = null,
  now = Date.now(),
}) {
  const preCall = await requireCallDoc({ firestore, rtdb, callId, livekitConfig, roomServiceFactory, now });
  const { group } = await requireActiveGroupAndMember({
    firestore,
    groupId: preCall.groupId,
    uid: actor.uid,
  });

  if (rtdb) {
    await rtdb.ref(`groupCallSignals/${actor.uid}/${preCall.callId}`).remove().catch(() => {});
  }

  if (isTerminalCallStatus(preCall.status)) {
    return { call: preCall, ended: true };
  }

  const txResult = await runFirestoreTransaction(firestore, async (tx) => {
    const callRef = firestore.doc(`groupCalls/${preCall.callId}`);
    const groupRef = firestore.doc(`groups/${preCall.groupId}`);
    const pRef = firestore.doc(`groupCalls/${preCall.callId}/participants/${actor.uid}`);
    const invRef = firestore.doc(`groupCalls/${preCall.callId}/invites/${actor.uid}`);
    const participantsCol = firestore.collection(`groupCalls/${preCall.callId}/participants`);

    const [callSnap, groupSnap, pSnap, invSnap, allPSnap] = await Promise.all([
      tx.get(callRef),
      tx.get(groupRef),
      tx.get(pRef),
      tx.get(invRef),
      tx.get(participantsCol),
    ]);

    if (!callSnap.exists) {
      throw makeError("Group call not found.", 404, "CALL_NOT_FOUND");
    }
    const call = callSnap.data();
    if (isTerminalCallStatus(call.status)) {
      return { call, ended: true, alreadyTerminal: true };
    }

    const participantsByUid = new Map(allPSnap.docs.map((d) => [d.id, d.data() || {}]));
    const existing = pSnap.data();
    if (existing && existing.state !== PARTICIPANT_STATES.REMOVED) {
      const isDecline = Boolean(decline) || existing.state === PARTICIPANT_STATES.INVITED;
      const nextState = isDecline ? PARTICIPANT_STATES.DECLINED : PARTICIPANT_STATES.LEFT;
      const updatedP = {
        ...existing,
        state: nextState,
        leftAt: existing.state === PARTICIPANT_STATES.JOINED ? now : Number(existing.leftAt || 0),
        tokenVersion: Number(existing.tokenVersion || 1) + 1,
        updatedAt: now,
      };
      tx.set(pRef, updatedP);
      participantsByUid.set(actor.uid, updatedP);

      if (invSnap.exists && invSnap.data()?.status === INVITE_STATES.PENDING) {
        tx.set(invRef, {
          ...invSnap.data(),
          status: isDecline ? INVITE_STATES.DECLINED : INVITE_STATES.CANCELLED,
          updatedAt: now,
        });
      }
    }

    const joined = Array.from(participantsByUid.values()).filter((p) => p.state === PARTICIPANT_STATES.JOINED);
    const nextScreenShareUid = call.activeScreenShareUid === actor.uid ? "" : String(call.activeScreenShareUid || "");
    const latestGroup = groupSnap.exists ? groupSnap.data() : group;

    if (joined.length === 0) {
      return {
        shouldFinalize: true,
        call: { ...call, activeScreenShareUid: nextScreenShareUid },
        group: latestGroup,
      };
    }

    const updatedCall = {
      ...call,
      activeParticipantCount: joined.length,
      activeScreenShareUid: nextScreenShareUid,
      updatedAt: now,
    };
    tx.set(callRef, updatedCall);
    tx.set(groupRef, {
      ...latestGroup,
      activeCallId: call.callId,
      activeCallType: call.callType,
      activeCallStartedAt: call.startedAt || call.createdAt,
      activeCallParticipantCount: joined.length,
      updatedAt: now,
    });
    return { call: updatedCall, ended: false, alreadyTerminal: false };
  });

  if (txResult.alreadyTerminal) {
    return { call: txResult.call, ended: true };
  }

  if (txResult.shouldFinalize) {
    const finalCall = await finalizeCallTermination({
      firestore,
      rtdb,
      call: txResult.call,
      group: txResult.group,
      status: CALL_STATUS.ENDED,
      endedBy: actor.uid,
      endReason: decline ? "ALL_DECLINED" : "ALL_LEFT",
      livekitConfig,
      roomServiceFactory,
      now,
    });
    return { call: finalCall, ended: true };
  }

  await syncRtdbGroupActiveCallBanner({ firestore, rtdb, call: txResult.call });
  return { call: txResult.call, ended: false };
}

// =========================================================================
// 6. END GROUP CALL (HOST / MODERATOR)
// =========================================================================

async function endGroupCall({
  firestore,
  rtdb,
  actor,
  callId,
  livekitConfig = {},
  roomServiceFactory = null,
  now = Date.now(),
}) {
  const call = await requireCallDoc({ firestore, rtdb, callId, livekitConfig, roomServiceFactory, now });
  const { group, member } = await requireActiveGroupAndMember({
    firestore,
    groupId: call.groupId,
    uid: actor.uid,
  });

  const pSnap = await firestore.doc(`groupCalls/${call.callId}/participants/${actor.uid}`).get();
  const participant = pSnap.data();
  const canModerate =
    actor.isSuperAdmin ||
    actor.uid === call.hostUid ||
    isCallModeratorRole(participant?.callRole) ||
    isGroupAdminRole(member.role);

  if (!canModerate) {
    throw makeError("Only the call host or a group moderator can end this call.", 403, "FORBIDDEN_CALL_MODERATOR");
  }

  if (isTerminalCallStatus(call.status)) {
    return { call, ended: true, alreadyEnded: true };
  }

  const finalCall = await finalizeCallTermination({
    firestore,
    rtdb,
    call,
    group,
    status: CALL_STATUS.ENDED,
    endedBy: actor.uid,
    endReason: "MODERATOR_ENDED",
    livekitConfig,
    roomServiceFactory,
    now,
  });

  return { call: finalCall, ended: true, alreadyEnded: false };
}

// =========================================================================
// 7. REMOVE CALL PARTICIPANT (HOST / MODERATOR)
// =========================================================================

async function removeCallParticipant({
  firestore,
  rtdb,
  actor,
  callId,
  targetUid,
  livekitConfig = {},
  roomServiceFactory = null,
  now = Date.now(),
}) {
  const cleanTarget = String(targetUid || "").trim();
  if (!cleanTarget || cleanTarget === actor.uid) {
    throw makeError("Select another participant to remove.", 400, "INVALID_TARGET_UID");
  }

  const preCall = await requireCallDoc({ firestore, rtdb, callId, livekitConfig, roomServiceFactory, now });
  if (isTerminalCallStatus(preCall.status)) {
    throw makeError("Cannot modify an ended or expired call.", 410, "CALL_ALREADY_ENDED");
  }

  const { group, member: actorMember } = await requireActiveGroupAndMember({
    firestore,
    groupId: preCall.groupId,
    uid: actor.uid,
  });

  const txResult = await runFirestoreTransaction(firestore, async (tx) => {
    const callRef = firestore.doc(`groupCalls/${preCall.callId}`);
    const groupRef = firestore.doc(`groups/${preCall.groupId}`);
    const actorPRef = firestore.doc(`groupCalls/${preCall.callId}/participants/${actor.uid}`);
    const targetRef = firestore.doc(`groupCalls/${preCall.callId}/participants/${cleanTarget}`);
    const invRef = firestore.doc(`groupCalls/${preCall.callId}/invites/${cleanTarget}`);
    const participantsCol = firestore.collection(`groupCalls/${preCall.callId}/participants`);

    const [callSnap, groupSnap, actorPSnap, targetSnap, invSnap, allPSnap] = await Promise.all([
      tx.get(callRef),
      tx.get(groupRef),
      tx.get(actorPRef),
      tx.get(targetRef),
      tx.get(invRef),
      tx.get(participantsCol),
    ]);

    if (!callSnap.exists) {
      throw makeError("Group call not found.", 404, "CALL_NOT_FOUND");
    }
    const call = callSnap.data();
    if (isTerminalCallStatus(call.status)) {
      throw makeError("Cannot modify an ended or expired call.", 410, "CALL_ALREADY_ENDED");
    }

    const actorParticipant = actorPSnap.data();
    const isHostOrOwner = actor.uid === call.hostUid || actorMember.role === GROUP_ROLES.OWNER || actor.isSuperAdmin;
    const isMod = isHostOrOwner || isCallModeratorRole(actorParticipant?.callRole) || isGroupAdminRole(actorMember.role);

    if (!isMod) {
      throw makeError("Moderator privileges required to remove participants.", 403, "FORBIDDEN_CALL_MODERATOR");
    }

    if (!targetSnap.exists) {
      throw makeError("Target participant not found in this call.", 404, "PARTICIPANT_NOT_FOUND");
    }
    const targetParticipant = targetSnap.data();

    if (cleanTarget === call.hostUid) {
      throw makeError("The call host cannot be removed.", 403, "CANNOT_REMOVE_HOST");
    }
    if (targetParticipant.callRole === CALL_ROLES.MODERATOR && !isHostOrOwner) {
      throw makeError("Only the call host or group owner can remove a moderator.", 403, "HOST_REQUIRED");
    }

    const updatedTarget = {
      ...targetParticipant,
      state: PARTICIPANT_STATES.REMOVED,
      canPublishAudio: false,
      canPublishVideo: false,
      canPublishScreen: false,
      canSendChat: false,
      tokenVersion: Number(targetParticipant.tokenVersion || 1) + 1,
      removedAt: now,
      removedBy: actor.uid,
      updatedAt: now,
    };

    const participantsByUid = new Map(allPSnap.docs.map((d) => [d.id, d.data() || {}]));
    participantsByUid.set(cleanTarget, updatedTarget);

    const nextParticipants = Array.from(participantsByUid.values());
    const joined = nextParticipants.filter((p) => p.state === PARTICIPANT_STATES.JOINED);
    const nextRemovedUids = Array.from(new Set([...(call.removedUids || []), cleanTarget]));
    const nextMods = (call.moderatorUids || []).filter((u) => u !== cleanTarget);
    const nextScreenShareUid = call.activeScreenShareUid === cleanTarget ? "" : String(call.activeScreenShareUid || "");

    const updatedCall = {
      ...call,
      removedUids: nextRemovedUids,
      moderatorUids: nextMods,
      activeParticipantCount: joined.length,
      activeScreenShareUid: nextScreenShareUid,
      updatedAt: now,
    };
    const latestGroup = groupSnap.exists ? groupSnap.data() : group;

    tx.set(targetRef, updatedTarget);
    if (invSnap.exists && invSnap.data()?.status === INVITE_STATES.PENDING) {
      tx.set(invRef, {
        ...invSnap.data(),
        status: INVITE_STATES.CANCELLED,
        updatedAt: now,
      });
    }
    tx.set(callRef, updatedCall);
    tx.set(groupRef, {
      ...latestGroup,
      activeCallParticipantCount: joined.length,
      updatedAt: now,
    });

    return {
      updatedCall,
      updatedTarget,
      nextParticipants,
    };
  });

  if (rtdb) {
    await Promise.all([
      rtdb.ref(`groupCallSignals/${cleanTarget}/${preCall.callId}`).remove().catch(() => {}),
      rtdb.ref(`userGroupActiveCalls/${cleanTarget}/${preCall.groupId}`).remove().catch(() => {}),
    ]);
  }

  await syncRtdbGroupActiveCallBanner({ firestore, rtdb, call: txResult.updatedCall });

  const roomService = createRoomService(livekitConfig, roomServiceFactory);
  if (roomService && typeof roomService.removeParticipant === "function") {
    await roomService
      .removeParticipant(txResult.updatedCall.roomName, cleanTarget, {
        revokeTokenTs: BigInt(Math.ceil(now / 1000)),
      })
      .catch(() => {});
  }

  return {
    call: txResult.updatedCall,
    removedParticipant: txResult.updatedTarget,
    participants: txResult.nextParticipants,
  };
}

// =========================================================================
// 8. UPDATE CALL PERMISSIONS & SCREEN SHARE LOCK
// =========================================================================

async function updateCallPermissions({
  firestore,
  rtdb,
  actor,
  callId,
  body = {},
  livekitConfig = {},
  roomServiceFactory = null,
  now = Date.now(),
}) {
  const preCall = await requireCallDoc({ firestore, rtdb, callId, livekitConfig, roomServiceFactory, now });
  if (isTerminalCallStatus(preCall.status)) {
    throw makeError("Cannot update permissions on an ended or expired call.", 410, "CALL_ALREADY_ENDED");
  }

  const { member: actorMember } = await requireActiveGroupAndMember({
    firestore,
    groupId: preCall.groupId,
    uid: actor.uid,
  });

  const txResult = await runFirestoreTransaction(firestore, async (tx) => {
    const callRef = firestore.doc(`groupCalls/${preCall.callId}`);
    const participantsCol = firestore.collection(`groupCalls/${preCall.callId}/participants`);
    const [callSnap, allPSnap] = await Promise.all([tx.get(callRef), tx.get(participantsCol)]);

    if (!callSnap.exists) {
      throw makeError("Group call not found.", 404, "CALL_NOT_FOUND");
    }
    const call = callSnap.data();
    if (isTerminalCallStatus(call.status)) {
      throw makeError("Cannot update permissions on an ended or expired call.", 410, "CALL_ALREADY_ENDED");
    }
    if (Number(call.expiresAt || 0) > 0 && now >= Number(call.expiresAt)) {
      return { expiredCall: call };
    }

    const participantsByUid = new Map();
    for (const d of allPSnap.docs) {
      const data = d.data();
      if (data && data.uid) {
        participantsByUid.set(data.uid, data);
      }
    }

    const actorParticipant = participantsByUid.get(actor.uid);
    if (!actorParticipant || actorParticipant.state === PARTICIPANT_STATES.REMOVED) {
      throw makeError("You are not an active participant in this call.", 403, "NOT_IN_CALL");
    }

    // Self screen-share lock request / release (transactional)
    if (typeof body.requestScreenShare === "boolean") {
      if (actorParticipant.state !== PARTICIPANT_STATES.JOINED) {
        throw makeError("Join the call before sharing your screen.", 403, "NOT_IN_CALL");
      }
      const actorIsMod =
        isCallModeratorRole(actorParticipant.callRole) || isGroupAdminRole(actorMember.role);
      if (body.requestScreenShare) {
        if (
          !call.allowParticipantScreenShare ||
          !actorParticipant.canPublishScreen ||
          (call.lockScreenShareToModerators && !actorIsMod)
        ) {
          throw makeError("Screen sharing is disabled for your account in this call.", 403, "SCREEN_SHARE_FORBIDDEN");
        }
        if (call.activeScreenShareUid && call.activeScreenShareUid !== actor.uid) {
          const sharer = participantsByUid.get(call.activeScreenShareUid);
          if (sharer && sharer.state === PARTICIPANT_STATES.JOINED) {
            throw makeError(
              "Another participant is already sharing their screen.",
              409,
              "SCREEN_SHARE_BUSY"
            );
          }
        }
        const nextCall = {
          ...call,
          activeScreenShareUid: actor.uid,
          updatedAt: now,
        };
        tx.set(callRef, nextCall);
        return {
          call: nextCall,
          participant: actorParticipant,
          participants: Array.from(participantsByUid.values()),
          livekitSyncUids: [],
        };
      } else {
        const nextCall = {
          ...call,
          activeScreenShareUid: call.activeScreenShareUid === actor.uid ? "" : call.activeScreenShareUid,
          updatedAt: now,
        };
        tx.set(callRef, nextCall);
        return {
          call: nextCall,
          participant: actorParticipant,
          participants: Array.from(participantsByUid.values()),
          livekitSyncUids: [],
        };
      }
    }

    // Moderator permissions / room policy updates
    const isHostOrOwner = actor.uid === call.hostUid || actorMember.role === GROUP_ROLES.OWNER || actor.isSuperAdmin;
    const isMod = isHostOrOwner || isCallModeratorRole(actorParticipant.callRole) || isGroupAdminRole(actorMember.role);
    if (!isMod) {
      throw makeError("Moderator privileges required to update call permissions.", 403, "FORBIDDEN_CALL_MODERATOR");
    }

    const nextCall = {
      ...call,
      hostSpeakingOnly: Boolean(call.hostSpeakingOnly),
      lockScreenShareToModerators: Boolean(call.lockScreenShareToModerators),
      updatedAt: now,
    };
    const livekitSyncUids = new Set();

    if (typeof body.allowParticipantMic === "boolean") {
      nextCall.allowParticipantMic = body.allowParticipantMic;
    }
    if (typeof body.allowParticipantCamera === "boolean") {
      nextCall.allowParticipantCamera = body.allowParticipantCamera;
    }
    if (typeof body.allowParticipantScreenShare === "boolean") {
      nextCall.allowParticipantScreenShare = body.allowParticipantScreenShare;
      if (!body.allowParticipantScreenShare && nextCall.activeScreenShareUid !== call.hostUid) {
        nextCall.activeScreenShareUid = "";
      }
    }
    if (typeof body.hostSpeakingOnly === "boolean") {
      nextCall.hostSpeakingOnly = body.hostSpeakingOnly;
    }
    if (typeof body.lockScreenShareToModerators === "boolean") {
      nextCall.lockScreenShareToModerators = body.lockScreenShareToModerators;
      if (body.lockScreenShareToModerators && nextCall.activeScreenShareUid) {
        const sharer = participantsByUid.get(nextCall.activeScreenShareUid);
        if (!sharer || !isCallModeratorRole(sharer.callRole)) {
          nextCall.activeScreenShareUid = "";
        }
      }
    }
    if (body.stopScreenShare === true && nextCall.activeScreenShareUid) {
      nextCall.activeScreenShareUid = "";
    }

    if (body.muteAllParticipants === true) {
      for (const [uid, participant] of participantsByUid.entries()) {
        if (
          uid !== call.hostUid &&
          uid !== actor.uid &&
          participant.callRole !== CALL_ROLES.HOST &&
          participant.state !== PARTICIPANT_STATES.REMOVED &&
          participant.state !== PARTICIPANT_STATES.LEFT &&
          participant.state !== PARTICIPANT_STATES.DECLINED
        ) {
          const muted = {
            ...participant,
            canPublishAudio: false,
            isMutedByMod: true,
            updatedAt: now,
          };
          tx.set(firestore.doc(`groupCalls/${call.callId}/participants/${uid}`), muted);
          participantsByUid.set(uid, muted);
          livekitSyncUids.add(uid);
        }
      }
    }

    let updatedTarget = null;
    const targetUid = String(body.targetUid || "").trim();
    if (targetUid) {
      const target = participantsByUid.get(targetUid);
      if (!target) {
        throw makeError("Target participant not found in this call.", 404, "PARTICIPANT_NOT_FOUND");
      }
      if (targetUid === call.hostUid && actor.uid !== call.hostUid) {
        throw makeError("Cannot modify host permissions.", 403, "CANNOT_MODIFY_HOST");
      }
      updatedTarget = {
        ...target,
        canPublishAudio: typeof body.canPublishAudio === "boolean" ? body.canPublishAudio : target.canPublishAudio,
        canPublishVideo: typeof body.canPublishVideo === "boolean" ? body.canPublishVideo : target.canPublishVideo,
        canPublishScreen: typeof body.canPublishScreen === "boolean" ? body.canPublishScreen : target.canPublishScreen,
        canSendChat: typeof body.canSendChat === "boolean" ? body.canSendChat : target.canSendChat,
        isMutedByMod: typeof body.canPublishAudio === "boolean" ? !body.canPublishAudio : target.isMutedByMod,
        isCameraDisabledByMod: typeof body.canPublishVideo === "boolean" ? !body.canPublishVideo : target.isCameraDisabledByMod,
        isScreenShareRevokedByMod:
          typeof body.canPublishScreen === "boolean" ? !body.canPublishScreen : target.isScreenShareRevokedByMod,
        updatedAt: now,
      };
      if (body.callRole && isHostOrOwner && targetUid !== call.hostUid) {
        const requestedRole = String(body.callRole).trim().toUpperCase();
        if (requestedRole === CALL_ROLES.MODERATOR || requestedRole === CALL_ROLES.PARTICIPANT) {
          updatedTarget.callRole = requestedRole;
          const modSet = new Set(nextCall.moderatorUids || []);
          if (requestedRole === CALL_ROLES.MODERATOR) modSet.add(targetUid);
          else modSet.delete(targetUid);
          nextCall.moderatorUids = Array.from(modSet);
        }
      }
      if (
        (updatedTarget.canPublishScreen === false ||
          (nextCall.lockScreenShareToModerators && !isCallModeratorRole(updatedTarget.callRole))) &&
        nextCall.activeScreenShareUid === targetUid
      ) {
        nextCall.activeScreenShareUid = "";
      }
      tx.set(firestore.doc(`groupCalls/${call.callId}/participants/${targetUid}`), updatedTarget);
      participantsByUid.set(targetUid, updatedTarget);
      livekitSyncUids.add(targetUid);
    }

    if (
      typeof body.hostSpeakingOnly === "boolean" ||
      typeof body.lockScreenShareToModerators === "boolean" ||
      typeof body.allowParticipantMic === "boolean" ||
      typeof body.allowParticipantCamera === "boolean" ||
      typeof body.allowParticipantScreenShare === "boolean"
    ) {
      for (const participant of participantsByUid.values()) {
        if (participant.state === PARTICIPANT_STATES.JOINED) {
          livekitSyncUids.add(participant.uid);
        }
      }
    }

    tx.set(callRef, nextCall);

    return {
      call: nextCall,
      participant: updatedTarget,
      participants: Array.from(participantsByUid.values()),
      participantsByUid,
      livekitSyncUids: Array.from(livekitSyncUids),
    };
  });

  if (txResult.expiredCall) {
    await finalizeCallTermination({
      firestore,
      rtdb,
      call: txResult.expiredCall,
      status: CALL_STATUS.EXPIRED,
      endedBy: "system",
      endReason: "CALL_EXPIRED",
      livekitConfig,
      roomServiceFactory,
      now,
    });
    throw makeError("Cannot update permissions on an ended or expired call.", 410, "CALL_ALREADY_ENDED");
  }

  await syncRtdbGroupActiveCallBanner({ firestore, rtdb, call: txResult.call });

  if (txResult.livekitSyncUids.length > 0) {
    const roomService = createRoomService(livekitConfig, roomServiceFactory);
    if (roomService && typeof roomService.updateParticipant === "function") {
      await Promise.all(
        txResult.livekitSyncUids.map((uid) => {
          const participant = txResult.participantsByUid.get(uid);
          if (!participant) return Promise.resolve();
          const sources = buildPublishSources(txResult.call, participant);
          return roomService
            .updateParticipant(txResult.call.roomName, uid, {
              permission: {
                canPublish: sources.length > 0,
                canPublishSources: sources,
                canSubscribe: true,
                canPublishData: participant.canSendChat !== false,
              },
            })
            .catch(() => {});
        })
      );
    }
  }

  return {
    call: txResult.call,
    participant: txResult.participant,
    participants: txResult.participants,
  };
}

// =========================================================================
// 9. READ CALL STATE & HISTORY
// =========================================================================

async function getGroupCallState({
  firestore,
  rtdb,
  actor,
  callId,
  livekitConfig = {},
  roomServiceFactory = null,
  now = Date.now(),
}) {
  const call = await requireCallDoc({ firestore, rtdb, callId, livekitConfig, roomServiceFactory, now });
  await requireActiveGroupAndMember({
    firestore,
    groupId: call.groupId,
    uid: actor.uid,
  });
  const pSnap = await firestore.collection(`groupCalls/${call.callId}/participants`).get();
  const participants = pSnap.docs
    .map((d) => d.data())
    .sort((a, b) => Number(a.joinedAt || a.invitedAt || 0) - Number(b.joinedAt || b.invitedAt || 0));
  const myParticipant = participants.find((p) => p.uid === actor.uid) || null;
  return {
    call,
    participants,
    myParticipant,
  };
}

async function listGroupCallHistory({
  firestore,
  actor,
  groupId = "",
  limit = 30,
}) {
  const cleanLimit = Math.max(1, Math.min(100, Number(limit) || 30));
  const cleanGroupId = String(groupId || "").trim();

  if (cleanGroupId) {
    await requireActiveGroupAndMember({ firestore, groupId: cleanGroupId, uid: actor.uid });
    const snap = await firestore.collection("groupCalls").where("groupId", "==", cleanGroupId).get();
    const calls = snap.docs
      .map((d) => d.data())
      .sort((a, b) => Number(b.createdAt || 0) - Number(a.createdAt || 0))
      .slice(0, cleanLimit);
    return { calls };
  }

  const userGroupsSnap = await firestore.collection(`userGroups/${actor.uid}/groups`).get();
  const groupIds = userGroupsSnap.docs.map((d) => d.data()?.groupId || d.id).filter(Boolean);
  const allCalls = [];
  for (const gId of groupIds.slice(0, 25)) {
    const snap = await firestore.collection("groupCalls").where("groupId", "==", gId).get();
    for (const d of snap.docs) {
      allCalls.push(d.data());
    }
  }
  const calls = allCalls
    .sort((a, b) => Number(b.createdAt || 0) - Number(a.createdAt || 0))
    .slice(0, cleanLimit);
  return { calls };
}

// =========================================================================
// 10. LIVEKIT WEBHOOK HANDLER
// =========================================================================

async function handleLiveKitWebhook({
  firestore,
  rtdb,
  rawBody,
  authHeader,
  livekitConfig = {},
  roomServiceFactory = null,
  now = Date.now(),
}) {
  const event = await verifyLiveKitWebhook({ rawBody, authHeader, livekitConfig });
  const eventId = String(event?.id || "").trim();
  if (eventId && firestore) {
    const dedupRef = firestore.doc(`callWebhookEvents/${eventId}`);
    const dedupSnap = await dedupRef.get();
    if (dedupSnap.exists) {
      return { processed: true, duplicate: true, event: event.event };
    }
    await dedupRef.set({ eventId, event: String(event.event || ""), processedAt: now });
  }

  const roomName = String(event?.room?.name || "").trim();
  if (!roomName) {
    return { processed: true, ignored: true, event: String(event?.event || "") };
  }

  const snap = await firestore.collection("groupCalls").where("roomName", "==", roomName).get();
  if (snap.empty) {
    return { processed: true, ignored: true, reason: "ROOM_NOT_TRACKED", event: String(event?.event || "") };
  }
  const call = snap.docs[0].data();
  const eventName = String(event.event || "");
  const participantIdentity = String(event?.participant?.identity || "").trim();

  if (eventName === "room_finished") {
    await finalizeCallTermination({
      firestore,
      rtdb,
      call,
      status: CALL_STATUS.ENDED,
      endedBy: "livekit_webhook",
      endReason: "ROOM_FINISHED",
      livekitConfig,
      roomServiceFactory,
      now,
    });
  } else if (
    (eventName === "participant_left" || eventName === "participant_connection_aborted") &&
    participantIdentity &&
    !isTerminalCallStatus(call.status)
  ) {
    const pRef = firestore.doc(`groupCalls/${call.callId}/participants/${participantIdentity}`);
    const pSnap = await pRef.get();
    if (pSnap.exists && pSnap.data()?.state === PARTICIPANT_STATES.JOINED) {
      await pRef.set({
        ...pSnap.data(),
        state: PARTICIPANT_STATES.LEFT,
        leftAt: now,
        updatedAt: now,
      });
      const { joined } = await listJoinedParticipants(firestore, call.callId);
      const nextScreenShareUid =
        call.activeScreenShareUid === participantIdentity ? "" : String(call.activeScreenShareUid || "");
      if (joined.length === 0) {
        await finalizeCallTermination({
          firestore,
          rtdb,
          call: { ...call, activeScreenShareUid: nextScreenShareUid },
          status: CALL_STATUS.ENDED,
          endedBy: "livekit_webhook",
          endReason: "ALL_LEFT",
          livekitConfig,
          roomServiceFactory,
          now,
        });
      } else {
        const updatedCall = {
          ...call,
          activeParticipantCount: joined.length,
          activeScreenShareUid: nextScreenShareUid,
          updatedAt: now,
        };
        await firestore.doc(`groupCalls/${call.callId}`).set(updatedCall);
        await syncRtdbGroupActiveCallBanner({ firestore, rtdb, call: updatedCall });
      }
    }
  } else if (
    eventName === "track_unpublished" &&
    participantIdentity &&
    call.activeScreenShareUid === participantIdentity &&
    !isTerminalCallStatus(call.status)
  ) {
    const src = Number(event?.track?.source);
    if (src === TrackSource.SCREEN_SHARE || src === TrackSource.SCREEN_SHARE_AUDIO) {
      const updatedCall = {
        ...call,
        activeScreenShareUid: "",
        updatedAt: now,
      };
      await firestore.doc(`groupCalls/${call.callId}`).set(updatedCall);
      await syncRtdbGroupActiveCallBanner({ firestore, rtdb, call: updatedCall });
    }
  }

  return {
    processed: true,
    duplicate: false,
    event: eventName,
    callId: call.callId,
  };
}

module.exports = {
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
  expireCallIfNeeded,
};
