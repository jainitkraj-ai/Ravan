package com.example.ui.components

import android.content.Context
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.core.EncryptedVaultHelper
import com.example.ui.theme.RavanBgDeep
import com.example.ui.theme.RavanBlue
import com.example.ui.theme.RavanCyan
import com.example.ui.theme.RavanGreen
import com.example.ui.theme.RavanRed
import com.example.ui.theme.RavanSurface
import com.example.ui.theme.RavanTextPrimary
import com.example.ui.theme.RavanTextSecondary

private fun hasStrongEnrolledBiometric(context: Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        val mgr = context.getSystemService(BiometricManager::class.java)
        mgr?.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG) ==
            BiometricManager.BIOMETRIC_SUCCESS
    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val mgr = context.getSystemService(BiometricManager::class.java)
        @Suppress("DEPRECATION")
        val result = mgr?.canAuthenticate()
        result == BiometricManager.BIOMETRIC_SUCCESS
    } else {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.P
    }
}

/**
 * Minimal, strict biometric lock screen shown only when opening RAVAN.
 * Fails closed: no bypass button and no settings launcher are provided.
 * Unlocks strictly on BIOMETRIC_STRONG success after verifying the Keystore AES-256-GCM key.
 */
@Composable
fun BiometricLockScreen(
    onUnlocked: () -> Unit,
    modifier: Modifier = Modifier
) {
    // Prevent back button from dismissing or bypassing the lock screen
    BackHandler {}

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var canAuthenticate by remember { mutableStateOf(hasStrongEnrolledBiometric(context)) }
    var activeSignal by remember { mutableStateOf<CancellationSignal?>(null) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> canAuthenticate = hasStrongEnrolledBiometric(context)
                Lifecycle.Event.ON_PAUSE -> {
                    activeSignal?.cancel()
                    activeSignal = null
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            activeSignal?.cancel()
            activeSignal = null
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    fun triggerFingerprint() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            errorMessage = "Requires Android 9 or newer."
            return
        }
        if (!hasStrongEnrolledBiometric(context)) {
            canAuthenticate = false
            return
        }
        try {
            activeSignal?.cancel()
            val signal = CancellationSignal()
            activeSignal = signal
            errorMessage = null

            val builder = BiometricPrompt.Builder(context)
                .setTitle("Unlock RAVAN")
                .setNegativeButton("Cancel", ContextCompat.getMainExecutor(context)) { _, _ ->
                    errorMessage = "Cancelled. Tap to retry."
                }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                builder.setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG)
                builder.setConfirmationRequired(true)
            }
            val prompt = builder.build()
            prompt.authenticate(
                signal,
                ContextCompat.getMainExecutor(context),
                object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) {
                        super.onAuthenticationSucceeded(result)
                        activeSignal = null
                        if (!EncryptedVaultHelper.verifyVaultKeyAvailable()) {
                            errorMessage = "Vault key unavailable."
                            return
                        }
                        onUnlocked()
                    }

                    override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) {
                        super.onAuthenticationError(errorCode, errString)
                        activeSignal = null
                        errorMessage = errString?.toString() ?: "Authentication error."
                    }

                    override fun onAuthenticationFailed() {
                        super.onAuthenticationFailed()
                        errorMessage = "Not recognized. Try again."
                    }
                }
            )
        } catch (e: Exception) {
            activeSignal = null
            errorMessage = e.localizedMessage ?: "Sensor unavailable."
        }
    }

    LaunchedEffect(canAuthenticate) {
        if (canAuthenticate) {
            triggerFingerprint()
        }
    }

    val gateScroll = rememberScrollState()
    val statusColor = if (canAuthenticate) RavanGreen else RavanRed

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF040B1A), RavanBgDeep)))
    ) {
        RavanAmbientDepthBackdrop(accent = if (canAuthenticate) RavanCyan else RavanBlue)

        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .ravanVerticalScrollbar(gateScroll)
                .verticalScroll(gateScroll)
                .padding(horizontal = 24.dp, vertical = 32.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                color = RavanSurface.copy(alpha = 0.94f),
                shape = RoundedCornerShape(28.dp),
                border = BorderStroke(
                    1.2.dp,
                    ravanGlassBorderBrush(if (canAuthenticate) RavanCyan else RavanRed, alpha = 0.65f)
                ),
                shadowElevation = 12.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 420.dp)
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 26.dp, vertical = 30.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Surface(
                        color = statusColor.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(1.dp, statusColor.copy(alpha = 0.5f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = null,
                                tint = statusColor,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "AUTHORIZATION REQUIRED",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = statusColor
                            )
                        }
                    }

                    Box(
                        modifier = Modifier.size(116.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        RavanMiniCrystal3D(
                            accent = if (canAuthenticate) RavanCyan else RavanBlue,
                            secondary = RavanBlue,
                            active = canAuthenticate,
                            modifier = Modifier.fillMaxSize()
                        )
                        Box(
                            modifier = Modifier
                                .size(68.dp)
                                .clip(CircleShape)
                                .background(RavanBgDeep.copy(alpha = 0.85f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Fingerprint,
                                contentDescription = "Fingerprint lock",
                                tint = RavanCyan,
                                modifier = Modifier.size(40.dp)
                            )
                        }
                    }

                    Text(
                        text = "RAVAN is Locked",
                        style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                        color = RavanTextPrimary
                    )

                    Text(
                        text = if (canAuthenticate) {
                            "Verify your fingerprint to open RAVAN."
                        } else {
                            "No fingerprint enrolled."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = RavanTextSecondary,
                        textAlign = TextAlign.Center
                    )

                    if (errorMessage != null) {
                        Text(
                            text = errorMessage.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = RavanRed,
                            textAlign = TextAlign.Center
                        )
                    }

                    Button(
                        onClick = { triggerFingerprint() },
                        enabled = canAuthenticate,
                        colors = ButtonDefaults.buttonColors(containerColor = RavanBlue),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("fingerprint_unlock_button")
                    ) {
                        Icon(Icons.Rounded.Fingerprint, contentDescription = null, tint = Color.White)
                        Spacer(modifier = Modifier.size(8.dp))
                        Text("Unlock with Fingerprint", color = Color.White)
                    }
                }
            }
        }
    }
}
