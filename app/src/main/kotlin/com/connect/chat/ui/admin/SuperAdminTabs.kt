package com.connect.chat.ui.admin

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AdsClick
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.ToggleOn
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.connect.chat.data.local.models.AbuseReport
import com.connect.chat.data.local.models.AnnouncementLevel
import com.connect.chat.data.local.models.SystemConfig
import com.connect.chat.data.local.models.SystemFeature
import com.connect.chat.data.local.models.SystemFeatureCategory
import com.connect.chat.data.local.models.UserMetadataStats

@Composable
internal fun MonetizationAndPromosTab(
    snapshot: SuperAdminBackendSnapshot?,
    selectedRange: String,
    isBusy: Boolean,
    onChangeRange: (String) -> Unit,
    onGrantPromo: (targetUid: String, tier: String, durationDays: Int, reason: String) -> Unit,
    onRevokePromo: (grantId: String, reason: String) -> Unit
) {
    val kpis = snapshot?.kpis ?: AdminRevenueKpis()
    val promos = snapshot?.promotions.orEmpty()
    val subscriptions = snapshot?.subscriptions.orEmpty()
    val events = snapshot?.events.orEmpty()
    val refunds = snapshot?.refunds.orEmpty()

    var subTab by remember { mutableIntStateOf(0) } // 0=Promos, 1=Play Subs, 2=Events & Refunds
    var showGrantDialog by remember { mutableStateOf(false) }
    var pendingRevokePromo by remember { mutableStateOf<AdminPromoItem?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Range selector + Grant Promo button
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf("today" to "Today", "7d" to "7D", "30d" to "30D", "90d" to "90D").forEach { (key, label) ->
                    AdminFilterChipItem(
                        label = label,
                        selected = selectedRange == key,
                        accent = AdminCyan,
                        onClick = { onChangeRange(key) }
                    )
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            Button(
                enabled = !isBusy,
                onClick = { showGrantDialog = true },
                colors = ButtonDefaults.buttonColors(containerColor = AdminAmber, contentColor = AdminBgTop),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Icon(Icons.Default.CardGiftcard, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Grant Promo", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }

        if (snapshot?.cloudFunctionsAvailable == false) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = AdminCyan.copy(alpha = 0.1f),
                border = BorderStroke(1.dp, AdminCyan.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "RTDB Live Mode: showing live RTDB Pro grants. Deploy Firebase Cloud Functions on connect-cd680 for Play Billing analytics, PLUS/BUSINESS grants, and AdMob events.",
                    color = AdminCyan,
                    fontSize = 11.5.sp,
                    modifier = Modifier.padding(10.dp)
                )
            }
        }

        // Revenue KPIs
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AdminMetricCard("Est. MRR", formatInr(kpis.estimatedMrrInr), Icons.AutoMirrored.Filled.TrendingUp, AdminEmerald, Modifier.weight(1f))
            AdminMetricCard("Est. ARR", formatInr(kpis.estimatedArrInr), Icons.Default.Payments, AdminGold, Modifier.weight(1f))
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AdminMetricCard("Range Gross", formatInr(kpis.estimatedRangeGrossInr), Icons.Default.Payments, AdminCyan, Modifier.weight(1f))
            AdminMetricCard("AdMob (${selectedRange.uppercase()})", formatInr(kpis.adRevenueRangeInr), Icons.Default.AdsClick, AdminAmber, Modifier.weight(1f))
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AdminMetricCard("Refunds", formatInr(kpis.rangeRefundsInr), Icons.Default.Payments, AdminRed, Modifier.weight(1f))
            AdminMetricCard("Active Promos", kpis.activePromoGrants.toString(), Icons.Default.CardGiftcard, AdminAmber, Modifier.weight(1f))
        }

        // Tier breakdown card
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = AdminCardBg,
            border = BorderStroke(1.dp, AdminBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Subscription Tier Distribution",
                    color = AdminTextPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
                val total = maxOf(
                    1,
                    kpis.freeUsers + kpis.plusSubscribers + kpis.proSubscribers + kpis.businessSubscribers + kpis.enterpriseSubscribers
                )
                listOf(
                    Triple("Free", kpis.freeUsers, AdminTextSecondary),
                    Triple("Plus", kpis.plusSubscribers, AdminGold),
                    Triple("Pro", kpis.proSubscribers, AdminCyan),
                    Triple("Business", kpis.businessSubscribers, AdminEmerald),
                    Triple("Enterprise", kpis.enterpriseSubscribers, AdminAmber)
                ).forEach { (label, count, color) ->
                    val pct = (count * 100f / total).toInt()
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(label, color = AdminTextPrimary, fontSize = 12.sp)
                            Text("$count ($pct%)", color = AdminTextSecondary, fontSize = 12.sp)
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(7.dp)
                                .clip(RoundedCornerShape(99.dp))
                                .background(AdminBgTop)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(fraction = (count.toFloat() / total.toFloat()).coerceIn(0f, 1f))
                                    .height(7.dp)
                                    .background(color)
                            )
                        }
                    }
                }
                if (kpis.settlementStatusNote.isNotBlank()) {
                    Text(
                        text = kpis.settlementStatusNote,
                        color = AdminTextSecondary,
                        fontSize = 11.sp
                    )
                }
            }
        }

        // Sub-tab switcher
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            AdminTabPill("Promos (${promos.size})", subTab == 0, AdminAmber, { subTab = 0 }, Modifier.weight(1f))
            AdminTabPill("Play Subs (${subscriptions.size})", subTab == 1, AdminGold, { subTab = 1 }, Modifier.weight(1f))
            AdminTabPill("Events (${events.size})", subTab == 2, AdminCyan, { subTab = 2 }, Modifier.weight(1f))
        }

        when (subTab) {
            0 -> {
                if (promos.isEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = AdminCardBg,
                        border = BorderStroke(1.dp, AdminBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "No promotional access grants issued yet.",
                            color = AdminTextSecondary,
                            fontSize = 12.5.sp,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                } else {
                    promos.forEach { promo ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = AdminCardBg,
                            border = BorderStroke(
                                1.dp,
                                if (promo.status == "ACTIVE") AdminAmber.copy(alpha = 0.45f) else AdminBorder
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    TierBadgePill(promo.tier, promo.status, "PROMOTIONAL_GRANT")
                                    Text(
                                        text = if (promo.expiresAt > 0L) "Exp: ${formatFullDate(promo.expiresAt)}" else "Unlimited",
                                        color = AdminTextSecondary,
                                        fontSize = 11.sp
                                    )
                                }
                                Text(
                                    text = "UID: ${promo.targetUid}",
                                    color = AdminTextPrimary,
                                    fontSize = 12.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                                if (promo.reason.isNotBlank()) {
                                    Text(promo.reason, color = AdminTextSecondary, fontSize = 12.sp)
                                }
                                if (promo.status == "ACTIVE") {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                        OutlinedButton(
                                            enabled = !isBusy,
                                            onClick = { pendingRevokePromo = promo },
                                            border = BorderStroke(1.dp, AdminRed.copy(alpha = 0.6f))
                                        ) {
                                            Text("Revoke Grant", color = AdminRed, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            1 -> {
                if (subscriptions.isEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = AdminCardBg,
                        border = BorderStroke(1.dp, AdminBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "No verified Google Play purchases recorded yet.",
                            color = AdminTextSecondary,
                            fontSize = 12.5.sp,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                } else {
                    subscriptions.forEach { sub ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = AdminCardBg,
                            border = BorderStroke(1.dp, AdminBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    TierBadgePill(sub.tier, sub.status)
                                    Text(
                                        text = if (sub.isTestPurchase) "TEST" else "PROD",
                                        color = if (sub.isTestPurchase) AdminAmber else AdminEmerald,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Text(
                                    text = "${sub.productId} (${sub.basePlanId.ifBlank { sub.billingCycle }})",
                                    color = AdminTextPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text("UID: ${sub.uid}", color = AdminTextSecondary, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                                Text(
                                    text = "Order: ${sub.latestOrderId.ifBlank { "—" }} • Exp: ${formatFullDate(sub.expiryTimeMillis)}",
                                    color = AdminTextSecondary,
                                    fontSize = 11.sp
                                )
                            }
                        }
                    }
                }
            }

            else -> {
                if (refunds.isNotEmpty()) {
                    Text(
                        text = "Refunds & Voided (${refunds.size})",
                        color = AdminRed,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                    refunds.forEach { r ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = AdminRed.copy(alpha = 0.08f),
                            border = BorderStroke(1.dp, AdminRed.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text("${r.eventType} • ${r.productId} (${r.tier})", color = AdminTextPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                                Text("UID: ${r.uid} • Refund: ${formatInr(r.refundInr)}", color = AdminRed, fontSize = 11.5.sp)
                            }
                        }
                    }
                }
                if (events.isEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = AdminCardBg,
                        border = BorderStroke(1.dp, AdminBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "No payment or RTDN events recorded yet.",
                            color = AdminTextSecondary,
                            fontSize = 12.5.sp,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                } else {
                    events.forEach { ev ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = AdminCardBg,
                            border = BorderStroke(1.dp, AdminBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(ev.eventType, color = AdminCyan, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                    Text(formatAdminTimestamp(ev.createdAt), color = AdminTextSecondary, fontSize = 11.sp)
                                }
                                Text("${ev.productId} (${ev.tier}) • ${ev.source}", color = AdminTextPrimary, fontSize = 12.sp)
                                Text("UID: ${ev.uid} • Est. Gross: ${formatInr(ev.estimatedGrossInr)}", color = AdminTextSecondary, fontSize = 11.sp)
                            }
                        }
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
    }

    if (showGrantDialog) {
        GrantPromoDialog(
            initialUid = "",
            onDismiss = { showGrantDialog = false },
            onConfirm = { uid, tier, days, reason ->
                showGrantDialog = false
                onGrantPromo(uid, tier, days, reason)
            }
        )
    }

    pendingRevokePromo?.let { promo ->
        AlertDialog(
            onDismissRequest = { pendingRevokePromo = null },
            containerColor = AdminCardBg,
            titleContentColor = AdminTextPrimary,
            textContentColor = AdminTextSecondary,
            title = { Text("Revoke Promotional Grant?") },
            text = { Text("Revoking ${promo.grantId} will immediately recompute entitlements for ${promo.targetUid}.") },
            confirmButton = {
                Button(
                    onClick = {
                        onRevokePromo(promo.grantId, "Revoked by Super Admin")
                        pendingRevokePromo = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AdminRed, contentColor = Color.White)
                ) {
                    Text("Revoke")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingRevokePromo = null }) {
                    Text("Cancel", color = AdminTextSecondary)
                }
            }
        )
    }
}

@Composable
internal fun GrantPromoDialog(
    initialUid: String,
    onDismiss: () -> Unit,
    onConfirm: (uid: String, tier: String, durationDays: Int, reason: String) -> Unit
) {
    var uid by remember(initialUid) { mutableStateOf(initialUid) }
    var tier by remember { mutableStateOf("PRO") }
    var daysText by remember { mutableStateOf("30") }
    var reason by remember { mutableStateOf("Super Admin Promotional Grant") }
    var validationError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = AdminCardBg,
        titleContentColor = AdminTextPrimary,
        textContentColor = AdminTextSecondary,
        title = { Text("Grant Promotional Access") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = uid,
                    onValueChange = { uid = it },
                    label = { Text("Target Firebase UID", fontSize = 12.sp) },
                    singleLine = true,
                    colors = adminTextFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("PLUS", "PRO", "BUSINESS", "ENTERPRISE").forEach { t ->
                        AdminFilterChipItem(
                            label = t,
                            selected = tier == t,
                            accent = AdminAmber,
                            onClick = { tier = t }
                        )
                    }
                }
                OutlinedTextField(
                    value = daysText,
                    onValueChange = { daysText = it.filter(Char::isDigit) },
                    label = { Text("Duration Days (0 = Unlimited)", fontSize = 12.sp) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    colors = adminTextFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("7" to "7d", "30" to "30d", "90" to "90d", "365" to "1y", "0" to "Unlimited").forEach { (d, lbl) ->
                        AdminFilterChipItem(label = lbl, selected = daysText == d, accent = AdminGold) {
                            daysText = d
                        }
                    }
                }
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it },
                    label = { Text("Audit Reason", fontSize = 12.sp) },
                    singleLine = true,
                    colors = adminTextFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )
                validationError?.let {
                    Text(it, color = AdminRed, fontSize = 12.sp)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val days = daysText.toIntOrNull() ?: -1
                    val err = AdminJsonParsers.validatePromoInput(uid, tier, days, reason)
                    if (err != null) {
                        validationError = err
                    } else {
                        onConfirm(uid.trim(), tier, days, reason.trim())
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = AdminAmber, contentColor = AdminBgTop)
            ) {
                Text("Grant Access", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = AdminTextSecondary)
            }
        }
    )
}

@Composable
internal fun SubscriptionsMenuControlTab(
    config: SystemConfig,
    users: List<AdminPlatformUser>,
    isBusy: Boolean,
    onSaveSubscriptionsMenuEnabled: (Boolean) -> Unit
) {
    var menuEnabled by remember { mutableStateOf(config.subscriptionsMenuEnabled) }
    LaunchedEffect(config.subscriptionsMenuEnabled) {
        menuEnabled = config.subscriptionsMenuEnabled
    }

    val hasPendingChange = menuEnabled != config.subscriptionsMenuEnabled
    val paidUsers = remember(users) { users.count { it.isPaidActive } }
    val freeUsers = remember(users, paidUsers) { (users.size - paidUsers).coerceAtLeast(0) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Status Banner Card
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = AdminCardBg,
            border = BorderStroke(
                1.dp,
                if (menuEnabled) AdminEmerald.copy(alpha = 0.5f) else AdminRed.copy(alpha = 0.5f)
            ),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.WorkspacePremium,
                            contentDescription = null,
                            tint = if (menuEnabled) AdminEmerald else AdminRed,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "App Subscriptions Menu",
                            color = AdminTextPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = (if (menuEnabled) AdminEmerald else AdminRed).copy(alpha = 0.16f)
                    ) {
                        Text(
                            text = if (menuEnabled) "ENABLED" else "DISABLED",
                            color = if (menuEnabled) AdminEmerald else AdminRed,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
                Text(
                    text = "Enable or disable the Subscriptions, Billing, Plan Comparison, and Upgrade prompts inside the ZeroTrace app. Updates take effect in real time.",
                    color = AdminTextSecondary,
                    fontSize = 12.sp
                )
            }
        }

        // Primary Toggle + App Surface Preview
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = AdminCardBg,
            border = BorderStroke(1.dp, AdminBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                AdminSwitchRow(
                    label = "Show Subscriptions Menu in App",
                    checked = menuEnabled,
                    accent = AdminEmerald
                ) {
                    menuEnabled = it
                }

                HorizontalDivider(color = AdminBorder)

                Text(
                    text = "Affected App Surfaces",
                    color = AdminGold,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold
                )

                listOf(
                    "Settings → Membership & Billing Card" to "Plans, Billing Status & Business shortcuts",
                    "Vault → Expand Quota Shortcut" to "Quick upgrade button on Encrypted Vault",
                    "In-App Upgrade Sheets & Plan Routes" to "Google Play checkout sheets & plan comparison"
                ).forEach { (surfaceTitle, surfaceDesc) ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (menuEnabled) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                contentDescription = null,
                                tint = if (menuEnabled) AdminEmerald else AdminTextSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(surfaceTitle, color = AdminTextPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                                Text(surfaceDesc, color = AdminTextSecondary, fontSize = 11.sp)
                            }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = (if (menuEnabled) AdminEmerald else AdminRed).copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = if (menuEnabled) "VISIBLE" else "HIDDEN",
                                color = if (menuEnabled) AdminEmerald else AdminRed,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                            )
                        }
                    }
                }

                if (config.requireProForApp && !menuEnabled) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = AdminAmber.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, AdminAmber.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Note: 'Require Paid Subscription for App Access' is currently ON in the System tab. Users without an active plan will still require an admin grant while the Subscriptions menu is hidden.",
                            color = AdminAmber,
                            fontSize = 11.5.sp,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            }
        }

        Button(
            enabled = !isBusy,
            onClick = { onSaveSubscriptionsMenuEnabled(menuEnabled) },
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = if (menuEnabled) AdminEmerald else AdminRed,
                contentColor = if (menuEnabled) AdminBgTop else Color.White
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
        ) {
            Text(
                text = when {
                    hasPendingChange && menuEnabled -> "Enable Subscriptions Menu in App"
                    hasPendingChange && !menuEnabled -> "Disable Subscriptions Menu in App"
                    menuEnabled -> "Subscriptions Menu Enabled (Re-Sync)"
                    else -> "Subscriptions Menu Disabled (Re-Sync)"
                },
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp
            )
        }

        // Info & User Count Summary
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = AdminCardBg,
            border = BorderStroke(1.dp, AdminBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Text("Subscription Menu Telemetry", color = AdminCyan, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
                AdminDetailRow("Live App State", if (config.subscriptionsMenuEnabled) "Enabled (Visible)" else "Disabled (Hidden)")
                AdminDetailRow("Active Paid Users", paidUsers.toString())
                AdminDetailRow("Free Tier Users", freeUsers.toString())
                if (config.updatedAt > 0L) {
                    AdminDetailRow("Last Config Update", formatFullDate(config.updatedAt))
                }
                Text(
                    text = "Disabling the menu hides subscription screens and upgrade buttons from regular users without revoking existing active entitlements.",
                    color = AdminTextSecondary,
                    fontSize = 11.5.sp
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
internal fun BusinessWorkspacesTab(
    businesses: List<AdminBusinessItem>,
    cloudFunctionsAvailable: Boolean = true,
    isBusy: Boolean,
    onCreateBusiness: (ownerUid: String, name: String, category: String, description: String, supportEmail: String, isPublic: Boolean, seatLimit: Int) -> Unit,
    onRemoveMember: (businessId: String, memberUid: String) -> Unit
) {
    var showCreateDialog by remember { mutableStateOf(false) }
    var managingBiz by remember { mutableStateOf<AdminBusinessItem?>(null) }

    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (!cloudFunctionsAvailable) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = AdminAmber.copy(alpha = 0.1f),
                border = BorderStroke(1.dp, AdminAmber.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Cloud Functions are not deployed on connect-cd680 yet. Deploy functions/ (firebase deploy --only functions) to create and manage Business Workspaces.",
                    color = AdminAmber,
                    fontSize = 11.5.sp,
                    modifier = Modifier.padding(10.dp)
                )
            }
        }
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = AdminCardBg,
            border = BorderStroke(1.dp, AdminBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Business, contentDescription = null, tint = AdminEmerald, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Business Workspaces (${businesses.size})",
                            color = AdminTextPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        text = "Provision team workspaces, seats & auto-replies.",
                        color = AdminTextSecondary,
                        fontSize = 11.5.sp
                    )
                }
                Button(
                    enabled = !isBusy,
                    onClick = { showCreateDialog = true },
                    colors = ButtonDefaults.buttonColors(containerColor = AdminEmerald, contentColor = AdminBgTop),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Create", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        if (businesses.isEmpty()) {
            AdminEmptyState(
                title = "No Business accounts created yet",
                subtitle = "Create a workspace or upgrade an account to Business tier."
            )
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 20.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(businesses, key = { it.businessId }) { biz ->
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = AdminCardBg,
                        border = BorderStroke(1.dp, if (biz.status == "ACTIVE") AdminEmerald.copy(alpha = 0.4f) else AdminBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = biz.name,
                                    color = AdminTextPrimary,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                TierBadgePill(biz.tier, biz.status)
                            }
                            Text(
                                text = "${biz.category} • ${if (biz.isPublic) "Public Directory" else "Private"} • Auto-Reply: ${if (biz.autoReplyEnabled) "On" else "Off"}",
                                color = AdminCyan,
                                fontSize = 11.5.sp
                            )
                            Text(
                                text = "Owner: ${biz.ownerUid} • Seats: ${biz.memberUids.size} / ${biz.seatLimit}",
                                color = AdminTextSecondary,
                                fontSize = 11.5.sp,
                                fontFamily = FontFamily.Monospace
                            )
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                OutlinedButton(
                                    onClick = { managingBiz = biz },
                                    border = BorderStroke(1.dp, AdminGold.copy(alpha = 0.6f))
                                ) {
                                    Text("Manage Members (${biz.memberUids.size})", color = AdminGold, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        var ownerUid by remember { mutableStateOf("") }
        var name by remember { mutableStateOf("") }
        var category by remember { mutableStateOf("Technology") }
        var description by remember { mutableStateOf("") }
        var supportEmail by remember { mutableStateOf("") }
        var seatLimit by remember { mutableStateOf("10") }
        var isPublic by remember { mutableStateOf(true) }
        var error by remember { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            containerColor = AdminCardBg,
            titleContentColor = AdminTextPrimary,
            textContentColor = AdminTextSecondary,
            title = { Text("Provision Business Workspace") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = ownerUid,
                        onValueChange = { ownerUid = it },
                        label = { Text("Owner User UID", fontSize = 12.sp) },
                        singleLine = true,
                        colors = adminTextFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Business Name", fontSize = 12.sp) },
                        singleLine = true,
                        colors = adminTextFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = category,
                        onValueChange = { category = it },
                        label = { Text("Category", fontSize = 12.sp) },
                        singleLine = true,
                        colors = adminTextFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = supportEmail,
                        onValueChange = { supportEmail = it },
                        label = { Text("Support Email", fontSize = 12.sp) },
                        singleLine = true,
                        colors = adminTextFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = description,
                        onValueChange = { description = it },
                        label = { Text("Description", fontSize = 12.sp) },
                        maxLines = 2,
                        colors = adminTextFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = seatLimit,
                        onValueChange = { seatLimit = it.filter(Char::isDigit) },
                        label = { Text("Seat Limit (1-100)", fontSize = 12.sp) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        colors = adminTextFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    AdminSwitchRow("List in Public Business Directory", isPublic, AdminEmerald) { isPublic = it }
                    error?.let { Text(it, color = AdminRed, fontSize = 12.sp) }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (ownerUid.trim().isBlank() || name.trim().length < 2) {
                            error = "Owner UID and Business Name (min 2 chars) are required."
                        } else {
                            showCreateDialog = false
                            onCreateBusiness(
                                ownerUid.trim(),
                                name.trim(),
                                category.trim(),
                                description.trim(),
                                supportEmail.trim(),
                                isPublic,
                                (seatLimit.toIntOrNull() ?: 10).coerceIn(1, 100)
                            )
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AdminEmerald, contentColor = AdminBgTop)
                ) {
                    Text("Create", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) {
                    Text("Cancel", color = AdminTextSecondary)
                }
            }
        )
    }

    managingBiz?.let { biz ->
        AlertDialog(
            onDismissRequest = { managingBiz = null },
            containerColor = AdminCardBg,
            titleContentColor = AdminTextPrimary,
            textContentColor = AdminTextSecondary,
            title = { Text("${biz.name} • Seats (${biz.memberUids.size}/${biz.seatLimit})") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    biz.memberUids.forEach { uid ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = AdminCardElevated,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (uid == biz.ownerUid) "$uid (Owner)" else uid,
                                    color = AdminTextPrimary,
                                    fontSize = 11.5.sp,
                                    fontFamily = FontFamily.Monospace,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (uid != biz.ownerUid) {
                                    IconButton(
                                        enabled = !isBusy,
                                        onClick = {
                                            managingBiz = null
                                            onRemoveMember(biz.businessId, uid)
                                        }
                                    ) {
                                        Icon(Icons.Default.Delete, contentDescription = "Remove Seat", tint = AdminRed, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { managingBiz = null }) {
                    Text("Close", color = AdminGold)
                }
            }
        )
    }
}

@Composable
internal fun AdMobControlsTab(
    adConfig: AdminAdConfig,
    cloudFunctionsAvailable: Boolean = true,
    isBusy: Boolean,
    onSaveAdConfig: (AdminAdConfig) -> Unit
) {
    var enabled by remember { mutableStateOf(adConfig.enabled) }
    var discoverPeople by remember { mutableStateOf(adConfig.discoverPeople) }
    var businessDiscovery by remember { mutableStateOf(adConfig.businessDiscovery) }
    var frequencyCapText by remember { mutableStateOf(adConfig.frequencyCapPerHour.toString()) }
    var minIntervalText by remember { mutableStateOf(adConfig.minIntervalSeconds.toString()) }
    var nonPersonalizedFallback by remember { mutableStateOf(adConfig.nonPersonalizedFallback) }
    var requireUmpConsent by remember { mutableStateOf(adConfig.requireUmpConsent) }
    var error by remember { mutableStateOf<String?>(null) }
    var showConfirm by remember { mutableStateOf(false) }

    LaunchedEffect(adConfig) {
        enabled = adConfig.enabled
        discoverPeople = adConfig.discoverPeople
        businessDiscovery = adConfig.businessDiscovery
        frequencyCapText = adConfig.frequencyCapPerHour.toString()
        minIntervalText = adConfig.minIntervalSeconds.toString()
        nonPersonalizedFallback = adConfig.nonPersonalizedFallback
        requireUmpConsent = adConfig.requireUmpConsent
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (!cloudFunctionsAvailable) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = AdminAmber.copy(alpha = 0.1f),
                border = BorderStroke(1.dp, AdminAmber.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Reading live Firestore adConfiguration/global. Publishing changes requires deploying Cloud Functions (firebase deploy --only functions).",
                    color = AdminAmber,
                    fontSize = 11.5.sp,
                    modifier = Modifier.padding(10.dp)
                )
            }
        }
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = AdminCardBg,
            border = BorderStroke(1.dp, if (enabled) AdminEmerald.copy(alpha = 0.5f) else AdminAmber.copy(alpha = 0.4f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Google AdMob Global Controls", color = AdminTextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = (if (enabled) AdminEmerald else AdminAmber).copy(alpha = 0.16f)
                    ) {
                        Text(
                            text = if (enabled) "ENABLED" else "OFF BY DEFAULT",
                            color = if (enabled) AdminEmerald else AdminAmber,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
                Text(
                    text = "Ads only appear for Free users on approved discovery surfaces. Plus, Pro, Business & Enterprise remain 100% ad-free.",
                    color = AdminTextSecondary,
                    fontSize = 12.sp
                )
            }
        }

        Surface(
            shape = RoundedCornerShape(16.dp),
            color = AdminCardBg,
            border = BorderStroke(1.dp, AdminBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                AdminSwitchRow("Master AdMob Switch (Free Tier Only)", enabled, AdminEmerald) { enabled = it }
                HorizontalDivider(color = AdminBorder)
                AdminSwitchRow("Placement: Discover People", discoverPeople, AdminGold) { discoverPeople = it }
                AdminSwitchRow("Placement: Business Discovery", businessDiscovery, AdminGold) { businessDiscovery = it }
                AdminSwitchRow("Non-Personalized Fallback (NPA)", nonPersonalizedFallback, AdminCyan) { nonPersonalizedFallback = it }
                AdminSwitchRow("Require Google UMP Consent", requireUmpConsent, AdminCyan) { requireUmpConsent = it }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = frequencyCapText,
                        onValueChange = { frequencyCapText = it.filter(Char::isDigit) },
                        label = { Text("Cap / Hour (1-30)", fontSize = 11.5.sp) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        colors = adminTextFieldColors(),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = minIntervalText,
                        onValueChange = { minIntervalText = it.filter(Char::isDigit) },
                        label = { Text("Min Interval Sec (10-3600)", fontSize = 11.5.sp) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        colors = adminTextFieldColors(),
                        modifier = Modifier.weight(1f)
                    )
                }
                error?.let { Text(it, color = AdminRed, fontSize = 12.sp) }
            }
        }

        Surface(
            shape = RoundedCornerShape(16.dp),
            color = AdminCardBg,
            border = BorderStroke(1.dp, AdminRed.copy(alpha = 0.35f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Shield, contentDescription = null, tint = AdminEmerald, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Immutable Blocked Surfaces", color = AdminTextPrimary, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
                }
                Text(
                    text = "Enforced at backend APIs and the Android Ad SDK boundary (AdSurface.isAllowed):",
                    color = AdminTextSecondary,
                    fontSize = 11.5.sp
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    adConfig.blockedSurfaces.forEach { surf ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = AdminRed.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, AdminRed.copy(alpha = 0.4f))
                        ) {
                            Text(
                                text = "BLOCKED: $surf",
                                color = AdminRed,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }
        }

        Button(
            enabled = !isBusy,
            onClick = {
                val cap = frequencyCapText.toIntOrNull() ?: -1
                val interval = minIntervalText.toIntOrNull() ?: -1
                val err = AdminJsonParsers.validateAdConfigInput(cap, interval)
                if (err != null) {
                    error = err
                } else {
                    error = null
                    showConfirm = true
                }
            },
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = AdminGold, contentColor = Color.White),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
        ) {
            Text("Save & Publish Ad Configuration", fontWeight = FontWeight.Bold, fontSize = 14.sp)
        }
        Spacer(modifier = Modifier.height(16.dp))
    }

    if (showConfirm) {
        val nextCfg = adConfig.copy(
            enabled = enabled,
            discoverPeople = discoverPeople,
            businessDiscovery = businessDiscovery,
            frequencyCapPerHour = (frequencyCapText.toIntOrNull() ?: 6).coerceIn(1, 30),
            minIntervalSeconds = (minIntervalText.toIntOrNull() ?: 45).coerceIn(10, 3600),
            nonPersonalizedFallback = nonPersonalizedFallback,
            requireUmpConsent = requireUmpConsent
        )
        AlertDialog(
            onDismissRequest = { showConfirm = false },
            containerColor = AdminCardBg,
            titleContentColor = AdminTextPrimary,
            textContentColor = AdminTextSecondary,
            title = { Text("Confirm Ad Configuration Change") },
            text = {
                Text(
                    "Master AdMob switch will be set to ${if (enabled) "ENABLED" else "DISABLED"} for Free-tier discovery surfaces."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showConfirm = false
                        onSaveAdConfig(nextCfg)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AdminGold, contentColor = Color.White)
                ) {
                    Text("Confirm")
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirm = false }) {
                    Text("Cancel", color = AdminTextSecondary)
                }
            }
        )
    }
}

@Composable
internal fun InvitesGrowthTab(
    invites: List<AdminInviteItem>,
    summary: AdminInviteSummary,
    searchQuery: String,
    isBusy: Boolean,
    onRevokeInvite: (tokenHash: String, reason: String) -> Unit
) {
    var statusFilter by remember { mutableStateOf("ALL") }
    var pendingRevoke by remember { mutableStateOf<AdminInviteItem?>(null) }

    val filtered = remember(invites, searchQuery, statusFilter) {
        val q = searchQuery.trim().lowercase()
        invites.filter { inv ->
            val matchesStatus = statusFilter == "ALL" || inv.status == statusFilter
            val matchesQuery = q.isEmpty() ||
                inv.inviteId.lowercase().contains(q) ||
                inv.inviterName.lowercase().contains(q) ||
                inv.inviterUid.lowercase().contains(q) ||
                inv.method.lowercase().contains(q)
            matchesStatus && matchesQuery
        }
    }

    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AdminMetricCard("Active Invites", summary.active.toString(), Icons.Default.Link, AdminEmerald, Modifier.weight(1f))
            AdminMetricCard("Redemptions", summary.totalRedemptions.toString(), Icons.AutoMirrored.Filled.TrendingUp, AdminCyan, Modifier.weight(1f))
            AdminMetricCard("Exp / Revoked", (summary.expired + summary.revoked).toString(), Icons.Default.Link, AdminRed, Modifier.weight(1f))
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf("ALL", "ACTIVE", "USED", "EXPIRED", "REVOKED").forEach { st ->
                val accent = when (st) {
                    "ACTIVE" -> AdminEmerald
                    "REVOKED" -> AdminRed
                    "EXPIRED" -> AdminAmber
                    else -> AdminCyan
                }
                AdminFilterChipItem(
                    label = st,
                    selected = statusFilter == st,
                    accent = accent,
                    onClick = { statusFilter = st }
                )
            }
        }

        if (filtered.isEmpty()) {
            AdminEmptyState(
                title = if (invites.isEmpty()) "No invite tokens issued yet" else "No matching invites",
                subtitle = "Invitation links, QR tokens, and referral codes appear here."
            )
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 20.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(filtered, key = { it.tokenHash }) { inv ->
                    val statusColor = when (inv.status) {
                        "ACTIVE" -> AdminEmerald
                        "REVOKED" -> AdminRed
                        "EXPIRED" -> AdminAmber
                        else -> AdminCyan
                    }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = AdminCardBg,
                        border = BorderStroke(1.dp, AdminBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Surface(shape = RoundedCornerShape(6.dp), color = AdminGold.copy(alpha = 0.16f)) {
                                        Text(inv.method, color = AdminGold, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                                    }
                                    Surface(shape = RoundedCornerShape(6.dp), color = statusColor.copy(alpha = 0.16f)) {
                                        Text(inv.status, color = statusColor, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                                    }
                                }
                                Text("Uses: ${inv.usedCount}/${inv.maxUses}", color = AdminTextSecondary, fontSize = 11.5.sp)
                            }
                            Text("Inviter: ${inv.inviterName} (${inv.inviterUid.take(12)})", color = AdminTextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            Text("ID: ${inv.inviteId.ifBlank { inv.tokenHash.take(16) }} • Exp: ${formatFullDate(inv.expiresAt)}", color = AdminTextSecondary, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                            if (inv.status == "ACTIVE") {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                    OutlinedButton(
                                        enabled = !isBusy,
                                        onClick = { pendingRevoke = inv },
                                        border = BorderStroke(1.dp, AdminRed.copy(alpha = 0.6f))
                                    ) {
                                        Text("Revoke Token", color = AdminRed, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    pendingRevoke?.let { inv ->
        AlertDialog(
            onDismissRequest = { pendingRevoke = null },
            containerColor = AdminCardBg,
            titleContentColor = AdminTextPrimary,
            textContentColor = AdminTextSecondary,
            title = { Text("Revoke Invite Token?") },
            text = {
                Text("Invite ${inv.inviteId} by ${inv.inviterName} will immediately stop working across link, QR, and referral code redemption.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRevokeInvite(inv.tokenHash, "Revoked by Super Admin")
                        pendingRevoke = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AdminRed, contentColor = Color.White)
                ) {
                    Text("Revoke")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingRevoke = null }) {
                    Text("Cancel", color = AdminTextSecondary)
                }
            }
        )
    }
}

@Composable
internal fun SystemControlsTab(
    config: SystemConfig,
    users: List<AdminPlatformUser>,
    reports: List<AbuseReport>,
    userStats: Map<String, UserMetadataStats>,
    kpis: AdminRevenueKpis,
    isBusy: Boolean,
    onSaveConfig: (SystemConfig) -> Unit,
    onSetAdminRole: (targetUid: String, role: String) -> Unit
) {
    var maintenanceMode by remember { mutableStateOf(config.maintenanceMode) }
    var maintenanceMessage by remember { mutableStateOf(config.maintenanceMessage) }
    var announcementText by remember { mutableStateOf(config.announcementText) }
    var announcementLevel by remember { mutableStateOf(config.announcementLevel) }
    var requireProForApp by remember { mutableStateOf(config.requireProForApp) }

    var rbacTargetUid by remember { mutableStateOf("") }
    var rbacRole by remember { mutableStateOf("subscription_manager") }

    LaunchedEffect(config) {
        maintenanceMode = config.maintenanceMode
        maintenanceMessage = config.maintenanceMessage
        announcementText = config.announcementText
        announcementLevel = config.announcementLevel
        requireProForApp = config.requireProForApp
    }

    val suspendedCount = remember(users) { users.count { it.isSuspended } }
    val totalMsgs = remember(users, userStats) {
        maxOf(users.sumOf { it.messagesSentCount }, userStats.values.sumOf { it.messagesSentCount })
    }
    val totalCalls = remember(users, userStats) {
        maxOf(users.sumOf { it.callsStartedCount }, userStats.values.sumOf { it.callsStartedCount })
    }
    val totalStatuses = remember(users, userStats) {
        maxOf(users.sumOf { it.statusesPostedCount }, userStats.values.sumOf { it.statusesPostedCount })
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = AdminCardBg,
            border = BorderStroke(1.dp, AdminBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Settings, contentDescription = null, tint = AdminEmerald, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("App Access & Maintenance Controls", color = AdminTextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                }
                AdminSwitchRow("Disable App for All (Maintenance / Kill Switch)", maintenanceMode, AdminRed) { maintenanceMode = it }
                OutlinedTextField(
                    value = maintenanceMessage,
                    onValueChange = { maintenanceMessage = it },
                    label = { Text("Maintenance Banner Message", fontSize = 12.sp) },
                    minLines = 2,
                    maxLines = 3,
                    shape = RoundedCornerShape(12.dp),
                    colors = adminTextFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )
                HorizontalDivider(color = AdminBorder)
                AdminSwitchRow("Require Paid Subscription for App Access", requireProForApp, AdminAmber) { requireProForApp = it }
                Text(
                    text = "When enabled, users without an active paid plan (Plus/Pro/Business/Enterprise) see the subscription gate upon sign-in.",
                    color = AdminTextSecondary,
                    fontSize = 11.5.sp
                )
            }
        }

        Surface(
            shape = RoundedCornerShape(16.dp),
            color = AdminCardBg,
            border = BorderStroke(1.dp, AdminBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Global Announcement Banner", color = AdminTextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    if (announcementText.isNotBlank()) {
                        TextButton(onClick = { announcementText = "" }) {
                            Text("Clear", color = AdminRed, fontSize = 12.sp)
                        }
                    }
                }
                OutlinedTextField(
                    value = announcementText,
                    onValueChange = { announcementText = it },
                    placeholder = { Text("Leave blank to hide global banner...", color = AdminTextSecondary, fontSize = 12.sp) },
                    minLines = 2,
                    maxLines = 3,
                    shape = RoundedCornerShape(12.dp),
                    colors = adminTextFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AnnouncementLevel.entries.forEach { level ->
                        val accent = when (level) {
                            AnnouncementLevel.INFO -> AdminCyan
                            AnnouncementLevel.WARNING -> AdminAmber
                            AnnouncementLevel.CRITICAL -> AdminRed
                        }
                        AdminFilterChipItem(level.label, announcementLevel == level, accent) {
                            announcementLevel = level
                        }
                    }
                }
            }
        }

        Button(
            enabled = !isBusy,
            onClick = {
                onSaveConfig(
                    config.copy(
                        maintenanceMode = maintenanceMode,
                        maintenanceMessage = maintenanceMessage,
                        announcementText = announcementText,
                        announcementLevel = announcementLevel,
                        requireProForApp = requireProForApp
                    )
                )
            },
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = AdminEmerald, contentColor = AdminBgTop),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
        ) {
            Text("Publish System Configuration", fontWeight = FontWeight.Bold, fontSize = 14.sp)
        }

        // RBAC Admin Role Assignment
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = AdminCardBg,
            border = BorderStroke(1.dp, AdminGold.copy(alpha = 0.4f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Security, contentDescription = null, tint = AdminGold, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Admin RBAC Role Assignment", color = AdminTextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                }
                OutlinedTextField(
                    value = rbacTargetUid,
                    onValueChange = { rbacTargetUid = it },
                    label = { Text("Target Firebase UID", fontSize = 12.sp) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = adminTextFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        "super_admin" to "super_admin",
                        "subscription_manager" to "subscription_manager",
                        "finance_readonly" to "finance_readonly",
                        "none" to "Revoke Role"
                    ).forEach { (roleVal, lbl) ->
                        AdminFilterChipItem(
                            label = lbl,
                            selected = rbacRole == roleVal,
                            accent = if (roleVal == "none") AdminRed else AdminGold,
                            onClick = { rbacRole = roleVal }
                        )
                    }
                }
                OutlinedButton(
                    enabled = !isBusy && rbacTargetUid.trim().isNotBlank(),
                    onClick = {
                        onSetAdminRole(rbacTargetUid.trim(), rbacRole)
                        rbacTargetUid = ""
                    },
                    border = BorderStroke(1.dp, AdminGold.copy(alpha = 0.6f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Update Admin Claim", color = AdminGold, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
            }
        }

        Surface(
            shape = RoundedCornerShape(16.dp),
            color = AdminCardBg,
            border = BorderStroke(1.dp, AdminBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Text("Platform Telemetry Summary", color = AdminGold, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                AdminDetailRow("Total Users", users.size.toString())
                AdminDetailRow("Plus / Pro / Business", "${kpis.plusSubscribers} / ${kpis.proSubscribers} / ${kpis.businessSubscribers}")
                AdminDetailRow("Active Businesses", kpis.activeBusinesses.toString())
                AdminDetailRow("Suspended Accounts", suspendedCount.toString())
                AdminDetailRow("Total Abuse Reports", reports.size.toString())
                AdminDetailRow("Total Messages Relayed", totalMsgs.toString())
                AdminDetailRow("Total Calls Initiated", totalCalls.toString())
                AdminDetailRow("Total Statuses Posted", totalStatuses.toString())
                if (config.updatedAt > 0L) {
                    AdminDetailRow("Last Config Update", formatFullDate(config.updatedAt))
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
fun FeatureControlsTab(
    config: SystemConfig,
    isBusy: Boolean,
    onToggleFeature: (SystemFeature, Boolean) -> Unit,
    onEnableAllFeatures: () -> Unit
) {
    var selectedCategory by remember { mutableStateOf<SystemFeatureCategory?>(null) }
    var filterQuery by remember { mutableStateOf("") }

    val enabledCount = config.enabledFeatureCount()
    val totalCount = config.totalFeatureCount()
    val disabledCount = (totalCount - enabledCount).coerceAtLeast(0)

    val categoriesToShow = remember(selectedCategory) {
        if (selectedCategory != null) listOf(selectedCategory!!) else SystemFeatureCategory.entries
    }

    val normalizedQuery = filterQuery.trim().lowercase()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Summary Banner Card
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = AdminCardBg,
            border = BorderStroke(
                1.dp,
                if (disabledCount == 0) AdminEmerald.copy(alpha = 0.5f) else AdminAmber.copy(alpha = 0.5f)
            ),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.ToggleOn,
                            contentDescription = null,
                            tint = if (disabledCount == 0) AdminEmerald else AdminAmber,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Real-Time Feature Controls",
                            color = AdminTextPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = (if (disabledCount == 0) AdminEmerald else AdminAmber).copy(alpha = 0.16f)
                    ) {
                        Text(
                            text = "$enabledCount / $totalCount ON",
                            color = if (disabledCount == 0) AdminEmerald else AdminAmber,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
                Text(
                    text = "Enable or disable any ZeroTrace feature at any time. Toggles apply immediately across Firebase security rules, Cloud Functions, and active client apps.",
                    color = AdminTextSecondary,
                    fontSize = 12.sp
                )
                if (disabledCount > 0) {
                    Button(
                        enabled = !isBusy,
                        onClick = onEnableAllFeatures,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = AdminEmerald,
                            contentColor = AdminBgTop
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Enable All Features ($disabledCount off)",
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                    }
                }
            }
        }

        // Quick Search Input
        OutlinedTextField(
            value = filterQuery,
            onValueChange = { filterQuery = it },
            placeholder = {
                Text("Filter features (messaging, calls, vault, AI...)", color = AdminTextSecondary, fontSize = 12.5.sp)
            },
            leadingIcon = {
                Icon(Icons.Default.Search, contentDescription = null, tint = AdminCyan, modifier = Modifier.size(18.dp))
            },
            trailingIcon = {
                if (filterQuery.isNotEmpty()) {
                    IconButton(onClick = { filterQuery = "" }) {
                        Icon(Icons.Default.Close, contentDescription = "Clear filter", tint = AdminTextSecondary, modifier = Modifier.size(18.dp))
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            colors = adminTextFieldColors(),
            modifier = Modifier.fillMaxWidth()
        )

        // Category Filter Chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AdminFilterChipItem(
                label = "All ($totalCount)",
                selected = selectedCategory == null,
                accent = AdminCyan,
                onClick = { selectedCategory = null }
            )
            SystemFeatureCategory.entries.forEach { cat ->
                val catFeatures = SystemFeature.entries.filter { it.category == cat }
                val catOn = catFeatures.count { config.isFeatureToggleOn(it) }
                AdminFilterChipItem(
                    label = "${cat.label} ($catOn/${catFeatures.size})",
                    selected = selectedCategory == cat,
                    accent = AdminGold,
                    onClick = { selectedCategory = cat }
                )
            }
        }

        // Categorized Feature Cards
        categoriesToShow.forEach { category ->
            val featuresInCategory = SystemFeature.entries.filter { feature ->
                feature.category == category && (
                    normalizedQuery.isBlank() ||
                        feature.title.lowercase().contains(normalizedQuery) ||
                        feature.description.lowercase().contains(normalizedQuery) ||
                        feature.key.lowercase().contains(normalizedQuery)
                    )
            }
            if (featuresInCategory.isNotEmpty()) {
                val catEnabled = featuresInCategory.count { config.isFeatureToggleOn(it) }
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = AdminCardBg,
                    border = BorderStroke(1.dp, AdminBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = category.label,
                                color = AdminGold,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "$catEnabled / ${featuresInCategory.size} active",
                                color = AdminTextSecondary,
                                fontSize = 11.sp
                            )
                        }

                        featuresInCategory.forEachIndexed { idx, feature ->
                            if (idx > 0) {
                                HorizontalDivider(color = AdminBorder.copy(alpha = 0.7f))
                            }
                            val isOn = config.isFeatureToggleOn(feature)
                            val pausedByCalls = feature == SystemFeature.VIDEO_CALLS && !config.callsEnabled
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = feature.title,
                                            color = AdminTextPrimary,
                                            fontSize = 13.5.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = (if (isOn && !pausedByCalls) AdminEmerald else AdminRed).copy(alpha = 0.16f)
                                        ) {
                                            Text(
                                                text = when {
                                                    pausedByCalls -> "PAUSED"
                                                    isOn -> "ON"
                                                    else -> "OFF"
                                                },
                                                color = if (isOn && !pausedByCalls) AdminEmerald else AdminRed,
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = if (pausedByCalls) {
                                            "${feature.description} (paused while Voice & Video Calling is OFF)"
                                        } else {
                                            feature.description
                                        },
                                        color = AdminTextSecondary,
                                        fontSize = 11.5.sp,
                                        lineHeight = 15.sp
                                    )
                                }
                                Switch(
                                    checked = isOn,
                                    enabled = !isBusy,
                                    onCheckedChange = { next -> onToggleFeature(feature, next) },
                                    modifier = Modifier.semantics {
                                        contentDescription = "Toggle ${feature.title}"
                                    },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = Color.White,
                                        checkedTrackColor = AdminEmerald,
                                        uncheckedThumbColor = AdminTextSecondary,
                                        uncheckedTrackColor = AdminBgTop
                                    )
                                )
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
    }
}

