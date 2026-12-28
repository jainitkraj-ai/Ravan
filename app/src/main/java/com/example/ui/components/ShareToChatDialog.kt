package com.example.ui.components

import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddComment
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.ScreenShare
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.TextSnippet
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.data.ChatThreadEntity
import com.example.data.ProjectEntity
import com.example.ui.theme.RavanBgDeep
import com.example.ui.theme.RavanBlue
import com.example.ui.theme.RavanBlueSoft
import com.example.ui.theme.RavanBorderGlow
import com.example.ui.theme.RavanBorderSubtle
import com.example.ui.theme.RavanCyan
import com.example.ui.theme.RavanSurface
import com.example.ui.theme.RavanSurfaceElevated
import com.example.ui.theme.RavanTextMuted
import com.example.ui.theme.RavanTextPrimary
import com.example.ui.theme.RavanTextSecondary
import com.example.ui.viewmodel.PendingExternalShare

/**
 * Reusable dialog for choosing a destination chat or project folder chat.
 * - When [pendingShare] is non-null: routes an external ACTION_SEND share (file, image, text, screenshot)
 *   into the chosen chat (with optional prompt note and Live View shortcut).
 * - When [pendingShare] is null: acts as a target chat picker (e.g. for Live View screen share commands).
 */
@Composable
fun ShareToChatDialog(
    pendingShare: PendingExternalShare?,
    threads: List<ChatThreadEntity>,
    projects: List<ProjectEntity>,
    activeThreadId: Long?,
    pinnedThreadIds: Set<Long>,
    hasWaitingTaskHandoff: Boolean = false,
    onSelectDestination: (targetThreadId: Long?, projectId: Long?, promptNote: String) -> Unit,
    onOpenInLiveView: ((promptNote: String) -> Unit)? = null,
    onSendToActiveTask: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    var promptNote by remember(pendingShare) { mutableStateOf("") }
    var filterQuery by remember { mutableStateOf("") }
    val expandedFolders = remember { mutableStateMapOf<Long, Boolean>() }

    val q = filterQuery.trim().lowercase()
    val generalThreads = remember(threads, pinnedThreadIds, q) {
        threads
            .filter { it.projectId == null }
            .filter { q.isBlank() || it.title.lowercase().contains(q) }
            .sortedWith(compareByDescending<ChatThreadEntity> { it.id in pinnedThreadIds }.thenByDescending { it.updatedAt })
    }
    val threadsByProject = remember(threads, pinnedThreadIds) {
        threads
            .filter { it.projectId != null }
            .groupBy { it.projectId!! }
            .mapValues { (_, list) ->
                list.sortedWith(
                    compareByDescending<ChatThreadEntity> { it.id in pinnedThreadIds }
                        .thenByDescending { it.updatedAt }
                )
            }
    }
    val visibleProjects = remember(projects, threadsByProject, q) {
        if (q.isBlank()) {
            projects
        } else {
            projects.filter { proj ->
                proj.name.lowercase().contains(q) ||
                    threadsByProject[proj.id].orEmpty().any { it.title.lowercase().contains(q) }
            }
        }
    }
    val currentThread = remember(threads, activeThreadId) {
        activeThreadId?.let { id -> threads.firstOrNull { it.id == id } }
    }
    val currentThreadFolderName = remember(currentThread, projects) {
        currentThread?.projectId?.let { pid -> projects.firstOrNull { it.id == pid }?.name }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = RavanBgDeep,
            shape = RoundedCornerShape(22.dp),
            border = BorderStroke(1.dp, RavanBorderGlow.copy(alpha = 0.55f)),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 24.dp)
                .heightIn(max = 680.dp)
                .testTag("share_to_chat_dialog")
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (pendingShare != null) "Share to Chat" else "Choose Target Chat",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = RavanTextPrimary
                        )
                        Text(
                            text = if (pendingShare != null) {
                                "Pick a chat or project folder chat"
                            } else {
                                "Screen share commands will appear here"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = RavanTextSecondary
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("share_dialog_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close chat picker",
                            tint = RavanTextSecondary
                        )
                    }
                }

                // Shared item preview card (external share mode only)
                if (pendingShare != null) {
                    Surface(
                        color = RavanSurfaceElevated,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, RavanBorderSubtle),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            val isImage = pendingShare.mimeType?.startsWith("image/") == true
                            if (isImage && pendingShare.uri != null) {
                                AsyncImage(
                                    model = Uri.parse(pendingShare.uri),
                                    contentDescription = "Shared image preview",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(RavanBlue.copy(alpha = 0.2f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = when {
                                            pendingShare.uri != null -> Icons.Rounded.Description
                                            else -> Icons.Rounded.TextSnippet
                                        },
                                        contentDescription = "Shared item icon",
                                        tint = RavanCyan,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = pendingShare.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = RavanCyan,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = pendingShare.preview.ifBlank { pendingShare.mimeType ?: "Ready to share" },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = RavanTextSecondary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = promptNote,
                        onValueChange = { promptNote = it },
                        placeholder = {
                            Text(
                                "Add a question or note (optional)…",
                                color = RavanTextMuted,
                                style = MaterialTheme.typography.bodySmall
                            )
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = RavanCyan,
                            unfocusedBorderColor = RavanBorderSubtle,
                            focusedTextColor = RavanTextPrimary,
                            unfocusedTextColor = RavanTextPrimary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("share_prompt_input")
                    )
                }

                // Filter input when list is non-trivial
                if (threads.size > 4 || projects.size > 2) {
                    OutlinedTextField(
                        value = filterQuery,
                        onValueChange = { filterQuery = it },
                        leadingIcon = {
                            Icon(
                                Icons.Rounded.Search,
                                contentDescription = "Filter chats",
                                tint = RavanTextMuted,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        placeholder = {
                            Text(
                                "Search chats or folders…",
                                color = RavanTextMuted,
                                style = MaterialTheme.typography.bodySmall
                            )
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = RavanBlue,
                            unfocusedBorderColor = RavanBorderSubtle,
                            focusedTextColor = RavanTextPrimary,
                            unfocusedTextColor = RavanTextPrimary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("share_filter_input")
                    )
                }

                // Scrollable destination list
                val listScroll = rememberScrollState()
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .fillMaxWidth()
                        .ravanVerticalScrollbar(listScroll)
                        .verticalScroll(listScroll),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    // Quick actions
                    if (hasWaitingTaskHandoff && onSendToActiveTask != null && pendingShare != null) {
                        DestinationRow(
                            icon = Icons.Rounded.Description,
                            iconTint = RavanCyan,
                            title = "Send to Active Task Step",
                            subtitle = "Use this shared reply in your waiting handoff",
                            containerColor = Color(0xFF0A2630),
                            borderColor = RavanCyan.copy(alpha = 0.5f),
                            testTag = "share_dest_active_task",
                            onClick = onSendToActiveTask
                        )
                    }

                    if (currentThread != null) {
                        DestinationRow(
                            icon = Icons.Rounded.ChatBubbleOutline,
                            iconTint = RavanCyan,
                            title = "Current: ${currentThread.title}",
                            subtitle = if (currentThreadFolderName != null) "Folder: $currentThreadFolderName" else "Active conversation",
                            containerColor = RavanBlue.copy(alpha = 0.16f),
                            borderColor = RavanBlue.copy(alpha = 0.5f),
                            testTag = "share_dest_current_chat",
                            onClick = { onSelectDestination(currentThread.id, currentThread.projectId, promptNote.trim()) }
                        )
                    }

                    DestinationRow(
                        icon = Icons.Rounded.AddComment,
                        iconTint = RavanBlueSoft,
                        title = "New General Chat",
                        subtitle = "Start a fresh conversation",
                        containerColor = RavanSurface,
                        borderColor = RavanBorderSubtle,
                        testTag = "share_dest_new_general_chat",
                        onClick = { onSelectDestination(null, null, promptNote.trim()) }
                    )

                    if (pendingShare != null && onOpenInLiveView != null) {
                        DestinationRow(
                            icon = Icons.Rounded.ScreenShare,
                            iconTint = RavanCyan,
                            title = "Inspect in Live View",
                            subtitle = "Analyze screen / file with Watch & Form Assist",
                            containerColor = RavanSurface,
                            borderColor = RavanBorderSubtle,
                            testTag = "share_dest_live_view",
                            onClick = { onOpenInLiveView(promptNote.trim()) }
                        )
                    }

                    // Project Folders Section
                    if (visibleProjects.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "PROJECT FOLDERS",
                            style = MaterialTheme.typography.labelSmall,
                            color = RavanTextMuted,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )
                        visibleProjects.forEach { project ->
                            val folderThreads = threadsByProject[project.id].orEmpty().let { list ->
                                if (q.isBlank() || project.name.lowercase().contains(q)) list
                                else list.filter { it.title.lowercase().contains(q) }
                            }
                            val isExpanded = if (q.isNotBlank()) true else (expandedFolders[project.id] ?: true)
                            Surface(
                                color = RavanSurface,
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, RavanBorderSubtle),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp)
                                            .clickable { expandedFolders[project.id] = !isExpanded }
                                            .padding(horizontal = 12.dp, vertical = 10.dp)
                                            .testTag("share_folder_header_${project.id}"),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Folder,
                                            contentDescription = "Project folder",
                                            tint = RavanCyan,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = project.name,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.Medium,
                                                color = RavanTextPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "${folderThreads.size} chat${if (folderThreads.size == 1) "" else "s"}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = RavanTextMuted
                                            )
                                        }
                                        Icon(
                                            imageVector = if (isExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                            contentDescription = if (isExpanded) "Collapse folder" else "Expand folder",
                                            tint = RavanTextSecondary
                                        )
                                    }

                                    if (isExpanded) {
                                        HorizontalDivider(color = RavanBorderSubtle.copy(alpha = 0.6f))
                                        // New chat inside this folder
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 48.dp)
                                                .clickable {
                                                    onSelectDestination(null, project.id, promptNote.trim())
                                                }
                                                .padding(horizontal = 16.dp, vertical = 8.dp)
                                                .testTag("share_new_folder_chat_${project.id}"),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.AddComment,
                                                contentDescription = "New chat in folder",
                                                tint = RavanCyan,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Text(
                                                text = "New chat in ${project.name}",
                                                style = MaterialTheme.typography.bodySmall,
                                                fontWeight = FontWeight.Medium,
                                                color = RavanCyan,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }

                                        folderThreads.forEach { thread ->
                                            val isSelected = thread.id == activeThreadId
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .heightIn(min = 48.dp)
                                                    .background(
                                                        if (isSelected) RavanBlue.copy(alpha = 0.14f) else Color.Transparent
                                                    )
                                                    .clickable {
                                                        onSelectDestination(thread.id, project.id, promptNote.trim())
                                                    }
                                                    .padding(horizontal = 16.dp, vertical = 8.dp)
                                                    .testTag("share_folder_thread_${thread.id}"),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.ChatBubbleOutline,
                                                    contentDescription = "Folder chat",
                                                    tint = if (isSelected) RavanCyan else RavanTextSecondary,
                                                    modifier = Modifier.size(17.dp)
                                                )
                                                Text(
                                                    text = thread.title,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = if (isSelected) RavanTextPrimary else RavanTextSecondary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                if (thread.id in pinnedThreadIds) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.PushPin,
                                                        contentDescription = "Pinned",
                                                        tint = RavanCyan,
                                                        modifier = Modifier.size(14.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // General Chats Section
                    if (generalThreads.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "GENERAL CHATS",
                            style = MaterialTheme.typography.labelSmall,
                            color = RavanTextMuted,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )
                        generalThreads.forEach { thread ->
                            val isSelected = thread.id == activeThreadId
                            DestinationRow(
                                icon = Icons.Rounded.ChatBubbleOutline,
                                iconTint = if (isSelected) RavanCyan else RavanTextSecondary,
                                title = thread.title,
                                subtitle = if (thread.id in pinnedThreadIds) "Pinned chat" else "General chat",
                                containerColor = if (isSelected) RavanBlue.copy(alpha = 0.14f) else RavanSurface,
                                borderColor = if (isSelected) RavanBlue.copy(alpha = 0.45f) else RavanBorderSubtle,
                                trailingPin = thread.id in pinnedThreadIds,
                                testTag = "share_general_thread_${thread.id}",
                                onClick = { onSelectDestination(thread.id, null, promptNote.trim()) }
                            )
                        }
                    }

                    if (visibleProjects.isEmpty() && generalThreads.isEmpty() && q.isNotBlank()) {
                        Text(
                            text = "No matching chats or folders for \"$filterQuery\".",
                            style = MaterialTheme.typography.bodySmall,
                            color = RavanTextMuted,
                            modifier = Modifier.padding(vertical = 16.dp, horizontal = 4.dp)
                        )
                    }
                }

                // Footer Cancel button
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("share_dialog_cancel_button")
                    ) {
                        Text("Cancel", color = RavanTextSecondary)
                    }
                }
            }
        }
    }
}

@Composable
private fun DestinationRow(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    subtitle: String,
    containerColor: Color,
    borderColor: Color,
    trailingPin: Boolean = false,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        color = containerColor,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(20.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    color = RavanTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = RavanTextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (trailingPin) {
                Spacer(modifier = Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.Rounded.PushPin,
                    contentDescription = "Pinned",
                    tint = RavanCyan,
                    modifier = Modifier.size(15.dp)
                )
            }
        }
    }
}
