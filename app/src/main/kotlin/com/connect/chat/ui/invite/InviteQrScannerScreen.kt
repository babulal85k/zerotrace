package com.connect.chat.ui.invite

import android.Manifest
import android.net.Uri
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.connect.chat.data.invite.InviteTokenUtils
import com.connect.chat.ui.common.PermissionUtils
import com.connect.chat.ui.theme.ConnectAmbientBackground
import com.connect.chat.ui.theme.GlassCard
import com.connect.chat.ui.theme.LocalZeroTraceTokens
import com.connect.chat.ui.theme.ZeroTraceRadius
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import java.util.concurrent.atomic.AtomicBoolean

@Composable
fun InviteQrScannerScreen(
    onBackClick: () -> Unit,
    onInviteScanned: (String) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val tokens = LocalZeroTraceTokens.current

    var hasCameraPerm by remember { mutableStateOf(PermissionUtils.hasCameraPermission(context)) }
    var permissionDenied by remember { mutableStateOf(false) }
    var showManualDialog by remember { mutableStateOf(false) }
    val scanConsumed = remember { AtomicBoolean(false) }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPerm = granted || PermissionUtils.hasCameraPermission(context)
        permissionDenied = !hasCameraPerm
    }

    val barcodeScanner = remember {
        val options = BarcodeScannerOptions.Builder()
            .setBarcodeFormats(Barcode.FORMAT_QR_CODE)
            .build()
        BarcodeScanning.getClient(options)
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { barcodeScanner.close() }
        }
    }

    val galleryPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                val img = InputImage.fromFilePath(context, uri)
                barcodeScanner.process(img)
                    .addOnSuccessListener { barcodes ->
                        val payload = barcodes
                            .mapNotNull { it.rawValue }
                            .firstOrNull { InviteTokenUtils.parseInviteInput(it) != null }
                        if (payload != null && scanConsumed.compareAndSet(false, true)) {
                            onInviteScanned(payload)
                        } else {
                            Toast.makeText(context, "No valid ZeroTrace QR invite found in image.", Toast.LENGTH_LONG).show()
                        }
                    }
                    .addOnFailureListener {
                        Toast.makeText(context, "Could not scan QR image.", Toast.LENGTH_SHORT).show()
                    }
            }.onFailure {
                Toast.makeText(context, "Unable to open selected image.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPerm) {
            cameraLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    if (showManualDialog) {
        ReferralCodeEntryDialog(
            title = "Enter Invite Link or Code",
            subtitle = "Paste a ZeroTrace invitation link or referral code (ZT-XXXX-XXXX) to verify and connect.",
            onDismiss = { showManualDialog = false },
            onSubmit = { value ->
                showManualDialog = false
                if (scanConsumed.compareAndSet(false, true)) {
                    onInviteScanned(value)
                }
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
                        .background(
                            Brush.verticalGradient(
                                listOf(tokens.secondaryBg.copy(alpha = 0.96f), tokens.mainBg.copy(alpha = 0.88f))
                            )
                        )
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
                                .clickable(onClick = onBackClick)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = tokens.primaryText, modifier = Modifier.size(20.dp))
                            }
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Scan QR Invitation", fontSize = 19.sp, fontWeight = FontWeight.ExtraBold, color = tokens.primaryText)
                            Text("POINT CAMERA OR PICK QR IMAGE", fontSize = 9.5.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.9.sp, color = tokens.secondaryText)
                        }
                    }
                    HorizontalDivider(color = tokens.divider.copy(alpha = 0.28f), thickness = 0.6.dp)
                }
            }
        ) { paddingValues ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
                    .navigationBarsPadding()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(24.dp))
                        .background(tokens.secondaryBg)
                        .border(1.2.dp, tokens.primaryAccent.copy(alpha = 0.45f), RoundedCornerShape(24.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    if (hasCameraPerm) {
                        val cameraController = remember(context) {
                            LifecycleCameraController(context).apply {
                                cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA
                                setEnabledUseCases(CameraController.IMAGE_ANALYSIS)
                            }
                        }

                        DisposableEffect(lifecycleOwner, cameraController) {
                            val executor = ContextCompat.getMainExecutor(context)
                            cameraController.setImageAnalysisAnalyzer(executor) { imageProxy ->
                                @OptIn(ExperimentalGetImage::class)
                                val mediaImage = imageProxy.image
                                if (mediaImage == null) {
                                    imageProxy.close()
                                } else {
                                    val inputImage = InputImage.fromMediaImage(
                                        mediaImage,
                                        imageProxy.imageInfo.rotationDegrees
                                    )
                                    barcodeScanner.process(inputImage)
                                        .addOnSuccessListener { codes ->
                                            val validPayload = codes
                                                .mapNotNull { it.rawValue }
                                                .firstOrNull { InviteTokenUtils.parseInviteInput(it) != null }
                                            if (validPayload != null && scanConsumed.compareAndSet(false, true)) {
                                                onInviteScanned(validPayload)
                                            }
                                        }
                                        .addOnCompleteListener {
                                            imageProxy.close()
                                        }
                                }
                            }
                            cameraController.bindToLifecycle(lifecycleOwner)
                            onDispose {
                                cameraController.unbind()
                            }
                        }

                        AndroidView(
                            factory = { ctx ->
                                PreviewView(ctx).apply {
                                    layoutParams = ViewGroup.LayoutParams(
                                        ViewGroup.LayoutParams.MATCH_PARENT,
                                        ViewGroup.LayoutParams.MATCH_PARENT
                                    )
                                    controller = cameraController
                                }
                            },
                            modifier = Modifier.fillMaxSize()
                        )

                        // Electric Blue Scanner Reticle
                        Box(
                            modifier = Modifier
                                .size(230.dp)
                                .border(2.5.dp, tokens.primaryAccent, RoundedCornerShape(24.dp))
                        )
                    } else {
                        GlassCard(shape = ZeroTraceRadius.cardShape, modifier = Modifier.padding(20.dp)) {
                            Column(
                                modifier = Modifier.padding(20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(Icons.Default.QrCodeScanner, contentDescription = null, tint = tokens.primaryAccent, modifier = Modifier.size(44.dp))
                                Text("Camera Permission Needed", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = tokens.primaryText)
                                Text(
                                    text = if (permissionDenied) {
                                        "Allow Camera access in Settings to scan QR codes, or pick a saved QR image from your gallery."
                                    } else {
                                        "ZeroTrace only activates your camera while scanning an invitation QR code."
                                    },
                                    fontSize = 12.5.sp,
                                    color = tokens.secondaryText,
                                    textAlign = TextAlign.Center
                                )
                                Button(
                                    onClick = {
                                        if (permissionDenied) PermissionUtils.openAppSettings(context)
                                        else cameraLauncher.launch(Manifest.permission.CAMERA)
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = tokens.primaryAccent, contentColor = tokens.onAccent)
                                ) {
                                    Text(if (permissionDenied) "Open Settings" else "Grant Camera", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            galleryPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        shape = ZeroTraceRadius.buttonShape,
                        border = BorderStroke(1.dp, tokens.primaryAccent.copy(alpha = 0.45f)),
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Icon(Icons.Default.Image, contentDescription = null, tint = tokens.primaryAccent, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Pick QR Image", color = tokens.primaryAccent, fontWeight = FontWeight.Bold)
                    }

                    Button(
                        onClick = { showManualDialog = true },
                        shape = ZeroTraceRadius.buttonShape,
                        colors = ButtonDefaults.buttonColors(containerColor = tokens.primaryAccent, contentColor = tokens.onAccent),
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Enter Code", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
