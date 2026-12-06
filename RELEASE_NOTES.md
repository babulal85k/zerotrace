# ZeroTrace Release Notes

## v1.14 (Build 8) — Midnight Navy Polish, Account Discoverability & Profile Photo Privacy
**Release Date:** December 6, 2026  
**Application ID:** `com.zerotrace.chat` | **Min SDK:** 26 | **Target/Compile SDK:** 36

### What's New

#### 1. User-Controlled Account Discoverability (`Settings → Privacy Controls → Who Can Find Me?`)
- **Three Visibility Modes:**
  - **Everyone:** Discoverable through any enabled search channel (blocked users excluded).
  - **My Contacts:** Only approved contacts can find your account.
  - **Nobody (Default):** New and migrated accounts default to `Nobody`, keeping your account completely hidden from public search and contact discovery while existing chats and calls continue working uninterrupted.
- **Four Independent Search Channel Controls:**
  - **Search by username**
  - **Search by email** (email address stays hidden from search result payloads)
  - **Search by phone number** (phone number stays hidden from search result payloads)
  - **Contact-based discovery**
- **Backend-Enforced Discovery:**
  - Locked direct client reads on `/users` in `database.rules.json` to prevent enumeration or scraping.
  - Added Firebase Cloud Functions v2 (`asia-southeast1`: `searchDiscoverableUsers`, `discoverContacts`, `verifyDiscoverableTarget`) with Firebase Auth Bearer verification, rate limiting, bidirectional `/blocks` filtering, and PII-stripped search responses.
  - Migrated local SQLite schema to **v7** (`ConnectDatabase`) and added per-UID discoverability preference isolation in `ChatPreferences`.

#### 2. Profile Photo Visibility (`Settings → Privacy Controls → Profile Photo Visibility`)
- **Replaced Local-Only Placeholder with Full Privacy Controls:**
  - **Everyone:** Any authenticated non-blocked ZeroTrace user can view your profile photo.
  - **My Contacts (Default):** Only approved contacts in `/contacts/{uid}` can view your profile photo.
  - **Nobody:** Your profile photo never leaves your device and is omitted from Firebase.
- **Compact RTDB Avatar Sync & Automatic Cache Invalidation:**
  - Encodes avatars locally to compact JPEG payloads (`<= 256×256`, `<= 120,000` Base64 chars) under `/avatars/{uid}` with strict RTDB `.read`/`.write`/`.validate` rules and Cloud Functions `avatarPhotoBase64` gating.
  - Immediately purges cached peer photos (`peer_avatar_<uid>.jpg`) whenever a contact switches to `Nobody`, removes you, or blocks you.
  - Propagated avatar visibility across Chats, Status, Calls, Global Search, New Chat, Chat Detail, Audio/Video Call screens, and Incoming Call alerts.

#### 3. ZeroTrace UI/UX Overhaul & Polish (v3.0 → v3.1)
- **Midnight Navy + Electric Blue + Cyan Material 3 Identity:** Consistent dark (`#061426` / `#0878F9` / `#19C8FF`) and light companion color tokens, glassmorphic elevated cards, subtle navy background gradients, refined card borders/shadows, and custom vector iconography (`ZeroTraceIcons`).
- **5-Tab Navigation & Smooth Motion:** Updated `ZeroTraceBottomNav` (**Chats**, **Status**, **Calls**, **Vault**, **Settings**), animated `ZeroTraceFab`, smooth Navigation 3 transitions, improved search focus/clear/loading states, aligned unread badges, larger touch targets, accessibility semantics, and proper system-bar/IME insets.

---

### Verification & Test Coverage
- **Backend Policy Unit Tests (`functions/test/discoverability.test.js`):** 10/10 passing (fail-closed defaults, channel isolation, bidirectional blocks, rate limiting, PII stripping, profile photo gating).
- **Firebase Emulator Integration (`functions/test/emulator.test.js`):** Passing against Auth, RTDB Security Rules (`/users`, `/avatars`, `/contacts`, `/blocks`, `/transit`, `/calls`), and Cloud Functions emulators.
- **Android Unit Tests (`DiscoverabilityUnitTest`):** 6/6 passing.
- **Android Instrumented Tests (`DiscoverabilityIntegrationTest`):** 8/8 passing on device (SQLite v6 → v7 migration, per-UID `ChatPreferences` isolation, block drop handling, and Privacy Controls Compose UI).

### Upgrade & Deployment Notes
- Existing local SQLite databases (`connect_device_vault.db`) automatically upgrade from prior versions to **v7** with `Who Can Find Me?` initialized to `Nobody` and `Profile Photo Visibility` initialized to `My Contacts`.
- **Firebase Blaze Plan Required for Cloud Functions:** Deploying `functions/` to project `connect-cd680` requires upgrading the Firebase project from Spark to Blaze before running `firebase deploy --only database,functions --project connect-cd680`.

---

## Previous Milestones

### ZeroTrace Rebrand & Core Privacy Suite (Post-v1.12)
- Renamed application ID to `com.zerotrace.chat` and app branding to **ZeroTrace**.
- Added **AES-256-GCM Encrypted Media Vault** (`VaultCryptoManager` + `AndroidKeyStore`, `.ztvault` format, biometric/PIN lock, encrypted preview cache).
- Added **Saved-Contacts-Only Status Updates** with camera capture, image/video media, and 24-hour expiration.
- Added **Media3** hardware video/audio compression (`Transformer`) and inline `ExoPlayer` playback.
- Added **Read Receipts**, **Disappearing Messages**, **Biometric App/Chat Lock**, **Profile QR Sharing**, **Blocked Contacts** management, **Storage Management**, **Device Privacy & Encryption Info** screens, **Email/Password Auth**, **Background Service**, lock-screen `IncomingCallActivity`, and **Super Admin Console**.

### v1.12 (`a42966d`)
- Glassmorphic Material 3 theme, message context options (reply, forward, delete), profile update flow, persistent background relay service, and lockscreen call/message notifications.

### v1.1 (`949b206`)
- Initial Connect release featuring device-only SQLite vault (`connect_device_vault.db`), ephemeral `/transit` message relay, Live Send (`⚡`) mode, Phone OTP & Google Sign-In, and 1-on-1 WebRTC audio/video calling.
