"use strict";

const crypto = require("node:crypto");
const {
  SCHEMA_VERSION,
  TIERS,
  TIER_RANK,
  SUBSCRIPTION_STATES,
  ENTITLED_STATES,
  ADMIN_ROLES,
  BUSINESS_ROLES,
  AD_PLACEMENTS,
  BLOCKED_AD_SURFACES,
  DEFAULT_CATALOG_PLANS,
  DEFAULT_AD_CONFIGURATION,
} = require("./constants");
const { recomputeAndPersistUserEntitlements } = require("./entitlementEngine");

function sha256(val) {
  return crypto.createHash("sha256").update(String(val || "")).digest("hex");
}

function makeError(message, statusCode = 400, code = "BAD_REQUEST") {
  const err = new Error(message);
  err.statusCode = statusCode;
  err.code = code;
  return err;
}

async function assertBusinessFeatureEnabled(rtdb, isAdminOverride = false) {
  if (isAdminOverride || !rtdb || typeof rtdb.ref !== "function") return;
  const [disabledSnap, bizEnabledSnap] = await Promise.all([
    rtdb.ref("system/config/maintenanceMode").once("value"),
    rtdb.ref("system/config/businessFeaturesEnabled").once("value"),
  ]);
  if (disabledSnap.val() === true) {
    throw makeError("ZeroTrace is currently disabled by the administrator.", 503, "APP_DISABLED");
  }
  if (bizEnabledSnap.val() === false) {
    throw makeError("Business accounts & directory are currently disabled by the administrator.", 503, "FEATURE_DISABLED");
  }
}

function dayKeyFromMs(ms) {
  return new Date(ms).toISOString().slice(0, 10);
}

function monthKeyFromMs(ms) {
  return new Date(ms).toISOString().slice(0, 7);
}

async function checkRateLimit(firestore, key, maxRequests, windowMs, now = Date.now()) {
  const docRef = firestore.doc(`rateLimits/${sha256(key)}`);
  await firestore.runTransaction(async (tx) => {
    const snap = await tx.get(docRef);
    const data = snap.exists ? snap.data() : null;
    if (!data || Number(data.windowStart || 0) + windowMs <= now) {
      tx.set(docRef, {
        windowStart: now,
        count: 1,
        updatedAt: now,
      });
      return;
    }
    const nextCount = Number(data.count || 0) + 1;
    if (nextCount > maxRequests) {
      throw makeError("Too many requests. Please slow down and try again shortly.", 429, "RATE_LIMITED");
    }
    tx.update(docRef, {
      count: nextCount,
      updatedAt: now,
    });
  });
}

function assertRole(actor, allowedRoles) {
  if (!actor || !actor.uid) {
    throw makeError("Authentication required.", 401, "UNAUTHENTICATED");
  }
  const role = actor.role || (actor.super_admin ? ADMIN_ROLES.SUPER_ADMIN : "");
  if (!allowedRoles.includes(role)) {
    throw makeError("Forbidden: insufficient administrative permissions.", 403, "FORBIDDEN");
  }
  if (process.env.REQUIRE_ADMIN_MFA === "true" && !actor.mfaVerified) {
    throw makeError("Multi-factor authentication (MFA) is required for this admin operation.", 403, "MFA_REQUIRED");
  }
}

async function writeAuditLog(firestore, { actorUid, actorRole = "", action, targetType, targetId, details = {}, now = Date.now() }) {
  const logId = `audit_${now}_${crypto.randomBytes(6).toString("hex")}`;
  const entry = {
    logId,
    actorUid,
    actorRole,
    action,
    targetType,
    targetId,
    details,
    createdAt: now,
    schemaVersion: SCHEMA_VERSION,
  };
  await Promise.all([
    firestore.doc(`admin/auditLogs/entries/${logId}`).set(entry),
    firestore.doc("admin/auditLogs").set(
      {
        lastLogId: logId,
        lastAction: action,
        updatedAt: now,
        schemaVersion: SCHEMA_VERSION,
      },
      { merge: true }
    ),
  ]);
  return entry;
}

async function ensureCatalogInitialized(firestore, now = Date.now()) {
  const snap = await firestore.collection("subscriptionCatalog").get();
  if (!snap.empty) {
    return snap.docs.map((d) => d.data()).sort((a, b) => (a.sortOrder ?? 99) - (b.sortOrder ?? 99));
  }
  const batch = firestore.batch();
  for (const plan of DEFAULT_CATALOG_PLANS) {
    batch.set(firestore.doc(`subscriptionCatalog/${plan.planId}`), {
      ...plan,
      updatedAt: now,
    });
  }
  await batch.commit();
  return DEFAULT_CATALOG_PLANS.map((p) => ({ ...p, updatedAt: now }));
}

async function ensureAdConfiguration(firestore, now = Date.now()) {
  const ref = firestore.doc("adConfiguration/global");
  const snap = await ref.get();
  if (snap.exists) {
    return snap.data();
  }
  const initial = {
    ...DEFAULT_AD_CONFIGURATION,
    updatedAt: now,
    updatedBy: "system_seed",
  };
  await ref.set(initial);
  return initial;
}

async function getSubscriptionCatalog({ firestore, now = Date.now() }) {
  const plans = await ensureCatalogInitialized(firestore, now);
  const adConfig = await ensureAdConfiguration(firestore, now);
  return {
    plans,
    adConfiguration: adConfig,
    schemaVersion: SCHEMA_VERSION,
  };
}

function estimateGrossInrForPurchase(catalogPlans, productId, billingCycle) {
  const match = (catalogPlans || []).find((p) => p.productId === productId);
  if (!match) return 0;
  return billingCycle === "YEARLY"
    ? Number(match.suggestedYearlyInr || 0)
    : Number(match.suggestedMonthlyInr || 0);
}

async function recordRevenueDelta(firestore, {
  now,
  grossInrDelta = 0,
  refundInrDelta = 0,
  adRevenueInrDelta = 0,
  isNewPaidEvent = false,
  isRefundEvent = false,
}) {
  const dayKey = dayKeyFromMs(now);
  const monthKey = monthKeyFromMs(now);
  const dayRef = firestore.doc(`admin/revenueDaily/days/${dayKey}`);
  const monthRef = firestore.doc(`admin/revenueMonthly/months/${monthKey}`);
  const summaryDailyRef = firestore.doc("admin/revenueDaily");
  const summaryMonthlyRef = firestore.doc("admin/revenueMonthly");

  await firestore.runTransaction(async (tx) => {
    const [daySnap, monthSnap] = await Promise.all([tx.get(dayRef), tx.get(monthRef)]);
    const curDay = daySnap.exists ? daySnap.data() : {};
    const curMonth = monthSnap.exists ? monthSnap.data() : {};

    const nextDay = {
      dayKey,
      estimatedGrossInr: Number(curDay.estimatedGrossInr || 0) + grossInrDelta,
      refundsInr: Number(curDay.refundsInr || 0) + refundInrDelta,
      estimatedNetInr: Number(curDay.estimatedGrossInr || 0) + grossInrDelta - (Number(curDay.refundsInr || 0) + refundInrDelta),
      adRevenueInr: Number(curDay.adRevenueInr || 0) + adRevenueInrDelta,
      paidTransactions: Number(curDay.paidTransactions || 0) + (isNewPaidEvent ? 1 : 0),
      refundCount: Number(curDay.refundCount || 0) + (isRefundEvent ? 1 : 0),
      settlementStatus: "ESTIMATED_PLAY_GROSS",
      payoutConfirmedInr: Number(curDay.payoutConfirmedInr || 0),
      updatedAt: now,
      schemaVersion: SCHEMA_VERSION,
    };

    const nextMonth = {
      monthKey,
      estimatedGrossInr: Number(curMonth.estimatedGrossInr || 0) + grossInrDelta,
      refundsInr: Number(curMonth.refundsInr || 0) + refundInrDelta,
      estimatedNetInr: Number(curMonth.estimatedGrossInr || 0) + grossInrDelta - (Number(curMonth.refundsInr || 0) + refundInrDelta),
      adRevenueInr: Number(curMonth.adRevenueInr || 0) + adRevenueInrDelta,
      paidTransactions: Number(curMonth.paidTransactions || 0) + (isNewPaidEvent ? 1 : 0),
      refundCount: Number(curMonth.refundCount || 0) + (isRefundEvent ? 1 : 0),
      settlementStatus: "ESTIMATED_PLAY_GROSS",
      payoutConfirmedInr: Number(curMonth.payoutConfirmedInr || 0),
      updatedAt: now,
      schemaVersion: SCHEMA_VERSION,
    };

    tx.set(dayRef, nextDay, { merge: true });
    tx.set(monthRef, nextMonth, { merge: true });
    tx.set(summaryDailyRef, { latestDayKey: dayKey, ...nextDay }, { merge: true });
    tx.set(summaryMonthlyRef, { latestMonthKey: monthKey, ...nextMonth }, { merge: true });
  });
}

async function syncOwnedBusinessSubscriptionState({ firestore, rtdb, ownerUid, tier, status, expiresAt, now }) {
  const bizSnap = await firestore.collection("businesses").where("ownerUid", "==", ownerUid).get();
  if (bizSnap.empty) return;
  for (const bizDoc of bizSnap.docs) {
    const biz = bizDoc.data();
    const nextStatus = ENTITLED_STATES.has(status) && (tier === TIERS.BUSINESS || tier === TIERS.ENTERPRISE)
      ? status
      : SUBSCRIPTION_STATES.EXPIRED;
    await bizDoc.ref.update({
      status: nextStatus,
      expiresAt: expiresAt || 0,
      updatedAt: now,
    });
    const memberUids = Array.isArray(biz.memberUids) ? biz.memberUids : [];
    for (const memberUid of memberUids) {
      if (memberUid !== ownerUid) {
        await recomputeAndPersistUserEntitlements({
          firestore,
          rtdb,
          uid: memberUid,
          now,
          triggerReason: "BUSINESS_SUBSCRIPTION_SYNC",
        });
      }
    }
  }
}

async function persistVerifiedPurchase({
  firestore,
  rtdb,
  playApi,
  uid,
  purchaseToken,
  verified,
  eventSource,
  eventType,
  dedupeEventId = null,
  now = Date.now(),
}) {
  const tokenHash = sha256(purchaseToken);
  const purchaseRef = firestore.doc(`playPurchases/${tokenHash}`);
  const userSubRef = firestore.doc(`users/${uid}/monetization/subscription`);

  let shouldAcknowledge = !verified.acknowledged && ENTITLED_STATES.has(verified.status);
  if (shouldAcknowledge && playApi?.acknowledgeSubscription) {
    await playApi.acknowledgeSubscription({
      productId: verified.productId,
      purchaseToken,
      developerPayload: `uid:${uid}`,
    });
    verified.acknowledged = true;
  }

  const catalogPlans = await ensureCatalogInitialized(firestore, now);
  const estimatedGrossInr = verified.isTestPurchase
    ? 0
    : estimateGrossInrForPurchase(catalogPlans, verified.productId, verified.billingCycle);

  const eventId = dedupeEventId || sha256(`${tokenHash}:${verified.latestOrderId || verified.rawState}:${verified.expiryTimeMillis}`);
  const eventRef = firestore.doc(`subscriptionEvents/${eventId}`);

  const { isNewPaidEvent, isRefundEvent } = await firestore.runTransaction(async (tx) => {
    const [existingPurchaseSnap, existingEventSnap] = await Promise.all([
      tx.get(purchaseRef),
      tx.get(eventRef),
    ]);

    if (existingPurchaseSnap.exists) {
      const existingOwner = existingPurchaseSnap.data()?.uid;
      if (existingOwner && existingOwner !== uid) {
        throw makeError("Purchase token is already registered to another account.", 403, "TOKEN_ALREADY_BOUND");
      }
    }

    const purchaseRecord = {
      tokenHash,
      uid,
      productId: verified.productId,
      tier: verified.tier,
      basePlanId: verified.basePlanId,
      billingCycle: verified.billingCycle,
      offerId: verified.offerId || "",
      rawState: verified.rawState,
      status: verified.status,
      startTimeMillis: verified.startTimeMillis,
      expiryTimeMillis: verified.expiryTimeMillis,
      autoRenewEnabled: verified.autoRenewEnabled,
      acknowledged: verified.acknowledged,
      isTestPurchase: verified.isTestPurchase,
      latestOrderId: verified.latestOrderId || "",
      regionCode: verified.regionCode || "",
      cancelReason: verified.cancelReason || "",
      estimatedGrossInr,
      updatedAt: now,
      schemaVersion: SCHEMA_VERSION,
    };

    const userSubscriptionRecord = {
      uid,
      tier: ENTITLED_STATES.has(verified.status) ? verified.tier : TIERS.FREE,
      subscribedTier: verified.tier,
      status: verified.status,
      source: "PLAY_BILLING",
      productId: verified.productId,
      basePlanId: verified.basePlanId,
      billingCycle: verified.billingCycle,
      autoRenewEnabled: verified.autoRenewEnabled,
      expiresAt: verified.expiryTimeMillis,
      latestOrderId: verified.latestOrderId || "",
      tokenHash,
      isTestPurchase: verified.isTestPurchase,
      updatedAt: now,
      schemaVersion: SCHEMA_VERSION,
    };

    tx.set(purchaseRef, purchaseRecord, { merge: true });
    tx.set(userSubRef, userSubscriptionRecord, { merge: false });

    const newPaid = !existingEventSnap.exists &&
      !verified.isTestPurchase &&
      (eventType === "PURCHASE_VERIFIED" || eventType === "SUBSCRIPTION_RENEWED" || eventType === "SUBSCRIPTION_RECOVERED");
    const newRefund = !existingEventSnap.exists &&
      !verified.isTestPurchase &&
      (eventType === "SUBSCRIPTION_REVOKED" || verified.status === SUBSCRIPTION_STATES.REVOKED);

    if (!existingEventSnap.exists) {
      tx.set(eventRef, {
        eventId,
        uid,
        tokenHash,
        productId: verified.productId,
        tier: verified.tier,
        billingCycle: verified.billingCycle,
        source: eventSource,
        eventType,
        status: verified.status,
        latestOrderId: verified.latestOrderId || "",
        isTestPurchase: verified.isTestPurchase,
        estimatedGrossInr: newPaid ? estimatedGrossInr : 0,
        refundInr: newRefund ? estimatedGrossInr : 0,
        createdAt: now,
        schemaVersion: SCHEMA_VERSION,
      });
    }

    return { isNewPaidEvent: newPaid, isRefundEvent: newRefund };
  });

  if (isNewPaidEvent || isRefundEvent) {
    await recordRevenueDelta(firestore, {
      now,
      grossInrDelta: isNewPaidEvent ? estimatedGrossInr : 0,
      refundInrDelta: isRefundEvent ? estimatedGrossInr : 0,
      isNewPaidEvent,
      isRefundEvent,
    });
  }

  const entitlements = await recomputeAndPersistUserEntitlements({
    firestore,
    rtdb,
    uid,
    now,
    triggerReason: eventType,
  });

  await syncOwnedBusinessSubscriptionState({
    firestore,
    rtdb,
    ownerUid: uid,
    tier: entitlements.tier,
    status: entitlements.status,
    expiresAt: entitlements.expiresAt,
    now,
  });

  return { entitlements, tokenHash, acknowledged: verified.acknowledged };
}

async function verifyPlayPurchase({
  firestore,
  rtdb = null,
  playApi,
  uid,
  purchaseToken,
  productId = "",
  basePlanId = "",
  now = Date.now(),
}) {
  if (!uid) throw makeError("Authentication required.", 401, "UNAUTHENTICATED");
  await checkRateLimit(firestore, `verify:${uid}`, 20, 60_000, now);

  const verified = await playApi.verifySubscriptionV2({
    purchaseToken,
    expectedUid: uid,
    now,
  });

  if (productId && verified.productId !== productId) {
    throw makeError("Product ID mismatch during backend verification.", 400, "PRODUCT_MISMATCH");
  }
  if (basePlanId && verified.basePlanId && verified.basePlanId !== basePlanId.toLowerCase()) {
    // Allow base plan transitions while logging Play's authoritative basePlanId
    verified.requestedBasePlanId = basePlanId;
  }

  const { entitlements, acknowledged } = await persistVerifiedPurchase({
    firestore,
    rtdb,
    playApi,
    uid,
    purchaseToken,
    verified,
    eventSource: "PLAY_VERIFY",
    eventType: verified.status === SUBSCRIPTION_STATES.PENDING ? "SUBSCRIPTION_PENDING" : "PURCHASE_VERIFIED",
    now,
  });

  return {
    verified: true,
    acknowledged,
    status: verified.status,
    tier: entitlements.tier,
    entitlements,
  };
}

function mapRtdnNotificationType(notificationType) {
  switch (Number(notificationType)) {
    case 1: return "SUBSCRIPTION_RECOVERED";
    case 2: return "SUBSCRIPTION_RENEWED";
    case 3: return "SUBSCRIPTION_CANCELED";
    case 4: return "SUBSCRIPTION_PURCHASED";
    case 5: return "SUBSCRIPTION_ON_HOLD";
    case 6: return "SUBSCRIPTION_IN_GRACE_PERIOD";
    case 7: return "SUBSCRIPTION_RESTARTED";
    case 10: return "SUBSCRIPTION_PAUSED";
    case 12: return "SUBSCRIPTION_REVOKED";
    case 13: return "SUBSCRIPTION_EXPIRED";
    case 20: return "SUBSCRIPTION_PENDING_PURCHASE_CANCELED";
    default: return `SUBSCRIPTION_RTDN_${notificationType}`;
  }
}

async function processPlayRTDN({
  firestore,
  rtdb = null,
  playApi,
  pubsubPayload,
  messageId = "",
  now = Date.now(),
}) {
  if (!pubsubPayload || typeof pubsubPayload !== "object") {
    return { processed: false, reason: "EMPTY_PAYLOAD" };
  }
  if (pubsubPayload.testNotification) {
    return { processed: true, testNotification: true };
  }

  const subNotif = pubsubPayload.subscriptionNotification;
  const voidNotif = pubsubPayload.voidedPurchaseNotification;
  const purchaseToken = subNotif?.purchaseToken || voidNotif?.purchaseToken;
  if (!purchaseToken) {
    return { processed: false, reason: "NO_PURCHASE_TOKEN" };
  }

  const tokenHash = sha256(purchaseToken);
  const purchaseSnap = await firestore.doc(`playPurchases/${tokenHash}`).get();
  let uid = purchaseSnap.exists ? purchaseSnap.data()?.uid : null;

  // Verify directly with Google Play Developer API — never trust RTDN payload alone
  const verified = await playApi.verifySubscriptionV2({
    purchaseToken,
    expectedUid: uid || null,
    now,
  });

  if (!uid && verified.obfuscatedExternalAccountId) {
    uid = verified.obfuscatedExternalAccountId;
  }
  if (!uid) {
    await firestore.doc(`subscriptionEvents/unmatched_${sha256(tokenHash + "_" + now)}`).set({
      tokenHash,
      source: "PLAY_RTDN",
      eventType: "UNMATCHED_RTDN_TOKEN",
      rawState: verified.rawState,
      createdAt: now,
      schemaVersion: SCHEMA_VERSION,
    });
    return { processed: false, reason: "UNKNOWN_UID" };
  }

  if (voidNotif || Number(subNotif?.notificationType) === 12) {
    verified.status = SUBSCRIPTION_STATES.REVOKED;
  }

  const eventType = voidNotif
    ? "SUBSCRIPTION_REVOKED"
    : mapRtdnNotificationType(subNotif?.notificationType);

  const dedupeEventId = messageId
    ? `rtdn_${sha256(messageId)}`
    : `rtdn_${sha256(`${tokenHash}:${eventType}:${pubsubPayload.eventTimeMillis || now}`)}`;

  const { entitlements } = await persistVerifiedPurchase({
    firestore,
    rtdb,
    playApi,
    uid,
    purchaseToken,
    verified,
    eventSource: "PLAY_RTDN",
    eventType,
    dedupeEventId,
    now,
  });

  return {
    processed: true,
    uid,
    eventType,
    tier: entitlements.tier,
    status: entitlements.status,
  };
}

async function refreshEntitlements({ firestore, rtdb = null, uid, now = Date.now() }) {
  if (!uid) throw makeError("Authentication required.", 401, "UNAUTHENTICATED");
  const entitlements = await recomputeAndPersistUserEntitlements({
    firestore,
    rtdb,
    uid,
    now,
    triggerReason: "CLIENT_REFRESH",
  });
  return { entitlements };
}

async function restorePurchases({
  firestore,
  rtdb = null,
  playApi,
  uid,
  purchases = [],
  now = Date.now(),
}) {
  if (!uid) throw makeError("Authentication required.", 401, "UNAUTHENTICATED");
  await checkRateLimit(firestore, `restore:${uid}`, 10, 60_000, now);

  if (!Array.isArray(purchases) || purchases.length === 0) {
    const entitlements = await recomputeAndPersistUserEntitlements({
      firestore,
      rtdb,
      uid,
      now,
      triggerReason: "RESTORE_NO_PLAY_TOKENS",
    });
    return { restoredCount: 0, entitlements };
  }

  let restoredCount = 0;
  for (const item of purchases.slice(0, 10)) {
    const token = item?.purchaseToken;
    if (!token) continue;
    const verified = await playApi.verifySubscriptionV2({
      purchaseToken: token,
      expectedUid: uid,
      now,
    });
    await persistVerifiedPurchase({
      firestore,
      rtdb,
      playApi,
      uid,
      purchaseToken: token,
      verified,
      eventSource: "PLAY_RESTORE",
      eventType: "PURCHASE_RESTORED",
      dedupeEventId: sha256(`restore:${sha256(token)}:${verified.latestOrderId || verified.expiryTimeMillis}`),
      now,
    });
    restoredCount++;
  }

  const entSnap = await firestore.doc(`users/${uid}/monetization/entitlements`).get();
  return {
    restoredCount,
    entitlements: entSnap.exists ? entSnap.data() : null,
  };
}

async function resolveRtdbPublicIdentity(rtdb, uid) {
  if (!rtdb || typeof rtdb.ref !== "function" || !uid) {
    return { displayName: "", publicHandle: "" };
  }
  try {
    const snap = await rtdb.ref(`users/${uid}`).once("value");
    if (!snap.exists()) return { displayName: "", publicHandle: "" };
    const val = snap.val() || {};
    const rawName = typeof val.name === "string" ? val.name.trim() : "";
    const displayName = rawName && rawName !== uid ? rawName : "";
    const rawUsername = typeof val.username === "string" ? val.username.trim().replace(/^@+/, "") : "";
    const rawEmail = typeof val.email === "string" ? val.email.trim() : "";
    const rawPhone = typeof val.phoneNumber === "string" ? val.phoneNumber.trim() : "";
    const publicHandle = rawUsername ? `@${rawUsername}` : (rawEmail || rawPhone || "");
    return { displayName, publicHandle };
  } catch (_e) {
    return { displayName: "", publicHandle: "" };
  }
}

async function getSubscriptionStatus({ firestore, rtdb = null, uid, now = Date.now() }) {
  if (!uid) throw makeError("Authentication required.", 401, "UNAUTHENTICATED");
  const [subSnap, entSnap, adPrefsSnap, adConfig] = await Promise.all([
    firestore.doc(`users/${uid}/monetization/subscription`).get(),
    firestore.doc(`users/${uid}/monetization/entitlements`).get(),
    firestore.doc(`users/${uid}/monetization/adPreferences`).get(),
    ensureAdConfiguration(firestore, now),
  ]);

  const entitlements = entSnap.exists
    ? entSnap.data()
    : await recomputeAndPersistUserEntitlements({ firestore, rtdb, uid, now, triggerReason: "INITIAL_STATUS" });

  let business = null;
  if (entitlements.businessId) {
    const bizSnap = await firestore.doc(`businesses/${entitlements.businessId}`).get();
    if (bizSnap.exists) {
      const membersSnap = await firestore.collection(`businesses/${entitlements.businessId}/members`).get();
      const rawMembers = membersSnap.docs.map((d) => d.data());
      const enrichedMembers = await Promise.all(
        rawMembers.map(async (m) => {
          if (m.displayName && m.displayName !== m.uid) {
            return m;
          }
          const pub = await resolveRtdbPublicIdentity(rtdb, m.uid);
          return {
            ...m,
            displayName: pub.displayName || m.displayName || "",
            publicHandle: pub.publicHandle || m.publicHandle || "",
          };
        })
      );
      business = {
        ...bizSnap.data(),
        members: enrichedMembers,
      };
    }
  }

  return {
    subscription: subSnap.exists ? subSnap.data() : { uid, tier: TIERS.FREE, status: SUBSCRIPTION_STATES.FREE, source: "NONE" },
    entitlements,
    adConfiguration: adConfig,
    adPreferences: adPrefsSnap.exists ? adPrefsSnap.data() : null,
    business,
  };
}

async function createBusinessAccount({
  firestore,
  rtdb = null,
  uid,
  name,
  category = "General",
  description = "",
  supportEmail = "",
  isPublic = true,
  seatLimitOverride = null,
  isAdminOverride = false,
  now = Date.now(),
}) {
  if (!uid) throw makeError("Authentication required.", 401, "UNAUTHENTICATED");
  await assertBusinessFeatureEnabled(rtdb, isAdminOverride);
  const cleanName = String(name || "").trim();
  if (cleanName.length < 2 || cleanName.length > 80) {
    throw makeError("Business name must be between 2 and 80 characters.", 400, "INVALID_BUSINESS_NAME");
  }

  const entitlements = await recomputeAndPersistUserEntitlements({ firestore, rtdb, uid, now, triggerReason: "CREATE_BUSINESS_CHECK" });
  if (!isAdminOverride && (TIER_RANK[entitlements.tier] ?? 0) < TIER_RANK.BUSINESS) {
    throw makeError("An active ZeroTrace Business subscription is required to create a Business account.", 403, "BUSINESS_PLAN_REQUIRED");
  }

  const existingOwned = await firestore.collection("businesses").where("ownerUid", "==", uid).limit(1).get();
  if (!existingOwned.empty) {
    return { business: existingOwned.docs[0].data(), alreadyExists: true };
  }

  const businessId = `biz_${crypto.randomBytes(8).toString("hex")}`;
  const seatLimit = Math.max(1, Math.min(100, Number(seatLimitOverride || 10)));
  const business = {
    businessId,
    ownerUid: uid,
    memberUids: [uid],
    name: cleanName,
    category: String(category || "General").slice(0, 50),
    description: String(description || "").slice(0, 400),
    supportEmail: String(supportEmail || "").slice(0, 120),
    isPublic: Boolean(isPublic),
    tier: entitlements.tier === TIERS.ENTERPRISE ? TIERS.ENTERPRISE : TIERS.BUSINESS,
    status: entitlements.status || SUBSCRIPTION_STATES.ACTIVE,
    expiresAt: Number(entitlements.expiresAt || 0),
    seatLimit,
    autoReplyEnabled: false,
    autoReplyMessage: "Thanks for contacting us on ZeroTrace. A team member will respond shortly.",
    metrics: {
      customerCount: 0,
      inboundConversations: 0,
      autoRepliesSent: 0,
    },
    createdAt: now,
    updatedAt: now,
    schemaVersion: SCHEMA_VERSION,
  };

  const ownerPub = await resolveRtdbPublicIdentity(rtdb, uid);
  const ownerMember = {
    uid,
    businessId,
    role: BUSINESS_ROLES.OWNER,
    status: "ACTIVE",
    permissions: ["MANAGE_BILLING", "MANAGE_STAFF", "MANAGE_PROFILE", "TEAM_INBOX", "VIEW_ANALYTICS"],
    displayName: ownerPub.displayName,
    publicHandle: ownerPub.publicHandle,
    joinedAt: now,
    updatedAt: now,
  };

  const batch = firestore.batch();
  batch.set(firestore.doc(`businesses/${businessId}`), business);
  batch.set(firestore.doc(`businesses/${businessId}/members/${uid}`), ownerMember);
  await batch.commit();

  await recomputeAndPersistUserEntitlements({ firestore, rtdb, uid, now, triggerReason: "BUSINESS_CREATED" });
  return { business, alreadyExists: false };
}

function permissionsForBusinessRole(role) {
  switch (role) {
    case BUSINESS_ROLES.OWNER:
      return ["MANAGE_BILLING", "MANAGE_STAFF", "MANAGE_PROFILE", "TEAM_INBOX", "VIEW_ANALYTICS"];
    case BUSINESS_ROLES.ADMIN:
      return ["MANAGE_STAFF", "MANAGE_PROFILE", "TEAM_INBOX", "VIEW_ANALYTICS"];
    case BUSINESS_ROLES.ANALYST:
      return ["VIEW_ANALYTICS"];
    case BUSINESS_ROLES.AGENT:
    default:
      return ["TEAM_INBOX"];
  }
}

async function inviteBusinessMember({
  firestore,
  rtdb = null,
  businessId,
  inviterUid,
  targetUid = "",
  targetEmail = "",
  targetUsername = "",
  role = BUSINESS_ROLES.AGENT,
  now = Date.now(),
}) {
  if (!inviterUid) throw makeError("Authentication required.", 401, "UNAUTHENTICATED");
  await assertBusinessFeatureEnabled(rtdb, false);
  if (!businessId) throw makeError("businessId is required.", 400, "MISSING_BUSINESS_ID");

  const validRoles = [BUSINESS_ROLES.ADMIN, BUSINESS_ROLES.AGENT, BUSINESS_ROLES.ANALYST];
  if (!validRoles.includes(role)) {
    throw makeError("Invalid staff role. Use ADMIN, AGENT, or ANALYST.", 400, "INVALID_ROLE");
  }
  let cleanTargetUid = String(targetUid || "").trim();
  const cleanTargetEmail = String(targetEmail || "").trim().toLowerCase();
  const cleanTargetUsername = String(targetUsername || "").trim().replace(/^@+/, "").toLowerCase();
  if (!cleanTargetUid && !cleanTargetEmail && !cleanTargetUsername) {
    throw makeError("Provide a staff email or @username.", 400, "MISSING_TARGET");
  }

  if (!cleanTargetUid && cleanTargetUsername && rtdb && typeof rtdb.ref === "function") {
    const snap = await rtdb.ref("users").orderByChild("usernameLower").equalTo(cleanTargetUsername).once("value");
    if (snap.exists()) {
      snap.forEach((child) => {
        if (!cleanTargetUid) {
          cleanTargetUid = child.key || child.child("uid").val() || "";
        }
      });
    }
    if (!cleanTargetUid) {
      throw makeError(`No ZeroTrace user found for @${cleanTargetUsername}.`, 404, "TARGET_USER_NOT_FOUND");
    }
  }

  const bizRef = firestore.doc(`businesses/${businessId}`);
  const inviterMemberRef = firestore.doc(`businesses/${businessId}/members/${inviterUid}`);

  const invite = await firestore.runTransaction(async (tx) => {
    const [bizSnap, inviterSnap, pendingSnap] = await Promise.all([
      tx.get(bizRef),
      tx.get(inviterMemberRef),
      tx.get(
        firestore
          .collection("businessInvitations")
          .where("businessId", "==", businessId)
          .where("status", "==", "PENDING")
      ),
    ]);

    if (!bizSnap.exists) throw makeError("Business account not found.", 404, "BUSINESS_NOT_FOUND");
    const biz = bizSnap.data();
    if (!ENTITLED_STATES.has(biz.status)) {
      throw makeError("Business subscription is not active.", 403, "BUSINESS_INACTIVE");
    }

    const inviterRole = inviterSnap.exists ? inviterSnap.data()?.role : null;
    if (biz.ownerUid !== inviterUid && inviterRole !== BUSINESS_ROLES.OWNER && inviterRole !== BUSINESS_ROLES.ADMIN) {
      throw makeError("Only Business Owner or Admin can invite staff.", 403, "FORBIDDEN");
    }

    const activeMembers = Array.isArray(biz.memberUids) ? biz.memberUids : [];
    if (cleanTargetUid && activeMembers.includes(cleanTargetUid)) {
      throw makeError("User is already a member of this Business.", 409, "ALREADY_MEMBER");
    }

    const activePendingCount = pendingSnap.docs.filter((d) => Number(d.data().expiresAt || 0) > now).length;
    if (activeMembers.length + activePendingCount >= Number(biz.seatLimit || 10)) {
      throw makeError(`Seat limit reached (${biz.seatLimit} seats). Remove a member or revoke a pending invite.`, 409, "SEAT_LIMIT_REACHED");
    }

    const inviteId = `binv_${crypto.randomBytes(10).toString("hex")}`;
    const docData = {
      inviteId,
      businessId,
      businessName: biz.name,
      inviterUid,
      targetUid: cleanTargetUid,
      targetUsername: cleanTargetUsername,
      targetEmailHash: cleanTargetEmail ? sha256(cleanTargetEmail) : "",
      role,
      status: "PENDING",
      createdAt: now,
      expiresAt: now + 7 * 24 * 60 * 60 * 1000,
      schemaVersion: SCHEMA_VERSION,
    };

    tx.set(firestore.doc(`businessInvitations/${inviteId}`), docData);
    return docData;
  });

  return { invitation: invite };
}

async function acceptBusinessInvitation({ firestore, rtdb = null, inviteId, uid, userEmail = "", now = Date.now() }) {
  if (!uid) throw makeError("Authentication required.", 401, "UNAUTHENTICATED");
  await assertBusinessFeatureEnabled(rtdb, false);
  if (!inviteId) throw makeError("inviteId is required.", 400, "MISSING_INVITE_ID");

  const memberPub = await resolveRtdbPublicIdentity(rtdb, uid);
  const inviteRef = firestore.doc(`businessInvitations/${inviteId}`);
  const result = await firestore.runTransaction(async (tx) => {
    const inviteSnap = await tx.get(inviteRef);
    if (!inviteSnap.exists) throw makeError("Business invitation not found.", 404, "INVITE_NOT_FOUND");
    const inv = inviteSnap.data();

    if (inv.status !== "PENDING") {
      throw makeError(`Invitation is ${inv.status}.`, 409, "INVITE_NOT_PENDING");
    }
    if (Number(inv.expiresAt || 0) <= now) {
      tx.update(inviteRef, { status: "EXPIRED", updatedAt: now });
      throw makeError("Invitation has expired.", 410, "INVITE_EXPIRED");
    }
    if (inv.targetUid && inv.targetUid !== uid) {
      throw makeError("This invitation is issued to another ZeroTrace user.", 403, "INVITE_TARGET_MISMATCH");
    }
    if (inv.targetEmailHash && userEmail && sha256(userEmail.trim().toLowerCase()) !== inv.targetEmailHash) {
      throw makeError("Signed-in email does not match this invitation.", 403, "INVITE_EMAIL_MISMATCH");
    }

    const bizRef = firestore.doc(`businesses/${inv.businessId}`);
    const bizSnap = await tx.get(bizRef);
    if (!bizSnap.exists) throw makeError("Business account no longer exists.", 404, "BUSINESS_NOT_FOUND");
    const biz = bizSnap.data();
    if (!ENTITLED_STATES.has(biz.status)) {
      throw makeError("Business subscription is inactive.", 403, "BUSINESS_INACTIVE");
    }

    const memberUids = Array.isArray(biz.memberUids) ? [...biz.memberUids] : [];
    if (!memberUids.includes(uid)) {
      if (memberUids.length >= Number(biz.seatLimit || 10)) {
        throw makeError("Business seat limit reached.", 409, "SEAT_LIMIT_REACHED");
      }
      memberUids.push(uid);
    }

    tx.update(bizRef, { memberUids, updatedAt: now });
    tx.set(firestore.doc(`businesses/${inv.businessId}/members/${uid}`), {
      uid,
      businessId: inv.businessId,
      role: inv.role || BUSINESS_ROLES.AGENT,
      status: "ACTIVE",
      permissions: permissionsForBusinessRole(inv.role),
      displayName: memberPub.displayName,
      publicHandle: memberPub.publicHandle || (userEmail || ""),
      joinedAt: now,
      updatedAt: now,
    });
    tx.update(inviteRef, {
      status: "ACCEPTED",
      acceptedByUid: uid,
      acceptedAt: now,
      updatedAt: now,
    });

    return { businessId: inv.businessId, role: inv.role };
  });

  const entitlements = await recomputeAndPersistUserEntitlements({
    firestore,
    rtdb,
    uid,
    now,
    triggerReason: "BUSINESS_INVITE_ACCEPTED",
  });
  return { ...result, entitlements };
}

async function removeBusinessMember({
  firestore,
  rtdb = null,
  businessId,
  actorUid,
  memberUid,
  isAdminOverride = false,
  now = Date.now(),
}) {
  if (!actorUid && !isAdminOverride) throw makeError("Authentication required.", 401, "UNAUTHENTICATED");
  if (!businessId || !memberUid) throw makeError("businessId and memberUid are required.", 400, "MISSING_PARAMS");

  const bizRef = firestore.doc(`businesses/${businessId}`);
  const actorMemberRef = actorUid ? firestore.doc(`businesses/${businessId}/members/${actorUid}`) : null;
  const targetMemberRef = firestore.doc(`businesses/${businessId}/members/${memberUid}`);

  await firestore.runTransaction(async (tx) => {
    const [bizSnap, targetSnap] = await Promise.all([tx.get(bizRef), tx.get(targetMemberRef)]);
    if (!bizSnap.exists) throw makeError("Business not found.", 404, "BUSINESS_NOT_FOUND");
    const biz = bizSnap.data();

    if (biz.ownerUid === memberUid) {
      throw makeError("Cannot remove the Business Owner seat.", 400, "CANNOT_REMOVE_OWNER");
    }

    if (!isAdminOverride && actorUid !== memberUid) {
      const actorSnap = await tx.get(actorMemberRef);
      const actorRole = actorSnap.exists ? actorSnap.data()?.role : null;
      if (biz.ownerUid !== actorUid && actorRole !== BUSINESS_ROLES.OWNER && actorRole !== BUSINESS_ROLES.ADMIN) {
        throw makeError("Only Business Owner or Admin can remove staff members.", 403, "FORBIDDEN");
      }
    }

    const nextMembers = (Array.isArray(biz.memberUids) ? biz.memberUids : []).filter((id) => id !== memberUid);
    tx.update(bizRef, { memberUids: nextMembers, updatedAt: now });
    if (targetSnap.exists) {
      tx.update(targetMemberRef, {
        status: "REMOVED",
        removedBy: actorUid || "admin",
        removedAt: now,
        updatedAt: now,
      });
    }
  });

  const entitlements = await recomputeAndPersistUserEntitlements({
    firestore,
    rtdb,
    uid: memberUid,
    now,
    triggerReason: "BUSINESS_MEMBER_REMOVED",
  });

  return { removed: true, memberUid, entitlements };
}

async function updateBusinessSettings({
  firestore,
  businessId,
  actorUid,
  updates = {},
  now = Date.now(),
}) {
  if (!actorUid) throw makeError("Authentication required.", 401, "UNAUTHENTICATED");
  const bizRef = firestore.doc(`businesses/${businessId}`);
  const memberRef = firestore.doc(`businesses/${businessId}/members/${actorUid}`);
  const [bizSnap, memberSnap] = await Promise.all([bizRef.get(), memberRef.get()]);
  if (!bizSnap.exists) throw makeError("Business not found.", 404, "BUSINESS_NOT_FOUND");
  const biz = bizSnap.data();
  const role = memberSnap.exists ? memberSnap.data()?.role : null;
  if (biz.ownerUid !== actorUid && role !== BUSINESS_ROLES.OWNER && role !== BUSINESS_ROLES.ADMIN) {
    throw makeError("Only Business Owner or Admin can update business settings.", 403, "FORBIDDEN");
  }

  const patch = { updatedAt: now };
  if (typeof updates.name === "string" && updates.name.trim().length >= 2) {
    patch.name = updates.name.trim().slice(0, 80);
  }
  if (typeof updates.category === "string") {
    patch.category = updates.category.trim().slice(0, 50);
  }
  if (typeof updates.description === "string") {
    patch.description = updates.description.trim().slice(0, 400);
  }
  if (typeof updates.supportEmail === "string") {
    patch.supportEmail = updates.supportEmail.trim().slice(0, 120);
  }
  if (typeof updates.isPublic === "boolean") {
    patch.isPublic = updates.isPublic;
  }
  if (typeof updates.autoReplyEnabled === "boolean") {
    patch.autoReplyEnabled = updates.autoReplyEnabled;
  }
  if (typeof updates.autoReplyMessage === "string") {
    patch.autoReplyMessage = updates.autoReplyMessage.trim().slice(0, 400);
  }

  await bizRef.update(patch);
  const updatedSnap = await bizRef.get();
  return { business: updatedSnap.data() };
}

async function listPublicBusinesses({ firestore, rtdb = null, query = "", limit = 25 }) {
  await assertBusinessFeatureEnabled(rtdb, false);
  const snap = await firestore
    .collection("businesses")
    .where("isPublic", "==", true)
    .where("status", "==", "ACTIVE")
    .limit(Math.min(50, Math.max(1, Number(limit || 25))))
    .get();

  const needle = String(query || "").trim().toLowerCase();
  const items = snap.docs
    .map((d) => {
      const b = d.data();
      // Strictly non-PII public listing
      return {
        businessId: b.businessId || d.id,
        name: b.name || "",
        category: b.category || "General",
        description: b.description || "",
        verified: true,
        autoReplyEnabled: Boolean(b.autoReplyEnabled),
      };
    })
    .filter((b) => !needle || b.name.toLowerCase().includes(needle) || b.category.toLowerCase().includes(needle));

  return { businesses: items };
}

async function grantPromotionalAccess({
  firestore,
  rtdb = null,
  actor,
  targetUid,
  tier = TIERS.PRO,
  durationDays = 30,
  reason = "Super Admin Promotional Grant",
  now = Date.now(),
}) {
  assertRole(actor, [ADMIN_ROLES.SUPER_ADMIN, ADMIN_ROLES.SUBSCRIPTION_MANAGER]);
  if (!targetUid) throw makeError("targetUid is required.", 400, "MISSING_TARGET_UID");
  if (![TIERS.PLUS, TIERS.PRO, TIERS.BUSINESS, TIERS.ENTERPRISE].includes(tier)) {
    throw makeError("Invalid promotional tier.", 400, "INVALID_TIER");
  }

  const days = Math.max(0, Math.min(3650, Number(durationDays || 0)));
  const expiresAt = days > 0 ? now + days * 24 * 60 * 60 * 1000 : 0;
  const grantId = `promo_${now}_${crypto.randomBytes(6).toString("hex")}`;

  const grant = {
    grantId,
    targetUid,
    tier,
    durationDays: days,
    expiresAt,
    reason: String(reason || "Promotional access").slice(0, 240),
    status: "ACTIVE",
    grantedByUid: actor.uid,
    createdAt: now,
    updatedAt: now,
    schemaVersion: SCHEMA_VERSION,
  };

  await firestore.doc(`promotionalGrants/${grantId}`).set(grant);
  const entitlements = await recomputeAndPersistUserEntitlements({
    firestore,
    rtdb,
    uid: targetUid,
    now,
    triggerReason: "PROMO_GRANTED",
  });

  await writeAuditLog(firestore, {
    actorUid: actor.uid,
    actorRole: actor.role,
    action: "GRANT_PROMOTIONAL_ACCESS",
    targetType: "user",
    targetId: targetUid,
    details: { grantId, tier, durationDays: days, expiresAt, reason: grant.reason },
    now,
  });

  return { grant, entitlements };
}

async function revokePromotionalAccess({
  firestore,
  rtdb = null,
  actor,
  grantId = "",
  targetUid = "",
  reason = "Revoked by administrator",
  now = Date.now(),
}) {
  assertRole(actor, [ADMIN_ROLES.SUPER_ADMIN, ADMIN_ROLES.SUBSCRIPTION_MANAGER]);
  if (!grantId && !targetUid) {
    throw makeError("Provide grantId or targetUid.", 400, "MISSING_TARGET");
  }

  let affectedUid = targetUid;
  if (grantId) {
    const grantRef = firestore.doc(`promotionalGrants/${grantId}`);
    const snap = await grantRef.get();
    if (!snap.exists) throw makeError("Promotional grant not found.", 404, "GRANT_NOT_FOUND");
    const data = snap.data();
    affectedUid = data.targetUid;
    await grantRef.update({
      status: "REVOKED",
      revokedByUid: actor.uid,
      revokeReason: String(reason || "").slice(0, 240),
      revokedAt: now,
      updatedAt: now,
    });
  } else {
    const activeGrants = await firestore
      .collection("promotionalGrants")
      .where("targetUid", "==", targetUid)
      .where("status", "==", "ACTIVE")
      .get();
    const batch = firestore.batch();
    for (const d of activeGrants.docs) {
      batch.update(d.ref, {
        status: "REVOKED",
        revokedByUid: actor.uid,
        revokeReason: String(reason || "").slice(0, 240),
        revokedAt: now,
        updatedAt: now,
      });
    }
    await batch.commit();
  }

  let entitlements = null;
  if (affectedUid) {
    entitlements = await recomputeAndPersistUserEntitlements({
      firestore,
      rtdb,
      uid: affectedUid,
      now,
      triggerReason: "PROMO_REVOKED",
    });
    await syncOwnedBusinessSubscriptionState({
      firestore,
      rtdb,
      ownerUid: affectedUid,
      tier: entitlements.tier,
      status: entitlements.status,
      expiresAt: entitlements.expiresAt,
      now,
    });
  }

  await writeAuditLog(firestore, {
    actorUid: actor.uid,
    actorRole: actor.role,
    action: "REVOKE_PROMOTIONAL_ACCESS",
    targetType: "promotionalGrant",
    targetId: grantId || targetUid,
    details: { targetUid: affectedUid, reason },
    now,
  });

  return { revoked: true, targetUid: affectedUid, entitlements };
}

async function getRevenueDashboard({
  firestore,
  rtdb = null,
  actor,
  range = "30d",
  startDate = "",
  endDate = "",
  now = Date.now(),
}) {
  assertRole(actor, [ADMIN_ROLES.SUPER_ADMIN, ADMIN_ROLES.SUBSCRIPTION_MANAGER, ADMIN_ROLES.FINANCE_READONLY]);

  const catalog = await ensureCatalogInitialized(firestore, now);
  const [entSnap, bizSnap, dailySnap, monthlySnap, promoSnap, adConfig] = await Promise.all([
    firestore.collectionGroup("monetization").get().catch(() => ({ docs: [] })),
    firestore.collection("businesses").get(),
    firestore.collection("admin/revenueDaily/days").orderBy("dayKey", "desc").limit(120).get(),
    firestore.collection("admin/revenueMonthly/months").orderBy("monthKey", "desc").limit(24).get(),
    firestore.collection("promotionalGrants").where("status", "==", "ACTIVE").get(),
    ensureAdConfiguration(firestore, now),
  ]);

  let totalUsersCount = 0;
  if (rtdb) {
    try {
      const usersSnap = await rtdb.ref("users").once("value");
      const val = usersSnap.val() || {};
      totalUsersCount = Object.keys(val).length;
    } catch (_e) {
      totalUsersCount = 0;
    }
  }

  const tierCounts = { FREE: 0, PLUS: 0, PRO: 0, BUSINESS: 0, ENTERPRISE: 0 };
  let estimatedMrrInr = 0;
  const entDocs = entSnap.docs.filter((d) => d.id === "entitlements");
  for (const doc of entDocs) {
    const ent = doc.data();
    const t = ent.tier || TIERS.FREE;
    tierCounts[t] = (tierCounts[t] || 0) + 1;
    if (t !== TIERS.FREE && ent.source === "PLAY_BILLING" && ENTITLED_STATES.has(ent.status)) {
      const plan = catalog.find((p) => p.tier === t);
      if (plan) {
        const monthlyEq = ent.billingCycle === "YEARLY"
          ? Number(plan.suggestedYearlyInr || 0) / 12
          : Number(plan.suggestedMonthlyInr || 0);
        estimatedMrrInr += monthlyEq;
      }
    }
  }

  const knownEntitledUsers = Object.values(tierCounts).reduce((a, b) => a + b, 0);
  if (totalUsersCount > knownEntitledUsers) {
    tierCounts.FREE += totalUsersCount - knownEntitledUsers;
  } else {
    totalUsersCount = knownEntitledUsers;
  }

  const cutoffDays = range === "today" ? 1 : range === "7d" ? 7 : range === "90d" ? 90 : 30;
  const fallbackStart = dayKeyFromMs(now - (cutoffDays - 1) * 24 * 60 * 60 * 1000);
  const effectiveStart = startDate || fallbackStart;
  const effectiveEnd = endDate || dayKeyFromMs(now);

  const dailySeries = dailySnap.docs
    .map((d) => d.data())
    .filter((d) => d.dayKey >= effectiveStart && d.dayKey <= effectiveEnd)
    .sort((a, b) => a.dayKey.localeCompare(b.dayKey));

  const todayKey = dayKeyFromMs(now);
  const todayStats = dailySnap.docs.map((d) => d.data()).find((d) => d.dayKey === todayKey) || {
    dayKey: todayKey,
    estimatedGrossInr: 0,
    adRevenueInr: 0,
    refundsInr: 0,
  };

  const monthlySeries = monthlySnap.docs
    .map((d) => d.data())
    .sort((a, b) => a.monthKey.localeCompare(b.monthKey));

  const totals = dailySeries.reduce(
    (acc, item) => {
      acc.estimatedGrossInr += Number(item.estimatedGrossInr || 0);
      acc.refundsInr += Number(item.refundsInr || 0);
      acc.adRevenueInr += Number(item.adRevenueInr || 0);
      acc.payoutConfirmedInr += Number(item.payoutConfirmedInr || 0);
      return acc;
    },
    { estimatedGrossInr: 0, refundsInr: 0, adRevenueInr: 0, payoutConfirmedInr: 0 }
  );

  const kpis = {
    totalUsers: totalUsersCount,
    freeUsers: tierCounts.FREE,
    plusSubscribers: tierCounts.PLUS,
    proSubscribers: tierCounts.PRO,
    businessSubscribers: tierCounts.BUSINESS,
    enterpriseSubscribers: tierCounts.ENTERPRISE,
    activeBusinesses: bizSnap.docs.filter((d) => ENTITLED_STATES.has(d.data().status)).length,
    activePromoGrants: promoSnap.size,
    estimatedMrrInr: Math.round(estimatedMrrInr * 100) / 100,
    estimatedArrInr: Math.round(estimatedMrrInr * 12 * 100) / 100,
    dailyRevenueInr: Number(todayStats.estimatedGrossInr || 0),
    adRevenueTodayInr: Number(todayStats.adRevenueInr || 0),
    adRevenueRangeInr: Math.round(totals.adRevenueInr * 100) / 100,
    estimatedRangeGrossInr: Math.round(totals.estimatedGrossInr * 100) / 100,
    rangeRefundsInr: Math.round(totals.refundsInr * 100) / 100,
    settlementConfirmedPayoutInr: Math.round(totals.payoutConfirmedInr * 100) / 100,
    settlementStatusNote: "Estimated from verified Play purchases; bank settlement payouts reconcile via Play Console financial reports.",
    updatedAt: now,
  };

  await firestore.doc("admin/dashboardMetrics").set({ ...kpis, schemaVersion: SCHEMA_VERSION }, { merge: true });

  return {
    kpis,
    dailySeries,
    monthlySeries,
    adConfiguration: adConfig,
    catalog,
  };
}

async function updateAdConfiguration({ firestore, actor, configUpdates = {}, now = Date.now() }) {
  assertRole(actor, [ADMIN_ROLES.SUPER_ADMIN]);
  const current = await ensureAdConfiguration(firestore, now);

  const next = {
    configId: "global",
    enabled: typeof configUpdates.enabled === "boolean" ? configUpdates.enabled : Boolean(current.enabled),
    placements: {
      discoverPeople: typeof configUpdates.placements?.discoverPeople === "boolean"
        ? configUpdates.placements.discoverPeople
        : Boolean(current.placements?.discoverPeople ?? true),
      businessDiscovery: typeof configUpdates.placements?.businessDiscovery === "boolean"
        ? configUpdates.placements.businessDiscovery
        : Boolean(current.placements?.businessDiscovery ?? true),
    },
    blockedSurfaces: [...BLOCKED_AD_SURFACES], // Immutable policy: never inside chats/Vault/calls/security/notifications
    frequencyCapPerHour: Math.max(1, Math.min(30, Number(configUpdates.frequencyCapPerHour ?? current.frequencyCapPerHour ?? 6))),
    minIntervalSeconds: Math.max(10, Math.min(3600, Number(configUpdates.minIntervalSeconds ?? current.minIntervalSeconds ?? 45))),
    adFreeTiers: [TIERS.PLUS, TIERS.PRO, TIERS.BUSINESS, TIERS.ENTERPRISE],
    nonPersonalizedFallback: typeof configUpdates.nonPersonalizedFallback === "boolean"
      ? configUpdates.nonPersonalizedFallback
      : Boolean(current.nonPersonalizedFallback ?? true),
    requireUmpConsent: typeof configUpdates.requireUmpConsent === "boolean"
      ? configUpdates.requireUmpConsent
      : Boolean(current.requireUmpConsent ?? true),
    updatedAt: now,
    updatedBy: actor.uid,
    schemaVersion: SCHEMA_VERSION,
  };

  await firestore.doc("adConfiguration/global").set(next);
  await writeAuditLog(firestore, {
    actorUid: actor.uid,
    actorRole: actor.role,
    action: "UPDATE_AD_CONFIGURATION",
    targetType: "adConfiguration",
    targetId: "global",
    details: { enabled: next.enabled, placements: next.placements, frequencyCapPerHour: next.frequencyCapPerHour },
    now,
  });

  return { adConfiguration: next };
}

async function recordAdEvent({
  firestore,
  uid,
  placement,
  eventType = "IMPRESSION",
  estimatedRevenueMicros = 0,
  currencyCode = "INR",
  now = Date.now(),
}) {
  if (!uid) throw makeError("Authentication required.", 401, "UNAUTHENTICATED");
  const allowedPlacements = [AD_PLACEMENTS.DISCOVER_PEOPLE, AD_PLACEMENTS.BUSINESS_DISCOVERY];
  if (!allowedPlacements.includes(placement)) {
    throw makeError("Ads are prohibited on this surface.", 403, "AD_SURFACE_PROHIBITED");
  }
  const validEvents = ["IMPRESSION", "CLICK", "PAID_EVENT"];
  if (!validEvents.includes(eventType)) {
    throw makeError("Invalid ad eventType.", 400, "INVALID_EVENT");
  }

  await checkRateLimit(firestore, `ad_event:${uid}`, 60, 60_000, now);

  const safeMicros = Math.max(0, Math.min(50_000_000, Number(estimatedRevenueMicros || 0)));
  const eventId = `adev_${now}_${crypto.randomBytes(6).toString("hex")}`;
  await firestore.doc(`adEvents/${eventId}`).set({
    eventId,
    uid,
    placement,
    eventType,
    estimatedRevenueMicros: safeMicros,
    currencyCode: String(currencyCode || "INR").slice(0, 6),
    createdAt: now,
    schemaVersion: SCHEMA_VERSION,
  });

  if (safeMicros > 0) {
    await recordRevenueDelta(firestore, {
      now,
      adRevenueInrDelta: safeMicros / 1_000_000,
    });
  }

  return { recorded: true, eventId };
}

async function adminListMonetizationData({ firestore, rtdb = null, actor, section = "subscriptions", limit = 50 }) {
  assertRole(actor, [ADMIN_ROLES.SUPER_ADMIN, ADMIN_ROLES.SUBSCRIPTION_MANAGER, ADMIN_ROLES.FINANCE_READONLY]);
  const cap = Math.min(100, Math.max(1, Number(limit || 50)));

  switch (section) {
    case "subscriptions": {
      const snap = await firestore.collection("playPurchases").orderBy("updatedAt", "desc").limit(cap).get();
      return { items: snap.docs.map((d) => d.data()) };
    }
    case "events": {
      const snap = await firestore.collection("subscriptionEvents").orderBy("createdAt", "desc").limit(cap).get();
      return { items: snap.docs.map((d) => d.data()) };
    }
    case "refunds": {
      const snap = await firestore
        .collection("subscriptionEvents")
        .where("eventType", "==", "SUBSCRIPTION_REVOKED")
        .orderBy("createdAt", "desc")
        .limit(cap)
        .get();
      return { items: snap.docs.map((d) => d.data()) };
    }
    case "businesses": {
      const snap = await firestore.collection("businesses").orderBy("updatedAt", "desc").limit(cap).get();
      return { items: snap.docs.map((d) => d.data()) };
    }
    case "promotions": {
      const snap = await firestore.collection("promotionalGrants").orderBy("createdAt", "desc").limit(cap).get();
      return { items: snap.docs.map((d) => d.data()) };
    }
    case "auditLogs": {
      assertRole(actor, [ADMIN_ROLES.SUPER_ADMIN]);
      const snap = await firestore.collection("admin/auditLogs/entries").orderBy("createdAt", "desc").limit(cap).get();
      return { items: snap.docs.map((d) => d.data()) };
    }
    case "users": {
      const usersMap = {};
      if (rtdb) {
        const uSnap = await rtdb.ref("users").once("value");
        Object.assign(usersMap, uSnap.val() || {});
      }
      const entSnap = await firestore.collectionGroup("monetization").get().catch(() => ({ docs: [] }));
      const entByUid = {};
      for (const d of entSnap.docs) {
        if (d.id === "entitlements") {
          const data = d.data();
          if (data.uid) entByUid[data.uid] = data;
        }
      }
      const items = Object.entries(usersMap).slice(0, cap).map(([uid, profile]) => ({
        uid,
        name: profile.name || "ZeroTrace User",
        username: profile.username || "",
        tier: entByUid[uid]?.tier || TIERS.FREE,
        status: entByUid[uid]?.status || SUBSCRIPTION_STATES.FREE,
        source: entByUid[uid]?.source || "NONE",
        adFree: Boolean(entByUid[uid]?.adFree),
        expiresAt: entByUid[uid]?.expiresAt || 0,
      }));
      return { items };
    }
    default:
      throw makeError("Unknown admin section.", 400, "INVALID_SECTION");
  }
}

async function bootstrapAdminClaims({ firestore, auth, rtdb, requesterUid, now = Date.now() }) {
  if (!requesterUid) throw makeError("Authentication required.", 401, "UNAUTHENTICATED");
  const snap = await rtdb.ref("system/superAdmin").once("value");
  const data = snap.val();
  if (!data || data.locked !== true || data.uid !== requesterUid) {
    throw makeError("Account is not the locked Super Admin.", 403, "FORBIDDEN");
  }
  await auth.setCustomUserClaims(requesterUid, {
    super_admin: true,
    role: ADMIN_ROLES.SUPER_ADMIN,
  });
  await writeAuditLog(firestore, {
    actorUid: requesterUid,
    actorRole: ADMIN_ROLES.SUPER_ADMIN,
    action: "BOOTSTRAP_SUPER_ADMIN_CLAIMS",
    targetType: "user",
    targetId: requesterUid,
    details: {},
    now,
  });
  return { granted: true, role: ADMIN_ROLES.SUPER_ADMIN };
}

async function setAdminRole({ firestore, auth, actor, targetUid, role, now = Date.now() }) {
  assertRole(actor, [ADMIN_ROLES.SUPER_ADMIN]);
  if (!targetUid) throw makeError("targetUid is required.", 400, "MISSING_TARGET_UID");
  const allowed = [ADMIN_ROLES.SUPER_ADMIN, ADMIN_ROLES.SUBSCRIPTION_MANAGER, ADMIN_ROLES.FINANCE_READONLY, "none"];
  if (!allowed.includes(role)) {
    throw makeError("Invalid admin role.", 400, "INVALID_ROLE");
  }
  const claims = role === "none"
    ? { super_admin: false, role: null }
    : { super_admin: role === ADMIN_ROLES.SUPER_ADMIN, role };
  await auth.setCustomUserClaims(targetUid, claims);
  await writeAuditLog(firestore, {
    actorUid: actor.uid,
    actorRole: actor.role,
    action: "SET_ADMIN_ROLE",
    targetType: "user",
    targetId: targetUid,
    details: { role },
    now,
  });
  return { updated: true, targetUid, role };
}

async function deleteUserAccount({
  firestore,
  rtdb = null,
  auth = null,
  decoded,
  now = Date.now(),
}) {
  const uid = decoded?.uid;
  if (!uid) throw makeError("Authentication required.", 401, "UNAUTHENTICATED");

  const authTimeSec = Number(decoded.auth_time || 0);
  const nowSec = Math.floor(now / 1000);
  if (authTimeSec > 0 && nowSec - authTimeSec > 300) {
    throw makeError(
      "For security, please Sign Out and Sign In again before deleting your account.",
      403,
      "RECENT_LOGIN_REQUIRED"
    );
  }

  if (rtdb && typeof rtdb.ref === "function") {
    const rtdbUpdates = {
      [`users/${uid}`]: null,
      [`presence/${uid}`]: null,
      [`transit/${uid}`]: null,
      [`live/${uid}`]: null,
      [`blocks/${uid}`]: null,
      [`contacts/${uid}`]: null,
      [`savedContacts/${uid}`]: null,
      [`avatars/${uid}`]: null,
      [`discoveryStatus/${uid}`]: null,
      [`userStats/${uid}`]: null,
      [`userInvites/${uid}`]: null,
      [`userActiveRecipientInvites/${uid}`]: null,
    };

    const idxSnap = await rtdb.ref("discoveryIndex").orderByChild("uid").equalTo(uid).once("value");
    if (idxSnap.exists()) {
      idxSnap.forEach((child) => {
        if (child.key) {
          rtdbUpdates[`discoveryIndex/${child.key}`] = null;
        }
      });
    }

    await rtdb.ref().update(rtdbUpdates);
  }

  if (firestore) {
    const batch = firestore.batch();
    batch.delete(firestore.doc(`users/${uid}/monetization/subscription`));
    batch.delete(firestore.doc(`users/${uid}/monetization/entitlements`));
    batch.delete(firestore.doc(`users/${uid}/monetization/adPreferences`));

    const bizSnap = await firestore.collection("businesses").where("memberUids", "array-contains", uid).get();
    for (const doc of bizSnap.docs) {
      const data = doc.data() || {};
      const nextMembers = (Array.isArray(data.memberUids) ? data.memberUids : []).filter((id) => id !== uid);
      if (data.ownerUid === uid) {
        batch.update(doc.ref, { status: "DELETED", memberUids: nextMembers, updatedAt: now });
      } else {
        batch.update(doc.ref, { memberUids: nextMembers, updatedAt: now });
        batch.update(firestore.doc(`businesses/${doc.id}/members/${uid}`), {
          status: "REMOVED",
          removedAt: now,
          updatedAt: now,
        });
      }
    }
    await batch.commit();
  }

  if (auth && typeof auth.deleteUser === "function") {
    try {
      await auth.deleteUser(uid);
    } catch (err) {
      if (err?.code !== "auth/user-not-found") {
        throw err;
      }
    }
  }

  return { deleted: true, deletedAt: now };
}

module.exports = {
  sha256,
  makeError,
  checkRateLimit,
  ensureCatalogInitialized,
  ensureAdConfiguration,
  getSubscriptionCatalog,
  verifyPlayPurchase,
  processPlayRTDN,
  refreshEntitlements,
  restorePurchases,
  getSubscriptionStatus,
  createBusinessAccount,
  inviteBusinessMember,
  acceptBusinessInvitation,
  removeBusinessMember,
  updateBusinessSettings,
  listPublicBusinesses,
  grantPromotionalAccess,
  revokePromotionalAccess,
  getRevenueDashboard,
  updateAdConfiguration,
  recordAdEvent,
  adminListMonetizationData,
  bootstrapAdminClaims,
  setAdminRole,
  deleteUserAccount,
};
