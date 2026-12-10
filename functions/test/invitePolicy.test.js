"use strict";

const test = require("node:test");
const assert = require("node:assert/strict");
const {
  INVITE_STATUS,
  INVITE_ERROR,
  sha256Hex,
  normalizeReferralCode,
  createInvitation,
  previewInvitation,
  acceptInvitation,
  revokeInvitation,
} = require("../invitePolicy");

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
    };
  }

  function ref(pathStr = "") {
    const parts = String(pathStr || "").split("/").filter(Boolean);
    const lastKey = parts.length ? parts[parts.length - 1] : null;
    return {
      once: async () => makeSnap(lastKey, getAt(parts)),
      set: async (v) => setAt(parts, v),
      update: async (multi) => {
        for (const [relPath, val] of Object.entries(multi)) {
          const fullParts = parts.concat(String(relPath).split("/").filter(Boolean));
          setAt(fullParts, val);
        }
      },
      transaction: async (updater) => {
        const cur = getAt(parts);
        const next = updater(cur === undefined ? null : structuredClone(cur));
        if (next !== undefined) {
          setAt(parts, next);
        }
      },
    };
  }

  return { ref, _state: state };
}

test("invite works even when inviter has NOBODY discoverability and never leaks PII", async () => {
  const db = createFakeRtdb({
    users: {
      uid_inviter: {
        uid: "uid_inviter",
        name: "Private Alice",
        email: "alice.secret@example.com",
        phoneNumber: "+15559990000",
        discoverability: { visibility: "NOBODY" },
      },
    },
    avatars: {
      uid_inviter: {
        visibility: "CONTACTS",
        photoBase64: "SECRET_AVATAR_BYTES",
      },
    },
  });

  const rawToken = "AbCdEfGhIjKlMnOpQrStUvWx";
  const tokenHash = sha256Hex(rawToken);
  const referralCode = normalizeReferralCode("ZT-7K9M-4P2X");
  const referralCodeHash = sha256Hex(`ref:${referralCode}`);
  const now = 1_700_000_000_000;

  await createInvitation({
    db,
    requesterUid: "uid_inviter",
    inviteId: "inv_1",
    tokenHash,
    referralCodeHash,
    maxUses: 5,
    expiresInMs: 7 * 24 * 60 * 60 * 1000,
    inviterName: "Private Alice",
    inviterUsername: "privatealice",
    inviterAvatarSeed: "seed_alice",
    now,
  });

  const preview = await previewInvitation({
    db,
    requesterUid: "uid_recipient",
    token: rawToken,
    now: now + 1000,
  });

  assert.equal(preview.inviteId, "inv_1");
  assert.equal(preview.inviterUid, "uid_inviter");
  assert.equal(preview.inviterName, "Private Alice");
  assert.equal(preview.status, INVITE_STATUS.ACTIVE);
  assert.equal(preview.remainingUses, 5);
  assert.equal(preview.inviterAvatarPhotoBase64, null);
  assert.equal("email" in preview, false);
  assert.equal("phoneNumber" in preview, false);
  // Contacts must NOT exist before recipient gives explicit consent
  assert.equal(db._state.contacts, undefined);
});

test("accepting invitation via referral code connects bidirectionally and prevents duplicate acceptance", async () => {
  const db = createFakeRtdb({});
  const rawToken = "ZyXwVuTsRqPoNmLkJiHgFeDc";
  const tokenHash = sha256Hex(rawToken);
  const referralCode = normalizeReferralCode("zt9a4b7c2d");
  assert.equal(referralCode, "ZT-9A4B-7C2D");
  const referralCodeHash = sha256Hex(`ref:${referralCode}`);
  const now = 1_700_000_000_000;

  await createInvitation({
    db,
    requesterUid: "uid_alice",
    inviteId: "inv_ref_1",
    tokenHash,
    referralCodeHash,
    maxUses: 2,
    inviterName: "Alice",
    now,
  });

  const accepted = await acceptInvitation({
    db,
    requesterUid: "uid_bob",
    accepterName: "Bob",
    referralCode: "zt-9a4b-7c2d",
    now: now + 5000,
  });

  assert.equal(accepted.accepted, true);
  assert.equal(accepted.usedCount, 1);
  assert.equal(accepted.status, INVITE_STATUS.ACTIVE);
  assert.equal(db._state.contacts.uid_bob.uid_alice, true);
  assert.equal(db._state.contacts.uid_alice.uid_bob, true);

  await assert.rejects(
    () =>
      acceptInvitation({
        db,
        requesterUid: "uid_bob",
        accepterName: "Bob",
        token: rawToken,
        now: now + 6000,
      }),
    (err) => err.code === INVITE_ERROR.ALREADY_ACCEPTED && err.statusCode === 409
  );
});

test("self-invite, expired, revoked, usage-limit, blocked, and duplicate contact invites are rejected", async () => {
  const db = createFakeRtdb({
    blocks: {
      uid_alice: { uid_blocked: true },
    },
  });
  const now = 1_700_000_000_000;

  // 1. Duplicate contact invite prevention
  const contactKeyHash = sha256Hex("contact:+15551234567");
  await createInvitation({
    db,
    requesterUid: "uid_alice",
    inviteId: "inv_contact_1",
    tokenHash: sha256Hex("TokenOne12345678901234"),
    referralCodeHash: sha256Hex("ref:ZT-AAAA-BBBB"),
    maxUses: 1,
    recipientKeyHash: contactKeyHash,
    now,
  });

  await assert.rejects(
    () =>
      createInvitation({
        db,
        requesterUid: "uid_alice",
        inviteId: "inv_contact_2",
        tokenHash: sha256Hex("TokenTwo12345678901234"),
        referralCodeHash: sha256Hex("ref:ZT-CCCC-DDDD"),
        maxUses: 1,
        recipientKeyHash: contactKeyHash,
        now: now + 100,
      }),
    (err) => err.code === INVITE_ERROR.DUPLICATE_INVITE && err.statusCode === 409
  );

  // 2. Self-invite rejected
  await assert.rejects(
    () =>
      acceptInvitation({
        db,
        requesterUid: "uid_alice",
        token: "TokenOne12345678901234",
        now: now + 200,
      }),
    (err) => err.code === INVITE_ERROR.SELF_INVITE
  );

  // 3. Blocked user rejected
  await assert.rejects(
    () =>
      acceptInvitation({
        db,
        requesterUid: "uid_blocked",
        token: "TokenOne12345678901234",
        now: now + 300,
      }),
    (err) => err.code === INVITE_ERROR.BLOCKED && err.statusCode === 403
  );

  // 4. Usage limit reached after 1 use
  await acceptInvitation({
    db,
    requesterUid: "uid_carol",
    token: "TokenOne12345678901234",
    now: now + 400,
  });
  await assert.rejects(
    () =>
      acceptInvitation({
        db,
        requesterUid: "uid_dave",
        token: "TokenOne12345678901234",
        now: now + 500,
      }),
    (err) => err.code === INVITE_ERROR.USAGE_LIMIT_REACHED && err.statusCode === 410
  );

  // 5. Revoked invitation rejected
  await createInvitation({
    db,
    requesterUid: "uid_alice",
    inviteId: "inv_rev",
    tokenHash: sha256Hex("RevokeToken123456789012"),
    referralCodeHash: sha256Hex("ref:ZT-EEEE-FFFF"),
    maxUses: 5,
    now,
  });
  await revokeInvitation({
    db,
    requesterUid: "uid_alice",
    inviteId: "inv_rev",
    now: now + 600,
  });
  await assert.rejects(
    () =>
      acceptInvitation({
        db,
        requesterUid: "uid_dave",
        token: "RevokeToken123456789012",
        now: now + 700,
      }),
    (err) => err.code === INVITE_ERROR.REVOKED && err.statusCode === 410
  );

  // 6. Expired invitation rejected
  await createInvitation({
    db,
    requesterUid: "uid_alice",
    inviteId: "inv_exp",
    tokenHash: sha256Hex("ExpireToken123456789012"),
    referralCodeHash: sha256Hex("ref:ZT-GGGG-HHHH"),
    maxUses: 5,
    expiresInMs: 60 * 60 * 1000,
    now,
  });
  await assert.rejects(
    () =>
      acceptInvitation({
        db,
        requesterUid: "uid_dave",
        token: "ExpireToken123456789012",
        now: now + 2 * 60 * 60 * 1000,
      }),
    (err) => err.code === INVITE_ERROR.EXPIRED && err.statusCode === 410
  );
});

test("rate limiting blocks token enumeration and unauthorized callers", async () => {
  const db = createFakeRtdb({});
  const now = 1_700_000_000_000;

  await assert.rejects(
    () => previewInvitation({ db, requesterUid: "", token: "SomeToken123456789012", now }),
    (err) => err.code === INVITE_ERROR.UNAUTHORIZED && err.statusCode === 401
  );

  for (let i = 0; i < 30; i++) {
    await assert.rejects(
      () => previewInvitation({ db, requesterUid: "uid_scanner", token: `GuessToken_${i}_12345678`, now }),
      (err) => err.code === INVITE_ERROR.INVALID_TOKEN
    );
  }

  await assert.rejects(
    () => previewInvitation({ db, requesterUid: "uid_scanner", token: "GuessToken_31_12345678", now }),
    (err) => err.code === INVITE_ERROR.RATE_LIMITED && err.statusCode === 429
  );
});

test("rejects create, preview, accept, and revoke when invitesEnabled is false", async () => {
  const db = createFakeRtdb({
    system: { config: { invitesEnabled: false } },
  });
  const now = 1_700_000_000_000;
  const rawToken = "DisabledInviteToken12345";
  const tokenHash = sha256Hex(rawToken);

  await assert.rejects(
    () => createInvitation({ db, requesterUid: "uid_alice", inviteId: "inv_off", tokenHash, now }),
    (err) => err.statusCode === 503 && err.code === "FEATURE_DISABLED"
  );

  await assert.rejects(
    () => previewInvitation({ db, requesterUid: "uid_bob", token: rawToken, now }),
    (err) => err.statusCode === 503 && err.code === "FEATURE_DISABLED"
  );

  await assert.rejects(
    () => acceptInvitation({ db, requesterUid: "uid_bob", token: rawToken, now }),
    (err) => err.statusCode === 503 && err.code === "FEATURE_DISABLED"
  );

  await assert.rejects(
    () => revokeInvitation({ db, requesterUid: "uid_alice", inviteId: "inv_off", now }),
    (err) => err.statusCode === 503 && err.code === "FEATURE_DISABLED"
  );
});

test("createInvitation and previewInvitation use opaque avatarSeed when inviterAvatarSeed is omitted", async () => {
  const db = createFakeRtdb({});
  const now = 1_700_000_000_000;
  const rawToken = "OpaqueSeedInviteToken123456";
  const tokenHash = sha256Hex(rawToken);
  const inviterUid = "FirebaseInternalUid9876543210";

  await createInvitation({
    db,
    requesterUid: inviterUid,
    inviteId: "inv_opaque",
    tokenHash,
    inviterName: "Alice",
    inviterUsername: "alice",
    inviterAvatarSeed: "",
    now,
  });

  const preview = await previewInvitation({
    db,
    requesterUid: "uid_recipient",
    token: rawToken,
    now,
  });

  assert.ok(preview.inviterAvatarSeed.startsWith("zt_"));
  assert.notEqual(preview.inviterAvatarSeed, inviterUid);
});
