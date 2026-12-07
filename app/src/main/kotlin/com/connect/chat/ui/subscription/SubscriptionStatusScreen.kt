package com.connect.chat.ui.subscription

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.connect.chat.ConnectApp
import com.connect.chat.monetization.model.MonetizationFeature
import com.connect.chat.ui.components.ZeroTraceSectionTag
import com.connect.chat.ui.components.ZeroTraceStatusChip
import com.connect.chat.ui.theme.ConnectAmbientBackground
import com.connect.chat.ui.theme.GlassCard
import com.connect.chat.ui.theme.LocalZeroTraceTokens
import com.connect.chat.ui.theme.ZeroTraceRadius
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SubscriptionStatusScreen(
    onBackClick: () -> Unit,
    onOpenPlans: () -> Unit
) {
    val context = LocalContext.current
    val app = ConnectApp.instance
    val tokens = LocalZeroTraceTokens.current
    val scope = rememberCoroutineScope()

    val entitlements by app.entitlementService.entitlements.collectAsStateWithLifecycle()
    val subscription by app.entitlementService.subscription.collectAsStateWithLifecycle()
    var isRefreshing by remember { mutableStateOf(false) }

    val dateFormatter = remember { SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()) }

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
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = tokens.primaryText)
                        }
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Subscription Status", color = tokens.primaryText, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold)
                        Text("Server-verified Firestore entitlements", color = tokens.secondaryText, fontSize = 11.5.sp)
                    }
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
                item(key = "entitlement_summary") {
                    GlassCard(shape = ZeroTraceRadius.elevatedCardShape, elevated = true) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Current Plan: ${entitlements.tier.displayName}",
                                    color = tokens.primaryText,
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                                ZeroTraceStatusChip(
                                    text = entitlements.status.label.uppercase(),
                                    accent = if (entitlements.isPaidEntitled()) tokens.success else tokens.warning
                                )
                            }
                            HorizontalDivider(color = tokens.divider)
                            StatusInfoRow("Entitlement Source", entitlements.source.label)
                            StatusInfoRow("Ad-Free Status", if (entitlements.isAdFree()) "Enabled (No Ads)" else "Ad-Supported Discovery")
                            StatusInfoRow("Max Linked Devices", "${entitlements.maxDevices} device(s)")
                            StatusInfoRow("Vault Storage Quota", "${entitlements.storageQuotaMb} MB")
                            if (entitlements.expiresAt > 0L) {
                                StatusInfoRow("Renews / Expires", dateFormatter.format(Date(entitlements.expiresAt)))
                            }
                            if (subscription.productId.isNotBlank()) {
                                StatusInfoRow("Play SKU", "${subscription.productId} (${subscription.basePlanId})")
                            }
                            if (entitlements.businessId.isNotBlank()) {
                                StatusInfoRow("Business Team Role", entitlements.businessRole.ifBlank { "MEMBER" })
                            }
                        }
                    }
                }

                item(key = "actions") {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    isRefreshing = true
                                    app.entitlementService.refreshFromBackend()
                                    isRefreshing = false
                                }
                            },
                            enabled = !isRefreshing,
                            shape = ZeroTraceRadius.buttonShape,
                            border = BorderStroke(1.dp, tokens.divider),
                            modifier = Modifier.weight(1f)
                        ) {
                            if (isRefreshing) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Default.Refresh, contentDescription = null, tint = tokens.primaryAccent, modifier = Modifier.size(17.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Refresh", color = tokens.primaryText)
                            }
                        }
                        Button(
                            onClick = onOpenPlans,
                            shape = ZeroTraceRadius.buttonShape,
                            colors = ButtonDefaults.buttonColors(containerColor = tokens.primaryAccent, contentColor = tokens.onAccent),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Change Plan", fontWeight = FontWeight.Bold)
                        }
                    }
                }

                item(key = "play_manage") {
                    OutlinedButton(
                        onClick = { app.playBillingManager.openPlaySubscriptionManagement(context, subscription.productId) },
                        shape = ZeroTraceRadius.buttonShape,
                        border = BorderStroke(1.dp, tokens.divider),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Manage Billing in Google Play Store", color = tokens.secondaryText)
                    }
                }

                item(key = "matrix_header") {
                    ZeroTraceSectionTag(label = "Verified Feature Matrix")
                }

                items(MonetizationFeature.entries.toList(), key = { it.key }) { feature ->
                    val unlocked = entitlements.hasFeature(feature)
                    GlassCard(shape = ZeroTraceRadius.cardShape) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (unlocked) Icons.Default.CheckCircle else Icons.Default.Lock,
                                contentDescription = null,
                                tint = if (unlocked) tokens.success else tokens.secondaryText,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(feature.label, color = tokens.primaryText, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
                                Text("Required tier: ${feature.minimumTier.displayName}", color = tokens.secondaryText, fontSize = 11.sp)
                            }
                            ZeroTraceStatusChip(
                                text = if (unlocked) "UNLOCKED" else feature.minimumTier.badge,
                                accent = if (unlocked) tokens.success else tokens.secondaryText
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusInfoRow(label: String, value: String) {
    val tokens = LocalZeroTraceTokens.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = label, color = tokens.secondaryText, fontSize = 12.5.sp)
        Text(text = value, color = tokens.primaryText, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
    }
}
