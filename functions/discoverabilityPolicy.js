"use strict";

const crypto = require("crypto");

const VISIBILITY = Object.freeze({
  EVERYONE: "EVERYONE",
  CONTACTS: "CONTACTS",
  NOBODY: "NOBODY",
});

const CHANNEL = Object.freeze({
  AUTO: "AUTO",
  USERNAME: "USERNAME",
  EMAIL: "EMAIL",
  PHONE: "PHONE",
  CONTACT_DISCOVERY: "CONTACT_DISCOVERY",
});

const DEFAULT_RATE_LIMITS = Object.freeze({
  search: { maxRequests: 25, windowMs: 60_000 },
  contactDiscovery: { maxRequests: 10, windowMs: 60_000 },
  verify: { maxRequests: 40, windowMs: 60_000 },
});

function normalizeVisibility(raw) {
  if (typeof raw !== "string") return VISIBILITY.NOBODY;
  const upper = raw.trim().toUpperCase();
  if (upper === VISIBILITY.EVERYONE || upper === VISIBILITY.CONTACTS || upper === VISIBILITY.NOBODY) {
    return upper;
  }
  return VISIBILITY.NOBODY;
}

/**
 * Normalizes a user's discoverability object with strict fail-closed defaults:
 * - visibility defaults to NOBODY
 * - missing boolean flags default to false
 */
function normalizeDiscoverability(raw) {
  if (!raw || typeof raw !== "object") {
    return {
      visibility: VISIBILITY.NOBODY,
      searchableByUsername: false,
      searchableByEmail: false,
      searchableByPhone: false,
      contactDiscoveryEnabled: false,
    };
  }
  return {
    visibility: normalizeVisibility(raw.visibility),
    searchableByUsername: raw.searchableByUsername === true,
    searchableByEmail: raw.searchableByEmail === true,
    searchableByPhone: raw.searchableByPhone === true,
    contactDiscoveryEnabled: raw.contactDiscoveryEnabled === true,
  };
}

function normalizePhoneDigits(raw) {
  return String(raw || "").replace(/\D/g, "");
}

function normalizeUsername(raw) {
  return String(raw || "")
    .trim()
    .replace(/^@+/, "")
    .toLowerCase();
}

function isValidEmailFormat(value) {
  const clean = String(value || "").trim().toLowerCase();
  if (clean.length < 5 || clean.length > 160) return false;
  const atIdx = clean.indexOf("@");
  if (atIdx <= 0) return false;
  const local = clean.slice(0, atIdx);
  const domain = clean.slice(atIdx + 1);
  if (!local || !domain || domain.startsWith(".") || domain.endsWith(".")) return false;
  return domain.includes(".") && !/\s/.test(clean);
}

/**
 * Classifies and validates an incoming search query to prevent wildcard dumps
 * or low-entropy profile enumeration.
 */
function classifySearchQuery(rawQuery, requestedChannel = CHANNEL.AUTO) {
  const trimmed = String(rawQuery || "").trim();
  const channelUpper = String(requestedChannel || CHANNEL.AUTO).trim().toUpperCase();

  if (!trimmed) {
    return { valid: false, reason: "Query is required." };
  }
  if (trimmed.length > 160) {
    return { valid: false, reason: "Query exceeds maximum length." };
  }

  const digits = normalizePhoneDigits(trimmed);
  const hasOnlyPhoneChars = /^[+\-\s()\d]+$/.test(trimmed);
  const looksLikePhone = digits.length >= 7 && hasOnlyPhoneChars;
  const looksLikeEmail = trimmed.includes("@") && !trimmed.startsWith("@");

  let resolvedChannel;
  if (channelUpper === CHANNEL.EMAIL) {
    if (!isValidEmailFormat(trimmed)) {
      return { valid: false, reason: "Enter a complete email address." };
    }
    resolvedChannel = CHANNEL.EMAIL;
  } else if (channelUpper === CHANNEL.PHONE) {
    if (!looksLikePhone) {
      return { valid: false, reason: "Enter at least 7 phone digits." };
    }
    resolvedChannel = CHANNEL.PHONE;
  } else if (channelUpper === CHANNEL.USERNAME) {
    const uname = normalizeUsername(trimmed);
    if (uname.length < 3 || uname.includes("@")) {
      return { valid: false, reason: "Username must be at least 3 characters." };
    }
    resolvedChannel = CHANNEL.USERNAME;
  } else {
    // AUTO
    if (looksLikeEmail) {
      if (!isValidEmailFormat(trimmed)) {
        return { valid: false, reason: "Enter a complete email address." };
      }
      resolvedChannel = CHANNEL.EMAIL;
    } else if (looksLikePhone) {
      resolvedChannel = CHANNEL.PHONE;
    } else if (hasOnlyPhoneChars && digits.length > 0) {
      return { valid: false, reason: "Enter at least 7 phone digits." };
    } else {
      const uname = normalizeUsername(trimmed);
      if (uname.length < 3) {
        return { valid: false, reason: "Enter at least 3 characters, a valid email, or 7+ phone digits." };
      }
      resolvedChannel = CHANNEL.USERNAME;
    }
  }

  return {
    valid: true,
    channel: resolvedChannel,
    raw: trimmed,
    normalizedEmail: resolvedChannel === CHANNEL.EMAIL ? trimmed.toLowerCase() : null,
    cleanPhone: resolvedChannel === CHANNEL.PHONE ? trimmed.replace(/[\s\-()]/g, "") : null,
    phoneDigits: resolvedChannel === CHANNEL.PHONE ? digits : null,
    phoneLast10: resolvedChannel === CHANNEL.PHONE ? (digits.length >= 10 ? digits.slice(-10) : digits) : null,
    normalizedUsername: resolvedChannel === CHANNEL.USERNAME ? normalizeUsername(trimmed) : null,
    rawNameExact: resolvedChannel === CHANNEL.USERNAME ? trimmed.replace(/^@+/, "").trim() : null,
  };
}

function isMethodEnabled(discoverability, channel) {
  switch (channel) {
    case CHANNEL.USERNAME:
      return discoverability.searchableByUsername === true;
    case CHANNEL.EMAIL:
      return discoverability.searchableByEmail === true;
    case CHANNEL.PHONE:
      return discoverability.searchableByPhone === true;
    case CHANNEL.CONTACT_DISCOVERY:
      return discoverability.contactDiscoveryEnabled === true;
    default:
      return false;
  }
}

/**
 * Authoritative search authorization decision.
 * - NOBODY excludes all discovery regardless of individual method toggles.
 * - EVERYONE allows discovery only if the specific matched channel toggle is true.
 * - CONTACTS allows discovery only if candidate has approved requester as a contact AND channel toggle is true.
 * - Blocking is enforced bidirectionally.
 */
function isUserDiscoverable({
  candidateUid,
  candidateUser,
  requesterUid,
  channel,
  isApprovedContact,
  isBlockedEitherDirection,
}) {
  if (!requesterUid || !candidateUid) return false;
  if (candidateUid === requesterUid) return false;
  if (isBlockedEitherDirection === true) return false;
  if (!candidateUser || typeof candidateUser !== "object") return false;

  const disc = normalizeDiscoverability(candidateUser.discoverability);
  if (disc.visibility === VISIBILITY.NOBODY) {
    return false;
  }
  if (!isMethodEnabled(disc, channel)) {
    return false;
  }
  if (disc.visibility === VISIBILITY.CONTACTS) {
    return isApprovedContact === true;
  }
  if (disc.visibility === VISIBILITY.EVERYONE) {
    return true;
  }
  return false;
}

/**
 * Determines whether requesterUid is authorized to view candidateUid's profile photo
 * based on /avatars/$uid visibility, approved contacts, and bidirectional blocks.
 */
function canViewProfilePhoto({
  avatarNode,
  candidateUid,
  requesterUid,
  isApprovedContact,
  isBlockedEitherDirection,
}) {
  if (!requesterUid || !candidateUid) return false;
  if (isBlockedEitherDirection === true) return false;
  if (!avatarNode || typeof avatarNode !== "object") return false;
  if (typeof avatarNode.photoBase64 !== "string" || !avatarNode.photoBase64.trim()) return false;
  if (candidateUid === requesterUid) return true;

  const vis = normalizeVisibility(avatarNode.visibility);
  if (vis === VISIBILITY.NOBODY) return false;
  if (vis === VISIBILITY.CONTACTS) return isApprovedContact === true;
  if (vis === VISIBILITY.EVERYONE) return true;
  return false;
}

function opaqueAvatarSeed(uid, existingSeed = "") {
  const clean = typeof existingSeed === "string" ? existingSeed.trim() : "";
  if (clean && clean !== uid) {
    return clean;
  }
  const hex = crypto
    .createHash("sha256")
    .update(`zt_avatar_seed:${String(uid || "local")}`, "utf8")
    .digest("hex");
  return `zt_${hex.slice(0, 12)}`;
}

/**
 * Strips all sensitive PII (email, phoneNumber, phoneDigits, phoneLast10, connectId, statusMessage)
 * so search responses never expose phone numbers or email addresses.
 */
function sanitizePublicSearchResult(candidateUid, candidateUser, matchedBy, visibleAvatarBase64 = null) {
  const displayName = typeof candidateUser?.name === "string" && candidateUser.name.trim()
    ? candidateUser.name.trim()
    : "ZeroTrace User";

  const rawUsername = typeof candidateUser?.username === "string" && candidateUser.username.trim()
    ? candidateUser.username.trim().replace(/^@+/, "")
    : (typeof candidateUser?.usernameLower === "string" && candidateUser.usernameLower.trim()
      ? candidateUser.usernameLower.trim()
      : normalizeUsername(displayName));

  const avatarSeed = opaqueAvatarSeed(candidateUid, candidateUser?.avatarSeed);

  const result = {
    uid: candidateUid,
    displayName,
    username: rawUsername,
    avatarSeed,
    matchedBy,
  };
  if (typeof visibleAvatarBase64 === "string" && visibleAvatarBase64.trim()) {
    result.avatarPhotoBase64 = visibleAvatarBase64.trim();
  }
  return result;
}

/**
 * Sliding-window / fixed-window RTDB rate limiter backed by Admin SDK transaction.
 * Works with any RTDB Reference-like object supporting `.transaction(...)` or an in-memory map for unit tests.
 */
async function consumeRateLimit({
  rateLimitRef,
  maxRequests = 25,
  windowMs = 60_000,
  now = Date.now(),
}) {
  let allowed = false;
  let remaining = 0;
  let resetAt = now + windowMs;

  await rateLimitRef.transaction((current) => {
    const record = current && typeof current === "object" ? current : null;
    if (!record || typeof record.windowStart !== "number" || now - record.windowStart >= windowMs) {
      allowed = true;
      remaining = Math.max(0, maxRequests - 1);
      resetAt = now + windowMs;
      return {
        windowStart: now,
        count: 1,
      };
    }

    const currentCount = typeof record.count === "number" ? record.count : 0;
    resetAt = record.windowStart + windowMs;
    if (currentCount >= maxRequests) {
      allowed = false;
      remaining = 0;
      return; // abort commit or keep existing state
    }

    const nextCount = currentCount + 1;
    allowed = true;
    remaining = Math.max(0, maxRequests - nextCount);
    return {
      windowStart: record.windowStart,
      count: nextCount,
    };
  });

  return { allowed, remaining, resetAt };
}

async function assertPeopleSearchEnabled(db) {
  if (!db || typeof db.ref !== "function") return;
  const [disabledSnap, searchEnabledSnap] = await Promise.all([
    db.ref("system/config/maintenanceMode").once("value"),
    db.ref("system/config/peopleSearchEnabled").once("value"),
  ]);
  if (disabledSnap.val() === true) {
    const err = new Error("ZeroTrace is currently disabled by the administrator.");
    err.statusCode = 503;
    err.code = "APP_DISABLED";
    throw err;
  }
  if (searchEnabledSnap.val() === false) {
    const err = new Error("People search & contact discovery are currently disabled by the administrator.");
    err.statusCode = 503;
    err.code = "FEATURE_DISABLED";
    throw err;
  }
}

/**
 * Executes a full discovery search against an RTDB Database-like handle (Admin SDK or test fake).
 */
async function executeDiscoverableSearch({
  db,
  requesterUid,
  rawQuery,
  requestedChannel = CHANNEL.AUTO,
  now = Date.now(),
  maxResults = 10,
}) {
  if (!requesterUid) {
    const err = new Error("Authentication required.");
    err.statusCode = 401;
    throw err;
  }
  await assertPeopleSearchEnabled(db);

  const classified = classifySearchQuery(rawQuery, requestedChannel);
  if (!classified.valid) {
    const err = new Error(classified.reason || "Invalid search query.");
    err.statusCode = 400;
    throw err;
  }

  const rl = await consumeRateLimit({
    rateLimitRef: db.ref(`rateLimits/search/${requesterUid}`),
    maxRequests: DEFAULT_RATE_LIMITS.search.maxRequests,
    windowMs: DEFAULT_RATE_LIMITS.search.windowMs,
    now,
  });

  if (!rl.allowed) {
    const err = new Error("Too many discovery requests. Please wait before searching again.");
    err.statusCode = 429;
    err.rateLimit = rl;
    throw err;
  }

  const usersRef = db.ref("users");
  const candidateMap = new Map();

  async function queryIndex(field, value) {
    if (!value) return;
    const snap = await usersRef.orderByChild(field).equalTo(value).once("value");
    snap.forEach((childSnap) => {
      const uid = childSnap.key || childSnap.child("uid").val();
      if (uid && !candidateMap.has(uid)) {
        candidateMap.set(uid, childSnap.val());
      }
    });
  }

  if (classified.channel === CHANNEL.EMAIL) {
    await queryIndex("email", classified.normalizedEmail);
    await queryIndex("connectId", classified.normalizedEmail);
  } else if (classified.channel === CHANNEL.PHONE) {
    await queryIndex("phoneNumber", classified.cleanPhone);
    await queryIndex("phoneDigits", classified.phoneDigits);
    await queryIndex("phoneLast10", classified.phoneLast10);
    await queryIndex("connectId", classified.cleanPhone);
  } else if (classified.channel === CHANNEL.USERNAME) {
    await queryIndex("usernameLower", classified.normalizedUsername);
    await queryIndex("nameLower", classified.normalizedUsername);
    if (classified.rawNameExact) {
      await queryIndex("name", classified.rawNameExact);
    }
  }

  const results = [];
  for (const [candidateUid, candidateUser] of candidateMap.entries()) {
    if (results.length >= maxResults) break;
    if (candidateUid === requesterUid) continue;

    const [blockedByCandidateSnap, blockedByRequesterSnap, approvedContactSnap, avatarSnap] = await Promise.all([
      db.ref(`blocks/${candidateUid}/${requesterUid}`).once("value"),
      db.ref(`blocks/${requesterUid}/${candidateUid}`).once("value"),
      db.ref(`contacts/${candidateUid}/${requesterUid}`).once("value"),
      db.ref(`avatars/${candidateUid}`).once("value"),
    ]);

    const isBlockedEitherDirection =
      blockedByCandidateSnap.val() === true || blockedByRequesterSnap.val() === true;
    const isApprovedContact = approvedContactSnap.val() === true;

    const allowed = isUserDiscoverable({
      candidateUid,
      candidateUser,
      requesterUid,
      channel: classified.channel,
      isApprovedContact,
      isBlockedEitherDirection,
    });

    if (allowed) {
      const avatarNode = avatarSnap.exists() ? avatarSnap.val() : null;
      const visibleAvatar = canViewProfilePhoto({
        avatarNode,
        candidateUid,
        requesterUid,
        isApprovedContact,
        isBlockedEitherDirection,
      })
        ? avatarNode.photoBase64
        : null;
      results.push(sanitizePublicSearchResult(candidateUid, candidateUser, classified.channel, visibleAvatar));
    }
  }

  return {
    results,
    rateLimit: { remaining: rl.remaining, resetAt: rl.resetAt },
  };
}

/**
 * Executes rate-limited contact-based discovery for a bounded list of email/phone identifiers.
 * Enforces visibility + contactDiscoveryEnabled + CONTACTS relationship + bidirectional blocks,
 * and never echoes back raw phone numbers or email addresses in the result items.
 */
async function executeContactDiscovery({
  db,
  requesterUid,
  identifiers,
  now = Date.now(),
  maxIdentifiers = 50,
  maxResults = 25,
}) {
  if (!requesterUid) {
    const err = new Error("Authentication required.");
    err.statusCode = 401;
    throw err;
  }
  await assertPeopleSearchEnabled(db);
  if (!Array.isArray(identifiers)) {
    const err = new Error("identifiers array is required.");
    err.statusCode = 400;
    throw err;
  }
  if (identifiers.length > maxIdentifiers) {
    const err = new Error(`Too many identifiers in one request (max ${maxIdentifiers}).`);
    err.statusCode = 400;
    throw err;
  }

  const rl = await consumeRateLimit({
    rateLimitRef: db.ref(`rateLimits/contactDiscovery/${requesterUid}`),
    maxRequests: DEFAULT_RATE_LIMITS.contactDiscovery.maxRequests,
    windowMs: DEFAULT_RATE_LIMITS.contactDiscovery.windowMs,
    now,
  });

  if (!rl.allowed) {
    const err = new Error("Contact discovery rate limit exceeded. Please try again shortly.");
    err.statusCode = 429;
    err.rateLimit = rl;
    throw err;
  }

  const usersRef = db.ref("users");
  const candidateMap = new Map();

  for (const item of identifiers) {
    if (!item || typeof item !== "object") continue;
    const type = String(item.type || "").trim().toUpperCase();
    const rawVal = String(item.value || "").trim();
    if (!rawVal) continue;

    if (type === "EMAIL" && isValidEmailFormat(rawVal)) {
      const lower = rawVal.toLowerCase();
      const snap = await usersRef.orderByChild("email").equalTo(lower).once("value");
      snap.forEach((childSnap) => {
        const uid = childSnap.key || childSnap.child("uid").val();
        if (uid && !candidateMap.has(uid)) {
          candidateMap.set(uid, childSnap.val());
        }
      });
    } else if (type === "PHONE") {
      const digits = normalizePhoneDigits(rawVal);
      if (digits.length >= 7) {
        const last10 = digits.length >= 10 ? digits.slice(-10) : digits;
        const field = digits.length >= 10 ? "phoneLast10" : "phoneDigits";
        const snap = await usersRef.orderByChild(field).equalTo(last10).once("value");
        snap.forEach((childSnap) => {
          const uid = childSnap.key || childSnap.child("uid").val();
          if (uid && !candidateMap.has(uid)) {
            candidateMap.set(uid, childSnap.val());
          }
        });
      }
    }
  }

  const results = [];
  for (const [candidateUid, candidateUser] of candidateMap.entries()) {
    if (results.length >= maxResults) break;
    if (candidateUid === requesterUid) continue;

    const [blockedByCandidateSnap, blockedByRequesterSnap, approvedContactSnap, avatarSnap] = await Promise.all([
      db.ref(`blocks/${candidateUid}/${requesterUid}`).once("value"),
      db.ref(`blocks/${requesterUid}/${candidateUid}`).once("value"),
      db.ref(`contacts/${candidateUid}/${requesterUid}`).once("value"),
      db.ref(`avatars/${candidateUid}`).once("value"),
    ]);

    const isBlockedEitherDirection =
      blockedByCandidateSnap.val() === true || blockedByRequesterSnap.val() === true;
    const isApprovedContact = approvedContactSnap.val() === true;

    const allowed = isUserDiscoverable({
      candidateUid,
      candidateUser,
      requesterUid,
      channel: CHANNEL.CONTACT_DISCOVERY,
      isApprovedContact,
      isBlockedEitherDirection,
    });

    if (allowed) {
      const avatarNode = avatarSnap.exists() ? avatarSnap.val() : null;
      const visibleAvatar = canViewProfilePhoto({
        avatarNode,
        candidateUid,
        requesterUid,
        isApprovedContact,
        isBlockedEitherDirection,
      })
        ? avatarNode.photoBase64
        : null;
      results.push(sanitizePublicSearchResult(candidateUid, candidateUser, CHANNEL.CONTACT_DISCOVERY, visibleAvatar));
    }
  }

  return {
    results,
    rateLimit: { remaining: rl.remaining, resetAt: rl.resetAt },
  };
}

/**
 * Re-verifies whether a previously cached target UID is still discoverable by requesterUid
 * via the given channel (preventing stale cached search results from exposing newly hidden/blocked users).
 */
async function verifyTargetDiscoverability({
  db,
  requesterUid,
  targetUid,
  channel = CHANNEL.USERNAME,
  now = Date.now(),
}) {
  if (!requesterUid) {
    const err = new Error("Authentication required.");
    err.statusCode = 401;
    throw err;
  }
  await assertPeopleSearchEnabled(db);
  const cleanTarget = String(targetUid || "").trim();
  if (!cleanTarget) {
    const err = new Error("targetUid is required.");
    err.statusCode = 400;
    throw err;
  }

  const rl = await consumeRateLimit({
    rateLimitRef: db.ref(`rateLimits/verify/${requesterUid}`),
    maxRequests: DEFAULT_RATE_LIMITS.verify.maxRequests,
    windowMs: DEFAULT_RATE_LIMITS.verify.windowMs,
    now,
  });
  if (!rl.allowed) {
    const err = new Error("Too many verification requests.");
    err.statusCode = 429;
    throw err;
  }

  const [userSnap, blockedByTargetSnap, blockedByRequesterSnap, approvedContactSnap, avatarSnap] = await Promise.all([
    db.ref(`users/${cleanTarget}`).once("value"),
    db.ref(`blocks/${cleanTarget}/${requesterUid}`).once("value"),
    db.ref(`blocks/${requesterUid}/${cleanTarget}`).once("value"),
    db.ref(`contacts/${cleanTarget}/${requesterUid}`).once("value"),
    db.ref(`avatars/${cleanTarget}`).once("value"),
  ]);

  if (!userSnap.exists()) {
    return { discoverable: false, profile: null };
  }

  const candidateUser = userSnap.val();
  const resolvedChannel = Object.values(CHANNEL).includes(channel) && channel !== CHANNEL.AUTO
    ? channel
    : CHANNEL.USERNAME;

  const isApprovedContact = approvedContactSnap.val() === true;
  const isBlockedEitherDirection =
    blockedByTargetSnap.val() === true || blockedByRequesterSnap.val() === true;

  const allowed = isUserDiscoverable({
    candidateUid: cleanTarget,
    candidateUser,
    requesterUid,
    channel: resolvedChannel,
    isApprovedContact,
    isBlockedEitherDirection,
  });

  let visibleAvatar = null;
  if (allowed && avatarSnap.exists()) {
    const avatarNode = avatarSnap.val();
    if (canViewProfilePhoto({
      avatarNode,
      candidateUid: cleanTarget,
      requesterUid,
      isApprovedContact,
      isBlockedEitherDirection,
    })) {
      visibleAvatar = avatarNode.photoBase64;
    }
  }

  return {
    discoverable: allowed,
    profile: allowed ? sanitizePublicSearchResult(cleanTarget, candidateUser, resolvedChannel, visibleAvatar) : null,
  };
}

module.exports = {
  VISIBILITY,
  CHANNEL,
  DEFAULT_RATE_LIMITS,
  normalizeVisibility,
  normalizeDiscoverability,
  normalizePhoneDigits,
  normalizeUsername,
  isValidEmailFormat,
  classifySearchQuery,
  isMethodEnabled,
  isUserDiscoverable,
  canViewProfilePhoto,
  opaqueAvatarSeed,
  sanitizePublicSearchResult,
  consumeRateLimit,
  executeDiscoverableSearch,
  executeContactDiscovery,
  verifyTargetDiscoverability,
};
