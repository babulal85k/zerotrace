"use strict";

const { onRequest } = require("firebase-functions/v2/https");
const { onMessagePublished } = require("firebase-functions/v2/pubsub");
const { setGlobalOptions } = require("firebase-functions/v2");
const { defineSecret } = require("firebase-functions/params");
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
const { generateSmartReplies } = require("./smartReplyPolicy");
const { createPlayApiClient } = require("./monetization/playApiClient");
const monetization = require("./monetization/monetizationService");
const platformAdmin = require("./platformAdminService");
const botAdmin = require("./bot/botAdmin");
const botConfig = require("./bot/botConfiguration");
const botMgmt = require("./bot/botManagement");
const botDeletion = require("./bot/botDeletion");
const botExec = require("./bot/botExecution");
const botMembership = require("./bot/botMembership");
const groupCallService = require("./calls/groupCallService");

const GEMINI_API_KEY = defineSecret("GEMINI_API_KEY");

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
      inviterAvatarSeed: body.inviterAvatarSeed || "",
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
      rtdb: admin.database(),
      businessId: body.businessId,
      inviterUid: decoded.uid,
      targetUid: body.targetUid || "",
      targetEmail: body.targetEmail || "",
      targetUsername: body.targetUsername || "",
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
      rtdb: admin.database(),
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

// =========================================================================
// CLOUD AI SMART REPLIES (AUTHENTICATED, SECRET-MANAGER BACKED)
// =========================================================================

exports.generateSmartReplies = onRequest(
  { secrets: [GEMINI_API_KEY] },
  async (req, res) => {
    if (!handleCorsAndMethod(req, res)) return;
    try {
      const decoded = await authenticateRequest(req, { checkAppCheck: true });
      const body = parseJsonBody(req);
      const out = await generateSmartReplies({
        db: admin.database(),
        requesterUid: decoded.uid,
        body,
        apiKey: GEMINI_API_KEY.value(),
      });
      res.status(200).json(out);
    } catch (err) {
      handleError(res, err);
    }
  }
);

// =========================================================================
// ATOMIC ACCOUNT DELETION (AUTHENTICATED, RECENT-LOGIN PROTECTED)
// =========================================================================

exports.deleteUserAccount = onRequest(async (req, res) => {
  if (!handleCorsAndMethod(req, res)) return;
  try {
    const decoded = await authenticateRequest(req, { checkAppCheck: false });
    const out = await monetization.deleteUserAccount({
      firestore: admin.firestore(),
      rtdb: admin.database(),
      auth: admin.auth(),
      decoded,
    });
    res.status(200).json(out);
  } catch (err) {
    handleError(res, err);
  }
});

// =========================================================================
// ADMIN, BOT MANAGEMENT & GROUP AUTOMATION ENDPOINTS
// =========================================================================

function createActorEndpoint(handler, { checkAppCheck = true } = {}) {
  return onRequest(async (req, res) => {
    if (!handleCorsAndMethod(req, res)) return;
    try {
      const decoded = await authenticateRequest(req, { checkAppCheck });
      const firestore = admin.firestore();
      const rtdb = admin.database();
      const auth = admin.auth();
      const actor = await botAdmin.resolveAuthenticatedActor({ firestore, rtdb, decoded });
      const body = parseJsonBody(req);
      const requestId = req.get("X-Request-Id") || "";
      const out = await handler({ firestore, rtdb, auth, decoded, actor, body, requestId });
      res.status(200).json(out);
    } catch (err) {
      handleError(res, err);
    }
  });
}

// --- Super Admin: Admin Hierarchy & Bot Governance ---
exports.adminCreateBotAdmin = createActorEndpoint(({ firestore, auth, rtdb, actor, body, requestId }) =>
  botAdmin.createAdmin({
    firestore,
    auth,
    rtdb,
    actor,
    targetUid: body.targetUid || "",
    email: body.email || "",
    displayName: body.displayName || "",
    quotaOverride: body.quotaOverride || null,
    requestId,
  })
);

exports.adminSuspendBotAdmin = createActorEndpoint(({ firestore, auth, actor, body, requestId }) =>
  botAdmin.suspendAdmin({
    firestore,
    auth,
    actor,
    targetUid: body.targetUid,
    reason: body.reason || "",
    requestId,
  })
);

exports.adminReactivateBotAdmin = createActorEndpoint(({ firestore, auth, actor, body, requestId }) =>
  botAdmin.reactivateAdmin({
    firestore,
    auth,
    actor,
    targetUid: body.targetUid,
    requestId,
  })
);

exports.adminRemoveBotAdmin = createActorEndpoint(({ firestore, auth, actor, body, requestId }) =>
  botAdmin.removeAdminRole({
    firestore,
    auth,
    actor,
    targetUid: body.targetUid,
    reason: body.reason || "",
    requestId,
  })
);

exports.adminListBotAdmins = createActorEndpoint(({ firestore, actor }) =>
  botAdmin.listAdmins({ firestore, actor })
);

exports.adminListAllBots = createActorEndpoint(({ firestore, actor, body }) =>
  botMgmt.listAllBots({
    firestore,
    actor,
    ownerAdminId: body.ownerAdminId || "",
    status: body.status || "",
    botType: body.botType || "",
    query: body.query || "",
    pageSize: body.pageSize || 50,
    offset: body.offset || 0,
  })
);

exports.adminSuspendBot = createActorEndpoint(({ firestore, actor, body, requestId }) =>
  botMgmt.suspendAnyBot({
    firestore,
    actor,
    botId: body.botId,
    reason: body.reason || "",
    requestId,
  })
);

exports.adminUnsuspendBot = createActorEndpoint(({ firestore, actor, body, requestId }) =>
  botMgmt.unsuspendAnyBot({
    firestore,
    actor,
    botId: body.botId,
    requestId,
  })
);

exports.adminDeleteBot = createActorEndpoint(({ firestore, actor, body, requestId }) =>
  botMgmt.deleteBot({
    firestore,
    actor,
    botId: body.botId,
    requestId,
  })
);

exports.adminTransferBotOwnership = createActorEndpoint(({ firestore, actor, body, requestId }) =>
  botMgmt.transferBotOwnership({
    firestore,
    actor,
    botId: body.botId,
    newOwnerAdminId: body.newOwnerAdminId,
    requestId,
  })
);

exports.adminGetGlobalBotPolicy = createActorEndpoint(async ({ firestore, actor }) => {
  botAdmin.assertActiveAdminActor(actor);
  return { policy: await botAdmin.getGlobalBotPolicy({ firestore }) };
});

exports.adminUpdateGlobalBotPolicy = createActorEndpoint(({ firestore, actor, body, requestId }) =>
  botMgmt.updateGlobalBotPolicy({
    firestore,
    actor,
    policyUpdates: body.policy || body,
    requestId,
  })
);

exports.adminSetAdminBotQuota = createActorEndpoint(({ firestore, actor, body, requestId }) =>
  botMgmt.setAdminBotQuota({
    firestore,
    actor,
    targetAdminUid: body.targetAdminUid,
    maxBotsPerAdmin: body.maxBotsPerAdmin,
    maxActiveBots: body.maxActiveBots,
    requestId,
  })
);

exports.adminViewBotAuditLogs = createActorEndpoint(({ firestore, actor, body }) =>
  botMgmt.viewBotAuditLogs({
    firestore,
    actor,
    botId: body.botId || "",
    ownerAdminId: body.ownerAdminId || "",
    action: body.action || "",
    limit: body.limit || 100,
  })
);

exports.adminViewBotUsage = createActorEndpoint(({ firestore, actor, body }) =>
  botMgmt.viewBotUsage({
    firestore,
    actor,
    botId: body.botId || "",
    date: body.date || "",
  })
);

exports.adminListBotDeletionJobs = createActorEndpoint(({ firestore, actor, body }) =>
  botDeletion.listBotDeletionJobs({
    firestore,
    actor,
    limit: body.limit || 30,
  })
);

exports.adminCancelBotDeletionJob = createActorEndpoint(({ firestore, actor, body, requestId }) =>
  botDeletion.cancelBotDeletionJob({
    firestore,
    actor,
    jobId: body.jobId,
    requestId,
  })
);

// --- Admin: Bot Creation, Management, Configuration & Execution ---
exports.createBot = createActorEndpoint(({ firestore, rtdb, actor, body, requestId }) =>
  botMgmt.createBot({ firestore, rtdb, actor, payload: body, requestId })
);

exports.getOwnedBots = createActorEndpoint(({ firestore, actor, body }) =>
  botMgmt.getOwnedBots({
    firestore,
    actor,
    query: body.query || "",
    status: body.status || "",
    botType: body.botType || "",
    sortBy: body.sortBy || "updatedAt",
    pageSize: body.pageSize || 25,
    offset: body.offset || 0,
  })
);

exports.getBotDetails = createActorEndpoint(({ firestore, actor, body }) =>
  botMgmt.getBotDetails({ firestore, actor, botId: body.botId })
);

exports.updateBotProfile = createActorEndpoint(({ firestore, actor, body, requestId }) =>
  botMgmt.updateBotProfile({
    firestore,
    actor,
    botId: body.botId,
    updates: body.updates || body,
    requestId,
  })
);

exports.getBotConfiguration = createActorEndpoint(({ firestore, actor, body }) =>
  botConfig.getBotConfiguration({ firestore, actor, botId: body.botId })
);

exports.updateBotConfiguration = createActorEndpoint(({ firestore, actor, body, requestId }) =>
  botConfig.updateBotConfiguration({
    firestore,
    actor,
    botId: body.botId,
    configuration: body.configuration || body,
    requestId,
  })
);

exports.pauseBot = createActorEndpoint(({ firestore, actor, body, requestId }) =>
  botMgmt.pauseBot({ firestore, actor, botId: body.botId, requestId })
);

exports.resumeBot = createActorEndpoint(({ firestore, actor, body, requestId }) =>
  botMgmt.resumeBot({ firestore, actor, botId: body.botId, requestId })
);

exports.deleteBot = createActorEndpoint(({ firestore, actor, body, requestId }) =>
  botMgmt.deleteBot({ firestore, actor, botId: body.botId, requestId })
);

exports.requestDeleteAllOwnedBots = createActorEndpoint(({ firestore, actor, body, requestId }) =>
  botDeletion.requestDeleteAllOwnedBots({
    firestore,
    actor,
    targetOwnerUid: body.targetOwnerUid || "",
    confirmPhrase: body.confirmPhrase || "",
    requestId,
  })
);

exports.processBotDeletionJob = createActorEndpoint(({ firestore, actor, body, requestId }) =>
  botDeletion.processBotDeletionJob({
    firestore,
    actor,
    jobId: body.jobId,
    maxBatches: body.maxBatches || 10,
    requestId,
  })
);

exports.getBotDeletionJobStatus = createActorEndpoint(({ firestore, actor, body }) =>
  botDeletion.getBotDeletionJobStatus({ firestore, actor, jobId: body.jobId })
);

exports.addBotToGroup = createActorEndpoint(({ firestore, rtdb, actor, body, requestId }) =>
  botMembership.addBotToGroup({
    firestore,
    rtdb,
    actor,
    groupId: body.groupId,
    botId: body.botId,
    requestId,
  })
);

exports.removeBotFromGroup = createActorEndpoint(({ firestore, rtdb, actor, body, requestId }) =>
  botMembership.removeBotFromGroup({
    firestore,
    rtdb,
    actor,
    groupId: body.groupId,
    botId: body.botId,
    requestId,
  })
);

exports.listBotGroups = createActorEndpoint(({ firestore, actor, body }) =>
  botMembership.listBotGroups({ firestore, actor, botId: body.botId })
);

exports.listPermittedGroups = createActorEndpoint(({ firestore, actor }) =>
  botMembership.listPermittedGroups({ firestore, actor })
);

exports.sendManualBotMessage = createActorEndpoint(({ firestore, rtdb, actor, body, requestId }) =>
  botExec.sendManualBotMessage({
    firestore,
    rtdb,
    actor,
    botId: body.botId,
    groupId: body.groupId,
    text: body.text || "",
    actionType: body.actionType || "SEND_TEXT",
    templateKey: body.templateKey || "",
    replyToMessageId: body.replyToMessageId || "",
    idempotencyKey: body.idempotencyKey || "",
    requestId,
  })
);

exports.processBotTrigger = createActorEndpoint(({ firestore, rtdb, actor, body }) =>
  botExec.processBotTrigger({
    firestore,
    rtdb,
    actor,
    groupId: body.groupId,
    triggerType: body.triggerType,
    triggerContext: body.triggerContext || {},
    targetBotId: body.targetBotId || "",
  })
);

exports.getBotActivity = createActorEndpoint(({ firestore, actor, body }) =>
  botExec.getBotActivity({
    firestore,
    actor,
    botId: body.botId,
    limit: body.limit || 50,
  })
);

// --- Group Messaging, Membership, Invitations & Moderation ---
exports.createGroup = createActorEndpoint(({ firestore, rtdb, actor, body }) =>
  botMembership.createGroup({ firestore, rtdb, actor, payload: body })
);

exports.listMyGroups = createActorEndpoint(({ firestore, actor }) =>
  botMembership.listMyGroups({ firestore, actor })
);

exports.getGroupDetails = createActorEndpoint(({ firestore, actor, body }) =>
  botMembership.getGroupDetails({ firestore, actor, groupId: body.groupId })
);

exports.updateGroup = createActorEndpoint(({ firestore, rtdb, actor, body }) =>
  botMembership.updateGroup({
    firestore,
    rtdb,
    actor,
    groupId: body.groupId,
    updates: body.updates || body,
  })
);

exports.updateGroupPermissions = createActorEndpoint(({ firestore, actor, body }) =>
  botMembership.updateGroupPermissions({
    firestore,
    actor,
    groupId: body.groupId,
    settings: body.settings || body,
  })
);

exports.addGroupMembers = createActorEndpoint(({ firestore, rtdb, actor, body }) =>
  botMembership.addGroupMembers({
    firestore,
    rtdb,
    actor,
    groupId: body.groupId,
    memberUids: body.memberUids || [],
  })
);

exports.removeGroupMember = createActorEndpoint(({ firestore, rtdb, actor, body }) =>
  botMembership.removeGroupMember({
    firestore,
    rtdb,
    actor,
    groupId: body.groupId,
    targetUid: body.targetUid,
  })
);

exports.promoteGroupAdmin = createActorEndpoint(({ firestore, rtdb, actor, body }) =>
  botMembership.promoteGroupAdmin({
    firestore,
    rtdb,
    actor,
    groupId: body.groupId,
    targetUid: body.targetUid,
  })
);

exports.demoteGroupAdmin = createActorEndpoint(({ firestore, rtdb, actor, body }) =>
  botMembership.demoteGroupAdmin({
    firestore,
    rtdb,
    actor,
    groupId: body.groupId,
    targetUid: body.targetUid,
  })
);

exports.transferGroupOwnership = createActorEndpoint(({ firestore, rtdb, actor, body }) =>
  botMembership.transferGroupOwnership({
    firestore,
    rtdb,
    actor,
    groupId: body.groupId,
    newOwnerUid: body.newOwnerUid,
  })
);

exports.leaveGroup = createActorEndpoint(({ firestore, rtdb, actor, body }) =>
  botMembership.leaveGroup({ firestore, rtdb, actor, groupId: body.groupId })
);

exports.deleteGroup = createActorEndpoint(({ firestore, actor, body }) =>
  botMembership.deleteGroup({ firestore, actor, groupId: body.groupId })
);

exports.createGroupInvitation = createActorEndpoint(({ firestore, actor, body }) =>
  botMembership.createGroupInvitation({
    firestore,
    actor,
    groupId: body.groupId,
    maxUses: body.maxUses,
    expiresInMs: body.expiresInMs,
    approvalRequired: body.approvalRequired ?? null,
  })
);

exports.revokeGroupInvitation = createActorEndpoint(({ firestore, actor, body }) =>
  botMembership.revokeGroupInvitation({
    firestore,
    actor,
    groupId: body.groupId,
    inviteId: body.inviteId,
  })
);

exports.previewGroupInvitation = createActorEndpoint(({ firestore, body }) =>
  botMembership.previewGroupInvitation({ firestore, token: body.token })
);

exports.joinGroup = createActorEndpoint(({ firestore, rtdb, actor, body }) =>
  botMembership.joinGroup({ firestore, rtdb, actor, token: body.token })
);

exports.requestGroupJoin = createActorEndpoint(({ firestore, rtdb, actor, body }) =>
  botMembership.requestGroupJoin({
    firestore,
    rtdb,
    actor,
    groupId: body.groupId,
    note: body.note || "",
  })
);

exports.listGroupJoinRequests = createActorEndpoint(({ firestore, actor, body }) =>
  botMembership.listGroupJoinRequests({ firestore, actor, groupId: body.groupId })
);

exports.approveGroupJoin = createActorEndpoint(({ firestore, rtdb, actor, body }) =>
  botMembership.approveGroupJoin({
    firestore,
    rtdb,
    actor,
    groupId: body.groupId,
    targetUid: body.targetUid,
  })
);

exports.rejectGroupJoin = createActorEndpoint(({ firestore, actor, body }) =>
  botMembership.rejectGroupJoin({
    firestore,
    actor,
    groupId: body.groupId,
    targetUid: body.targetUid,
  })
);

exports.sendGroupMessage = createActorEndpoint(({ firestore, rtdb, actor, body }) =>
  botMembership.sendGroupMessage({
    firestore,
    rtdb,
    actor,
    groupId: body.groupId,
    payload: body,
  })
);

exports.listGroupMessages = createActorEndpoint(({ firestore, actor, body }) =>
  botMembership.listGroupMessages({
    firestore,
    actor,
    groupId: body.groupId,
    beforeTimestamp: body.beforeTimestamp || null,
    limit: body.limit || 40,
  })
);

exports.editGroupMessage = createActorEndpoint(({ firestore, rtdb, actor, body }) =>
  botMembership.editGroupMessage({
    firestore,
    rtdb,
    actor,
    groupId: body.groupId,
    messageId: body.messageId,
    newContent: body.newContent,
  })
);

exports.deleteGroupMessage = createActorEndpoint(({ firestore, rtdb, actor, body }) =>
  botMembership.deleteGroupMessage({
    firestore,
    rtdb,
    actor,
    groupId: body.groupId,
    messageId: body.messageId,
    deleteForEveryone: body.deleteForEveryone !== false,
  })
);

exports.pinGroupMessage = createActorEndpoint(({ firestore, actor, body }) =>
  botMembership.pinGroupMessage({
    firestore,
    actor,
    groupId: body.groupId,
    messageId: body.messageId,
  })
);

exports.unpinGroupMessage = createActorEndpoint(({ firestore, actor, body }) =>
  botMembership.unpinGroupMessage({
    firestore,
    actor,
    groupId: body.groupId,
    messageId: body.messageId,
  })
);

exports.addGroupReaction = createActorEndpoint(({ firestore, rtdb, actor, body }) =>
  botMembership.addGroupReaction({
    firestore,
    rtdb,
    actor,
    groupId: body.groupId,
    messageId: body.messageId,
    emoji: body.emoji,
  })
);

exports.removeGroupReaction = createActorEndpoint(({ firestore, rtdb, actor, body }) =>
  botMembership.removeGroupReaction({
    firestore,
    rtdb,
    actor,
    groupId: body.groupId,
    messageId: body.messageId,
  })
);

exports.acknowledgeAnnouncement = createActorEndpoint(({ firestore, actor, body }) =>
  botMembership.acknowledgeAnnouncement({
    firestore,
    actor,
    groupId: body.groupId,
    messageId: body.messageId,
  })
);

exports.updateGroupNotificationPreference = createActorEndpoint(({ firestore, actor, body }) =>
  botMembership.updateGroupNotificationPreference({
    firestore,
    actor,
    groupId: body.groupId,
    preference: body.preference,
  })
);

exports.reportGroupContent = createActorEndpoint(({ firestore, rtdb, actor, body }) =>
  botMembership.reportGroupContent({
    firestore,
    rtdb,
    actor,
    groupId: body.groupId,
    messageId: body.messageId || "",
    reason: body.reason || "SPAM",
    details: body.details || "",
  })
);

// =========================================================================
// GROUP VOICE, VIDEO & SCREEN SHARING CALLS (LIVEKIT SFU + SERVER AUTH)
// =========================================================================

exports.createGroupCall = createActorEndpoint(({ firestore, rtdb, actor, body, requestId }) =>
  groupCallService.createGroupCall({
    firestore,
    rtdb,
    actor,
    groupId: body.groupId,
    callType: body.callType || "AUDIO",
    inviteMemberUids: Array.isArray(body.inviteMemberUids) ? body.inviteMemberUids : [],
    idempotencyKey: body.idempotencyKey || requestId || "",
  })
);

exports.inviteGroupCallParticipant = createActorEndpoint(({ firestore, rtdb, actor, body }) =>
  groupCallService.inviteGroupCallParticipant({
    firestore,
    rtdb,
    actor,
    callId: body.callId,
    targetUid: body.targetUid,
  })
);

exports.joinGroupCall = createActorEndpoint(({ firestore, rtdb, actor, body }) =>
  groupCallService.joinGroupCall({
    firestore,
    rtdb,
    actor,
    callId: body.callId,
    ttlSeconds: body.ttlSeconds,
  })
);

exports.issueLiveKitToken = createActorEndpoint(({ firestore, rtdb, actor, body }) =>
  groupCallService.issueLiveKitToken({
    firestore,
    rtdb,
    actor,
    callId: body.callId,
    ttlSeconds: body.ttlSeconds,
    expectedTokenVersion: body.expectedTokenVersion,
  })
);

exports.leaveGroupCall = createActorEndpoint(({ firestore, rtdb, actor, body }) =>
  groupCallService.leaveGroupCall({
    firestore,
    rtdb,
    actor,
    callId: body.callId,
    decline: Boolean(body.decline),
  })
);

exports.endGroupCall = createActorEndpoint(({ firestore, rtdb, actor, body }) =>
  groupCallService.endGroupCall({
    firestore,
    rtdb,
    actor,
    callId: body.callId,
  })
);

exports.removeCallParticipant = createActorEndpoint(({ firestore, rtdb, actor, body }) =>
  groupCallService.removeCallParticipant({
    firestore,
    rtdb,
    actor,
    callId: body.callId,
    targetUid: body.targetUid,
  })
);

exports.updateCallPermissions = createActorEndpoint(({ firestore, rtdb, actor, body }) =>
  groupCallService.updateCallPermissions({
    firestore,
    rtdb,
    actor,
    callId: body.callId,
    body,
  })
);

exports.getGroupCallState = createActorEndpoint(({ firestore, rtdb, actor, body }) =>
  groupCallService.getGroupCallState({
    firestore,
    rtdb,
    actor,
    callId: body.callId,
  })
);

exports.listGroupCallHistory = createActorEndpoint(({ firestore, actor, body }) =>
  groupCallService.listGroupCallHistory({
    firestore,
    actor,
    groupId: body.groupId || "",
    limit: body.limit,
  })
);

exports.handleLiveKitWebhook = onRequest(async (req, res) => {
  setSecurityHeaders(res);
  if (req.method === "OPTIONS") {
    res.status(204).send("");
    return;
  }
  if (req.method !== "POST") {
    res.status(405).json({ error: "Method not allowed. Use POST." });
    return;
  }
  try {
    const rawBody = req.rawBody
      ? req.rawBody.toString("utf8")
      : (typeof req.body === "string" ? req.body : JSON.stringify(req.body || {}));
    const authHeader = req.get("Authorization") || req.get("authorization") || req.get("Authorize") || "";
    const out = await groupCallService.handleLiveKitWebhook({
      firestore: admin.firestore(),
      rtdb: admin.database(),
      rawBody,
      authHeader,
    });
    res.status(200).json(out);
  } catch (err) {
    handleError(res, err);
  }
});
