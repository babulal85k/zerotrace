package com.connect.chat.data.local

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray

enum class ThemeModeOption(val label: String) {
    DARK("Dark (ZeroTrace)"),
    LIGHT("Light"),
    SYSTEM("Follow System")
}

enum class AccentColorOption(val label: String, val hex: Long) {
    EMERALD("ZeroTrace Emerald", 0xFF16D6A5),
    DEEP_TEAL("Deep Teal", 0xFF0DBB91),
    CYBER_CYAN("Cyber Cyan", 0xFF38BDF8),
    VAULT_GOLD("Vault Amber", 0xFFFFBE55)
}

enum class ChatWallpaperOption(val label: String) {
    AMBIENT_TEAL("Ambient Dark Teal"),
    PURE_OBSIDIAN("Deep Obsidian"),
    EMERALD_GLOW("Emerald Glow"),
    MINIMAL_MATTE("Minimal Matte")
}

enum class FontScaleOption(val label: String, val scale: Float) {
    SMALL("Compact", 0.90f),
    DEFAULT("Standard", 1.0f),
    LARGE("Large", 1.12f),
    EXTRA_LARGE("Extra Large", 1.24f)
}

class ChatPreferences(context: Context) {
    private val prefs = context.getSharedPreferences("connect_chat_prefs", Context.MODE_PRIVATE)

    private val _defaultRealtimeText = MutableStateFlow(prefs.getBoolean(KEY_DEFAULT_REALTIME_TEXT, false))
    val defaultRealtimeText = _defaultRealtimeText.asStateFlow()

    private val _wakeScreenOnMessage = MutableStateFlow(prefs.getBoolean(KEY_WAKE_SCREEN_ON_MESSAGE, true))
    val wakeScreenOnMessage = _wakeScreenOnMessage.asStateFlow()

    private val _showLockscreenPreview = MutableStateFlow(prefs.getBoolean(KEY_SHOW_LOCKSCREEN_PREVIEW, true))
    val showLockscreenPreview = _showLockscreenPreview.asStateFlow()

    private val _sendReadReceipts = MutableStateFlow(prefs.getBoolean(KEY_SEND_READ_RECEIPTS, true))
    val sendReadReceipts = _sendReadReceipts.asStateFlow()

    private val _shareOnlineStatus = MutableStateFlow(prefs.getBoolean(KEY_SHARE_ONLINE_STATUS, true))
    val shareOnlineStatus = _shareOnlineStatus.asStateFlow()

    private val _shareLastSeen = MutableStateFlow(prefs.getBoolean(KEY_SHARE_LAST_SEEN, true))
    val shareLastSeen = _shareLastSeen.asStateFlow()

    private val _autoDownloadMedia = MutableStateFlow(prefs.getBoolean(KEY_AUTO_DOWNLOAD_MEDIA, true))
    val autoDownloadMedia = _autoDownloadMedia.asStateFlow()

    private val _defaultDisappearingTimer = MutableStateFlow(prefs.getLong(KEY_DEFAULT_DISAPPEARING_TIMER, 0L))
    val defaultDisappearingTimer = _defaultDisappearingTimer.asStateFlow()

    private val _themeMode = MutableStateFlow(
        runCatching { ThemeModeOption.valueOf(prefs.getString(KEY_THEME_MODE, ThemeModeOption.DARK.name)!!) }
            .getOrDefault(ThemeModeOption.DARK)
    )
    val themeMode = _themeMode.asStateFlow()

    private val _accentColor = MutableStateFlow(
        runCatching { AccentColorOption.valueOf(prefs.getString(KEY_ACCENT_COLOR, AccentColorOption.EMERALD.name)!!) }
            .getOrDefault(AccentColorOption.EMERALD)
    )
    val accentColor = _accentColor.asStateFlow()

    private val _chatWallpaper = MutableStateFlow(
        runCatching { ChatWallpaperOption.valueOf(prefs.getString(KEY_CHAT_WALLPAPER, ChatWallpaperOption.AMBIENT_TEAL.name)!!) }
            .getOrDefault(ChatWallpaperOption.AMBIENT_TEAL)
    )
    val chatWallpaper = _chatWallpaper.asStateFlow()

    private val _fontScale = MutableStateFlow(
        runCatching { FontScaleOption.valueOf(prefs.getString(KEY_FONT_SCALE, FontScaleOption.DEFAULT.name)!!) }
            .getOrDefault(FontScaleOption.DEFAULT)
    )
    val fontScale = _fontScale.asStateFlow()

    private val _reduceAnimations = MutableStateFlow(prefs.getBoolean(KEY_REDUCE_ANIMATIONS, false))
    val reduceAnimations = _reduceAnimations.asStateFlow()

    private val _recentSearches = MutableStateFlow(loadRecentSearches())
    val recentSearches = _recentSearches.asStateFlow()

    fun setDefaultRealtimeText(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_DEFAULT_REALTIME_TEXT, enabled) }
        _defaultRealtimeText.value = enabled
    }

    fun setWakeScreenOnMessage(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_WAKE_SCREEN_ON_MESSAGE, enabled) }
        _wakeScreenOnMessage.value = enabled
    }

    fun setShowLockscreenPreview(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_SHOW_LOCKSCREEN_PREVIEW, enabled) }
        _showLockscreenPreview.value = enabled
    }

    fun setSendReadReceipts(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_SEND_READ_RECEIPTS, enabled) }
        _sendReadReceipts.value = enabled
    }

    fun setShareOnlineStatus(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_SHARE_ONLINE_STATUS, enabled) }
        _shareOnlineStatus.value = enabled
    }

    fun setShareLastSeen(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_SHARE_LAST_SEEN, enabled) }
        _shareLastSeen.value = enabled
    }

    fun setAutoDownloadMedia(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_AUTO_DOWNLOAD_MEDIA, enabled) }
        _autoDownloadMedia.value = enabled
    }

    fun setDefaultDisappearingTimer(durationMillis: Long) {
        prefs.edit { putLong(KEY_DEFAULT_DISAPPEARING_TIMER, durationMillis) }
        _defaultDisappearingTimer.value = durationMillis
    }

    fun setThemeMode(option: ThemeModeOption) {
        prefs.edit { putString(KEY_THEME_MODE, option.name) }
        _themeMode.value = option
    }

    fun setAccentColor(option: AccentColorOption) {
        prefs.edit { putString(KEY_ACCENT_COLOR, option.name) }
        _accentColor.value = option
    }

    fun setChatWallpaper(option: ChatWallpaperOption) {
        prefs.edit { putString(KEY_CHAT_WALLPAPER, option.name) }
        _chatWallpaper.value = option
    }

    fun setFontScale(option: FontScaleOption) {
        prefs.edit { putString(KEY_FONT_SCALE, option.name) }
        _fontScale.value = option
    }

    fun setReduceAnimations(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_REDUCE_ANIMATIONS, enabled) }
        _reduceAnimations.value = enabled
    }

    fun addRecentSearch(query: String) {
        val clean = query.trim()
        if (clean.length < 2) return
        val updated = (listOf(clean) + _recentSearches.value.filterNot { it.equals(clean, ignoreCase = true) })
            .take(10)
        saveRecentSearches(updated)
    }

    fun removeRecentSearch(query: String) {
        val updated = _recentSearches.value.filterNot { it == query }
        saveRecentSearches(updated)
    }

    fun clearRecentSearches() {
        saveRecentSearches(emptyList())
    }

    private fun loadRecentSearches(): List<String> {
        val raw = prefs.getString(KEY_RECENT_SEARCHES, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            List(arr.length()) { idx -> arr.optString(idx) }.filter { it.isNotBlank() }
        }.getOrDefault(emptyList())
    }

    private fun saveRecentSearches(items: List<String>) {
        val arr = JSONArray()
        items.forEach { arr.put(it) }
        prefs.edit { putString(KEY_RECENT_SEARCHES, arr.toString()) }
        _recentSearches.value = items
    }

    fun getDisappearingTimer(conversationId: String): Long {
        val key = disappearingKey(conversationId)
        return prefs.getLong(key, _defaultDisappearingTimer.value)
    }

    fun setDisappearingTimerForChat(conversationId: String, durationMillis: Long) {
        prefs.edit {
            putLong(disappearingKey(conversationId), durationMillis)
        }
    }

    fun isRealtimeTextEnabled(conversationId: String): Boolean {
        val chatKey = chatKey(conversationId)
        return if (prefs.contains(chatKey)) {
            prefs.getBoolean(chatKey, _defaultRealtimeText.value)
        } else {
            _defaultRealtimeText.value
        }
    }

    fun setRealtimeTextForChat(conversationId: String, enabled: Boolean) {
        prefs.edit {
            putBoolean(chatKey(conversationId), enabled)
        }
    }

    fun clearAll() {
        prefs.edit { clear() }
        _defaultRealtimeText.value = false
        _wakeScreenOnMessage.value = true
        _showLockscreenPreview.value = true
        _sendReadReceipts.value = true
        _shareOnlineStatus.value = true
        _shareLastSeen.value = true
        _autoDownloadMedia.value = true
        _defaultDisappearingTimer.value = 0L
        _themeMode.value = ThemeModeOption.DARK
        _accentColor.value = AccentColorOption.EMERALD
        _chatWallpaper.value = ChatWallpaperOption.AMBIENT_TEAL
        _fontScale.value = FontScaleOption.DEFAULT
        _reduceAnimations.value = false
        _recentSearches.value = emptyList()
    }

    private fun chatKey(conversationId: String): String = "realtime_$conversationId"
    private fun disappearingKey(conversationId: String): String = "disappearing_$conversationId"

    companion object {
        private const val KEY_DEFAULT_REALTIME_TEXT = "default_realtime_text"
        private const val KEY_WAKE_SCREEN_ON_MESSAGE = "wake_screen_on_message"
        private const val KEY_SHOW_LOCKSCREEN_PREVIEW = "show_lockscreen_preview"
        private const val KEY_SEND_READ_RECEIPTS = "send_read_receipts"
        private const val KEY_SHARE_ONLINE_STATUS = "share_online_status"
        private const val KEY_SHARE_LAST_SEEN = "share_last_seen"
        private const val KEY_AUTO_DOWNLOAD_MEDIA = "auto_download_media"
        private const val KEY_DEFAULT_DISAPPEARING_TIMER = "default_disappearing_timer"
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_ACCENT_COLOR = "accent_color"
        private const val KEY_CHAT_WALLPAPER = "chat_wallpaper"
        private const val KEY_FONT_SCALE = "font_scale"
        private const val KEY_REDUCE_ANIMATIONS = "reduce_animations"
        private const val KEY_RECENT_SEARCHES = "recent_searches"
    }
}
