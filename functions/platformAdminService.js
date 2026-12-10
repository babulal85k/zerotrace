"use strict";

const crypto = require("crypto");
const { ADMIN_ROLES, TIERS, SUBSCRIPTION_STATES, SCHEMA_VERSION } = require("./monetization/constants");
const { makeError } = require("./monetization/monetizationService");
const { resolveEffectiveStatus } = require("./invitePolicy");

const FEATURE_FLAG_KEYS = Object.freeze([
  "subscriptionsMenuEnabled",
  "messagingEnabled",
  "mediaSharingEnabled",
  "voiceMessagesEnabled",
  "callsEnabled",
  "videoCallsEnabled",
  "statusStoriesEnabled",
  "vaultEnabled",
  "smartRepliesEnabled",
  "liveTypingEnabled",
  "messageEditingEnabled",
  "reactionsEnabled",
  "messageForwardingEnabled",
  "disappearingMessagesEnabled",
  "invitesEnabled",
  "peopleSearchEnabled",
  "businessFeaturesEnabled",
]);

function extractFeatureFlags(rawConfig = {}, fallbackConfig = {}) {
  const flags = {};
  for (const key of FEATURE_FLAG_KEYS) {
    if (Object.prototype.hasOwnProperty.call(rawConfig, key) && rawConfig[key] !== undefined) {
      flags[key] = Boolean(rawConfig[key]);
    } else if (Object.prototype.hasOwnProperty.call(fallbackConfig, key) && fallbackConfig[key] !== undefined) {
      flags[key] = Boolean(fallbackConfig[key]);
    } else {
      flags[key] = true;
    }
  }
  return flags;
}

function assertSuperAdmin(actor) {
  if (!actor || (!actor.super_admin && actor.role !== ADMIN_ROLES.SUPER_ADMIN)) {
    throw makeError("Super Admin privileges are required.", 403, "FORBIDDEN_ADMIN_ROLE");
  }
}

function assertPlatformViewer(actor) {
  const role = actor?.role || (actor?.super_admin ? ADMIN_ROLES.SUPER_ADMIN : "");
  if (![ADMIN_ROLES.SUPER_ADMIN, ADMIN_ROLES.SUBSCRIPTION_MANAGER, ADMIN_ROLES.FINANCE_READONLY].includes(role)) {
    throw makeError("Admin role required.", 403, "FORBIDDEN_ADMIN_ROLE");
  }
}

async function writePlatformAudit({ firestore, rtdb, actor, action, targetType, targetId, targetName = "", detail = "", detailsObj = {}, now = Date.now() }) {
  if (firestore) {
    const logId = `audit_${now}_${crypto.randomBytes(5).toString("hex")}`;
    await firestore.doc(`admin/auditLogs/entries/${logId}`).set({
      logId,
      actorUid: actor.uid,
      actorRole: actor.role || ADMIN_ROLES.SUPER_ADMIN,
      action,
      targetType,
      targetId,
      details: detailsObj,
      createdAt: now,
      schemaVersion: SCHEMA_VERSION,
    });
  }
  if (rtdb) {
    try {
      const ref = rtdb.ref("activity").push();
      const eventId = ref.key || `evt_${now}_${crypto.randomBytes(4).toString("hex")}`;
      await ref.set({
        id: String(eventId).slice(0, 80),
        uid: String(targetId || actor.uid).slice(0, 128),
        userName: String(targetName || "Super Admin").slice(0, 120),
        userHandle: `SuperAdmin -> ${String(targetId || actor.uid).slice(0, 12)}`,
        action: String(action).slice(0, 40),
        detail: String(detail).slice(0, 240),
        timestamp: now,
      });
    } catch (_e) {
      // Non-fatal in unit tests where RTDB activity write is optional
    }
  }
}

async function getPlatformControlData({ firestore = null, rtdb, actor, now = Date.now() }) {
  assertPlatformViewer(actor);
  if (!rtdb) throw makeError("Realtime Database unavailable.", 500, "RTDB_UNAVAILABLE");

  const [
    sysConfigSnap,
    usersSnap,
    presenceSnap,
    moderationSnap,
    statsSnap,
    subsSnap,
    reportsSnap,
    invitesSnap,
    activitySnap,
    entSnap,
  ] = await Promise.all([
    rtdb.ref("system/config").once("value"),
    rtdb.ref("users").once("value"),
    rtdb.ref("presence").once("value"),
    rtdb.ref("moderation").once("value"),
    rtdb.ref("userStats").once("value"),
    rtdb.ref("subscriptions").once("value"),
    rtdb.ref("reports").once("value"),
    rtdb.ref("inviteTokens").once("value"),
    rtdb.ref("activity").orderByChild("timestamp").limitToLast(200).once("value"),
    firestore ? firestore.collectionGroup("monetization").get().catch(() => ({ docs: [] })) : Promise.resolve({ docs: [] }),
  ]);

  const rawConfig = sysConfigSnap.val() || {};
  const systemConfig = {
    maintenanceMode: Boolean(rawConfig.maintenanceMode),
    maintenanceMessage: String(rawConfig.maintenanceMessage || "ZeroTrace is undergoing scheduled maintenance. Please check back shortly."),
    announcementText: String(rawConfig.announcementText || ""),
    announcementLevel: ["INFO", "WARNING", "CRITICAL"].includes(rawConfig.announcementLevel) ? rawConfig.announcementLevel : "INFO",
    requireProForApp: Boolean(rawConfig.requireProForApp),
    ...extractFeatureFlags(rawConfig),
    updatedAt: Number(rawConfig.updatedAt || 0),
    updatedBy: String(rawConfig.updatedBy || ""),
  };

  const entByUid = {};
  for (const d of (entSnap.docs || [])) {
    if (d.id === "entitlements") {
      const data = d.data();
      if (data && data.uid) entByUid[data.uid] = data;
    }
  }

  const usersMap = usersSnap.val() || {};
  const presenceMap = presenceSnap.val() || {};
  const modMap = moderationSnap.val() || {};
  const statsMap = statsSnap.val() || {};
  const subsMap = subsSnap.val() || {};

  const users = Object.entries(usersMap).map(([uid, u]) => {
    const p = presenceMap[uid] || {};
    const m = modMap[uid] || {};
    const st = statsMap[uid] || {};
    const legSub = subsMap[uid] || {};
    const ent = entByUid[uid] || null;

    const legacyTier = legSub.plan === "PRO_MONTHLY" || legSub.plan === "PRO_YEARLY" ? TIERS.PRO : TIERS.FREE;
    const tier = ent?.tier || legacyTier;
    const status = ent?.status || legSub.status || SUBSCRIPTION_STATES.FREE;

    return {
      uid,
      name: String(u.name || "ZeroTrace User"),
      username: String(u.username || ""),
      email: String(u.email || ""),
      phoneNumber: String(u.phoneNumber || ""),
      connectId: String(u.connectId || u.phoneOrHandle || ""),
      statusMessage: String(u.statusMessage || ""),
      isOnline: Boolean(p.online),
      lastSeen: Number(p.lastSeen || 0),
      tier,
      status,
      source: String(ent?.source || legSub.source || "NONE"),
      adFree: Boolean(ent ? ent.adFree : tier !== TIERS.FREE),
      expiresAt: Number(ent?.expiresAt ?? legSub.expiresAt ?? 0),
      businessId: String(ent?.businessId || ""),
      businessRole: String(ent?.businessRole || ""),
      isSuspended: Boolean(m.isSuspended),
      canSendMessages: m.canSendMessages !== false,
      canMakeCalls: m.canMakeCalls !== false,
      canPostStatus: m.canPostStatus !== false,
      forceDisconnectAt: Number(m.forceDisconnectAt || 0),
      moderationReason: String(m.reason || ""),
      messagesSentCount: Number(st.messagesSentCount || 0),
      callsStartedCount: Number(st.callsStartedCount || 0),
      statusesPostedCount: Number(st.statusesPostedCount || 0),
      reportsSubmittedCount: Number(st.reportsSubmittedCount || 0),
      lastActiveAt: Number(st.lastActiveAt || 0),
    };
  }).sort((a, b) => {
    if (a.isOnline !== b.isOnline) return a.isOnline ? -1 : 1;
    return (b.lastSeen || 0) - (a.lastSeen || 0);
  });

  const reportsMap = reportsSnap.val() || {};
  const reports = Object.entries(reportsMap)
    .map(([id, r]) => ({
      id: r.id || id,
      reporterUid: String(r.reporterUid || ""),
      reporterName: String(r.reporterName || "ZeroTrace User"),
      reportedUid: String(r.reportedUid || ""),
      reportedName: String(r.reportedName || "ZeroTrace User"),
      reason: String(r.reason || ""),
      details: String(r.details || ""),
      messageId: String(r.messageId || ""),
      messagePreview: String(r.messagePreview || ""),
      status: String(r.status || "OPEN"),
      adminNotes: String(r.adminNotes || ""),
      createdAt: Number(r.createdAt || 0),
      resolvedAt: Number(r.resolvedAt || 0),
      resolvedBy: String(r.resolvedBy || ""),
    }))
    .sort((a, b) => b.createdAt - a.createdAt);

  const invitesMap = invitesSnap.val() || {};
  const inviteSummary = { total: 0, active: 0, used: 0, expired: 0, revoked: 0, totalRedemptions: 0 };
  const invites = Object.entries(invitesMap)
    .map(([tokenHash, inv]) => {
      const effectiveStatus = resolveEffectiveStatus(inv, now);
      const usedCount = Number(inv.usedCount || 0);
      inviteSummary.total += 1;
      inviteSummary.totalRedemptions += usedCount;
      if (effectiveStatus === "ACTIVE") inviteSummary.active += 1;
      else if (effectiveStatus === "USED") inviteSummary.used += 1;
      else if (effectiveStatus === "EXPIRED") inviteSummary.expired += 1;
      else if (effectiveStatus === "REVOKED") inviteSummary.revoked += 1;

      return {
        tokenHash,
        inviteId: String(inv.inviteId || ""),
        codeHash: String(inv.codeHash || ""),
        inviterUid: String(inv.inviterUid || ""),
        inviterName: String(inv.inviterName || "ZeroTrace User"),
        inviterUsername: String(inv.inviterUsername || ""),
        method: String(inv.method || "LINK"),
        maxUses: Number(inv.maxUses || 1),
        usedCount,
        createdAt: Number(inv.createdAt || 0),
        expiresAt: Number(inv.expiresAt || 0),
        revokedAt: Number(inv.revokedAt || 0),
        status: effectiveStatus,
      };
    })
    .sort((a, b) => b.createdAt - a.createdAt);

  const activityMap = activitySnap.val() || {};
  const activity = Object.entries(activityMap)
    .map(([id, ev]) => ({
      id: ev.id || id,
      uid: String(ev.uid || ""),
      userName: String(ev.userName || "ZeroTrace User"),
      userHandle: String(ev.userHandle || ""),
      action: String(ev.action || "EVENT"),
      detail: String(ev.detail || ""),
      timestamp: Number(ev.timestamp || 0),
    }))
    .sort((a, b) => b.timestamp - a.timestamp);

  return {
    systemConfig,
    users,
    reports,
    invites,
    inviteSummary,
    activity,
  };
}

async function adminUpdateUserModeration({
  firestore = null,
  rtdb,
  actor,
  targetUid,
  targetName = "",
  isSuspended = false,
  canSendMessages = true,
  canMakeCalls = true,
  canPostStatus = true,
  forceDisconnect = false,
  reason = "",
  now = Date.now(),
}) {
  assertSuperAdmin(actor);
  if (!rtdb) throw makeError("Realtime Database unavailable.", 500, "RTDB_UNAVAILABLE");
  if (!targetUid) throw makeError("targetUid is required.", 400, "MISSING_TARGET_UID");

  const modRef = rtdb.ref(`moderation/${targetUid}`);
  const existingSnap = await modRef.once("value");
  const existing = existingSnap.val() || {};

  const payload = {
    uid: String(targetUid),
    isSuspended: Boolean(isSuspended),
    canSendMessages: Boolean(canSendMessages),
    canMakeCalls: Boolean(canMakeCalls),
    canPostStatus: Boolean(canPostStatus),
    forceDisconnectAt: forceDisconnect ? now : Number(existing.forceDisconnectAt || 0),
    reason: String(reason || "").trim().slice(0, 300),
    updatedAt: now,
    updatedBy: actor.uid,
  };

  await modRef.set(payload);

  const action = forceDisconnect ? "ADMIN_DISCONNECT" : "ADMIN_MODERATION";
  const detail = forceDisconnect
    ? `Forced session disconnect (${payload.reason || "Admin action"})`
    : `suspended=${payload.isSuspended}, msg=${payload.canSendMessages}, call=${payload.canMakeCalls}, status=${payload.canPostStatus}`;

  await writePlatformAudit({
    firestore,
    rtdb,
    actor,
    action,
    targetType: "user",
    targetId: targetUid,
    targetName: targetName || targetUid,
    detail,
    detailsObj: payload,
    now,
  });

  return { moderation: payload };
}

async function adminUpdateAbuseReport({
  firestore = null,
  rtdb,
  actor,
  reportId,
  status,
  adminNotes = "",
  now = Date.now(),
}) {
  assertSuperAdmin(actor);
  if (!rtdb) throw makeError("Realtime Database unavailable.", 500, "RTDB_UNAVAILABLE");
  if (!reportId) throw makeError("reportId is required.", 400, "MISSING_REPORT_ID");
  const allowedStatuses = ["OPEN", "UNDER_REVIEW", "RESOLVED", "DISMISSED"];
  if (!allowedStatuses.includes(status)) {
    throw makeError("Invalid report status.", 400, "INVALID_REPORT_STATUS");
  }

  const reportRef = rtdb.ref(`reports/${reportId}`);
  const snap = await reportRef.once("value");
  if (!snap.exists()) {
    throw makeError("Abuse report not found.", 404, "REPORT_NOT_FOUND");
  }

  const updates = {
    status,
    adminNotes: String(adminNotes || "").trim().slice(0, 400),
    resolvedAt: status === "RESOLVED" || status === "DISMISSED" ? now : 0,
    resolvedBy: actor.uid,
  };

  await reportRef.update(updates);

  await writePlatformAudit({
    firestore,
    rtdb,
    actor,
    action: "ADMIN_REPORT",
    targetType: "report",
    targetId: reportId,
    targetName: "Abuse Report",
    detail: `Report ${reportId} -> ${status}`,
    detailsObj: updates,
    now,
  });

  return { reportId, ...updates };
}

async function adminUpdateSystemConfig({
  firestore = null,
  rtdb,
  actor,
  config = {},
  now = Date.now(),
}) {
  assertSuperAdmin(actor);
  if (!rtdb) throw makeError("Realtime Database unavailable.", 500, "RTDB_UNAVAILABLE");

  const existingSnap = await rtdb.ref("system/config").once("value");
  const existing = existingSnap.val() || {};

  const level = ["INFO", "WARNING", "CRITICAL"].includes(config.announcementLevel)
    ? config.announcementLevel
    : (["INFO", "WARNING", "CRITICAL"].includes(existing.announcementLevel) ? existing.announcementLevel : "INFO");

  const featureFlags = extractFeatureFlags(config, existing);
  const disabledFeatures = FEATURE_FLAG_KEYS.filter((k) => featureFlags[k] === false);

  const payload = {
    maintenanceMode: Object.prototype.hasOwnProperty.call(config, "maintenanceMode")
      ? Boolean(config.maintenanceMode)
      : Boolean(existing.maintenanceMode),
    maintenanceMessage: String(
      config.maintenanceMessage ??
        existing.maintenanceMessage ??
        "ZeroTrace is undergoing scheduled maintenance. Please check back shortly."
    )
      .trim()
      .slice(0, 400),
    announcementText: String(config.announcementText ?? existing.announcementText ?? "").trim().slice(0, 400),
    announcementLevel: level,
    requireProForApp: Object.prototype.hasOwnProperty.call(config, "requireProForApp")
      ? Boolean(config.requireProForApp)
      : Boolean(existing.requireProForApp),
    ...featureFlags,
    updatedAt: now,
    updatedBy: actor.uid,
  };

  await rtdb.ref("system/config").set(payload);

  await writePlatformAudit({
    firestore,
    rtdb,
    actor,
    action: "ADMIN_SYSTEM",
    targetType: "systemConfig",
    targetId: "global",
    targetName: "System Config",
    detail: `maintenance=${payload.maintenanceMode}, requirePro=${payload.requireProForApp}, disabledFeatures=${disabledFeatures.length > 0 ? disabledFeatures.join(",") : "none"}, level=${payload.announcementLevel}`,
    detailsObj: payload,
    now,
  });

  return { systemConfig: payload };
}

async function adminRevokeInviteToken({
  firestore = null,
  rtdb,
  actor,
  tokenHash,
  reason = "Revoked by Super Admin",
  now = Date.now(),
}) {
  assertSuperAdmin(actor);
  if (!rtdb) throw makeError("Realtime Database unavailable.", 500, "RTDB_UNAVAILABLE");
  if (!tokenHash) throw makeError("tokenHash is required.", 400, "MISSING_TOKEN_HASH");

  const tokenRef = rtdb.ref(`inviteTokens/${tokenHash}`);
  const snap = await tokenRef.once("value");
  if (!snap.exists()) {
    throw makeError("Invite token not found.", 404, "INVITE_NOT_FOUND");
  }
  const inv = snap.val();
  const inviterUid = String(inv.inviterUid || "");
  const inviteId = String(inv.inviteId || "");
  const codeHash = String(inv.codeHash || "");

  const updates = {};
  updates[`inviteTokens/${tokenHash}/status`] = "REVOKED";
  updates[`inviteTokens/${tokenHash}/revokedAt`] = now;
  if (codeHash) {
    updates[`referralCodes/${codeHash}/status`] = "REVOKED";
    updates[`referralCodes/${codeHash}/revokedAt`] = now;
  }
  if (inviterUid && inviteId) {
    updates[`userInvites/${inviterUid}/${inviteId}/status`] = "REVOKED";
    updates[`userInvites/${inviterUid}/${inviteId}/revokedAt`] = now;
  }

  await rtdb.ref().update(updates);

  await writePlatformAudit({
    firestore,
    rtdb,
    actor,
    action: "ADMIN_REVOKE_INVITE",
    targetType: "inviteToken",
    targetId: inviteId || tokenHash,
    targetName: inv.inviterName || inviterUid || "Invite",
    detail: `Revoked invite ${inviteId || tokenHash.slice(0, 10)} (${String(reason).slice(0, 120)})`,
    detailsObj: { tokenHash, inviteId, inviterUid, reason },
    now,
  });

  return { revoked: true, tokenHash, inviteId, revokedAt: now };
}

module.exports = {
  getPlatformControlData,
  adminUpdateUserModeration,
  adminUpdateAbuseReport,
  adminUpdateSystemConfig,
  adminRevokeInviteToken,
};
