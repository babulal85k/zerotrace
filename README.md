# ZeroTrace

**Privacy-First, Device-Only Messaging, Encrypted Vault & Real-Time WebRTC Calling for Android**

ZeroTrace (`com.zerotrace.chat`, v1.14) is a privacy-focused Android messaging, status, and WebRTC voice/video calling application built around **zero cloud message retention**. Chats, contacts, call logs, and encrypted vault media live strictly on your device (`connect_device_vault.db` + AES-256-GCM `.ztvault` files), while Firebase handles authentication, backend-enforced account discoverability, avatar visibility, ephemeral message relay, presence, and WebRTC signaling.

> **Latest Release:** See [`RELEASE_NOTES.md`](RELEASE_NOTES.md) for full details on **v1.14** (UI Overhaul v3.1, User-Controlled Account Discoverability, and Profile Photo Visibility).

---

## Key Features

### 1. Zero-Cloud-Retention Messaging & Live Send
- **On-Device SQLite Storage (`ConnectDatabase`, v7):** Conversations, messages, contacts, statuses, vault indexes, and call history are stored strictly on-device.
- **Ephemeral Firebase Relay:** Outgoing messages travel temporarily through `/transit/{recipientId}/{messageId}`, are persisted to the recipient's local SQLite vault, and are deleted immediately upon delivery.
- **Live Send (`⚡`):** Optional per-chat or global character-by-character typing stream over `/live/{recipientId}/{senderId}` with automatic commit and `onDisconnect` cleanup.
- **Rich Chat Controls:** Pin, mute, archive/unarchive, lock individual chats, disappearing messages, read receipts, media attachments (camera, gallery photos/videos via Media3 hardware compression & inline ExoPlayer playback, voice notes, documents), and global in-app search.

### 2. User-Controlled Account Discoverability (`Who Can Find Me?`)
- Located in **Settings → Privacy Controls → Who Can Find Me?**:
  - **Everyone** — Discoverable via enabled search methods (excluding blocked accounts).
  - **My Contacts** — Only approved contacts can find you.
  - **Nobody (Default)** — Hidden from all search and contact discovery while existing conversations continue working.
- **4 Independent Discovery Controls:** Toggle **Search by username**, **Search by email**, **Search by phone number**, and **Contact-based discovery** independently.
- **Backend-Enforced Privacy:** Locked `/users` RTDB rules prevent direct client scraping; all discovery queries run through Firebase Cloud Functions (`asia-southeast1`: `searchDiscoverableUsers`, `discoverContacts`, `verifyDiscoverableTarget`) with rate limiting, bidirectional `/blocks` enforcement, and sanitized responses (never leaking email, phone number, or internal IDs).

### 3. Profile Photo Visibility Controls
- Located in **Settings → Privacy Controls → Profile Photo Visibility**:
  - **Everyone** — Visible across chats, calls, status, and directory results (excluding blocked users).
  - **My Contacts (Default)** — Visible only to approved contacts in your ZeroTrace contact list.
  - **Nobody** — Profile photo stays strictly on your device and is omitted from Firebase.
- **RTDB & Cache Enforcement:** Stored in `/avatars/$userId` as compact 256×256 JPEG payloads (`<= 120,000` Base64 chars) gated by RTDB `.read` rules and Cloud Functions; peer caches (`peer_avatar_<uid>.jpg`) are automatically purged if visibility tightens or a user is blocked.

### 4. AES-256-GCM Encrypted Media Vault
- Dedicated **Vault** tab powered by `VaultCryptoManager` using `AndroidKeyStore` (`zerotrace_vault_master_key`).
- Encrypts imported photos, videos, audio, and documents into `.ztvault` (`ZTV1`) files on device with encrypted preview caching, App/Vault PIN + Biometric (`USE_BIOMETRIC`) / system credential lock, and one-tap local storage shredding.

### 5. Real-Time WebRTC Audio & Video Calling & Status
- **1-on-1 WebRTC Calling:** Powered by `stream-webrtc-android` (`UNIFIED_PLAN`, acoustic echo cancellation, noise suppression, front/back camera switching, mute/speaker routing) with Firebase `/calls/{callId}` SDP/ICE signaling, background foreground service, and lock-screen `IncomingCallActivity`.
- **Saved-Contacts-Only Status:** Share expiring 24-hour text, photo, camera, and video status updates with saved contacts.

### 6. Midnight Navy + Electric Blue Material 3 UI
- 5-tab navigation shell (**Chats**, **Status**, **Calls**, **Vault**, **Settings**) built with Jetpack Compose, Navigation 3, dark Midnight Navy (`#061426`) + Electric Blue (`#0878F9`) + Cyan (`#19C8FF`) tokens, light mode companion palette, reduced-motion accessibility option, and edge-to-edge system bar insets.

---

## Architecture & Tech Stack

| Layer | Technology |
| --- | --- |
| **Language & UI** | Kotlin `2.3.20`, Jetpack Compose (BOM `2026.03.01`), Material 3, Navigation 3 (`1.0.1`) |
| **Build & SDK** | AGP `9.5.3`, JVM 17, `minSdk 26` / `targetSdk 36` / `compileSdk 36` |
| **Local Storage & Crypto** | Android `SQLiteOpenHelper` (`connect_device_vault.db`, v7), `AndroidKeyStore` AES-256-GCM (`VaultCryptoManager`), `StateFlow` |
| **Auth** | Firebase Auth (`25.0.0`) — Phone OTP, Google Sign-In (Credential Manager `1.6.0`), Email/Password |
| **Realtime Relay & Rules** | Firebase Realtime Database (`23.0.0`, `asia-southeast1`) |
| **Backend Functions** | Firebase Cloud Functions v2 (Node.js 22, `asia-southeast1`) |
| **Calling & Media** | `stream-webrtc-android` (`1.3.10`), AndroidX Media3 (`1.11.1` Transformer + ExoPlayer) |

---

## Project Structure

```text
zerotrace/
├── app/src/main/kotlin/com/connect/chat/
│   ├── ConnectApp.kt                   # App lifecycle, DB, Auth, Relay, WebRTC, notifications
│   ├── MainActivity.kt                 # Single-activity Compose entry point & edge-to-edge setup
│   ├── Navigation.kt                   # Auth gate, App Lock gate, global incoming call & Nav3 stack
│   ├── NavigationKeys.kt               # Type-safe Nav3 destinations
│   ├── data/
│   │   ├── firebase/                   # AuthManager, FirebaseConfig, FirebaseRelayManager
│   │   ├── local/                      # ConnectDatabase (v7), VaultCryptoManager, LocalMediaManager,
│   │   │                               # LocalChatRepository, AppLockManager, ChatPreferences, Models
│   │   └── webrtc/                     # WebRtcCallManager
│   ├── service/                        # ConnectBackgroundService, ConnectNotificationManager, actions
│   └── ui/
│       ├── admin/                      # SuperAdminScreen
│       ├── auth/                       # AuthScreen (Phone OTP, Google Sign-In, Email)
│       ├── call/ & calls/              # AudioCallScreen, VideoCallScreen, IncomingCallActivity, CallsScreen
│       ├── chat/                       # ChatDetailScreen (Live Send, Media3, disappearing timers)
│       ├── common/ & components/       # AvatarView, LockDialogs, BiometricHelper, QrCodeView, Nav/FAB
│       ├── main/                       # MainScreen (5-tab hub)
│       ├── privacy/ & profile/         # DevicePrivacyInfoScreen, ProfileScreen
│       ├── search/                     # GlobalSearchScreen
│       ├── settings/                   # SettingsScreen, BlockedContactsScreen, StorageManagementScreen
│       ├── status/                     # StatusScreen
│       ├── theme/                      # Color, DesignTokens, GlassComponents, Theme, Type
│       └── vault/                      # VaultScreen (AES-256-GCM encrypted media vault)
├── functions/                          # Cloud Functions v2 (discoverability & avatar policy + tests)
├── database.rules.json                 # RTDB security rules (/users, /avatars, /contacts, /blocks, /transit, /live, /calls)
├── firebase.json                       # Firebase Database, Functions & Emulator suite config
├── RELEASE_NOTES.md                    # Release changelog
└── PRIVACY_POLICY.md                   # Privacy policy
```

---

## Setup, Build & Testing

### Prerequisites
- Android Studio with **JDK 17+** and **Android SDK 36**
- **Node.js 22+** and Firebase CLI (`firebase-tools`) for Cloud Functions & Emulator tests
- A Firebase project (`connect-cd680` or your own) with **Authentication** (Phone, Google, Email/Password) and **Realtime Database** enabled (`app/google-services.json` configured for `com.zerotrace.chat`)

### Android Build & Tests
```bash
# Unit tests & Debug APK
./gradlew :app:testDebugUnitTest :app:assembleDebug

# Instrumented tests (requires connected device/emulator)
./gradlew :app:connectedDebugAndroidTest
```

### Backend Cloud Functions & Security Rules Tests
```bash
cd functions
npm install
npm test
npm run test:emulator
```

### Firebase Deployment Note
Live deployment of Cloud Functions v2 (`functions/`) alongside [`database.rules.json`](database.rules.json) requires the Firebase project to be on the **Blaze (Pay-as-you-go)** plan:
```bash
firebase deploy --only database,functions --project connect-cd680
```
*(Do not deploy [`database.rules.json`](database.rules.json) to production independently before deploying `functions/`, as `/users` search relies on the Cloud Functions endpoints.)*

---

## Privacy Policy & Developer

- **App Name:** ZeroTrace
- **Application ID:** `com.zerotrace.chat`
- **Version:** `1.14` (`versionCode = 8`)
- **Privacy Policy:** [`PRIVACY_POLICY.md`](PRIVACY_POLICY.md)
- **Release Notes:** [`RELEASE_NOTES.md`](RELEASE_NOTES.md)
- **Developer:** Babu Lal Mandal — [madhukarbabulal5@gmail.com](mailto:madhukarbabulal5@gmail.com)
- **Repository:** [https://github.com/babulal85k/Connect](https://github.com/babulal85k/Connect)
