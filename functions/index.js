"use strict";

const { onRequest } = require("firebase-functions/v2/https");
const { onMessagePublished } = require("firebase-functions/v2/pubsub");
const { setGlobalOptions } = require("firebase-functions/v2");
const admin = require("firebase-admin");
const {
  CHANNEL,
  executeDiscoverableSearch,
  executeContactDiscovery,
  verifyTargetDiscoverability,
} = require("./discoverabilityPolicy");
const {
  createInvitation,
  previewInvitation,
  acceptInvitation,
  revokeInvitation,
} = require("./invitePolicy");
const { createPlayApiClient } = require("./monetization/playApiClient");
const monetization = require("./monetization/monetizationService");
const platformAdmin = require("./platformAdminService");

const PRODUCTION_RTDB_URL = "https://connect-cd680-default-rtdb.asia-southeast1.firebasedatabase.app";
const RTDN_PUBSUB_TOPIC = process.env.PLAY_RTDN_TOPIC || "play-rtdn-subscriptions";

if (!admin.apps.length) {
  const emulatorHost = process.env.FIREBASE_DATABASE_EMULATOR_HOST;
  const projectId = process.env.GCLOUD_PROJECT || "connect-cd680";
  const databaseURL = emulatorHost
    ? `http://${emulatorHost}?ns=${projectId}`
    : PRODUCTION_RTDB_URL;
  admin.initializeApp({ databaseURL });
}

setGlobalOptions({
  region: "asia-southeast1",
  maxInstances: 10,
});

function setSecurityHeaders(res) {
  res.set("Cache-Control", "no-store, no-cache, must-revalidate, private");
  res.set("Pragma", "no-cache");
  res.set("X-Content-Type-Options", "nosniff");
  res.set("Access-Control-Allow-Origin", "*");
  res.set("Access-Control-Allow-Headers", "Content-Type, Authorization, X-Firebase-AppCheck");
  res.set("Access-Control-Allow-Methods", "POST, OPTIONS");
}

async function verifyOptionalAppCheck(req) {
  const enforce = process.env.ENFORCE_APP_CHECK === "true";
  const token = req.get("X-Firebase-AppCheck") || "";
  if (!token) {
    if (enforce) {
      const err = new Error("App Check token required.");
      err.statusCode = 401;
      err.code = "APP_CHECK_MISSING";
      throw err;
    }
    return false;
  }
  try {
    await admin.appCheck().verifyToken(token);
    return true;
  } catch (_e) {
    if (enforce) {
      const err = new Error("Invalid Firebase App Check token.");
      err.statusCode = 401;
      err.code = "APP_CHECK_INVALID";
      throw err;
    }
    return false;
  }
}

async function authenticateRequest(req, { checkAppCheck = true } = {}) {
  if (checkAppCheck) {
    await verifyOptionalAppCheck(req);
  }
  const authHeader = req.get("Authorization") || req.get("authorization") || "";
  if (!authHeader.startsWith("Bearer ")) {
    const err = new Error("Missing Bearer authentication token.");
    err.statusCode = 401;
    throw err;
  }
  const idToken = authHeader.slice("Bearer ".length).trim();
  if (!idToken) {
    const err = new Error("Empty authentication token.");
    err.statusCode = 401;
    throw err;
  }
  try {
    const decoded = await admin.auth().verifyIdToken(idToken);
    if (!decoded || !decoded.uid) {
      const err = new Error("Invalid authentication token.");
      err.statusCode = 401;
      throw err;
    }
    return decoded;
  } catch (_e) {
    const err = new Error("Unauthorized: invalid or expired Firebase ID token.");
    err.statusCode = 401;
    throw err;
  }
}

function actorFromDecoded(decoded) {
  return {
    uid: decoded.uid,
    email: decoded.email || "",
    super_admin: decoded.super_admin === true,
    role: decoded.role || (decoded.super_admin === true ? "super_admin" : ""),
    mfaVerified: Boolean(decoded.firebase?.sign_in_second_factor),
  };
}

function parseJsonBody(req) {
  if (req.body && typeof req.body === "object") {
    return req.body;
  }
  if (typeof req.body === "string" && req.body.trim()) {
    try {
      return JSON.parse(req.body);
    } catch (_e) {
      const err = new Error("Invalid JSON request body.");
      err.statusCode = 400;
      throw err;
    }
  }
  return {};
}

function handleError(res, err) {
  const status = typeof err?.statusCode === "number" ? err.statusCode : 500;
  const payload = {
    error: status === 500 ? "Internal service error." : (err.message || "Request rejected."),
  };
  if (err?.code) {
    payload.code = err.code;
  }
  if (err?.existingInviteId) {
    payload.existingInviteId = err.existingInviteId;
  }
  if (err?.rateLimit) {
    payload.rateLimit = err.rateLimit;
  }
  res.status(status).json(payload);
}

function handleCorsAndMethod(req, res) {
  setSecurityHeaders(res);
  if (req.method === "OPTIONS") {
    res.status(204).send("");
    return false;
  }
  if (req.method !== "POST") {
    res.status(405).json({ error: "Method not allowed. Use POST." });
    return false;
  }
  return true;
}

// =========================================================================
// EXISTING DISCOVERABILITY & INVITE ENDPOINTS (PRESERVED)
// =========================================================================

exports.searchDiscoverableUsers = onRequest(async (req, res) => {
  if (!handleCorsAndMethod(req, res)) return;
  try {
    const decoded = await authenticateRequest(req, { checkAppCheck: false });
    const body = parseJsonBody(req);
    const out = await executeDiscoverableSearch({
      db: admin.database(),
      requesterUid: decoded.uid,
      rawQuery: body.query,
      requestedChannel: body.channel || CHANNEL.AUTO,
    });
    res.status(200).json(out);
  } catch (err) {
    handleError(res, err);
  }
});

exports.discoverContacts = onRequest(async (req, res) => {
  if (!handleCorsAndMethod(req, res)) return;
  try {
    const decoded = await authenticateRequest(req, { checkAppCheck: false });
    const body = parseJsonBody(req);
    const out = await executeContactDiscovery({
      db: admin.database(),
      requesterUid: decoded.uid,
      identifiers: body.identifiers,
    });
    res.status(200).json(out);
  } catch (err) {
    handleError(res, err);
  }
});

exports.verifyDiscoverableTarget = onRequest(async (req, res) => {
  if (!handleCorsAndMethod(req, res)) return;
  try {
    const decoded = await authenticateRequest(req, { checkAppCheck: false });
    const body = parseJsonBody(req);
    const out = await verifyTargetDiscoverability({
      db: admin.database(),
      requesterUid: decoded.uid,
      targetUid: body.targetUid,
      channel: body.channel || CHANNEL.USERNAME,
    });
    res.status(200).json(out);
  } catch (err) {
    handleError(res, err);
  }
});

exports.createInvitation = onRequest(async (req, res) => {
  if (!handleCorsAndMethod(req, res)) return;
  try {
    const decoded = await authenticateRequest(req, { checkAppCheck: false });
    const body = parseJsonBody(req);
    const out = await createInvitation({
      db: admin.database(),
      requesterUid: decoded.uid,
      inviteId: body.inviteId,
      tokenHash: body.tokenHash,
      referralCodeHash: body.referralCodeHash,
      maxUses: body.maxUses,
      expiresInMs: body.expiresInMs,
      inviterName: body.inviterName || decoded.name || "ZeroTrace User",
      inviterUsername: body.inviterUsername || "",
      inviterAvatarSeed: body.inviterAvatarSeed || decoded.uid,
      method: body.method || "LINK",
      recipientKeyHash: body.recipientKeyHash || "",
      replaceDuplicate: body.replaceDuplicate === true,
    });
    res.status(200).json(out);
  } catch (err) {
    handleError(res, err);
  }
});

exports.previewInvitation = onRequest(async (req, res) => {
  if (!handleCorsAndMethod(req, res)) return;
  try {
    const decoded = await authenticateRequest(req, { checkAppCheck: false });
    const body = parseJsonBody(req);
    const out = await previewInvitation({
      db: admin.database(),
      requesterUid: decoded.uid,
      token: body.token || "",
      referralCode: body.referralCode || "",
    });
    res.status(200).json(out);
  } catch (err) {
    handleError(res, err);
  }
});

exports.acceptInvitation = onRequest(async (req, res) => {
  if (!handleCorsAndMethod(req, res)) return;
  try {
    const decoded = await authenticateRequest(req, { checkAppCheck: false });
    const body = parseJsonBody(req);
    const out = await acceptInvitation({
      db: admin.database(),
      requesterUid: decoded.uid,
      accepterName: body.accepterName || decoded.name || "ZeroTrace User",
      token: body.token || "",
      referralCode: body.referralCode || "",
    });
    res.status(200).json(out);
  } catch (err) {
    handleError(res, err);
  }
});

exports.revokeInvitation = onRequest(async (req, res) => {
  if (!handleCorsAndMethod(req, res)) return;
  try {
    const decoded = await authenticateRequest(req, { checkAppCheck: false });
    const body = parseJsonBody(req);
    const out = await revokeInvitation({
      db: admin.database(),
      requesterUid: decoded.uid,
      inviteId: body.inviteId,
    });
    res.status(200).json(out);
  } catch (err) {
    handleError(res, err);
  }
});

// =========================================================================
// MONETIZATION PLATFORM ENDPOINTS
// =========================================================================

exports.getSubscriptionCatalog = onRequest(async (req, res) => {
  if (!handleCorsAndMethod(req, res)) return;
  try {
    await authenticateRequest(req);
    const out = await monetization.getSubscriptionCatalog({
      firestore: admin.firestore(),
    });
    res.status(200).json(out);
  } catch (err) {
    handleError(res, err);
  }
});

exports.verifyPlayPurchase = onRequest(async (req, res) => {
  if (!handleCorsAndMethod(req, res)) return;
  try {
    const decoded = await authenticateRequest(req);
    const body = parseJsonBody(req);
    const out = await monetization.verifyPlayPurchase({
      firestore: admin.firestore(),
      rtdb: admin.database(),
      playApi: createPlayApiClient(),
      uid: decoded.uid,
      purchaseToken: body.purchaseToken,
      productId: body.productId || "",
      basePlanId: body.basePlanId || "",
    });
    res.status(200).json(out);
  } catch (err) {
    handleError(res, err);
  }
});

exports.processPlayRTDN = onMessagePublished(RTDN_PUBSUB_TOPIC, async (event) => {
  const messageData = event.data?.message;
  let parsed = null;
  if (messageData?.json) {
    parsed = messageData.json;
  } else if (messageData?.data) {
    const decoded = Buffer.from(messageData.data, "base64").toString("utf8");
    parsed = JSON.parse(decoded);
  }
  await monetization.processPlayRTDN({
    firestore: admin.firestore(),
    rtdb: admin.database(),
    playApi: createPlayApiClient(),
    pubsubPayload: parsed,
    messageId: messageData?.messageId || event.id || "",
  });
});

exports.refreshEntitlements = onRequest(async (req, res) => {
  if (!handleCorsAndMethod(req, res)) return;
  try {
    const decoded = await authenticateRequest(req);
    const out = await monetization.refreshEntitlements({
      firestore: admin.firestore(),
      rtdb: admin.database(),
      uid: decoded.uid,
    });
    res.status(200).json(out);
  } catch (err) {
    handleError(res, err);
  }
});

exports.restorePurchases = onRequest(async (req, res) => {
  if (!handleCorsAndMethod(req, res)) return;
  try {
    const decoded = await authenticateRequest(req);
    const body = parseJsonBody(req);
    const out = await monetization.restorePurchases({
      firestore: admin.firestore(),
      rtdb: admin.database(),
      playApi: createPlayApiClient(),
      uid: decoded.uid,
      purchases: body.purchases || [],
    });
    res.status(200).json(out);
  } catch (err) {
    handleError(res, err);
  }
});

exports.getSubscriptionStatus = onRequest(async (req, res) => {
  if (!handleCorsAndMethod(req, res)) return;
  try {
    const decoded = await authenticateRequest(req);
    const out = await monetization.getSubscriptionStatus({
      firestore: admin.firestore(),
      rtdb: admin.database(),
      uid: decoded.uid,
    });
    res.status(200).json(out);
  } catch (err) {
    handleError(res, err);
  }
});

exports.createBusinessAccount = onRequest(async (req, res) => {
  if (!handleCorsAndMethod(req, res)) return;
  try {
    const decoded = await authenticateRequest(req);
    const body = parseJsonBody(req);
    const actor = actorFromDecoded(decoded);
    const isAdminOverride = actor.role === "super_admin" && Boolean(body.ownerUid);
    const out = await monetization.createBusinessAccount({
      firestore: admin.firestore(),
      rtdb: admin.database(),
      uid: isAdminOverride ? body.ownerUid : decoded.uid,
      name: body.name,
      category: body.category,
      description: body.description,
      supportEmail: body.supportEmail,
      isPublic: body.isPublic !== false,
      seatLimitOverride: isAdminOverride ? body.seatLimit : null,
      isAdminOverride,
    });
    res.status(200).json(out);
  } catch (err) {
    handleError(res, err);
  }
});

exports.inviteBusinessMember = onRequest(async (req, res) => {
  if (!handleCorsAndMethod(req, res)) return;
  try {
    const decoded = await authenticateRequest(req);
    const body = parseJsonBody(req);
    const out = await monetization.inviteBusinessMember({
      firestore: admin.firestore(),
      businessId: body.businessId,
      inviterUid: decoded.uid,
      targetUid: body.targetUid || "",
      targetEmail: body.targetEmail || "",
      role: body.role || "AGENT",
    });
    res.status(200).json(out);
  } catch (err) {
    handleError(res, err);
  }
});

exports.acceptBusinessInvitation = onRequest(async (req, res) => {
  if (!handleCorsAndMethod(req, res)) return;
  try {
    const decoded = await authenticateRequest(req);
    const body = parseJsonBody(req);
    const out = await monetization.acceptBusinessInvitation({
      firestore: admin.firestore(),
      rtdb: admin.database(),
      inviteId: body.inviteId,
      uid: decoded.uid,
      userEmail: decoded.email || "",
    });
    res.status(200).json(out);
  } catch (err) {
    handleError(res, err);
  }
});

exports.removeBusinessMember = onRequest(async (req, res) => {
  if (!handleCorsAndMethod(req, res)) return;
  try {
    const decoded = await authenticateRequest(req);
    const body = parseJsonBody(req);
    const actor = actorFromDecoded(decoded);
    const out = await monetization.removeBusinessMember({
      firestore: admin.firestore(),
      rtdb: admin.database(),
      businessId: body.businessId,
      actorUid: decoded.uid,
      memberUid: body.memberUid,
      isAdminOverride: actor.role === "super_admin",
    });
    res.status(200).json(out);
  } catch (err) {
    handleError(res, err);
  }
});

exports.updateBusinessSettings = onRequest(async (req, res) => {
  if (!handleCorsAndMethod(req, res)) return;
  try {
    const decoded = await authenticateRequest(req);
    const body = parseJsonBody(req);
    const out = await monetization.updateBusinessSettings({
      firestore: admin.firestore(),
      businessId: body.businessId,
      actorUid: decoded.uid,
      updates: body.updates || body,
    });
    res.status(200).json(out);
  } catch (err) {
    handleError(res, err);
  }
});

exports.listPublicBusinesses = onRequest(async (req, res) => {
  if (!handleCorsAndMethod(req, res)) return;
  try {
    await authenticateRequest(req);
    const body = parseJsonBody(req);
    const out = await monetization.listPublicBusinesses({
      firestore: admin.firestore(),
      query: body.query || "",
      limit: body.limit || 25,
    });
    res.status(200).json(out);
  } catch (err) {
    handleError(res, err);
  }
});

exports.grantPromotionalAccess = onRequest(async (req, res) => {
  if (!handleCorsAndMethod(req, res)) return;
  try {
    const decoded = await authenticateRequest(req);
    const body = parseJsonBody(req);
    const out = await monetization.grantPromotionalAccess({
      firestore: admin.firestore(),
      rtdb: admin.database(),
      actor: actorFromDecoded(decoded),
      targetUid: body.targetUid,
      tier: body.tier,
      durationDays: body.durationDays,
      reason: body.reason,
    });
    res.status(200).json(out);
  } catch (err) {
    handleError(res, err);
  }
});

exports.revokePromotionalAccess = onRequest(async (req, res) => {
  if (!handleCorsAndMethod(req, res)) return;
  try {
    const decoded = await authenticateRequest(req);
    const body = parseJsonBody(req);
    const out = await monetization.revokePromotionalAccess({
      firestore: admin.firestore(),
      rtdb: admin.database(),
      actor: actorFromDecoded(decoded),
      grantId: body.grantId || "",
      targetUid: body.targetUid || "",
      reason: body.reason || "",
    });
    res.status(200).json(out);
  } catch (err) {
    handleError(res, err);
  }
});

exports.getRevenueDashboard = onRequest(async (req, res) => {
  if (!handleCorsAndMethod(req, res)) return;
  try {
    const decoded = await authenticateRequest(req);
    const body = parseJsonBody(req);
    const out = await monetization.getRevenueDashboard({
      firestore: admin.firestore(),
      rtdb: admin.database(),
      actor: actorFromDecoded(decoded),
      range: body.range || "30d",
      startDate: body.startDate || "",
      endDate: body.endDate || "",
    });
    res.status(200).json(out);
  } catch (err) {
    handleError(res, err);
  }
});

exports.updateAdConfiguration = onRequest(async (req, res) => {
  if (!handleCorsAndMethod(req, res)) return;
  try {
    const decoded = await authenticateRequest(req);
    const body = parseJsonBody(req);
    const out = await monetization.updateAdConfiguration({
      firestore: admin.firestore(),
      actor: actorFromDecoded(decoded),
      configUpdates: body.configUpdates || body,
    });
    res.status(200).json(out);
  } catch (err) {
    handleError(res, err);
  }
});

exports.recordAdEvent = onRequest(async (req, res) => {
  if (!handleCorsAndMethod(req, res)) return;
  try {
    const decoded = await authenticateRequest(req);
    const body = parseJsonBody(req);
    const out = await monetization.recordAdEvent({
      firestore: admin.firestore(),
      uid: decoded.uid,
      placement: body.placement,
      eventType: body.eventType || "IMPRESSION",
      estimatedRevenueMicros: body.estimatedRevenueMicros || 0,
      currencyCode: body.currencyCode || "INR",
    });
    res.status(200).json(out);
  } catch (err) {
    handleError(res, err);
  }
});

exports.adminListMonetizationData = onRequest(async (req, res) => {
  if (!handleCorsAndMethod(req, res)) return;
  try {
    const decoded = await authenticateRequest(req);
    const body = parseJsonBody(req);
    const out = await monetization.adminListMonetizationData({
      firestore: admin.firestore(),
      rtdb: admin.database(),
      actor: actorFromDecoded(decoded),
      section: body.section || "subscriptions",
      limit: body.limit || 50,
    });
    res.status(200).json(out);
  } catch (err) {
    handleError(res, err);
  }
});

exports.bootstrapAdminClaims = onRequest(async (req, res) => {
  if (!handleCorsAndMethod(req, res)) return;
  try {
    const decoded = await authenticateRequest(req, { checkAppCheck: false });
    const out = await monetization.bootstrapAdminClaims({
      firestore: admin.firestore(),
      auth: admin.auth(),
      rtdb: admin.database(),
      requesterUid: decoded.uid,
    });
    res.status(200).json(out);
  } catch (err) {
    handleError(res, err);
  }
});

exports.setAdminRole = onRequest(async (req, res) => {
  if (!handleCorsAndMethod(req, res)) return;
  try {
    const decoded = await authenticateRequest(req);
    const body = parseJsonBody(req);
    const out = await monetization.setAdminRole({
      firestore: admin.firestore(),
      auth: admin.auth(),
      actor: actorFromDecoded(decoded),
      targetUid: body.targetUid,
      role: body.role,
    });
    res.status(200).json(out);
  } catch (err) {
    handleError(res, err);
  }
});

// =========================================================================
// UNIFIED PLATFORM SUPER ADMIN ENDPOINTS
// =========================================================================

exports.adminGetPlatformControlData = onRequest(async (req, res) => {
  if (!handleCorsAndMethod(req, res)) return;
  try {
    const decoded = await authenticateRequest(req);
    const out = await platformAdmin.getPlatformControlData({
      firestore: admin.firestore(),
      rtdb: admin.database(),
      actor: actorFromDecoded(decoded),
    });
    res.status(200).json(out);
  } catch (err) {
    handleError(res, err);
  }
});

exports.adminUpdateUserModeration = onRequest(async (req, res) => {
  if (!handleCorsAndMethod(req, res)) return;
  try {
    const decoded = await authenticateRequest(req);
    const body = parseJsonBody(req);
    const out = await platformAdmin.adminUpdateUserModeration({
      firestore: admin.firestore(),
      rtdb: admin.database(),
      actor: actorFromDecoded(decoded),
      targetUid: body.targetUid,
      targetName: body.targetName || "",
      isSuspended: body.isSuspended === true,
      canSendMessages: body.canSendMessages !== false,
      canMakeCalls: body.canMakeCalls !== false,
      canPostStatus: body.canPostStatus !== false,
      forceDisconnect: body.forceDisconnect === true,
      reason: body.reason || "",
    });
    res.status(200).json(out);
  } catch (err) {
    handleError(res, err);
  }
});

exports.adminUpdateAbuseReport = onRequest(async (req, res) => {
  if (!handleCorsAndMethod(req, res)) return;
  try {
    const decoded = await authenticateRequest(req);
    const body = parseJsonBody(req);
    const out = await platformAdmin.adminUpdateAbuseReport({
      firestore: admin.firestore(),
      rtdb: admin.database(),
      actor: actorFromDecoded(decoded),
      reportId: body.reportId,
      status: body.status,
      adminNotes: body.adminNotes || "",
    });
    res.status(200).json(out);
  } catch (err) {
    handleError(res, err);
  }
});

exports.adminUpdateSystemConfig = onRequest(async (req, res) => {
  if (!handleCorsAndMethod(req, res)) return;
  try {
    const decoded = await authenticateRequest(req);
    const body = parseJsonBody(req);
    const out = await platformAdmin.adminUpdateSystemConfig({
      firestore: admin.firestore(),
      rtdb: admin.database(),
      actor: actorFromDecoded(decoded),
      config: body.config || body,
    });
    res.status(200).json(out);
  } catch (err) {
    handleError(res, err);
  }
});

exports.adminRevokeInviteToken = onRequest(async (req, res) => {
  if (!handleCorsAndMethod(req, res)) return;
  try {
    const decoded = await authenticateRequest(req);
    const body = parseJsonBody(req);
    const out = await platformAdmin.adminRevokeInviteToken({
      firestore: admin.firestore(),
      rtdb: admin.database(),
      actor: actorFromDecoded(decoded),
      tokenHash: body.tokenHash,
      reason: body.reason || "Revoked by Super Admin",
    });
    res.status(200).json(out);
  } catch (err) {
    handleError(res, err);
  }
});
