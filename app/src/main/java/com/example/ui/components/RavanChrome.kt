package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.ScreenShare
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import coil.compose.AsyncImage
import com.example.R
import com.example.core.RavanStatus
import com.example.data.ChatThreadEntity
import com.example.data.ProjectEntity
import com.example.data.RavanSettingsState
import com.example.ui.navigation.RavanDestination
import com.example.ui.theme.RavanAmber
import com.example.ui.theme.RavanAmberBg
import com.example.ui.theme.RavanAzure
import com.example.ui.theme.RavanBgDeep
import com.example.ui.theme.RavanBgNavy
import com.example.ui.theme.RavanBlue
import com.example.ui.theme.RavanBlueSoft
import com.example.ui.theme.RavanBorderGlow
import com.example.ui.theme.RavanBorderSubtle
import com.example.ui.theme.RavanCyan
import com.example.ui.theme.RavanGreen
import com.example.ui.theme.RavanRed
import com.example.ui.theme.RavanSurface
import com.example.ui.theme.RavanSurfaceElevated
import com.example.ui.theme.RavanSurfaceHigh
import com.example.ui.theme.RavanTextMuted
import com.example.ui.theme.RavanTextPrimary
import com.example.ui.theme.RavanTextSecondary

@Composable
fun RavanAsyncDrawable(
    resId: Int,
    contentDescription: String,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop
) {
    val previewPainter = if (LocalInspectionMode.current) painterResource(resId) else null
    AsyncImage(
        model = resId,
        contentDescription = contentDescription,
        placeholder = previewPainter,
        error = previewPainter,
        modifier = modifier,
        contentScale = contentScale
    )
}

@Composable
fun RavanTopBar(
    title: String? = null,
    showMenu: Boolean = true,
    onMenuClick: () -> Unit,
    onSearchClick: () -> Unit,
    status: RavanStatus? = null,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.statusBars)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (showMenu) {
            IconButton(
                onClick = onMenuClick,
                modifier = Modifier.testTag("menu_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Menu,
                    contentDescription = "Open navigation menu",
                    tint = RavanTextPrimary
                )
            }
        }
        if (title != null) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = RavanTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(start = 4.dp)
            )
        } else {
            Spacer(modifier = Modifier.weight(1f))
        }
        if (status != null) {
            RavanStatusBadge(status = status)
            Spacer(modifier = Modifier.width(4.dp))
        }
        IconButton(
            onClick = onSearchClick,
            modifier = Modifier.testTag("search_button")
        ) {
            Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = "Search vault",
                tint = RavanTextPrimary
            )
        }
    }
}

@Composable
fun RavanStatusBadge(
    status: RavanStatus,
    modifier: Modifier = Modifier
) {
    val dotColor by animateColorAsState(
        targetValue = when (status) {
            RavanStatus.OFF -> RavanTextMuted
            RavanStatus.WAITING_FOR_PHRASE -> RavanGreen
            RavanStatus.LISTENING -> RavanCyan
            RavanStatus.THINKING -> RavanAmber
            RavanStatus.SEEING_SCREEN -> RavanBlueSoft
            RavanStatus.DOING_TASK -> RavanAzure
        },
        label = "status_dot"
    )
    Surface(
        color = RavanSurfaceElevated.copy(alpha = 0.85f),
        shape = RoundedCornerShape(50.dp),
        border = BorderStroke(1.dp, RavanBorderSubtle),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Text(
                text = status.shortLabel,
                style = MaterialTheme.typography.labelSmall,
                color = RavanTextPrimary
            )
        }
    }
}

/**
 * Transparent local-engine privacy badge shown across AI screens.
 */
@Composable
fun FirebaseRequiredNoticeBanner(
    text: String = stringResource(R.string.offline_engine_notice),
    modifier: Modifier = Modifier
) {
    Surface(
        color = Color(0xFF062028),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, RavanCyan.copy(alpha = 0.38f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Info,
                contentDescription = null,
                tint = RavanCyan,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall,
                color = RavanCyan
            )
        }
    }
}

/**
 * Sleek dark-navy Sidebar matching PDF page 16 design reference.
 */
@Composable
fun RavanSidebarContent(
    currentDestination: RavanDestination,
    settings: RavanSettingsState,
    pendingProposalCount: Int,
    threads: List<ChatThreadEntity> = emptyList(),
    projects: List<ProjectEntity> = emptyList(),
    activeThreadId: Long? = null,
    onNewChat: () -> Unit = {},
    onNewChatInProject: (ProjectEntity) -> Unit = {},
    onSelectThread: (Long) -> Unit = {},
    onRenameThread: (Long, String) -> Unit = { _, _ -> },
    onTogglePinThread: (Long) -> Unit = {},
    onDownloadThread: (ChatThreadEntity) -> Unit = {},
    onDeleteThread: (Long) -> Unit = {},
    onNavigate: (RavanDestination) -> Unit,
    onProfileClick: () -> Unit,
    onLockClick: () -> Unit,
    onSearchClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var renamingThread by remember { mutableStateOf<ChatThreadEntity?>(null) }
    var renameInput by remember { mutableStateOf("") }
    var expandedProjectIds by remember { mutableStateOf(setOf<Long>()) }
    var pinnedOnlyFilter by remember { mutableStateOf(false) }

    if (renamingThread != null) {
        val target = renamingThread!!
        AlertDialog(
            onDismissRequest = { renamingThread = null },
            containerColor = RavanSurfaceElevated,
            titleContentColor = RavanTextPrimary,
            textContentColor = RavanTextSecondary,
            title = {
                Text(
                    text = "Rename Chat",
                    style = MaterialTheme.typography.titleLarge
                )
            },
            text = {
                OutlinedTextField(
                    value = renameInput,
                    onValueChange = { renameInput = it },
                    label = { Text("Chat name") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = RavanCyan,
                        unfocusedBorderColor = RavanBorderSubtle,
                        focusedTextColor = RavanTextPrimary,
                        unfocusedTextColor = RavanTextPrimary,
                        focusedLabelColor = RavanCyan,
                        unfocusedLabelColor = RavanTextSecondary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("rename_chat_input")
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val trimmed = renameInput.trim()
                        if (trimmed.isNotEmpty()) {
                            onRenameThread(target.id, trimmed)
                            renamingThread = null
                        }
                    },
                    enabled = renameInput.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = RavanBlue),
                    modifier = Modifier.testTag("rename_chat_confirm_button")
                ) {
                    Text("Save", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { renamingThread = null },
                    modifier = Modifier.testTag("rename_chat_cancel_button")
                ) {
                    Text("Cancel", color = RavanTextSecondary)
                }
            }
        )
    }
    val moreDests = remember {
        listOf(
            RavanDestination.LIVE,
            RavanDestination.LOCAL_MODELS,
            RavanDestination.ABOUT
        )
    }
    var showMoreNav by remember(currentDestination) {
        mutableStateOf(currentDestination in moreDests)
    }
    var showAllChats by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxHeight()
            .width(284.dp)
            .background(Color(0xFF070D1A))
            .border(
                width = 1.dp,
                color = RavanBorderSubtle.copy(alpha = 0.45f)
            )
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = 12.dp, vertical = 12.dp)
    ) {
        // Clean Top Header (logo + RAVAN wordmark + Search icon)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 6.dp, end = 0.dp, top = 2.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RavanAsyncDrawable(
                resId = R.drawable.ravan_icon_fg_1798264144588,
                contentDescription = "RAVAN logo",
                modifier = Modifier
                    .size(30.dp)
                    .clip(RoundedCornerShape(8.dp))
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = "RAVAN",
                style = MaterialTheme.typography.titleLarge.copy(
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.2.sp
                ),
                color = RavanTextPrimary,
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = onSearchClick,
                modifier = Modifier.testTag("sidebar_search_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = "Search vault and chats",
                    tint = RavanTextSecondary,
                    modifier = Modifier.size(21.dp)
                )
            }
        }

        // Primary Pill CTA: New chat (reference-inspired clean pill)
        Surface(
            color = RavanSurfaceElevated.copy(alpha = 0.92f),
            shape = CircleShape,
            border = BorderStroke(1.dp, RavanBorderSubtle.copy(alpha = 0.65f)),
            onClick = onNewChat,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("sidebar_new_chat_button")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.EditNote,
                    contentDescription = "New chat",
                    tint = RavanCyan,
                    modifier = Modifier.size(21.dp)
                )
                Text(
                    text = "New chat",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = RavanTextPrimary
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        val primaryDests = remember {
            listOf(
                RavanDestination.HOME,
                RavanDestination.MEMORY,
                RavanDestination.TASKS,
                RavanDestination.PROJECTS,
                RavanDestination.TOOLS
            )
        }

        val sidebarScrollState = rememberScrollState()
        val sidebarScrollScope = rememberCoroutineScope()
        val sidebarCanScroll by remember {
            derivedStateOf { sidebarScrollState.maxValue > 0 }
        }
        val sidebarDensity = LocalDensity.current

        // Scrollable sidebar body with visible draggable cyan scrollbar
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            val trackHeightPx = with(sidebarDensity) { maxHeight.toPx() }.coerceAtLeast(1f)

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(sidebarScrollState)
                    .padding(end = if (sidebarCanScroll) 12.dp else 0.dp),
                verticalArrangement = Arrangement.spacedBy(1.dp)
            ) {
                // 1. Primary Destinations (clean single-line rhythm)
                primaryDests.forEach { dest ->
                    SidebarNavItem(
                        dest = dest,
                        selected = currentDestination == dest,
                        badgeCount = if (dest == RavanDestination.PROJECTS) pendingProposalCount else 0,
                        onClick = { onNavigate(dest) }
                    )
                }

                // Collapsible "More" row (Live, Analysis Lab, Local Models, About)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .clip(CircleShape)
                        .clickable { showMoreNav = !showMoreNav }
                        .padding(horizontal = 14.dp)
                        .testTag("sidebar_more_toggle"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MoreHoriz,
                        contentDescription = null,
                        tint = RavanTextSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "More",
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                        color = RavanTextSecondary,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        imageVector = if (showMoreNav) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = if (showMoreNav) "Collapse more items" else "Expand more items",
                        tint = RavanTextMuted,
                        modifier = Modifier.size(18.dp)
                    )
                }
                AnimatedVisibility(visible = showMoreNav) {
                    Column(
                        modifier = Modifier.padding(start = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(1.dp)
                    ) {
                        moreDests.forEach { dest ->
                            SidebarNavItem(
                                dest = dest,
                                selected = currentDestination == dest,
                                badgeCount = 0,
                                onClick = { onNavigate(dest) }
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Data grouping for projects & chats
                val validProjectIds = remember(projects) { projects.map { it.id }.toSet() }
                val pinnedIds = settings.pinnedThreadIds
                val generalThreads = remember(threads, validProjectIds, pinnedIds, pinnedOnlyFilter) {
                    threads
                        .filter { it.projectId == null || it.projectId !in validProjectIds }
                        .filter { !pinnedOnlyFilter || it.id in pinnedIds }
                        .sortedWith(
                            compareByDescending<ChatThreadEntity> { it.id in pinnedIds }
                                .thenByDescending { it.updatedAt }
                        )
                }
                val threadsByProject = remember(threads, pinnedIds) {
                    threads
                        .filter { it.projectId != null }
                        .groupBy { it.projectId!! }
                        .mapValues { (_, list) ->
                            list.sortedWith(
                                compareByDescending<ChatThreadEntity> { it.id in pinnedIds }
                                    .thenByDescending { it.updatedAt }
                            )
                        }
                }

                // 2. Projects section (Notebooks-style clean list)
                SidebarSectionHeader(text = "Projects")

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .clip(CircleShape)
                        .clickable { onNavigate(RavanDestination.PROJECTS) }
                        .padding(horizontal = 14.dp)
                        .testTag("sidebar_new_project_row"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = "New project",
                        tint = RavanTextSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "New project",
                        style = MaterialTheme.typography.bodyMedium,
                        color = RavanTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                projects.take(5).forEach { project ->
                    val folderChats = threadsByProject[project.id].orEmpty()
                    val isExpanded = project.id in expandedProjectIds
                    val containsActive = currentDestination == RavanDestination.CHATS &&
                        folderChats.any { it.id == activeThreadId }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .clip(CircleShape)
                            .background(
                                when {
                                    isExpanded -> RavanSurfaceElevated.copy(alpha = 0.72f)
                                    containsActive -> RavanSurfaceHigh.copy(alpha = 0.55f)
                                    else -> Color.Transparent
                                }
                            )
                            .clickable {
                                expandedProjectIds = if (isExpanded) {
                                    expandedProjectIds - project.id
                                } else {
                                    expandedProjectIds + project.id
                                }
                            }
                            .padding(horizontal = 14.dp)
                            .testTag("sidebar_folder_${project.id}"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = if (isExpanded) Icons.Rounded.FolderOpen else Icons.Rounded.Folder,
                            contentDescription = if (isExpanded) "Collapse folder ${project.name}" else "Expand folder ${project.name}",
                            tint = if (isExpanded || containsActive) RavanCyan else RavanTextSecondary,
                            modifier = Modifier.size(19.dp)
                        )
                        Text(
                            text = project.name,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontWeight = if (isExpanded || containsActive) FontWeight.SemiBold else FontWeight.Normal
                            ),
                            color = if (isExpanded || containsActive) RavanTextPrimary else RavanTextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (containsActive && !isExpanded) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(RavanCyan)
                            )
                        }
                        if (folderChats.isNotEmpty()) {
                            Text(
                                text = folderChats.size.toString(),
                                style = MaterialTheme.typography.labelSmall,
                                color = RavanTextMuted
                            )
                        }
                    }

                    AnimatedVisibility(visible = isExpanded) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 18.dp, top = 2.dp, bottom = 4.dp)
                                .border(
                                    width = 1.dp,
                                    color = RavanBorderSubtle.copy(alpha = 0.55f),
                                    shape = RoundedCornerShape(12.dp)
                                )
                                .background(
                                    color = RavanBgNavy.copy(alpha = 0.5f),
                                    shape = RoundedCornerShape(12.dp)
                                )
                                .padding(horizontal = 6.dp, vertical = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(1.dp)
                        ) {
                            if (folderChats.isEmpty()) {
                                Text(
                                    text = "No chats yet.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = RavanTextMuted,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            } else {
                                folderChats.forEach { thread ->
                                    val isActiveChat = currentDestination == RavanDestination.CHATS && activeThreadId == thread.id
                                    SidebarThreadRow(
                                        thread = thread,
                                        isActive = isActiveChat,
                                        isPinned = thread.id in pinnedIds,
                                        onSelect = { onSelectThread(thread.id) },
                                        onTogglePin = { onTogglePinThread(thread.id) },
                                        onRename = {
                                            renameInput = thread.title
                                            renamingThread = thread
                                        },
                                        onDownload = { onDownloadThread(thread) },
                                        onDelete = { onDeleteThread(thread.id) }
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { onNewChatInProject(project) }
                                    .padding(horizontal = 10.dp)
                                    .testTag("sidebar_new_chat_project_${project.id}"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = "New chat in ${project.name}",
                                    tint = RavanCyan,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "New chat in folder",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = RavanCyan,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                if (projects.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .clip(CircleShape)
                            .clickable { onNavigate(RavanDestination.PROJECTS) }
                            .padding(horizontal = 14.dp)
                            .testTag("sidebar_all_projects_row"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MoreHoriz,
                            contentDescription = null,
                            tint = RavanTextMuted,
                            modifier = Modifier.size(19.dp)
                        )
                        Text(
                            text = if (projects.size > 5) "All projects (${projects.size})" else "All projects",
                            style = MaterialTheme.typography.bodyMedium,
                            color = RavanTextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // 3. All Chats section (reference-inspired clean header + filter button)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (pinnedOnlyFilter) "Pinned" else "All chats",
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.Medium
                        ),
                        color = RavanTextMuted,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = { pinnedOnlyFilter = !pinnedOnlyFilter },
                        modifier = Modifier.testTag("sidebar_filter_pinned_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FilterList,
                            contentDescription = if (pinnedOnlyFilter) "Show all chats" else "Filter pinned chats",
                            tint = if (pinnedOnlyFilter) RavanCyan else RavanTextMuted,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                if (generalThreads.isEmpty()) {
                    Text(
                        text = if (pinnedOnlyFilter) "No pinned chats yet." else "No chats yet.",
                        style = MaterialTheme.typography.bodySmall,
                        color = RavanTextMuted,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                    )
                } else {
                    val visibleThreads = if (showAllChats) generalThreads else generalThreads.take(8)
                    visibleThreads.forEach { thread ->
                        val isActiveChat = currentDestination == RavanDestination.CHATS && activeThreadId == thread.id
                        SidebarThreadRow(
                            thread = thread,
                            isActive = isActiveChat,
                            isPinned = thread.id in pinnedIds,
                            onSelect = { onSelectThread(thread.id) },
                            onTogglePin = { onTogglePinThread(thread.id) },
                            onRename = {
                                renameInput = thread.title
                                renamingThread = thread
                            },
                            onDownload = { onDownloadThread(thread) },
                            onDelete = { onDeleteThread(thread.id) }
                        )
                    }
                    if (generalThreads.size > 8) {
                        Text(
                            text = if (showAllChats) "Show fewer" else "Show all ${generalThreads.size} chats",
                            style = MaterialTheme.typography.labelMedium,
                            color = RavanCyan,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(CircleShape)
                                .clickable { showAllChats = !showAllChats }
                                .padding(horizontal = 14.dp, vertical = 10.dp)
                                .testTag("sidebar_toggle_all_chats")
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
            }

            // Visible interactive vertical scrollbar for sidebar
            if (sidebarCanScroll) {
                val scrollbarMetrics by remember {
                    derivedStateOf {
                        val maxScroll = sidebarScrollState.maxValue.toFloat().coerceAtLeast(1f)
                        val contentTotal = maxScroll + trackHeightPx
                        val minThumbPx = with(sidebarDensity) { 40.dp.toPx() }
                        val thumbPx = ((trackHeightPx / contentTotal) * trackHeightPx)
                            .coerceIn(minThumbPx, (trackHeightPx * 0.65f).coerceAtLeast(minThumbPx))
                        val scrollableRange = (trackHeightPx - thumbPx).coerceAtLeast(1f)
                        val fraction = (sidebarScrollState.value.toFloat() / maxScroll).coerceIn(0f, 1f)
                        thumbPx to (fraction * scrollableRange)
                    }
                }
                val (thumbPx, offsetYPx) = scrollbarMetrics
                val thumbDp = with(sidebarDensity) { thumbPx.toDp() }

                Box(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .fillMaxHeight()
                        .width(12.dp)
                        .padding(vertical = 4.dp)
                        .pointerInput(sidebarScrollState.maxValue, trackHeightPx) {
                            detectTapGestures { pos ->
                                val maxScroll = sidebarScrollState.maxValue.toFloat()
                                if (maxScroll > 0f) {
                                    val target = ((pos.y / trackHeightPx) * maxScroll)
                                        .roundToInt()
                                        .coerceIn(0, sidebarScrollState.maxValue)
                                    sidebarScrollScope.launch { sidebarScrollState.animateScrollTo(target) }
                                }
                            }
                        }
                        .pointerInput(sidebarScrollState.maxValue, trackHeightPx) {
                            detectVerticalDragGestures { change, _ ->
                                change.consume()
                                val maxScroll = sidebarScrollState.maxValue.toFloat()
                                if (maxScroll > 0f) {
                                    val target = ((change.position.y / trackHeightPx) * maxScroll)
                                        .roundToInt()
                                        .coerceIn(0, sidebarScrollState.maxValue)
                                    sidebarScrollScope.launch { sidebarScrollState.scrollTo(target) }
                                }
                            }
                        }
                        .testTag("sidebar_scrollbar"),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .width(3.dp)
                            .clip(RoundedCornerShape(50.dp))
                            .background(RavanBorderSubtle.copy(alpha = 0.45f))
                    )
                    Box(
                        modifier = Modifier
                            .offset { IntOffset(0, offsetYPx.roundToInt()) }
                            .width(4.dp)
                            .height(thumbDp)
                            .clip(RoundedCornerShape(50.dp))
                            .background(RavanCyan.copy(alpha = 0.8f))
                    )
                }
            }
        }

        HorizontalDivider(
            color = RavanBorderSubtle.copy(alpha = 0.4f),
            modifier = Modifier.padding(top = 6.dp, bottom = 6.dp, start = 6.dp, end = 6.dp)
        )

        // Clean compact Footer Row (avatar + name/status + optional lock + settings gear)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .clickable { onProfileClick() }
                .padding(start = 6.dp, end = 0.dp, top = 4.dp, bottom = 4.dp)
                .testTag("profile_settings_button"),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RavanAsyncDrawable(
                resId = R.drawable.img_user_avatar_1798264147939,
                contentDescription = "User profile avatar",
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .border(1.dp, RavanCyan.copy(alpha = 0.45f), CircleShape)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = settings.userName,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
                    color = RavanTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(if (settings.onlineModeEnabled) RavanBlueSoft else RavanGreen)
                    )
                    Text(
                        text = if (settings.onlineModeEnabled) "Online" else "Offline Vault",
                        style = MaterialTheme.typography.labelSmall,
                        color = RavanTextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (settings.fingerprintLockEnabled) {
                IconButton(
                    onClick = onLockClick,
                    modifier = Modifier.testTag("lock_app_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = "Lock RAVAN with fingerprint",
                        tint = RavanCyan,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            IconButton(
                onClick = onProfileClick,
                modifier = Modifier.testTag("sidebar_settings_gear_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Settings,
                    contentDescription = "Open settings",
                    tint = RavanTextSecondary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun SidebarSectionHeader(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge.copy(
            fontWeight = FontWeight.Medium
        ),
        color = RavanTextMuted,
        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
    )
}

@Composable
private fun SidebarThreadRow(
    thread: ChatThreadEntity,
    isActive: Boolean,
    isPinned: Boolean,
    onSelect: () -> Unit,
    onTogglePin: () -> Unit,
    onRename: () -> Unit,
    onDownload: () -> Unit,
    onDelete: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(CircleShape)
            .background(if (isActive) RavanSurfaceElevated else Color.Transparent)
            .clickable { onSelect() }
            .padding(start = 14.dp, end = 0.dp)
            .testTag("sidebar_thread_${thread.id}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (isPinned) {
            Icon(
                imageVector = Icons.Rounded.PushPin,
                contentDescription = "Pinned chat",
                tint = RavanCyan,
                modifier = Modifier.size(14.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
        }
        Text(
            text = thread.title,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontWeight = if (isActive || isPinned) FontWeight.SemiBold else FontWeight.Normal
            ),
            color = if (isActive) RavanTextPrimary else RavanTextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Box {
            IconButton(
                onClick = { menuExpanded = true },
                modifier = Modifier.testTag("sidebar_thread_menu_${thread.id}")
            ) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = "Chat actions for ${thread.title}",
                    tint = if (isActive) RavanCyan else RavanTextMuted,
                    modifier = Modifier.size(18.dp)
                )
            }
            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false },
                containerColor = RavanSurfaceElevated
            ) {
                DropdownMenuItem(
                    text = {
                        Text(
                            text = if (isPinned) "Unpin" else "Pin",
                            color = RavanTextPrimary
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.PushPin,
                            contentDescription = null,
                            tint = RavanCyan,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    onClick = {
                        menuExpanded = false
                        onTogglePin()
                    },
                    modifier = Modifier.testTag("sidebar_pin_thread_${thread.id}")
                )
                DropdownMenuItem(
                    text = { Text("Rename", color = RavanTextPrimary) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = null,
                            tint = RavanBlueSoft,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    onClick = {
                        menuExpanded = false
                        onRename()
                    },
                    modifier = Modifier.testTag("sidebar_rename_thread_${thread.id}")
                )
                DropdownMenuItem(
                    text = { Text("Download (.txt)", color = RavanTextPrimary) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = null,
                            tint = RavanGreen,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    onClick = {
                        menuExpanded = false
                        onDownload()
                    },
                    modifier = Modifier.testTag("sidebar_download_thread_${thread.id}")
                )
                HorizontalDivider(color = RavanBorderSubtle.copy(alpha = 0.5f))
                DropdownMenuItem(
                    text = { Text("Delete", color = RavanRed) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = null,
                            tint = RavanRed,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    onClick = {
                        menuExpanded = false
                        onDelete()
                    },
                    modifier = Modifier.testTag("sidebar_delete_thread_${thread.id}")
                )
            }
        }
    }
}

@Composable
private fun SidebarNavItem(
    dest: RavanDestination,
    selected: Boolean,
    badgeCount: Int,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(CircleShape)
            .background(if (selected) RavanBlue.copy(alpha = 0.22f) else Color.Transparent)
            .clickable { onClick() }
            .padding(horizontal = 14.dp)
            .testTag("nav_${dest.route}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Icon(
            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
            contentDescription = null,
            tint = if (selected) RavanCyan else RavanTextSecondary,
            modifier = Modifier.size(20.dp)
        )
        Text(
            text = dest.label,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
            ),
            color = if (selected) RavanTextPrimary else RavanTextSecondary,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (badgeCount > 0) {
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(RavanAmber)
                    .padding(horizontal = 7.dp, vertical = 2.dp)
            ) {
                Text(
                    text = badgeCount.toString(),
                    style = MaterialTheme.typography.labelSmall,
                    color = RavanBgDeep
                )
            }
        }
    }
}

/**
 * Gemini-style compact, RESIZABLE Assistant Panel (Master Rule C).
 * Strictly does NOT show saved chats, memory, or documents without fingerprint unlock.
 * Supports dragging the top handle for height, dragging the bottom-right grip for width + height,
 * and quick S / M / L size presets. Can also launch the matching system overlay over other apps.
 */
@Composable
fun FloatingAssistantPanelOverlay(
    status: RavanStatus,
    wakePhrase: String,
    panelWidthFraction: Float = 0.94f,
    panelHeightDp: Int = 285,
    isSystemOverlayRunning: Boolean = false,
    onResizePanel: (widthFraction: Float, heightDp: Int) -> Unit = { _, _ -> },
    onToggleSystemOverlay: () -> Unit = {},
    onDismiss: () -> Unit,
    onSendText: (String) -> Unit,
    onMicClick: () -> Unit,
    onShareScreenClick: () -> Unit,
    onStopClick: () -> Unit,
    onOpenFullAppClick: () -> Unit
) {
    var input by remember { mutableStateOf("") }
    var liveWidthFrac by remember(panelWidthFraction) { mutableFloatStateOf(panelWidthFraction.coerceIn(0.68f, 1.0f)) }
    var liveHeightDp by remember(panelHeightDp) { mutableFloatStateOf(panelHeightDp.toFloat().coerceIn(220f, 620f)) }
    val density = LocalDensity.current

    fun sendCurrent() {
        if (input.isNotBlank()) {
            onSendText(input)
            input = ""
            onDismiss()
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.55f))
            .clickable { onDismiss() }
            .padding(horizontal = 8.dp, vertical = 12.dp),
        contentAlignment = Alignment.BottomCenter
    ) {
        val maxAvailWidthDp = maxWidth.value.coerceAtLeast(280f)
        val maxAvailHeightDp = (maxHeight.value * 0.80f).coerceAtLeast(260f)
        val minHeightDp = 225f
        val effectiveHeightDp = liveHeightDp.coerceIn(minHeightDp, maxAvailHeightDp)
        val effectiveWidthFrac = liveWidthFrac.coerceIn(0.68f, 1.0f)

        Box(
            modifier = Modifier
                .fillMaxWidth(effectiveWidthFrac)
                .height(effectiveHeightDp.dp)
                .windowInsetsPadding(WindowInsets.navigationBars)
        ) {
            Surface(
                color = RavanBgNavy,
                shape = RoundedCornerShape(24.dp),
                border = BorderStroke(1.2.dp, RavanBorderGlow.copy(alpha = 0.8f)),
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(enabled = false) {}
                    .testTag("floating_assistant_panel")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Top drag handle to resize height smoothly
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(22.dp)
                            .pointerInput(maxAvailHeightDp) {
                                detectVerticalDragGestures(
                                    onVerticalDrag = { _, dragAmount ->
                                        val deltaDp = with(density) { dragAmount.toDp().value }
                                        liveHeightDp = (liveHeightDp - deltaDp).coerceIn(minHeightDp, maxAvailHeightDp)
                                    },
                                    onDragEnd = {
                                        onResizePanel(liveWidthFrac, liveHeightDp.toInt())
                                    }
                                )
                            }
                            .testTag("panel_resize_top_handle"),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .width(46.dp)
                                .height(4.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(RavanCyan.copy(alpha = 0.65f))
                        )
                    }

                    // Header row: title + S / M / L size presets + close
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = RavanCyan,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "RAVAN • \"$wakePhrase\"",
                                style = MaterialTheme.typography.titleSmall,
                                color = RavanTextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            PanelSizePresetChip("S", selected = effectiveHeightDp < 250f) {
                                liveWidthFrac = 0.78f
                                liveHeightDp = 230f
                                onResizePanel(0.78f, 230)
                            }
                            PanelSizePresetChip("M", selected = effectiveHeightDp in 250f..350f) {
                                liveWidthFrac = 0.94f
                                liveHeightDp = 285f
                                onResizePanel(0.94f, 285)
                            }
                            PanelSizePresetChip("L", selected = effectiveHeightDp > 350f) {
                                liveWidthFrac = 1.0f
                                liveHeightDp = 440f.coerceAtMost(maxAvailHeightDp)
                                onResizePanel(1.0f, liveHeightDp.toInt())
                            }
                            IconButton(
                                onClick = onDismiss,
                                modifier = Modifier.testTag("panel_close_button")
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = "Close panel", tint = RavanTextSecondary)
                            }
                        }
                    }

                    // Status badge + Float Over Other Apps button
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        RavanStatusBadge(status = status)
                        Surface(
                            color = if (isSystemOverlayRunning) RavanGreen.copy(alpha = 0.18f) else RavanSurfaceElevated,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(
                                1.dp,
                                if (isSystemOverlayRunning) RavanGreen.copy(alpha = 0.7f) else RavanCyan.copy(alpha = 0.45f)
                            ),
                            onClick = onToggleSystemOverlay,
                            modifier = Modifier.testTag("panel_float_over_apps_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Layers,
                                    contentDescription = "Float panel over other apps",
                                    tint = if (isSystemOverlayRunning) RavanGreen else RavanCyan,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = if (isSystemOverlayRunning) "Overlay ON" else "Float Over Apps",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (isSystemOverlayRunning) RavanGreen else RavanCyan
                                )
                            }
                        }
                    }

                    // Middle scrollable area so taller panels stay clean & private
                    val overlayScroll = rememberScrollState()
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .ravanVerticalScrollbar(overlayScroll)
                            .verticalScroll(overlayScroll),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Locked vault stays protected until unlocked.",
                            style = MaterialTheme.typography.bodySmall,
                            color = RavanTextMuted
                        )
                        if (effectiveHeightDp >= 340f) {
                            Text(
                                text = "Drag edges to resize • Say \"$wakePhrase\" anytime",
                                style = MaterialTheme.typography.labelSmall,
                                color = RavanTextSecondary
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = input,
                            onValueChange = { input = it },
                            placeholder = { Text("Ask RAVAN…", color = RavanTextMuted) },
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                            keyboardActions = KeyboardActions(onSend = { sendCurrent() }),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = RavanBlue,
                                unfocusedBorderColor = RavanBorderSubtle,
                                focusedTextColor = RavanTextPrimary,
                                unfocusedTextColor = RavanTextPrimary,
                                focusedContainerColor = RavanSurface,
                                unfocusedContainerColor = RavanSurface
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .onPreviewKeyEvent { evt ->
                                    if (evt.type == KeyEventType.KeyDown &&
                                        (evt.key == Key.Enter || evt.key == Key.NumPadEnter) &&
                                        !evt.isShiftPressed
                                    ) {
                                        sendCurrent()
                                        true
                                    } else false
                                }
                                .testTag("panel_input_field")
                        )
                        IconButton(
                            onClick = { sendCurrent() },
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(RavanBlue)
                                .testTag("panel_send_button")
                        ) {
                            Icon(Icons.Rounded.Send, contentDescription = "Send", tint = Color.White)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        PanelActionButton(Icons.Rounded.Mic, "Mic", RavanCyan, onMicClick)
                        PanelActionButton(Icons.Rounded.ScreenShare, "Share", RavanBlueSoft, onShareScreenClick)
                        PanelActionButton(Icons.Rounded.Stop, "Stop", RavanRed, onStopClick)
                        PanelActionButton(Icons.Rounded.OpenInFull, "Full App", RavanTextPrimary, onOpenFullAppClick)
                    }
                }
            }

            // Bottom-right diagonal corner grip to resize BOTH width & height
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(32.dp)
                    .pointerInput(maxAvailWidthDp, maxAvailHeightDp) {
                        detectDragGestures(
                            onDrag = { change, dragAmount ->
                                change.consume()
                                val deltaWDp = with(density) { dragAmount.x.toDp().value }
                                val deltaHDp = with(density) { dragAmount.y.toDp().value }
                                liveWidthFrac = (liveWidthFrac + (deltaWDp * 1.4f / maxAvailWidthDp))
                                    .coerceIn(0.68f, 1.0f)
                                liveHeightDp = (liveHeightDp + deltaHDp)
                                    .coerceIn(minHeightDp, maxAvailHeightDp)
                            },
                            onDragEnd = {
                                onResizePanel(liveWidthFrac, liveHeightDp.toInt())
                            }
                        )
                    }
                    .testTag("panel_resize_corner_grip"),
                contentAlignment = Alignment.BottomEnd
            ) {
                Text(
                    text = "◢",
                    color = RavanCyan.copy(alpha = 0.85f),
                    fontSize = 14.sp,
                    modifier = Modifier.padding(end = 5.dp, bottom = 3.dp)
                )
            }
        }
    }
}

@Composable
private fun PanelSizePresetChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        color = if (selected) RavanCyan.copy(alpha = 0.24f) else RavanSurfaceHigh,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, if (selected) RavanCyan else RavanBorderSubtle),
        onClick = onClick,
        modifier = Modifier.testTag("panel_size_${label.lowercase()}")
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = if (selected) RavanCyan else RavanTextSecondary,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
        )
    }
}

@Composable
private fun PanelActionButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Icon(imageVector = icon, contentDescription = label, tint = tint, modifier = Modifier.size(22.dp))
        Spacer(modifier = Modifier.height(4.dp))
        Text(text = label, style = MaterialTheme.typography.labelMedium, color = RavanTextSecondary)
    }
}
