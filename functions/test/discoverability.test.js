"use strict";

const test = require("node:test");
const assert = require("node:assert/strict");
const {
  VISIBILITY,
  CHANNEL,
  DEFAULT_RATE_LIMITS,
  normalizeDiscoverability,
  classifySearchQuery,
  isUserDiscoverable,
  canViewProfilePhoto,
  sanitizePublicSearchResult,
  executeDiscoverableSearch,
  executeContactDiscovery,
  verifyTargetDiscoverability,
} = require("../discoverabilityPolicy");

/**
 * Minimal in-memory RTDB mock supporting nested paths, orderByChild().equalTo(),
 * once("value"), and transaction(...) so backend logic runs deterministically.
 */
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
      child: (childKey) => makeSnap(childKey, val && typeof val === "object" ? val[childKey] : undefined),
      forEach: (cb) => {
        if (!val || typeof val !== "object") return;
        for (const [k, v] of Object.entries(val)) {
          cb(makeSnap(k, v));
        }
      },
    };
  }

  function ref(pathStr) {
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
      orderByChild: (field) => ({
        equalTo: (targetVal) => ({
          once: async () => {
            const parent = getAt(parts);
            const matched = {};
            if (parent && typeof parent === "object") {
              for (const [k, v] of Object.entries(parent)) {
                if (v && typeof v === "object" && v[field] === targetVal) {
                  matched[k] = v;
                }
              }
            }
            return makeSnap(lastKey, matched);
          },
        }),
      }),
    };
  }

  return { ref, _state: state };
}

function makeUsersFixture() {
  return {
    users: {
      uid_requester: {
        uid: "uid_requester",
        name: "Requester One",
        nameLower: "requester one",
        username: "requester",
        usernameLower: "requester",
        email: "requester@zerotrace.app",
        phoneNumber: "+15550000001",
        phoneDigits: "15550000001",
        phoneLast10: "5550000001",
        connectId: "requester@zerotrace.app",
        avatarSeed: "req_seed",
        discoverability: {
          visibility: "NOBODY",
          searchableByUsername: false,
          searchableByEmail: false,
          searchableByPhone: false,
          contactDiscoveryEnabled: false,
        },
      },
      uid_public_all: {
        uid: "uid_public_all",
        name: "Alice Public",
        nameLower: "alice public",
        username: "alice_pub",
        usernameLower: "alice_pub",
        email: "alice@zerotrace.app",
        phoneNumber: "+15551112222",
        phoneDigits: "15551112222",
        phoneLast10: "5551112222",
        connectId: "alice@zerotrace.app",
        avatarSeed: "alice_seed",
        discoverability: {
          visibility: "EVERYONE",
          searchableByUsername: true,
          searchableByEmail: true,
          searchableByPhone: true,
          contactDiscoveryEnabled: true,
        },
      },
      uid_contacts_only: {
        uid: "uid_contacts_only",
        name: "Bob Contacts",
        nameLower: "bob contacts",
        username: "bob_contacts",
        usernameLower: "bob_contacts",
        email: "bob@zerotrace.app",
        phoneNumber: "+15553334444",
        phoneDigits: "15553334444",
        phoneLast10: "5553334444",
        connectId: "bob@zerotrace.app",
        avatarSeed: "bob_seed",
        discoverability: {
          visibility: "CONTACTS",
          searchableByUsername: true,
          searchableByEmail: true,
          searchableByPhone: true,
          contactDiscoveryEnabled: true,
        },
      },
      uid_nobody: {
        uid: "uid_nobody",
        name: "Charlie Hidden",
        nameLower: "charlie hidden",
        username: "charlie_hidden",
        usernameLower: "charlie_hidden",
        email: "charlie@zerotrace.app",
        phoneNumber: "+15556667777",
        phoneDigits: "15556667777",
        phoneLast10: "5556667777",
        connectId: "charlie@zerotrace.app",
        avatarSeed: "charlie_seed",
        discoverability: {
          visibility: "NOBODY",
          searchableByUsername: true, // Even if true, NOBODY must block everything!
          searchableByEmail: true,
          searchableByPhone: true,
          contactDiscoveryEnabled: true,
        },
      },
      uid_default_new: {
        uid: "uid_default_new",
        name: "New User",
        nameLower: "new user",
        username: "new_user",
        usernameLower: "new_user",
        email: "newuser@zerotrace.app",
        phoneNumber: "+15558889999",
        phoneDigits: "15558889999",
        phoneLast10: "5558889999",
        connectId: "newuser@zerotrace.app",
        avatarSeed: "new_seed",
        // Missing discoverability must fail closed to NOBODY
      },
      uid_restricted_methods: {
        uid: "uid_restricted_methods",
        name: "Dana UsernameOnly",
        nameLower: "dana usernameonly",
        username: "dana_uname",
        usernameLower: "dana_uname",
        email: "dana@zerotrace.app",
        phoneNumber: "+15559990000",
        phoneDigits: "15559990000",
        phoneLast10: "5559990000",
        connectId: "dana@zerotrace.app",
        avatarSeed: "dana_seed",
        discoverability: {
          visibility: "EVERYONE",
          searchableByUsername: true,
          searchableByEmail: false,
          searchableByPhone: false,
          contactDiscoveryEnabled: false,
        },
      },
    },
    contacts: {
      uid_contacts_only: {
        uid_approved_friend: true,
      },
    },
    blocks: {},
  };
}

test("1. Fail-closed defaults & query classification reject enumeration attempts", () => {
  const emptyDisc = normalizeDiscoverability(undefined);
  assert.equal(emptyDisc.visibility, VISIBILITY.NOBODY);
  assert.equal(emptyDisc.searchableByUsername, false);
  assert.equal(emptyDisc.searchableByEmail, false);
  assert.equal(emptyDisc.searchableByPhone, false);
  assert.equal(emptyDisc.contactDiscoveryEnabled, false);

  assert.equal(classifySearchQuery("").valid, false);
  assert.equal(classifySearchQuery("a").valid, false);
  assert.equal(classifySearchQuery("ab").valid, false);
  assert.equal(classifySearchQuery("123456").valid, false);
  assert.equal(classifySearchQuery("bad@domain").valid, false);
  assert.equal(classifySearchQuery("alice_pub").channel, CHANNEL.USERNAME);
  assert.equal(classifySearchQuery("alice@zerotrace.app").channel, CHANNEL.EMAIL);
  assert.equal(classifySearchQuery("+1 555-111-2222").channel, CHANNEL.PHONE);
});

test("2. Public (EVERYONE) discovery works and strips email/phone PII", async () => {
  const db = createFakeRtdb(makeUsersFixture());
  const res = await executeDiscoverableSearch({
    db,
    requesterUid: "uid_requester",
    rawQuery: "alice@zerotrace.app",
  });

  assert.equal(res.results.length, 1);
  const hit = res.results[0];
  assert.equal(hit.uid, "uid_public_all");
  assert.equal(hit.displayName, "Alice Public");
  assert.equal(hit.username, "alice_pub");
  assert.equal(hit.matchedBy, "EMAIL");
  // Critical: NO email or phoneNumber in public search output
  assert.equal("email" in hit, false);
  assert.equal("phoneNumber" in hit, false);
  assert.equal("phoneDigits" in hit, false);
  assert.equal("connectId" in hit, false);
});

test("3. Contacts-only (CONTACTS) discovery requires approved contact relationship", async () => {
  const db = createFakeRtdb(makeUsersFixture());

  // Stranger cannot discover Bob
  const strangerRes = await executeDiscoverableSearch({
    db,
    requesterUid: "uid_requester",
    rawQuery: "bob_contacts",
  });
  assert.equal(strangerRes.results.length, 0);

  // Approved contact CAN discover Bob
  const friendRes = await executeDiscoverableSearch({
    db,
    requesterUid: "uid_approved_friend",
    rawQuery: "bob_contacts",
  });
  assert.equal(friendRes.results.length, 1);
  assert.equal(friendRes.results[0].uid, "uid_contacts_only");
});

test("4. Private (NOBODY) and missing discoverability exclude account from ALL search methods", async () => {
  const db = createFakeRtdb(makeUsersFixture());

  for (const q of ["charlie_hidden", "charlie@zerotrace.app", "+15556667777", "new_user", "newuser@zerotrace.app"]) {
    const res = await executeDiscoverableSearch({
      db,
      requesterUid: "uid_requester",
      rawQuery: q,
    });
    assert.equal(res.results.length, 0, `Expected 0 results for ${q}`);
  }

  // Contact-based discovery also excludes NOBODY even with contactDiscoveryEnabled=true
  const contactDisc = await executeContactDiscovery({
    db,
    requesterUid: "uid_requester",
    identifiers: [
      { type: "EMAIL", value: "charlie@zerotrace.app" },
      { type: "PHONE", value: "+15556667777" },
      { type: "EMAIL", value: "alice@zerotrace.app" },
    ],
  });
  assert.equal(contactDisc.results.length, 1);
  assert.equal(contactDisc.results[0].uid, "uid_public_all");
});

test("5. Independent method restrictions (username vs email vs phone vs contact discovery)", async () => {
  const db = createFakeRtdb(makeUsersFixture());

  const byUsername = await executeDiscoverableSearch({
    db,
    requesterUid: "uid_requester",
    rawQuery: "dana_uname",
    requestedChannel: CHANNEL.USERNAME,
  });
  assert.equal(byUsername.results.length, 1);
  assert.equal(byUsername.results[0].uid, "uid_restricted_methods");

  const byEmail = await executeDiscoverableSearch({
    db,
    requesterUid: "uid_requester",
    rawQuery: "dana@zerotrace.app",
    requestedChannel: CHANNEL.EMAIL,
  });
  assert.equal(byEmail.results.length, 0);

  const byPhone = await executeDiscoverableSearch({
    db,
    requesterUid: "uid_requester",
    rawQuery: "+15559990000",
    requestedChannel: CHANNEL.PHONE,
  });
  assert.equal(byPhone.results.length, 0);

  const byContacts = await executeContactDiscovery({
    db,
    requesterUid: "uid_requester",
    identifiers: [{ type: "EMAIL", value: "dana@zerotrace.app" }],
  });
  assert.equal(byContacts.results.length, 0);

  // Also test disabling username while enabling email
  await db.ref("users/uid_restricted_methods/discoverability").set({
    visibility: "EVERYONE",
    searchableByUsername: false,
    searchableByEmail: true,
    searchableByPhone: false,
    contactDiscoveryEnabled: false,
  });

  const byUsernameDisabled = await executeDiscoverableSearch({
    db,
    requesterUid: "uid_requester",
    rawQuery: "dana_uname",
    requestedChannel: CHANNEL.USERNAME,
  });
  assert.equal(byUsernameDisabled.results.length, 0);

  const byEmailEnabled = await executeDiscoverableSearch({
    db,
    requesterUid: "uid_requester",
    rawQuery: "dana@zerotrace.app",
    requestedChannel: CHANNEL.EMAIL,
  });
  assert.equal(byEmailEnabled.results.length, 1);
});

test("6. Bidirectional account blocking excludes both directions even for EVERYONE or CONTACTS", async () => {
  const fixture = makeUsersFixture();
  fixture.blocks = {
    uid_public_all: { uid_requester: true },
    uid_requester: { uid_contacts_only: true },
  };
  fixture.contacts.uid_contacts_only.uid_requester = true; // Even if approved contact!
  const db = createFakeRtdb(fixture);

  const candidateBlockedRequester = await executeDiscoverableSearch({
    db,
    requesterUid: "uid_requester",
    rawQuery: "alice_pub",
  });
  assert.equal(candidateBlockedRequester.results.length, 0);

  const requesterBlockedCandidate = await executeDiscoverableSearch({
    db,
    requesterUid: "uid_requester",
    rawQuery: "bob_contacts",
  });
  assert.equal(requesterBlockedCandidate.results.length, 0);
});

test("7. Privacy change invalidates stale cached search results on re-verification", async () => {
  const db = createFakeRtdb(makeUsersFixture());

  // Step A: Alice is initially discoverable
  const initialSearch = await executeDiscoverableSearch({
    db,
    requesterUid: "uid_requester",
    rawQuery: "alice_pub",
  });
  assert.equal(initialSearch.results.length, 1);

  const checkBefore = await verifyTargetDiscoverability({
    db,
    requesterUid: "uid_requester",
    targetUid: "uid_public_all",
    channel: CHANNEL.USERNAME,
  });
  assert.equal(checkBefore.discoverable, true);

  // Step B: Alice switches visibility to NOBODY while client still holds initialSearch in UI memory
  await db.ref("users/uid_public_all/discoverability/visibility").set("NOBODY");

  const checkAfter = await verifyTargetDiscoverability({
    db,
    requesterUid: "uid_requester",
    targetUid: "uid_public_all",
    channel: CHANNEL.USERNAME,
  });
  assert.equal(checkAfter.discoverable, false);
  assert.equal(checkAfter.profile, null);

  const freshSearch = await executeDiscoverableSearch({
    db,
    requesterUid: "uid_requester",
    rawQuery: "alice_pub",
  });
  assert.equal(freshSearch.results.length, 0);
});

test("8. Unauthorized requests (missing auth) and rate limiting are enforced", async () => {
  const db = createFakeRtdb(makeUsersFixture());

  await assert.rejects(
    () => executeDiscoverableSearch({ db, requesterUid: "", rawQuery: "alice_pub" }),
    (err) => err.statusCode === 401
  );

  await assert.rejects(
    () => executeContactDiscovery({ db, requesterUid: null, identifiers: [] }),
    (err) => err.statusCode === 401
  );

  const baseNow = 1_700_000_000_000;
  for (let i = 0; i < DEFAULT_RATE_LIMITS.search.maxRequests; i++) {
    const out = await executeDiscoverableSearch({
      db,
      requesterUid: "uid_rate_user",
      rawQuery: "alice_pub",
      now: baseNow + i,
    });
    assert.equal(out.results.length, 1);
  }

  // Next request in same window must fail with 429
  await assert.rejects(
    () =>
      executeDiscoverableSearch({
        db,
        requesterUid: "uid_rate_user",
        rawQuery: "alice_pub",
        now: baseNow + 1000,
      }),
    (err) => err.statusCode === 429
  );

  // After window expires, rate limit resets
  const resetOut = await executeDiscoverableSearch({
    db,
    requesterUid: "uid_rate_user",
    rawQuery: "alice_pub",
    now: baseNow + DEFAULT_RATE_LIMITS.search.windowMs + 10,
  });
  assert.equal(resetOut.results.length, 1);
});

test("9. sanitizePublicSearchResult never leaks phone, email, connectId, or statusMessage", () => {
  const sanitized = sanitizePublicSearchResult(
    "u1",
    {
      uid: "u1",
      name: "Secure User",
      username: "secure_u",
      email: "secret@example.com",
      phoneNumber: "+19998887777",
      phoneDigits: "19998887777",
      phoneLast10: "9998887777",
      connectId: "secret@example.com",
      statusMessage: "Private status",
      avatarSeed: "seed_1",
    },
    CHANNEL.PHONE
  );

  assert.deepEqual(Object.keys(sanitized).sort(), ["avatarSeed", "displayName", "matchedBy", "uid", "username"]);
  assert.equal(isUserDiscoverable({
    candidateUid: "u1",
    candidateUser: { discoverability: { visibility: "EVERYONE", searchableByPhone: true } },
    requesterUid: "u2",
    channel: CHANNEL.PHONE,
    isApprovedContact: false,
    isBlockedEitherDirection: false,
  }), true);
});

test("10. Profile photo visibility enforces EVERYONE, CONTACTS, NOBODY, and blocks in search results", async () => {
  const fixture = makeUsersFixture();
  fixture.avatars = {
    uid_public_all: {
      visibility: "CONTACTS",
      photoBase64: "ZHVtbXlfcGhvdG8=",
      updatedAt: 1000,
    },
    uid_contacts_only: {
      visibility: "EVERYONE",
      photoBase64: "Ym9iX3Bob3Rv",
      updatedAt: 1000,
    },
  };
  const db = createFakeRtdb(fixture);

  // Alice is discoverable to requester, but her avatar is CONTACTS-only -> omitted for stranger
  const strangerSearch = await executeDiscoverableSearch({
    db,
    requesterUid: "uid_requester",
    rawQuery: "alice_pub",
  });
  assert.equal(strangerSearch.results.length, 1);
  assert.equal(strangerSearch.results[0].avatarPhotoBase64, undefined);

  // Once requester is an approved contact of Alice -> avatar IS included
  await db.ref("contacts/uid_public_all/uid_requester").set(true);
  const friendSearch = await executeDiscoverableSearch({
    db,
    requesterUid: "uid_requester",
    rawQuery: "alice_pub",
  });
  assert.equal(friendSearch.results.length, 1);
  assert.equal(friendSearch.results[0].avatarPhotoBase64, "ZHVtbXlfcGhvdG8=");

  // Switching avatar visibility to NOBODY hides it again
  await db.ref("avatars/uid_public_all/visibility").set("NOBODY");
  const hiddenPhotoSearch = await executeDiscoverableSearch({
    db,
    requesterUid: "uid_requester",
    rawQuery: "alice_pub",
  });
  assert.equal(hiddenPhotoSearch.results[0].avatarPhotoBase64, undefined);

  // Blocked always hides photo
  assert.equal(canViewProfilePhoto({
    avatarNode: { visibility: "EVERYONE", photoBase64: "abc" },
    candidateUid: "u1",
    requesterUid: "u2",
    isApprovedContact: true,
    isBlockedEitherDirection: true,
  }), false);
});

test("11. Rejects search, contact discovery, and verify when peopleSearchEnabled is false", async () => {
  const fixture = makeUsersFixture();
  fixture.system = { config: { peopleSearchEnabled: false } };
  const db = createFakeRtdb(fixture);

  await assert.rejects(
    () => executeDiscoverableSearch({ db, requesterUid: "uid_requester", rawQuery: "alice_pub" }),
    (err) => err.statusCode === 503 && err.code === "FEATURE_DISABLED"
  );

  await assert.rejects(
    () => executeContactDiscovery({
      db,
      requesterUid: "uid_requester",
      identifiers: [{ type: "EMAIL", value: "alice@zerotrace.app" }],
    }),
    (err) => err.statusCode === 503 && err.code === "FEATURE_DISABLED"
  );

  await assert.rejects(
    () => verifyTargetDiscoverability({
      db,
      requesterUid: "uid_requester",
      targetUid: "uid_public_all",
    }),
    (err) => err.statusCode === 503 && err.code === "FEATURE_DISABLED"
  );
});

test("12. sanitizePublicSearchResult uses opaque avatarSeed instead of falling back to candidateUid", () => {
  const uid = "AbCdEf1234567890GhIjKlMnOpQr";
  const resultMissingSeed = sanitizePublicSearchResult(uid, { name: "Alice", username: "alice" }, CHANNEL.USERNAME);
  assert.ok(resultMissingSeed.avatarSeed.startsWith("zt_"));
  assert.notEqual(resultMissingSeed.avatarSeed, uid);

  const resultUidSeed = sanitizePublicSearchResult(
    uid,
    { name: "Alice", username: "alice", avatarSeed: uid },
    CHANNEL.USERNAME
  );
  assert.equal(resultUidSeed.avatarSeed, resultMissingSeed.avatarSeed);
});
