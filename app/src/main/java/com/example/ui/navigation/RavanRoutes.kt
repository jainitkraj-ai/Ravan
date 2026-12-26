package com.example.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.RemoveRedEye
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.ViewInAr
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.RemoveRedEye
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.ViewInAr
import androidx.compose.ui.graphics.vector.ImageVector

enum class RavanDestination(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val showInSidebar: Boolean = true,
    val showDividerBefore: Boolean = false
) {
    HOME("home", "Home", Icons.Rounded.Home, Icons.Outlined.Home),
    CHATS("chats", "Chats", Icons.Rounded.ChatBubble, Icons.Outlined.ChatBubbleOutline),
    LIVE("live", "RAVAN Live", Icons.Rounded.AutoAwesome, Icons.Outlined.AutoAwesome),
    PROJECTS("projects", "Projects", Icons.Rounded.Folder, Icons.Outlined.FolderOpen),
    MEMORY("memory", "Memory", Icons.Rounded.Psychology, Icons.Outlined.Psychology),
    TASKS("tasks", "My Tasks", Icons.Rounded.CheckBox, Icons.Outlined.CheckBox),
    TOOLS("tools", "Tools", Icons.Rounded.Build, Icons.Outlined.Build, showDividerBefore = true),
    ANALYSIS_STUDIO("analysis_studio", "Analysis Lab", Icons.Rounded.Hub, Icons.Outlined.Hub),
    LOCAL_MODELS("local_models", "Local Models", Icons.Rounded.ViewInAr, Icons.Outlined.ViewInAr),
    SETTINGS("settings", "Settings", Icons.Rounded.Settings, Icons.Outlined.Settings, showDividerBefore = true),
    ABOUT("about", "About", Icons.Rounded.Info, Icons.Outlined.Info),

    // Quick Access sub-destinations
    LIVE_VIEW("live_view", "Live View", Icons.Rounded.RemoveRedEye, Icons.Outlined.RemoveRedEye, showInSidebar = false),
    REAL_WORLD("real_world", "Real World", Icons.Rounded.CameraAlt, Icons.Outlined.CameraAlt, showInSidebar = false)
}
