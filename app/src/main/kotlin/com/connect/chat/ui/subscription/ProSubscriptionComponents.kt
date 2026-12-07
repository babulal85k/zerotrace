package com.connect.chat.ui.subscription

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.connect.chat.ConnectApp
import com.connect.chat.data.local.models.UserSubscription
import com.connect.chat.monetization.model.BillingCycle
import com.connect.chat.monetization.model.PlayOfferUiOption
import com.connect.chat.monetization.model.SubscriptionTier
import com.connect.chat.monetization.model.VerifiedEntitlements
import com.connect.chat.ui.theme.ConnectAmbientBackground
import com.connect.chat.ui.theme.GlassCard
import com.connect.chat.ui.theme.LocalZeroTraceTokens
import com.connect.chat.ui.theme.ZeroTraceRadius
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
fun ProSubscriptionGateScreen(
    userDisplayName: String,
    userEmailOrHandle: String,
    subscription: UserSubscription = UserSubscription(),
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val app = ConnectApp.instance
    val tokens = LocalZeroTraceTokens.current

    val entitlements by app.entitlementService.entitlements.collectAsStateWithLifecycle()
    val offers by app.playBillingManager.offers.collectAsStateWithLifecycle()
    val billingMessage by app.playBillingManager.statusMessage.collectAsStateWithLifecycle()
    val isPurchasing by app.playBillingManager.isBusy.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        app.playBillingManager.refresh()
    }

    ConnectAmbientBackground {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = 20.dp),
            contentPadding = PaddingValues(vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                            .background(tokens.primaryAccent.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.WorkspacePremium,
                            contentDescription = null,
                            tint = tokens.primaryAccent,
                            modifier = Modifier.size(34.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "ZeroTrace Membership Required",
                        color = tokens.primaryText,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.ExtraBold,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Hi $userDisplayName ($userEmailOrHandle), choose a Plus, Pro, or Business subscription via Google Play to continue.",
                        color = tokens.secondaryText,
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center,
                        lineHeight = 18.sp
                    )
                    if (subscription.status.name == "REVOKED" || entitlements.status.name == "REVOKED") {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Previous subscription status: Revoked",
                            color = tokens.error,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            item {
                ProPacksSelectorContent(
                    offers = offers,
                    entitlements = entitlements,
                    billingMessage = billingMessage,
                    isPurchasing = isPurchasing,
                    onSubscribe = { offer ->
                        app.playBillingManager.clearMessage()
                        if (activity != null) {
                            app.playBillingManager.launchSubscriptionFlow(activity, offer)
                        }
                    },
                    onRestore = { app.playBillingManager.restorePurchases() },
                    onViewAllPlans = null
                )
            }

            item {
                OutlinedButton(
                    onClick = onSignOut,
                    shape = ZeroTraceRadius.buttonShape,
                    border = BorderStroke(1.dp, tokens.error.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, tint = tokens.error, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Sign Out", color = tokens.error, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProUpgradeSheet(
    featureName: String,
    subscription: UserSubscription = UserSubscription(),
    onDismiss: () -> Unit,
    onViewAllPlans: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val app = ConnectApp.instance
    val tokens = LocalZeroTraceTokens.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val entitlements by app.entitlementService.entitlements.collectAsStateWithLifecycle()
    val systemConfig by app.firebaseRelay.systemConfig.collectAsStateWithLifecycle()
    val offers by app.playBillingManager.offers.collectAsStateWithLifecycle()
    val billingMessage by app.playBillingManager.statusMessage.collectAsStateWithLifecycle()
    val isPurchasing by app.playBillingManager.isBusy.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        if (systemConfig.subscriptionsMenuEnabled) {
            app.playBillingManager.refresh()
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = if (tokens.isDark) tokens.secondaryBg else tokens.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(tokens.primaryAccent.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.WorkspacePremium,
                        contentDescription = null,
                        tint = tokens.primaryAccent,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (systemConfig.subscriptionsMenuEnabled) "Upgrade ZeroTrace" else "Plan Feature",
                        color = tokens.primaryText,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (systemConfig.subscriptionsMenuEnabled) {
                            "$featureName is included in ZeroTrace Plus, Pro & Business."
                        } else {
                            "$featureName requires a plan assigned by your administrator."
                        },
                        color = tokens.secondaryText,
                        fontSize = 12.sp
                    )
                }
            }

            if (systemConfig.subscriptionsMenuEnabled) {
                ProPacksSelectorContent(
                    offers = offers,
                    entitlements = entitlements,
                    billingMessage = billingMessage,
                    isPurchasing = isPurchasing,
                    onSubscribe = { offer ->
                        app.playBillingManager.clearMessage()
                        if (activity != null) {
                            app.playBillingManager.launchSubscriptionFlow(activity, offer)
                        }
                    },
                    onRestore = { app.playBillingManager.restorePurchases() },
                    onViewAllPlans = if (onViewAllPlans != null) {
                        {
                            onDismiss()
                            onViewAllPlans()
                        }
                    } else null
                )
            }

            TextButton(
                onClick = onDismiss,
                modifier = Modifier.align(Alignment.CenterHorizontally)
            ) {
                Text("Not Now", color = tokens.secondaryText)
            }
        }
    }
}

@Composable
private fun ProPacksSelectorContent(
    offers: List<PlayOfferUiOption>,
    entitlements: VerifiedEntitlements,
    billingMessage: String?,
    isPurchasing: Boolean,
    onSubscribe: (PlayOfferUiOption) -> Unit,
    onRestore: () -> Unit,
    onViewAllPlans: (() -> Unit)?
) {
    val tokens = LocalZeroTraceTokens.current
    var selectedTier by remember { mutableStateOf(SubscriptionTier.PLUS) }
    var selectedCycle by remember { mutableStateOf(BillingCycle.MONTHLY) }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        GlassCard(shape = ZeroTraceRadius.cardShape) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ProPerkRow(Icons.Default.Star, "100% Ad-Free Experience + Premium Themes")
                ProPerkRow(Icons.Default.Bolt, "Real-Time Live Text & Disappearing Timers")
                ProPerkRow(Icons.Default.Lock, "Higher Storage Quota & Encrypted Backup")
                ProPerkRow(Icons.Default.Business, "Business Profile, Team Inbox & Auto-Replies (Business)")
            }
        }

        if (entitlements.isPaidEntitled()) {
            val expiryText = if (entitlements.expiresAt > 0L) {
                SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date(entitlements.expiresAt))
            } else {
                "Server Managed"
            }
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = tokens.success.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, tokens.success.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.CheckCircle, contentDescription = null, tint = tokens.success)
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "ZeroTrace ${entitlements.tier.displayName} (${entitlements.source.label})",
                            color = tokens.primaryText,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.5.sp
                        )
                        Text(
                            text = "${entitlements.status.label} • Valid until $expiryText",
                            color = tokens.secondaryText,
                            fontSize = 11.5.sp
                        )
                    }
                }
            }
        }

        // Billing Cycle Switch
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            BillingCycle.entries.forEach { cycle ->
                val active = selectedCycle == cycle
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (active) tokens.primaryAccent else tokens.surface,
                    border = BorderStroke(0.75.dp, if (active) tokens.primaryAccent else tokens.divider),
                    modifier = Modifier
                        .weight(1f)
                        .clickable { selectedCycle = cycle }
                ) {
                    Text(
                        text = cycle.label,
                        color = if (active) tokens.onAccent else tokens.primaryText,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                }
            }
        }

        listOf(SubscriptionTier.PLUS, SubscriptionTier.PRO, SubscriptionTier.BUSINESS).forEach { tier ->
            val offer = offers.firstOrNull { it.tier == tier && it.billingCycle == selectedCycle }
            val isSelected = selectedTier == tier
            val subtitle = when (tier) {
                SubscriptionTier.PLUS -> "Ad-free, themes, 3 devices, 5 GB, live text"
                SubscriptionTier.PRO -> "25 GB storage, 5 devices, advanced backup, priority support"
                SubscriptionTier.BUSINESS -> "100 GB, 10 team seats, team inbox & auto-replies"
                else -> ""
            }
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (isSelected) tokens.primaryAccent.copy(alpha = 0.14f) else tokens.surface.copy(alpha = 0.72f),
                border = BorderStroke(
                    width = if (isSelected) 1.5.dp else 1.dp,
                    color = if (isSelected) tokens.primaryAccent else tokens.divider
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { selectedTier = tier }
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "ZeroTrace ${tier.displayName}",
                            color = tokens.primaryText,
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = subtitle,
                            color = tokens.secondaryText,
                            fontSize = 11.5.sp,
                            lineHeight = 15.sp
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = offer?.formattedPrice ?: "Play Store",
                        color = tokens.primaryAccent,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }
        }

        if (!billingMessage.isNullOrBlank()) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = tokens.warning.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, tokens.warning.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = billingMessage,
                    color = tokens.primaryText,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }

        val chosenOffer = offers.firstOrNull { it.tier == selectedTier && it.billingCycle == selectedCycle }
        Button(
            onClick = { if (chosenOffer != null) onSubscribe(chosenOffer) },
            enabled = !isPurchasing && chosenOffer != null,
            shape = ZeroTraceRadius.buttonShape,
            colors = ButtonDefaults.buttonColors(
                containerColor = tokens.primaryAccent,
                contentColor = tokens.onAccent
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
        ) {
            if (isPurchasing) {
                CircularProgressIndicator(
                    color = tokens.onAccent,
                    modifier = Modifier.size(20.dp),
                    strokeWidth = 2.dp
                )
            } else {
                Text(
                    text = if (chosenOffer?.formattedPrice != null) {
                        "Subscribe ${selectedTier.displayName} • ${chosenOffer.formattedPrice}"
                    } else {
                        "Configure ${selectedTier.productId} in Play Console"
                    },
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.5.sp
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = onRestore,
                shape = ZeroTraceRadius.buttonShape,
                border = BorderStroke(1.dp, tokens.divider),
                modifier = Modifier
                    .weight(1f)
                    .height(42.dp)
            ) {
                Icon(Icons.Default.Refresh, contentDescription = null, tint = tokens.primaryAccent, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Restore", color = tokens.primaryText, fontSize = 12.5.sp)
            }

            if (onViewAllPlans != null) {
                OutlinedButton(
                    onClick = onViewAllPlans,
                    shape = ZeroTraceRadius.buttonShape,
                    border = BorderStroke(1.dp, tokens.primaryAccent.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .weight(1f)
                        .height(42.dp)
                ) {
                    Text("Compare Plans", color = tokens.primaryAccent, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun ProPerkRow(icon: ImageVector, label: String) {
    val tokens = LocalZeroTraceTokens.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = tokens.primaryAccent, modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.width(10.dp))
        Text(text = label, color = tokens.primaryText, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
    }
}
