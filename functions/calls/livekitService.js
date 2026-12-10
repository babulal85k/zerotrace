"use strict";

const {
  AccessToken,
  RoomServiceClient,
  TrackSource,
  WebhookReceiver,
} = require("livekit-server-sdk");
const { makeError } = require("../monetization/monetizationService");
const {
  CALL_ROLES,
  DEFAULT_TOKEN_TTL_SECONDS,
  MAX_TOKEN_TTL_SECONDS,
  MIN_TOKEN_TTL_SECONDS,
} = require("./callConstants");

function normalizeWsUrl(rawUrl) {
  const clean = String(rawUrl || "").trim();
  if (!clean) return "";
  if (clean.startsWith("https://")) return `wss://${clean.slice("https://".length)}`;
  if (clean.startsWith("http://")) return `ws://${clean.slice("http://".length)}`;
  return clean;
}

function normalizeHttpUrl(rawUrl) {
  const clean = String(rawUrl || "").trim();
  if (!clean) return "";
  if (clean.startsWith("wss://")) return `https://${clean.slice("wss://".length)}`;
  if (clean.startsWith("ws://")) return `http://${clean.slice("ws://".length)}`;
  return clean;
}

function resolveLiveKitConfig(override = {}) {
  const url = String(override.url || process.env.LIVEKIT_URL || "").trim();
  const apiKey = String(override.apiKey || process.env.LIVEKIT_API_KEY || "").trim();
  const apiSecret = String(override.apiSecret || process.env.LIVEKIT_API_SECRET || "").trim();
  return {
    wsUrl: normalizeWsUrl(url),
    httpUrl: normalizeHttpUrl(url),
    apiKey,
    apiSecret,
    isConfigured: Boolean(url && apiKey && apiSecret),
  };
}

function clampTokenTtlSeconds(requestedTtl) {
  if (requestedTtl === undefined || requestedTtl === null || requestedTtl === "") {
    return DEFAULT_TOKEN_TTL_SECONDS;
  }
  const num = Number(requestedTtl);
  if (!Number.isFinite(num) || num <= 0) {
    throw makeError("Token TTL must be a positive number of seconds.", 400, "INVALID_TOKEN_TTL");
  }
  return Math.max(MIN_TOKEN_TTL_SECONDS, Math.min(MAX_TOKEN_TTL_SECONDS, Math.floor(num)));
}

function buildPublishSources(call, participant) {
  const sources = [];
  const isMod =
    participant.callRole === CALL_ROLES.HOST ||
    participant.callRole === CALL_ROLES.MODERATOR;
  const allowAudio =
    participant.canPublishAudio !== false &&
    call.allowParticipantMic !== false &&
    (!call.hostSpeakingOnly || isMod);
  const allowVideo =
    participant.canPublishVideo !== false &&
    call.allowParticipantCamera !== false;
  const allowScreen =
    participant.canPublishScreen !== false &&
    call.allowParticipantScreenShare !== false &&
    (!call.lockScreenShareToModerators || isMod);

  if (allowAudio) {
    sources.push(TrackSource.MICROPHONE);
  }
  if (allowVideo) {
    sources.push(TrackSource.CAMERA);
  }
  if (allowScreen) {
    sources.push(TrackSource.SCREEN_SHARE);
    sources.push(TrackSource.SCREEN_SHARE_AUDIO);
  }
  return sources;
}

async function createParticipantJwt({
  call,
  participant,
  livekitConfig,
  ttlSeconds,
  now = Date.now(),
}) {
  const cfg = resolveLiveKitConfig(livekitConfig);
  if (!cfg.isConfigured) {
    throw makeError(
      "LiveKit server configuration is missing on backend (LIVEKIT_URL / LIVEKIT_API_KEY / LIVEKIT_API_SECRET).",
      503,
      "LIVEKIT_NOT_CONFIGURED"
    );
  }

  const effectiveTtl = clampTokenTtlSeconds(ttlSeconds);
  const sources = buildPublishSources(call, participant);
  const isMod = participant.callRole === CALL_ROLES.HOST || participant.callRole === CALL_ROLES.MODERATOR;

  const at = new AccessToken(cfg.apiKey, cfg.apiSecret, {
    ttl: effectiveTtl,
    identity: participant.uid,
    name: String(participant.displayName || "ZeroTrace Member").slice(0, 80),
    metadata: JSON.stringify({
      callId: call.callId,
      groupId: call.groupId,
      callRole: participant.callRole,
      tokenVersion: Number(participant.tokenVersion || 1),
      issuedAt: now,
    }),
    attributes: {
      callId: call.callId,
      groupId: call.groupId,
      callRole: participant.callRole,
      tokenVersion: String(participant.tokenVersion || 1),
    },
  });

  at.addGrant({
    roomJoin: true,
    room: call.roomName,
    canPublish: sources.length > 0,
    canPublishSources: sources,
    canSubscribe: true,
    canPublishData: participant.canSendChat !== false,
    roomAdmin: isMod,
  });

  const token = await at.toJwt();
  return {
    token,
    serverUrl: cfg.wsUrl,
    roomName: call.roomName,
    ttlSeconds: effectiveTtl,
    issuedAt: now,
    expiresAt: now + effectiveTtl * 1000,
    tokenVersion: Number(participant.tokenVersion || 1),
    publishSources: sources.map((s) => Number(s)),
  };
}

function createRoomService(livekitConfig, roomServiceFactory = null) {
  const cfg = resolveLiveKitConfig(livekitConfig);
  if (!cfg.isConfigured) return null;
  if (typeof roomServiceFactory === "function") {
    return roomServiceFactory(cfg);
  }
  return new RoomServiceClient(cfg.httpUrl, cfg.apiKey, cfg.apiSecret);
}

async function verifyLiveKitWebhook({ rawBody, authHeader, livekitConfig }) {
  const cfg = resolveLiveKitConfig(livekitConfig);
  if (!cfg.apiKey || !cfg.apiSecret) {
    throw makeError("LiveKit webhook credentials are not configured.", 503, "LIVEKIT_NOT_CONFIGURED");
  }
  const cleanAuth = String(authHeader || "").trim();
  if (!cleanAuth) {
    throw makeError("Missing LiveKit webhook Authorization signature.", 401, "INVALID_WEBHOOK_SIGNATURE");
  }
  const bodyStr = Buffer.isBuffer(rawBody) ? rawBody.toString("utf8") : String(rawBody || "");
  if (!bodyStr.trim()) {
    throw makeError("Empty webhook body.", 400, "INVALID_WEBHOOK_BODY");
  }
  const receiver = new WebhookReceiver(cfg.apiKey, cfg.apiSecret);
  try {
    return await receiver.receive(bodyStr, cleanAuth);
  } catch (err) {
    throw makeError(`Invalid LiveKit webhook signature: ${err?.message || "verification failed"}`, 401, "INVALID_WEBHOOK_SIGNATURE");
  }
}

module.exports = {
  normalizeWsUrl,
  normalizeHttpUrl,
  resolveLiveKitConfig,
  clampTokenTtlSeconds,
  buildPublishSources,
  createParticipantJwt,
  createRoomService,
  verifyLiveKitWebhook,
};
