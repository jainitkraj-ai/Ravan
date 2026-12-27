package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.FlashOff
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.core.RavanStatus
import com.example.ui.components.FirebaseRequiredNoticeBanner
import com.example.ui.components.RavanTopBar
import com.example.ui.components.ravanVerticalScrollbar
import com.example.ui.theme.RavanAmber
import com.example.ui.theme.RavanAmberBg
import com.example.ui.theme.RavanBgDeep
import com.example.ui.theme.RavanBlue
import com.example.ui.theme.RavanBorderGlow
import com.example.ui.theme.RavanBorderSubtle
import com.example.ui.theme.RavanCyan
import com.example.ui.theme.RavanSurface
import com.example.ui.theme.RavanSurfaceElevated
import com.example.ui.theme.RavanTextMuted
import com.example.ui.theme.RavanTextPrimary
import com.example.ui.theme.RavanTextSecondary
import com.example.ui.viewmodel.CameraCoachSession

@Composable
fun RealWorldScreen(
    status: RavanStatus,
    session: CameraCoachSession,
    showMenuButton: Boolean,
    onMenuClick: () -> Unit,
    onSearchClick: () -> Unit,
    onSetMode: (String) -> Unit,
    onInspect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }
    var question by remember { mutableStateOf("") }
    var useFrontCamera by remember { mutableStateOf(false) }
    var torchOn by remember { mutableStateOf(false) }
    var boundCamera by remember { mutableStateOf<Camera?>(null) }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
    }

    val scanTransition = rememberInfiniteTransition(label = "ar_scan")
    val scanProgress by scanTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(2200, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "scan_line"
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(RavanBgDeep)
    ) {
        RavanTopBar(
            title = "Real World",
            showMenu = showMenuButton,
            onMenuClick = onMenuClick,
            onSearchClick = onSearchClick,
            status = status
        )

        val realWorldScroll = rememberScrollState()
        Column(
            modifier = Modifier
                .weight(1f)
                .navigationBarsPadding()
                .imePadding()
                .ravanVerticalScrollbar(realWorldScroll)
                .verticalScroll(realWorldScroll)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Mode switch: Inspect vs Live Coach
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = session.mode == "Inspect",
                    onClick = { onSetMode("Inspect") },
                    label = { Text("Inspect Object") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = RavanBlue.copy(alpha = 0.28f),
                        selectedLabelColor = RavanCyan
                    )
                )
                FilterChip(
                    selected = session.mode == "Live Coach",
                    onClick = { onSetMode("Live Coach") },
                    label = { Text("Live Coach") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = RavanBlue.copy(alpha = 0.28f),
                        selectedLabelColor = RavanCyan
                    )
                )
            }

            // CameraX Live Preview Card with Animated AR Corner Brackets, Torch & Camera Switch
            Surface(
                color = RavanSurfaceElevated,
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, RavanBorderGlow.copy(alpha = 0.55f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(275.dp)
            ) {
                if (hasCameraPermission) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        CameraPreviewBox(
                            useFrontCamera = useFrontCamera,
                            onCameraBound = { cam ->
                                boundCamera = cam
                                if (torchOn && cam.cameraInfo.hasFlashUnit() && !useFrontCamera) {
                                    cam.cameraControl.enableTorch(true)
                                }
                            },
                            modifier = Modifier.fillMaxSize()
                        )

                        // Animated AR Corner-Bracket Reticle + Scan Line
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val boxSize = size.minDimension * 0.58f
                            val left = (size.width - boxSize) / 2f
                            val top = (size.height - boxSize) / 2f
                            val right = left + boxSize
                            val bottom = top + boxSize
                            val corner = 26f
                            val stroke = 4f
                            val c = RavanCyan.copy(alpha = 0.9f)

                            // Top-left
                            drawLine(c, Offset(left, top), Offset(left + corner, top), stroke, StrokeCap.Round)
                            drawLine(c, Offset(left, top), Offset(left, top + corner), stroke, StrokeCap.Round)
                            // Top-right
                            drawLine(c, Offset(right, top), Offset(right - corner, top), stroke, StrokeCap.Round)
                            drawLine(c, Offset(right, top), Offset(right, top + corner), stroke, StrokeCap.Round)
                            // Bottom-left
                            drawLine(c, Offset(left, bottom), Offset(left + corner, bottom), stroke, StrokeCap.Round)
                            drawLine(c, Offset(left, bottom), Offset(left, bottom - corner), stroke, StrokeCap.Round)
                            // Bottom-right
                            drawLine(c, Offset(right, bottom), Offset(right - corner, bottom), stroke, StrokeCap.Round)
                            drawLine(c, Offset(right, bottom), Offset(right, bottom - corner), stroke, StrokeCap.Round)

                            // Smooth vertical scan line inside reticle
                            val scanY = top + (bottom - top) * scanProgress
                            drawLine(
                                color = RavanCyan.copy(alpha = 0.55f),
                                start = Offset(left + 6f, scanY),
                                end = Offset(right - 6f, scanY),
                                strokeWidth = 2.5f
                            )
                        }

                        // Status Pill
                        Surface(
                            color = Color.Black.copy(alpha = 0.62f),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(10.dp)
                        ) {
                            Text(
                                text = "${session.mode} • Nothing saved or recorded",
                                style = MaterialTheme.typography.labelSmall,
                                color = RavanCyan,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }

                        // Torch & Camera Switch Controls
                        Row(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(8.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (!useFrontCamera) {
                                IconButton(
                                    onClick = {
                                        val next = !torchOn
                                        torchOn = next
                                        runCatching {
                                            if (boundCamera?.cameraInfo?.hasFlashUnit() == true) {
                                                boundCamera?.cameraControl?.enableTorch(next)
                                            }
                                        }
                                    },
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.55f))
                                        .testTag("camera_torch_button")
                                ) {
                                    Icon(
                                        imageVector = if (torchOn) Icons.Rounded.FlashOn else Icons.Rounded.FlashOff,
                                        contentDescription = if (torchOn) "Turn off flashlight" else "Turn on flashlight",
                                        tint = if (torchOn) RavanAmber else Color.White,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            IconButton(
                                onClick = {
                                    torchOn = false
                                    useFrontCamera = !useFrontCamera
                                },
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.55f))
                                    .testTag("camera_switch_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Cameraswitch,
                                    contentDescription = "Switch camera",
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(Icons.Rounded.CameraAlt, null, tint = RavanCyan, modifier = Modifier.size(40.dp))
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Camera access needed",
                            style = MaterialTheme.typography.titleMedium,
                            color = RavanTextPrimary
                        )
                        Text(
                            text = "No photos or video are saved.",
                            style = MaterialTheme.typography.bodySmall,
                            color = RavanTextSecondary
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Button(
                            onClick = { cameraLauncher.launch(Manifest.permission.CAMERA) },
                            colors = ButtonDefaults.buttonColors(containerColor = RavanBlue)
                        ) {
                            Text("Enable Camera", color = Color.White)
                        }
                    }
                }
            }

            // Quick Coach Chips
            val quickPrompts = remember {
                listOf("Check alignment", "Safety checklist", "Which side goes in?", "Step-by-step fix")
            }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(quickPrompts) { chip ->
                    Surface(
                        color = RavanSurface,
                        shape = RoundedCornerShape(50.dp),
                        border = BorderStroke(1.dp, RavanBorderSubtle),
                        onClick = {
                            question = chip
                            onInspect(chip)
                        }
                    ) {
                        Text(
                            text = chip,
                            style = MaterialTheme.typography.labelMedium,
                            color = RavanCyan,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                        )
                    }
                }
            }

            // Safety Warning Banner (Requirement 8)
            Surface(
                color = RavanAmberBg,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, RavanAmber.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Warning, null, tint = RavanAmber, modifier = Modifier.size(18.dp))
                    Text(
                        text = "Note: Double-check electrical or mechanical work before taking action.",
                        style = MaterialTheme.typography.bodySmall,
                        color = RavanAmber
                    )
                }
            }

            OutlinedTextField(
                value = question,
                onValueChange = { question = it },
                placeholder = { Text("e.g. \"How do I fit this part?\" or \"Which side goes inside?\"", color = RavanTextMuted) },
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = RavanBlue,
                    unfocusedBorderColor = RavanBorderSubtle,
                    focusedTextColor = RavanTextPrimary,
                    unfocusedTextColor = RavanTextPrimary
                ),
                modifier = Modifier.fillMaxWidth()
            )

            Button(
                onClick = { onInspect(question.ifBlank { "Identify visible parts and guide next step." }) },
                colors = ButtonDefaults.buttonColors(containerColor = RavanBlue),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) {
                if (session.isLoading) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                } else {
                    Text(
                        if (session.mode == "Live Coach") "Coach Next Step" else "Inspect Scene",
                        color = Color.White
                    )
                }
            }

            if (session.reply != null) {
                Surface(
                    color = RavanSurface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, RavanBorderSubtle),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(session.reply.sourceRef ?: session.mode, style = MaterialTheme.typography.labelLarge, color = RavanCyan)
                        Text(session.reply.text, style = MaterialTheme.typography.bodyMedium, color = RavanTextPrimary)
                    }
                }
            }
            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@Composable
private fun CameraPreviewBox(
    useFrontCamera: Boolean,
    onCameraBound: (Camera) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val previewView = remember { PreviewView(context) }

    DisposableEffect(lifecycleOwner, useFrontCamera) {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
        val executor = ContextCompat.getMainExecutor(context)
        cameraProviderFuture.addListener({
            try {
                val cameraProvider = cameraProviderFuture.get()
                val preview = Preview.Builder().build().also {
                    it.surfaceProvider = previewView.surfaceProvider
                }
                val selector = if (useFrontCamera) {
                    CameraSelector.DEFAULT_FRONT_CAMERA
                } else {
                    CameraSelector.DEFAULT_BACK_CAMERA
                }
                cameraProvider.unbindAll()
                val cam = cameraProvider.bindToLifecycle(lifecycleOwner, selector, preview)
                onCameraBound(cam)
            } catch (_: Exception) {
                // Gracefully ignore camera bind failure on headless emulators without virtual camera
            }
        }, executor)

        onDispose {
            try {
                cameraProviderFuture.get().unbindAll()
            } catch (_: Exception) {
            }
        }
    }

    AndroidView(
        factory = { previewView },
        modifier = modifier.clip(RoundedCornerShape(20.dp))
    )
}
