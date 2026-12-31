package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.DeviceResourceSnapshot
import com.example.core.GgufFitEvaluator
import com.example.core.GgufRamFit
import com.example.core.RavanStatus
import com.example.data.RavanSettingsState
import com.example.ui.components.FirebaseRequiredNoticeBanner
import com.example.ui.components.RavanMiniCrystal3D
import com.example.ui.components.RavanTopBar
import com.example.ui.components.ravanGlassBorderBrush
import com.example.ui.components.ravanVerticalScrollbar
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.RavanAmber
import com.example.ui.theme.RavanBgDeep
import com.example.ui.theme.RavanBlue
import com.example.ui.theme.RavanBorderGlow
import com.example.ui.theme.RavanBorderSubtle
import com.example.ui.theme.RavanCyan
import com.example.ui.theme.RavanGreen
import com.example.ui.theme.RavanGreenBg
import com.example.ui.theme.RavanRed
import com.example.ui.theme.RavanSurface
import com.example.ui.theme.RavanSurfaceElevated
import com.example.ui.theme.RavanTextMuted
import com.example.ui.theme.RavanTextPrimary
import com.example.ui.theme.RavanTextSecondary
import java.util.Locale

@Composable
fun LocalModelsScreen(
    status: RavanStatus,
    settings: RavanSettingsState,
    telemetry: DeviceResourceSnapshot,
    isImportingGguf: Boolean = false,
    nativeRuntimeAvailable: Boolean = false,
    isModelLoaded: Boolean = false,
    isLoadingModel: Boolean = false,
    runtimeName: String = "",
    showMenuButton: Boolean,
    onMenuClick: () -> Unit,
    onSearchClick: () -> Unit,
    onRefreshTelemetry: () -> Unit,
    onImportGgufModel: (Uri) -> Unit = {},
    onRemoveGgufModel: () -> Unit = {},
    onLoadModel: () -> Unit = {},
    onUnloadModel: () -> Unit = {},
    onBeforeSystemPicker: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val ggufPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onImportGgufModel(uri)
    }

    val hasModel = settings.ggufModelUri.isNotBlank() && settings.ggufModelSizeBytes > 0L
    val ramFit = remember(settings.ggufModelSizeBytes, telemetry.availableRamMb, telemetry.totalRamMb) {
        if (hasModel) GgufFitEvaluator.evaluate(settings.ggufModelSizeBytes, telemetry) else null
    }
    val modelSizeLabel = remember(settings.ggufModelSizeBytes) {
        if (settings.ggufModelSizeBytes >= 1024L * 1024L * 1024L) {
            String.format(Locale.getDefault(), "%.2f GB", settings.ggufModelSizeBytes / (1024.0 * 1024.0 * 1024.0))
        } else {
            String.format(Locale.getDefault(), "%.0f MB", settings.ggufModelSizeBytes / (1024.0 * 1024.0))
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(RavanBgDeep)
    ) {
        RavanTopBar(
            title = "Local Models",
            showMenu = showMenuButton,
            onMenuClick = onMenuClick,
            onSearchClick = onSearchClick,
            status = status
        )

        val modelsScroll = rememberScrollState()
        Column(
            modifier = Modifier
                .weight(1f)
                .navigationBarsPadding()
                .ravanVerticalScrollbar(modelsScroll)
                .verticalScroll(modelsScroll)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            FirebaseRequiredNoticeBanner(
                text = "On-Device Mode Active — Processing, RAG recall, memory, voice, and screen tools stay private on your device."
            )

            // 3D Isolation Architecture Banner: Model Weights <-> ARJUN Link <-> Encrypted Vault
            Surface(
                color = Color.Transparent,
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, ravanGlassBorderBrush(RavanCyan, alpha = 0.55f)),
                shadowElevation = 6.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(Color(0xFF06152C), RavanSurface, Color(0xFF072326))
                            )
                        )
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    RavanMiniCrystal3D(
                        accent = RavanCyan,
                        secondary = RavanBlue,
                        active = isModelLoaded || isLoadingModel,
                        modifier = Modifier.size(54.dp)
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(
                            text = "Weights & Vault Isolated",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = RavanCyan
                        )
                        Text(
                            text = "llama.cpp v1.2.0 never accesses ARJUN keys or DB files. Only query-matched snippets pass as untrusted context.",
                            style = MaterialTheme.typography.bodySmall,
                            color = RavanTextSecondary
                        )
                    }
                    Surface(
                        color = RavanGreenBg,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(0.8.dp, RavanGreen.copy(alpha = 0.5f))
                    ) {
                        Text(
                            text = "SAFE",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = MonoFontFamily,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = RavanGreen,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            // GGUF Model Vault Card (zero-duplicate SAF link + real binary GGUF header parser)
            Surface(
                color = RavanSurface,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, if (hasModel) RavanCyan.copy(alpha = 0.55f) else RavanBorderGlow.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.Memory, contentDescription = null, tint = RavanCyan)
                            Text(
                                text = "Local .gguf Model Vault",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = RavanTextPrimary
                            )
                        }
                        Text(
                            text = when {
                                hasModel && nativeRuntimeAvailable && isModelLoaded -> "LOADED"
                                hasModel && nativeRuntimeAvailable -> "NOT LOADED"
                                hasModel -> "LINKED • NO ENGINE"
                                else -> "EMPTY"
                            },
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                            color = when {
                                hasModel && nativeRuntimeAvailable && isModelLoaded -> RavanGreen
                                hasModel && nativeRuntimeAvailable -> RavanAmber
                                hasModel -> RavanAmber
                                else -> RavanTextMuted
                            }
                        )
                    }

                    if (!hasModel) {
                        Text(
                            text = "Link your 1–2 GB .gguf model directly from device storage without copying or doubling disk space. RAVAN reads the binary GGUF header and checks your phone's RAM fit automatically.",
                            style = MaterialTheme.typography.bodySmall,
                            color = RavanTextSecondary
                        )
                        Button(
                            onClick = {
                                onBeforeSystemPicker()
                                ggufPicker.launch(arrayOf("*/*"))
                            },
                            enabled = !isImportingGguf,
                            colors = ButtonDefaults.buttonColors(containerColor = RavanBlue),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("import_gguf_button")
                        ) {
                            if (isImportingGguf) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    color = Color.White,
                                    strokeWidth = 2.dp
                                )
                                Spacer(modifier = Modifier.size(8.dp))
                                Text("Reading GGUF Header…", color = Color.White)
                            } else {
                                Icon(Icons.Rounded.UploadFile, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.size(8.dp))
                                Text("Link .gguf Model", color = Color.White)
                            }
                        }
                    } else {
                        Surface(
                            color = RavanSurfaceElevated,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, RavanBorderSubtle),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Text(
                                    text = settings.ggufModelName.ifBlank { settings.ggufModelFileName },
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = RavanCyan
                                )
                                Text(
                                    text = "$modelSizeLabel • ${settings.ggufModelQuant} • arch: ${settings.ggufModelArch}",
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                                    color = RavanTextPrimary
                                )
                                Text(
                                    text = "GGUF v${settings.ggufModelVersion} • ${settings.ggufModelTensorCount} tensors" +
                                        if (settings.ggufModelContextLen > 0) " • ctx ${settings.ggufModelContextLen}" else "",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                    color = RavanTextSecondary
                                )
                            }
                        }

                        ramFit?.let { fit ->
                            val fitColor = when (fit.fit) {
                                GgufRamFit.OPTIMAL -> RavanGreen
                                GgufRamFit.TIGHT -> RavanAmber
                                GgufRamFit.LOW_RAM -> RavanRed
                            }
                            Surface(
                                color = RavanBgDeep,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, fitColor.copy(alpha = 0.5f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Text(
                                        text = "RAM Fit: ${fit.fit.label}",
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = fitColor
                                    )
                                    Text(
                                        text = fit.note,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = RavanTextSecondary
                                    )
                                }
                            }
                        }

                        if (!nativeRuntimeAvailable) {
                            Text(
                                text = "Chat cannot run this .gguf yet because libllama_ravan.so is not bundled in this APK. Build via GitHub Actions (with Setup llama.cpp) or Android Studio with NDK & CMake to activate real model inference.",
                                style = MaterialTheme.typography.bodySmall,
                                color = RavanAmber
                            )
                        } else {
                            if (runtimeName.isNotBlank()) {
                                Text(
                                    text = runtimeName,
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                    color = RavanGreen
                                )
                            }
                            if (!isModelLoaded) {
                                Text(
                                    text = "Tap Load Model into RAM so Chat generates replies using this .gguf model instead of the built-in offline engine.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = RavanAmber
                                )
                            }
                            Button(
                                onClick = { if (isModelLoaded) onUnloadModel() else onLoadModel() },
                                enabled = !isLoadingModel,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (isModelLoaded) RavanSurfaceElevated else RavanBlue
                                ),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag(if (isModelLoaded) "unload_gguf_button" else "load_gguf_button")
                            ) {
                                if (isLoadingModel) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        color = Color.White,
                                        strokeWidth = 2.dp
                                    )
                                    Spacer(modifier = Modifier.size(8.dp))
                                    Text("Loading Model…", color = Color.White)
                                } else {
                                    Text(
                                        text = if (isModelLoaded) "Unload Model from RAM" else "Load Model into RAM",
                                        color = if (isModelLoaded) RavanCyan else Color.White
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    onBeforeSystemPicker()
                                    ggufPicker.launch(arrayOf("*/*"))
                                },
                                enabled = !isImportingGguf,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f).height(48.dp).testTag("replace_gguf_button")
                            ) {
                                Text("Replace", color = RavanCyan)
                            }
                            OutlinedButton(
                                onClick = onRemoveGgufModel,
                                border = BorderStroke(1.dp, RavanRed.copy(alpha = 0.55f)),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f).height(48.dp).testTag("unlink_gguf_button")
                            ) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = RavanRed, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.size(4.dp))
                                Text("Unlink", color = RavanRed)
                            }
                        }
                    }
                }
            }

            Surface(
                color = RavanSurface,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, RavanBorderSubtle),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Device Resources", style = MaterialTheme.typography.titleMedium, color = RavanTextPrimary)
                        OutlinedButton(onClick = onRefreshTelemetry) {
                            Text("Refresh", color = RavanCyan)
                        }
                    }

                    Text(
                        text = "App memory: ${telemetry.appUsedRamMb} MB / ${telemetry.ravanTargetBudgetMb} MB",
                        style = MaterialTheme.typography.bodySmall,
                        color = RavanCyan
                    )
                    LinearProgressIndicator(
                        progress = { telemetry.appBudgetFraction },
                        color = RavanBlue,
                        trackColor = RavanSurfaceElevated,
                        modifier = Modifier.fillMaxWidth().height(8.dp)
                    )

                    Text(
                        text = "System RAM: ${telemetry.availableRamMb} MB free of ${telemetry.totalRamMb} MB",
                        style = MaterialTheme.typography.bodySmall,
                        color = RavanTextSecondary
                    )
                    Text(
                        text = String.format(
                            LocalLocale.current.platformLocale,
                            "Storage free: %.1f GB / %.1f GB",
                            telemetry.freeStorageGb,
                            telemetry.totalStorageGb
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = RavanTextSecondary
                    )
                }
            }

            EngineCard(
                name = "Offline Hybrid RAG Engine",
                state = "ACTIVE",
                stateColor = RavanGreen,
                detail = "Code-aware line-numbered chunking, exact line lookup (\"line 482\"), symbol defs/usages, BM25 ranking, and linked notes/context packets."
            )
            EngineCard(
                name = "Android Keystore AES-256-GCM",
                state = "ACTIVE",
                stateColor = RavanGreen,
                detail = "Encrypts chats, memory notes & custom answers locally before saving."
            )
            EngineCard(
                name = "Sensitive Data Masker",
                state = "ACTIVE",
                stateColor = RavanGreen,
                detail = "Redacts passwords, OTPs, PINs, cards & IFSC codes prior to persistence."
            )
            EngineCard(
                name = "Offline Rule & Recall Engine",
                state = "ACTIVE",
                stateColor = RavanGreen,
                detail = "Handles memory recall, custom answers, discount/split/math, date/time, UUID/SHA-256, static code inspection, and text analysis."
            )
            EngineCard(
                name = "Built-in Chat Analysis Engine",
                state = "ACTIVE",
                stateColor = RavanGreen,
                detail = "Runs automatically when you ask to analyze text, CSV stats, JSON, logs, diffs, chats, or your vault graph right inside chat."
            )
            EngineCard(
                name = "Multi-Entity Vault Search",
                state = "ACTIVE",
                stateColor = RavanGreen,
                detail = "Ranked search across Memory, Chats, Projects, Custom Answers, Tasks, and Workflows."
            )
            EngineCard(
                name = "On-Device Speech & TTS",
                state = "ACTIVE",
                stateColor = RavanCyan,
                detail = "Offline voice recognition and text-to-speech for English, हिंदी, and Hinglish."
            )
            EngineCard(
                name = "Live Screen Share",
                state = "ON-DEMAND",
                stateColor = RavanCyan,
                detail = "Foreground capture with persistent Stop control and automatic stop when your screen turns off."
            )
            EngineCard(
                name = "Cloud / Network Access",
                state = "BLOCKED",
                stateColor = RavanTextMuted,
                detail = "Disabled — no cloud calls, no accounts, and no background tracking."
            )
            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@Composable
private fun EngineCard(
    name: String,
    state: String,
    stateColor: Color,
    detail: String
) {
    Surface(
        color = RavanSurface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, RavanBorderSubtle),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(name, style = MaterialTheme.typography.titleMedium, color = RavanTextPrimary)
                Text(state, style = MaterialTheme.typography.labelSmall, color = stateColor)
            }
            Text(detail, style = MaterialTheme.typography.bodySmall, color = RavanTextSecondary)
        }
    }
}
