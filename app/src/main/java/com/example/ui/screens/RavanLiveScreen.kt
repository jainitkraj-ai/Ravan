package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.core.RavanStatus
import com.example.data.RavanSettingsState
import com.example.ui.components.FirebaseRequiredNoticeBanner
import com.example.ui.components.RavanStatusBadge
import com.example.ui.components.RavanTopBar
import com.example.ui.components.ravanVerticalScrollbar
import com.example.ui.theme.RavanBgDeep
import com.example.ui.theme.RavanBlue
import com.example.ui.theme.RavanBlueSoft
import com.example.ui.theme.RavanBorderGlow
import com.example.ui.theme.RavanBorderSubtle
import com.example.ui.theme.RavanCyan
import com.example.ui.theme.RavanRed
import com.example.ui.theme.RavanSurface
import com.example.ui.theme.RavanSurfaceElevated
import com.example.ui.theme.RavanTextMuted
import com.example.ui.theme.RavanTextPrimary
import com.example.ui.theme.RavanTextSecondary
import com.example.ui.viewmodel.LiveVoiceState
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun RavanLiveScreen(
    settings: RavanSettingsState,
    status: RavanStatus,
    voiceState: LiveVoiceState,
    isListening: Boolean,
    isSpeaking: Boolean,
    rmsLevel: Float,
    partialTranscript: String,
    showMenuButton: Boolean,
    onMenuClick: () -> Unit,
    onSearchClick: () -> Unit,
    onStartListening: () -> Unit,
    onSubmitVoiceText: (String) -> Unit,
    onStopAll: () -> Unit,
    onSpeak: (String) -> Unit,
    onOpenFloatingPanel: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var hasMicPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        )
    }
    var typedTurn by remember { mutableStateOf("") }

    val micLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasMicPermission = granted
        if (granted) onStartListening()
    }

    val transition = rememberInfiniteTransition(label = "live_orb")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (Math.PI * 2).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (isListening || isSpeaking) 1800 else 5000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "orb_phase"
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(RavanBgDeep)
    ) {
        RavanTopBar(
            title = "RAVAN Live",
            showMenu = showMenuButton,
            onMenuClick = onMenuClick,
            onSearchClick = onSearchClick,
            status = status
        )

        val liveScroll = rememberScrollState()
        Column(
            modifier = Modifier
                .weight(1f)
                .navigationBarsPadding()
                .imePadding()
                .ravanVerticalScrollbar(liveScroll)
                .verticalScroll(liveScroll)
                .padding(horizontal = 18.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            RavanStatusBadge(status = status)

            // Live RMS-reactive orbital waveform
            Box(
                modifier = Modifier
                    .size(228.dp)
                    .clickable {
                        if (isListening || isSpeaking) onStopAll()
                        else if (hasMicPermission) onStartListening()
                        else micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    }
                    .testTag("live_orb_button"),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    val baseR = size.minDimension * 0.34f
                    val liveBoost = if (isListening) (rmsLevel * 0.22f) else 0f
                    val pulse = if (isListening || isSpeaking) 1f + liveBoost + sin(phase * 3f) * 0.05f else 1f + sin(phase) * 0.03f

                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                RavanCyan.copy(alpha = 0.24f + liveBoost),
                                RavanBlue.copy(alpha = 0.08f),
                                Color.Transparent
                            ),
                            center = Offset(cx, cy),
                            radius = size.minDimension * 0.49f
                        )
                    )

                    val sweep = if (isListening) (voiceState.silenceSecondsRemaining / 8f) * 360f else 360f
                    drawArc(
                        color = if (isListening) RavanCyan else RavanBorderGlow.copy(alpha = 0.55f),
                        startAngle = -90f,
                        sweepAngle = sweep,
                        useCenter = false,
                        style = Stroke(width = if (isListening) 6f else 2.5f)
                    )

                    val nodes = 28
                    for (i in 0 until nodes) {
                        val a = phase + (i * (2 * Math.PI / nodes)).toFloat()
                        val amp = if (isListening) (8f + rmsLevel * 22f) else if (isSpeaking) 14f else 4f
                        val wobble = sin(a * 4f + phase * 2f) * amp
                        val r = baseR * pulse + wobble
                        val pt = Offset(cx + cos(a) * r, cy + sin(a) * r)
                        drawCircle(
                            color = if (i % 2 == 0) RavanCyan.copy(alpha = 0.85f) else RavanBlueSoft.copy(alpha = 0.55f),
                            radius = if (isListening || isSpeaking) 4.5f + rmsLevel * 2.5f else 3f,
                            center = pt
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .size(88.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(
                                if (isListening) listOf(RavanCyan, RavanBlue)
                                else listOf(RavanSurfaceElevated, RavanSurface)
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isListening || isSpeaking) Icons.Rounded.Stop else Icons.Rounded.Mic,
                        contentDescription = if (isListening) "Stop listening" else "Start listening",
                        tint = if (isListening) Color.White else RavanCyan,
                        modifier = Modifier.size(38.dp)
                    )
                }
            }

            Text(
                text = if (isListening) "Listening on-device… auto-stop in ${voiceState.silenceSecondsRemaining}s"
                else voiceState.statusNote,
                style = MaterialTheme.typography.titleMedium,
                color = RavanTextPrimary,
                textAlign = TextAlign.Center
            )

            Text(
                text = "Say \"${settings.wakePhrase}\" to wake • \"stop\" anytime",
                style = MaterialTheme.typography.bodySmall,
                color = RavanTextSecondary,
                textAlign = TextAlign.Center
            )

            if (partialTranscript.isNotBlank() || voiceState.lastSpokenInput.isNotBlank()) {
                Surface(
                    color = RavanSurfaceElevated,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text("You said:", style = MaterialTheme.typography.labelSmall, color = RavanCyan)
                        Text(
                            text = if (isListening && partialTranscript.isNotBlank()) partialTranscript else voiceState.lastSpokenInput,
                            style = MaterialTheme.typography.bodyMedium,
                            color = RavanTextPrimary
                        )
                    }
                }
            }

            if (voiceState.lastReply != null) {
                Surface(
                    color = RavanSurface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, RavanBorderSubtle),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("RAVAN Reply", style = MaterialTheme.typography.titleMedium, color = RavanCyan)
                            OutlinedButton(onClick = { onSpeak(voiceState.lastReply.text) }) {
                                Icon(Icons.Rounded.VolumeUp, null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.size(4.dp))
                                Text("Replay")
                            }
                        }
                        Text(
                            text = voiceState.lastReply.text,
                            style = MaterialTheme.typography.bodyMedium,
                            color = RavanTextPrimary
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = typedTurn,
                    onValueChange = { typedTurn = it },
                    placeholder = { Text("Type a spoken turn (Hindi/English)…", color = RavanTextMuted) },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = RavanBlue,
                        unfocusedBorderColor = RavanBorderSubtle,
                        focusedTextColor = RavanTextPrimary,
                        unfocusedTextColor = RavanTextPrimary,
                        focusedContainerColor = RavanSurface,
                        unfocusedContainerColor = RavanSurface
                    ),
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = {
                        if (typedTurn.isNotBlank()) {
                            onSubmitVoiceText(typedTurn)
                            typedTurn = ""
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RavanBlue),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text("Send", color = Color.White)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onOpenFloatingPanel,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f).testTag("open_floating_panel_button")
                ) {
                    Icon(Icons.Rounded.Layers, null, modifier = Modifier.size(16.dp), tint = RavanCyan)
                    Spacer(modifier = Modifier.size(6.dp))
                    Text("Assistant Panel", color = RavanCyan)
                }
                Button(
                    onClick = onStopAll,
                    colors = ButtonDefaults.buttonColors(containerColor = RavanRed.copy(alpha = 0.85f)),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f).testTag("live_stop_button")
                ) {
                    Icon(Icons.Rounded.Stop, null, modifier = Modifier.size(16.dp), tint = Color.White)
                    Spacer(modifier = Modifier.size(6.dp))
                    Text("Stop (Ruk Jao)", color = Color.White)
                }
            }
            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}
