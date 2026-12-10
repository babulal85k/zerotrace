package com.connect.chat

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.connect.chat.data.local.models.SystemConfig
import com.connect.chat.data.local.models.SystemFeature
import com.connect.chat.ui.admin.FeatureControlsTab
import com.connect.chat.ui.admin.SuperAdminKillSwitchBar
import com.connect.chat.ui.common.MaintenanceModeScreen
import com.connect.chat.ui.theme.ConnectTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SuperAdminKillSwitchUiTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun oneTapKillSwitchBar_togglesBetweenActiveAndDisabledInSingleTap() {
        var latestToggle: Boolean? = null

        composeRule.setContent {
            ConnectTheme(darkTheme = true) {
                var config by remember { mutableStateOf(SystemConfig()) }
                SuperAdminKillSwitchBar(
                    isAppDisabled = config.maintenanceMode,
                    isBusy = false,
                    disabledMessage = config.maintenanceMessage,
                    updatedAt = 0L,
                    onToggleAppDisabled = { disable ->
                        latestToggle = disable
                        config = config.withGlobalAppDisabled(disable)
                    }
                )
            }
        }

        composeRule.onNodeWithText("APP ACTIVE").assertIsDisplayed()
        composeRule.onNodeWithText("Disable App").assertIsDisplayed().performClick()

        assertEquals(true, latestToggle)
        composeRule.onNodeWithText("APP DISABLED FOR ALL").assertIsDisplayed()
        composeRule.onNodeWithText(SystemConfig.DEFAULT_APP_DISABLED_MESSAGE).assertIsDisplayed()
        composeRule.onNodeWithText("Re-enable App").assertIsDisplayed().performClick()

        assertEquals(false, latestToggle)
        composeRule.onNodeWithText("APP ACTIVE").assertIsDisplayed()
        composeRule.onNodeWithText("Disable App").assertIsDisplayed()
    }

    @Test
    fun maintenanceModeScreen_displaysDisabledBannerAndActions() {
        var refreshed = false
        var signedOut = false

        composeRule.setContent {
            ConnectTheme(darkTheme = true) {
                MaintenanceModeScreen(
                    config = SystemConfig().withGlobalAppDisabled(true),
                    onRefresh = { refreshed = true },
                    onSignOut = { signedOut = true }
                )
            }
        }

        composeRule.onNodeWithText("App Temporarily Disabled").assertIsDisplayed()
        composeRule.onNodeWithText(SystemConfig.DEFAULT_APP_DISABLED_MESSAGE).assertIsDisplayed()
        composeRule.onNodeWithText("Retry").performClick()
        assertTrue(refreshed)
        composeRule.onNodeWithText("Sign Out").performClick()
        assertTrue(signedOut)
    }

    @Test
    fun featureControlsTab_togglesFeatureAndEnablesAllInOneTap() {
        var lastToggledFeature: SystemFeature? = null
        var lastToggledValue: Boolean? = null
        var enableAllInvoked = false

        composeRule.setContent {
            ConnectTheme(darkTheme = true) {
                var config by remember { mutableStateOf(SystemConfig()) }
                FeatureControlsTab(
                    config = config,
                    isBusy = false,
                    onToggleFeature = { feature, enabled ->
                        lastToggledFeature = feature
                        lastToggledValue = enabled
                        config = config.withFeatureEnabled(feature, enabled)
                    },
                    onEnableAllFeatures = {
                        enableAllInvoked = true
                        config = config.withAllFeaturesEnabled()
                    }
                )
            }
        }

        composeRule.onNodeWithText("Real-Time Feature Controls").assertIsDisplayed()
        composeRule.onNodeWithText("17 / 17 ON").assertIsDisplayed()
        composeRule.onNodeWithText("All (17)").assertIsDisplayed()

        // Toggle Chat Messaging off
        composeRule.onNodeWithContentDescription("Toggle Chat Messaging").performClick()
        assertEquals(SystemFeature.MESSAGING, lastToggledFeature)
        assertEquals(false, lastToggledValue)
        composeRule.onNodeWithText("16 / 17 ON").assertIsDisplayed()

        // One-tap Enable All Features restores 17 / 17 ON
        composeRule.onNodeWithText("Enable All Features (1 off)").assertIsDisplayed().performClick()
        assertTrue(enableAllInvoked)
        composeRule.onNodeWithText("17 / 17 ON").assertIsDisplayed()
    }
}
