"use strict";

const { GoogleAuth } = require("google-auth-library");
const { ANDROID_PACKAGE_NAME, PRODUCT_TO_TIER, SUBSCRIPTION_STATES } = require("./constants");

const ANDROID_PUBLISHER_SCOPE = "https://www.googleapis.com/auth/androidpublisher";

function createPlayAuthClient() {
  const inlineJson = process.env.PLAY_SERVICE_ACCOUNT_JSON;
  if (inlineJson && inlineJson.trim().startsWith("{")) {
    const credentials = JSON.parse(inlineJson);
    return new GoogleAuth({
      credentials,
      scopes: [ANDROID_PUBLISHER_SCOPE],
    });
  }
  return new GoogleAuth({
    scopes: [ANDROID_PUBLISHER_SCOPE],
  });
}

function mapPlayV2State(subscriptionState, expiryTimeMillis, now) {
  switch (subscriptionState) {
    case "SUBSCRIPTION_STATE_ACTIVE":
      return SUBSCRIPTION_STATES.ACTIVE;
    case "SUBSCRIPTION_STATE_IN_GRACE_PERIOD":
      return SUBSCRIPTION_STATES.GRACE_PERIOD;
    case "SUBSCRIPTION_STATE_ON_HOLD":
      return SUBSCRIPTION_STATES.ON_HOLD;
    case "SUBSCRIPTION_STATE_PAUSED":
      return SUBSCRIPTION_STATES.PAUSED;
    case "SUBSCRIPTION_STATE_CANCELED":
      return expiryTimeMillis > now ? SUBSCRIPTION_STATES.CANCELED_ACTIVE : SUBSCRIPTION_STATES.EXPIRED;
    case "SUBSCRIPTION_STATE_EXPIRED":
      return SUBSCRIPTION_STATES.EXPIRED;
    case "SUBSCRIPTION_STATE_PENDING":
      return SUBSCRIPTION_STATES.PENDING;
    default:
      return expiryTimeMillis > now ? SUBSCRIPTION_STATES.ACTIVE : SUBSCRIPTION_STATES.EXPIRED;
  }
}

function parseSubscriptionsV2Response(raw, { expectedUid = null, now = Date.now() } = {}) {
  if (!raw || typeof raw !== "object") {
    const err = new Error("Empty response from Google Play Developer API.");
    err.statusCode = 502;
    err.code = "PLAY_EMPTY_RESPONSE";
    throw err;
  }

  const lineItem = Array.isArray(raw.lineItems) && raw.lineItems.length > 0 ? raw.lineItems[0] : null;
  if (!lineItem || !lineItem.productId) {
    const err = new Error("Subscription lineItems missing from Google Play response.");
    err.statusCode = 502;
    err.code = "PLAY_INVALID_RESPONSE";
    throw err;
  }

  const productId = String(lineItem.productId);
  const tier = PRODUCT_TO_TIER[productId];
  if (!tier) {
    const err = new Error(`Unsupported Play subscription productId: ${productId}`);
    err.statusCode = 400;
    err.code = "UNSUPPORTED_PRODUCT";
    throw err;
  }

  const basePlanId = String(lineItem.offerDetails?.basePlanId || "monthly").toLowerCase();
  const billingCycle = basePlanId.includes("year") ? "YEARLY" : "MONTHLY";
  const expiryTimeMillis = lineItem.expiryTime ? Date.parse(lineItem.expiryTime) : 0;
  const startTimeMillis = raw.startTime ? Date.parse(raw.startTime) : now;
  const rawState = String(raw.subscriptionState || "SUBSCRIPTION_STATE_UNSPECIFIED");
  const status = mapPlayV2State(rawState, Number.isFinite(expiryTimeMillis) ? expiryTimeMillis : 0, now);

  const obfuscatedExternalAccountId =
    raw.externalAccountIdentifiers?.obfuscatedExternalAccountId || "";

  if (expectedUid && obfuscatedExternalAccountId && obfuscatedExternalAccountId !== expectedUid) {
    const err = new Error("Purchase token belongs to a different ZeroTrace account.");
    err.statusCode = 403;
    err.code = "ACCOUNT_MISMATCH";
    throw err;
  }

  const autoRenewEnabled = Boolean(lineItem.autoRenewingPlan?.autoRenewEnabled);
  const acknowledged = raw.acknowledgementState === "ACKNOWLEDGEMENT_STATE_ACKNOWLEDGED";
  const isTestPurchase = Boolean(raw.testPurchase);

  return {
    productId,
    tier,
    basePlanId,
    billingCycle,
    offerId: lineItem.offerDetails?.offerId || "",
    rawState,
    status,
    startTimeMillis: Number.isFinite(startTimeMillis) ? startTimeMillis : now,
    expiryTimeMillis: Number.isFinite(expiryTimeMillis) ? expiryTimeMillis : 0,
    autoRenewEnabled,
    acknowledged,
    isTestPurchase,
    obfuscatedExternalAccountId,
    latestOrderId: raw.latestOrderId || "",
    regionCode: raw.regionCode || "",
    cancelReason: raw.canceledStateContext ? Object.keys(raw.canceledStateContext)[0] || "USER_CANCELED" : "",
    linkedPurchaseToken: raw.linkedPurchaseToken || "",
    raw,
  };
}

function createPlayApiClient({
  packageName = ANDROID_PACKAGE_NAME,
  fetchImpl = globalThis.fetch,
  auth = null,
} = {}) {
  const authClient = auth || createPlayAuthClient();

  async function getAccessToken() {
    try {
      const client = await authClient.getClient();
      const tokenResp = await client.getAccessToken();
      const accessToken = typeof tokenResp === "string" ? tokenResp : tokenResp?.token;
      if (!accessToken) {
        throw new Error("Empty Google OAuth access token.");
      }
      return accessToken;
    } catch (e) {
      const err = new Error(
        `Google Play Developer API credentials are not configured: ${e.message || "missing service account"}`
      );
      err.statusCode = 503;
      err.code = "PLAY_API_NOT_CONFIGURED";
      throw err;
    }
  }

  async function verifySubscriptionV2({ purchaseToken, expectedUid = null, now = Date.now() }) {
    if (!purchaseToken || typeof purchaseToken !== "string" || purchaseToken.length < 10) {
      const err = new Error("Invalid purchaseToken.");
      err.statusCode = 400;
      err.code = "INVALID_PURCHASE_TOKEN";
      throw err;
    }
    const accessToken = await getAccessToken();
    const url = `https://androidpublisher.googleapis.com/androidpublisher/v3/applications/${encodeURIComponent(
      packageName
    )}/purchases/subscriptionsv2/tokens/${encodeURIComponent(purchaseToken)}`;

    const resp = await fetchImpl(url, {
      method: "GET",
      headers: {
        Authorization: `Bearer ${accessToken}`,
        Accept: "application/json",
      },
    });

    const data = await resp.json().catch(() => null);
    if (!resp.ok) {
      const msg = data?.error?.message || `Play API HTTP ${resp.status}`;
      const err = new Error(`Google Play verification rejected token: ${msg}`);
      err.statusCode = resp.status === 404 || resp.status === 400 ? 400 : 502;
      err.code = "PLAY_VERIFICATION_FAILED";
      throw err;
    }

    return parseSubscriptionsV2Response(data, { expectedUid, now });
  }

  async function acknowledgeSubscription({ productId, purchaseToken, developerPayload = "" }) {
    const accessToken = await getAccessToken();
    const url = `https://androidpublisher.googleapis.com/androidpublisher/v3/applications/${encodeURIComponent(
      packageName
    )}/purchases/subscriptions/${encodeURIComponent(productId)}/tokens/${encodeURIComponent(
      purchaseToken
    )}:acknowledge`;

    const resp = await fetchImpl(url, {
      method: "POST",
      headers: {
        Authorization: `Bearer ${accessToken}`,
        "Content-Type": "application/json",
      },
      body: JSON.stringify(developerPayload ? { developerPayload } : {}),
    });

    if (!resp.ok) {
      const data = await resp.json().catch(() => null);
      const msg = data?.error?.message || `Acknowledge HTTP ${resp.status}`;
      const err = new Error(`Google Play acknowledge failed: ${msg}`);
      err.statusCode = 502;
      err.code = "PLAY_ACKNOWLEDGE_FAILED";
      throw err;
    }
    return { acknowledged: true };
  }

  return {
    verifySubscriptionV2,
    acknowledgeSubscription,
  };
}

module.exports = {
  mapPlayV2State,
  parseSubscriptionsV2Response,
  createPlayApiClient,
};
