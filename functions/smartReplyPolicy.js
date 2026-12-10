"use strict";

const { consumeRateLimit } = require("./discoverabilityPolicy");

const SMART_REPLY_STYLES = Object.freeze({
  SHORT_NATURAL: "SHORT_NATURAL",
  FRIENDLY: "FRIENDLY",
  PROFESSIONAL: "PROFESSIONAL",
  DETAILED: "DETAILED",
});

const DEFAULT_GEMINI_MODEL = process.env.GEMINI_MODEL || "gemini-2.5-flash-lite";

const SMART_REPLY_LIMITS = Object.freeze({
  maxMessages: 8,
  maxMessageChars: 300,
  maxTotalChars: 2000,
  maxSuggestions: 3,
  maxSuggestionChars: 240,
});

const SMART_REPLY_RATE_LIMIT = Object.freeze({
  maxRequests: 20,
  windowMs: 10 * 60_000,
});

function createHttpError(message, statusCode, code) {
  const err = new Error(message);
  err.statusCode = statusCode;
  if (code) err.code = code;
  return err;
}

function sanitizeRtdbSegment(raw) {
  return String(raw || "").trim().replace(/[.#$\[\]/]/g, "_");
}

function isValidRtdbKey(raw) {
  const clean = String(raw || "").trim();
  return clean.length > 0 && clean.length <= 160 && !/[.#$\[\]/]/.test(clean);
}

function normalizeStyle(rawStyle) {
  const key = String(rawStyle || SMART_REPLY_STYLES.SHORT_NATURAL).trim().toUpperCase();
  if (Object.prototype.hasOwnProperty.call(SMART_REPLY_STYLES, key)) {
    return SMART_REPLY_STYLES[key];
  }
  return null;
}

function validateSmartReplyRequest(body) {
  if (!body || typeof body !== "object") {
    throw createHttpError("Request body must be a JSON object.", 400, "INVALID_REQUEST");
  }

  const conversationId = String(body.conversationId || "").trim();
  if (!conversationId || conversationId.length > 160) {
    throw createHttpError("Valid conversationId is required.", 400, "INVALID_CONVERSATION_ID");
  }

  const peerId = String(body.peerId || "").trim();
  if (!isValidRtdbKey(peerId)) {
    throw createHttpError("Valid peerId is required.", 400, "INVALID_PEER_ID");
  }

  const style = normalizeStyle(body.style);
  if (!style) {
    throw createHttpError("Unsupported smart reply style.", 400, "INVALID_STYLE");
  }

  const rawMax = Number.isInteger(body.maxSuggestions)
    ? body.maxSuggestions
    : Number.parseInt(String(body.maxSuggestions ?? 3), 10);
  const maxSuggestions = Number.isFinite(rawMax)
    ? Math.min(SMART_REPLY_LIMITS.maxSuggestions, Math.max(1, rawMax))
    : SMART_REPLY_LIMITS.maxSuggestions;

  if (!Array.isArray(body.recentMessages) || body.recentMessages.length === 0) {
    throw createHttpError("At least one recent text message is required.", 400, "EMPTY_CONTEXT");
  }
  if (body.recentMessages.length > SMART_REPLY_LIMITS.maxMessages) {
    throw createHttpError(
      `recentMessages cannot exceed ${SMART_REPLY_LIMITS.maxMessages} items.`,
      400,
      "TOO_MANY_MESSAGES"
    );
  }

  let totalChars = 0;
  const recentMessages = [];
  for (const item of body.recentMessages) {
    if (!item || typeof item !== "object") {
      throw createHttpError("Each context message must be an object.", 400, "INVALID_MESSAGE");
    }
    const role = String(item.role || "").trim().toLowerCase();
    if (role !== "self" && role !== "contact") {
      throw createHttpError("Message role must be 'self' or 'contact'.", 400, "INVALID_ROLE");
    }
    const cleanText = String(item.text || "").replace(/\s+/g, " ").trim();
    if (!cleanText) {
      throw createHttpError("Context message text cannot be empty.", 400, "EMPTY_MESSAGE");
    }
    if (cleanText.length > SMART_REPLY_LIMITS.maxMessageChars) {
      throw createHttpError(
        `Context message exceeds ${SMART_REPLY_LIMITS.maxMessageChars} characters.`,
        400,
        "MESSAGE_TOO_LONG"
      );
    }
    totalChars += cleanText.length;
    if (totalChars > SMART_REPLY_LIMITS.maxTotalChars) {
      throw createHttpError(
        `Total context exceeds ${SMART_REPLY_LIMITS.maxTotalChars} characters.`,
        400,
        "CONTEXT_TOO_LARGE"
      );
    }
    recentMessages.push({
      role,
      text: cleanText,
      timestamp: typeof item.timestamp === "number" && Number.isFinite(item.timestamp) ? item.timestamp : 0,
    });
  }

  return {
    conversationId,
    peerId,
    style,
    maxSuggestions,
    recentMessages,
  };
}

function styleInstructionFor(style) {
  switch (style) {
    case SMART_REPLY_STYLES.FRIENDLY:
      return "Warm, approachable, natural conversational tone.";
    case SMART_REPLY_STYLES.PROFESSIONAL:
      return "Polite, clear, concise, workplace-appropriate tone.";
    case SMART_REPLY_STYLES.DETAILED:
      return "Thoughtful, complete 1-2 sentence reply addressing the message clearly.";
    case SMART_REPLY_STYLES.SHORT_NATURAL:
    default:
      return "Very short, natural everyday chat reply (typically 3 to 14 words).";
  }
}

function buildGeminiRequestBody({ style, maxSuggestions, recentMessages }) {
  const transcriptLines = recentMessages.map((msg) => {
    const speaker = msg.role === "self" ? "Me" : "Contact";
    return `${speaker}: ${msg.text}`;
  });

  const userPrompt = [
    `Generate ${maxSuggestions} distinct reply options that "Me" can send next to "Contact".`,
    `Style requirement: ${styleInstructionFor(style)}`,
    "Rules:",
    "- Plain text only (no markdown, no bullet prefixes, no surrounding quotation marks).",
    "- Keep each suggestion concise, safe, and directly relevant to the latest messages.",
    "- Do not invent private facts, links, phone numbers, or commitments not implied by context.",
    "",
    "Recent messages (oldest to newest):",
    ...transcriptLines,
  ].join("\n");

  return {
    systemInstruction: {
      parts: [
        {
          text: "You generate optional, user-reviewed chat reply suggestions for a private messaging app. Output strictly valid JSON matching the requested schema.",
        },
      ],
    },
    contents: [
      {
        role: "user",
        parts: [{ text: userPrompt }],
      },
    ],
    generationConfig: {
      temperature: 0.5,
      maxOutputTokens: 256,
      responseMimeType: "application/json",
      responseSchema: {
        type: "OBJECT",
        properties: {
          suggestions: {
            type: "ARRAY",
            items: { type: "STRING" },
          },
        },
        required: ["suggestions"],
      },
    },
  };
}

function parseAndSanitizeGeminiResponse(geminiJson, maxSuggestions) {
  const candidate = geminiJson?.candidates?.[0];
  const rawText = candidate?.content?.parts
    ?.map((p) => (typeof p?.text === "string" ? p.text : ""))
    .join("")
    .trim();

  if (!rawText) {
    throw createHttpError("Smart reply model returned an empty response.", 502, "EMPTY_MODEL_RESPONSE");
  }

  let parsed;
  try {
    parsed = JSON.parse(rawText);
  } catch (_err) {
    throw createHttpError("Smart reply model returned malformed JSON.", 502, "INVALID_MODEL_RESPONSE");
  }

  const rawList = Array.isArray(parsed?.suggestions) ? parsed.suggestions : [];
  const seen = new Set();
  const cleanSuggestions = [];
  for (const entry of rawList) {
    if (typeof entry !== "string") continue;
    const normalized = entry
      .replace(/^[\-\*\d\.\)\s]+(?=\S)/, "")
      .replace(/\s+/g, " ")
      .trim()
      .slice(0, SMART_REPLY_LIMITS.maxSuggestionChars);
    if (!normalized) continue;
    const dedupeKey = normalized.toLowerCase();
    if (seen.has(dedupeKey)) continue;
    seen.add(dedupeKey);
    cleanSuggestions.push(normalized);
    if (cleanSuggestions.length >= maxSuggestions) break;
  }

  if (cleanSuggestions.length === 0) {
    throw createHttpError("Smart reply model produced no usable suggestions.", 502, "NO_USABLE_SUGGESTIONS");
  }

  return cleanSuggestions;
}

async function generateSmartReplies({
  db,
  requesterUid,
  body,
  apiKey,
  model = DEFAULT_GEMINI_MODEL,
  fetchFn = globalThis.fetch,
  now = Date.now(),
  rateLimitConfig = SMART_REPLY_RATE_LIMIT,
}) {
  if (!requesterUid || typeof requesterUid !== "string") {
    throw createHttpError("Authentication required.", 401, "UNAUTHENTICATED");
  }

  const validated = validateSmartReplyRequest(body);

  // Enforce app-wide kill switch, feature switch, moderation & block checks without leaking chat content
  const safeUid = sanitizeRtdbSegment(requesterUid);
  const [sysDisabledSnap, featureEnabledSnap, modSnap, blockedByPeerSnap, blockedPeerSnap] = await Promise.all([
    db.ref("system/config/maintenanceMode").once("value"),
    db.ref("system/config/smartRepliesEnabled").once("value"),
    db.ref(`moderation/${safeUid}`).once("value"),
    db.ref(`blocks/${validated.peerId}/${safeUid}`).once("value"),
    db.ref(`blocks/${safeUid}/${validated.peerId}`).once("value"),
  ]);

  if (sysDisabledSnap.val() === true) {
    throw createHttpError("ZeroTrace is currently disabled by the administrator.", 503, "APP_DISABLED");
  }
  if (featureEnabledSnap.val() === false) {
    throw createHttpError("AI Smart Replies are currently disabled by the administrator.", 503, "FEATURE_DISABLED");
  }
  const moderation = modSnap.exists() ? modSnap.val() : null;
  if (moderation && (moderation.isSuspended === true || moderation.canSendMessages === false)) {
    throw createHttpError("Account is currently restricted from sending messages.", 403, "ACCOUNT_RESTRICTED");
  }
  if (blockedByPeerSnap.val() === true || blockedPeerSnap.val() === true) {
    throw createHttpError("Smart replies are unavailable for blocked contacts.", 403, "PEER_BLOCKED");
  }

  const rl = await consumeRateLimit({
    rateLimitRef: db.ref(`rateLimits/smartReply/${safeUid}`),
    maxRequests: rateLimitConfig.maxRequests,
    windowMs: rateLimitConfig.windowMs,
    now,
  });
  if (!rl.allowed) {
    const err = createHttpError(
      "Smart reply rate limit reached. Please wait a few minutes before retrying.",
      429,
      "RATE_LIMITED"
    );
    err.rateLimit = rl;
    throw err;
  }

  const cleanKey = String(apiKey || "").trim();
  if (!cleanKey) {
    throw createHttpError("Smart Reply service is not configured.", 503, "AI_NOT_CONFIGURED");
  }
  if (typeof fetchFn !== "function") {
    throw createHttpError("HTTP transport unavailable.", 500, "FETCH_UNAVAILABLE");
  }

  const resolvedModel = String(model || DEFAULT_GEMINI_MODEL).trim() || DEFAULT_GEMINI_MODEL;
  const endpoint = `https://generativelanguage.googleapis.com/v1beta/models/${encodeURIComponent(
    resolvedModel
  )}:generateContent`;
  const geminiPayload = buildGeminiRequestBody(validated);

  let response;
  try {
    response = await fetchFn(endpoint, {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
        "x-goog-api-key": cleanKey,
      },
      body: JSON.stringify(geminiPayload),
    });
  } catch (_networkErr) {
    // Never log prompts, conversation IDs, or chat content
    console.warn("[smartReply] Upstream Gemini network request failed.");
    throw createHttpError("Unable to reach AI Smart Reply service.", 503, "UPSTREAM_UNREACHABLE");
  }

  if (!response || !response.ok) {
    const status = response ? response.status : 0;
    console.warn(`[smartReply] Upstream Gemini rejected request with status=${status}`);
    if (status === 429) {
      throw createHttpError("AI service is temporarily busy. Please try again shortly.", 429, "UPSTREAM_RATE_LIMITED");
    }
    throw createHttpError("Smart Reply generation failed upstream.", 502, "UPSTREAM_ERROR");
  }

  let geminiJson;
  try {
    geminiJson = await response.json();
  } catch (_jsonErr) {
    throw createHttpError("Invalid JSON payload from AI provider.", 502, "UPSTREAM_INVALID_JSON");
  }

  const suggestions = parseAndSanitizeGeminiResponse(geminiJson, validated.maxSuggestions);

  return {
    suggestions,
    model: resolvedModel,
    provider: "firebase-gemini",
    generatedAt: now,
    rateLimit: {
      remaining: rl.remaining,
      resetAt: rl.resetAt,
    },
  };
}

module.exports = {
  SMART_REPLY_STYLES,
  DEFAULT_GEMINI_MODEL,
  SMART_REPLY_LIMITS,
  SMART_REPLY_RATE_LIMIT,
  validateSmartReplyRequest,
  buildGeminiRequestBody,
  parseAndSanitizeGeminiResponse,
  generateSmartReplies,
};
