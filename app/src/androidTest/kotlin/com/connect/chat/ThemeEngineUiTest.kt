package com.connect.chat

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.connect.chat.data.local.models.Conversation
import com.connect.chat.data.local.models.MessageStatus
import com.connect.chat.data.preferences.ThemePreferences
import com.connect.chat.ui.main.ChatsTabContent
import com.connect.chat.ui.settings.AppearanceSettingsContent
import com.connect.chat.ui.theme.AnimationLevel
import com.connect.chat.ui.theme.ConnectTheme
import com.connect.chat.ui.theme.LayoutDensity
import com.connect.chat.ui.theme.ThemeDefaults
import com.connect.chat.ui.theme.ThemeManager
import com.connect.chat.ui.theme.ThemeWallpaperStorage
import com.connect.chat.ui.theme.ZeroTraceThemeId
import kotlinx.coroutines.runBlocking
import android.graphics.Bitmap
import android.net.Uri
import java.io.File
import java.io.FileOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ThemeEngineUiTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun appearanceSettings_switchesThemesAndValidatesHexPicker() {
        var current by mutableStateOf(ThemeDefaults.defaultCustomization(ZeroTraceThemeId.DYNAMIC_PRO))
        var applyCount = 0
        var resetCount = 0

        composeRule.setContent {
            AppearanceSettingsContent(
                customization = current,
                onUpdateCustomization = { current = it },
                onSelectTheme = { id ->
                    current = ThemeDefaults.applyThemePresetPreservingIndependentControls(current, id)
                },
                onApply = { applyCount++ },
                onCancel = {},
                onResetTheme = {
                    resetCount++
                    current = ThemeDefaults.defaultCustomization(ZeroTraceThemeId.DYNAMIC_PRO)
                },
                onBackClick = {}
            )
        }

        val lazyListMatcher = SemanticsMatcher.keyIsDefined(SemanticsActions.ScrollToIndex)

        // All 4 built-in themes appear in Section 1 (scroll horizontally inside Row if needed)
        composeRule.onNodeWithContentDescription("Dynamic Pro theme preview").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Classic Blue theme preview").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithContentDescription("AMOLED theme preview").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Midnight theme preview").performScrollTo().assertIsDisplayed()

        // Tap AMOLED theme preview -> updates state without restarting
        composeRule.onNodeWithContentDescription("AMOLED theme preview").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(ZeroTraceThemeId.AMOLED, current.themeId)
        assertEquals(AnimationLevel.PREMIUM, current.animationLevel)
        assertEquals(LayoutDensity.COMPACT, current.density)

        // Scroll LazyColumn to Section 4 and tap Primary Accent
        composeRule.onNode(lazyListMatcher).performScrollToNode(hasText("Primary Accent"))
        composeRule.onNodeWithText("Primary Accent").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Customize Primary Accent").assertIsDisplayed()

        // Enter invalid hex -> Select Color button disabled
        composeRule.onNodeWithText("Hex Color (#RRGGBB)").performTextClearance()
        composeRule.onNodeWithText("Hex Color (#RRGGBB)").performTextInput("ZZZZZZ")
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Invalid Hex Color").assertIsDisplayed()
        composeRule.onNodeWithText("Select Color").assertIsNotEnabled()

        // Enter low-contrast dark navy color -> contrast warning displays
        composeRule.onNodeWithText("Hex Color (#RRGGBB)").performTextClearance()
        composeRule.onNodeWithText("Hex Color (#RRGGBB)").performTextInput("#0B2038")
        composeRule.waitForIdle()
        composeRule.onNodeWithText("This color may reduce text/icon contrast. Pick a brighter or higher-contrast shade.")
            .assertIsDisplayed()

        // Enter valid bright cyan -> Select Color applies
        composeRule.onNodeWithText("Hex Color (#RRGGBB)").performTextClearance()
        composeRule.onNodeWithText("Hex Color (#RRGGBB)").performTextInput("#19C8FF")
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Select Color").performClick()
        composeRule.waitForIdle()
        assertEquals(0xFF19C8FFL, current.primaryAccentArgb)

        // Scroll to Reset theme & Apply buttons
        composeRule.onNode(lazyListMatcher).performScrollToNode(hasText("Reset theme"))
        composeRule.onNodeWithText("Reset theme").performClick()
        composeRule.waitForIdle()
        assertEquals(1, resetCount)
        assertEquals(ZeroTraceThemeId.DYNAMIC_PRO, current.themeId)

        composeRule.onNode(lazyListMatcher).performScrollToNode(hasText("Apply"))
        composeRule.onNodeWithText("Apply").performClick()
        composeRule.waitForIdle()
        assertEquals(1, applyCount)
    }

    @Test
    fun runtimeThemeSwitch_preservesFilterAndSwipePinMuteFunctionality() {
        var themeState by mutableStateOf(ThemeDefaults.defaultCustomization(ZeroTraceThemeId.DYNAMIC_PRO))
        var pinnedId: String? = null
        var mutedId: String? = null

        val conversations = listOf(
            Conversation(
                id = "conv_1",
                contactId = "c_1",
                contactName = "Sarah Jenkins",
                contactPhoneOrHandle = "@sarah",
                contactAvatarSeed = "sarah",
                lastMessage = "Runtime theme test message",
                lastMessageTimestamp = System.currentTimeMillis() - 60_000L,
                unreadCount = 3,
                isPinned = false,
                isMuted = false,
                isOnline = true,
                lastMessageStatus = MessageStatus.DELIVERED
            ),
            Conversation(
                id = "conv_2",
                contactId = "c_2",
                contactName = "Alex Rivera",
                contactPhoneOrHandle = "@alex",
                contactAvatarSeed = "alex",
                lastMessage = "Already read message",
                lastMessageTimestamp = System.currentTimeMillis() - 120_000L,
                unreadCount = 0,
                isPinned = false,
                isMuted = false,
                isOnline = false,
                lastMessageStatus = MessageStatus.READ
            )
        )

        composeRule.setContent {
            val resolved = ThemeDefaults.resolveConfig(themeState)
            ConnectTheme(themeConfig = resolved) {
                ChatsTabContent(
                    conversations = conversations,
                    onConversationClick = {},
                    onSwipePin = { pinnedId = it.id },
                    onSwipeMute = { mutedId = it.id }
                )
            }
        }

        // Select "Unread (1)" filter so only Sarah Jenkins shows
        composeRule.onNodeWithText("Unread", substring = true).performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Sarah Jenkins").assertIsDisplayed()
        composeRule.onNodeWithText("Alex Rivera").assertDoesNotExist()

        // Switch theme at runtime to AMOLED & Spacious -> Unread filter state & item stay intact
        composeRule.runOnUiThread {
            themeState = themeState.copy(
                themeId = ZeroTraceThemeId.AMOLED,
                density = LayoutDensity.SPACIOUS,
                animationLevel = AnimationLevel.OFF
            )
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Sarah Jenkins").assertIsDisplayed()
        composeRule.onNodeWithText("Alex Rivera").assertDoesNotExist()

        // Swipe right to Pin Sarah Jenkins under AMOLED + Spacious + OFF animations
        val sarahRowMatcher = hasClickAction() and hasAnyDescendant(hasText("Sarah Jenkins"))
        composeRule.onNode(sarahRowMatcher, useUnmergedTree = true).performTouchInput {
            swipeRight(startX = width * 0.18f, endX = width * 0.85f, durationMillis = 300)
        }
        composeRule.waitUntil(3_000L) { pinnedId == "conv_1" }
        assertEquals("conv_1", pinnedId)

        // Switch to Midnight & Cinematic animation, reset filter to All, and swipe left to Mute Alex Rivera
        composeRule.runOnUiThread {
            themeState = themeState.copy(
                themeId = ZeroTraceThemeId.MIDNIGHT,
                animationLevel = AnimationLevel.CINEMATIC
            )
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("All", substring = true).performClick()
        composeRule.waitForIdle()
        val alexRowMatcher = hasClickAction() and hasAnyDescendant(hasText("Alex Rivera"))
        composeRule.onNode(alexRowMatcher, useUnmergedTree = true).performTouchInput {
            swipeLeft(startX = width * 0.82f, endX = width * 0.15f, durationMillis = 300)
        }
        composeRule.waitUntil(3_000L) { mutedId == "conv_2" }
        assertEquals("conv_2", mutedId)
    }

    @Test
    fun themePreferences_persistsAcrossManagerInstancesOnAndroidContext() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefsName = "test_zerotrace_theme_prefs_${System.nanoTime()}"
        val prefs1 = ThemePreferences(context, prefsName = prefsName)
        val manager1 = ThemeManager(prefs1)

        manager1.selectTheme(ZeroTraceThemeId.MIDNIGHT)
        manager1.setAnimationLevel(AnimationLevel.CINEMATIC)
        manager1.setLayoutDensity(LayoutDensity.BALANCED)
        manager1.setCustomPrimaryAccent(0xFF19C8FFL)

        val prefs2 = ThemePreferences(context, prefsName = prefsName)
        val manager2 = ThemeManager(prefs2)
        val restored = manager2.customization.value

        assertEquals(ZeroTraceThemeId.MIDNIGHT, restored.themeId)
        assertEquals(AnimationLevel.CINEMATIC, restored.animationLevel)
        assertEquals(LayoutDensity.BALANCED, restored.density)
        assertTrue(restored.customAccentEnabled)
        assertEquals(0xFF19C8FFL, restored.primaryAccentArgb)

        manager2.resetToDefaults()
        assertEquals(ZeroTraceThemeId.DYNAMIC_PRO, manager2.customization.value.themeId)

        context.deleteSharedPreferences(prefsName)
    }

    @Test
    fun localChatWallpaper_savesPersistsAndRemovesInAppearanceSettings() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val sourceFile = File(context.cacheDir, "test_wallpaper_src_${System.nanoTime()}.jpg")
        val bmp = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(android.graphics.Color.CYAN)
        FileOutputStream(sourceFile).use { out ->
            bmp.compress(Bitmap.CompressFormat.JPEG, 90, out)
        }
        bmp.recycle()

        val savedPath = runBlocking {
            ThemeWallpaperStorage.saveLocalWallpaperFromUri(context, Uri.fromFile(sourceFile)).getOrThrow()
        }
        sourceFile.delete()
        assertTrue(File(savedPath).exists())

        val prefsName = "test_wallpaper_prefs_${System.nanoTime()}"
        val manager1 = ThemeManager(ThemePreferences(context, prefsName = prefsName))
        manager1.setLocalChatWallpaper(savedPath, dimAlpha = 0.50f)

        val manager2 = ThemeManager(ThemePreferences(context, prefsName = prefsName))
        assertEquals(savedPath, manager2.customization.value.chatWallpaperPath)
        assertEquals(0.50f, manager2.customization.value.chatWallpaperDimAlpha, 0.001f)

        var uiState by mutableStateOf(ThemeDefaults.defaultCustomization(ZeroTraceThemeId.DYNAMIC_PRO))
        var pickerInvoked = 0

        composeRule.setContent {
            AppearanceSettingsContent(
                customization = uiState,
                onUpdateCustomization = { uiState = it },
                onSelectTheme = { id ->
                    uiState = ThemeDefaults.applyThemePresetPreservingIndependentControls(uiState, id)
                },
                onPickLocalWallpaper = {
                    pickerInvoked++
                    uiState = uiState.copy(chatWallpaperPath = savedPath, chatWallpaperDimAlpha = 0.50f)
                },
                onApply = {},
                onCancel = {},
                onResetTheme = {},
                onBackClick = {}
            )
        }

        val lazyListMatcher = SemanticsMatcher.keyIsDefined(SemanticsActions.ScrollToIndex)
        composeRule.onNode(lazyListMatcher).performScrollToNode(hasText("Add Local Wallpaper"))
        composeRule.onNodeWithText("Add Local Wallpaper").performClick()
        composeRule.waitForIdle()

        assertEquals(1, pickerInvoked)
        assertEquals(savedPath, uiState.chatWallpaperPath)
        composeRule.onNode(lazyListMatcher).performScrollToNode(hasText("Change Wallpaper"))
        composeRule.onNodeWithText("Change Wallpaper").assertIsDisplayed()
        composeRule.onNodeWithText("Background Dimming").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Remove").performScrollTo().performClick()
        composeRule.waitForIdle()

        assertNull(uiState.chatWallpaperPath)
        assertFalse(uiState.hasLocalChatWallpaper)
        composeRule.onNodeWithText("Add Local Wallpaper").performScrollTo().assertIsDisplayed()

        ThemeWallpaperStorage.deleteManagedWallpaperFile(context, savedPath)
        context.deleteSharedPreferences(prefsName)
    }

    @Test
    fun customMessageBackground_allowsChoosingSentAndReceivedColorsAndReset() {
        var uiState by mutableStateOf(ThemeDefaults.defaultCustomization(ZeroTraceThemeId.DYNAMIC_PRO))

        composeRule.setContent {
            AppearanceSettingsContent(
                customization = uiState,
                onUpdateCustomization = { uiState = it },
                onSelectTheme = { id ->
                    uiState = ThemeDefaults.applyThemePresetPreservingIndependentControls(uiState, id)
                },
                onApply = {},
                onCancel = {},
                onResetTheme = {},
                onBackClick = {}
            )
        }

        val lazyListMatcher = SemanticsMatcher.keyIsDefined(SemanticsActions.ScrollToIndex)
        composeRule.onNode(lazyListMatcher).performScrollToNode(hasText("Custom Message Background"))
        composeRule.onNodeWithContentDescription("Toggle Custom Message Background").performClick()
        composeRule.waitForIdle()

        assertTrue(uiState.customMessageBackgroundEnabled)
        composeRule.onNode(lazyListMatcher).performScrollToNode(hasText("Sent Message Color"))
        composeRule.onNodeWithText("Sent Message Color").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Customize Sent Message Color").assertIsDisplayed()

        // Low-contrast background blend warns user
        composeRule.onNodeWithText("Hex Color (#RRGGBB)").performTextClearance()
        composeRule.onNodeWithText("Hex Color (#RRGGBB)").performTextInput("#071628")
        composeRule.waitForIdle()
        composeRule.onNodeWithText("This bubble color is close to your chat background. Pick a shade with clearer separation.")
            .assertIsDisplayed()

        // Choose Deep Emerald (#0E5E4F)
        composeRule.onNodeWithText("Hex Color (#RRGGBB)").performTextClearance()
        composeRule.onNodeWithText("Hex Color (#RRGGBB)").performTextInput("#0E5E4F")
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Select Color").performClick()
        composeRule.waitForIdle()
        assertEquals(0xFF0E5E4FL, uiState.customOutgoingBubbleArgb)

        // Choose Received swatch Pure White via quick preset
        composeRule.onNode(lazyListMatcher).performScrollToNode(hasText("Received Message Color"))
        composeRule.onNodeWithContentDescription("Received swatch Pure White").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(0xFFFFFFFFL, uiState.customIncomingBubbleArgb)

        // Reset Message Colors clears overrides
        composeRule.onNode(lazyListMatcher).performScrollToNode(hasText("Reset Message Colors"))
        composeRule.onNodeWithText("Reset Message Colors").performClick()
        composeRule.waitForIdle()
        assertFalse(uiState.customMessageBackgroundEnabled)
        assertNull(uiState.customOutgoingBubbleArgb)
        assertNull(uiState.customIncomingBubbleArgb)
    }
}
