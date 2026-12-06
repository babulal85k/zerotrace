"use strict";

const test = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const path = require("node:path");
const { initializeTestEnvironment, assertFails, assertSucceeds } = require("@firebase/rules-unit-testing");

const PROJECT_ID = "connect-cd680";
const RULES_PATH = path.resolve(__dirname, "../../database.rules.json");

function parseHostPort(envVar, fallbackHost, fallbackPort) {
  const raw = process.env[envVar];
  if (!raw) return { host: fallbackHost, port: fallbackPort };
  const [host, portStr] = raw.split(":");
  return { host: host || fallbackHost, port: Number(portStr) || fallbackPort };
}

test("Firebase RTDB Security Rules & Cloud Functions Emulator integration", async (t) => {
  const dbHostPort = parseHostPort("FIREBASE_DATABASE_EMULATOR_HOST", "127.0.0.1", 9000);
  const functionsHost = process.env.FUNCTIONS_EMULATOR_HOST || "127.0.0.1:5001";
  const authHost = process.env.FIREBASE_AUTH_EMULATOR_HOST || "127.0.0.1:9099";
  delete process.env.FIREBASE_DATABASE_EMULATOR_HOST;
  const rules = fs.readFileSync(RULES_PATH, "utf8");

  const testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    database: {
      host: dbHostPort.host,
      port: dbHostPort.port,
      rules,
    },
  });

  t.after(async () => {
    await testEnv.cleanup();
  });

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const adminDb = ctx.database();
    await adminDb.ref().set({
      users: {
        alice: {
          uid: "alice",
          name: "Alice",
          nameLower: "alice",
          username: "alice_sec",
          usernameLower: "alice_sec",
          email: "alice@example.com",
          phoneNumber: "+15551112222",
          phoneDigits: "15551112222",
          phoneLast10: "5551112222",
          connectId: "alice@example.com",
          avatarSeed: "alice_seed",
          discoverability: {
            visibility: "EVERYONE",
            searchableByUsername: true,
            searchableByEmail: false,
            searchableByPhone: false,
            contactDiscoveryEnabled: false,
          },
        },
        bob: {
          uid: "bob",
          name: "Bob",
          nameLower: "bob",
          username: "bob_priv",
          usernameLower: "bob_priv",
          email: "bob@example.com",
          phoneNumber: "+15553334444",
          phoneDigits: "15553334444",
          phoneLast10: "5553334444",
          connectId: "bob@example.com",
          avatarSeed: "bob_seed",
          discoverability: {
            visibility: "NOBODY",
            searchableByUsername: true,
            searchableByEmail: true,
            searchableByPhone: true,
            contactDiscoveryEnabled: true,
          },
        },
      },
      rateLimits: {
        search: {
          alice: { windowStart: Date.now(), count: 1 },
        },
      },
    });
  });

  const aliceDb = testEnv.authenticatedContext("alice").database();
  const bobDb = testEnv.authenticatedContext("bob").database();
  const unauthDb = testEnv.unauthenticatedContext().database();

  // 1. Prevent unauthorized profile enumeration & direct /users RTDB reads
  await assertFails(unauthDb.ref("users").get());
  await assertFails(unauthDb.ref("users/alice").get());
  await assertFails(aliceDb.ref("users").get());
  await assertFails(aliceDb.ref("users/bob").get());
  await assertFails(
    aliceDb.ref("users").orderByChild("email").equalTo("bob@example.com").get()
  );
  await assertFails(
    aliceDb.ref("users").orderByChild("phoneNumber").equalTo("+15553334444").get()
  );

  // User CAN read/write their own user record and discoverability
  await assertSucceeds(aliceDb.ref("users/alice").get());
  await assertSucceeds(
    aliceDb.ref("users/alice/discoverability").set({
      visibility: "CONTACTS",
      searchableByUsername: true,
      searchableByEmail: false,
      searchableByPhone: false,
      contactDiscoveryEnabled: false,
    })
  );

  // Invalid visibility enum must be rejected by RTDB rules
  await assertFails(
    aliceDb.ref("users/alice/discoverability/visibility").set("INVALID_MODE")
  );

  // 2. Blocks & contacts are strictly private per owner; rateLimits cannot be tampered with by clients
  await assertSucceeds(aliceDb.ref("blocks/alice/bob").set(true));
  await assertFails(bobDb.ref("blocks/alice").get());
  await assertFails(bobDb.ref("blocks/alice/bob").remove());
  await assertSucceeds(bobDb.ref("contacts/bob/alice").set(true));
  await assertFails(aliceDb.ref("contacts/bob").get());
  await assertFails(aliceDb.ref("rateLimits/search/alice").remove());
  await assertFails(aliceDb.ref("rateLimits/search/alice").set(null));

  // 3. Blocked sender cannot push transit message to blocker
  await assertFails(
    bobDb.ref("transit/alice/msg_blocked").set({
      id: "msg_blocked",
      conversationId: "conv_bob",
      senderId: "bob",
      receiverId: "alice",
      content: "blocked test",
      type: "TEXT",
      timestamp: Date.now(),
    })
  );

  // 4. Existing unblocked conversation works even when recipient has visibility = NOBODY!
  await assertSucceeds(
    aliceDb.ref("transit/bob/msg_existing_chat").set({
      id: "msg_existing_chat",
      conversationId: "conv_alice",
      senderId: "alice",
      receiverId: "bob",
      content: "hello existing chat",
      type: "TEXT",
      timestamp: Date.now(),
    })
  );

  // 5. Real HTTP Cloud Functions emulator tests
  const fnBaseUrl = `http://${functionsHost}/${PROJECT_ID}/asia-southeast1`;

  async function createEmulatorUserAndToken(email) {
    const signUpRes = await fetch(
      `http://${authHost}/identitytoolkit.googleapis.com/v1/accounts:signUp?key=fake-api-key`,
      {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ email, password: "Password123!", returnSecureToken: true }),
      }
    );
    const data = await signUpRes.json();
    if (data.idToken) return { idToken: data.idToken, uid: data.localId };
    const signInRes = await fetch(
      `http://${authHost}/identitytoolkit.googleapis.com/v1/accounts:signInWithPassword?key=fake-api-key`,
      {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ email, password: "Password123!", returnSecureToken: true }),
      }
    );
    const signInData = await signInRes.json();
    return { idToken: signInData.idToken, uid: signInData.localId };
  }

  const requesterUser = await createEmulatorUserAndToken("charlie@example.com");
  const rateLimitUser = await createEmulatorUserAndToken("ratelimit@example.com");
  const bobUser = await createEmulatorUserAndToken("bob_fn@example.com");
  const requesterToken = requesterUser.idToken;
  const requesterUid = requesterUser.uid;
  const bobToken = bobUser.idToken;
  assert.ok(requesterToken && requesterUid, "Expected Auth emulator ID token");

  // Unauthenticated request to Cloud Function must return 401
  const unauthFnRes = await fetch(`${fnBaseUrl}/searchDiscoverableUsers`, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ query: "alice_sec", channel: "USERNAME" }),
  });
  assert.equal(unauthFnRes.status, 401);

  // Reset alice to EVERYONE + username/phone/contact discovery enabled, email disabled
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const adminDb = ctx.database();
    await adminDb.ref("blocks/alice").remove();
    await adminDb.ref("users/alice/discoverability").set({
      visibility: "EVERYONE",
      searchableByUsername: true,
      searchableByEmail: false,
      searchableByPhone: true,
      contactDiscoveryEnabled: true,
    });
  });

  // Search by username & phone succeed and strip PII
  const fnHitRes = await fetch(`${fnBaseUrl}/searchDiscoverableUsers`, {
    method: "POST",
    headers: {
      "Content-Type": "application/json",
      Authorization: `Bearer ${requesterToken}`,
    },
    body: JSON.stringify({ query: "alice_sec", channel: "USERNAME" }),
  });
  assert.equal(fnHitRes.status, 200);
  assert.match(fnHitRes.headers.get("cache-control") || "", /no-store/);
  const fnHitJson = await fnHitRes.json();
  assert.equal(fnHitJson.results.length, 1);
  assert.equal(fnHitJson.results[0].uid, "alice");
  assert.equal("email" in fnHitJson.results[0], false);
  assert.equal("phoneNumber" in fnHitJson.results[0], false);

  const fnPhoneHit = await fetch(`${fnBaseUrl}/searchDiscoverableUsers`, {
    method: "POST",
    headers: {
      "Content-Type": "application/json",
      Authorization: `Bearer ${requesterToken}`,
    },
    body: JSON.stringify({ query: "+1 555-111-2222", channel: "PHONE" }),
  });
  assert.equal(fnPhoneHit.status, 200);
  const fnPhoneJson = await fnPhoneHit.json();
  assert.equal(fnPhoneJson.results.length, 1);
  assert.equal("phoneNumber" in fnPhoneJson.results[0], false);

  // Search by email is rejected by policy because searchableByEmail=false
  const fnEmailDenied = await fetch(`${fnBaseUrl}/searchDiscoverableUsers`, {
    method: "POST",
    headers: {
      "Content-Type": "application/json",
      Authorization: `Bearer ${requesterToken}`,
    },
    body: JSON.stringify({ query: "alice@example.com", channel: "EMAIL" }),
  });
  assert.equal(fnEmailDenied.status, 200);
  assert.equal((await fnEmailDenied.json()).results.length, 0);

  // CONTACTS-only enforcement: non-contact rejected -> approved contact allowed -> blocked excluded
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.database().ref("users/alice/discoverability/visibility").set("CONTACTS");
  });

  const contactsStrangerRes = await fetch(`${fnBaseUrl}/searchDiscoverableUsers`, {
    method: "POST",
    headers: {
      "Content-Type": "application/json",
      Authorization: `Bearer ${requesterToken}`,
    },
    body: JSON.stringify({ query: "alice_sec", channel: "USERNAME" }),
  });
  assert.equal((await contactsStrangerRes.json()).results.length, 0);

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.database().ref(`contacts/alice/${requesterUid}`).set(true);
  });

  const contactsApprovedRes = await fetch(`${fnBaseUrl}/searchDiscoverableUsers`, {
    method: "POST",
    headers: {
      "Content-Type": "application/json",
      Authorization: `Bearer ${requesterToken}`,
    },
    body: JSON.stringify({ query: "alice_sec", channel: "USERNAME" }),
  });
  assert.equal((await contactsApprovedRes.json()).results.length, 1);

  // Bidirectional block overrides approved contact & EVERYONE
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.database().ref(`blocks/alice/${requesterUid}`).set(true);
  });
  const blockedRes = await fetch(`${fnBaseUrl}/searchDiscoverableUsers`, {
    method: "POST",
    headers: {
      "Content-Type": "application/json",
      Authorization: `Bearer ${requesterToken}`,
    },
    body: JSON.stringify({ query: "alice_sec", channel: "USERNAME" }),
  });
  assert.equal((await blockedRes.json()).results.length, 0);

  // Unblock and verify contact discovery + cache verification
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const adminDb = ctx.database();
    await adminDb.ref(`blocks/alice/${requesterUid}`).remove();
    await adminDb.ref("users/alice/discoverability/visibility").set("EVERYONE");
  });

  const fnContacts = await fetch(`${fnBaseUrl}/discoverContacts`, {
    method: "POST",
    headers: {
      "Content-Type": "application/json",
      Authorization: `Bearer ${requesterToken}`,
    },
    body: JSON.stringify({
      identifiers: [
        { type: "EMAIL", value: "alice@example.com" },
        { type: "EMAIL", value: "bob@example.com" },
      ],
    }),
  });
  assert.equal(fnContacts.status, 200);
  const fnContactsJson = await fnContacts.json();
  assert.equal(fnContactsJson.results.length, 1);
  assert.equal(fnContactsJson.results[0].uid, "alice");
  assert.equal("email" in fnContactsJson.results[0], false);

  // Verify stale cache invalidation after privacy change
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.database().ref("users/alice/discoverability/visibility").set("NOBODY");
  });
  const verifyAfterHide = await fetch(`${fnBaseUrl}/verifyDiscoverableTarget`, {
    method: "POST",
    headers: {
      "Content-Type": "application/json",
      Authorization: `Bearer ${requesterToken}`,
    },
    body: JSON.stringify({ targetUid: "alice", channel: "USERNAME" }),
  });
  assert.equal(verifyAfterHide.status, 200);
  assert.equal((await verifyAfterHide.json()).discoverable, false);

  // Search for bob_priv (NOBODY) returns empty
  const fnNobody = await fetch(`${fnBaseUrl}/searchDiscoverableUsers`, {
    method: "POST",
    headers: {
      "Content-Type": "application/json",
      Authorization: `Bearer ${bobToken}`,
    },
    body: JSON.stringify({ query: "bob_priv", channel: "USERNAME" }),
  });
  assert.equal(fnNobody.status, 200);
  assert.equal((await fnNobody.json()).results.length, 0);

  // Rate limiting returns HTTP 429 after 25 requests in window
  let got429 = false;
  for (let i = 0; i < 27; i++) {
    const rlRes = await fetch(`${fnBaseUrl}/searchDiscoverableUsers`, {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
        Authorization: `Bearer ${rateLimitUser.idToken}`,
      },
      body: JSON.stringify({ query: "bob_priv", channel: "USERNAME" }),
    });
    if (rlRes.status === 429) {
      got429 = true;
      break;
    }
    assert.equal(rlRes.status, 200);
  }
  assert.equal(got429, true, "Expected HTTP 429 rate-limit response");

  // 6. RTDB /avatars visibility rules: EVERYONE, CONTACTS, NOBODY, and bidirectional blocks
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const adminDb = ctx.database();
    await adminDb.ref("blocks/alice").remove();
    await adminDb.ref("blocks/bob").remove();
    await adminDb.ref("contacts/alice").remove();
  });

  // Alice writes avatar with CONTACTS visibility
  await assertSucceeds(
    aliceDb.ref("avatars/alice").set({
      visibility: "CONTACTS",
      photoBase64: "YWxpY2VfcGhvdG8=",
      updatedAt: Date.now(),
    })
  );
  // Bob cannot overwrite Alice's avatar or write invalid visibility
  await assertFails(
    bobDb.ref("avatars/alice").set({
      visibility: "EVERYONE",
      photoBase64: "hacked",
      updatedAt: Date.now(),
    })
  );
  await assertFails(
    aliceDb.ref("avatars/alice/visibility").set("INVALID")
  );
  // Bob is NOT in Alice's contacts -> read denied
  await assertFails(bobDb.ref("avatars/alice").get());

  // Add Bob to Alice's contacts -> read succeeds
  await assertSucceeds(aliceDb.ref("contacts/alice/bob").set(true));
  await assertSucceeds(bobDb.ref("avatars/alice").get());

  // Blocking Bob immediately denies avatar read even while in contacts
  await assertSucceeds(aliceDb.ref("blocks/alice/bob").set(true));
  await assertFails(bobDb.ref("avatars/alice").get());

  // Unblock, switch to NOBODY -> read denied; switch to EVERYONE -> stranger can read
  await assertSucceeds(aliceDb.ref("blocks/alice/bob").remove());
  await assertSucceeds(aliceDb.ref("contacts/alice/bob").remove());
  await assertSucceeds(aliceDb.ref("avatars/alice/visibility").set("NOBODY"));
  await assertFails(bobDb.ref("avatars/alice").get());

  await assertSucceeds(aliceDb.ref("avatars/alice/visibility").set("EVERYONE"));
  await assertSucceeds(bobDb.ref("avatars/alice").get());
  await assertFails(unauthDb.ref("avatars/alice").get());
});
