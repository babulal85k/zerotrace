package com.connect.chat.ui.business

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.connect.chat.ConnectApp
import com.connect.chat.monetization.ZeroTraceSponsoredAdCard
import com.connect.chat.monetization.model.AdSurface
import com.connect.chat.monetization.model.PublicBusinessListing
import com.connect.chat.ui.components.ZeroTraceStatusChip
import com.connect.chat.ui.theme.ConnectAmbientBackground
import com.connect.chat.ui.theme.GlassCard
import com.connect.chat.ui.theme.LocalZeroTraceTokens
import com.connect.chat.ui.theme.ZeroTraceRadius
import kotlinx.coroutines.delay

@Composable
fun BusinessDiscoveryScreen(
    onBackClick: () -> Unit
) {
    val app = ConnectApp.instance
    val tokens = LocalZeroTraceTokens.current

    var query by remember { mutableStateOf("") }
    var businesses by remember { mutableStateOf<List<PublicBusinessListing>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }

    LaunchedEffect(query) {
        delay(250L)
        isLoading = true
        app.entitlementService.listPublicBusinesses(query.trim())
            .onSuccess { list -> businesses = list }
        isLoading = false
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
                        Text("Business Directory", color = tokens.primaryText, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold)
                        Text("Verified public ZeroTrace Business accounts", color = tokens.secondaryText, fontSize = 11.5.sp)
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
                item(key = "search_bar") {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = { Text("Search verified businesses or categories...") },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = tokens.primaryAccent) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (isLoading) {
                    item(key = "loading") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            horizontalArrangement = Arrangement.Center
                        ) {
                            CircularProgressIndicator(color = tokens.primaryAccent)
                        }
                    }
                } else if (businesses.isEmpty()) {
                    item(key = "empty") {
                        GlassCard(shape = ZeroTraceRadius.cardShape) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text("No Public Businesses Found", color = tokens.primaryText, fontWeight = FontWeight.Bold)
                                Text(
                                    "Public ZeroTrace Business profiles appear here once created and published.",
                                    color = tokens.secondaryText,
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }
                } else {
                    items(businesses, key = { it.businessId }) { biz ->
                        GlassCard(shape = ZeroTraceRadius.cardShape) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.Business, contentDescription = null, tint = tokens.secondaryAccent, modifier = Modifier.size(28.dp))
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(biz.name, color = tokens.primaryText, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                                        if (biz.verified) {
                                            Icon(Icons.Default.Verified, contentDescription = "Verified", tint = tokens.primaryAccent, modifier = Modifier.size(16.dp))
                                        }
                                    }
                                    Text(biz.category, color = tokens.secondaryAccent, fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
                                    if (biz.description.isNotBlank()) {
                                        Text(biz.description, color = tokens.secondaryText, fontSize = 12.sp)
                                    }
                                }
                                if (biz.autoReplyEnabled) {
                                    ZeroTraceStatusChip(text = "AUTO-REPLY", accent = tokens.success)
                                }
                            }
                        }
                    }
                }

                // Permitted AdMob placement: Public Business Discovery (only when Free + Super Admin enabled + UMP consented)
                item(key = "sponsored_business_discovery_ad") {
                    ZeroTraceSponsoredAdCard(
                        surface = AdSurface.BUSINESS_DISCOVERY,
                        entitlementService = app.entitlementService,
                        adManager = app.adManager,
                        cardColor = tokens.surface,
                        borderColor = tokens.divider,
                        primaryTextColor = tokens.primaryText,
                        secondaryTextColor = tokens.secondaryText,
                        accentColor = tokens.primaryAccent
                    )
                }
            }
        }
    }
}
