package com.example.ui.components

import android.content.Intent
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.ui.theme.RavanBgDeep
import com.example.ui.theme.RavanBlue
import com.example.ui.theme.RavanBorderGlow
import com.example.ui.theme.RavanCyan
import com.example.ui.theme.RavanSurface
import com.example.ui.theme.RavanTextPrimary
import com.example.ui.theme.RavanTextSecondary

private fun hasEnrolledBiometric(context: android.content.Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val mgr = context.getSystemService(BiometricManager::class.java)
        mgr?.canAuthenticate(
            BiometricManager.Authenticators.BIOMETRIC_STRONG or
                BiometricManager.Authenticators.BIOMETRIC_WEAK
        ) == BiometricManager.BIOMETRIC_SUCCESS
    } else {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.P
    }
}

/**
 * Fingerprint app lock screen with a temporary Continue Without Fingerprint button
 * enabled for preview/testing. Auto-prompts native Android BiometricPrompt when enrolled.
 */
@Composable
fun BiometricLockScreen(
    hasPendingShare: Boolean = false,
    onUnlocked: () -> Unit,
    modifier: Modifier = Modifier
) {
    // Prevent back button from dismissing or bypassing the lock screen
    BackHandler {}

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var canAuthenticate by remember { mutableStateOf(hasEnrolledBiometric(context)) }

    // Re-check fingerprint enrollment when returning from Android Security Settings
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                canAuthenticate = hasEnrolledBiometric(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    fun openSecuritySettings() {
        val intent = Intent(Settings.ACTION_SECURITY_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
            .onFailure {
                runCatching {
                    context.startActivity(
                        Intent(Settings.ACTION_SETTINGS).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                    )
                }
            }
    }

    fun triggerFingerprint() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            errorMessage = "Fingerprint unlock requires Android 9 (API 28) or newer."
            return
        }
        if (!hasEnrolledBiometric(context)) {
            canAuthenticate = false
            errorMessage = "No fingerprint enrolled. Add one in Android Settings → Security."
            return
        }
        try {
            errorMessage = null
            val prompt = BiometricPrompt.Builder(context)
                .setTitle("Unlock RAVAN")
                .setSubtitle(
                    if (hasPendingShare) "Verify fingerprint to open shared content in RAVAN"
                    else "Use your fingerprint to access encrypted chats & memory"
                )
                .setNegativeButton("Cancel", ContextCompat.getMainExecutor(context)) { _, _ ->
                    errorMessage = "Fingerprint cancelled. Tap below to retry."
                }
                .build()
            prompt.authenticate(
                CancellationSignal(),
                ContextCompat.getMainExecutor(context),
                object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) {
                        super.onAuthenticationSucceeded(result)
                        onUnlocked()
                    }
                    override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) {
                        super.onAuthenticationError(errorCode, errString)
                        errorMessage = errString?.toString() ?: "Authentication error ($errorCode)."
                    }
                    override fun onAuthenticationFailed() {
                        super.onAuthenticationFailed()
                        errorMessage = "Fingerprint not recognized. Try again."
                    }
                }
            )
        } catch (e: Exception) {
            errorMessage = e.localizedMessage ?: "Fingerprint sensor unavailable."
        }
    }

    // Automatically launch native fingerprint prompt on app open when sensor is enrolled
    LaunchedEffect(canAuthenticate) {
        if (canAuthenticate) {
            triggerFingerprint()
        }
    }

    val gateScroll = rememberScrollState()
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(listOf(Color(0xFF040B1A), RavanBgDeep))
            )
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars)
            .ravanVerticalScrollbar(gateScroll)
            .verticalScroll(gateScroll)
            .padding(horizontal = 24.dp, vertical = 32.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = RavanSurface,
            shape = RoundedCornerShape(28.dp),
            border = BorderStroke(1.dp, RavanBorderGlow.copy(alpha = 0.6f)),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 440.dp)
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 28.dp, vertical = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(84.dp)
                        .clip(CircleShape)
                        .background(RavanBlue.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Fingerprint,
                        contentDescription = "Fingerprint lock",
                        tint = RavanCyan,
                        modifier = Modifier.size(48.dp)
                    )
                }

                Text(
                    text = "RAVAN is Locked",
                    style = MaterialTheme.typography.headlineMedium,
                    color = RavanTextPrimary
                )
                Text(
                    text = if (hasPendingShare) {
                        "Shared content is waiting securely. Verify your fingerprint to open and inspect it in RAVAN."
                    } else {
                        "Fingerprint authentication is required to unlock your encrypted chats, notes, and projects."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = RavanTextSecondary,
                    textAlign = TextAlign.Center
                )

                if (errorMessage != null) {
                    Text(
                        text = errorMessage.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = RavanCyan,
                        textAlign = TextAlign.Center
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))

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

                OutlinedButton(
                    onClick = onUnlocked,
                    border = BorderStroke(1.dp, RavanCyan.copy(alpha = 0.6f)),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("preview_continue_button")
                ) {
                    Text("Continue Without Fingerprint", color = RavanCyan)
                }

                if (!canAuthenticate) {
                    Text(
                        text = "No fingerprint is enrolled on this device. Set up a fingerprint in Android Settings → Security to open RAVAN.",
                        style = MaterialTheme.typography.bodySmall,
                        color = RavanTextSecondary,
                        textAlign = TextAlign.Center
                    )
                    OutlinedButton(
                        onClick = { openSecuritySettings() },
                        border = BorderStroke(1.dp, RavanCyan.copy(alpha = 0.6f)),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("open_security_settings_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = null,
                            tint = RavanCyan,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.size(8.dp))
                        Text("Open Security Settings", color = RavanCyan)
                    }
                }
            }
        }
    }
}
