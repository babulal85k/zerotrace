"use strict";

const { makeError } = require("../monetization/monetizationService");
const { ADMIN_STATUS, DEFAULT_GLOBAL_POLICY, ROLES } = require("./botConstants");
const { writeBotAuditLog } = require("./botAudit");

async function isLockedSuperAdmin({ rtdb, decoded }) {
  if (!decoded?.uid) return false;
  if (decoded.super_admin === true || decoded.role === ROLES.SUPER_ADMIN) {
    return true;
  }
  if (rtdb) {
    const snap = await rtdb.ref("system/superAdmin").once("value");
    const data = snap.val();
    if (data && data.locked === true && data.uid === decoded.uid) {
      return true;
    }
  }
  return false;
}

/**
 * Resolves the authoritative server-side actor identity and active admin status.
 * Never trusts client-supplied role, ownerAdminId, or permission flags.
 */
async function resolveAuthenticatedActor({ firestore, rtdb, decoded }) {
  if (!decoded || !decoded.uid) {
    throw makeError("Authentication required.", 401, "UNAUTHENTICATED");
  }

  const superAdmin = await isLockedSuperAdmin({ rtdb, decoded });
  if (superAdmin) {
    return {
      uid: decoded.uid,
      email: String(decoded.email || ""),
      displayName: String(decoded.name || "Super Admin"),
      role: ROLES.SUPER_ADMIN,
      isSuperAdmin: true,
      isAdmin: true,
      adminStatus: ADMIN_STATUS.ACTIVE,
      quotaOverride: null,
    };
  }

  // Authoritative check in Firestore admins/{uid}
  const adminSnap = firestore ? await firestore.doc(`admins/${decoded.uid}`).get() : null;
  if (adminSnap && adminSnap.exists) {
    const data = adminSnap.data() || {};
    if (data.status === ADMIN_STATUS.SUSPENDED) {
      throw makeError("Your administrator account is currently suspended.", 403, "ADMIN_SUSPENDED");
    }
    if (data.status === ADMIN_STATUS.REMOVED || data.role === ROLES.USER) {
      throw makeError("Administrator privileges have been revoked.", 403, "ADMIN_REVOKED");
    }
    if (data.status === ADMIN_STATUS.ACTIVE && (data.role === ROLES.ADMIN || data.role === ROLES.SUPER_ADMIN)) {
      return {
        uid: decoded.uid,
        email: String(decoded.email || data.email || ""),
        displayName: String(data.displayName || decoded.name || "ZeroTrace Admin"),
        role: data.role,
        isSuperAdmin: data.role === ROLES.SUPER_ADMIN,
        isAdmin: true,
        adminStatus: ADMIN_STATUS.ACTIVE,
        quotaOverride: data.quotaOverride || null,
      };
    }
  }

  // Notice: if the ID token claims role == 'admin' WITHOUT an active Firestore admins/{uid} record,
  // reject privileged admin usage fail-closed!
  return {
    uid: decoded.uid,
    email: String(decoded.email || ""),
    displayName: String(decoded.name || "ZeroTrace User"),
    role: ROLES.USER,
    isSuperAdmin: false,
    isAdmin: false,
    adminStatus: null,
    quotaOverride: null,
  };
}

function assertSuperAdminActor(actor) {
  if (!actor || !actor.isSuperAdmin || actor.role !== ROLES.SUPER_ADMIN) {
    throw makeError("Super Admin privileges are required.", 403, "FORBIDDEN_SUPER_ADMIN");
  }
}

function assertActiveAdminActor(actor) {
  if (!actor || (!actor.isSuperAdmin && !actor.isAdmin)) {
    throw makeError("Active Administrator privileges are required.", 403, "FORBIDDEN_ADMIN");
  }
  if (actor.adminStatus !== ADMIN_STATUS.ACTIVE && !actor.isSuperAdmin) {
    throw makeError("Administrator account is not active.", 403, "ADMIN_NOT_ACTIVE");
  }
}

async function getGlobalBotPolicy({ firestore }) {
  if (!firestore) return { ...DEFAULT_GLOBAL_POLICY };
  const snap = await firestore.doc("botPolicies/global").get();
  if (!snap.exists) {
    return { ...DEFAULT_GLOBAL_POLICY };
  }
  return { ...DEFAULT_GLOBAL_POLICY, ...(snap.data() || {}) };
}

async function resolveTargetUserForAdmin({ auth, rtdb, targetUid = "", email = "" }) {
  const cleanUid = String(targetUid || "").trim();
  const cleanEmail = String(email || "").trim().toLowerCase();
  if (!cleanUid && !cleanEmail) {
    throw makeError("targetUid or email is required.", 400, "MISSING_TARGET_USER");
  }

  let userRecord = null;
  if (auth) {
    try {
      userRecord = cleanUid
        ? await auth.getUser(cleanUid)
        : await auth.getUserByEmail(cleanEmail);
    } catch (_err) {
      if (!rtdb) {
        throw makeError("Target human Firebase Auth account not found.", 404, "USER_NOT_FOUND");
      }
    }
  }

  const resolvedUid = userRecord?.uid || cleanUid;
  if (!resolvedUid) {
    throw makeError("Target user account not found.", 404, "USER_NOT_FOUND");
  }

  if (resolvedUid.startsWith("bot_")) {
    throw makeError("Bots cannot be promoted to administrators.", 400, "BOT_CANNOT_BE_ADMIN");
  }

  let rtdbProfile = null;
  if (rtdb) {
    const snap = await rtdb.ref(`users/${resolvedUid}`).once("value");
    rtdbProfile = snap.val();
  }

  return {
    uid: resolvedUid,
    email: String(userRecord?.email || rtdbProfile?.email || cleanEmail || ""),
    displayName: String(userRecord?.displayName || rtdbProfile?.name || "ZeroTrace Admin"),
  };
}

async function createAdmin({
  firestore,
  auth,
  rtdb,
  actor,
  targetUid = "",
  email = "",
  displayName = "",
  quotaOverride = null,
  requestId = "",
  now = Date.now(),
}) {
  assertSuperAdminActor(actor);

  const target = await resolveTargetUserForAdmin({ auth, rtdb, targetUid, email });
  if (target.uid === actor.uid) {
    throw makeError("Super Admin account already holds supreme privileges.", 400, "SELF_ADMIN_REDUNDANT");
  }

  const adminRef = firestore.doc(`admins/${target.uid}`);
  const existingSnap = await adminRef.get();
  const existing = existingSnap.exists ? existingSnap.data() || {} : null;

  const cleanName = String(displayName || target.displayName || "ZeroTrace Admin").trim().slice(0, 80);
  const nextVersion = Number(existing?.permissionsVersion || 0) + 1;

  const record = {
    uid: target.uid,
    email: target.email,
    displayName: cleanName,
    role: ROLES.ADMIN,
    status: ADMIN_STATUS.ACTIVE,
    quotaOverride: quotaOverride && typeof quotaOverride === "object" ? quotaOverride : (existing?.quotaOverride || null),
    createdAt: Number(existing?.createdAt || now),
    createdBy: String(existing?.createdBy || actor.uid),
    updatedAt: now,
    updatedBy: actor.uid,
    permissionsVersion: nextVersion,
  };

  await adminRef.set(record);

  if (auth && typeof auth.setCustomUserClaims === "function") {
    await auth.setCustomUserClaims(target.uid, {
      role: ROLES.ADMIN,
      super_admin: false,
      permissionsVersion: nextVersion,
    });
  }

  await writeBotAuditLog({
    firestore,
    actorUid: actor.uid,
    actorRole: actor.role,
    action: "ADMIN_CREATED",
    ownerAdminId: target.uid,
    requestId,
    metadata: { email: target.email, permissionsVersion: nextVersion },
    now,
  });

  return { admin: record };
}

async function suspendAdmin({
  firestore,
  auth,
  actor,
  targetUid,
  reason = "",
  requestId = "",
  now = Date.now(),
}) {
  assertSuperAdminActor(actor);
  const uid = String(targetUid || "").trim();
  if (!uid) throw makeError("targetUid is required.", 400, "MISSING_TARGET_UID");
  if (uid === actor.uid) {
    throw makeError("Super Admin cannot suspend themselves.", 400, "CANNOT_SUSPEND_SELF");
  }

  const adminRef = firestore.doc(`admins/${uid}`);
  const snap = await adminRef.get();
  if (!snap.exists) {
    throw makeError("Admin account not found.", 404, "ADMIN_NOT_FOUND");
  }
  const existing = snap.data() || {};
  const nextVersion = Number(existing.permissionsVersion || 1) + 1;
  const updated = {
    ...existing,
    status: ADMIN_STATUS.SUSPENDED,
    suspensionReason: String(reason || "").trim().slice(0, 240),
    suspendedAt: now,
    suspendedBy: actor.uid,
    updatedAt: now,
    updatedBy: actor.uid,
    permissionsVersion: nextVersion,
  };

  await adminRef.set(updated);

  if (auth) {
    if (typeof auth.setCustomUserClaims === "function") {
      await auth.setCustomUserClaims(uid, {
        role: "admin_suspended",
        super_admin: false,
        permissionsVersion: nextVersion,
      });
    }
    if (typeof auth.revokeRefreshTokens === "function") {
      await auth.revokeRefreshTokens(uid).catch(() => {});
    }
  }

  await writeBotAuditLog({
    firestore,
    actorUid: actor.uid,
    actorRole: actor.role,
    action: "ADMIN_SUSPENDED",
    ownerAdminId: uid,
    requestId,
    metadata: { reason: updated.suspensionReason },
    now,
  });

  return { admin: updated };
}

async function reactivateAdmin({
  firestore,
  auth,
  actor,
  targetUid,
  requestId = "",
  now = Date.now(),
}) {
  assertSuperAdminActor(actor);
  const uid = String(targetUid || "").trim();
  if (!uid) throw makeError("targetUid is required.", 400, "MISSING_TARGET_UID");

  const adminRef = firestore.doc(`admins/${uid}`);
  const snap = await adminRef.get();
  if (!snap.exists) {
    throw makeError("Admin account not found.", 404, "ADMIN_NOT_FOUND");
  }
  const existing = snap.data() || {};
  if (existing.status === ADMIN_STATUS.REMOVED) {
    throw makeError("Removed admin must be re-created via createAdmin.", 409, "ADMIN_REMOVED");
  }
  const nextVersion = Number(existing.permissionsVersion || 1) + 1;
  const updated = {
    ...existing,
    role: ROLES.ADMIN,
    status: ADMIN_STATUS.ACTIVE,
    suspensionReason: "",
    reactivatedAt: now,
    reactivatedBy: actor.uid,
    updatedAt: now,
    updatedBy: actor.uid,
    permissionsVersion: nextVersion,
  };

  await adminRef.set(updated);

  if (auth && typeof auth.setCustomUserClaims === "function") {
    await auth.setCustomUserClaims(uid, {
      role: ROLES.ADMIN,
      super_admin: false,
      permissionsVersion: nextVersion,
    });
  }

  await writeBotAuditLog({
    firestore,
    actorUid: actor.uid,
    actorRole: actor.role,
    action: "ADMIN_REACTIVATED",
    ownerAdminId: uid,
    requestId,
    metadata: { permissionsVersion: nextVersion },
    now,
  });

  return { admin: updated };
}

async function removeAdminRole({
  firestore,
  auth,
  actor,
  targetUid,
  reason = "",
  requestId = "",
  now = Date.now(),
}) {
  assertSuperAdminActor(actor);
  const uid = String(targetUid || "").trim();
  if (!uid) throw makeError("targetUid is required.", 400, "MISSING_TARGET_UID");
  if (uid === actor.uid) {
    throw makeError("Super Admin cannot remove their own Super Admin role.", 400, "CANNOT_REMOVE_SELF");
  }

  const adminRef = firestore.doc(`admins/${uid}`);
  const snap = await adminRef.get();
  if (!snap.exists) {
    throw makeError("Admin account not found.", 404, "ADMIN_NOT_FOUND");
  }
  const existing = snap.data() || {};
  const nextVersion = Number(existing.permissionsVersion || 1) + 1;
  const updated = {
    ...existing,
    role: ROLES.USER,
    status: ADMIN_STATUS.REMOVED,
    removedAt: now,
    removedBy: actor.uid,
    removalReason: String(reason || "").trim().slice(0, 240),
    updatedAt: now,
    updatedBy: actor.uid,
    permissionsVersion: nextVersion,
  };

  await adminRef.set(updated);

  if (auth) {
    if (typeof auth.setCustomUserClaims === "function") {
      await auth.setCustomUserClaims(uid, {
        role: null,
        super_admin: false,
        permissionsVersion: nextVersion,
      });
    }
    if (typeof auth.revokeRefreshTokens === "function") {
      await auth.revokeRefreshTokens(uid).catch(() => {});
    }
  }

  await writeBotAuditLog({
    firestore,
    actorUid: actor.uid,
    actorRole: actor.role,
    action: "ADMIN_REMOVED",
    ownerAdminId: uid,
    requestId,
    metadata: { reason: updated.removalReason },
    now,
  });

  return { removed: true, admin: updated };
}

async function listAdmins({ firestore, actor }) {
  assertSuperAdminActor(actor);
  const adminsSnap = await firestore.collection("admins").get();
  const botsSnap = await firestore.collection("bots").get();

  const botCounts = {};
  for (const doc of botsSnap.docs) {
    const b = doc.data() || {};
    if (b.status === "DELETED") continue;
    botCounts[b.ownerAdminId] = (botCounts[b.ownerAdminId] || 0) + 1;
  }

  const admins = adminsSnap.docs
    .map((doc) => {
      const d = doc.data() || {};
      return {
        ...d,
        uid: d.uid || doc.id,
        botCount: botCounts[d.uid || doc.id] || 0,
      };
    })
    .sort((a, b) => Number(b.updatedAt || 0) - Number(a.updatedAt || 0));

  return { admins };
}

module.exports = {
  isLockedSuperAdmin,
  resolveAuthenticatedActor,
  assertSuperAdminActor,
  assertActiveAdminActor,
  getGlobalBotPolicy,
  createAdmin,
  suspendAdmin,
  reactivateAdmin,
  removeAdminRole,
  listAdmins,
};
