# ZeroTrace

**Privacy-First, Device-Only Messaging, Encrypted Vault & Real-Time WebRTC Calling for Android**

ZeroTrace (`com.zerotrace.chat`, v3.0) is a privacy-focused Android messaging, status, and WebRTC voice/video calling application built around **zero cloud message retention**. Chats, contacts, call logs, and encrypted vault media live strictly on your device in an encrypted SQLCipher database (`connect_device_vault.db`) and AES-256-GCM `.ztvault` files, while Firebase handles authentication, backend-enforced account discoverability, avatar visibility, ephemeral message relay, presence, and WebRTC signaling.

> **Latest Release:** See [`RELEASE_NOTES.md`](RELEASE_NOTES.md) for release history and platform highlights.

---

## Key Features

### 1. Zero-Cloud-Retention Messaging & Live Send
- **SQLCipher Encrypted On-Device Storage (`ConnectDatabase`, v9):** Conversations, messages, contacts, statuses, vault indexes, and call history are stored strictly on-device inside a SQLCipher-encrypted database managed by `DatabaseKeyManager` (`AndroidKeyStore`) and `DatabaseMigrationManager`.
- **Ephemeral Firebase Relay:** Outgoing messages travel temporarily through `/transit/{recipientId}/{messageId}`, are persisted to the recipient's encrypted local database, and are deleted immediately upon delivery.
- **Live Send (`⚡`):** Optional per-chat or global character-by-character typing stream over `/live/{recipientId}/{senderId}` with automatic commit and `onDisconnect` cleanup.
- **Rich Chat Controls:** Swipe-to-pin, swipe-to-mute, archive/unarchive, per-chat lock, disappearing messages, message reactions, forwarding, smart reply suggestions, media attachments (CameraX, gallery photos/videos via Media3 hardware compression & inline ExoPlayer playback, voice notes, documents), and global in-app search.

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
- **1-on-1 WebRTC Calling:** Powered by `stream-webrtc-android` (`UNIFIED_PLAN`, acoustic echo cancellation, noise suppression, front/back camera switching, mute/speaker routing) with Firebase `/calls/{callId}` SDP/ICE signaling, background foreground service, floating call bubble/PiP, and lock-screen `IncomingCallActivity`.
- **Saved-Contacts-Only Status:** Share expiring 24-hour text, photo, camera, and video status updates with saved contacts.

### 6. Universal Runtime Theme Engine & Material 3 UI
- **Centralized Theme Architecture (`ThemeManager` + `ThemeConfig`):** Runtime-switchable appearance engine powered by `StateFlow` and Compose `CompositionLocalProvider` (`ConnectTheme`) that updates every screen live without restarting the app or recreating the Activity.
- **4 Built-In Themes:**
  - **Dynamic Pro (Default)** — Deep navy (`#061426`) surfaces, blue-purple gradient header, neon outlines, electric blue (`#0878F9`) & cyan (`#19C8FF`) accents, controlled purple highlights, and translucent glass cards.
  - **Classic Blue** — Clean ZeroTrace navy identity with subtle outlines and restrained glow.
  - **AMOLED** — True black background (`#000000`), dark elevated surfaces, and battery-conscious visual effects.
  - **Midnight** — Deep navy and dark indigo-purple atmospheric gradients with refined borders.
- **Independent Customization Axes:**
  - **Animation Engine (`ThemeAnimations`):** `Off`, `Subtle`, `Premium` (default), and `Cinematic` presets, plus 6 independent motion channel toggles (*Header Wave*, *Chat Entrance*, *Online Pulse*, *Badge Anim*, *FAB Glow*, *Nav Transition*) and automatic Android Reduce Motion compliance.
  - **Layout Density (`ThemeDimensions`):** `Compact` (default), `Balanced`, and `Spacious` spacing with accessible `>= 48dp` minimum touch targets.
  - **Custom Colors, Glow & Borders (`ThemeColors`, `ThemeEffects`, `ThemeGradients`):** Live hex editor with format validation and WCAG contrast warnings for primary/secondary/tertiary accents and glow color, independent glow/border intensity sliders, and ambient background effect controls.
- **Appearance Settings (`AppearanceSettingsScreen`):** Accessible via **Settings → Appearance & Theme Engine**, featuring a 6-section editor with an isolated **Live Preview** sandbox, **Apply**, **Cancel**, and **Reset theme** actions persisted separately in `ThemePreferences` (`zerotrace_theme_prefs_v1`, completely isolated from the encrypted SQLCipher database).

---

## Architecture & Tech Stack

| Layer | Technology |
| --- | --- |
| **Language & UI** | Kotlin `2.3.20`, Jetpack Compose (BOM `2026.03.01`), Material 3, Navigation 3 (`1.0.1`), Universal Theme Engine |
| **Build & SDK** | AGP `9.5.3`, JVM 17, `minSdk 26` / `targetSdk 36` / `compileSdk 36` |
| **Encrypted Storage & Crypto** | SQLCipher (`sqlcipher-android` `4.21.0`, `connect_device_vault.db` v9), `AndroidKeyStore` AES-256-GCM (`VaultCryptoManager`, `DatabaseKeyManager`), `ThemePreferences`, `StateFlow` |
| **Auth** | Firebase Auth (`25.0.0`) — Phone OTP, Google Sign-In (Credential Manager `1.6.0`), Email/Password, App Check |
| **Realtime Relay & Rules** | Firebase Realtime Database (`23.0.0`, `asia-southeast1`) & Firestore (`27.2.0`) |
| **Backend Functions** | Firebase Cloud Functions v2 (Node.js 22, `asia-southeast1`) |
| **Calling, Camera & Media** | `stream-webrtc-android` (`1.3.10`), CameraX (`1.7.0`), ML Kit Barcode (`17.3.0`), AndroidX Media3 (`1.11.1` Transformer + ExoPlayer) |
| **Monetization** | Dedicated `:monetization` Gradle module — Google Play Billing (`9.1.0`), AdMob (`25.5.0`), UMP Consent (`4.0.0`) |

---

## Project Structure

```text
zerotracepro/
├── app/src/main/kotlin/com/connect/chat/
│   ├── ConnectApp.kt                   # App lifecycle, SQLCipher DB, ThemeManager, Auth, Relay, WebRTC
│   ├── MainActivity.kt                 # Single-activity Compose entry point & edge-to-edge setup
│   ├── Navigation.kt                   # Auth gate, App Lock gate, global incoming call & Nav3 stack
│   ├── NavigationKeys.kt               # Type-safe Nav3 destinations (including AppearanceSettings)
│   ├── data/
│   │   ├── ai/                         # Smart reply repository & on-device helpers
│   │   ├── billing/                    # Pro subscription state & billing integration
│   │   ├── firebase/                   # AuthManager, FirebaseConfig, FirebaseRelayManager
│   │   ├── invite/                     # InviteManager, token & referral handling
│   │   ├── local/                      # ConnectDatabase (SQLCipher v9), DatabaseKeyManager,
│   │   │                               # DatabaseMigrationManager, VaultCryptoManager, LocalMediaManager,
│   │   │                               # LocalChatRepository, AppLockManager, ChatPreferences, Models
│   │   ├── preferences/                # ThemePreferences (isolated UI appearance persistence)
│   │   └── webrtc/                     # WebRtcCallManager
│   ├── service/                        # ConnectBackgroundService, ConnectNotificationManager, actions
│   └── ui/
│       ├── admin/                      # SuperAdminScreen, tabs & diagnostics
│       ├── auth/                       # AuthScreen (Phone OTP, Google Sign-In, Email)
│       ├── business/                   # BusinessAccountScreen
│       ├── call/ & calls/              # AudioCallScreen, VideoCallScreen, FloatingCallBubble,
│       │                               # IncomingCallActivity, CallsScreen
│       ├── chat/                       # ChatDetailScreen, ChatMessageBubble, emoji/forward/smart-reply sheets
│       ├── common/ & components/       # AvatarView, LockDialogs, BiometricHelper, QrCodeView,
│       │                               # SkeletonLoader, EmptyStates, ZeroTraceBottomNav, ZeroTraceFab
│       ├── contacts/                   # SavedContactsScreen
│       ├── invite/                     # InviteFriendsScreen, InviteQrScreen, ShareInviteBottomSheet
│       ├── main/                       # MainScreen (5-tab hub with swipe-to-pin/mute)
│       ├── privacy/ & profile/         # DevicePrivacyInfoScreen, ProfileScreen
│       ├── search/                     # GlobalSearchScreen
│       ├── settings/                   # SettingsScreen, AppearanceSettingsScreen, BlockedContactsScreen,
│       │                               # StorageManagementScreen
│       ├── status/                     # StatusScreen
│       ├── subscription/               # ProSubscriptionComponents
│       ├── theme/                      # ThemeManager, ThemeConfig, ThemeColors, ThemeTypography,
│       │                               # ThemeDimensions, ThemeShapes, ThemeGradients, ThemeEffects,
│       │                               # ThemeAnimations, ThemeDefaults, Theme, DesignTokens, GlassComponents
│       └── vault/                      # VaultScreen (AES-256-GCM encrypted media vault)
├── monetization/                       # Play Billing, entitlement & UMP ad consent module
├── functions/                          # Cloud Functions v2 (discoverability, invite, smart-reply, monetization, admin)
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

# R8-minified Release APK
./gradlew :app:assembleRelease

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
- **Version:** `3.0` (`versionCode = 11`)
- **Privacy Policy:** [`PRIVACY_POLICY.md`](PRIVACY_POLICY.md)
- **Release Notes:** [`RELEASE_NOTES.md`](RELEASE_NOTES.md)
- **Developer:** Babu Lal Mandal — [madhukarbabulal5@gmail.com](mailto:madhukarbabulal5@gmail.com)
- **Repository:** [https://github.com/babulal85k/Connect](https://github.com/babulal85k/Connect)
