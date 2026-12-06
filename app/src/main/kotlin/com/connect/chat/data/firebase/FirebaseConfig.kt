package com.connect.chat.data.firebase

enum class FirebaseConnectionStatus {
    CONNECTED,
    CONNECTING,
    OFFLINE_STANDBY,
    DISCONNECTED
}

data class FirebaseTransitConfig(
    val databaseUrl: String = "https://connect-cd680-default-rtdb.asia-southeast1.firebasedatabase.app",
    val functionsBaseUrl: String = "https://asia-southeast1-connect-cd680.cloudfunctions.net",
    val isRealtimeRelayEnabled: Boolean = true,
    val isAutoPruneEnabled: Boolean = true // Messages automatically deleted from Firebase on receipt
)
