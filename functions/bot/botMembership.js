"use strict";

const crypto = require("crypto");
const { makeError } = require("../monetization/monetizationService");
const {
  BOT_STATUS,
  GROUP_PERMISSION_LEVELS,
  GROUP_ROLES,
  GROUP_STATUS,
  NOTIFICATION_PREFS,
  TRIGGER_TYPES,
} = require("./botConstants");
const { assertActiveAdminActor, getGlobalBotPolicy } = require("./botAdmin");
const { writeBotAuditLog } = require("./botAudit");
const { assertCanAccessBot } = require("./botConfiguration");
const { processBotTrigger } = require("./botExecution");
const { checkUserRateLimit } = require("./botRateLimits");
const {
  assertNoScriptContent,
  defaultGroupSettings,
  generateUniqueGroupId,
  hashToken,
  sanitizeAvatarUrl,
  sanitizeDescription,
  sanitizeDisplayName,
  sanitizeGroupSettings,
} = require("./botValidation");
const { deliverGroupMessageFanout } = require("./groupRelayHelper");

function hasGroupPermission(memberRole, requiredLevel) {
  if (!memberRole) return false;
  if (requiredLevel === GROUP_PERMISSION_LEVELS.OWNER_ONLY) {
    return memberRole === GROUP_ROLES.OWNER;
  }
  if (requiredLevel === GROUP_PERMISSION_LEVELS.ADMINS_ONLY) {
    return memberRole === GROUP_ROLES.OWNER || memberRole === GROUP_ROLES.ADMIN;
  }
  return true;
}

async function requireActiveGroupAndMember({ firestore, groupId, uid, requireManagePermission = false, permissionKey = "" }) {
  const cleanGroupId = String(groupId || "").trim();
  if (!cleanGroupId) throw makeError("groupId is required.", 400, "MISSING_GROUP_ID");

  const groupSnap = await firestore.doc(`groups/${cleanGroupId}`).get();
  if (!groupSnap.exists || groupSnap.data()?.status === GROUP_STATUS.DELETED) {
    throw makeError("Group not found.", 404, "GROUP_NOT_FOUND");
  }
  const group = groupSnap.data() || {};

  const memberSnap = await firestore.doc(`groups/${cleanGroupId}/members/${uid}`).get();
  if (!memberSnap.exists || memberSnap.data()?.status !== "ACTIVE") {
    throw makeError("You are not an active member of this group.", 403, "NOT_GROUP_MEMBER");
  }
  const member = memberSnap.data() || {};

  if (requireManagePermission) {
    if (!hasGroupPermission(member.role, GROUP_PERMISSION_LEVELS.ADMINS_ONLY)) {
      throw makeError("Group admin or owner privileges required.", 403, "FORBIDDEN_GROUP_ADMIN");
    }
  }

  if (permissionKey) {
    const level = group.settings?.[permissionKey] || GROUP_PERMISSION_LEVELS.ADMINS_ONLY;
    if (!hasGroupPermission(member.role, level)) {
      throw makeError(`Insufficient group permission for ${permissionKey}.`, 403, "FORBIDDEN_GROUP_PERMISSION");
    }
  }

  return { group, member };
}

async function resolveUserProfile({ rtdb, uid }) {
  if (!rtdb || !uid) return { uid, displayName: "ZeroTrace User", username: "", avatarSeed: "" };
  const snap = await rtdb.ref(`users/${uid}`).once("value");
  const data = snap.val() || {};
  return {
    uid,
    displayName: String(data.name || "ZeroTrace User").slice(0, 80),
    username: String(data.username || "").slice(0, 64),
    avatarSeed: String(data.avatarSeed || "").slice(0, 128),
  };
}

async function emitSystemGroupMessage({ firestore, rtdb, group, text, now = Date.now() }) {
  const msgId = `gsys_${now}_${crypto.randomBytes(4).toString("hex")}`;
  const messageDoc = {
    id: msgId,
    groupId: group.groupId,
    conversationId: group.groupId,
    isGroup: true,
    senderId: "system",
    senderDisplayName: "ZeroTrace",
    senderName: "ZeroTrace",
    senderHandle: "",
    senderType: "SYSTEM",
    type: "SYSTEM",
    content: text,
    timestamp: now,
    isAnnouncement: false,
    deletedForEveryone: false,
    reactions: {},
  };
  await firestore.doc(`groups/${group.groupId}/messages/${msgId}`).set(messageDoc);
  await deliverGroupMessageFanout({ firestore, rtdb, group, messageDoc, now });
  return messageDoc;
}

// =========================================================================
// 1. GROUP LIFECYCLE & MEMBERS
// =========================================================================

async function createGroup({
  firestore,
  rtdb,
  actor,
  payload = {},
  now = Date.now(),
}) {
  const name = sanitizeDisplayName(payload.name, "Group name", 80);
  const description = sanitizeDescription(payload.description || "", 320);
  const category = String(payload.category || "GENERAL").trim().toUpperCase().slice(0, 32);
  const avatarUrl = sanitizeAvatarUrl(payload.avatarUrl || "");
  const settings = sanitizeGroupSettings(payload.settings || {}, defaultGroupSettings());

  const groupId = await generateUniqueGroupId({ firestore });
  const ownerProfile = await resolveUserProfile({ rtdb, uid: actor.uid });

  const initialMemberUids = Array.isArray(payload.memberUids)
    ? [...new Set(payload.memberUids.map((u) => String(u || "").trim()).filter((u) => u && u !== actor.uid && !u.startsWith("bot_")))]
    : [];

  const policy = await getGlobalBotPolicy({ firestore });
  const maxMembers = Number(policy.maxGroupMembersDefault || 256);
  if (initialMemberUids.length + 1 > maxMembers) {
    throw makeError(`Maximum group size is ${maxMembers} members.`, 400, "GROUP_MEMBER_LIMIT_EXCEEDED");
  }

  const group = {
    groupId,
    name,
    description,
    category,
    avatarUrl,
    ownerUid: actor.uid,
    memberCount: 1 + initialMemberUids.length,
    botCount: 0,
    settings,
    status: GROUP_STATUS.ACTIVE,
    createdAt: now,
    updatedAt: now,
    lastMessageText: `Group "${name}" created`,
    lastMessageAt: now,
    pinnedMessageId: "",
  };

  await firestore.doc(`groups/${groupId}`).set(group);

  // Add creator as OWNER
  const ownerMember = {
    uid: actor.uid,
    displayName: ownerProfile.displayName,
    username: ownerProfile.username,
    avatarSeed: ownerProfile.avatarSeed,
    role: GROUP_ROLES.OWNER,
    status: "ACTIVE",
    joinedAt: now,
    addedBy: actor.uid,
    notificationPref: "ALL",
  };
  await firestore.doc(`groups/${groupId}/members/${actor.uid}`).set(ownerMember);
  await firestore.doc(`userGroups/${actor.uid}/groups/${groupId}`).set({
    groupId,
    role: GROUP_ROLES.OWNER,
    notificationPref: "ALL",
    joinedAt: now,
    updatedAt: now,
  });

  // Add initial human members
  const addedMembers = [ownerMember];
  for (const mUid of initialMemberUids) {
    const profile = await resolveUserProfile({ rtdb, uid: mUid });
    const memberDoc = {
      uid: mUid,
      displayName: profile.displayName,
      username: profile.username,
      avatarSeed: profile.avatarSeed,
      role: GROUP_ROLES.MEMBER,
      status: "ACTIVE",
      joinedAt: now,
      addedBy: actor.uid,
      notificationPref: "ALL",
    };
    await firestore.doc(`groups/${groupId}/members/${mUid}`).set(memberDoc);
    await firestore.doc(`userGroups/${mUid}/groups/${groupId}`).set({
      groupId,
      role: GROUP_ROLES.MEMBER,
      notificationPref: "ALL",
      joinedAt: now,
      updatedAt: now,
    });
    addedMembers.push(memberDoc);
  }

  // Optional initial bots (if caller owns bot or is Super Admin)
  const initialBotIds = Array.isArray(payload.botIds)
    ? [...new Set(payload.botIds.map((b) => String(b || "").trim()).filter(Boolean))]
    : [];
  if (settings.botsEnabled && initialBotIds.length > 0 && (actor.isAdmin || actor.isSuperAdmin)) {
    for (const botId of initialBotIds) {
      await addBotToGroup({ firestore, rtdb, actor, groupId, botId, now }).catch(() => {});
    }
  }

  await emitSystemGroupMessage({
    firestore,
    rtdb,
    group,
    text: `${ownerProfile.displayName} created group "${name}"`,
    now,
  });

  return { group, members: addedMembers };
}

async function listMyGroups({ firestore, actor }) {
  const indexSnap = await firestore.collection(`userGroups/${actor.uid}/groups`).get();
  const groups = [];
  for (const doc of indexSnap.docs) {
    const entry = doc.data() || {};
    const groupId = entry.groupId || doc.id;
    const gSnap = await firestore.doc(`groups/${groupId}`).get();
    if (!gSnap.exists) continue;
    const g = gSnap.data() || {};
    if (g.status === GROUP_STATUS.DELETED) continue;
    groups.push({
      ...g,
      myRole: entry.role || GROUP_ROLES.MEMBER,
      notificationPref: entry.notificationPref || "ALL",
    });
  }
  groups.sort((a, b) => Number(b.lastMessageAt || b.updatedAt || 0) - Number(a.lastMessageAt || a.updatedAt || 0));
  return { groups };
}

async function getGroupDetails({ firestore, actor, groupId }) {
  const { group, member } = await requireActiveGroupAndMember({ firestore, groupId, uid: actor.uid });
  const membersSnap = await firestore.collection(`groups/${group.groupId}/members`).get();
  const members = membersSnap.docs
    .map((d) => d.data() || {})
    .filter((m) => m.status === "ACTIVE");

  const botsSnap = await firestore.collection(`groups/${group.groupId}/botMembers`).get();
  const bots = botsSnap.docs
    .map((d) => d.data() || {})
    .filter((b) => b.status === "ACTIVE");

  const pinnedSnap = await firestore.collection(`groups/${group.groupId}/pinnedMessages`).get();
  const pinnedMessages = pinnedSnap.docs
    .map((d) => d.data() || {})
    .sort((a, b) => Number(b.pinnedAt || 0) - Number(a.pinnedAt || 0));

  return {
    group,
    myRole: member.role,
    notificationPref: member.notificationPref || "ALL",
    members,
    bots,
    pinnedMessages,
  };
}

async function updateGroup({ firestore, rtdb, actor, groupId, updates = {}, now = Date.now() }) {
  const { group } = await requireActiveGroupAndMember({
    firestore,
    groupId,
    uid: actor.uid,
    permissionKey: "whoCanEditInfo",
  });

  const next = { ...group };
  if (updates.name !== undefined) {
    next.name = sanitizeDisplayName(updates.name, "Group name", 80);
  }
  if (updates.description !== undefined) {
    next.description = sanitizeDescription(updates.description, 320);
  }
  if (updates.category !== undefined) {
    next.category = String(updates.category || "GENERAL").trim().toUpperCase().slice(0, 32);
  }
  if (updates.avatarUrl !== undefined) {
    next.avatarUrl = sanitizeAvatarUrl(updates.avatarUrl);
  }
  next.updatedAt = now;

  await firestore.doc(`groups/${group.groupId}`).set(next);
  await emitSystemGroupMessage({
    firestore,
    rtdb,
    group: next,
    text: "Group details were updated.",
    now,
  });
  return { group: next };
}

async function updateGroupPermissions({ firestore, actor, groupId, settings = {}, now = Date.now() }) {
  const { group } = await requireActiveGroupAndMember({
    firestore,
    groupId,
    uid: actor.uid,
    requireManagePermission: true,
  });

  const nextSettings = sanitizeGroupSettings(settings, group.settings);
  const nextGroup = {
    ...group,
    settings: nextSettings,
    updatedAt: now,
  };
  await firestore.doc(`groups/${group.groupId}`).set(nextGroup);
  return { group: nextGroup };
}

async function addGroupMembers({ firestore, rtdb, actor, groupId, memberUids = [], now = Date.now() }) {
  const { group } = await requireActiveGroupAndMember({
    firestore,
    groupId,
    uid: actor.uid,
    permissionKey: "whoCanAddMembers",
  });

  if (!Array.isArray(memberUids) || memberUids.length === 0) {
    throw makeError("memberUids array is required.", 400, "MISSING_MEMBER_UIDS");
  }

  const policy = await getGlobalBotPolicy({ firestore });
  const maxMembers = Number(policy.maxGroupMembersDefault || 256);

  const added = [];
  let currentCount = Number(group.memberCount || 1);

  for (const rawUid of memberUids) {
    const uid = String(rawUid || "").trim();
    if (!uid || uid.startsWith("bot_")) continue;
    const existingSnap = await firestore.doc(`groups/${group.groupId}/members/${uid}`).get();
    if (existingSnap.exists && existingSnap.data()?.status === "ACTIVE") continue;

    if (currentCount >= maxMembers) {
      throw makeError(`Group member limit (${maxMembers}) reached.`, 400, "GROUP_MEMBER_LIMIT_EXCEEDED");
    }

    const profile = await resolveUserProfile({ rtdb, uid });
    const memberDoc = {
      uid,
      displayName: profile.displayName,
      username: profile.username,
      avatarSeed: profile.avatarSeed,
      role: GROUP_ROLES.MEMBER,
      status: "ACTIVE",
      joinedAt: now,
      addedBy: actor.uid,
      notificationPref: "ALL",
    };
    await firestore.doc(`groups/${group.groupId}/members/${uid}`).set(memberDoc);
    await firestore.doc(`userGroups/${uid}/groups/${group.groupId}`).set({
      groupId: group.groupId,
      role: GROUP_ROLES.MEMBER,
      notificationPref: "ALL",
      joinedAt: now,
      updatedAt: now,
    });
    added.push(memberDoc);
    currentCount += 1;

    await processBotTrigger({
      firestore,
      rtdb,
      groupId: group.groupId,
      triggerType: TRIGGER_TYPES.NEW_MEMBER_JOINED,
      triggerContext: {
        eventId: `join_${group.groupId}_${uid}_${now}`,
        memberUid: uid,
        memberName: profile.displayName,
      },
      now,
    }).catch(() => {});
  }

  const nextGroup = { ...group, memberCount: currentCount, updatedAt: now };
  await firestore.doc(`groups/${group.groupId}`).set(nextGroup);
  if (added.length > 0) {
    await emitSystemGroupMessage({
      firestore,
      rtdb,
      group: nextGroup,
      text: `${added.map((m) => m.displayName).join(", ")} joined the group.`,
      now,
    });
  }

  return { group: nextGroup, addedMembers: added };
}

async function removeGroupMember({ firestore, rtdb, actor, groupId, targetUid, now = Date.now() }) {
  const cleanTarget = String(targetUid || "").trim();
  if (!cleanTarget) throw makeError("targetUid is required.", 400, "MISSING_TARGET_UID");

  const { group, member: actorMember } = await requireActiveGroupAndMember({
    firestore,
    groupId,
    uid: actor.uid,
    requireManagePermission: true,
  });

  if (cleanTarget === group.ownerUid) {
    throw makeError("Group owner cannot be removed. Transfer ownership first.", 403, "CANNOT_REMOVE_OWNER");
  }

  const targetRef = firestore.doc(`groups/${group.groupId}/members/${cleanTarget}`);
  const targetSnap = await targetRef.get();
  if (!targetSnap.exists || targetSnap.data()?.status !== "ACTIVE") {
    throw makeError("Target member is not active in this group.", 404, "MEMBER_NOT_FOUND");
  }
  const target = targetSnap.data() || {};

  if (target.role === GROUP_ROLES.ADMIN && actorMember.role !== GROUP_ROLES.OWNER) {
    throw makeError("Only the group owner can remove an admin.", 403, "OWNER_REQUIRED_TO_REMOVE_ADMIN");
  }

  await targetRef.delete();
  await firestore.doc(`userGroups/${cleanTarget}/groups/${group.groupId}`).delete().catch(() => {});

  const nextGroup = {
    ...group,
    memberCount: Math.max(1, Number(group.memberCount || 1) - 1),
    updatedAt: now,
  };
  await firestore.doc(`groups/${group.groupId}`).set(nextGroup);
  await emitSystemGroupMessage({
    firestore,
    rtdb,
    group: nextGroup,
    text: `${target.displayName || "Member"} was removed from the group.`,
    now,
  });

  return { removed: true, group: nextGroup };
}

async function promoteGroupAdmin({ firestore, rtdb, actor, groupId, targetUid, now = Date.now() }) {
  const { group, member: actorMember } = await requireActiveGroupAndMember({
    firestore,
    groupId,
    uid: actor.uid,
  });
  if (actorMember.role !== GROUP_ROLES.OWNER) {
    throw makeError("Only the group owner can promote admins.", 403, "OWNER_REQUIRED");
  }
  const cleanTarget = String(targetUid || "").trim();
  const targetRef = firestore.doc(`groups/${group.groupId}/members/${cleanTarget}`);
  const targetSnap = await targetRef.get();
  if (!targetSnap.exists || targetSnap.data()?.status !== "ACTIVE") {
    throw makeError("Target member not found.", 404, "MEMBER_NOT_FOUND");
  }
  const target = targetSnap.data() || {};
  if (target.role === GROUP_ROLES.OWNER) {
    throw makeError("Owner already holds supreme group role.", 400, "TARGET_IS_OWNER");
  }
  const updated = { ...target, role: GROUP_ROLES.ADMIN, updatedAt: now };
  await targetRef.set(updated);
  await firestore.doc(`userGroups/${cleanTarget}/groups/${group.groupId}`).set({
    groupId: group.groupId,
    role: GROUP_ROLES.ADMIN,
    notificationPref: target.notificationPref || "ALL",
    joinedAt: target.joinedAt || now,
    updatedAt: now,
  });
  await emitSystemGroupMessage({
    firestore,
    rtdb,
    group,
    text: `${target.displayName} is now a group admin.`,
    now,
  });
  return { member: updated };
}

async function demoteGroupAdmin({ firestore, rtdb, actor, groupId, targetUid, now = Date.now() }) {
  const { group, member: actorMember } = await requireActiveGroupAndMember({
    firestore,
    groupId,
    uid: actor.uid,
  });
  if (actorMember.role !== GROUP_ROLES.OWNER) {
    throw makeError("Only the group owner can demote admins.", 403, "OWNER_REQUIRED");
  }
  const cleanTarget = String(targetUid || "").trim();
  const targetRef = firestore.doc(`groups/${group.groupId}/members/${cleanTarget}`);
  const targetSnap = await targetRef.get();
  if (!targetSnap.exists || targetSnap.data()?.status !== "ACTIVE") {
    throw makeError("Target member not found.", 404, "MEMBER_NOT_FOUND");
  }
  const target = targetSnap.data() || {};
  if (target.role === GROUP_ROLES.OWNER) {
    throw makeError("Cannot demote the group owner.", 400, "CANNOT_DEMOTE_OWNER");
  }
  const updated = { ...target, role: GROUP_ROLES.MEMBER, updatedAt: now };
  await targetRef.set(updated);
  await firestore.doc(`userGroups/${cleanTarget}/groups/${group.groupId}`).set({
    groupId: group.groupId,
    role: GROUP_ROLES.MEMBER,
    notificationPref: target.notificationPref || "ALL",
    joinedAt: target.joinedAt || now,
    updatedAt: now,
  });
  await emitSystemGroupMessage({
    firestore,
    rtdb,
    group,
    text: `${target.displayName} is no longer a group admin.`,
    now,
  });
  return { member: updated };
}

async function transferGroupOwnership({ firestore, rtdb, actor, groupId, newOwnerUid, now = Date.now() }) {
  const { group, member: actorMember } = await requireActiveGroupAndMember({
    firestore,
    groupId,
    uid: actor.uid,
  });
  if (actorMember.role !== GROUP_ROLES.OWNER) {
    throw makeError("Only the group owner can transfer ownership.", 403, "OWNER_REQUIRED");
  }
  const cleanNewOwner = String(newOwnerUid || "").trim();
  if (!cleanNewOwner || cleanNewOwner === actor.uid) {
    throw makeError("Select another active member to transfer ownership to.", 400, "INVALID_NEW_OWNER");
  }
  const targetRef = firestore.doc(`groups/${group.groupId}/members/${cleanNewOwner}`);
  const targetSnap = await targetRef.get();
  if (!targetSnap.exists || targetSnap.data()?.status !== "ACTIVE") {
    throw makeError("New owner must be an active group member.", 404, "MEMBER_NOT_FOUND");
  }
  const target = targetSnap.data() || {};

  await firestore.doc(`groups/${group.groupId}/members/${actor.uid}`).set({
    ...actorMember,
    role: GROUP_ROLES.ADMIN,
    updatedAt: now,
  });
  await firestore.doc(`userGroups/${actor.uid}/groups/${group.groupId}`).set({
    groupId: group.groupId,
    role: GROUP_ROLES.ADMIN,
    notificationPref: actorMember.notificationPref || "ALL",
    joinedAt: actorMember.joinedAt || now,
    updatedAt: now,
  });

  await targetRef.set({
    ...target,
    role: GROUP_ROLES.OWNER,
    updatedAt: now,
  });
  await firestore.doc(`userGroups/${cleanNewOwner}/groups/${group.groupId}`).set({
    groupId: group.groupId,
    role: GROUP_ROLES.OWNER,
    notificationPref: target.notificationPref || "ALL",
    joinedAt: target.joinedAt || now,
    updatedAt: now,
  });

  const nextGroup = { ...group, ownerUid: cleanNewOwner, updatedAt: now };
  await firestore.doc(`groups/${group.groupId}`).set(nextGroup);
  await emitSystemGroupMessage({
    firestore,
    rtdb,
    group: nextGroup,
    text: `${target.displayName} is now the group owner.`,
    now,
  });
  return { group: nextGroup };
}

async function leaveGroup({ firestore, rtdb, actor, groupId, now = Date.now() }) {
  const { group, member } = await requireActiveGroupAndMember({
    firestore,
    groupId,
    uid: actor.uid,
  });

  const membersSnap = await firestore.collection(`groups/${group.groupId}/members`).get();
  const activeMembers = membersSnap.docs.map((d) => d.data() || {}).filter((m) => m.status === "ACTIVE");

  if (member.role === GROUP_ROLES.OWNER && activeMembers.length > 1) {
    throw makeError(
      "Group owner must transfer ownership or delete the group before leaving.",
      409,
      "OWNER_MUST_TRANSFER_BEFORE_LEAVING"
    );
  }

  await firestore.doc(`groups/${group.groupId}/members/${actor.uid}`).delete();
  await firestore.doc(`userGroups/${actor.uid}/groups/${group.groupId}`).delete().catch(() => {});

  if (activeMembers.length <= 1) {
    return deleteGroup({ firestore, actor, groupId, forceEmptyOwner: true, now });
  }

  const nextGroup = {
    ...group,
    memberCount: Math.max(1, activeMembers.length - 1),
    updatedAt: now,
  };
  await firestore.doc(`groups/${group.groupId}`).set(nextGroup);
  await emitSystemGroupMessage({
    firestore,
    rtdb,
    group: nextGroup,
    text: `${member.displayName} left the group.`,
    now,
  });
  return { left: true, group: nextGroup };
}

async function deleteGroup({ firestore, actor, groupId, forceEmptyOwner = false, now = Date.now() }) {
  const cleanGroupId = String(groupId || "").trim();
  const groupSnap = await firestore.doc(`groups/${cleanGroupId}`).get();
  if (!groupSnap.exists || groupSnap.data()?.status === GROUP_STATUS.DELETED) {
    throw makeError("Group not found.", 404, "GROUP_NOT_FOUND");
  }
  const group = groupSnap.data() || {};
  if (!actor.isSuperAdmin && group.ownerUid !== actor.uid) {
    throw makeError("Only the group owner can delete this group.", 403, "OWNER_REQUIRED");
  }

  // Cleanup userGroups index
  const membersSnap = await firestore.collection(`groups/${cleanGroupId}/members`).get();
  for (const mDoc of membersSnap.docs) {
    const uid = mDoc.data()?.uid || mDoc.id;
    await firestore.doc(`userGroups/${uid}/groups/${cleanGroupId}`).delete().catch(() => {});
    await mDoc.ref.delete().catch(() => {});
  }

  // Cleanup botMembers & botGroupIndex
  const botSnap = await firestore.collection(`groups/${cleanGroupId}/botMembers`).get();
  for (const bDoc of botSnap.docs) {
    const botId = bDoc.data()?.botId || bDoc.id;
    await firestore.doc(`botGroupIndex/${botId}/groups/${cleanGroupId}`).delete().catch(() => {});
    await bDoc.ref.delete().catch(() => {});
  }

  await firestore.doc(`groups/${cleanGroupId}`).set({
    ...group,
    status: GROUP_STATUS.DELETED,
    deletedAt: now,
    deletedBy: actor.uid,
    updatedAt: now,
    leftEmpty: Boolean(forceEmptyOwner),
  });

  return { deleted: true, groupId: cleanGroupId };
}

// =========================================================================
// 2. GROUP INVITATIONS & JOIN REQUESTS
// =========================================================================

async function createGroupInvitation({
  firestore,
  actor,
  groupId,
  maxUses = 25,
  expiresInMs = 7 * 24 * 3600_000,
  approvalRequired = null,
  now = Date.now(),
}) {
  await checkUserRateLimit({ firestore, scope: "groupInvite", uid: actor.uid, maxCount: 25, windowMs: 3600_000, now });
  const { group } = await requireActiveGroupAndMember({
    firestore,
    groupId,
    uid: actor.uid,
    permissionKey: "whoCanInvite",
  });

  const safeMaxUses = Math.min(250, Math.max(1, Number(maxUses || 25)));
  const safeExpiresIn = Math.min(30 * 24 * 3600_000, Math.max(60_000, Number(expiresInMs || 7 * 24 * 3600_000)));
  const rawToken = crypto.randomBytes(18).toString("base64url");
  const tokenHash = hashToken(rawToken);
  const inviteId = `ginv_${now}_${crypto.randomBytes(4).toString("hex")}`;

  const invitation = {
    inviteId,
    tokenHash,
    groupId: group.groupId,
    groupName: group.name,
    groupCategory: group.category || "GENERAL",
    createdBy: actor.uid,
    maxUses: safeMaxUses,
    usedCount: 0,
    approvalRequired: approvalRequired !== null ? Boolean(approvalRequired) : Boolean(group.settings?.requireJoinApproval),
    status: "ACTIVE",
    createdAt: now,
    expiresAt: now + safeExpiresIn,
  };

  await firestore.doc(`groups/${group.groupId}/invitations/${inviteId}`).set(invitation);
  await firestore.doc(`groupInviteTokens/${tokenHash}`).set(invitation);

  return {
    invitation: {
      ...invitation,
      inviteUrl: `https://zerotrace.chat/group-invite/${rawToken}`,
      rawToken,
    },
  };
}

async function revokeGroupInvitation({ firestore, actor, groupId, inviteId, now = Date.now() }) {
  const { group } = await requireActiveGroupAndMember({
    firestore,
    groupId,
    uid: actor.uid,
    requireManagePermission: true,
  });
  const ref = firestore.doc(`groups/${group.groupId}/invitations/${inviteId}`);
  const snap = await ref.get();
  if (!snap.exists) throw makeError("Invitation not found.", 404, "INVITE_NOT_FOUND");
  const inv = snap.data() || {};
  const updated = { ...inv, status: "REVOKED", revokedAt: now, revokedBy: actor.uid };
  await ref.set(updated);
  if (inv.tokenHash) {
    await firestore.doc(`groupInviteTokens/${inv.tokenHash}`).set(updated);
  }
  return { invitation: updated };
}

async function previewGroupInvitation({ firestore, token, now = Date.now() }) {
  const cleanToken = String(token || "").trim();
  if (!cleanToken) throw makeError("Invite token is required.", 400, "MISSING_TOKEN");
  const tokenHash = hashToken(cleanToken);
  const snap = await firestore.doc(`groupInviteTokens/${tokenHash}`).get();
  if (!snap.exists) throw makeError("Group invitation not found.", 404, "INVITE_NOT_FOUND");
  const inv = snap.data() || {};
  if (inv.status !== "ACTIVE" || Number(inv.expiresAt || 0) <= now || Number(inv.usedCount || 0) >= Number(inv.maxUses || 1)) {
    throw makeError("Group invitation is expired or revoked.", 410, "INVITE_UNAVAILABLE");
  }
  const gSnap = await firestore.doc(`groups/${inv.groupId}`).get();
  const group = gSnap.exists ? gSnap.data() || {} : {};
  if (group.status === GROUP_STATUS.DELETED) {
    throw makeError("Group no longer exists.", 404, "GROUP_NOT_FOUND");
  }
  return {
    groupId: inv.groupId,
    groupName: group.name || inv.groupName,
    description: group.description || "",
    memberCount: Number(group.memberCount || 1),
    approvalRequired: Boolean(inv.approvalRequired || group.settings?.requireJoinApproval),
    expiresAt: inv.expiresAt,
  };
}

async function joinGroup({ firestore, rtdb, actor, token, now = Date.now() }) {
  await checkUserRateLimit({ firestore, scope: "groupJoin", uid: actor.uid, maxCount: 20, windowMs: 3600_000, now });
  const cleanToken = String(token || "").trim();
  if (!cleanToken) throw makeError("Invite token is required.", 400, "MISSING_TOKEN");

  const tokenHash = hashToken(cleanToken);
  const tokenSnap = await firestore.doc(`groupInviteTokens/${tokenHash}`).get();
  if (!tokenSnap.exists) throw makeError("Group invitation not found.", 404, "INVITE_NOT_FOUND");
  const inv = tokenSnap.data() || {};
  if (inv.status !== "ACTIVE" || Number(inv.expiresAt || 0) <= now || Number(inv.usedCount || 0) >= Number(inv.maxUses || 1)) {
    throw makeError("Group invitation is expired, revoked, or exhausted.", 410, "INVITE_UNAVAILABLE");
  }

  const groupSnap = await firestore.doc(`groups/${inv.groupId}`).get();
  if (!groupSnap.exists || groupSnap.data()?.status === GROUP_STATUS.DELETED) {
    throw makeError("Group not found.", 404, "GROUP_NOT_FOUND");
  }
  const group = groupSnap.data() || {};

  const existingMember = await firestore.doc(`groups/${group.groupId}/members/${actor.uid}`).get();
  if (existingMember.exists && existingMember.data()?.status === "ACTIVE") {
    return { status: "ALREADY_MEMBER", group };
  }

  if (inv.approvalRequired || group.settings?.requireJoinApproval) {
    return requestGroupJoin({ firestore, rtdb, actor, groupId: group.groupId, inviteId: inv.inviteId, now });
  }

  const profile = await resolveUserProfile({ rtdb, uid: actor.uid });
  const memberDoc = {
    uid: actor.uid,
    displayName: profile.displayName,
    username: profile.username,
    avatarSeed: profile.avatarSeed,
    role: GROUP_ROLES.MEMBER,
    status: "ACTIVE",
    joinedAt: now,
    addedBy: inv.createdBy,
    notificationPref: "ALL",
  };
  await firestore.doc(`groups/${group.groupId}/members/${actor.uid}`).set(memberDoc);
  await firestore.doc(`userGroups/${actor.uid}/groups/${group.groupId}`).set({
    groupId: group.groupId,
    role: GROUP_ROLES.MEMBER,
    notificationPref: "ALL",
    joinedAt: now,
    updatedAt: now,
  });

  const nextUsed = Number(inv.usedCount || 0) + 1;
  const invUpdate = { ...inv, usedCount: nextUsed, status: nextUsed >= Number(inv.maxUses || 1) ? "USED" : "ACTIVE" };
  await firestore.doc(`groupInviteTokens/${tokenHash}`).set(invUpdate);
  await firestore.doc(`groups/${group.groupId}/invitations/${inv.inviteId}`).set(invUpdate);

  const nextGroup = { ...group, memberCount: Number(group.memberCount || 1) + 1, updatedAt: now };
  await firestore.doc(`groups/${group.groupId}`).set(nextGroup);
  await emitSystemGroupMessage({
    firestore,
    rtdb,
    group: nextGroup,
    text: `${profile.displayName} joined via invite link.`,
    now,
  });
  await processBotTrigger({
    firestore,
    rtdb,
    groupId: group.groupId,
    triggerType: TRIGGER_TYPES.NEW_MEMBER_JOINED,
    triggerContext: {
      eventId: `join_${group.groupId}_${actor.uid}_${now}`,
      memberUid: actor.uid,
      memberName: profile.displayName,
    },
    now,
  }).catch(() => {});

  return { status: "JOINED", group: nextGroup, member: memberDoc };
}

async function requestGroupJoin({ firestore, rtdb, actor, groupId, inviteId = "", note = "", now = Date.now() }) {
  const cleanGroupId = String(groupId || "").trim();
  const groupSnap = await firestore.doc(`groups/${cleanGroupId}`).get();
  if (!groupSnap.exists || groupSnap.data()?.status === GROUP_STATUS.DELETED) {
    throw makeError("Group not found.", 404, "GROUP_NOT_FOUND");
  }
  const profile = await resolveUserProfile({ rtdb, uid: actor.uid });
  const reqDoc = {
    requestId: actor.uid,
    groupId: cleanGroupId,
    uid: actor.uid,
    displayName: profile.displayName,
    username: profile.username,
    inviteId,
    note: String(note || "").trim().slice(0, 200),
    status: "PENDING",
    createdAt: now,
    updatedAt: now,
  };
  await firestore.doc(`groups/${cleanGroupId}/joinRequests/${actor.uid}`).set(reqDoc);
  return { status: "PENDING_APPROVAL", joinRequest: reqDoc };
}

async function listGroupJoinRequests({ firestore, actor, groupId }) {
  const { group } = await requireActiveGroupAndMember({
    firestore,
    groupId,
    uid: actor.uid,
    requireManagePermission: true,
  });
  const snap = await firestore.collection(`groups/${group.groupId}/joinRequests`).get();
  const requests = snap.docs
    .map((d) => d.data() || {})
    .filter((r) => r.status === "PENDING")
    .sort((a, b) => Number(b.createdAt || 0) - Number(a.createdAt || 0));
  return { requests };
}

async function approveGroupJoin({ firestore, rtdb, actor, groupId, targetUid, now = Date.now() }) {
  const { group } = await requireActiveGroupAndMember({
    firestore,
    groupId,
    uid: actor.uid,
    requireManagePermission: true,
  });
  const reqRef = firestore.doc(`groups/${group.groupId}/joinRequests/${targetUid}`);
  const reqSnap = await reqRef.get();
  if (!reqSnap.exists) throw makeError("Join request not found.", 404, "JOIN_REQUEST_NOT_FOUND");
  const reqData = reqSnap.data() || {};

  await reqRef.set({ ...reqData, status: "APPROVED", reviewedBy: actor.uid, updatedAt: now });
  const res = await addGroupMembers({ firestore, rtdb, actor, groupId: group.groupId, memberUids: [targetUid], now });
  return { approved: true, group: res.group };
}

async function rejectGroupJoin({ firestore, actor, groupId, targetUid, now = Date.now() }) {
  const { group } = await requireActiveGroupAndMember({
    firestore,
    groupId,
    uid: actor.uid,
    requireManagePermission: true,
  });
  const reqRef = firestore.doc(`groups/${group.groupId}/joinRequests/${targetUid}`);
  const reqSnap = await reqRef.get();
  if (!reqSnap.exists) throw makeError("Join request not found.", 404, "JOIN_REQUEST_NOT_FOUND");
  const reqData = reqSnap.data() || {};
  const updated = { ...reqData, status: "REJECTED", reviewedBy: actor.uid, updatedAt: now };
  await reqRef.set(updated);
  return { rejected: true, joinRequest: updated };
}

// =========================================================================
// 3. GROUP MESSAGING, PINNING, REACTIONS & MODERATION
// =========================================================================

async function assertHumanSenderAllowed({ rtdb, uid }) {
  if (!rtdb) return;
  const [maintSnap, modSnap] = await Promise.all([
    rtdb.ref("system/config/maintenanceMode").once("value"),
    rtdb.ref(`moderation/${uid}`).once("value"),
  ]);
  if (maintSnap.val() === true) {
    throw makeError("Messaging is paused during system maintenance.", 503, "MAINTENANCE_MODE");
  }
  const mod = modSnap.val() || {};
  if (mod.isSuspended === true || mod.canSendMessages === false) {
    throw makeError("Your messaging capability is restricted.", 403, "SENDER_MODERATION_BLOCKED");
  }
}

async function sendGroupMessage({
  firestore,
  rtdb,
  actor,
  groupId,
  payload = {},
  now = Date.now(),
}) {
  await assertHumanSenderAllowed({ rtdb, uid: actor.uid });
  const { group, member } = await requireActiveGroupAndMember({
    firestore,
    groupId,
    uid: actor.uid,
    permissionKey: "whoCanSendMessages",
  });

  const isAnnouncement = Boolean(payload.isAnnouncement);
  if (isAnnouncement) {
    const annLevel = group.settings?.whoCanPinAnnouncements || GROUP_PERMISSION_LEVELS.ADMINS_ONLY;
    if (!hasGroupPermission(member.role, annLevel)) {
      throw makeError("Insufficient permission to post announcements.", 403, "FORBIDDEN_ANNOUNCEMENT");
    }
  }

  const msgType = String(payload.type || "TEXT").trim().toUpperCase();
  const content = String(payload.content || "").slice(0, 10000);
  if (!content && !payload.mediaBase64) {
    throw makeError("Message content or media is required.", 400, "EMPTY_MESSAGE");
  }
  assertNoScriptContent(content, "messageContent");

  const msgId = String(payload.id || `gmsg_${now}_${crypto.randomBytes(5).toString("hex")}`);
  const messageDoc = {
    id: msgId,
    groupId: group.groupId,
    conversationId: group.groupId,
    isGroup: true,
    senderId: actor.uid,
    senderDisplayName: member.displayName || actor.displayName,
    senderName: member.displayName || actor.displayName,
    senderHandle: member.username ? `@${member.username}` : "",
    senderType: "HUMAN",
    botId: "",
    botOwnerAdminId: "",
    type: isAnnouncement ? "ANNOUNCEMENT" : msgType,
    content,
    timestamp: now,
    isAnnouncement,
    acknowledgedBy: isAnnouncement ? [actor.uid] : [],
    replyToMessageId: String(payload.replyToMessageId || ""),
    replySenderName: String(payload.replySenderName || ""),
    replyPreview: String(payload.replyPreview || "").slice(0, 300),
    replyType: String(payload.replyType || ""),
    isForwarded: Boolean(payload.isForwarded),
    forwardedFromName: String(payload.forwardedFromName || ""),
    mediaDurationSeconds: Number(payload.mediaDurationSeconds || 0),
    mediaFileName: String(payload.mediaFileName || "").slice(0, 255),
    mediaMimeType: String(payload.mediaMimeType || "").slice(0, 128),
    mediaSizeBytes: Number(payload.mediaSizeBytes || 0),
    mediaBase64: String(payload.mediaBase64 || ""),
    mediaGzipped: Boolean(payload.mediaGzipped),
    mentionedUids: Array.isArray(payload.mentionedUids) ? payload.mentionedUids.slice(0, 50) : [],
    mentionedBotIds: Array.isArray(payload.mentionedBotIds) ? payload.mentionedBotIds.slice(0, 20) : [],
    editedAt: 0,
    deletedForEveryone: false,
    reactions: {},
  };

  await firestore.doc(`groups/${group.groupId}/messages/${msgId}`).set(messageDoc);

  const previewText = msgType === "TEXT" || isAnnouncement
    ? `${member.displayName}: ${content}`
    : `${member.displayName} sent [${msgType}]`;
  const updatedGroup = {
    ...group,
    lastMessageText: previewText.slice(0, 180),
    lastMessageAt: now,
    updatedAt: now,
  };
  await firestore.doc(`groups/${group.groupId}`).set(updatedGroup);

  const fanout = await deliverGroupMessageFanout({
    firestore,
    rtdb,
    group: updatedGroup,
    messageDoc,
    excludeUids: [actor.uid],
    now,
  });

  // Evaluate automatic bots for MESSAGE_RECEIVED, KEYWORD_MATCH, BOT_MENTIONED
  const botResults = [];
  if (group.settings?.botsEnabled) {
    const baseCtx = {
      eventId: msgId,
      messageId: msgId,
      senderId: actor.uid,
      senderName: member.displayName,
      senderType: "HUMAN",
      messageText: content,
      mentionedBotIds: messageDoc.mentionedBotIds,
      loopHopCount: 0,
    };
    for (const trig of [TRIGGER_TYPES.KEYWORD_MATCH, TRIGGER_TYPES.BOT_MENTIONED, TRIGGER_TYPES.MESSAGE_RECEIVED]) {
      const r = await processBotTrigger({
        firestore,
        rtdb,
        groupId: group.groupId,
        triggerType: trig,
        triggerContext: baseCtx,
        now,
      }).catch(() => ({ results: [] }));
      if (Array.isArray(r.results)) botResults.push(...r.results);
    }
  }

  return {
    message: messageDoc,
    deliveredCount: fanout.deliveredCount,
    botResponses: botResults,
  };
}

async function listGroupMessages({ firestore, actor, groupId, beforeTimestamp = null, limit = 40 }) {
  await requireActiveGroupAndMember({ firestore, groupId, uid: actor.uid });
  const snap = await firestore.collection(`groups/${groupId}/messages`).get();
  let messages = snap.docs.map((d) => d.data() || {});
  if (beforeTimestamp) {
    messages = messages.filter((m) => Number(m.timestamp || 0) < Number(beforeTimestamp));
  }
  messages.sort((a, b) => Number(b.timestamp || 0) - Number(a.timestamp || 0));
  const safeLimit = Math.min(100, Math.max(1, Number(limit || 40)));
  const page = messages.slice(0, safeLimit).reverse();
  const oldestTs = page.length > 0 ? Number(page[0].timestamp || 0) : null;
  return {
    messages: page,
    hasMore: messages.length > safeLimit,
    nextBeforeTimestamp: messages.length > safeLimit ? oldestTs : null,
  };
}

async function editGroupMessage({ firestore, rtdb, actor, groupId, messageId, newContent, now = Date.now() }) {
  const { group } = await requireActiveGroupAndMember({ firestore, groupId, uid: actor.uid });
  const msgRef = firestore.doc(`groups/${group.groupId}/messages/${messageId}`);
  const snap = await msgRef.get();
  if (!snap.exists) throw makeError("Message not found.", 404, "MESSAGE_NOT_FOUND");
  const msg = snap.data() || {};
  if (msg.senderId !== actor.uid) {
    throw makeError("You can only edit your own messages.", 403, "FORBIDDEN_EDIT");
  }
  const cleanContent = String(newContent || "").trim().slice(0, 10000);
  if (!cleanContent) throw makeError("Edited content cannot be empty.", 400, "EMPTY_MESSAGE");
  assertNoScriptContent(cleanContent, "editedContent");

  const updated = { ...msg, content: cleanContent, editedAt: now };
  await msgRef.set(updated);
  await deliverGroupMessageFanout({
    firestore,
    rtdb,
    group,
    messageDoc: {
      id: `gedit_${messageId}_${now}`,
      conversationId: group.groupId,
      senderId: actor.uid,
      senderDisplayName: msg.senderDisplayName,
      senderType: "HUMAN",
      type: "EDIT_MESSAGE",
      targetMessageId: messageId,
      content: cleanContent,
      editedAt: now,
      timestamp: now,
    },
    excludeUids: [actor.uid],
    now,
  });
  return { message: updated };
}

async function deleteGroupMessage({ firestore, rtdb, actor, groupId, messageId, deleteForEveryone = true, now = Date.now() }) {
  const { group, member } = await requireActiveGroupAndMember({ firestore, groupId, uid: actor.uid });
  const msgRef = firestore.doc(`groups/${group.groupId}/messages/${messageId}`);
  const snap = await msgRef.get();
  if (!snap.exists) throw makeError("Message not found.", 404, "MESSAGE_NOT_FOUND");
  const msg = snap.data() || {};

  const isGroupAdmin = member.role === GROUP_ROLES.OWNER || member.role === GROUP_ROLES.ADMIN;
  if (deleteForEveryone && msg.senderId !== actor.uid && !isGroupAdmin) {
    throw makeError("Only the sender or group admin can delete this message for everyone.", 403, "FORBIDDEN_DELETE");
  }

  const updated = {
    ...msg,
    deletedForEveryone: true,
    content: "This message was deleted",
    deletedAt: now,
    deletedBy: actor.uid,
  };
  await msgRef.set(updated);
  await deliverGroupMessageFanout({
    firestore,
    rtdb,
    group,
    messageDoc: {
      id: `grev_${messageId}_${now}`,
      conversationId: group.groupId,
      senderId: actor.uid,
      senderDisplayName: member.displayName,
      senderType: "HUMAN",
      type: "REVOKE",
      targetMessageId: messageId,
      content: "This message was deleted",
      timestamp: now,
    },
    excludeUids: [actor.uid],
    now,
  });
  return { deleted: true, message: updated };
}

async function pinGroupMessage({ firestore, actor, groupId, messageId, now = Date.now() }) {
  const { group, member } = await requireActiveGroupAndMember({
    firestore,
    groupId,
    uid: actor.uid,
    permissionKey: "whoCanPinAnnouncements",
  });
  const msgSnap = await firestore.doc(`groups/${group.groupId}/messages/${messageId}`).get();
  if (!msgSnap.exists) throw makeError("Message not found.", 404, "MESSAGE_NOT_FOUND");
  const msg = msgSnap.data() || {};

  const pinDoc = {
    messageId,
    groupId: group.groupId,
    pinnedBy: actor.uid,
    pinnedByName: member.displayName,
    senderName: msg.senderDisplayName || msg.senderName || "Member",
    previewText: String(msg.content || "").slice(0, 200),
    pinnedAt: now,
  };
  await firestore.doc(`groups/${group.groupId}/pinnedMessages/${messageId}`).set(pinDoc);
  await firestore.doc(`groups/${group.groupId}`).set({ ...group, pinnedMessageId: messageId, updatedAt: now });
  return { pinned: pinDoc };
}

async function unpinGroupMessage({ firestore, actor, groupId, messageId, now = Date.now() }) {
  const { group } = await requireActiveGroupAndMember({
    firestore,
    groupId,
    uid: actor.uid,
    permissionKey: "whoCanPinAnnouncements",
  });
  await firestore.doc(`groups/${group.groupId}/pinnedMessages/${messageId}`).delete().catch(() => {});
  if (group.pinnedMessageId === messageId) {
    await firestore.doc(`groups/${group.groupId}`).set({ ...group, pinnedMessageId: "", updatedAt: now });
  }
  return { unpinned: true, messageId };
}

async function addGroupReaction({ firestore, rtdb, actor, groupId, messageId, emoji, now = Date.now() }) {
  const { group, member } = await requireActiveGroupAndMember({ firestore, groupId, uid: actor.uid });
  const cleanEmoji = String(emoji || "").trim().slice(0, 16);
  if (!cleanEmoji) throw makeError("Emoji is required.", 400, "MISSING_EMOJI");
  const msgRef = firestore.doc(`groups/${group.groupId}/messages/${messageId}`);
  const snap = await msgRef.get();
  if (!snap.exists) throw makeError("Message not found.", 404, "MESSAGE_NOT_FOUND");
  const msg = snap.data() || {};
  const reactions = { ...(msg.reactions || {}) };
  reactions[actor.uid] = cleanEmoji;
  const updated = { ...msg, reactions };
  await msgRef.set(updated);

  await deliverGroupMessageFanout({
    firestore,
    rtdb,
    group,
    messageDoc: {
      id: `greact_${messageId}_${actor.uid}_${now}`,
      conversationId: group.groupId,
      senderId: actor.uid,
      senderDisplayName: member.displayName,
      senderType: "HUMAN",
      type: "REACTION_SET",
      targetMessageId: messageId,
      reactionEmoji: cleanEmoji,
      content: cleanEmoji,
      timestamp: now,
    },
    excludeUids: [actor.uid],
    now,
  });
  return { message: updated };
}

async function removeGroupReaction({ firestore, rtdb, actor, groupId, messageId, now = Date.now() }) {
  const { group, member } = await requireActiveGroupAndMember({ firestore, groupId, uid: actor.uid });
  const msgRef = firestore.doc(`groups/${group.groupId}/messages/${messageId}`);
  const snap = await msgRef.get();
  if (!snap.exists) throw makeError("Message not found.", 404, "MESSAGE_NOT_FOUND");
  const msg = snap.data() || {};
  const reactions = { ...(msg.reactions || {}) };
  delete reactions[actor.uid];
  const updated = { ...msg, reactions };
  await msgRef.set(updated);

  await deliverGroupMessageFanout({
    firestore,
    rtdb,
    group,
    messageDoc: {
      id: `greactrm_${messageId}_${actor.uid}_${now}`,
      conversationId: group.groupId,
      senderId: actor.uid,
      senderDisplayName: member.displayName,
      senderType: "HUMAN",
      type: "REACTION_REMOVE",
      targetMessageId: messageId,
      content: "",
      timestamp: now,
    },
    excludeUids: [actor.uid],
    now,
  });
  return { message: updated };
}

async function acknowledgeAnnouncement({ firestore, actor, groupId, messageId }) {
  await requireActiveGroupAndMember({ firestore, groupId, uid: actor.uid });
  const msgRef = firestore.doc(`groups/${groupId}/messages/${messageId}`);
  const snap = await msgRef.get();
  if (!snap.exists) throw makeError("Message not found.", 404, "MESSAGE_NOT_FOUND");
  const msg = snap.data() || {};
  const ackList = new Set(Array.isArray(msg.acknowledgedBy) ? msg.acknowledgedBy : []);
  ackList.add(actor.uid);
  const updated = { ...msg, acknowledgedBy: [...ackList] };
  await msgRef.set(updated);
  return { acknowledgedCount: updated.acknowledgedBy.length };
}

async function updateGroupNotificationPreference({ firestore, actor, groupId, preference, now = Date.now() }) {
  const pref = String(preference || "").trim().toUpperCase();
  if (!NOTIFICATION_PREFS.has(pref)) {
    throw makeError("Notification preference must be ALL, MENTIONS_ONLY, or MUTED.", 400, "INVALID_NOTIFICATION_PREF");
  }
  const { member } = await requireActiveGroupAndMember({ firestore, groupId, uid: actor.uid });
  const updatedMember = { ...member, notificationPref: pref, updatedAt: now };
  await firestore.doc(`groups/${groupId}/members/${actor.uid}`).set(updatedMember);
  await firestore.doc(`userGroups/${actor.uid}/groups/${groupId}`).set({
    groupId,
    role: member.role,
    notificationPref: pref,
    joinedAt: member.joinedAt || now,
    updatedAt: now,
  });
  return { preference: pref };
}

async function reportGroupContent({ firestore, rtdb, actor, groupId, messageId = "", reason = "SPAM", details = "", now = Date.now() }) {
  await requireActiveGroupAndMember({ firestore, groupId, uid: actor.uid });
  const reportId = `greprt_${now}_${crypto.randomBytes(4).toString("hex")}`;
  const report = {
    id: reportId,
    reporterUid: actor.uid,
    reporterName: actor.displayName || "ZeroTrace Member",
    reportedUid: groupId,
    reportedName: `Group ${groupId}`,
    reason: String(reason || "SPAM").slice(0, 80),
    details: String(details || "").slice(0, 400),
    messageId: String(messageId || ""),
    status: "OPEN",
    createdAt: now,
  };
  if (rtdb) {
    await rtdb.ref(`reports/${reportId}`).set(report);
  }
  await firestore.doc(`groupReports/${reportId}`).set(report);
  return { submitted: true, reportId };
}

// =========================================================================
// 4. BOTS IN GROUPS MANAGEMENT
// =========================================================================

async function addBotToGroup({
  firestore,
  rtdb,
  actor,
  groupId,
  botId,
  requestId = "",
  now = Date.now(),
}) {
  assertActiveAdminActor(actor);
  const cleanGroupId = String(groupId || "").trim();
  const cleanBotId = String(botId || "").trim();
  if (!cleanGroupId || !cleanBotId) {
    throw makeError("groupId and botId are required.", 400, "MISSING_BOT_OR_GROUP");
  }

  const botSnap = await firestore.doc(`bots/${cleanBotId}`).get();
  if (!botSnap.exists || botSnap.data()?.status === BOT_STATUS.DELETED) {
    throw makeError("Bot not found.", 404, "BOT_NOT_FOUND");
  }
  const bot = botSnap.data() || {};
  assertCanAccessBot(actor, bot);
  if (bot.status === BOT_STATUS.SUSPENDED || bot.status === BOT_STATUS.DELETION_PENDING) {
    throw makeError(`Bot cannot be added while status is ${bot.status}.`, 409, "BOT_NOT_ELIGIBLE");
  }

  const groupSnap = await firestore.doc(`groups/${cleanGroupId}`).get();
  if (!groupSnap.exists || groupSnap.data()?.status === GROUP_STATUS.DELETED) {
    throw makeError("Group not found.", 404, "GROUP_NOT_FOUND");
  }
  const group = groupSnap.data() || {};
  if (!group.settings?.botsEnabled) {
    throw makeError("Bots are disabled for this group.", 403, "GROUP_BOTS_DISABLED");
  }

  // Require Group Admin/Owner unless Super Admin
  if (!actor.isSuperAdmin) {
    const memberSnap = await firestore.doc(`groups/${cleanGroupId}/members/${actor.uid}`).get();
    if (!memberSnap.exists || memberSnap.data()?.status !== "ACTIVE") {
      throw makeError("You must be an active Admin/Owner of the group to add bots.", 403, "FORBIDDEN_GROUP_BOT_ADD");
    }
    const memberRole = memberSnap.data()?.role;
    if (memberRole !== GROUP_ROLES.OWNER && memberRole !== GROUP_ROLES.ADMIN) {
      throw makeError("Only group Owners or Admins can add bots to this group.", 403, "FORBIDDEN_GROUP_BOT_ADD");
    }
  }

  // Enforce maxGroupsPerBot policy
  const policy = await getGlobalBotPolicy({ firestore });
  const existingGroupsSnap = await firestore.collection(`botGroupIndex/${cleanBotId}/groups`).get();
  if (existingGroupsSnap.docs.length >= Number(policy.maxGroupsPerBot || 100)) {
    throw makeError(`Bot group limit (${policy.maxGroupsPerBot}) reached.`, 429, "BOT_GROUP_LIMIT_EXCEEDED");
  }

  const botMemberDoc = {
    botId: cleanBotId,
    displayName: bot.displayName,
    username: bot.username,
    botType: bot.botType,
    ownerAdminId: bot.ownerAdminId,
    role: "BOT",
    status: "ACTIVE",
    addedAt: now,
    addedBy: actor.uid,
  };

  await firestore.doc(`groups/${cleanGroupId}/botMembers/${cleanBotId}`).set(botMemberDoc);
  await firestore.doc(`botGroupIndex/${cleanBotId}/groups/${cleanGroupId}`).set({
    groupId: cleanGroupId,
    groupName: group.name,
    botId: cleanBotId,
    addedAt: now,
    addedBy: actor.uid,
  });

  const nextGroupIds = [...new Set([...(Array.isArray(bot.groupIds) ? bot.groupIds : []), cleanGroupId])];
  await firestore.doc(`bots/${cleanBotId}`).set({ ...bot, groupIds: nextGroupIds, updatedAt: now });

  const botsCountSnap = await firestore.collection(`groups/${cleanGroupId}/botMembers`).get();
  const nextGroup = { ...group, botCount: botsCountSnap.docs.length, updatedAt: now };
  await firestore.doc(`groups/${cleanGroupId}`).set(nextGroup);

  await emitSystemGroupMessage({
    firestore,
    rtdb,
    group: nextGroup,
    text: `Bot @${bot.username} (${bot.displayName}) was added to the group.`,
    now,
  });

  await writeBotAuditLog({
    firestore,
    actorUid: actor.uid,
    actorRole: actor.role,
    action: "BOT_ADDED_TO_GROUP",
    botId: cleanBotId,
    ownerAdminId: bot.ownerAdminId,
    groupId: cleanGroupId,
    requestId,
    now,
  });

  return { botMember: botMemberDoc, group: nextGroup };
}

async function removeBotFromGroup({
  firestore,
  rtdb,
  actor,
  groupId,
  botId,
  requestId = "",
  now = Date.now(),
}) {
  const cleanGroupId = String(groupId || "").trim();
  const cleanBotId = String(botId || "").trim();
  if (!cleanGroupId || !cleanBotId) {
    throw makeError("groupId and botId are required.", 400, "MISSING_BOT_OR_GROUP");
  }

  const groupSnap = await firestore.doc(`groups/${cleanGroupId}`).get();
  if (!groupSnap.exists || groupSnap.data()?.status === GROUP_STATUS.DELETED) {
    throw makeError("Group not found.", 404, "GROUP_NOT_FOUND");
  }
  const group = groupSnap.data() || {};

  const botSnap = await firestore.doc(`bots/${cleanBotId}`).get();
  const bot = botSnap.exists ? botSnap.data() || {} : { botId: cleanBotId, ownerAdminId: "", username: cleanBotId };

  // Allowed if Super Admin, OR bot owner Admin, OR Group Owner/Admin
  let allowed = Boolean(actor.isSuperAdmin) || (actor.isAdmin && bot.ownerAdminId === actor.uid);
  if (!allowed) {
    const memberSnap = await firestore.doc(`groups/${cleanGroupId}/members/${actor.uid}`).get();
    const role = memberSnap.exists ? memberSnap.data()?.role : "";
    if (role === GROUP_ROLES.OWNER || role === GROUP_ROLES.ADMIN) {
      allowed = true;
    }
  }
  if (!allowed) {
    throw makeError("Insufficient permission to remove bot from group.", 403, "FORBIDDEN_BOT_REMOVE");
  }

  await firestore.doc(`groups/${cleanGroupId}/botMembers/${cleanBotId}`).delete().catch(() => {});
  await firestore.doc(`botGroupIndex/${cleanBotId}/groups/${cleanGroupId}`).delete().catch(() => {});

  if (botSnap.exists) {
    const nextGroupIds = (Array.isArray(bot.groupIds) ? bot.groupIds : []).filter((id) => id !== cleanGroupId);
    await firestore.doc(`bots/${cleanBotId}`).set({ ...bot, groupIds: nextGroupIds, updatedAt: now });
  }

  const botsCountSnap = await firestore.collection(`groups/${cleanGroupId}/botMembers`).get();
  const nextGroup = { ...group, botCount: botsCountSnap.docs.length, updatedAt: now };
  await firestore.doc(`groups/${cleanGroupId}`).set(nextGroup);

  await emitSystemGroupMessage({
    firestore,
    rtdb,
    group: nextGroup,
    text: `Bot @${bot.username || cleanBotId} was removed from the group.`,
    now,
  });

  await writeBotAuditLog({
    firestore,
    actorUid: actor.uid,
    actorRole: actor.role,
    action: "BOT_REMOVED_FROM_GROUP",
    botId: cleanBotId,
    ownerAdminId: bot.ownerAdminId || "",
    groupId: cleanGroupId,
    requestId,
    now,
  });

  return { removed: true, group: nextGroup };
}

async function listBotGroups({ firestore, actor, botId }) {
  assertActiveAdminActor(actor);
  const botSnap = await firestore.doc(`bots/${botId}`).get();
  if (!botSnap.exists) throw makeError("Bot not found.", 404, "BOT_NOT_FOUND");
  assertCanAccessBot(actor, botSnap.data());
  const snap = await firestore.collection(`botGroupIndex/${botId}/groups`).get();
  return { groups: snap.docs.map((d) => d.data() || {}) };
}

async function listPermittedGroups({ firestore, actor }) {
  assertActiveAdminActor(actor);
  if (actor.isSuperAdmin) {
    const allSnap = await firestore.collection("groups").get();
    const groups = allSnap.docs
      .map((d) => d.data() || {})
      .filter((g) => g.status !== GROUP_STATUS.DELETED && g.settings?.botsEnabled !== false);
    return { groups };
  }
  const indexSnap = await firestore.collection(`userGroups/${actor.uid}/groups`).get();
  const permitted = [];
  for (const doc of indexSnap.docs) {
    const entry = doc.data() || {};
    if (entry.role !== GROUP_ROLES.OWNER && entry.role !== GROUP_ROLES.ADMIN) continue;
    const gSnap = await firestore.doc(`groups/${entry.groupId || doc.id}`).get();
    if (!gSnap.exists) continue;
    const g = gSnap.data() || {};
    if (g.status === GROUP_STATUS.DELETED || g.settings?.botsEnabled === false) continue;
    permitted.push(g);
  }
  return { groups: permitted };
}

module.exports = {
  createGroup,
  listMyGroups,
  getGroupDetails,
  updateGroup,
  updateGroupPermissions,
  addGroupMembers,
  removeGroupMember,
  promoteGroupAdmin,
  demoteGroupAdmin,
  transferGroupOwnership,
  leaveGroup,
  deleteGroup,
  createGroupInvitation,
  revokeGroupInvitation,
  previewGroupInvitation,
  joinGroup,
  requestGroupJoin,
  listGroupJoinRequests,
  approveGroupJoin,
  rejectGroupJoin,
  sendGroupMessage,
  listGroupMessages,
  editGroupMessage,
  deleteGroupMessage,
  pinGroupMessage,
  unpinGroupMessage,
  addGroupReaction,
  removeGroupReaction,
  acknowledgeAnnouncement,
  updateGroupNotificationPreference,
  reportGroupContent,
  addBotToGroup,
  removeBotFromGroup,
  listBotGroups,
  listPermittedGroups,
  emitSystemGroupMessage,
  requireActiveGroupAndMember,
  resolveUserProfile,
};
