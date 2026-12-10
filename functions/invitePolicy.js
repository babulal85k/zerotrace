"use strict";

const crypto = require("crypto");
const { canViewProfilePhoto, opaqueAvatarSeed } = require("./discoverabilityPolicy");

const INVITE_STATUS = Object.freeze({
  ACTIVE: "ACTIVE",
  USED: "USED",
  EXPIRED: "EXPIRED",
  REVOKED: "REVOKED",
});

const INVITE_ERROR = Object.freeze({
  INVALID_TOKEN: "INVALID_TOKEN",
  EXPIRED: "EXPIRED",
  REVOKED: "REVOKED",
  USAGE_LIMIT_REACHED: "USAGE_LIMIT_REACHED",
  SELF_INVITE: "SELF_INVITE",
  ALREADY_ACCEPTED: "ALREADY_ACCEPTED",
  DUPLICATE_INVITE: "DUPLICATE_INVITE",
  BLOCKED: "BLOCKED",
  RATE_LIMITED: "RATE_LIMITED",
  UNAUTHORIZED: "UNAUTHORIZED",
});

const INVITE_RATE_LIMITS = Object.freeze({
  create: { maxRequests: 20, windowMs: 60_000 },
  preview: { maxRequests: 30, windowMs: 60_000 },
  accept: { maxRequests: 20, windowMs: 60_000 },
  revoke: { maxRequests: 30, windowMs: 60_000 },
});

const MIN_EXPIRY_MS = 60 * 60 * 1000; // 1 hour
const MAX_EXPIRY_MS = 90 * 24 * 60 * 60 * 1000; // 90 days
const DEFAULT_EXPIRY_MS = 7 * 24 * 60 * 60 * 1000; // 7 days

function sha256Hex(raw) {
  return crypto.createHash("sha256").update(String(raw || ""), "utf8").digest("hex");
}

function isSha256Hex(raw) {
  return typeof raw === "string" && /^[a-f0-9]{64}$/.test(raw);
}

function normalizeToken(raw) {
  const trimmed = String(raw || "").trim();
  if (!trimmed || trimmed.length < 16 || trimmed.length > 128) return null;
  if (!/^[A-Za-z0-9_-]+$/.test(trimmed)) return null;
  return trimmed;
}

function normalizeReferralCode(raw) {
  const cleaned = String(raw || "")
    .trim()
    .toUpperCase()
    .replace(/[^A-Z0-9]/g, "");
  const body = cleaned.startsWith("ZT") && cleaned.length === 10
    ? cleaned.slice(2)
    : cleaned;
  if (!/^[A-Z0-9]{8}$/.test(body)) return null;
  return `ZT-${body.slice(0, 4)}-${body.slice(4, 8)}`;
}

function resolveEffectiveStatus(inviteRecord, now = Date.now()) {
  if (!inviteRecord || typeof inviteRecord !== "object") return INVITE_STATUS.REVOKED;
  if (inviteRecord.status === INVITE_STATUS.REVOKED || (typeof inviteRecord.revokedAt === "number" && inviteRecord.revokedAt > 0)) {
    return INVITE_STATUS.REVOKED;
  }
  const expiresAt = typeof inviteRecord.expiresAt === "number" ? inviteRecord.expiresAt : 0;
  if (expiresAt <= now) {
    return INVITE_STATUS.EXPIRED;
  }
  const usedCount = typeof inviteRecord.usedCount === "number" ? inviteRecord.usedCount : 0;
  const maxUses = typeof inviteRecord.maxUses === "number" ? inviteRecord.maxUses : 1;
  if (usedCount >= maxUses) {
    return INVITE_STATUS.USED;
  }
  return INVITE_STATUS.ACTIVE;
}

async function consumeRateLimit({
  rateLimitRef,
  maxRequests,
  windowMs,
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
      return { windowStart: now, count: 1 };
    }
    const currentCount = typeof record.count === "number" ? record.count : 0;
    resetAt = record.windowStart + windowMs;
    if (currentCount >= maxRequests) {
      allowed = false;
      remaining = 0;
      return;
    }
    const nextCount = currentCount + 1;
    allowed = true;
    remaining = Math.max(0, maxRequests - nextCount);
    return { windowStart: record.windowStart, count: nextCount };
  });

  return { allowed, remaining, resetAt };
}

function createHttpError(statusCode, message, code = INVITE_ERROR.INVALID_TOKEN, extra = {}) {
  const err = new Error(message);
  err.statusCode = statusCode;
  err.code = code;
  Object.assign(err, extra);
  return err;
}

async function assertInvitesEnabled(db) {
  if (!db || typeof db.ref !== "function") return;
  const [disabledSnap, invitesEnabledSnap] = await Promise.all([
    db.ref("system/config/maintenanceMode").once("value"),
    db.ref("system/config/invitesEnabled").once("value"),
  ]);
  if (disabledSnap.val() === true) {
    throw createHttpError(503, "ZeroTrace is currently disabled by the administrator.", "APP_DISABLED");
  }
  if (invitesEnabledSnap.val() === false) {
    throw createHttpError(503, "Invites and referral codes are currently disabled by the administrator.", "FEATURE_DISABLED");
  }
}

async function resolveInviteTokenHash({ db, token, referralCode }) {
  const cleanToken = normalizeToken(token);
  if (cleanToken) {
    return { tokenHash: sha256Hex(cleanToken), viaReferralCode: false };
  }
  const normalizedCode = normalizeReferralCode(referralCode);
  if (normalizedCode) {
    const codeHash = sha256Hex(`ref:${normalizedCode}`);
    const codeSnap = await db.ref(`referralCodes/${codeHash}`).once("value");
    if (!codeSnap.exists()) {
      return { tokenHash: null, viaReferralCode: true };
    }
    const codeVal = codeSnap.val() || {};
    return {
      tokenHash: typeof codeVal.tokenHash === "string" ? codeVal.tokenHash : null,
      viaReferralCode: true,
    };
  }
  return { tokenHash: null, viaReferralCode: false };
}

async function createInvitation({
  db,
  requesterUid,
  inviteId,
  tokenHash,
  referralCodeHash,
  maxUses = 5,
  expiresInMs = DEFAULT_EXPIRY_MS,
  inviterName = "ZeroTrace User",
  inviterUsername = "",
  inviterAvatarSeed = "",
  method = "LINK",
  recipientKeyHash = "",
  replaceDuplicate = false,
  now = Date.now(),
}) {
  if (!requesterUid) {
    throw createHttpError(401, "Authentication required.", INVITE_ERROR.UNAUTHORIZED);
  }
  await assertInvitesEnabled(db);
  if (!inviteId || typeof inviteId !== "string" || inviteId.length > 80) {
    throw createHttpError(400, "Valid inviteId is required.", INVITE_ERROR.INVALID_TOKEN);
  }
  if (!isSha256Hex(tokenHash)) {
    throw createHttpError(400, "Valid SHA-256 tokenHash is required.", INVITE_ERROR.INVALID_TOKEN);
  }
  if (referralCodeHash && !isSha256Hex(referralCodeHash)) {
    throw createHttpError(400, "Invalid referralCodeHash.", INVITE_ERROR.INVALID_TOKEN);
  }

  const rl = await consumeRateLimit({
    rateLimitRef: db.ref(`rateLimits/inviteCreate/${requesterUid}`),
    maxRequests: INVITE_RATE_LIMITS.create.maxRequests,
    windowMs: INVITE_RATE_LIMITS.create.windowMs,
    now,
  });
  if (!rl.allowed) {
    throw createHttpError(429, "Too many invitations created. Please wait a moment.", INVITE_ERROR.RATE_LIMITED, { rateLimit: rl });
  }

  const clampedMaxUses = Math.max(1, Math.min(100, Number(maxUses) || 5));
  const clampedExpiryMs = Math.max(MIN_EXPIRY_MS, Math.min(MAX_EXPIRY_MS, Number(expiresInMs) || DEFAULT_EXPIRY_MS));
  const expiresAt = now + clampedExpiryMs;

  if (recipientKeyHash && isSha256Hex(recipientKeyHash)) {
    const existingRef = db.ref(`userActiveRecipientInvites/${requesterUid}/${recipientKeyHash}`);
    const existingSnap = await existingRef.once("value");
    if (existingSnap.exists()) {
      const existingData = existingSnap.val() || {};
      const existingInviteId = existingData.inviteId;
      const existingTokenHash = existingData.tokenHash;
      if (existingInviteId && existingTokenHash) {
        const existingTokenSnap = await db.ref(`inviteTokens/${existingTokenHash}`).once("value");
        const existingTokenVal = existingTokenSnap.exists() ? existingTokenSnap.val() : null;
        if (existingTokenVal && resolveEffectiveStatus(existingTokenVal, now) === INVITE_STATUS.ACTIVE) {
          if (!replaceDuplicate) {
            throw createHttpError(
              409,
              "An active invitation already exists for this contact.",
              INVITE_ERROR.DUPLICATE_INVITE,
              { existingInviteId }
            );
          }
          await revokeInvitation({ db, requesterUid, inviteId: existingInviteId, now, skipRateLimit: true });
        }
      }
    }
  }

  const safeName = String(inviterName || "ZeroTrace User").trim().slice(0, 80) || "ZeroTrace User";
  const safeUsername = String(inviterUsername || "").trim().replace(/^@+/, "").slice(0, 64);
  const safeAvatarSeed = opaqueAvatarSeed(requesterUid, inviterAvatarSeed).slice(0, 128);

  const tokenRecord = {
    inviteId,
    tokenHash,
    referralCodeHash: referralCodeHash || "",
    inviterUid: requesterUid,
    inviterName: safeName,
    inviterUsername: safeUsername,
    inviterAvatarSeed: safeAvatarSeed,
    maxUses: clampedMaxUses,
    usedCount: 0,
    createdAt: now,
    expiresAt,
    revokedAt: 0,
    lastUsedAt: 0,
    status: INVITE_STATUS.ACTIVE,
  };

  const updates = {};
  updates[`inviteTokens/${tokenHash}`] = tokenRecord;
  if (referralCodeHash) {
    updates[`referralCodes/${referralCodeHash}`] = {
      inviteId,
      tokenHash,
      codeHash: referralCodeHash,
      inviterUid: requesterUid,
      inviterName: safeName,
      inviterUsername: safeUsername,
      inviterAvatarSeed: safeAvatarSeed,
      maxUses: clampedMaxUses,
      usedCount: 0,
      createdAt: now,
      expiresAt,
      revokedAt: 0,
      status: INVITE_STATUS.ACTIVE,
    };
  }
  updates[`userInvites/${requesterUid}/${inviteId}`] = {
    inviteId,
    tokenHash,
    referralCodeHash: referralCodeHash || "",
    method: String(method || "LINK").slice(0, 32),
    recipientKeyHash: recipientKeyHash && isSha256Hex(recipientKeyHash) ? recipientKeyHash : "",
    maxUses: clampedMaxUses,
    usedCount: 0,
    createdAt: now,
    expiresAt,
    revokedAt: 0,
    lastUsedAt: 0,
    status: INVITE_STATUS.ACTIVE,
  };
  if (recipientKeyHash && isSha256Hex(recipientKeyHash)) {
    updates[`userActiveRecipientInvites/${requesterUid}/${recipientKeyHash}`] = {
      inviteId,
      tokenHash,
      createdAt: now,
      expiresAt,
    };
  }

  await db.ref().update(updates);

  return {
    inviteId,
    status: INVITE_STATUS.ACTIVE,
    maxUses: clampedMaxUses,
    usedCount: 0,
    createdAt: now,
    expiresAt,
  };
}

async function previewInvitation({
  db,
  requesterUid,
  token = "",
  referralCode = "",
  now = Date.now(),
}) {
  if (!requesterUid) {
    throw createHttpError(401, "Authentication required.", INVITE_ERROR.UNAUTHORIZED);
  }
  await assertInvitesEnabled(db);
  await assertInvitesEnabled(db);

  const rl = await consumeRateLimit({
    rateLimitRef: db.ref(`rateLimits/invitePreview/${requesterUid}`),
    maxRequests: INVITE_RATE_LIMITS.preview.maxRequests,
    windowMs: INVITE_RATE_LIMITS.preview.windowMs,
    now,
  });
  if (!rl.allowed) {
    throw createHttpError(429, "Too many invitation checks. Please wait a moment.", INVITE_ERROR.RATE_LIMITED, { rateLimit: rl });
  }

  const { tokenHash } = await resolveInviteTokenHash({ db, token, referralCode });
  if (!tokenHash) {
    throw createHttpError(404, "Invitation not found or invalid.", INVITE_ERROR.INVALID_TOKEN);
  }

  const snap = await db.ref(`inviteTokens/${tokenHash}`).once("value");
  if (!snap.exists()) {
    throw createHttpError(404, "Invitation not found or invalid.", INVITE_ERROR.INVALID_TOKEN);
  }

  const record = snap.val() || {};
  const inviterUid = String(record.inviterUid || "");
  if (!inviterUid) {
    throw createHttpError(404, "Invitation not found or invalid.", INVITE_ERROR.INVALID_TOKEN);
  }

  const [blockedByInviterSnap, blockedByRequesterSnap, approvedContactSnap, redemptionSnap, avatarSnap] =
    await Promise.all([
      db.ref(`blocks/${inviterUid}/${requesterUid}`).once("value"),
      db.ref(`blocks/${requesterUid}/${inviterUid}`).once("value"),
      db.ref(`contacts/${requesterUid}/${inviterUid}`).once("value"),
      db.ref(`inviteUserRedemptions/${requesterUid}/${record.inviteId}`).once("value"),
      db.ref(`avatars/${inviterUid}`).once("value"),
    ]);

  const isBlockedEitherDirection =
    blockedByInviterSnap.val() === true || blockedByRequesterSnap.val() === true;
  if (isBlockedEitherDirection) {
    throw createHttpError(403, "This invitation is unavailable.", INVITE_ERROR.BLOCKED);
  }

  const effectiveStatus = resolveEffectiveStatus(record, now);
  const maxUses = typeof record.maxUses === "number" ? record.maxUses : 1;
  const usedCount = typeof record.usedCount === "number" ? record.usedCount : 0;
  const remainingUses = Math.max(0, maxUses - usedCount);
  const alreadyConnected = approvedContactSnap.val() === true;
  const alreadyAcceptedByMe = redemptionSnap.exists();
  const isSelfInvite = inviterUid === requesterUid;

  const avatarNode = avatarSnap.exists() ? avatarSnap.val() : null;
  const visibleAvatar = canViewProfilePhoto({
    avatarNode,
    candidateUid: inviterUid,
    requesterUid,
    isApprovedContact: alreadyConnected,
    isBlockedEitherDirection: false,
  })
    ? avatarNode.photoBase64
    : null;

  return {
    inviteId: record.inviteId,
    inviterUid,
    inviterName: record.inviterName || "ZeroTrace User",
    inviterUsername: record.inviterUsername || "",
    inviterAvatarSeed: opaqueAvatarSeed(inviterUid, record.inviterAvatarSeed),
    inviterAvatarPhotoBase64: visibleAvatar,
    status: effectiveStatus,
    expiresAt: record.expiresAt || 0,
    remainingUses,
    maxUses,
    alreadyConnected,
    alreadyAcceptedByMe,
    isSelfInvite,
  };
}

async function acceptInvitation({
  db,
  requesterUid,
  accepterName = "ZeroTrace User",
  token = "",
  referralCode = "",
  now = Date.now(),
}) {
  if (!requesterUid) {
    throw createHttpError(401, "Authentication required.", INVITE_ERROR.UNAUTHORIZED);
  }
  await assertInvitesEnabled(db);
  await assertInvitesEnabled(db);

  const rl = await consumeRateLimit({
    rateLimitRef: db.ref(`rateLimits/inviteAccept/${requesterUid}`),
    maxRequests: INVITE_RATE_LIMITS.accept.maxRequests,
    windowMs: INVITE_RATE_LIMITS.accept.windowMs,
    now,
  });
  if (!rl.allowed) {
    throw createHttpError(429, "Too many invitation requests. Please wait a moment.", INVITE_ERROR.RATE_LIMITED, { rateLimit: rl });
  }

  const { tokenHash } = await resolveInviteTokenHash({ db, token, referralCode });
  if (!tokenHash) {
    throw createHttpError(404, "Invitation not found or invalid.", INVITE_ERROR.INVALID_TOKEN);
  }

  const tokenRef = db.ref(`inviteTokens/${tokenHash}`);
  const initialSnap = await tokenRef.once("value");
  if (!initialSnap.exists()) {
    throw createHttpError(404, "Invitation not found or invalid.", INVITE_ERROR.INVALID_TOKEN);
  }

  const initialRecord = initialSnap.val() || {};
  const inviterUid = String(initialRecord.inviterUid || "");
  const inviteId = String(initialRecord.inviteId || "");
  if (!inviterUid || !inviteId) {
    throw createHttpError(404, "Invitation not found or invalid.", INVITE_ERROR.INVALID_TOKEN);
  }
  if (inviterUid === requesterUid) {
    throw createHttpError(400, "You cannot accept your own invitation.", INVITE_ERROR.SELF_INVITE);
  }

  const [blockedByInviterSnap, blockedByRequesterSnap, redemptionSnap] = await Promise.all([
    db.ref(`blocks/${inviterUid}/${requesterUid}`).once("value"),
    db.ref(`blocks/${requesterUid}/${inviterUid}`).once("value"),
    db.ref(`inviteUserRedemptions/${requesterUid}/${inviteId}`).once("value"),
  ]);

  if (blockedByInviterSnap.val() === true || blockedByRequesterSnap.val() === true) {
    throw createHttpError(403, "This invitation cannot be accepted.", INVITE_ERROR.BLOCKED);
  }
  if (redemptionSnap.exists()) {
    throw createHttpError(409, "You have already accepted this invitation.", INVITE_ERROR.ALREADY_ACCEPTED);
  }

  let failureReason = null;
  let updatedRecord = null;

  await tokenRef.transaction((current) => {
    if (!current || typeof current !== "object") {
      failureReason = INVITE_ERROR.INVALID_TOKEN;
      return;
    }
    const status = resolveEffectiveStatus(current, now);
    if (status === INVITE_STATUS.REVOKED) {
      failureReason = INVITE_ERROR.REVOKED;
      return;
    }
    if (status === INVITE_STATUS.EXPIRED) {
      failureReason = INVITE_ERROR.EXPIRED;
      return;
    }
    if (status === INVITE_STATUS.USED) {
      failureReason = INVITE_ERROR.USAGE_LIMIT_REACHED;
      return;
    }

    const nextUsed = (typeof current.usedCount === "number" ? current.usedCount : 0) + 1;
    const maxUses = typeof current.maxUses === "number" ? current.maxUses : 1;
    const nextStatus = nextUsed >= maxUses ? INVITE_STATUS.USED : INVITE_STATUS.ACTIVE;
    const next = Object.assign({}, current, {
      usedCount: nextUsed,
      lastUsedAt: now,
      status: nextStatus,
    });
    updatedRecord = next;
    return next;
  });

  if (failureReason || !updatedRecord) {
    switch (failureReason) {
      case INVITE_ERROR.REVOKED:
        throw createHttpError(410, "This invitation was revoked by the sender.", INVITE_ERROR.REVOKED);
      case INVITE_ERROR.EXPIRED:
        throw createHttpError(410, "This invitation has expired.", INVITE_ERROR.EXPIRED);
      case INVITE_ERROR.USAGE_LIMIT_REACHED:
        throw createHttpError(410, "This invitation has reached its usage limit.", INVITE_ERROR.USAGE_LIMIT_REACHED);
      default:
        throw createHttpError(404, "Invitation not found or invalid.", INVITE_ERROR.INVALID_TOKEN);
    }
  }

  const safeAccepterName = String(accepterName || "ZeroTrace User").trim().slice(0, 80) || "ZeroTrace User";
  const updates = {};
  updates[`inviteUserRedemptions/${requesterUid}/${inviteId}`] = {
    inviteId,
    inviterUid,
    acceptedAt: now,
  };
  updates[`inviteClaims/${inviterUid}/${inviteId}/${requesterUid}`] = {
    inviteId,
    inviterUid,
    accepterUid: requesterUid,
    accepterName: safeAccepterName,
    tokenHash,
    acceptedAt: now,
  };
  updates[`userInvites/${inviterUid}/${inviteId}/usedCount`] = updatedRecord.usedCount;
  updates[`userInvites/${inviterUid}/${inviteId}/lastUsedAt`] = now;
  updates[`userInvites/${inviterUid}/${inviteId}/status`] = updatedRecord.status;
  if (updatedRecord.referralCodeHash) {
    updates[`referralCodes/${updatedRecord.referralCodeHash}/usedCount`] = updatedRecord.usedCount;
    updates[`referralCodes/${updatedRecord.referralCodeHash}/status`] = updatedRecord.status;
  }
  // Connect approved contacts bidirectionally WITHOUT creating any conversation or message.
  updates[`contacts/${requesterUid}/${inviterUid}`] = true;
  updates[`contacts/${inviterUid}/${requesterUid}`] = true;

  await db.ref().update(updates);

  const avatarSnap = await db.ref(`avatars/${inviterUid}`).once("value");
  const avatarNode = avatarSnap.exists() ? avatarSnap.val() : null;
  const visibleAvatar = canViewProfilePhoto({
    avatarNode,
    candidateUid: inviterUid,
    requesterUid,
    isApprovedContact: true,
    isBlockedEitherDirection: false,
  })
    ? avatarNode.photoBase64
    : null;

  return {
    accepted: true,
    inviteId,
    inviter: {
      uid: inviterUid,
      displayName: updatedRecord.inviterName || "ZeroTrace User",
      username: updatedRecord.inviterUsername || "",
      avatarSeed: opaqueAvatarSeed(inviterUid, updatedRecord.inviterAvatarSeed),
      avatarPhotoBase64: visibleAvatar,
    },
    usedCount: updatedRecord.usedCount,
    maxUses: updatedRecord.maxUses,
    status: updatedRecord.status,
  };
}

async function revokeInvitation({
  db,
  requesterUid,
  inviteId,
  now = Date.now(),
  skipRateLimit = false,
}) {
  if (!requesterUid) {
    throw createHttpError(401, "Authentication required.", INVITE_ERROR.UNAUTHORIZED);
  }
  await assertInvitesEnabled(db);
  if (!inviteId || typeof inviteId !== "string") {
    throw createHttpError(400, "inviteId is required.", INVITE_ERROR.INVALID_TOKEN);
  }

  if (!skipRateLimit) {
    const rl = await consumeRateLimit({
      rateLimitRef: db.ref(`rateLimits/inviteRevoke/${requesterUid}`),
      maxRequests: INVITE_RATE_LIMITS.revoke.maxRequests,
      windowMs: INVITE_RATE_LIMITS.revoke.windowMs,
      now,
    });
    if (!rl.allowed) {
      throw createHttpError(429, "Too many requests. Please wait a moment.", INVITE_ERROR.RATE_LIMITED, { rateLimit: rl });
    }
  }

  const userInviteRef = db.ref(`userInvites/${requesterUid}/${inviteId}`);
  const snap = await userInviteRef.once("value");
  if (!snap.exists()) {
    throw createHttpError(404, "Invitation not found.", INVITE_ERROR.INVALID_TOKEN);
  }

  const data = snap.val() || {};
  const updates = {};
  updates[`userInvites/${requesterUid}/${inviteId}/status`] = INVITE_STATUS.REVOKED;
  updates[`userInvites/${requesterUid}/${inviteId}/revokedAt`] = now;
  if (data.tokenHash) {
    updates[`inviteTokens/${data.tokenHash}/status`] = INVITE_STATUS.REVOKED;
    updates[`inviteTokens/${data.tokenHash}/revokedAt`] = now;
  }
  if (data.referralCodeHash) {
    updates[`referralCodes/${data.referralCodeHash}/status`] = INVITE_STATUS.REVOKED;
    updates[`referralCodes/${data.referralCodeHash}/revokedAt`] = now;
  }
  if (data.recipientKeyHash) {
    updates[`userActiveRecipientInvites/${requesterUid}/${data.recipientKeyHash}`] = null;
  }

  await db.ref().update(updates);
  return { revoked: true, inviteId, revokedAt: now };
}

module.exports = {
  INVITE_STATUS,
  INVITE_ERROR,
  INVITE_RATE_LIMITS,
  DEFAULT_EXPIRY_MS,
  sha256Hex,
  isSha256Hex,
  normalizeToken,
  normalizeReferralCode,
  resolveEffectiveStatus,
  createInvitation,
  previewInvitation,
  acceptInvitation,
  revokeInvitation,
};
