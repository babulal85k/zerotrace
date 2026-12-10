"use strict";

const test = require("node:test");
const assert = require("node:assert/strict");
const { parseSubscriptionsV2Response } = require("../monetization/playApiClient");
const {
  verifyPlayPurchase,
  processPlayRTDN,
  restorePurchases,
  createBusinessAccount,
  inviteBusinessMember,
  acceptBusinessInvitation,
  removeBusinessMember,
  getSubscriptionStatus,
  deleteUserAccount,
  grantPromotionalAccess,
  revokePromotionalAccess,
  getRevenueDashboard,
  updateAdConfiguration,
  recordAdEvent,
  getSubscriptionCatalog,
} = require("../monetization/monetizationService");

function createFakeFirestore(initialDocs = {}) {
  const store = new Map();
  for (const [path, val] of Object.entries(initialDocs)) {
    store.set(path, structuredClone(val));
  }

  function cloneOrNull(v) {
    return v === undefined ? null : structuredClone(v);
  }

  function makeSnap(id, path, data) {
    return {
      id,
      ref: doc(path),
      exists: data !== undefined,
      data: () => cloneOrNull(data),
    };
  }

  function applyFilter(entries, filters) {
    return entries.filter(([, data]) =>
      filters.every(({ field, op, value }) => {
        const cur = data?.[field];
        if (op === "==") return cur === value;
        if (op === "array-contains") return Array.isArray(cur) && cur.includes(value);
        return false;
      })
    );
  }

  function makeQuery(baseColPath, isGroup = false, filters = [], orderField = null, orderDir = "asc", limitVal = null) {
    return {
      where(field, op, value) {
        return makeQuery(baseColPath, isGroup, [...filters, { field, op, value }], orderField, orderDir, limitVal);
      },
      orderBy(field, dir = "asc") {
        return makeQuery(baseColPath, isGroup, filters, field, dir, limitVal);
      },
      limit(n) {
        return makeQuery(baseColPath, isGroup, filters, orderField, orderDir, n);
      },
      async get() {
        const prefix = baseColPath ? `${baseColPath}/` : "";
        let entries = [];
        for (const [p, v] of store.entries()) {
          if (isGroup) {
            const parts = p.split("/");
            if (parts.length >= 2 && parts[parts.length - 2] === baseColPath) {
              entries.push([p, v]);
            }
          } else if (p.startsWith(prefix)) {
            const rem = p.slice(prefix.length);
            if (!rem.includes("/")) {
              entries.push([p, v]);
            }
          }
        }
        entries = applyFilter(entries, filters);
        if (orderField) {
          entries.sort((a, b) => {
            const av = a[1]?.[orderField] ?? 0;
            const bv = b[1]?.[orderField] ?? 0;
            if (av === bv) return 0;
            const cmp = av < bv ? -1 : 1;
            return orderDir === "desc" ? -cmp : cmp;
          });
        }
        if (typeof limitVal === "number") {
          entries = entries.slice(0, limitVal);
        }
        const docs = entries.map(([p, v]) => makeSnap(p.split("/").pop(), p, v));
        return {
          empty: docs.length === 0,
          size: docs.length,
          docs,
        };
      },
    };
  }

  function doc(path) {
    const cleanPath = String(path).replace(/^\/+|\/+$/g, "");
    const id = cleanPath.split("/").pop();
    return {
      id,
      path: cleanPath,
      async get() {
        return makeSnap(id, cleanPath, store.get(cleanPath));
      },
      async set(val, opts = {}) {
        if (opts && opts.merge) {
          const prev = store.get(cleanPath) || {};
          store.set(cleanPath, { ...prev, ...structuredClone(val) });
        } else {
          store.set(cleanPath, structuredClone(val));
        }
      },
      async update(patch) {
        const prev = store.get(cleanPath);
        if (!prev) throw new Error(`Doc not found: ${cleanPath}`);
        store.set(cleanPath, { ...prev, ...structuredClone(patch) });
      },
      async delete() {
        store.delete(cleanPath);
      },
    };
  }

  function collection(colPath) {
    const clean = String(colPath).replace(/^\/+|\/+$/g, "");
    return makeQuery(clean, false);
  }

  function collectionGroup(groupName) {
    return makeQuery(groupName, true);
  }

  function batch() {
    const ops = [];
    return {
      set(ref, val, opts) {
        ops.push(() => ref.set(val, opts));
      },
      update(ref, patch) {
        ops.push(() => ref.update(patch));
      },
      delete(ref) {
        ops.push(() => ref.delete());
      },
      async commit() {
        for (const fn of ops) await fn();
      },
    };
  }

  async function runTransaction(fn) {
    const tx = {
      async get(target) {
        return target.get();
      },
      set(ref, val, opts) {
        ref.set(val, opts);
      },
      update(ref, patch) {
        ref.update(patch);
      },
    };
    return fn(tx);
  }

  return {
    doc,
    collection,
    collectionGroup,
    batch,
    runTransaction,
    _store: store,
  };
}

function createFakePlayApi(responsesByToken = {}) {
  const acknowledgedTokens = new Set();
  return {
    acknowledgedTokens,
    async verifySubscriptionV2({ purchaseToken, expectedUid, now }) {
      const raw = responsesByToken[purchaseToken];
      if (!raw) {
        const err = new Error("Token not found in Play API");
        err.statusCode = 400;
        err.code = "PLAY_VERIFICATION_FAILED";
        throw err;
      }
      const parsed = parseSubscriptionsV2Response(raw, { expectedUid, now });
      if (acknowledgedTokens.has(purchaseToken)) {
        parsed.acknowledged = true;
      }
      return parsed;
    },
    async acknowledgeSubscription({ purchaseToken }) {
      acknowledgedTokens.add(purchaseToken);
      return { acknowledged: true };
    },
  };
}

test("free user baseline and catalog initialization", async () => {
  const firestore = createFakeFirestore();
  const cat = await getSubscriptionCatalog({ firestore, now: 1000 });
  assert.equal(cat.plans.length, 5);
  assert.equal(cat.plans[0].tier, "FREE");
  assert.equal(cat.plans[1].productId, "zerotrace_plus");
  assert.equal(cat.plans[2].productId, "zerotrace_pro");
  assert.equal(cat.plans[3].productId, "zerotrace_business");
  assert.equal(cat.adConfiguration.enabled, false);
});

test("Plus monthly purchase verification, acknowledgement, token ownership & revenue tracking", async () => {
  const firestore = createFakeFirestore();
  const now = 1_750_000_000_000;
  const expiry = now + 30 * 24 * 60 * 60 * 1000;
  const playApi = createFakePlayApi({
    "tok_plus_monthly_12345": {
      subscriptionState: "SUBSCRIPTION_STATE_ACTIVE",
      acknowledgementState: "ACKNOWLEDGEMENT_STATE_PENDING",
      latestOrderId: "GPA.1001",
      externalAccountIdentifiers: { obfuscatedExternalAccountId: "uid_user_1" },
      lineItems: [{
        productId: "zerotrace_plus",
        expiryTime: new Date(expiry).toISOString(),
        offerDetails: { basePlanId: "monthly" },
        autoRenewingPlan: { autoRenewEnabled: true },
      }],
    },
  });

  const res = await verifyPlayPurchase({
    firestore,
    playApi,
    uid: "uid_user_1",
    purchaseToken: "tok_plus_monthly_12345",
    productId: "zerotrace_plus",
    basePlanId: "monthly",
    now,
  });

  assert.equal(res.verified, true);
  assert.equal(res.acknowledged, true);
  assert.equal(res.tier, "PLUS");
  assert.equal(res.entitlements.adFree, true);
  assert.equal(res.entitlements.features.premiumThemes, true);
  assert.equal(res.entitlements.features.higherStorage, false);
  assert.equal(playApi.acknowledgedTokens.has("tok_plus_monthly_12345"), true);

  // Another user trying to steal the same token is rejected
  await assert.rejects(
    () => verifyPlayPurchase({
      firestore,
      playApi,
      uid: "uid_attacker",
      purchaseToken: "tok_plus_monthly_12345",
      now,
    }),
    /different ZeroTrace account|another account/i
  );

  // Revenue dashboard counts 79 INR estimated gross
  const dash = await getRevenueDashboard({
    firestore,
    actor: { uid: "admin_1", role: "super_admin", super_admin: true },
    range: "30d",
    now,
  });
  assert.equal(dash.kpis.plusSubscribers, 1);
  assert.equal(dash.kpis.dailyRevenueInr, 79);
  assert.equal(dash.kpis.estimatedMrrInr, 79);
});

test("RTDN lifecycle: renewal, grace period, on hold, canceled until expiry, expired, and revoked refund", async () => {
  const firestore = createFakeFirestore();
  const baseNow = 1_750_000_000_000;
  const expiry1 = baseNow + 30 * 24 * 60 * 60 * 1000;
  const expiry2 = expiry1 + 365 * 24 * 60 * 60 * 1000;

  let currentPlayRaw = {
    subscriptionState: "SUBSCRIPTION_STATE_ACTIVE",
    acknowledgementState: "ACKNOWLEDGEMENT_STATE_ACKNOWLEDGED",
    latestOrderId: "GPA.2001",
    externalAccountIdentifiers: { obfuscatedExternalAccountId: "uid_pro" },
    lineItems: [{
      productId: "zerotrace_pro",
      expiryTime: new Date(expiry1).toISOString(),
      offerDetails: { basePlanId: "yearly" },
      autoRenewingPlan: { autoRenewEnabled: true },
    }],
  };

  const playApi = {
    async verifySubscriptionV2({ expectedUid, now }) {
      return parseSubscriptionsV2Response(currentPlayRaw, { expectedUid, now });
    },
    async acknowledgeSubscription() {
      return { acknowledged: true };
    },
  };

  await verifyPlayPurchase({
    firestore,
    playApi,
    uid: "uid_pro",
    purchaseToken: "tok_pro_yearly_99999",
    now: baseNow,
  });

  // 1. Grace period keeps entitlements active
  currentPlayRaw = {
    ...currentPlayRaw,
    subscriptionState: "SUBSCRIPTION_STATE_IN_GRACE_PERIOD",
  };
  const graceRes = await processPlayRTDN({
    firestore,
    playApi,
    pubsubPayload: { subscriptionNotification: { notificationType: 6, purchaseToken: "tok_pro_yearly_99999" } },
    messageId: "msg_grace",
    now: baseNow + 1000,
  });
  assert.equal(graceRes.tier, "PRO");
  assert.equal(graceRes.status, "GRACE_PERIOD");

  // 2. Account Hold revokes active entitlement
  currentPlayRaw = {
    ...currentPlayRaw,
    subscriptionState: "SUBSCRIPTION_STATE_ON_HOLD",
  };
  const holdRes = await processPlayRTDN({
    firestore,
    playApi,
    pubsubPayload: { subscriptionNotification: { notificationType: 5, purchaseToken: "tok_pro_yearly_99999" } },
    messageId: "msg_hold",
    now: baseNow + 2000,
  });
  assert.equal(holdRes.tier, "FREE");
  assert.equal(holdRes.status, "ON_HOLD");

  // 3. Recovery + Renewal restores PRO & records renewal revenue
  currentPlayRaw = {
    ...currentPlayRaw,
    subscriptionState: "SUBSCRIPTION_STATE_ACTIVE",
    latestOrderId: "GPA.2002",
    lineItems: [{
      productId: "zerotrace_pro",
      expiryTime: new Date(expiry2).toISOString(),
      offerDetails: { basePlanId: "yearly" },
      autoRenewingPlan: { autoRenewEnabled: true },
    }],
  };
  const renewRes = await processPlayRTDN({
    firestore,
    playApi,
    pubsubPayload: { subscriptionNotification: { notificationType: 2, purchaseToken: "tok_pro_yearly_99999" } },
    messageId: "msg_renew",
    now: baseNow + 3000,
  });
  assert.equal(renewRes.tier, "PRO");
  assert.equal(renewRes.status, "ACTIVE");

  // 4. Canceled before expiry keeps access until expiry
  currentPlayRaw = {
    ...currentPlayRaw,
    subscriptionState: "SUBSCRIPTION_STATE_CANCELED",
    lineItems: [{
      productId: "zerotrace_pro",
      expiryTime: new Date(expiry2).toISOString(),
      offerDetails: { basePlanId: "yearly" },
      autoRenewingPlan: { autoRenewEnabled: false },
    }],
  };
  const cancelRes = await processPlayRTDN({
    firestore,
    playApi,
    pubsubPayload: { subscriptionNotification: { notificationType: 3, purchaseToken: "tok_pro_yearly_99999" } },
    messageId: "msg_cancel",
    now: baseNow + 4000,
  });
  assert.equal(cancelRes.tier, "PRO");
  assert.equal(cancelRes.status, "CANCELED_ACTIVE");

  // 5. Revoked / voided purchase immediately revokes entitlement
  const voidRes = await processPlayRTDN({
    firestore,
    playApi,
    pubsubPayload: { voidedPurchaseNotification: { purchaseToken: "tok_pro_yearly_99999" } },
    messageId: "msg_void",
    now: baseNow + 5000,
  });
  assert.equal(voidRes.tier, "FREE");
  assert.equal(voidRes.status, "REVOKED");
});

test("Pending purchase does not unlock entitlement prematurely", async () => {
  const firestore = createFakeFirestore();
  const now = 1_750_000_000_000;
  const playApi = createFakePlayApi({
    "tok_pending_12345": {
      subscriptionState: "SUBSCRIPTION_STATE_PENDING",
      acknowledgementState: "ACKNOWLEDGEMENT_STATE_PENDING",
      lineItems: [{
        productId: "zerotrace_plus",
        expiryTime: new Date(now + 100000).toISOString(),
        offerDetails: { basePlanId: "monthly" },
      }],
    },
  });

  const res = await verifyPlayPurchase({
    firestore,
    playApi,
    uid: "uid_pending",
    purchaseToken: "tok_pending_12345",
    now,
  });
  assert.equal(res.tier, "FREE");
  assert.equal(res.status, "PENDING");
  assert.equal(res.acknowledged, false);
});

test("Promotional grant & revoke + Business account seat management & entitlement revocation", async () => {
  const firestore = createFakeFirestore();
  const now = 1_750_000_000_000;
  const adminActor = { uid: "super_admin_1", role: "super_admin", super_admin: true };
  const financeActor = { uid: "fin_1", role: "finance_readonly", super_admin: false };

  // Finance readonly cannot grant promo access
  await assert.rejects(
    () => grantPromotionalAccess({ firestore, actor: financeActor, targetUid: "uid_owner", tier: "BUSINESS", durationDays: 30, now }),
    /Forbidden/
  );

  // Super Admin grants Business promo to owner
  const grantRes = await grantPromotionalAccess({
    firestore,
    actor: adminActor,
    targetUid: "uid_owner",
    tier: "BUSINESS",
    durationDays: 30,
    reason: "Launch partner",
    now,
  });
  assert.equal(grantRes.entitlements.tier, "BUSINESS");

  // Owner creates Business account
  const bizRes = await createBusinessAccount({
    firestore,
    uid: "uid_owner",
    name: "ZeroTrace Security Lab",
    category: "Cybersecurity",
    seatLimitOverride: 2,
    now,
  });
  const businessId = bizRes.business.businessId;
  assert.equal(bizRes.business.seatLimit, 2);

  // Invite staff member 1 (seat 2 of 2)
  const inv1 = await inviteBusinessMember({
    firestore,
    businessId,
    inviterUid: "uid_owner",
    targetUid: "uid_staff_1",
    role: "AGENT",
    now,
  });

  // Seat limit reached (1 active + 1 pending = 2)
  await assert.rejects(
    () => inviteBusinessMember({
      firestore,
      businessId,
      inviterUid: "uid_owner",
      targetUid: "uid_staff_2",
      role: "AGENT",
      now,
    }),
    /Seat limit/
  );

  // Staff 1 accepts invite and receives BUSINESS entitlements + adFree
  const acceptRes = await acceptBusinessInvitation({
    firestore,
    inviteId: inv1.invitation.inviteId,
    uid: "uid_staff_1",
    now,
  });
  assert.equal(acceptRes.entitlements.tier, "BUSINESS");
  assert.equal(acceptRes.entitlements.features.teamInbox, true);
  assert.equal(acceptRes.entitlements.adFree, true);

  // Removing staff member immediately revokes BUSINESS entitlements back to FREE
  const removeRes = await removeBusinessMember({
    firestore,
    businessId,
    actorUid: "uid_owner",
    memberUid: "uid_staff_1",
    now: now + 1000,
  });
  assert.equal(removeRes.entitlements.tier, "FREE");
  assert.equal(removeRes.entitlements.features.teamInbox, false);

  // Revoking owner's promo grant drops owner back to FREE
  const revokeRes = await revokePromotionalAccess({
    firestore,
    actor: adminActor,
    grantId: grantRes.grant.grantId,
    now: now + 2000,
  });
  assert.equal(revokeRes.entitlements.tier, "FREE");
});

test("Ad configuration toggle & strict ad placement enforcement", async () => {
  const firestore = createFakeFirestore();
  const now = 1_750_000_000_000;
  const adminActor = { uid: "super_admin_1", role: "super_admin", super_admin: true };

  // Non-admin cannot toggle ad configuration
  await assert.rejects(
    () => updateAdConfiguration({ firestore, actor: { uid: "u1", role: "" }, configUpdates: { enabled: true }, now }),
    /Forbidden/
  );

  const updated = await updateAdConfiguration({
    firestore,
    actor: adminActor,
    configUpdates: {
      enabled: true,
      placements: { discoverPeople: true, businessDiscovery: true },
    },
    now,
  });
  assert.equal(updated.adConfiguration.enabled, true);

  // Blocked ad surface rejected
  await assert.rejects(
    () => recordAdEvent({ firestore, uid: "u1", placement: "privateChats", eventType: "IMPRESSION", now }),
    /prohibited/i
  );

  // Allowed surface accepted & counted in ad revenue
  const ev = await recordAdEvent({
    firestore,
    uid: "u1",
    placement: "discoverPeople",
    eventType: "IMPRESSION",
    estimatedRevenueMicros: 2_500_000, // 2.50 INR
    now,
  });
  assert.equal(ev.recorded, true);

  const dash = await getRevenueDashboard({ firestore, actor: adminActor, range: "today", now });
  assert.equal(dash.kpis.adRevenueTodayInr, 2.5);
});

test("Restore purchases validates tokens via Play API", async () => {
  const firestore = createFakeFirestore();
  const now = 1_750_000_000_000;
  const playApi = createFakePlayApi({
    "tok_biz_restore_12345": {
      subscriptionState: "SUBSCRIPTION_STATE_ACTIVE",
      acknowledgementState: "ACKNOWLEDGEMENT_STATE_ACKNOWLEDGED",
      latestOrderId: "GPA.BIZ.1",
      testPurchase: {},
      lineItems: [{
        productId: "zerotrace_business",
        expiryTime: new Date(now + 86400000).toISOString(),
        offerDetails: { basePlanId: "monthly" },
      }],
    },
  });

  const res = await restorePurchases({
    firestore,
    playApi,
    uid: "uid_restorer",
    purchases: [{ purchaseToken: "tok_biz_restore_12345", productId: "zerotrace_business" }],
    now,
  });
  assert.equal(res.restoredCount, 1);
  assert.equal(res.entitlements.tier, "BUSINESS");

  // Test purchases do NOT inflate production revenue
  const dash = await getRevenueDashboard({
    firestore,
    actor: { uid: "admin_1", role: "super_admin", super_admin: true },
    range: "30d",
    now,
  });
  assert.equal(dash.kpis.dailyRevenueInr, 0);
});

test("Business endpoints reject non-admin calls when businessFeaturesEnabled is false", async () => {
  const firestore = createFakeFirestore();
  const now = 1_750_000_000_000;
  const rtdbDisabled = {
    ref: (path) => ({
      once: async () => {
        if (path === "system/config/maintenanceMode") return { val: () => false };
        if (path === "system/config/businessFeaturesEnabled") return { val: () => false };
        return { val: () => null };
      },
    }),
  };

  await assert.rejects(
    () =>
      createBusinessAccount({
        firestore,
        rtdb: rtdbDisabled,
        uid: "uid_owner",
        name: "Disabled Corp",
        now,
      }),
    (err) => err.statusCode === 503 && err.code === "FEATURE_DISABLED"
  );

  await assert.rejects(
    () =>
      inviteBusinessMember({
        firestore,
        rtdb: rtdbDisabled,
        businessId: "biz_1",
        inviterUid: "uid_owner",
        targetUid: "uid_staff",
        now,
      }),
    (err) => err.statusCode === 503 && err.code === "FEATURE_DISABLED"
  );
});

test("Business member enrichment and inviteBusinessMember by @username avoid UID exposure", async () => {
  const firestore = createFakeFirestore();
  const now = 1_750_000_000_000;
  const adminActor = { uid: "super_admin_1", role: "super_admin", super_admin: true };
  const rtdbUsers = {
    uid_owner: { name: "Owner Alice", username: "alice", usernameLower: "alice", email: "alice@corp.io" },
    uid_staff: { name: "Staff Bob", username: "bob.agent", usernameLower: "bob.agent", email: "bob@corp.io" },
  };
  const mockRtdb = {
    ref: (path) => ({
      orderByChild: (field) => ({
        equalTo: (val) => ({
          once: async () => {
            const matched = Object.entries(rtdbUsers).filter(([, u]) => u[field] === val);
            return {
              exists: () => matched.length > 0,
              forEach: (cb) => matched.forEach(([k, v]) => cb({ key: k, val: () => v, child: (c) => ({ val: () => v[c] }) })),
            };
          },
        }),
      }),
      once: async () => {
        if (path.startsWith("users/")) {
          const uid = path.slice("users/".length);
          const u = rtdbUsers[uid];
          return { exists: () => Boolean(u), val: () => u || null };
        }
        return { exists: () => false, val: () => null };
      },
    }),
  };

  await grantPromotionalAccess({
    firestore,
    rtdb: mockRtdb,
    actor: adminActor,
    targetUid: "uid_owner",
    tier: "BUSINESS",
    durationDays: 30,
    reason: "Test",
    now,
  });

  const bizRes = await createBusinessAccount({
    firestore,
    rtdb: mockRtdb,
    uid: "uid_owner",
    name: "Acme Privacy",
    now,
  });

  const inv = await inviteBusinessMember({
    firestore,
    rtdb: mockRtdb,
    businessId: bizRes.business.businessId,
    inviterUid: "uid_owner",
    targetUsername: "@bob.agent",
    role: "AGENT",
    now,
  });
  assert.equal(inv.invitation.targetUsername, "bob.agent");

  await acceptBusinessInvitation({
    firestore,
    rtdb: mockRtdb,
    inviteId: inv.invitation.inviteId,
    uid: "uid_staff",
    now,
  });

  const status = await getSubscriptionStatus({ firestore, rtdb: mockRtdb, uid: "uid_owner", now });
  const staff = status.business.members.find((m) => m.uid === "uid_staff");
  assert.equal(staff.displayName, "Staff Bob");
  assert.equal(staff.publicHandle, "@bob.agent");
});

test("deleteUserAccount enforces recent login and atomically deletes RTDB, Firestore, and Auth", async () => {
  const uid = "uid_delete_me";
  const now = 1_750_000_500_000;
  const nowSec = Math.floor(now / 1000);
  const firestore = createFakeFirestore({
    [`users/${uid}/monetization/entitlements`]: { uid, tier: "FREE" },
    [`users/${uid}/monetization/subscription`]: { uid, tier: "FREE" },
    [`users/${uid}/monetization/adPreferences`]: { uid, personalizedAdsConsent: false },
    businesses_placeholder: { unused: true },
  });
  let rtdbUpdated = null;
  let deletedAuthUid = null;
  const mockRtdb = {
    ref: (path) => {
      if (!path) {
        return {
          update: async (u) => {
            rtdbUpdated = u;
          },
        };
      }
      return {
        orderByChild: () => ({
          equalTo: () => ({
            once: async () => ({
              exists: () => true,
              forEach: (cb) => cb({ key: "hash_tok_1" }),
            }),
          }),
        }),
      };
    },
  };
  const mockAuth = {
    deleteUser: async (target) => {
      deletedAuthUid = target;
    },
  };

  await assert.rejects(
    () =>
      deleteUserAccount({
        firestore,
        rtdb: mockRtdb,
        auth: mockAuth,
        decoded: { uid, auth_time: nowSec - 600 },
        now,
      }),
    (err) => err.statusCode === 403 && err.code === "RECENT_LOGIN_REQUIRED"
  );
  assert.equal(rtdbUpdated, null);
  assert.equal(deletedAuthUid, null);

  const res = await deleteUserAccount({
    firestore,
    rtdb: mockRtdb,
    auth: mockAuth,
    decoded: { uid, auth_time: nowSec - 20 },
    now,
  });
  assert.equal(res.deleted, true);
  assert.equal(deletedAuthUid, uid);
  assert.equal(rtdbUpdated[`users/${uid}`], null);
  assert.equal(rtdbUpdated["discoveryIndex/hash_tok_1"], null);
  assert.equal((await firestore.doc(`users/${uid}/monetization/entitlements`).get()).exists, false);
  assert.equal((await firestore.doc(`users/${uid}/monetization/subscription`).get()).exists, false);
  assert.equal((await firestore.doc(`users/${uid}/monetization/adPreferences`).get()).exists, false);
});
