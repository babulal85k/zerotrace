plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.compose.compiler)
  alias(libs.plugins.kotlin.serialization)
  alias(libs.plugins.google.services)
}

android {
  namespace = "com.connect.chat"
  compileSdk = 36
  defaultConfig {
    applicationId = "com.zerotrace.chat"
    minSdk = 26
    targetSdk = 36
    versionCode = 11
    versionName = "3.0"
  }

  buildTypes {
    release {
      optimization {
        enable = true
      }
      proguardFiles("proguard-rules.pro")
    }
  }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
  }
  buildFeatures {
    compose = true
    aidl = false
    buildConfig = false
    shaders = false
  }

  packaging {
    resources {
      excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
  }
}

kotlin {
  jvmToolchain(17)
}

dependencies {
  val composeBom = platform(libs.androidx.compose.bom)
  implementation(composeBom)
  androidTestImplementation(composeBom)

  // Core Android dependencies
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.activity.compose)

  // Arch Components
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.viewmodel.compose)

  // Compose
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.tooling.preview)
  implementation(libs.androidx.compose.material3)
  implementation(libs.androidx.compose.material.icons.extended)

  // WebRTC for Realtime Audio & Video Calling (1:1 calls)
  implementation(libs.webrtc)

  // LiveKit SFU SDK for Group Voice, Video & Screen Sharing Calls
  implementation(libs.livekit.android)
  implementation(libs.livekit.compose)

  // Firebase Realtime Database & Auth (for realtime signaling and ephemeral message delivery)
  implementation(libs.firebase.database)
  implementation(libs.firebase.auth)

  // Credential Manager & Google Sign-In
  implementation(libs.androidx.credentials)
  implementation(libs.androidx.credentials.play.services.auth)
  implementation(libs.googleid)

  // Media3 (Hardware Video/Audio Compression + Reliable ExoPlayer Playback)
  implementation(libs.androidx.media3.common)
  implementation(libs.androidx.media3.effect)
  implementation(libs.androidx.media3.transformer)
  implementation(libs.androidx.media3.exoplayer)
  implementation(libs.androidx.media3.ui)
  // Tooling
  debugImplementation(libs.androidx.compose.ui.tooling)
  // Instrumented tests
  androidTestImplementation(libs.androidx.compose.ui.test.junit4)
  debugImplementation(libs.androidx.compose.ui.test.manifest)

  // Local tests: jUnit, coroutines, Android runner
  testImplementation(libs.junit)
  testImplementation(libs.kotlinx.coroutines.test)

  // Instrumented tests: jUnit rules and runners
  androidTestImplementation(libs.androidx.test.core)
  androidTestImplementation(libs.androidx.test.ext.junit)
  androidTestImplementation(libs.androidx.test.runner)
  androidTestImplementation(libs.androidx.test.espresso.core)

  // Navigation
  implementation(libs.androidx.navigation3.ui)
  implementation(libs.androidx.navigation3.runtime)
  implementation(libs.androidx.lifecycle.viewmodel.navigation3)

  // Dedicated Monetization Module (Play Billing, Firestore Entitlements, Business & AdMob/UMP)
  implementation(project(":monetization"))

  // Deferred Deep Linking (Google Play Install Referrer) & QR Scanning (CameraX + ML Kit)
  implementation(libs.installreferrer)
  implementation(libs.androidx.camera.camera2)
  implementation(libs.androidx.camera.lifecycle)
  implementation(libs.androidx.camera.view)
  implementation(libs.mlkit.barcode.scanning)

  // Local Encrypted Database (SQLCipher Android with 16 KB page-size support)
  implementation(libs.sqlcipher.android)
  implementation(libs.androidx.sqlite)
}
