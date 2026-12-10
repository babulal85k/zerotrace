package com.connect.chat.ui.settings

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AddComment
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ColorLens
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.connect.chat.ConnectApp
import com.connect.chat.data.local.FontScaleOption
import com.connect.chat.data.local.ThemeModeOption
import com.connect.chat.ui.components.ZeroTraceBrandMark
import com.connect.chat.ui.components.ZeroTraceSectionTag
import com.connect.chat.ui.components.ZeroTraceStatusChip
import com.connect.chat.ui.theme.AnimationLevel
import com.connect.chat.ui.theme.BackgroundEffect
import com.connect.chat.ui.theme.BorderIntensity
import com.connect.chat.ui.theme.ChatWallpaperLayer
import com.connect.chat.ui.theme.ConnectAmbientBackground
import com.connect.chat.ui.theme.ConnectTheme
import com.connect.chat.ui.theme.GlassCard
import com.connect.chat.ui.theme.GlowIntensity
import com.connect.chat.ui.theme.LayoutDensity
import com.connect.chat.ui.theme.LocalThemeConfig
import com.connect.chat.ui.theme.LocalZeroTraceTokens
import com.connect.chat.ui.theme.ThemeColorUtils
import com.connect.chat.ui.theme.ThemeConfig
import com.connect.chat.ui.theme.ThemeCustomization
import com.connect.chat.ui.theme.ThemeDefaults
import com.connect.chat.ui.theme.ThemeManager
import com.connect.chat.ui.theme.ThemeWallpaperStorage
import com.connect.chat.ui.theme.ZeroTraceThemeId
import com.connect.chat.ui.theme.ZeroTraceThemeTokens
import com.connect.chat.ui.theme.themeGlow
import kotlinx.coroutines.launch

private enum class CustomColorTarget(val label: String) {
    PRIMARY("Primary Accent"),
    SECONDARY("Secondary Accent"),
    TERTIARY("Tertiary Accent"),
    GLOW("Glow Color"),
    OUTGOING_BUBBLE("Sent Message Color"),
    INCOMING_BUBBLE("Received Message Color")
}

@Composable
fun AppearanceSettingsScreen(
    onBackClick: () -> Unit,
    themeManager: ThemeManager = ConnectApp.instance.themeManager
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val initialSnapshot = remember { themeManager.customization.value }
    val activeCustomization by themeManager.customization.collectAsStateWithLifecycle()
    val systemReducedMotion by themeManager.systemReducedMotion.collectAsStateWithLifecycle()
    val stagedWallpapers = remember { mutableStateListOf<String>() }

    val wallpaperPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                ThemeWallpaperStorage.saveLocalWallpaperFromUri(context, uri)
                    .onSuccess { savedPath ->
                        stagedWallpapers.add(savedPath)
                        themeManager.setLocalChatWallpaper(savedPath)
                        Toast.makeText(context, "Chat wallpaper updated", Toast.LENGTH_SHORT).show()
                    }
                    .onFailure { err ->
                        Toast.makeText(
                            context,
                            err.message ?: "Unable to load selected wallpaper image.",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
            }
        }
    }

    AppearanceSettingsContent(
        customization = activeCustomization,
        systemReducedMotion = systemReducedMotion,
        onUpdateCustomization = { next ->
            themeManager.applyCustomization(next)
            if (ConnectApp.isInitialized) {
                ConnectApp.instance.chatPreferences.setThemeMode(next.themeMode)
                ConnectApp.instance.chatPreferences.setFontScale(next.fontScale)
                ConnectApp.instance.chatPreferences.setReduceAnimations(next.animationLevel == AnimationLevel.OFF)
            }
        },
        onSelectTheme = { id ->
            themeManager.selectTheme(id, preserveIndependentSettings = true)
        },
        onPickLocalWallpaper = {
            wallpaperPicker.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
            )
        },
        onApply = {
            themeManager.applyCustomization(activeCustomization)
            ThemeWallpaperStorage.pruneUnusedWallpapers(context, activeCustomization.chatWallpaperPath)
            Toast.makeText(context, "Appearance applied", Toast.LENGTH_SHORT).show()
            onBackClick()
        },
        onCancel = {
            stagedWallpapers
                .filter { it != initialSnapshot.chatWallpaperPath }
                .forEach { ThemeWallpaperStorage.deleteManagedWallpaperFile(context, it) }
            themeManager.applyCustomization(initialSnapshot)
            if (ConnectApp.isInitialized) {
                ConnectApp.instance.chatPreferences.setThemeMode(initialSnapshot.themeMode)
                ConnectApp.instance.chatPreferences.setFontScale(initialSnapshot.fontScale)
                ConnectApp.instance.chatPreferences.setReduceAnimations(initialSnapshot.animationLevel == AnimationLevel.OFF)
            }
            onBackClick()
        },
        onResetTheme = {
            themeManager.resetToDefaults()
            ThemeWallpaperStorage.pruneUnusedWallpapers(context, keepPath = null)
            if (ConnectApp.isInitialized) {
                val defaults = ThemeDefaults.defaultCustomization()
                ConnectApp.instance.chatPreferences.setThemeMode(defaults.themeMode)
                ConnectApp.instance.chatPreferences.setFontScale(defaults.fontScale)
                ConnectApp.instance.chatPreferences.setReduceAnimations(false)
            }
            Toast.makeText(context, "Reset to Dynamic Pro defaults", Toast.LENGTH_SHORT).show()
        },
        onBackClick = onBackClick
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppearanceSettingsContent(
    customization: ThemeCustomization,
    systemReducedMotion: Boolean = false,
    onUpdateCustomization: (ThemeCustomization) -> Unit,
    onSelectTheme: (ZeroTraceThemeId) -> Unit,
    onPickLocalWallpaper: () -> Unit = {},
    onApply: () -> Unit,
    onCancel: () -> Unit,
    onResetTheme: () -> Unit,
    onBackClick: () -> Unit
) {
    val previewConfig = remember(customization, systemReducedMotion) {
        ThemeDefaults.resolveConfig(customization, systemReducedMotion)
    }

    var colorPickerTarget by remember { mutableStateOf<CustomColorTarget?>(null) }

    ConnectTheme(themeConfig = previewConfig) {
        val tokens = LocalZeroTraceTokens.current
        val config = LocalThemeConfig.current
        val dims = config.dimensions

        colorPickerTarget?.let { target ->
            val isBubbleTarget = target == CustomColorTarget.OUTGOING_BUBBLE ||
                target == CustomColorTarget.INCOMING_BUBBLE
            val currentArgb = when (target) {
                CustomColorTarget.PRIMARY -> customization.primaryAccentArgb
                CustomColorTarget.SECONDARY -> customization.secondaryAccentArgb
                CustomColorTarget.TERTIARY -> customization.tertiaryAccentArgb
                CustomColorTarget.GLOW -> customization.glowColorArgb
                CustomColorTarget.OUTGOING_BUBBLE -> customization.customOutgoingBubbleArgb
                    ?: (previewConfig.colors.outgoingBubbleStart.toArgb().toLong() and 0xFFFFFFFFL)
                CustomColorTarget.INCOMING_BUBBLE -> customization.customIncomingBubbleArgb
                    ?: (previewConfig.colors.incomingBubble.toArgb().toLong() and 0xFFFFFFFFL)
            }
            val swatches = when (target) {
                CustomColorTarget.PRIMARY -> ThemeDefaults.accentSwatches
                CustomColorTarget.SECONDARY -> ThemeDefaults.secondarySwatches
                CustomColorTarget.TERTIARY -> ThemeDefaults.secondarySwatches
                CustomColorTarget.GLOW -> ThemeDefaults.glowSwatches
                CustomColorTarget.OUTGOING_BUBBLE -> ThemeDefaults.outgoingBubbleSwatches
                CustomColorTarget.INCOMING_BUBBLE -> ThemeDefaults.incomingBubbleSwatches
            }
            HexColorPickerDialog(
                targetLabel = target.label,
                initialArgb = currentArgb,
                surfaceColor = if (isBubbleTarget) config.colors.background else config.colors.surfaceContainer,
                swatches = swatches,
                isBubbleBackground = isBubbleTarget,
                onDismiss = { colorPickerTarget = null },
                onConfirm = { newArgb ->
                    val updated = when (target) {
                        CustomColorTarget.PRIMARY -> customization.copy(
                            customAccentEnabled = true,
                            primaryAccentArgb = newArgb
                        )
                        CustomColorTarget.SECONDARY -> customization.copy(
                            customAccentEnabled = true,
                            secondaryAccentArgb = newArgb
                        )
                        CustomColorTarget.TERTIARY -> customization.copy(
                            customAccentEnabled = true,
                            tertiaryAccentArgb = newArgb
                        )
                        CustomColorTarget.GLOW -> customization.copy(
                            customGlowEnabled = true,
                            glowColorArgb = newArgb
                        )
                        CustomColorTarget.OUTGOING_BUBBLE -> customization.copy(
                            customMessageBackgroundEnabled = true,
                            customOutgoingBubbleArgb = newArgb
                        )
                        CustomColorTarget.INCOMING_BUBBLE -> customization.copy(
                            customMessageBackgroundEnabled = true,
                            customIncomingBubbleArgb = newArgb
                        )
                    }
                    onUpdateCustomization(updated)
                    colorPickerTarget = null
                },
                onResetToThemeDefault = {
                    val preset = ThemeDefaults.defaultCustomization(customization.themeId)
                    val updated = when (target) {
                        CustomColorTarget.PRIMARY -> customization.copy(primaryAccentArgb = preset.primaryAccentArgb)
                        CustomColorTarget.SECONDARY -> customization.copy(secondaryAccentArgb = preset.secondaryAccentArgb)
                        CustomColorTarget.TERTIARY -> customization.copy(tertiaryAccentArgb = preset.tertiaryAccentArgb)
                        CustomColorTarget.GLOW -> customization.copy(glowColorArgb = preset.glowColorArgb)
                        CustomColorTarget.OUTGOING_BUBBLE -> customization.copy(
                            customOutgoingBubbleArgb = null,
                            customMessageBackgroundEnabled = customization.customIncomingBubbleArgb != null
                        )
                        CustomColorTarget.INCOMING_BUBBLE -> customization.copy(
                            customIncomingBubbleArgb = null,
                            customMessageBackgroundEnabled = customization.customOutgoingBubbleArgb != null
                        )
                    }
                    onUpdateCustomization(updated)
                    colorPickerTarget = null
                }
            )
        }

        ConnectAmbientBackground {
            Scaffold(
                containerColor = Color.Transparent,
                topBar = {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(config.gradients.headerBrush)
                            .statusBarsPadding()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = RoundedCornerShape(13.dp),
                                color = tokens.surface,
                                border = BorderStroke(0.75.dp, tokens.divider),
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(13.dp))
                                    .clickable(role = Role.Button, onClick = onBackClick)
                                    .semantics { contentDescription = "Back to Settings" }
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        Icons.AutoMirrored.Filled.ArrowBack,
                                        contentDescription = "Back",
                                        tint = tokens.primaryText,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.width(12.dp))

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Appearance & Theme Engine",
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = tokens.primaryText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${customization.themeId.displayName} • ${customization.animationLevel.label} • ${customization.density.label}",
                                    fontSize = 11.5.sp,
                                    color = tokens.primaryAccent,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            ZeroTraceStatusChip(
                                text = "LIVE",
                                accent = tokens.success
                            )
                        }
                        HorizontalDivider(color = tokens.divider.copy(alpha = 0.35f), thickness = 0.6.dp)
                    }
                }
            ) { innerPadding ->
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentPadding = PaddingValues(
                        start = dims.screenHorizontalPadding,
                        end = dims.screenHorizontalPadding,
                        top = 12.dp,
                        bottom = 36.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(dims.sectionGap)
                ) {
                    // SECTION 1: BUILT-IN THEMES
                    item(key = "sec_themes_tag") {
                        ZeroTraceSectionTag(
                            label = "Section 1 • Themes",
                            trailing = "Tap to apply immediately"
                        )
                    }
                    item(key = "sec_themes_row") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            ZeroTraceThemeId.entries.forEach { themeId ->
                                ThemePreviewMiniCard(
                                    themeId = themeId,
                                    isSelected = customization.themeId == themeId,
                                    onClick = { onSelectTheme(themeId) }
                                )
                            }
                        }
                    }

                    // Companion Light/Dark Mode & Font Scale quick toggle
                    item(key = "sec_surface_mode") {
                        GlassCard {
                            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                                Text(
                                    text = "Brightness & Text Scale",
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = tokens.primaryText
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    ThemeModeOption.entries.forEach { mode ->
                                        AppearanceChoiceChip(
                                            label = when (mode) {
                                                ThemeModeOption.DARK -> "Dark"
                                                ThemeModeOption.LIGHT -> "Light"
                                                ThemeModeOption.SYSTEM -> "System"
                                            },
                                            selected = customization.themeMode == mode,
                                            onClick = { onUpdateCustomization(customization.copy(themeMode = mode)) }
                                        )
                                    }
                                    FontScaleOption.entries.forEach { scale ->
                                        AppearanceChoiceChip(
                                            label = "Text: ${scale.label}",
                                            selected = customization.fontScale == scale,
                                            onClick = { onUpdateCustomization(customization.copy(fontScale = scale)) }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // SECTION 2: ANIMATION
                    item(key = "sec_animation_tag") {
                        ZeroTraceSectionTag(
                            label = "Section 2 • Animation Engine",
                            trailing = if (systemReducedMotion) "System Reduced Motion" else customization.animationLevel.label
                        )
                    }
                    item(key = "sec_animation_card") {
                        GlassCard {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                if (systemReducedMotion) {
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = tokens.warning.copy(alpha = 0.14f),
                                        border = BorderStroke(0.7.dp, tokens.warning.copy(alpha = 0.45f))
                                    ) {
                                        Text(
                                            text = "Android Reduce Motion is active. Decorative animations stay paused automatically.",
                                            fontSize = 11.5.sp,
                                            color = tokens.warning,
                                            modifier = Modifier.padding(10.dp)
                                        )
                                    }
                                }
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    AnimationLevel.entries.forEach { level ->
                                        AppearanceChoiceChip(
                                            label = level.label,
                                            selected = customization.animationLevel == level,
                                            onClick = {
                                                onUpdateCustomization(
                                                    customization.copy(
                                                        animationLevel = level,
                                                        systemReduceMotionOverride = false
                                                    )
                                                )
                                            }
                                        )
                                    }
                                }
                                Text(
                                    text = customization.animationLevel.summary,
                                    fontSize = 12.sp,
                                    color = tokens.secondaryText
                                )

                                HorizontalDivider(color = tokens.divider)
                                Text(
                                    text = "Independent Motion Channels",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = tokens.primaryText
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    AppearanceChoiceChip(
                                        label = "Header Wave",
                                        selected = customization.headerWaveEnabled,
                                        onClick = {
                                            onUpdateCustomization(
                                                customization.copy(headerWaveEnabled = !customization.headerWaveEnabled)
                                            )
                                        }
                                    )
                                    AppearanceChoiceChip(
                                        label = "Chat Entrance",
                                        selected = customization.chatEntranceAnimationEnabled,
                                        onClick = {
                                            onUpdateCustomization(
                                                customization.copy(chatEntranceAnimationEnabled = !customization.chatEntranceAnimationEnabled)
                                            )
                                        }
                                    )
                                    AppearanceChoiceChip(
                                        label = "Online Pulse",
                                        selected = customization.onlinePulseEnabled,
                                        onClick = {
                                            onUpdateCustomization(
                                                customization.copy(onlinePulseEnabled = !customization.onlinePulseEnabled)
                                            )
                                        }
                                    )
                                    AppearanceChoiceChip(
                                        label = "Badge Anim",
                                        selected = customization.unreadBadgeAnimationEnabled,
                                        onClick = {
                                            onUpdateCustomization(
                                                customization.copy(unreadBadgeAnimationEnabled = !customization.unreadBadgeAnimationEnabled)
                                            )
                                        }
                                    )
                                    AppearanceChoiceChip(
                                        label = "FAB Glow",
                                        selected = customization.fabGlowAnimationEnabled,
                                        onClick = {
                                            onUpdateCustomization(
                                                customization.copy(fabGlowAnimationEnabled = !customization.fabGlowAnimationEnabled)
                                            )
                                        }
                                    )
                                    AppearanceChoiceChip(
                                        label = "Nav Transition",
                                        selected = customization.navigationTransitionEnabled,
                                        onClick = {
                                            onUpdateCustomization(
                                                customization.copy(navigationTransitionEnabled = !customization.navigationTransitionEnabled)
                                            )
                                        }
                                    )
                                }
                            }
                        }
                    }

                    // SECTION 3: DENSITY
                    item(key = "sec_density_tag") {
                        ZeroTraceSectionTag(
                            label = "Section 3 • Layout Density",
                            trailing = customization.density.label
                        )
                    }
                    item(key = "sec_density_card") {
                        GlassCard {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    LayoutDensity.entries.forEach { density ->
                                        AppearanceChoiceChip(
                                            label = density.label,
                                            selected = customization.density == density,
                                            onClick = {
                                                onUpdateCustomization(customization.copy(density = density))
                                            }
                                        )
                                    }
                                }
                                Text(
                                    text = customization.density.summary,
                                    fontSize = 12.sp,
                                    color = tokens.secondaryText
                                )
                            }
                        }
                    }

                    // SECTION 4: CUSTOM COLORS
                    item(key = "sec_colors_tag") {
                        ZeroTraceSectionTag(
                            label = "Section 4 • Custom Colors",
                            trailing = when {
                                customization.customAccentEnabled && customization.hasCustomMessageBackground -> "Accents + Bubbles"
                                customization.hasCustomMessageBackground -> "Custom Bubbles"
                                customization.customAccentEnabled -> "Enabled"
                                else -> "Theme Preset"
                            }
                        )
                    }
                    item(key = "sec_colors_card") {
                        GlassCard {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Custom Accent Colors",
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = tokens.primaryText
                                        )
                                        Text(
                                            text = "Customize primary, secondary & glow colors with live contrast check",
                                            fontSize = 11.5.sp,
                                            color = tokens.secondaryText
                                        )
                                    }
                                    Switch(
                                        checked = customization.customAccentEnabled,
                                        onCheckedChange = { enabled ->
                                            onUpdateCustomization(customization.copy(customAccentEnabled = enabled))
                                        },
                                        colors = SwitchDefaults.colors(
                                            checkedThumbColor = tokens.onAccent,
                                            checkedTrackColor = tokens.primaryAccent
                                        )
                                    )
                                }

                                AnimatedVisibility(visible = customization.customAccentEnabled) {
                                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        HorizontalDivider(color = tokens.divider)
                                        ColorTargetRow(
                                            label = "Primary Accent",
                                            argb = customization.primaryAccentArgb,
                                            onClick = { colorPickerTarget = CustomColorTarget.PRIMARY }
                                        )
                                        ColorTargetRow(
                                            label = "Secondary Accent",
                                            argb = customization.secondaryAccentArgb,
                                            onClick = { colorPickerTarget = CustomColorTarget.SECONDARY }
                                        )
                                        ColorTargetRow(
                                            label = "Tertiary Accent (Optional)",
                                            argb = customization.tertiaryAccentArgb,
                                            onClick = { colorPickerTarget = CustomColorTarget.TERTIARY }
                                        )
                                        ColorTargetRow(
                                            label = "Glow Color",
                                            argb = customization.glowColorArgb,
                                            onClick = { colorPickerTarget = CustomColorTarget.GLOW }
                                        )
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.End
                                        ) {
                                            TextButton(
                                                onClick = {
                                                    val preset = ThemeDefaults.defaultCustomization(customization.themeId)
                                                    onUpdateCustomization(
                                                        customization.copy(
                                                            customAccentEnabled = true,
                                                            primaryAccentArgb = preset.primaryAccentArgb,
                                                            secondaryAccentArgb = preset.secondaryAccentArgb,
                                                            tertiaryAccentArgb = preset.tertiaryAccentArgb,
                                                            glowColorArgb = preset.glowColorArgb
                                                        )
                                                    )
                                                }
                                            ) {
                                                Icon(
                                                    Icons.Default.Refresh,
                                                    contentDescription = null,
                                                    tint = tokens.primaryAccent,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text(
                                                    "Reset to Theme Defaults",
                                                    color = tokens.primaryAccent,
                                                    fontWeight = FontWeight.SemiBold,
                                                    fontSize = 12.5.sp
                                                )
                                            }
                                        }
                                    }
                                }

                                HorizontalDivider(color = tokens.divider)

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Custom Message Background",
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = tokens.primaryText
                                        )
                                        Text(
                                            text = "Choose custom colors for sent and received message bubbles",
                                            fontSize = 11.5.sp,
                                            color = tokens.secondaryText
                                        )
                                    }
                                    Switch(
                                        checked = customization.customMessageBackgroundEnabled,
                                        onCheckedChange = { enabled ->
                                            onUpdateCustomization(
                                                customization.copy(customMessageBackgroundEnabled = enabled)
                                            )
                                        },
                                        modifier = Modifier.semantics {
                                            contentDescription = "Toggle Custom Message Background"
                                        },
                                        colors = SwitchDefaults.colors(
                                            checkedThumbColor = tokens.onAccent,
                                            checkedTrackColor = tokens.primaryAccent
                                        )
                                    )
                                }

                                AnimatedVisibility(visible = customization.customMessageBackgroundEnabled) {
                                    val resolvedOutgoingArgb = customization.customOutgoingBubbleArgb
                                        ?: (config.colors.outgoingBubbleStart.toArgb().toLong() and 0xFFFFFFFFL)
                                    val resolvedIncomingArgb = customization.customIncomingBubbleArgb
                                        ?: (config.colors.incomingBubble.toArgb().toLong() and 0xFFFFFFFFL)

                                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = config.colors.background.copy(alpha = 0.85f),
                                            border = BorderStroke(0.75.dp, tokens.divider),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 10.dp, vertical = 9.dp),
                                                verticalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Surface(
                                                    shape = RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp, bottomEnd = 12.dp, bottomStart = 4.dp),
                                                    color = config.colors.incomingBubble,
                                                    border = BorderStroke(0.6.dp, config.gradients.cardBorderBrush)
                                                ) {
                                                    Text(
                                                        text = "Received bubble sample",
                                                        fontSize = 11.5.sp,
                                                        color = config.colors.onIncomingBubble,
                                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                                    )
                                                }
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.End
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp, bottomStart = 12.dp, bottomEnd = 4.dp))
                                                            .background(config.gradients.outgoingBubbleBrush)
                                                            .padding(horizontal = 10.dp, vertical = 6.dp)
                                                    ) {
                                                        Text(
                                                            text = "Sent bubble sample",
                                                            fontSize = 11.5.sp,
                                                            color = config.colors.onOutgoingBubble
                                                        )
                                                    }
                                                }
                                            }
                                        }

                                        ColorTargetRow(
                                            label = "Sent Message Color",
                                            argb = resolvedOutgoingArgb,
                                            onClick = { colorPickerTarget = CustomColorTarget.OUTGOING_BUBBLE }
                                        )
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .horizontalScroll(rememberScrollState()),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            ThemeDefaults.outgoingBubbleSwatches.forEach { (name, argb) ->
                                                val isChosen = customization.customOutgoingBubbleArgb == argb
                                                Surface(
                                                    shape = CircleShape,
                                                    color = Color(argb),
                                                    border = BorderStroke(
                                                        if (isChosen) 2.dp else 1.dp,
                                                        if (isChosen) tokens.primaryAccent else Color.White.copy(alpha = 0.55f)
                                                    ),
                                                    modifier = Modifier
                                                        .size(28.dp)
                                                        .clip(CircleShape)
                                                        .clickable {
                                                            onUpdateCustomization(
                                                                customization.copy(
                                                                    customMessageBackgroundEnabled = true,
                                                                    customOutgoingBubbleArgb = argb
                                                                )
                                                            )
                                                        }
                                                        .semantics {
                                                            contentDescription = "Sent swatch $name"
                                                        }
                                                ) {}
                                            }
                                        }

                                        ColorTargetRow(
                                            label = "Received Message Color",
                                            argb = resolvedIncomingArgb,
                                            onClick = { colorPickerTarget = CustomColorTarget.INCOMING_BUBBLE }
                                        )
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .horizontalScroll(rememberScrollState()),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            ThemeDefaults.incomingBubbleSwatches.forEach { (name, argb) ->
                                                val isChosen = customization.customIncomingBubbleArgb == argb
                                                Surface(
                                                    shape = CircleShape,
                                                    color = Color(argb),
                                                    border = BorderStroke(
                                                        if (isChosen) 2.dp else 1.dp,
                                                        if (isChosen) tokens.primaryAccent else Color.White.copy(alpha = 0.55f)
                                                    ),
                                                    modifier = Modifier
                                                        .size(28.dp)
                                                        .clip(CircleShape)
                                                        .clickable {
                                                            onUpdateCustomization(
                                                                customization.copy(
                                                                    customMessageBackgroundEnabled = true,
                                                                    customIncomingBubbleArgb = argb
                                                                )
                                                            )
                                                        }
                                                        .semantics {
                                                            contentDescription = "Received swatch $name"
                                                        }
                                                ) {}
                                            }
                                        }

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.End
                                        ) {
                                            TextButton(
                                                onClick = {
                                                    onUpdateCustomization(
                                                        customization.copy(
                                                            customMessageBackgroundEnabled = false,
                                                            customOutgoingBubbleArgb = null,
                                                            customIncomingBubbleArgb = null
                                                        )
                                                    )
                                                }
                                            ) {
                                                Icon(
                                                    Icons.Default.Refresh,
                                                    contentDescription = null,
                                                    tint = tokens.primaryAccent,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text(
                                                    "Reset Message Colors",
                                                    color = tokens.primaryAccent,
                                                    fontWeight = FontWeight.SemiBold,
                                                    fontSize = 12.5.sp
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // SECTION 5: EFFECTS
                    item(key = "sec_effects_tag") {
                        ZeroTraceSectionTag(
                            label = "Section 5 • Effects & Borders",
                            trailing = "${customization.glowIntensity.label} Glow"
                        )
                    }
                    item(key = "sec_effects_card") {
                        GlassCard {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Background Animation",
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = tokens.primaryText
                                        )
                                        Text(
                                            text = "Ambient gradient drift & light-wave effects",
                                            fontSize = 11.5.sp,
                                            color = tokens.secondaryText
                                        )
                                    }
                                    Switch(
                                        checked = customization.backgroundAnimationEnabled,
                                        onCheckedChange = { enabled ->
                                            onUpdateCustomization(
                                                customization.copy(
                                                    backgroundAnimationEnabled = enabled,
                                                    backgroundEffect = if (!enabled) BackgroundEffect.STATIC
                                                    else if (customization.backgroundEffect == BackgroundEffect.STATIC) BackgroundEffect.ANIMATED_GRADIENT
                                                    else customization.backgroundEffect
                                                )
                                            )
                                        },
                                        colors = SwitchDefaults.colors(
                                            checkedThumbColor = tokens.onAccent,
                                            checkedTrackColor = tokens.primaryAccent
                                        )
                                    )
                                }

                                Text(
                                    text = "Gradient & Background Mode",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = tokens.secondaryText
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    BackgroundEffect.entries.forEach { effect ->
                                        AppearanceChoiceChip(
                                            label = effect.label,
                                            selected = customization.backgroundEffect == effect,
                                            onClick = {
                                                onUpdateCustomization(
                                                    customization.copy(
                                                        backgroundEffect = effect,
                                                        backgroundAnimationEnabled = effect != BackgroundEffect.STATIC
                                                    )
                                                )
                                            }
                                        )
                                    }
                                }

                                HorizontalDivider(color = tokens.divider)

                                Text(
                                    text = "Glow Intensity",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = tokens.secondaryText
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    GlowIntensity.entries.forEach { glow ->
                                        AppearanceChoiceChip(
                                            label = glow.label,
                                            selected = customization.glowIntensity == glow,
                                            onClick = {
                                                onUpdateCustomization(
                                                    customization.copy(
                                                        customGlowEnabled = glow != GlowIntensity.OFF,
                                                        glowIntensity = glow
                                                    )
                                                )
                                            }
                                        )
                                    }
                                }

                                HorizontalDivider(color = tokens.divider)

                                Text(
                                    text = "Border Intensity",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = tokens.secondaryText
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    BorderIntensity.entries.forEach { border ->
                                        AppearanceChoiceChip(
                                            label = border.label,
                                            selected = customization.borderIntensity == border,
                                            onClick = {
                                                onUpdateCustomization(customization.copy(borderIntensity = border))
                                            }
                                        )
                                    }
                                }

                                HorizontalDivider(color = tokens.divider)

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    if (customization.hasLocalChatWallpaper) {
                                        Box(
                                            modifier = Modifier
                                                .size(48.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                                .border(1.dp, tokens.primaryAccent.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
                                        ) {
                                            ChatWallpaperLayer(
                                                wallpaperPath = customization.chatWallpaperPath,
                                                dimAlpha = customization.chatWallpaperDimAlpha,
                                                isDark = config.colors.isDark,
                                                maxDimensionPx = 320,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        }
                                    } else {
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = tokens.surface,
                                            border = BorderStroke(0.8.dp, tokens.divider),
                                            modifier = Modifier.size(48.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    Icons.Default.Wallpaper,
                                                    contentDescription = null,
                                                    tint = tokens.primaryAccent,
                                                    modifier = Modifier.size(22.dp)
                                                )
                                            }
                                        }
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Chat Screen Wallpaper",
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = tokens.primaryText
                                        )
                                        Text(
                                            text = if (customization.hasLocalChatWallpaper) {
                                                "Custom local photo • ${(customization.chatWallpaperDimAlpha * 100).toInt()}% dim"
                                            } else {
                                                "Use a local photo as your chat background"
                                            },
                                            fontSize = 11.5.sp,
                                            color = tokens.secondaryText
                                        )
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    OutlinedButton(
                                        onClick = onPickLocalWallpaper,
                                        shape = config.shapes.buttonShape,
                                        border = BorderStroke(0.9.dp, tokens.primaryAccent.copy(alpha = 0.55f)),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(
                                            Icons.Default.Wallpaper,
                                            contentDescription = null,
                                            tint = tokens.primaryAccent,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = if (customization.hasLocalChatWallpaper) "Change Wallpaper" else "Add Local Wallpaper",
                                            color = tokens.primaryAccent,
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                    if (customization.hasLocalChatWallpaper) {
                                        TextButton(
                                            onClick = {
                                                onUpdateCustomization(
                                                    customization.copy(
                                                        chatWallpaperPath = null,
                                                        chatWallpaperDimAlpha = ThemeDefaults.DEFAULT_CHAT_WALLPAPER_DIM_ALPHA
                                                    )
                                                )
                                            }
                                        ) {
                                            Icon(
                                                Icons.Default.DeleteOutline,
                                                contentDescription = null,
                                                tint = tokens.error,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(
                                                text = "Remove",
                                                color = tokens.error,
                                                fontSize = 12.5.sp,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                    }
                                }

                                AnimatedVisibility(visible = customization.hasLocalChatWallpaper) {
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "Background Dimming",
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = tokens.secondaryText
                                            )
                                            Text(
                                                text = "${(customization.chatWallpaperDimAlpha * 100).toInt()}%",
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = tokens.primaryAccent
                                            )
                                        }
                                        Slider(
                                            value = customization.chatWallpaperDimAlpha,
                                            onValueChange = { nextDim ->
                                                onUpdateCustomization(
                                                    customization.copy(
                                                        chatWallpaperDimAlpha = nextDim.coerceIn(
                                                            ThemeDefaults.MIN_CHAT_WALLPAPER_DIM_ALPHA,
                                                            ThemeDefaults.MAX_CHAT_WALLPAPER_DIM_ALPHA
                                                        )
                                                    )
                                                )
                                            },
                                            valueRange = ThemeDefaults.MIN_CHAT_WALLPAPER_DIM_ALPHA..ThemeDefaults.MAX_CHAT_WALLPAPER_DIM_ALPHA,
                                            colors = SliderDefaults.colors(
                                                thumbColor = tokens.primaryAccent,
                                                activeTrackColor = tokens.primaryAccent,
                                                inactiveTrackColor = tokens.divider
                                            )
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // SECTION 6: LIVE PREVIEW
                    item(key = "sec_preview_tag") {
                        ZeroTraceSectionTag(
                            label = "Section 6 • Live Preview",
                            trailing = "Isolated Sandbox"
                        )
                    }
                    item(key = "sec_live_preview") {
                        LiveThemeSandboxPreview(config = previewConfig)
                    }

                    // Action Bar: Apply, Cancel, Reset theme
                    item(key = "sec_actions") {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedButton(
                                    onClick = onCancel,
                                    shape = config.shapes.buttonShape,
                                    border = BorderStroke(1.dp, tokens.divider),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                ) {
                                    Text("Cancel", color = tokens.primaryText, fontWeight = FontWeight.SemiBold)
                                }
                                Button(
                                    onClick = onApply,
                                    shape = config.shapes.buttonShape,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = tokens.primaryAccent,
                                        contentColor = tokens.onAccent
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                ) {
                                    Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Apply", fontWeight = FontWeight.Bold)
                                }
                            }
                            OutlinedButton(
                                onClick = onResetTheme,
                                shape = config.shapes.buttonShape,
                                border = BorderStroke(0.9.dp, tokens.primaryAccent.copy(alpha = 0.45f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(46.dp)
                            ) {
                                Icon(Icons.Default.Refresh, contentDescription = null, tint = tokens.primaryAccent, modifier = Modifier.size(17.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Reset theme", color = tokens.primaryAccent, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ThemePreviewMiniCard(
    themeId: ZeroTraceThemeId,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val presetConfig = remember(themeId) {
        ThemeDefaults.resolveConfig(ThemeDefaults.defaultCustomization(themeId))
    }
    val colors = presetConfig.colors

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = colors.background,
        border = BorderStroke(
            width = if (isSelected) 2.dp else 1.dp,
            brush = if (isSelected) presetConfig.gradients.highlightBrush else Brush.linearGradient(
                listOf(colors.outline, colors.outline)
            )
        ),
        modifier = Modifier
            .width(152.dp)
            .clip(RoundedCornerShape(18.dp))
            .clickable(role = Role.RadioButton, onClick = onClick)
            .semantics {
                selected = isSelected
                contentDescription = "${themeId.displayName} theme preview"
            }
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            // Mini Header
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(26.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(presetConfig.gradients.headerBrush)
                    .padding(horizontal = 8.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(colors.primaryAccent)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = "ZeroTrace",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.primaryText
                        )
                    }
                    if (isSelected) {
                        Box(
                            modifier = Modifier
                                .size(15.dp)
                                .clip(CircleShape)
                                .background(colors.primaryAccent),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Default.Check,
                                contentDescription = "Selected",
                                tint = colors.onAccent,
                                modifier = Modifier.size(10.dp)
                            )
                        }
                    }
                }
            }

            // Mini Chat Card
            Surface(
                shape = RoundedCornerShape(11.dp),
                color = colors.surfaceContainer,
                border = BorderStroke(0.8.dp, presetConfig.gradients.cardSelectedBorderBrush)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(20.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(colors.primaryAccent)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.7f)
                                .height(5.dp)
                                .clip(CircleShape)
                                .background(colors.primaryText.copy(alpha = 0.85f))
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.95f)
                                .height(4.dp)
                                .clip(CircleShape)
                                .background(colors.secondaryText.copy(alpha = 0.65f))
                        )
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    Box(
                        modifier = Modifier
                            .size(12.dp)
                            .clip(CircleShape)
                            .background(colors.secondaryAccent)
                    )
                }
            }

            // Theme label & tagline
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = themeId.displayName,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.primaryText,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Box(
                    modifier = Modifier
                        .size(9.dp)
                        .clip(CircleShape)
                        .background(colors.primaryAccent)
                )
                Spacer(modifier = Modifier.width(3.dp))
                Box(
                    modifier = Modifier
                        .size(9.dp)
                        .clip(CircleShape)
                        .background(colors.headerHighlightAccent)
                )
            }
            Text(
                text = themeId.tagline,
                fontSize = 10.sp,
                lineHeight = 13.sp,
                color = colors.secondaryText,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun AppearanceChoiceChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val tokens = LocalZeroTraceTokens.current
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (selected) tokens.primaryAccent else tokens.surfaceContainerOrFallback(),
        border = BorderStroke(
            0.8.dp,
            if (selected) tokens.primaryAccent else tokens.divider
        ),
        modifier = Modifier
            .heightIn(min = 36.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(role = Role.RadioButton, onClick = onClick)
            .semantics { this.selected = selected }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (selected) {
                Icon(
                    Icons.Default.Check,
                    contentDescription = null,
                    tint = tokens.onAccent,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(5.dp))
            }
            Text(
                text = label,
                fontSize = 12.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) tokens.onAccent else tokens.primaryText
            )
        }
    }
}

@Composable
private fun ZeroTraceThemeTokens.surfaceContainerOrFallback(): Color = surface.copy(alpha = 0.88f)

@Composable
private fun ColorTargetRow(
    label: String,
    argb: Long,
    onClick: () -> Unit
) {
    val tokens = LocalZeroTraceTokens.current
    val swatchColor = Color(argb)
    val hexText = remember(argb) { ThemeColorUtils.formatArgbHex(argb) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .background(swatchColor)
                .border(1.5.dp, Color.White.copy(alpha = 0.65f), CircleShape)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = tokens.primaryText
            )
            Text(
                text = hexText,
                fontSize = 11.5.sp,
                color = tokens.secondaryText
            )
        }
        Icon(
            Icons.Default.ColorLens,
            contentDescription = "Edit $label",
            tint = tokens.primaryAccent,
            modifier = Modifier.size(18.dp)
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HexColorPickerDialog(
    targetLabel: String,
    initialArgb: Long,
    surfaceColor: Color,
    swatches: List<Pair<String, Long>>,
    isBubbleBackground: Boolean = false,
    onDismiss: () -> Unit,
    onConfirm: (Long) -> Unit,
    onResetToThemeDefault: () -> Unit
) {
    val tokens = LocalZeroTraceTokens.current
    var hexInput by remember(initialArgb) { mutableStateOf(ThemeColorUtils.formatArgbHex(initialArgb)) }
    val parsedColor = remember(hexInput) { ThemeColorUtils.parseHexColorOrNull(hexInput) }
    val isValidHex = parsedColor != null
    val hasGoodContrast = remember(parsedColor, surfaceColor, isBubbleBackground) {
        if (parsedColor == null) {
            true
        } else if (isBubbleBackground) {
            ThemeColorUtils.hasReadableBubbleContrast(parsedColor, surfaceColor)
        } else {
            ThemeColorUtils.hasReadableAccentContrast(parsedColor, surfaceColor)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Palette, contentDescription = null, tint = tokens.primaryAccent, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Customize $targetLabel", fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                // Live Swatch Preview inside Dialog before applying
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = surfaceColor,
                    border = BorderStroke(1.dp, (parsedColor ?: tokens.primaryAccent).copy(alpha = 0.65f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(parsedColor ?: tokens.error),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isBubbleBackground && parsedColor != null) {
                                Text(
                                    text = "Aa",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = ThemeColorUtils.bubblePrimaryTextColor(parsedColor)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isValidHex) "Preview • ${hexInput.uppercase()}" else "Invalid Hex Color",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isValidHex) tokens.primaryText else tokens.error
                            )
                            Text(
                                text = when {
                                    !isValidHex -> "Enter #RRGGBB (e.g. #0878F9)"
                                    !hasGoodContrast && isBubbleBackground -> "Bubble blends closely with chat background"
                                    !hasGoodContrast -> "Low contrast against dark/light cards"
                                    isBubbleBackground -> "Bubble & text contrast verified"
                                    else -> "Contrast verified for cards & badges"
                                },
                                fontSize = 11.sp,
                                color = if (!isValidHex || !hasGoodContrast) tokens.warning else tokens.secondaryText
                            )
                        }
                    }
                }

                if (isValidHex && !hasGoodContrast) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(tokens.warning.copy(alpha = 0.14f))
                            .padding(8.dp)
                    ) {
                        Icon(Icons.Default.Warning, contentDescription = null, tint = tokens.warning, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isBubbleBackground) {
                                "This bubble color is close to your chat background. Pick a shade with clearer separation."
                            } else {
                                "This color may reduce text/icon contrast. Pick a brighter or higher-contrast shade."
                            },
                            fontSize = 11.sp,
                            color = tokens.warning
                        )
                    }
                }

                OutlinedTextField(
                    value = hexInput,
                    onValueChange = { raw ->
                        if (raw.length <= 9) hexInput = raw
                    },
                    label = { Text("Hex Color (#RRGGBB)") },
                    singleLine = true,
                    isError = !isValidHex,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = tokens.primaryAccent,
                        errorBorderColor = tokens.error
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                Text(
                    text = "Preset Swatches",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = tokens.secondaryText
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    swatches.forEach { (name, argb) ->
                        val swatch = Color(argb)
                        val selected = parsedColor != null &&
                            (parsedColor.toArgb().toLong() and 0xFFFFFFFFL) == argb
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = swatch.copy(alpha = 0.18f),
                            border = BorderStroke(
                                if (selected) 1.5.dp else 0.7.dp,
                                if (selected) swatch else tokens.divider
                            ),
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { hexInput = ThemeColorUtils.formatArgbHex(argb) }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(14.dp)
                                        .clip(CircleShape)
                                        .background(swatch)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(name, fontSize = 11.sp, color = tokens.primaryText)
                            }
                        }
                    }
                }

                TextButton(onClick = onResetToThemeDefault) {
                    Icon(Icons.Default.Refresh, contentDescription = null, tint = tokens.primaryAccent, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(5.dp))
                    Text("Reset to Theme Defaults", color = tokens.primaryAccent, fontSize = 12.sp)
                }
            }
        },
        confirmButton = {
            Button(
                enabled = parsedColor != null,
                onClick = {
                    val c = parsedColor ?: return@Button
                    onConfirm(c.toArgb().toLong() and 0xFFFFFFFFL)
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = tokens.primaryAccent,
                    contentColor = tokens.onAccent
                )
            ) {
                Text("Select Color", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun LiveThemeSandboxPreview(
    config: ThemeConfig
) {
    val colors = config.colors
    val dims = config.dimensions
    val effects = config.effects

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = colors.background,
        border = BorderStroke(effects.selectedCardBorderWidth, config.gradients.cardSelectedBorderBrush),
        modifier = Modifier
            .fillMaxWidth()
            .themeGlow(colors.glowColor, effects.componentGlowAlpha * 0.65f, radiusScale = 0.9f)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(config.gradients.backgroundBrush)
                .padding(12.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(dims.sectionGap)) {
                // 1. Header Preview
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(config.gradients.headerBrush)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ZeroTraceBrandMark(size = 28.dp)
                    Spacer(modifier = Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "ZeroTrace",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = colors.primaryText
                        )
                        Text(
                            text = "${config.themeId.displayName.uppercase()} • ${dims.density.label.uppercase()}",
                            fontSize = 8.5.sp,
                            color = colors.secondaryText
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = colors.primaryAccent.copy(alpha = 0.16f),
                        border = BorderStroke(0.6.dp, colors.primaryAccent.copy(alpha = 0.45f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Lock, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(10.dp))
                            Spacer(modifier = Modifier.width(3.dp))
                            Text("Device-Only", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = colors.primaryAccent)
                        }
                    }
                }

                // 2. Search Bar Preview
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = colors.surfaceContainer.copy(alpha = colors.cardAlpha),
                    border = BorderStroke(effects.cardBorderWidth, config.gradients.cardBorderBrush),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Search, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Search chats or messages...",
                            fontSize = 12.sp,
                            color = colors.secondaryText,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = colors.secondaryAccent, modifier = Modifier.size(14.dp))
                    }
                }

                // 3. Contact Avatar + Chat Card + Unread Badge Preview
                GlassCard(selected = true, elevated = true) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                horizontal = dims.cardInnerPaddingHorizontal,
                                vertical = dims.chatRowPaddingTopBottom
                            ),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(contentAlignment = Alignment.BottomEnd) {
                            Box(
                                modifier = Modifier
                                    .size(dims.chatAvatarSize * 0.82f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(config.gradients.accentBrush)
                                    .border(1.4.dp, colors.secondaryAccent, RoundedCornerShape(14.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("S", color = colors.onAccent, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            }
                            Box(
                                modifier = Modifier
                                    .size(11.dp)
                                    .clip(CircleShape)
                                    .background(colors.success)
                                    .border(1.5.dp, colors.background, CircleShape)
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "Sarah Jenkins",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.primaryText,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "10:42 AM",
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.primaryAccent
                                )
                            }
                            Spacer(modifier = Modifier.height(3.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.DoneAll, contentDescription = null, tint = colors.secondaryAccent, modifier = Modifier.size(13.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Encrypted Vault sync ready",
                                    fontSize = 12.sp,
                                    color = colors.primaryText.copy(alpha = 0.88f),
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(colors.primaryAccent)
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = "3",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = colors.onAccent
                                    )
                                }
                            }
                        }
                    }
                }

                // 3b. Mini Chat Screen Wallpaper Preview
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = colors.surface.copy(alpha = 0.72f),
                    border = BorderStroke(effects.cardBorderWidth, config.gradients.cardBorderBrush),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(modifier = Modifier.fillMaxWidth()) {
                        ChatWallpaperLayer(
                            wallpaperPath = config.customization.chatWallpaperPath,
                            dimAlpha = config.customization.chatWallpaperDimAlpha,
                            isDark = colors.isDark,
                            maxDimensionPx = 640,
                            modifier = Modifier.matchParentSize()
                        )
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp, bottomEnd = 12.dp, bottomStart = 4.dp),
                                color = colors.incomingBubble,
                                border = BorderStroke(0.6.dp, config.gradients.cardBorderBrush)
                            ) {
                                Text(
                                    text = "Chat wallpaper preview",
                                    fontSize = 11.sp,
                                    color = colors.onIncomingBubble,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                                )
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                Surface(
                                    shape = RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp, bottomStart = 12.dp, bottomEnd = 4.dp),
                                    color = Color.Transparent,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp, bottomStart = 12.dp, bottomEnd = 4.dp))
                                        .background(config.gradients.outgoingBubbleBrush)
                                ) {
                                    Text(
                                        text = "Crystal clear contrast",
                                        fontSize = 11.sp,
                                        color = colors.onOutgoingBubble,
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // 4. Bottom Navigation + Floating Action Button Preview
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = config.shapes.navBarShape,
                        color = colors.navBarBackground,
                        border = BorderStroke(effects.cardBorderWidth, config.gradients.cardBorderBrush),
                        modifier = Modifier.weight(1f)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            horizontalArrangement = Arrangement.SpaceAround,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Box(
                                    modifier = Modifier
                                        .width(18.dp)
                                        .height(2.5.dp)
                                        .clip(CircleShape)
                                        .background(config.gradients.highlightBrush)
                                )
                                Spacer(modifier = Modifier.height(3.dp))
                                Text("Chats", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = colors.primaryAccent)
                            }
                            Text("Status", fontSize = 10.sp, color = colors.secondaryText)
                            Text("Calls", fontSize = 10.sp, color = colors.secondaryText)
                            Text("Vault", fontSize = 10.sp, color = colors.secondaryText)
                            Text("Settings", fontSize = 10.sp, color = colors.secondaryText)
                        }
                    }

                    // Preview FAB
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .themeGlow(colors.glowColor, effects.fabGlowAlpha, radiusScale = 1.15f)
                            .clip(config.shapes.fabShape)
                            .background(config.gradients.accentBrush)
                            .border(1.dp, Color.White.copy(alpha = 0.28f), config.shapes.fabShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Default.AddComment,
                            contentDescription = "New Chat FAB Preview",
                            tint = colors.onAccent,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
            }
        }
    }
}

@Preview(name = "Appearance Settings (Dynamic Pro)")
@Composable
fun AppearanceSettingsScreenPreview() {
    AppearanceSettingsContent(
        customization = ThemeDefaults.defaultCustomization(ZeroTraceThemeId.DYNAMIC_PRO),
        onUpdateCustomization = {},
        onSelectTheme = {},
        onApply = {},
        onCancel = {},
        onResetTheme = {},
        onBackClick = {}
    )
}

@Preview(name = "Dynamic Pro Theme Preview")
@Composable
fun ThemePreviewDynamicPro() {
    val config = ThemeDefaults.resolveConfig(ThemeDefaults.defaultCustomization(ZeroTraceThemeId.DYNAMIC_PRO))
    ConnectTheme(themeConfig = config) {
        LiveThemeSandboxPreview(config = config)
    }
}

@Preview(name = "Classic Blue Theme Preview")
@Composable
fun ThemePreviewClassicBlue() {
    val config = ThemeDefaults.resolveConfig(ThemeDefaults.defaultCustomization(ZeroTraceThemeId.CLASSIC_BLUE))
    ConnectTheme(themeConfig = config) {
        LiveThemeSandboxPreview(config = config)
    }
}

@Preview(name = "AMOLED Theme Preview")
@Composable
fun ThemePreviewAmoled() {
    val config = ThemeDefaults.resolveConfig(ThemeDefaults.defaultCustomization(ZeroTraceThemeId.AMOLED))
    ConnectTheme(themeConfig = config) {
        LiveThemeSandboxPreview(config = config)
    }
}

@Preview(name = "Midnight Theme Preview")
@Composable
fun ThemePreviewMidnight() {
    val config = ThemeDefaults.resolveConfig(ThemeDefaults.defaultCustomization(ZeroTraceThemeId.MIDNIGHT))
    ConnectTheme(themeConfig = config) {
        LiveThemeSandboxPreview(config = config)
    }
}
