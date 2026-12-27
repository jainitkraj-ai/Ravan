package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.theme.RavanBlueSoft
import com.example.ui.theme.RavanCyan
import com.example.ui.theme.RavanGreen
import com.example.ui.theme.RavanRed
import com.example.ui.theme.RavanSurfaceElevated
import com.example.ui.theme.RavanTextMuted
import com.example.ui.theme.RavanTextPrimary

/**
 * Inline live voice visualizer shown directly inside Chat and Home whenever the
 * microphone is listening or RAVAN is speaking, so users see real-time audio
 * levels and live partial transcript without leaving the screen.
 */
@Composable
fun LiveMicBanner(
    isListening: Boolean,
    isSpeaking: Boolean,
    rmsLevel: Float,
    partialTranscript: String,
    autoSendActive: Boolean = false,
    errorText: String? = null,
    onStop: () -> Unit,
    modifier: Modifier = Modifier
) {
    val visible = isListening || isSpeaking || !errorText.isNullOrBlank()
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn() + expandVertically(expandFrom = Alignment.Bottom),
        exit = fadeOut() + shrinkVertically(shrinkTowards = Alignment.Bottom),
        modifier = modifier
    ) {
        val accent = when {
            !errorText.isNullOrBlank() -> RavanRed
            isListening -> RavanCyan
            else -> RavanGreen
        }
        Surface(
            color = RavanSurfaceElevated,
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.dp, accent.copy(alpha = 0.6f)),
            shadowElevation = 8.dp,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("live_mic_banner")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Live pulsing bars driven by real mic RMS
                if (errorText.isNullOrBlank()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                        modifier = Modifier.height(26.dp)
                    ) {
                        val level = rmsLevel.coerceIn(0.12f, 1f)
                        val weights = listOf(0.45f, 0.85f, 1.0f, 0.72f, 0.5f)
                        weights.forEach { w ->
                            val barH = if (isListening) {
                                (8f + 18f * level * w).dp
                            } else {
                                (8f + 10f * w).dp
                            }
                            Box(
                                modifier = Modifier
                                    .width(4.dp)
                                    .height(barH)
                                    .clip(CircleShape)
                                    .background(accent)
                            )
                        }
                    }
                }

                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(accent)
                        )
                        Text(
                            text = when {
                                !errorText.isNullOrBlank() -> "Microphone notice"
                                isListening && autoSendActive -> "RAVAN Live • Listening (auto-send)"
                                isListening -> "Listening live…"
                                else -> "RAVAN speaking…"
                            },
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = accent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = when {
                            !errorText.isNullOrBlank() -> errorText
                            partialTranscript.isNotBlank() -> "“$partialTranscript”"
                            isListening -> "Speak now — your words will appear here live."
                            else -> "Tap stop anytime to interrupt."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (partialTranscript.isNotBlank()) RavanTextPrimary else RavanTextMuted,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("live_mic_transcript")
                    )
                }

                IconButton(
                    onClick = onStop,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(RavanRed.copy(alpha = 0.18f))
                        .testTag("live_mic_stop_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Stop,
                        contentDescription = "Stop microphone",
                        tint = if (errorText.isNullOrBlank()) RavanRed else RavanBlueSoft
                    )
                }
            }
        }
    }
}
