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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.connect.chat.ConnectApp
import com.connect.chat.monetization.model.BillingCycle
import com.connect.chat.monetization.model.PlanCatalogEntry
import com.connect.chat.monetization.model.PlayOfferUiOption
import com.connect.chat.monetization.model.SubscriptionTier
import com.connect.chat.ui.components.ZeroTraceStatusChip
import com.connect.chat.ui.theme.ConnectAmbientBackground
import com.connect.chat.ui.theme.GlassCard
import com.connect.chat.ui.theme.LocalZeroTraceTokens
import com.connect.chat.ui.theme.ZeroTraceRadius

private tailrec fun Context.findPlanActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findPlanActivity()
    else -> null
}

@Composable
fun SubscriptionPlansScreen(
    onBackClick: () -> Unit,
    onOpenStatus: () -> Unit,
    onOpenBusinessAccount: () -> Unit
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findPlanActivity() }
    val app = ConnectApp.instance
    val tokens = LocalZeroTraceTokens.current

    val catalog by app.entitlementService.catalog.collectAsStateWithLifecycle()
    val entitlements by app.entitlementService.entitlements.collectAsStateWithLifecycle()
    val offers by app.playBillingManager.offers.collectAsStateWithLifecycle()
    val isBusy by app.playBillingManager.isBusy.collectAsStateWithLifecycle()
    val statusMessage by app.playBillingManager.statusMessage.collectAsStateWithLifecycle()
    val billingReady by app.playBillingManager.billingReady.collectAsStateWithLifecycle()

    var selectedCycle by remember { mutableStateOf(BillingCycle.MONTHLY) }

    LaunchedEffect(Unit) {
        app.playBillingManager.refresh()
    }

    ConnectAmbientBackground {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(13.dp),
                        color = tokens.surface,
                        border = BorderStroke(0.75.dp, tokens.divider),
                        modifier = Modifier.size(42.dp)
                    ) {
                        IconButton(onClick = onBackClick) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                                tint = tokens.primaryText
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "ZeroTrace Plans",
                            color = tokens.primaryText,
                            fontSize = 19.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = "Server-verified Google Play subscriptions",
                            color = tokens.secondaryText,
                            fontSize = 11.5.sp
                        )
                    }
                    ZeroTraceStatusChip(
                        text = entitlements.tier.badge,
                        accent = if (entitlements.isPaidEntitled()) tokens.success else tokens.primaryAccent
                    )
                }
            }
        ) { paddingValues ->
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
                    .navigationBarsPadding(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item(key = "billing_cycle_toggle") {
                    GlassCard(shape = ZeroTraceRadius.cardShape) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(6.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            BillingCycle.entries.forEach { cycle ->
                                val active = selectedCycle == cycle
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (active) tokens.primaryAccent else Color.Transparent,
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable { selectedCycle = cycle }
                                ) {
                                    Box(
                                        modifier = Modifier.padding(vertical = 10.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = if (cycle == BillingCycle.YEARLY) "Yearly (Save More)" else "Monthly",
                                            color = if (active) tokens.onAccent else tokens.secondaryText,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.sp
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (!statusMessage.isNullOrBlank()) {
                    item(key = "status_banner") {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = tokens.primaryAccent.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, tokens.primaryAccent.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = statusMessage.orEmpty(),
                                color = tokens.primaryText,
                                fontSize = 12.5.sp,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    }
                }

                items(catalog, key = { it.planId }) { plan ->
                    val playOffer = if (plan.productId.isNotBlank()) {
                        offers.firstOrNull { it.tier == plan.tier && it.billingCycle == selectedCycle }
                    } else null
                    val isCurrentTier = entitlements.tier == plan.tier &&
                        (plan.tier == SubscriptionTier.FREE || entitlements.isPaidEntitled())

                    PlanCatalogCard(
                        plan = plan,
                        selectedCycle = selectedCycle,
                        playOffer = playOffer,
                        isCurrentTier = isCurrentTier,
                        billingReady = billingReady,
                        isBusy = isBusy,
                        onSubscribe = {
                            app.playBillingManager.clearMessage()
                            if (activity != null && playOffer != null) {
                                app.playBillingManager.launchSubscriptionFlow(activity, playOffer)
                            }
                        },
                        onManagePlay = {
                            app.playBillingManager.openPlaySubscriptionManagement(context, plan.productId)
                        },
                        onOpenBusiness = onOpenBusinessAccount
                    )
                }

                item(key = "actions_footer") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { app.playBillingManager.restorePurchases() },
                            enabled = !isBusy,
                            shape = ZeroTraceRadius.buttonShape,
                            border = BorderStroke(1.dp, tokens.divider),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                        ) {
                            if (isBusy) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Default.Refresh, contentDescription = null, tint = tokens.primaryAccent, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Restore Google Play Purchases", color = tokens.primaryText, fontWeight = FontWeight.SemiBold)
                            }
                        }

                        OutlinedButton(
                            onClick = onOpenStatus,
                            shape = ZeroTraceRadius.buttonShape,
                            border = BorderStroke(1.dp, tokens.divider),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp)
                        ) {
                            Icon(Icons.Default.Shield, contentDescription = null, tint = tokens.secondaryAccent, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("View Verified Entitlements & Status", color = tokens.primaryText, fontSize = 13.sp)
                        }

                        OutlinedButton(
                            onClick = { app.playBillingManager.openPlaySubscriptionManagement(context, entitlements.productId) },
                            shape = ZeroTraceRadius.buttonShape,
                            border = BorderStroke(1.dp, tokens.divider),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp)
                        ) {
                            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, tint = tokens.secondaryText, modifier = Modifier.size(17.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Manage Subscription in Google Play", color = tokens.secondaryText, fontSize = 13.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlanCatalogCard(
    plan: PlanCatalogEntry,
    selectedCycle: BillingCycle,
    playOffer: PlayOfferUiOption?,
    isCurrentTier: Boolean,
    billingReady: Boolean,
    isBusy: Boolean,
    onSubscribe: () -> Unit,
    onManagePlay: () -> Unit,
    onOpenBusiness: () -> Unit
) {
    val tokens = LocalZeroTraceTokens.current
    val accent = when (plan.tier) {
        SubscriptionTier.BUSINESS -> tokens.secondaryAccent
        SubscriptionTier.PRO -> tokens.primaryAccent
        SubscriptionTier.PLUS -> tokens.success
        SubscriptionTier.ENTERPRISE -> tokens.warning
        SubscriptionTier.FREE -> tokens.secondaryText
    }
    val icon = when (plan.tier) {
        SubscriptionTier.BUSINESS -> Icons.Default.Business
        SubscriptionTier.PRO -> Icons.Default.WorkspacePremium
        else -> Icons.Default.Star
    }

    GlassCard(
        shape = ZeroTraceRadius.elevatedCardShape,
        elevated = plan.tier == SubscriptionTier.PRO || isCurrentTier,
        selected = isCurrentTier
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(accent.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(22.dp))
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = plan.displayName,
                            color = tokens.primaryText,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        if (isCurrentTier) {
                            ZeroTraceStatusChip(text = "CURRENT", accent = tokens.success)
                        } else if (plan.isEnterpriseReady && !plan.active) {
                            ZeroTraceStatusChip(text = "FUTURE READY", accent = tokens.warning)
                        }
                    }
                    Text(
                        text = plan.tagline,
                        color = tokens.secondaryText,
                        fontSize = 11.5.sp,
                        lineHeight = 16.sp
                    )
                }
            }

            // Localized Play Billing Price Display (Never hardcoded)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val priceText = when {
                    plan.tier == SubscriptionTier.FREE -> "Free Forever"
                    plan.isEnterpriseReady && !plan.active -> "Custom Enterprise Licensing"
                    playOffer?.formattedPrice != null -> "${playOffer.formattedPrice} / ${selectedCycle.label.lowercase()}"
                    !billingReady -> "Play Store pricing loads on Play-enabled devices"
                    else -> "Play SKU '${plan.productId}' (${selectedCycle.basePlanId}) awaiting Play Console activation"
                }
                Text(
                    text = priceText,
                    color = accent,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
                if (playOffer?.isIntroductoryOffer == true) {
                    ZeroTraceStatusChip(text = "INTRO OFFER", accent = tokens.secondaryAccent)
                }
            }

            HorizontalDivider(color = tokens.divider)

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                plan.features.forEach { feat ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = feat,
                            color = tokens.primaryText,
                            fontSize = 12.5.sp
                        )
                    }
                }
            }

            if (plan.tier != SubscriptionTier.FREE && plan.active) {
                if (isCurrentTier) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = onManagePlay,
                            shape = ZeroTraceRadius.buttonShape,
                            border = BorderStroke(1.dp, accent.copy(alpha = 0.5f)),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Manage in Play", color = accent, fontWeight = FontWeight.SemiBold)
                        }
                        if (plan.tier == SubscriptionTier.BUSINESS) {
                            Button(
                                onClick = onOpenBusiness,
                                shape = ZeroTraceRadius.buttonShape,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = tokens.secondaryAccent,
                                    contentColor = tokens.onAccent
                                ),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Business Console", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                } else {
                    Button(
                        onClick = onSubscribe,
                        enabled = !isBusy && playOffer != null,
                        shape = ZeroTraceRadius.buttonShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = accent,
                            contentColor = tokens.onAccent
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp)
                    ) {
                        val buttonText = if (playOffer?.formattedPrice != null) {
                            "Choose ${plan.tier.displayName} • ${playOffer.formattedPrice}"
                        } else {
                            "Requires Play Console Product (${plan.productId})"
                        }
                        Text(text = buttonText, fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
                    }
                }
            }
        }
    }
}
