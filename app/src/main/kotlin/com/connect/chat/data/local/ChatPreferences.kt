package com.connect.chat.data.local

import android.content.Context
import androidx.core.content.edit
import com.connect.chat.data.ai.SmartReplySettings
import com.connect.chat.data.ai.SmartReplyStyle
import com.connect.chat.data.local.models.DiscoverabilitySettings
import com.connect.chat.data.local.models.DiscoverabilityVisibility
import com.connect.chat.data.local.models.ProfilePhotoVisibility
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray

enum class ThemeModeOption(val label: String) {
    DARK("Dark (ZeroTrace)"),
    LIGHT("Light"),
    SYSTEM("Follow System")
}

enum class AccentColorOption(val label: String, val hex: Long) {
    ELECTRIC_BLUE("Electric Blue", 0xFF0878F9),
    CYBER_CYAN("Cyber Cyan", 0xFF19C8FF),
    SKY_BLUE("Sky Tertiary", 0xFF56A9FF)
}

enum class ChatWallpaperOption(val label: String) {
    MIDNIGHT_NAVY("Midnight Navy"),
    DEEP_SPACE("Deep Obsidian"),
    BLUE_HORIZON("Electric Blue Glow"),
    MINIMAL_MATTE("Minimal Matte")
}

enum class FontScaleOption(val label: String, val scale: Float) {
    SMALL("Compact", 0.90f),
    DEFAULT("Standard", 1.0f),
    LARGE("Large", 1.12f),
    EXTRA_LARGE("Extra Large", 1.24f)
}

class ChatPreferences(
    context: Context,
    prefsName: String = "connect_chat_prefs"
) {
    private val prefs = context.getSharedPreferences(prefsName, Context.MODE_PRIVATE)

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
        runCatching { AccentColorOption.valueOf(prefs.getString(KEY_ACCENT_COLOR, AccentColorOption.ELECTRIC_BLUE.name)!!) }
            .getOrDefault(AccentColorOption.ELECTRIC_BLUE)
    )
    val accentColor = _accentColor.asStateFlow()

    private val _chatWallpaper = MutableStateFlow(
        runCatching { ChatWallpaperOption.valueOf(prefs.getString(KEY_CHAT_WALLPAPER, ChatWallpaperOption.MIDNIGHT_NAVY.name)!!) }
            .getOrDefault(ChatWallpaperOption.MIDNIGHT_NAVY)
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

    private val _recentEmojis = MutableStateFlow(loadRecentEmojis())
    val recentEmojis = _recentEmojis.asStateFlow()

    private val _smartReplySettings = MutableStateFlow(loadSmartReplySettings())
    val smartReplySettings = _smartReplySettings.asStateFlow()

    @Volatile
    private var activeDiscoverabilityUid: String = ""

    private val _discoverabilitySettings = MutableStateFlow(DiscoverabilitySettings())
    val discoverabilitySettings = _discoverabilitySettings.asStateFlow()

    private val _profilePhotoVisibility = MutableStateFlow(ProfilePhotoVisibility.CONTACTS)
    val profilePhotoVisibility = _profilePhotoVisibility.asStateFlow()

    fun bindProfilePhotoVisibilityUser(uid: String): ProfilePhotoVisibility {
        activeDiscoverabilityUid = uid
        val loaded = getProfilePhotoVisibility(uid)
        _profilePhotoVisibility.value = loaded
        return loaded
    }

    fun getProfilePhotoVisibility(uid: String): ProfilePhotoVisibility {
        if (uid.isBlank()) return ProfilePhotoVisibility.CONTACTS
        val raw = prefs.getString(photoVisKey(uid), ProfilePhotoVisibility.CONTACTS.name)
        return runCatching {
            ProfilePhotoVisibility.valueOf(raw ?: ProfilePhotoVisibility.CONTACTS.name)
        }.getOrDefault(ProfilePhotoVisibility.CONTACTS)
    }

    fun setProfilePhotoVisibility(uid: String, visibility: ProfilePhotoVisibility): ProfilePhotoVisibility {
        if (uid.isNotBlank()) {
            prefs.edit {
                putString(photoVisKey(uid), visibility.name)
            }
        }
        if (uid == activeDiscoverabilityUid || activeDiscoverabilityUid.isBlank()) {
            activeDiscoverabilityUid = uid
            _profilePhotoVisibility.value = visibility
        }
        return visibility
    }

    fun clearProfilePhotoVisibilityForUser(uid: String) {
        if (uid.isNotBlank()) {
            prefs.edit { remove(photoVisKey(uid)) }
        }
        if (uid == activeDiscoverabilityUid) {
            _profilePhotoVisibility.value = ProfilePhotoVisibility.CONTACTS
        }
    }

    private fun photoVisKey(uid: String): String = "photo_vis_$uid"

    fun bindDiscoverabilityUser(uid: String): DiscoverabilitySettings {
        activeDiscoverabilityUid = uid
        val loaded = getDiscoverability(uid)
        _discoverabilitySettings.value = loaded
        return loaded
    }

    fun getDiscoverability(uid: String): DiscoverabilitySettings {
        if (uid.isBlank()) return DiscoverabilitySettings()
        val visRaw = prefs.getString(discKey(uid, "visibility"), DiscoverabilityVisibility.NOBODY.name)
        val visibility = runCatching { DiscoverabilityVisibility.valueOf(visRaw ?: DiscoverabilityVisibility.NOBODY.name) }
            .getOrDefault(DiscoverabilityVisibility.NOBODY)
        return DiscoverabilitySettings(
            visibility = visibility,
            searchableByUsername = prefs.getBoolean(discKey(uid, "username"), true),
            searchableByEmail = prefs.getBoolean(discKey(uid, "email"), false),
            searchableByPhone = prefs.getBoolean(discKey(uid, "phone"), false),
            contactDiscoveryEnabled = prefs.getBoolean(discKey(uid, "contacts"), false)
        )
    }

    fun setDiscoverability(uid: String, settings: DiscoverabilitySettings): DiscoverabilitySettings {
        if (uid.isNotBlank()) {
            prefs.edit {
                putString(discKey(uid, "visibility"), settings.visibility.name)
                putBoolean(discKey(uid, "username"), settings.searchableByUsername)
                putBoolean(discKey(uid, "email"), settings.searchableByEmail)
                putBoolean(discKey(uid, "phone"), settings.searchableByPhone)
                putBoolean(discKey(uid, "contacts"), settings.contactDiscoveryEnabled)
            }
        }
        if (uid == activeDiscoverabilityUid || activeDiscoverabilityUid.isBlank()) {
            activeDiscoverabilityUid = uid
            _discoverabilitySettings.value = settings
        }
        return settings
    }

    fun clearDiscoverabilityForUser(uid: String) {
        if (uid.isNotBlank()) {
            prefs.edit {
                remove(discKey(uid, "visibility"))
                remove(discKey(uid, "username"))
                remove(discKey(uid, "email"))
                remove(discKey(uid, "phone"))
                remove(discKey(uid, "contacts"))
            }
        }
        if (uid == activeDiscoverabilityUid) {
            _discoverabilitySettings.value = DiscoverabilitySettings()
        }
    }

    private fun discKey(uid: String, field: String): String = "disc_${uid}_$field"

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
        _accentColor.value = AccentColorOption.ELECTRIC_BLUE
        _chatWallpaper.value = ChatWallpaperOption.MIDNIGHT_NAVY
        _fontScale.value = FontScaleOption.DEFAULT
        _reduceAnimations.value = false
        _recentSearches.value = emptyList()
        _recentEmojis.value = emptyList()
        _smartReplySettings.value = SmartReplySettings()
        _discoverabilitySettings.value = DiscoverabilitySettings()
        _profilePhotoVisibility.value = ProfilePhotoVisibility.CONTACTS
        activeDiscoverabilityUid = ""
    }

    fun savePendingInvite(token: String, referralCode: String) {
        prefs.edit {
            putString(KEY_PENDING_INVITE_TOKEN, token.trim())
            putString(KEY_PENDING_INVITE_CODE, referralCode.trim())
        }
    }

    fun getPendingInvite(): Pair<String, String>? {
        val token = prefs.getString(KEY_PENDING_INVITE_TOKEN, "").orEmpty()
        val code = prefs.getString(KEY_PENDING_INVITE_CODE, "").orEmpty()
        return if (token.isNotBlank() || code.isNotBlank()) token to code else null
    }

    fun clearPendingInvite() {
        prefs.edit {
            remove(KEY_PENDING_INVITE_TOKEN)
            remove(KEY_PENDING_INVITE_CODE)
        }
    }

    fun isInstallReferrerChecked(): Boolean = prefs.getBoolean(KEY_INSTALL_REFERRER_CHECKED, false)

    fun setInstallReferrerChecked(checked: Boolean) {
        prefs.edit { putBoolean(KEY_INSTALL_REFERRER_CHECKED, checked) }
    }

    fun setPostRegistrationReferralPromptPending(uid: String, pending: Boolean) {
        if (uid.isBlank()) return
        prefs.edit { putBoolean("post_reg_ref_prompt_$uid", pending) }
    }

    fun isPostRegistrationReferralPromptPending(uid: String): Boolean {
        if (uid.isBlank()) return false
        return prefs.getBoolean("post_reg_ref_prompt_$uid", false)
    }

    fun addRecentEmoji(emoji: String) {
        val clean = emoji.trim()
        if (clean.isEmpty()) return
        val updated = (listOf(clean) + _recentEmojis.value.filterNot { it == clean }).take(24)
        val arr = JSONArray()
        updated.forEach { arr.put(it) }
        prefs.edit { putString(KEY_RECENT_EMOJIS, arr.toString()) }
        _recentEmojis.value = updated
    }

    private fun loadRecentEmojis(): List<String> {
        val raw = prefs.getString(KEY_RECENT_EMOJIS, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            List(arr.length()) { idx -> arr.optString(idx) }.filter { it.isNotBlank() }
        }.getOrDefault(emptyList())
    }

    private fun loadSmartReplySettings(): SmartReplySettings {
        val styleRaw = prefs.getString(KEY_SMART_REPLY_STYLE, SmartReplyStyle.SHORT_NATURAL.name)
        val style = runCatching {
            SmartReplyStyle.valueOf(styleRaw ?: SmartReplyStyle.SHORT_NATURAL.name)
        }.getOrDefault(SmartReplyStyle.SHORT_NATURAL)
        return SmartReplySettings(
            enabled = prefs.getBoolean(KEY_SMART_REPLY_ENABLED, false),
            consentGranted = prefs.getBoolean(KEY_SMART_REPLY_CONSENT, false),
            consentTimestamp = prefs.getLong(KEY_SMART_REPLY_CONSENT_AT, 0L),
            preferredStyle = style
        )
    }

    fun setSmartReplyEnabled(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_SMART_REPLY_ENABLED, enabled) }
        _smartReplySettings.value = _smartReplySettings.value.copy(enabled = enabled)
    }

    fun grantSmartReplyConsent(enableFeature: Boolean = true) {
        val now = System.currentTimeMillis()
        prefs.edit {
            putBoolean(KEY_SMART_REPLY_CONSENT, true)
            putLong(KEY_SMART_REPLY_CONSENT_AT, now)
            if (enableFeature) putBoolean(KEY_SMART_REPLY_ENABLED, true)
        }
        _smartReplySettings.value = _smartReplySettings.value.copy(
            consentGranted = true,
            consentTimestamp = now,
            enabled = if (enableFeature) true else _smartReplySettings.value.enabled
        )
    }

    fun revokeSmartReplyConsent() {
        prefs.edit {
            putBoolean(KEY_SMART_REPLY_CONSENT, false)
            putLong(KEY_SMART_REPLY_CONSENT_AT, 0L)
            putBoolean(KEY_SMART_REPLY_ENABLED, false)
        }
        _smartReplySettings.value = _smartReplySettings.value.copy(
            enabled = false,
            consentGranted = false,
            consentTimestamp = 0L
        )
    }

    fun setSmartReplyStyle(style: SmartReplyStyle) {
        prefs.edit { putString(KEY_SMART_REPLY_STYLE, style.name) }
        _smartReplySettings.value = _smartReplySettings.value.copy(preferredStyle = style)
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
        private const val KEY_RECENT_EMOJIS = "recent_emojis"
        private const val KEY_SMART_REPLY_ENABLED = "smart_reply_enabled"
        private const val KEY_SMART_REPLY_CONSENT = "smart_reply_consent_granted"
        private const val KEY_SMART_REPLY_CONSENT_AT = "smart_reply_consent_at"
        private const val KEY_SMART_REPLY_STYLE = "smart_reply_style"
        private const val KEY_PENDING_INVITE_TOKEN = "pending_invite_token"
        private const val KEY_PENDING_INVITE_CODE = "pending_invite_code"
        private const val KEY_INSTALL_REFERRER_CHECKED = "install_referrer_checked"
    }
}
