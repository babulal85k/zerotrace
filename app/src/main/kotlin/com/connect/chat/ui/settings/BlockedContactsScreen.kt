package com.connect.chat.ui.settings

import android.widget.Toast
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.PersonAddDisabled
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import com.connect.chat.ui.common.AvatarView
import com.connect.chat.ui.theme.ConnectAmbientBackground
import com.connect.chat.ui.theme.GlassCard
import com.connect.chat.ui.theme.LocalZeroTraceTokens
import com.connect.chat.ui.theme.ZeroTraceRadius
import com.connect.chat.ui.theme.glassHeaderColor
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BlockedContactsScreen(
    onBackClick: () -> Unit
) {
    val context = LocalContext.current
    val tokens = LocalZeroTraceTokens.current
    val repository = ConnectApp.instance.repository
    val scope = rememberCoroutineScope()

    val blockedContacts by repository.getBlockedContactsFlow().collectAsStateWithLifecycle(initialValue = emptyList())
    val allContacts by repository.getContactsFlow().collectAsStateWithLifecycle(initialValue = emptyList())
    val blockableContacts = remember(allContacts) { allContacts.filter { it.isSaved && !it.isBlocked } }
    var showAddBlockDialog by remember { mutableStateOf(false) }

    if (showAddBlockDialog) {
        AlertDialog(
            onDismissRequest = { showAddBlockDialog = false },
            title = { Text("Block a Contact", fontWeight = FontWeight.Bold) },
            text = {
                if (blockableContacts.isEmpty()) {
                    Text("No unblocked saved contacts available.")
                } else {
                    LazyColumn(modifier = Modifier.height(260.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(blockableContacts, key = { it.id }) { contact ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        showAddBlockDialog = false
                                        scope.launch {
                                            repository.setContactBlocked(contact.id, true)
                                            Toast.makeText(context, "Blocked ${contact.name}", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                AvatarView(
                                    name = contact.name,
                                    seed = PublicIdentityUtils.opaqueAvatarSeed(contact.id, contact.avatarSeed),
                                    size = 36.dp,
                                    showOnlineBadge = false
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(contact.name, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                    val safeHandle = PublicIdentityUtils.formatContactSubtitle(
                                        phoneOrHandle = contact.phoneOrHandle,
                                        email = contact.email,
                                        phoneNumber = contact.phoneNumber,
                                        internalUid = contact.id
                                    )
                                    Text(safeHandle, fontSize = 11.5.sp, color = tokens.secondaryText)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAddBlockDialog = false }) { Text("Close") }
            }
        )
    }

    ConnectAmbientBackground {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                TopAppBar(
                    title = { Text("Blocked Contacts", fontWeight = FontWeight.Bold, color = tokens.primaryText) },
                    navigationIcon = {
                        IconButton(onClick = onBackClick) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = tokens.primaryText)
                        }
                    },
                    actions = {
                        IconButton(onClick = { showAddBlockDialog = true }) {
                            Icon(Icons.Default.PersonAddDisabled, contentDescription = "Block Contact", tint = tokens.primaryAccent)
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = glassHeaderColor(tokens.isDark))
                )
            }
        ) { paddingValues ->
            if (blockedContacts.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(paddingValues)
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Default.Block, contentDescription = null, tint = tokens.primaryAccent, modifier = Modifier.size(44.dp))
                        Spacer(modifier = Modifier.height(12.dp))
                        Text("No blocked contacts", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = tokens.primaryText)
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Blocked contacts cannot deliver incoming messages or ring incoming calls on your device.",
                            fontSize = 12.5.sp,
                            color = tokens.secondaryText
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Button(
                            onClick = { showAddBlockDialog = true },
                            shape = ZeroTraceRadius.buttonShape,
                            colors = ButtonDefaults.buttonColors(containerColor = tokens.primaryAccent, contentColor = tokens.onAccent)
                        ) {
                            Text("Block a Saved Contact", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(paddingValues)
                        .navigationBarsPadding(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(blockedContacts, key = { it.id }) { contact ->
                        GlassCard(shape = ZeroTraceRadius.cardShape) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                AvatarView(
                                    name = contact.name,
                                    seed = PublicIdentityUtils.opaqueAvatarSeed(contact.id, contact.avatarSeed),
                                    size = 44.dp,
                                    showOnlineBadge = false
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(contact.name, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = tokens.primaryText)
                                    val safeHandle = PublicIdentityUtils.formatContactSubtitle(
                                        phoneOrHandle = contact.phoneOrHandle,
                                        email = contact.email,
                                        phoneNumber = contact.phoneNumber,
                                        internalUid = contact.id
                                    )
                                    Text(safeHandle, fontSize = 12.sp, color = tokens.secondaryText)
                                }
                                OutlinedButton(
                                    onClick = {
                                        scope.launch {
                                            repository.setContactBlocked(contact.id, false)
                                            Toast.makeText(context, "Unblocked ${contact.name}", Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    shape = ZeroTraceRadius.buttonShape
                                ) {
                                    Text("Unblock", color = tokens.primaryAccent, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
