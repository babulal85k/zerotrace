"use strict";

const {
  SCHEMA_VERSION,
  TIERS,
  TIER_RANK,
  SUBSCRIPTION_STATES,
  ENTITLED_STATES,
} = require("./constants");

function buildFeaturesForTier(tier) {
  const rank = TIER_RANK[tier] ?? 0;
  return {
    // FREE features (always enabled for authenticated users)
    basicMessaging: true,
    voiceCalls: true,
    videoCalls: true,
    basicVault: true,
    essentialPrivacy: true,
    inviteFriends: true,
    basicProfile: true,

    // PLUS+ features
    adFree: rank >= TIER_RANK.PLUS,
    premiumThemes: rank >= TIER_RANK.PLUS,
    advancedCustomization: rank >= TIER_RANK.PLUS,
    encryptedBackup: rank >= TIER_RANK.PLUS,
    additionalDevices: rank >= TIER_RANK.PLUS,
    advancedFileManagement: rank >= TIER_RANK.PLUS,
    disappearingTimers: rank >= TIER_RANK.PLUS,
    liveText: rank >= TIER_RANK.PLUS,

    // PRO+ features
    higherStorage: rank >= TIER_RANK.PRO,
    advancedBackup: rank >= TIER_RANK.PRO,
    premiumProfile: rank >= TIER_RANK.PRO,
    prioritySupport: rank >= TIER_RANK.PRO,
    hdVideoCalls: rank >= TIER_RANK.PRO,

    // BUSINESS+ features
    businessProfile: rank >= TIER_RANK.BUSINESS,
    teamInbox: rank >= TIER_RANK.BUSINESS,
    automatedReplies: rank >= TIER_RANK.BUSINESS,
    customerManagement: rank >= TIER_RANK.BUSINESS,
    businessAnalytics: rank >= TIER_RANK.BUSINESS,
    staffManagement: rank >= TIER_RANK.BUSINESS,

    // ENTERPRISE future-ready capabilities
    enterpriseControls: rank >= TIER_RANK.ENTERPRISE,
    ssoReady: rank >= TIER_RANK.ENTERPRISE,
    customRetentionPolicies: rank >= TIER_RANK.ENTERPRISE,
  };
}

function limitsForTier(tier) {
  switch (tier) {
    case TIERS.ENTERPRISE:
      return { maxDevices: 50, storageQuotaMb: 512000 };
    case TIERS.BUSINESS:
      return { maxDevices: 10, storageQuotaMb: 102400 };
    case TIERS.PRO:
      return { maxDevices: 5, storageQuotaMb: 25600 };
    case TIERS.PLUS:
      return { maxDevices: 3, storageQuotaMb: 5120 };
    case TIERS.FREE:
    default:
      return { maxDevices: 1, storageQuotaMb: 512 };
  }
}

function isPlaySubEntitled(playSub, now) {
  if (!playSub || typeof playSub !== "object") return false;
  const tier = playSub.tier || TIERS.FREE;
  if (tier === TIERS.FREE) return false;
  if (!ENTITLED_STATES.has(playSub.status)) return false;
  const expiresAt = Number(playSub.expiresAt || 0);
  if (expiresAt > 0 && expiresAt <= now) return false;
  return true;
}

function isPromoGrantEntitled(grant, now) {
  if (!grant || typeof grant !== "object") return false;
  if (grant.status !== "ACTIVE") return false;
  const tier = grant.tier || TIERS.FREE;
  if (tier === TIERS.FREE) return false;
  const expiresAt = Number(grant.expiresAt || 0);
  if (expiresAt > 0 && expiresAt <= now) return false;
  return true;
}

function isBusinessMembershipEntitled(membership, now) {
  if (!membership || typeof membership !== "object") return false;
  if (membership.memberStatus !== "ACTIVE") return false;
  if (!ENTITLED_STATES.has(membership.businessStatus)) return false;
  const expiresAt = Number(membership.expiresAt || 0);
  if (expiresAt > 0 && expiresAt <= now) return false;
  return true;
}

function computeEffectiveEntitlements({
  uid,
  playSub = null,
  promoGrants = [],
  businessMembership = null,
  now = Date.now(),
}) {
  let effectiveTier = TIERS.FREE;
  let source = "NONE";
  let status = SUBSCRIPTION_STATES.FREE;
  let expiresAt = 0;
  let businessId = "";
  let businessRole = "";
  let activePromoGrantId = "";
  let billingCycle = "";
  let productId = "";
  let basePlanId = "";

  const candidates = [];

  if (isPlaySubEntitled(playSub, now)) {
    candidates.push({
      tier: playSub.tier,
      rank: TIER_RANK[playSub.tier] ?? 0,
      source: "PLAY_BILLING",
      status: playSub.status,
      expiresAt: Number(playSub.expiresAt || 0),
      productId: playSub.productId || "",
      basePlanId: playSub.basePlanId || "",
      billingCycle: playSub.billingCycle || "",
    });
  }

  for (const grant of promoGrants || []) {
    if (isPromoGrantEntitled(grant, now)) {
      candidates.push({
        tier: grant.tier,
        rank: TIER_RANK[grant.tier] ?? 0,
        source: "PROMOTIONAL_GRANT",
        status: SUBSCRIPTION_STATES.ACTIVE,
        expiresAt: Number(grant.expiresAt || 0),
        activePromoGrantId: grant.grantId || "",
      });
    }
  }

  if (isBusinessMembershipEntitled(businessMembership, now)) {
    const bizTier = businessMembership.tier || TIERS.BUSINESS;
    candidates.push({
      tier: bizTier,
      rank: TIER_RANK[bizTier] ?? TIER_RANK.BUSINESS,
      source: "BUSINESS_SEAT",
      status: businessMembership.businessStatus || SUBSCRIPTION_STATES.ACTIVE,
      expiresAt: Number(businessMembership.expiresAt || 0),
      businessId: businessMembership.businessId || "",
      businessRole: businessMembership.role || "",
    });
  }

  if (candidates.length > 0) {
    candidates.sort((a, b) => {
      if (b.rank !== a.rank) return b.rank - a.rank;
      return (b.expiresAt || Number.MAX_SAFE_INTEGER) - (a.expiresAt || Number.MAX_SAFE_INTEGER);
    });
    const winner = candidates[0];
    effectiveTier = winner.tier;
    source = winner.source;
    status = winner.status;
    expiresAt = winner.expiresAt || 0;
    productId = winner.productId || "";
    basePlanId = winner.basePlanId || "";
    billingCycle = winner.billingCycle || "";
    activePromoGrantId = winner.activePromoGrantId || "";
    businessId = winner.businessId || (businessMembership?.memberStatus === "ACTIVE" ? businessMembership.businessId || "" : "");
    businessRole = winner.businessRole || (businessMembership?.memberStatus === "ACTIVE" ? businessMembership.role || "" : "");
  } else if (playSub && playSub.status) {
    // Surface non-entitled lifecycle status accurately (ON_HOLD, EXPIRED, REVOKED, PENDING, PAUSED)
    status = playSub.status;
    source = playSub.source || "PLAY_BILLING";
    productId = playSub.productId || "";
    basePlanId = playSub.basePlanId || "";
    billingCycle = playSub.billingCycle || "";
    expiresAt = Number(playSub.expiresAt || 0);
  }

  const features = buildFeaturesForTier(effectiveTier);
  const limits = limitsForTier(effectiveTier);

  return {
    uid,
    tier: effectiveTier,
    status,
    source,
    productId,
    basePlanId,
    billingCycle,
    expiresAt,
    adFree: features.adFree,
    maxDevices: limits.maxDevices,
    storageQuotaMb: limits.storageQuotaMb,
    businessId,
    businessRole,
    activePromoGrantId,
    features,
    verifiedByServer: true,
    computedAt: now,
    schemaVersion: SCHEMA_VERSION,
  };
}

function toLegacyRtdbPlan(entitlements) {
  if (!entitlements || entitlements.tier === TIERS.FREE) return "FREE";
  if (entitlements.billingCycle === "YEARLY" || entitlements.basePlanId === "yearly") {
    return "PRO_YEARLY";
  }
  return "PRO_MONTHLY";
}

function toLegacyRtdbStatus(status) {
  if (ENTITLED_STATES.has(status)) return "ACTIVE";
  if (status === SUBSCRIPTION_STATES.REVOKED) return "REVOKED";
  if (status === SUBSCRIPTION_STATES.FREE) return "ACTIVE";
  return "EXPIRED";
}

async function recomputeAndPersistUserEntitlements({
  firestore,
  rtdb = null,
  uid,
  now = Date.now(),
  triggerReason = "SERVER_RECOMPUTE",
}) {
  if (!uid) throw new Error("uid is required for entitlement computation");

  const subRef = firestore.doc(`users/${uid}/monetization/subscription`);
  const entRef = firestore.doc(`users/${uid}/monetization/entitlements`);

  const [subSnap, promoSnap, bizSnap] = await Promise.all([
    subRef.get(),
    firestore
      .collection("promotionalGrants")
      .where("targetUid", "==", uid)
      .where("status", "==", "ACTIVE")
      .get(),
    firestore
      .collection("businesses")
      .where("memberUids", "array-contains", uid)
      .limit(1)
      .get(),
  ]);

  const playSub = subSnap.exists ? subSnap.data() : null;
  const promoGrants = promoSnap.docs.map((d) => ({ grantId: d.id, ...d.data() }));

  let businessMembership = null;
  if (!bizSnap.empty) {
    const bizDoc = bizSnap.docs[0];
    const biz = bizDoc.data();
    // Owner's entitlement must come from Play Billing or Promo Grant (never self-granted via business doc).
    // Staff members inherit BUSINESS_SEAT while the business is active.
    if (biz.ownerUid === uid) {
      businessMembership = {
        businessId: bizDoc.id,
        tier: biz.tier || TIERS.BUSINESS,
        businessStatus: SUBSCRIPTION_STATES.FREE,
        expiresAt: 0,
        memberStatus: "ACTIVE",
        role: "OWNER",
      };
    } else {
      const memberSnap = await firestore.doc(`businesses/${bizDoc.id}/members/${uid}`).get();
      const memberData = memberSnap.exists ? memberSnap.data() : null;
      businessMembership = {
        businessId: bizDoc.id,
        tier: biz.tier || TIERS.BUSINESS,
        businessStatus: biz.status || SUBSCRIPTION_STATES.ACTIVE,
        expiresAt: Number(biz.expiresAt || 0),
        memberStatus: memberData?.status || "ACTIVE",
        role: memberData?.role || "AGENT",
      };
    }
  }

  // Expire stale promo grants automatically on the server
  const batch = firestore.batch();
  for (const grant of promoGrants) {
    if (Number(grant.expiresAt || 0) > 0 && Number(grant.expiresAt) <= now) {
      batch.update(firestore.doc(`promotionalGrants/${grant.grantId}`), {
        status: "EXPIRED",
        updatedAt: now,
      });
      grant.status = "EXPIRED";
    }
  }

  const entitlements = computeEffectiveEntitlements({
    uid,
    playSub,
    promoGrants,
    businessMembership,
    now,
  });
  entitlements.triggerReason = triggerReason;

  batch.set(entRef, entitlements, { merge: false });
  await batch.commit();

  // Keep legacy RTDB /subscriptions/{uid} synced for backward compatibility
  if (rtdb) {
    try {
      const legacyPayload = {
        uid,
        plan: toLegacyRtdbPlan(entitlements),
        tier: entitlements.tier,
        status: toLegacyRtdbStatus(entitlements.status),
        source: entitlements.source === "PROMOTIONAL_GRANT" ? "ADMIN_GRANT" : (entitlements.source || "NONE"),
        productId: entitlements.productId || "",
        expiresAt: entitlements.expiresAt || 0,
        updatedAt: now,
        updatedBy: "monetization_server",
        note: `Verified ${entitlements.tier} (${entitlements.status})`,
      };
      await rtdb.ref(`subscriptions/${uid}`).set(legacyPayload);
    } catch (_e) {
      // Non-fatal if RTDB is unavailable in unit test or disconnected mode
    }
  }

  return entitlements;
}

module.exports = {
  buildFeaturesForTier,
  limitsForTier,
  isPlaySubEntitled,
  isPromoGrantEntitled,
  isBusinessMembershipEntitled,
  computeEffectiveEntitlements,
  recomputeAndPersistUserEntitlements,
};
