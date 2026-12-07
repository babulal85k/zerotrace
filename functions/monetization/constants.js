"use strict";

const SCHEMA_VERSION = 1;
const ANDROID_PACKAGE_NAME = "com.zerotrace.chat";

const TIERS = Object.freeze({
  FREE: "FREE",
  PLUS: "PLUS",
  PRO: "PRO",
  BUSINESS: "BUSINESS",
  ENTERPRISE: "ENTERPRISE",
});

const TIER_RANK = Object.freeze({
  FREE: 0,
  PLUS: 1,
  PRO: 2,
  BUSINESS: 3,
  ENTERPRISE: 4,
});

const PRODUCT_IDS = Object.freeze({
  PLUS: "zerotrace_plus",
  PRO: "zerotrace_pro",
  BUSINESS: "zerotrace_business",
});

const PRODUCT_TO_TIER = Object.freeze({
  zerotrace_plus: TIERS.PLUS,
  zerotrace_pro: TIERS.PRO,
  zerotrace_business: TIERS.BUSINESS,
});

const BASE_PLANS = Object.freeze({
  MONTHLY: "monthly",
  YEARLY: "yearly",
});

const SUBSCRIPTION_STATES = Object.freeze({
  FREE: "FREE",
  ACTIVE: "ACTIVE",
  GRACE_PERIOD: "GRACE_PERIOD",
  ON_HOLD: "ON_HOLD",
  PAUSED: "PAUSED",
  CANCELED_ACTIVE: "CANCELED_ACTIVE",
  EXPIRED: "EXPIRED",
  REVOKED: "REVOKED",
  PENDING: "PENDING",
});

const ENTITLED_STATES = new Set([
  SUBSCRIPTION_STATES.ACTIVE,
  SUBSCRIPTION_STATES.GRACE_PERIOD,
  SUBSCRIPTION_STATES.CANCELED_ACTIVE,
]);

const ADMIN_ROLES = Object.freeze({
  SUPER_ADMIN: "super_admin",
  SUBSCRIPTION_MANAGER: "subscription_manager",
  FINANCE_READONLY: "finance_readonly",
});

const BUSINESS_ROLES = Object.freeze({
  OWNER: "OWNER",
  ADMIN: "ADMIN",
  AGENT: "AGENT",
  ANALYST: "ANALYST",
});

const AD_PLACEMENTS = Object.freeze({
  DISCOVER_PEOPLE: "discoverPeople",
  BUSINESS_DISCOVERY: "businessDiscovery",
});

const BLOCKED_AD_SURFACES = Object.freeze([
  "privateChats",
  "vault",
  "calls",
  "securityDialogs",
  "notificationPreviews",
]);

const DEFAULT_CATALOG_PLANS = Object.freeze([
  {
    planId: "free",
    tier: TIERS.FREE,
    productId: "",
    displayName: "ZeroTrace Free",
    tagline: "Essential encrypted messaging, voice/video calls & basic Vault.",
    sortOrder: 0,
    active: true,
    isEnterpriseReady: false,
    suggestedMonthlyInr: 0,
    suggestedYearlyInr: 0,
    basePlans: [],
    maxDevices: 1,
    storageQuotaMb: 512,
    seatLimit: 1,
    adFree: false,
    features: [
      "Basic messaging",
      "Voice and video calls",
      "Basic Vault",
      "Essential privacy controls",
      "Invite friends",
      "Basic profile and status",
    ],
    schemaVersion: SCHEMA_VERSION,
  },
  {
    planId: "plus",
    tier: TIERS.PLUS,
    productId: PRODUCT_IDS.PLUS,
    displayName: "ZeroTrace Plus",
    tagline: "Ad-free privacy with premium themes, encrypted backup & extra devices.",
    sortOrder: 1,
    active: true,
    isEnterpriseReady: false,
    suggestedMonthlyInr: 79,
    suggestedYearlyInr: 799,
    basePlans: [BASE_PLANS.MONTHLY, BASE_PLANS.YEARLY],
    maxDevices: 3,
    storageQuotaMb: 5120,
    seatLimit: 1,
    adFree: true,
    features: [
      "Ad-free experience",
      "Premium themes & accent customization",
      "Optional encrypted backup",
      "Additional device allowance (up to 3)",
      "Advanced file management",
    ],
    schemaVersion: SCHEMA_VERSION,
  },
  {
    planId: "pro",
    tier: TIERS.PRO,
    productId: PRODUCT_IDS.PRO,
    displayName: "ZeroTrace Pro",
    tagline: "Everything in Plus with higher storage, advanced backup & priority support.",
    sortOrder: 2,
    active: true,
    isEnterpriseReady: false,
    suggestedMonthlyInr: 199,
    suggestedYearlyInr: 1999,
    basePlans: [BASE_PLANS.MONTHLY, BASE_PLANS.YEARLY],
    maxDevices: 5,
    storageQuotaMb: 25600,
    seatLimit: 1,
    adFree: true,
    features: [
      "Everything in Plus (ad-free)",
      "Higher storage quota (25 GB)",
      "Advanced encrypted backup",
      "Premium profile options",
      "Priority support",
    ],
    schemaVersion: SCHEMA_VERSION,
  },
  {
    planId: "business",
    tier: TIERS.BUSINESS,
    productId: PRODUCT_IDS.BUSINESS,
    displayName: "ZeroTrace Business",
    tagline: "Verified business profile, team inbox, automated replies & staff seats.",
    sortOrder: 3,
    active: true,
    isEnterpriseReady: false,
    suggestedMonthlyInr: 499,
    suggestedYearlyInr: 4999,
    basePlans: [BASE_PLANS.MONTHLY, BASE_PLANS.YEARLY],
    maxDevices: 10,
    storageQuotaMb: 102400,
    seatLimit: 10,
    adFree: true,
    features: [
      "Everything in Pro (ad-free)",
      "Verified Business profile & public discovery",
      "Team inbox & customer management",
      "Automated replies",
      "Business analytics",
      "Staff management (up to 10 seats)",
    ],
    schemaVersion: SCHEMA_VERSION,
  },
  {
    planId: "enterprise",
    tier: TIERS.ENTERPRISE,
    productId: "",
    displayName: "ZeroTrace Enterprise",
    tagline: "Future-ready dedicated governance, custom seats & compliance policies.",
    sortOrder: 4,
    active: false,
    isEnterpriseReady: true,
    suggestedMonthlyInr: 0,
    suggestedYearlyInr: 0,
    basePlans: [],
    maxDevices: 50,
    storageQuotaMb: 512000,
    seatLimit: 100,
    adFree: true,
    features: [
      "Custom seat provisioning",
      "Dedicated compliance retention controls",
      "Enterprise SSO & audit stream ready",
    ],
    schemaVersion: SCHEMA_VERSION,
  },
]);

const DEFAULT_AD_CONFIGURATION = Object.freeze({
  configId: "global",
  enabled: false,
  placements: {
    discoverPeople: true,
    businessDiscovery: true,
  },
  blockedSurfaces: [...BLOCKED_AD_SURFACES],
  frequencyCapPerHour: 6,
  minIntervalSeconds: 45,
  adFreeTiers: [TIERS.PLUS, TIERS.PRO, TIERS.BUSINESS, TIERS.ENTERPRISE],
  nonPersonalizedFallback: true,
  requireUmpConsent: true,
  schemaVersion: SCHEMA_VERSION,
});

module.exports = {
  SCHEMA_VERSION,
  ANDROID_PACKAGE_NAME,
  TIERS,
  TIER_RANK,
  PRODUCT_IDS,
  PRODUCT_TO_TIER,
  BASE_PLANS,
  SUBSCRIPTION_STATES,
  ENTITLED_STATES,
  ADMIN_ROLES,
  BUSINESS_ROLES,
  AD_PLACEMENTS,
  BLOCKED_AD_SURFACES,
  DEFAULT_CATALOG_PLANS,
  DEFAULT_AD_CONFIGURATION,
};
