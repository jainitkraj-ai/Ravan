package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.core.RavanStatus
import com.example.ui.components.RavanTopBar
import com.example.ui.components.ravanVerticalScrollbar
import com.example.ui.theme.RavanBgDeep
import com.example.ui.theme.RavanBorderSubtle
import com.example.ui.theme.RavanCyan
import com.example.ui.theme.RavanRed
import com.example.ui.theme.RavanSurface
import com.example.ui.theme.RavanSurfaceElevated
import com.example.ui.theme.RavanTextPrimary
import com.example.ui.theme.RavanTextSecondary

@Composable
fun AboutScreen(
    status: RavanStatus,
    showMenuButton: Boolean,
    onMenuClick: () -> Unit,
    onSearchClick: () -> Unit,
    onClearAllData: () -> Unit,
    modifier: Modifier = Modifier
) {
    var confirmClear by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(RavanBgDeep)
    ) {
        RavanTopBar(
            title = "About RAVAN",
            showMenu = showMenuButton,
            onMenuClick = onMenuClick,
            onSearchClick = onSearchClick,
            status = status
        )

        val aboutScroll = rememberScrollState()
        Column(
            modifier = Modifier
                .weight(1f)
                .navigationBarsPadding()
                .ravanVerticalScrollbar(aboutScroll)
                .verticalScroll(aboutScroll)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            InfoSection(
                title = "About",
                body = "RAVAN is your private personal AI companion designed to understand, assist, organize projects, and protect your data on-device."
            )
            InfoSection(
                title = "Privacy & Safety",
                body = "• Screen off automatically stops listening, screen share, and active captures.\n• Passwords, OTPs, and sensitive details are masked before saving.\n• Chats, memory notes, and project folders stay encrypted on your device.\n• Sensitive actions always ask for your confirmation first."
            )
            InfoSection(
                title = "Capabilities",
                body = "• Encrypted chats in English, हिंदी, and Hinglish with pinning, folders, search, branches, summaries, and export.\n• Built-in chat analysis: ask RAVAN to analyze text, CSV/data, JSON, logs, diffs, chats, or your vault graph.\n• Hands-free voice assistant, wake phrase, and resizable floating panel.\n• Project folders with scoped chats, notes, and file storage.\n• 3D Diagram Studio, Live View, Real World camera guide, and code helper.\n• Fingerprint lock and passphrase-protected encrypted backup."
            )
            InfoSection(
                title = "Version",
                body = "RAVAN 1.0 • Local Encrypted Vault"
            )

            OutlinedButton(
                onClick = { confirmClear = true },
                border = BorderStroke(1.dp, RavanRed.copy(alpha = 0.6f)),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Clear All Local RAVAN Data", color = RavanRed)
            }
            Spacer(modifier = Modifier.height(24.dp))
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            containerColor = RavanSurfaceElevated,
            title = { Text("Delete All Local Data?", color = RavanTextPrimary) },
            text = {
                Text(
                    "This permanently removes all encrypted chats, memory notes, custom answers, projects, tasks, workflows, and activity history from this phone.",
                    color = RavanTextSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onClearAllData()
                        confirmClear = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RavanRed)
                ) { Text("Delete Everything", color = Color.White) }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) { Text("Cancel", color = RavanTextSecondary) }
            }
        )
    }
}

@Composable
private fun InfoSection(title: String, body: String) {
    Surface(
        color = RavanSurface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, RavanBorderSubtle),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = RavanCyan)
            Text(body, style = MaterialTheme.typography.bodySmall, color = RavanTextSecondary)
        }
    }
}
