# ZeroTrace Release R8 Rules
# Default Android optimization rules (proguard-android-optimize.txt) and library
# consumer rules (AndroidX, Kotlinx Serialization, Coroutines, Firebase, Play Billing,
# AdMob/UMP, Media3, CameraX, ML Kit, WebRTC) are applied automatically by AGP 9.5+.
# Add only narrow, targeted rules here if a specific reflection call requires them.

# room-runtime:2.2.5 (transitive via work-runtime:2.7.0) omits <init>() in its consumer rules,
# which causes R8 full mode to strip WorkDatabase_Impl.<init>() at startup.
-keep class * extends androidx.room.RoomDatabase {
    <init>();
}
