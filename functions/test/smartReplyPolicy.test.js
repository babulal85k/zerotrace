"use strict";

const test = require("node:test");
const assert = require("node:assert/strict");
const {
  SMART_REPLY_STYLES,
  DEFAULT_GEMINI_MODEL,
  validateSmartReplyRequest,
  parseAndSanitizeGeminiResponse,
  generateSmartReplies,
} = require("../smartReplyPolicy");

function createFakeRtdb(initialData = {}) {
  const state = structuredClone(initialData);

  function getAt(pathParts) {
    let cur = state;
    for (const part of pathParts) {
      if (cur == null || typeof cur !== "object") return undefined;
      cur = cur[part];
    }
    return cur;
  }

  function setAt(pathParts, value) {
    if (pathParts.length === 0) return;
    let cur = state;
    for (let i = 0; i < pathParts.length - 1; i++) {
      const part = pathParts[i];
      if (!cur[part] || typeof cur[part] !== "object") {
        cur[part] = {};
      }
      cur = cur[part];
    }
    const last = pathParts[pathParts.length - 1];
    if (value === undefined || value === null) {
      delete cur[last];
    } else {
      cur[last] = structuredClone(value);
    }
  }

  function makeSnap(key, val) {
    return {
      key,
      val: () => (val === undefined ? null : structuredClone(val)),
      exists: () => val !== undefined && val !== null,
    };
  }

  return {
    ref: (pathStr) => {
      const parts = String(pathStr || "").split("/").filter(Boolean);
      const lastKey = parts.length ? parts[parts.length - 1] : null;
      return {
        once: async () => makeSnap(lastKey, getAt(parts)),
        set: async (v) => setAt(parts, v),
        transaction: async (updater) => {
          const cur = getAt(parts);
          const next = updater(cur === undefined ? null : structuredClone(cur));
          if (next !== undefined) {
            setAt(parts, next);
          }
        },
      };
    },
  };
}

function validBody(overrides = {}) {
  return {
    conversationId: "conv_peer1",
    peerId: "peer1",
    style: SMART_REPLY_STYLES.SHORT_NATURAL,
    maxSuggestions: 3,
    recentMessages: [
      { role: "contact", text: "Are we still meeting at 6pm?", timestamp: 1000 },
      { role: "self", text: "Yes, wrapping up here soon.", timestamp: 2000 },
      { role: "contact", text: "Awesome, coffee shop on 5th?", timestamp: 3000 },
    ],
    ...overrides,
  };
}

test("rejects unauthenticated requests", async () => {
  await assert.rejects(
    () =>
      generateSmartReplies({
        db: createFakeRtdb(),
        requesterUid: "",
        body: validBody(),
        apiKey: "test-key",
      }),
    (err) => err.statusCode === 401
  );
});

test("validates message count, length, role, style, and peerId bounds", () => {
  assert.throws(
    () => validateSmartReplyRequest(validBody({ recentMessages: [] })),
    (err) => err.statusCode === 400 && err.code === "EMPTY_CONTEXT"
  );

  const nineMsgs = Array.from({ length: 9 }, (_, idx) => ({
    role: "contact",
    text: `msg ${idx}`,
    timestamp: idx,
  }));
  assert.throws(
    () => validateSmartReplyRequest(validBody({ recentMessages: nineMsgs })),
    (err) => err.statusCode === 400 && err.code === "TOO_MANY_MESSAGES"
  );

  assert.throws(
    () =>
      validateSmartReplyRequest(
        validBody({
          recentMessages: [{ role: "contact", text: "a".repeat(301), timestamp: 1 }],
        })
      ),
    (err) => err.statusCode === 400 && err.code === "MESSAGE_TOO_LONG"
  );

  assert.throws(
    () => validateSmartReplyRequest(validBody({ style: "POETIC" })),
    (err) => err.statusCode === 400 && err.code === "INVALID_STYLE"
  );

  assert.throws(
    () => validateSmartReplyRequest(validBody({ peerId: "bad/peer$id" })),
    (err) => err.statusCode === 400 && err.code === "INVALID_PEER_ID"
  );
});

test("rejects suspended or blocked accounts before calling Gemini", async () => {
  let fetchCalled = false;
  const neverFetch = async () => {
    fetchCalled = true;
    throw new Error("Should not call fetch");
  };

  await assert.rejects(
    () =>
      generateSmartReplies({
        db: createFakeRtdb({
          moderation: { user1: { isSuspended: true, canSendMessages: false } },
        }),
        requesterUid: "user1",
        body: validBody(),
        apiKey: "test-key",
        fetchFn: neverFetch,
      }),
    (err) => err.statusCode === 403 && err.code === "ACCOUNT_RESTRICTED"
  );

  await assert.rejects(
    () =>
      generateSmartReplies({
        db: createFakeRtdb({
          blocks: { peer1: { user1: true } },
        }),
        requesterUid: "user1",
        body: validBody(),
        apiKey: "test-key",
        fetchFn: neverFetch,
      }),
    (err) => err.statusCode === 403 && err.code === "PEER_BLOCKED"
  );

  assert.equal(fetchCalled, false);
});

test("rejects requests with 503 APP_DISABLED when system/config/maintenanceMode is true", async () => {
  let fetchCalled = false;
  await assert.rejects(
    () =>
      generateSmartReplies({
        db: createFakeRtdb({
          system: { config: { maintenanceMode: true } },
        }),
        requesterUid: "user1",
        body: validBody(),
        apiKey: "test-key",
        fetchFn: async () => {
          fetchCalled = true;
          throw new Error("Should not call fetch");
        },
      }),
    (err) => err.statusCode === 503 && err.code === "APP_DISABLED"
  );
  assert.equal(fetchCalled, false);
});

test("rejects requests with 503 FEATURE_DISABLED when system/config/smartRepliesEnabled is false", async () => {
  let fetchCalled = false;
  await assert.rejects(
    () =>
      generateSmartReplies({
        db: createFakeRtdb({
          system: { config: { smartRepliesEnabled: false } },
        }),
        requesterUid: "user1",
        body: validBody(),
        apiKey: "test-key",
        fetchFn: async () => {
          fetchCalled = true;
          throw new Error("Should not call fetch");
        },
      }),
    (err) => err.statusCode === 503 && err.code === "FEATURE_DISABLED"
  );
  assert.equal(fetchCalled, false);
});

test("enforces per-user RTDB rate limits", async () => {
  const db = createFakeRtdb();
  let calls = 0;
  const okFetch = async () => {
    calls += 1;
    return {
      ok: true,
      status: 200,
      json: async () => ({
        candidates: [
          {
            content: {
              parts: [{ text: JSON.stringify({ suggestions: ["Sounds good!", "See you at 6", "On my way"] }) }],
            },
          },
        ],
      }),
    };
  };

  const rateLimitConfig = { maxRequests: 2, windowMs: 60_000 };
  await generateSmartReplies({
    db,
    requesterUid: "user1",
    body: validBody(),
    apiKey: "secret-key",
    fetchFn: okFetch,
    now: 10_000,
    rateLimitConfig,
  });
  await generateSmartReplies({
    db,
    requesterUid: "user1",
    body: validBody(),
    apiKey: "secret-key",
    fetchFn: okFetch,
    now: 11_000,
    rateLimitConfig,
  });

  await assert.rejects(
    () =>
      generateSmartReplies({
        db,
        requesterUid: "user1",
        body: validBody(),
        apiKey: "secret-key",
        fetchFn: okFetch,
        now: 12_000,
        rateLimitConfig,
      }),
    (err) => err.statusCode === 429 && err.code === "RATE_LIMITED"
  );
  assert.equal(calls, 2);
});

test("sends key in header, uses active model, sanitizes suggestions, and never logs content", async () => {
  let capturedUrl = "";
  let capturedHeaders = null;
  const logged = [];
  const origWarn = console.warn;
  console.warn = (...args) => logged.push(args.join(" "));

  try {
    const out = await generateSmartReplies({
      db: createFakeRtdb(),
      requesterUid: "user1",
      body: validBody({ style: SMART_REPLY_STYLES.FRIENDLY }),
      apiKey: "secret-gemini-key",
      fetchFn: async (url, init) => {
        capturedUrl = url;
        capturedHeaders = init.headers;
        return {
          ok: true,
          status: 200,
          json: async () => ({
            candidates: [
              {
                content: {
                  parts: [
                    {
                      text: JSON.stringify({
                        suggestions: [
                          "- Yes, coffee shop works great!",
                          "yes, coffee shop works great!",
                          "  See you there at 6!  ",
                          "Sounds perfect, looking forward to it.",
                        ],
                      }),
                    },
                  ],
                },
              },
            ],
          }),
        };
      },
      now: 50_000,
    });

    assert.ok(capturedUrl.includes(DEFAULT_GEMINI_MODEL));
    assert.ok(!capturedUrl.includes("secret-gemini-key"));
    assert.equal(capturedHeaders["x-goog-api-key"], "secret-gemini-key");
    assert.deepEqual(out.suggestions, [
      "Yes, coffee shop works great!",
      "See you there at 6!",
      "Sounds perfect, looking forward to it.",
    ]);
    assert.equal(out.provider, "firebase-gemini");
    assert.equal(logged.length, 0);
  } finally {
    console.warn = origWarn;
  }
});

test("handles malformed upstream JSON cleanly without logging prompt text", async () => {
  const logged = [];
  const origWarn = console.warn;
  console.warn = (...args) => logged.push(args.join(" "));

  try {
    await assert.rejects(
      () =>
        generateSmartReplies({
          db: createFakeRtdb(),
          requesterUid: "user1",
          body: validBody({
            recentMessages: [{ role: "contact", text: "SENSITIVE_SECRET_TOKEN_XYZ", timestamp: 1 }],
          }),
          apiKey: "secret-key",
          fetchFn: async () => ({
            ok: false,
            status: 500,
          }),
        }),
      (err) => err.statusCode === 502 && err.code === "UPSTREAM_ERROR"
    );

    assert.throws(
      () =>
        parseAndSanitizeGeminiResponse(
          { candidates: [{ content: { parts: [{ text: "not-json" }] } }] },
          3
        ),
      (err) => err.statusCode === 502 && err.code === "INVALID_MODEL_RESPONSE"
    );

    for (const line of logged) {
      assert.equal(line.includes("SENSITIVE_SECRET_TOKEN_XYZ"), false);
    }
  } finally {
    console.warn = origWarn;
  }
});
