package com.connect.chat.ui.business

import android.widget.Toast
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.connect.chat.data.local.PublicIdentityUtils
import com.connect.chat.monetization.model.BusinessRole
import com.connect.chat.monetization.model.MonetizationFeature
import com.connect.chat.ui.components.ZeroTraceSectionTag
import com.connect.chat.ui.components.ZeroTraceStatusChip
import com.connect.chat.ui.theme.ConnectAmbientBackground
import com.connect.chat.ui.theme.GlassCard
import com.connect.chat.ui.theme.LocalZeroTraceTokens
import com.connect.chat.ui.theme.ZeroTraceRadius
import kotlinx.coroutines.launch

@Composable
fun BusinessAccountScreen(
    onBackClick: () -> Unit,
    onOpenPlans: () -> Unit
) {
    val context = LocalContext.current
    val app = ConnectApp.instance
    val tokens = LocalZeroTraceTokens.current
    val scope = rememberCoroutineScope()

    val entitlements by app.entitlementService.entitlements.collectAsStateWithLifecycle()
    val business by app.entitlementService.businessAccount.collectAsStateWithLifecycle()
    val members by app.entitlementService.businessMembers.collectAsStateWithLifecycle()

    var showCreateForm by remember { mutableStateOf(false) }
    var showInviteDialog by remember { mutableStateOf(false) }
    var showJoinInviteDialog by remember { mutableStateOf(false) }
    var isBusy by remember { mutableStateOf(false) }

    var createName by remember { mutableStateOf("") }
    var createCategory by remember { mutableStateOf("Technology") }
    var createDesc by remember { mutableStateOf("") }
    var createEmail by remember { mutableStateOf("") }
    var createPublic by remember { mutableStateOf(true) }

    var inviteTargetIdentifier by remember { mutableStateOf("") }
    var inviteRole by remember { mutableStateOf(BusinessRole.AGENT) }
    var lastIssuedInviteId by remember { mutableStateOf<String?>(null) }

    var joinInviteCode by remember { mutableStateOf("") }

    if (showInviteDialog && business != null) {
        AlertDialog(
            onDismissRequest = { showInviteDialog = false },
            title = { Text("Invite Team Member", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Seats used: ${business!!.memberUids.size} / ${business!!.seatLimit}",
                        fontSize = 12.sp,
                        color = tokens.secondaryText
                    )
                    OutlinedTextField(
                        value = inviteTargetIdentifier,
                        onValueChange = { inviteTargetIdentifier = it },
                        label = { Text("Staff Email or @username") },
                        placeholder = { Text("teammate@company.com or @username") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(BusinessRole.ADMIN, BusinessRole.AGENT, BusinessRole.ANALYST).forEach { role ->
                            val selected = inviteRole == role
                            OutlinedButton(
                                onClick = { inviteRole = role },
                                border = BorderStroke(1.dp, if (selected) tokens.primaryAccent else tokens.divider),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(role.label, fontSize = 11.sp, color = if (selected) tokens.primaryAccent else tokens.secondaryText)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = !isBusy && inviteTargetIdentifier.isNotBlank(),
                    onClick = {
                        val rawTarget = inviteTargetIdentifier.trim()
                        val looksLikeEmail = rawTarget.contains("@") && !rawTarget.startsWith("@") && rawTarget.substringAfter("@").contains(".")
                        val targetEmail = if (looksLikeEmail) rawTarget else ""
                        val targetUsername = if (looksLikeEmail) "" else rawTarget.removePrefix("@")
                        scope.launch {
                            isBusy = true
                            val res = app.entitlementService.inviteBusinessMember(
                                businessId = business!!.businessId,
                                targetEmail = targetEmail,
                                targetUsername = targetUsername,
                                role = inviteRole
                            )
                            isBusy = false
                            res.onSuccess { invId ->
                                lastIssuedInviteId = invId
                                showInviteDialog = false
                                inviteTargetIdentifier = ""
                                Toast.makeText(context, "Invitation created: $invId", Toast.LENGTH_LONG).show()
                            }.onFailure { err ->
                                Toast.makeText(context, err.message ?: "Invite failed", Toast.LENGTH_LONG).show()
                            }
                        }
                    }
                ) {
                    Text("Send Invite")
                }
            },
            dismissButton = {
                TextButton(onClick = { showInviteDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showJoinInviteDialog) {
        AlertDialog(
            onDismissRequest = { showJoinInviteDialog = false },
            title = { Text("Accept Business Invitation", fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = joinInviteCode,
                    onValueChange = { joinInviteCode = it },
                    label = { Text("Invitation ID (e.g. binv_...)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    enabled = !isBusy && joinInviteCode.isNotBlank(),
                    onClick = {
                        scope.launch {
                            isBusy = true
                            val res = app.entitlementService.acceptBusinessInvitation(joinInviteCode.trim())
                            isBusy = false
                            res.onSuccess {
                                showJoinInviteDialog = false
                                joinInviteCode = ""
                                Toast.makeText(context, "Joined Business team!", Toast.LENGTH_SHORT).show()
                            }.onFailure { err ->
                                Toast.makeText(context, err.message ?: "Unable to join", Toast.LENGTH_LONG).show()
                            }
                        }
                    }
                ) {
                    Text("Join Team")
                }
            },
            dismissButton = {
                TextButton(onClick = { showJoinInviteDialog = false }) { Text("Cancel") }
            }
        )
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
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = tokens.primaryText)
                        }
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("ZeroTrace Business", color = tokens.primaryText, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold)
                        Text("Verified profile, team inbox, auto-replies & staff seats", color = tokens.secondaryText, fontSize = 11.5.sp)
                    }
                    ZeroTraceStatusChip(
                        text = entitlements.tier.badge,
                        accent = if (entitlements.isBusinessActive()) tokens.success else tokens.warning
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
                val activeBiz = business
                if (activeBiz == null) {
                    item(key = "no_business_card") {
                        GlassCard(shape = ZeroTraceRadius.elevatedCardShape, elevated = true) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Business, contentDescription = null, tint = tokens.secondaryAccent)
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(
                                        text = if (entitlements.hasFeature(MonetizationFeature.BUSINESS_PROFILE)) {
                                            "Create Your Business Account"
                                        } else {
                                            "Business Plan or Team Invite Required"
                                        },
                                        color = tokens.primaryText,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Text(
                                    text = "Unlock a verified Business profile, team inbox, automated replies, customer management, analytics, and staff seats.",
                                    color = tokens.secondaryText,
                                    fontSize = 12.5.sp
                                )

                                if (entitlements.hasFeature(MonetizationFeature.BUSINESS_PROFILE) || showCreateForm) {
                                    OutlinedTextField(
                                        value = createName,
                                        onValueChange = { createName = it },
                                        label = { Text("Business Name") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    OutlinedTextField(
                                        value = createCategory,
                                        onValueChange = { createCategory = it },
                                        label = { Text("Category") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    OutlinedTextField(
                                        value = createDesc,
                                        onValueChange = { createDesc = it },
                                        label = { Text("Description") },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    OutlinedTextField(
                                        value = createEmail,
                                        onValueChange = { createEmail = it },
                                        label = { Text("Support Email") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text("List in Public Business Directory", color = tokens.primaryText, fontSize = 13.sp)
                                        Switch(checked = createPublic, onCheckedChange = { createPublic = it })
                                    }
                                    Button(
                                        enabled = !isBusy && createName.trim().length >= 2,
                                        onClick = {
                                            scope.launch {
                                                isBusy = true
                                                val res = app.entitlementService.createBusinessAccount(
                                                    name = createName.trim(),
                                                    category = createCategory.trim(),
                                                    description = createDesc.trim(),
                                                    supportEmail = createEmail.trim(),
                                                    isPublic = createPublic
                                                )
                                                isBusy = false
                                                res.onSuccess {
                                                    Toast.makeText(context, "Business created!", Toast.LENGTH_SHORT).show()
                                                }.onFailure { err ->
                                                    Toast.makeText(context, err.message ?: "Failed to create business", Toast.LENGTH_LONG).show()
                                                }
                                            }
                                        },
                                        shape = ZeroTraceRadius.buttonShape,
                                        colors = ButtonDefaults.buttonColors(containerColor = tokens.primaryAccent, contentColor = tokens.onAccent),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        if (isBusy) {
                                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = tokens.onAccent)
                                        } else {
                                            Icon(Icons.Default.Add, contentDescription = null)
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Create Business Account", fontWeight = FontWeight.Bold)
                                        }
                                    }
                                } else {
                                    Button(
                                        onClick = onOpenPlans,
                                        shape = ZeroTraceRadius.buttonShape,
                                        colors = ButtonDefaults.buttonColors(containerColor = tokens.secondaryAccent, contentColor = tokens.onAccent),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text("Upgrade to ZeroTrace Business", fontWeight = FontWeight.Bold)
                                    }
                                }

                                OutlinedButton(
                                    onClick = { showJoinInviteDialog = true },
                                    shape = ZeroTraceRadius.buttonShape,
                                    border = BorderStroke(1.dp, tokens.divider),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Default.PersonAdd, contentDescription = null, tint = tokens.primaryAccent, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Join Existing Business via Invite ID", color = tokens.primaryText)
                                }
                            }
                        }
                    }
                } else {
                    item(key = "business_overview") {
                        var autoReplyEnabled by remember(activeBiz.autoReplyEnabled) { mutableStateOf(activeBiz.autoReplyEnabled) }
                        var autoReplyMessage by remember(activeBiz.autoReplyMessage) { mutableStateOf(activeBiz.autoReplyMessage) }
                        var isPublic by remember(activeBiz.isPublic) { mutableStateOf(activeBiz.isPublic) }

                        GlassCard(shape = ZeroTraceRadius.elevatedCardShape, elevated = true) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(activeBiz.name, color = tokens.primaryText, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                                        Text("${activeBiz.category} • ${activeBiz.memberUids.size}/${activeBiz.seatLimit} seats", color = tokens.secondaryText, fontSize = 12.sp)
                                    }
                                    ZeroTraceStatusChip(
                                        text = activeBiz.status.label.uppercase(),
                                        accent = if (activeBiz.status.isEntitled) tokens.success else tokens.error
                                    )
                                }

                                HorizontalDivider(color = tokens.divider)

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    MetricTile("Customers", activeBiz.customerCount.toString(), Modifier.weight(1f))
                                    MetricTile("Team Inbox", activeBiz.inboundConversations.toString(), Modifier.weight(1f))
                                    MetricTile("Auto Replies", activeBiz.autoRepliesSent.toString(), Modifier.weight(1f))
                                }

                                HorizontalDivider(color = tokens.divider)

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("Public Business Discovery", color = tokens.primaryText, fontSize = 13.sp)
                                    Switch(checked = isPublic, onCheckedChange = { isPublic = it })
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("Automated Replies", color = tokens.primaryText, fontSize = 13.sp)
                                    Switch(checked = autoReplyEnabled, onCheckedChange = { autoReplyEnabled = it })
                                }

                                if (autoReplyEnabled) {
                                    OutlinedTextField(
                                        value = autoReplyMessage,
                                        onValueChange = { autoReplyMessage = it },
                                        label = { Text("Automated Reply Message") },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }

                                Button(
                                    enabled = !isBusy,
                                    onClick = {
                                        scope.launch {
                                            isBusy = true
                                            val res = app.entitlementService.updateBusinessSettings(
                                                businessId = activeBiz.businessId,
                                                isPublic = isPublic,
                                                autoReplyEnabled = autoReplyEnabled,
                                                autoReplyMessage = autoReplyMessage
                                            )
                                            isBusy = false
                                            res.onSuccess {
                                                Toast.makeText(context, "Business settings saved.", Toast.LENGTH_SHORT).show()
                                            }.onFailure { err ->
                                                Toast.makeText(context, err.message ?: "Update failed", Toast.LENGTH_LONG).show()
                                            }
                                        }
                                    },
                                    shape = ZeroTraceRadius.buttonShape,
                                    colors = ButtonDefaults.buttonColors(containerColor = tokens.primaryAccent, contentColor = tokens.onAccent),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("Save Business Settings", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    if (!lastIssuedInviteId.isNullOrBlank()) {
                        item(key = "last_invite") {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = tokens.success.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, tokens.success.copy(alpha = 0.4f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "Latest Invitation ID (share with staff member): $lastIssuedInviteId",
                                    color = tokens.primaryText,
                                    fontSize = 12.sp,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }
                    }

                    item(key = "staff_header") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ZeroTraceSectionTag(label = "Staff Seats (${activeBiz.memberUids.size}/${activeBiz.seatLimit})")
                            TextButton(onClick = { showInviteDialog = true }) {
                                Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Invite Staff")
                            }
                        }
                    }

                    items(members.filter { it.status == "ACTIVE" }, key = { it.uid }) { member ->
                        GlassCard(shape = ZeroTraceRadius.cardShape) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    val memberName = member.displayName
                                        .takeIf { it.isNotBlank() && !PublicIdentityUtils.isInternalUidLike(it, member.uid) }
                                        ?: "Team Member (${member.role.label})"
                                    val safeHandle = PublicIdentityUtils.resolvePublicHandle(
                                        phoneOrHandle = member.publicHandle,
                                        internalUid = member.uid
                                    )
                                    Text(memberName, color = tokens.primaryText, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
                                    val detailPrefix = if (safeHandle.isNotBlank()) "$safeHandle • " else ""
                                    Text(
                                        text = "${detailPrefix}Role: ${member.role.label} • ${member.permissions.joinToString(", ")}",
                                        color = tokens.secondaryText,
                                        fontSize = 11.sp
                                    )
                                }
                                if (member.role != BusinessRole.OWNER) {
                                    IconButton(
                                        onClick = {
                                            scope.launch {
                                                val res = app.entitlementService.removeBusinessMember(
                                                    businessId = activeBiz.businessId,
                                                    memberUid = member.uid
                                                )
                                                res.onSuccess {
                                                    Toast.makeText(context, "Removed staff seat and revoked Business entitlements.", Toast.LENGTH_SHORT).show()
                                                }.onFailure { err ->
                                                    Toast.makeText(context, err.message ?: "Failed", Toast.LENGTH_LONG).show()
                                                }
                                            }
                                        }
                                    ) {
                                        Icon(Icons.Default.DeleteOutline, contentDescription = "Remove Member", tint = tokens.error)
                                    }
                                } else {
                                    ZeroTraceStatusChip(text = "OWNER", accent = tokens.primaryAccent)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MetricTile(label: String, value: String, modifier: Modifier = Modifier) {
    val tokens = LocalZeroTraceTokens.current
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, color = tokens.primaryText, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
        Text(label, color = tokens.secondaryText, fontSize = 11.sp)
    }
}
