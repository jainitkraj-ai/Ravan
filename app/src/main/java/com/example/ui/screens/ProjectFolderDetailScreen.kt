package com.example.ui.screens

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.NoteAdd
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.GsdAutoRunState
import com.example.core.ProjectFolderFile
import com.example.core.ProjectFolderManager
import com.example.core.SensitiveDataMasker
import com.example.data.ChatThreadEntity
import com.example.data.ProjectEntity
import com.example.ui.components.ravanHorizontalScrollbar
import com.example.ui.components.ravanLazyVerticalScrollbar
import com.example.ui.components.ravanVerticalScrollbar
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.RavanAmber
import com.example.ui.theme.RavanAmberBg
import com.example.ui.theme.RavanBgDeep
import com.example.ui.theme.RavanBlue
import com.example.ui.theme.RavanBorderGlow
import com.example.ui.theme.RavanBorderSubtle
import com.example.ui.theme.RavanCyan
import com.example.ui.theme.RavanRed
import com.example.ui.theme.RavanSurface
import com.example.ui.theme.RavanSurfaceElevated
import com.example.ui.theme.RavanTextMuted
import com.example.ui.theme.RavanTextPrimary
import com.example.ui.theme.RavanTextSecondary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class FolderTab(val label: String) {
    CHATS("Chats"),
    SOURCES("Sources"),
    GSD("GSD")
}

@Composable
fun ProjectFolderDetailScreen(
    project: ProjectEntity,
    projectThreads: List<ChatThreadEntity>,
    folderFiles: List<ProjectFolderFile>,
    linkedFilesError: String? = null,
    gsdBadge: String,
    gsdAutoRunState: GsdAutoRunState = GsdAutoRunState(),
    onBack: () -> Unit,
    onStartChatWithPrompt: (prompt: String, thinkMode: Boolean) -> Unit,
    onOpenThread: (Long) -> Unit,
    onOpenGsd: () -> Unit,
    onRunAutoGsd: () -> Unit = {},
    onStopAutoGsd: () -> Unit = {},
    onAddNote: () -> Unit,
    onImportFile: () -> Unit,
    onDownloadProject: () -> Unit = {},
    onEditProject: () -> Unit,
    onSyncChats: () -> Unit,
    onDeleteProject: () -> Unit,
    onPreviewFile: (ProjectFolderFile) -> Unit,
    onDeleteFile: (ProjectFolderFile) -> Unit,
    onDictateIntoPrompt: ((String) -> Unit) -> Unit = {},
    modifier: Modifier = Modifier
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    var promptDraft by remember(project.id) { mutableStateOf("") }
    var thinkMode by remember(project.id) { mutableStateOf(false) }
    var activeTab by remember(project.id) { mutableStateOf(FolderTab.CHATS) }
    var showOverflow by remember { mutableStateOf(false) }
    var showPlusMenu by remember { mutableStateOf(false) }

    val chatsListState = rememberLazyListState()
    val sourcesListState = rememberLazyListState()
    val gsdScrollState = rememberScrollState()
    val tabsScrollState = rememberScrollState()

    fun shareProjectSummary() {
        val raw = buildString {
            appendLine("# ${project.name}")
            if (project.goal.isNotBlank()) appendLine("Goal: ${project.goal}")
            if (project.decisions.isNotBlank()) appendLine("Decisions: ${project.decisions}")
            if (project.builtSoFar.isNotBlank()) appendLine("Built so far: ${project.builtSoFar}")
            if (project.nextSteps.isNotBlank()) appendLine("Next steps: ${project.nextSteps}")
            appendLine("Chats: ${projectThreads.size} • Sources: ${folderFiles.size}")
        }
        val safe = SensitiveDataMasker.mask(raw).sanitizedText
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, project.name)
            putExtra(Intent.EXTRA_TEXT, safe)
        }
        runCatching { context.startActivity(Intent.createChooser(shareIntent, "Share ${project.name}")) }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(RavanBgDeep)
            .windowInsetsPadding(WindowInsets.statusBars)
            .navigationBarsPadding()
            .imePadding()
    ) {
        // Minimal mobile header matching reference layout in RAVAN dark palette
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("project_folder_back_button")) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back to Projects",
                    tint = RavanTextPrimary
                )
            }
            Icon(
                imageVector = Icons.Rounded.Folder,
                contentDescription = "Project folder",
                tint = RavanCyan,
                modifier = Modifier.size(24.dp)
            )
            Spacer(modifier = Modifier.size(4.dp))
            Text(
                text = project.name,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                color = RavanTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )

            OutlinedButton(
                onClick = { shareProjectSummary() },
                shape = CircleShape,
                border = BorderStroke(1.dp, RavanBorderSubtle),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                modifier = Modifier.height(48.dp).testTag("project_folder_share_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.IosShare,
                    contentDescription = "Share project summary",
                    tint = RavanTextPrimary,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.size(6.dp))
                Text("Share", color = RavanTextPrimary, style = MaterialTheme.typography.labelLarge)
            }

            Box {
                Surface(
                    color = RavanSurface,
                    shape = CircleShape,
                    border = BorderStroke(1.dp, RavanBorderSubtle),
                    onClick = { showOverflow = true },
                    modifier = Modifier.size(48.dp).testTag("project_folder_more_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.MoreHoriz,
                            contentDescription = "More project options",
                            tint = RavanTextPrimary
                        )
                    }
                }
                DropdownMenu(
                    expanded = showOverflow,
                    onDismissRequest = { showOverflow = false },
                    containerColor = RavanSurfaceElevated
                ) {
                    DropdownMenuItem(
                        text = { Text("Edit Details", color = RavanTextPrimary) },
                        leadingIcon = { Icon(Icons.Rounded.Edit, null, tint = RavanCyan) },
                        onClick = { showOverflow = false; onEditProject() }
                    )
                    DropdownMenuItem(
                        text = { Text("Open GSD Flow", color = RavanTextPrimary) },
                        leadingIcon = { Icon(Icons.Rounded.RocketLaunch, null, tint = RavanCyan) },
                        onClick = { showOverflow = false; onOpenGsd() }
                    )
                    DropdownMenuItem(
                        text = { Text("Add Note", color = RavanTextPrimary) },
                        leadingIcon = { Icon(Icons.Rounded.NoteAdd, null, tint = RavanCyan) },
                        onClick = { showOverflow = false; onAddNote() }
                    )
                    DropdownMenuItem(
                        text = { Text("Link File (no copy)", color = RavanTextPrimary) },
                        leadingIcon = { Icon(Icons.Rounded.Link, null, tint = RavanCyan) },
                        onClick = { showOverflow = false; onImportFile() }
                    )
                    DropdownMenuItem(
                        text = { Text("Download Project (.zip)", color = RavanTextPrimary) },
                        leadingIcon = { Icon(Icons.Rounded.Download, null, tint = RavanCyan) },
                        onClick = { showOverflow = false; onDownloadProject() }
                    )
                    DropdownMenuItem(
                        text = { Text("Sync Chats", color = RavanTextPrimary) },
                        leadingIcon = { Icon(Icons.Rounded.Refresh, null, tint = RavanTextSecondary) },
                        onClick = { showOverflow = false; onSyncChats() }
                    )
                    HorizontalDivider(color = RavanBorderSubtle)
                    DropdownMenuItem(
                        text = { Text("Delete Project", color = RavanRed) },
                        leadingIcon = { Icon(Icons.Rounded.DeleteOutline, null, tint = RavanRed) },
                        onClick = { showOverflow = false; onDeleteProject() }
                    )
                }
            }
        }

        // Pill-shaped composer bar matching reference layout
        Surface(
            color = RavanSurface,
            shape = RoundedCornerShape(30.dp),
            border = BorderStroke(1.dp, RavanBorderGlow.copy(alpha = 0.45f)),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp)
                .testTag("project_folder_composer")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 4.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box {
                    IconButton(
                        onClick = { showPlusMenu = true },
                        modifier = Modifier.testTag("project_composer_add_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = "Add note or import file",
                            tint = RavanTextPrimary
                        )
                    }
                    DropdownMenu(
                        expanded = showPlusMenu,
                        onDismissRequest = { showPlusMenu = false },
                        containerColor = RavanSurfaceElevated
                    ) {
                        DropdownMenuItem(
                            text = { Text("Add Note to Folder", color = RavanTextPrimary) },
                            leadingIcon = { Icon(Icons.Rounded.NoteAdd, null, tint = RavanCyan) },
                            onClick = { showPlusMenu = false; onAddNote() }
                        )
                        DropdownMenuItem(
                            text = { Text("Link File (no copy)", color = RavanTextPrimary) },
                            leadingIcon = { Icon(Icons.Rounded.Link, null, tint = RavanCyan) },
                            onClick = { showPlusMenu = false; onImportFile() }
                        )
                        DropdownMenuItem(
                            text = { Text("Open GSD 5-Step Flow", color = RavanTextPrimary) },
                            leadingIcon = { Icon(Icons.Rounded.RocketLaunch, null, tint = RavanCyan) },
                            onClick = { showPlusMenu = false; onOpenGsd() }
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 2.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (promptDraft.isEmpty()) {
                        Text(
                            text = "New chat in ${project.name}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = RavanTextMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    BasicTextField(
                        value = promptDraft,
                        onValueChange = { promptDraft = it },
                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = RavanTextPrimary),
                        cursorBrush = SolidColor(RavanCyan),
                        maxLines = 3,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("project_composer_input")
                    )
                }

                // Think / Plan toggle (compact icon pill on narrow mobile widths)
                IconButton(
                    onClick = { thinkMode = !thinkMode },
                    modifier = Modifier.testTag("project_composer_think_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Psychology,
                        contentDescription = if (thinkMode) "Plan mode active" else "Enable Plan mode",
                        tint = if (thinkMode) RavanCyan else RavanTextMuted,
                        modifier = Modifier.size(21.dp)
                    )
                }

                IconButton(
                    onClick = {
                        onDictateIntoPrompt { spoken ->
                            if (spoken.isNotBlank()) {
                                promptDraft = if (promptDraft.isBlank()) spoken else "$promptDraft $spoken"
                            }
                        }
                    },
                    modifier = Modifier.testTag("project_composer_mic_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Mic,
                        contentDescription = "Dictate into project chat",
                        tint = RavanTextSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable {
                            val text = promptDraft.trim()
                            promptDraft = ""
                            onStartChatWithPrompt(text, thinkMode)
                        }
                        .testTag("project_composer_send_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(RavanBlue),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (promptDraft.isBlank()) Icons.Rounded.GraphicEq else Icons.AutoMirrored.Rounded.Send,
                            contentDescription = if (promptDraft.isBlank()) "Start chat in project" else "Send message in project",
                            tint = Color.White,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
            }
        }

        // Segmented Pill Tabs: Chats | Sources | GSD
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .ravanHorizontalScrollbar(tabsScrollState)
                .horizontalScroll(tabsScrollState)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FolderTab.entries.forEach { tab ->
                val selected = activeTab == tab
                val label = when (tab) {
                    FolderTab.CHATS -> if (projectThreads.isNotEmpty()) "Chats" else "Chats"
                    FolderTab.SOURCES -> if (folderFiles.isNotEmpty()) "Sources (${folderFiles.size})" else "Sources"
                    FolderTab.GSD -> "GSD"
                }
                Surface(
                    color = if (selected) RavanSurfaceElevated else Color.Transparent,
                    shape = CircleShape,
                    border = if (selected) BorderStroke(1.dp, RavanBorderSubtle) else null,
                    onClick = { activeTab = tab },
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("project_tab_${tab.name.lowercase()}")
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 18.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                            ),
                            color = if (selected) RavanTextPrimary else RavanTextSecondary
                        )
                    }
                }
            }
        }

        // Active Tab Body with visible scrollbar
        when (activeTab) {
            FolderTab.CHATS -> {
                LazyColumn(
                    state = chatsListState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .ravanLazyVerticalScrollbar(chatsListState),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)
                ) {
                    if (projectThreads.isEmpty()) {
                        item {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 40.dp, horizontal = 16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Rounded.Chat,
                                    contentDescription = null,
                                    tint = RavanTextMuted,
                                    modifier = Modifier.size(34.dp)
                                )
                                Text(
                                    "No chats in ${project.name} yet",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = RavanTextPrimary
                                )
                                Text(
                                    "Type a message in the bar above to start your first project chat.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = RavanTextMuted
                                )
                            }
                        }
                    } else {
                        items(
                            items = projectThreads.sortedByDescending { it.updatedAt },
                            key = { it.id }
                        ) { thread ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onOpenThread(thread.id) }
                                    .padding(vertical = 14.dp, horizontal = 4.dp)
                                    .testTag("project_thread_row_${thread.id}")
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(end = 12.dp),
                                        verticalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Text(
                                            text = thread.title,
                                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                                            color = RavanTextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = if (thread.title.contains("Branch", ignoreCase = true)) {
                                                "Branched conversation"
                                            } else {
                                                "Tap to open chat"
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = RavanTextSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Text(
                                        text = formatShortDate(thread.updatedAt),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = RavanTextMuted
                                    )
                                }
                            }
                            HorizontalDivider(color = RavanBorderSubtle.copy(alpha = 0.6f))
                        }
                    }
                    item { Spacer(modifier = Modifier.height(24.dp)) }
                }
            }

            FolderTab.SOURCES -> {
                LazyColumn(
                    state = sourcesListState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .ravanLazyVerticalScrollbar(sourcesListState),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = onAddNote,
                                    shape = CircleShape,
                                    border = BorderStroke(1.dp, RavanCyan.copy(alpha = 0.55f)),
                                    modifier = Modifier.weight(1f).height(48.dp).testTag("sources_add_note_button")
                                ) {
                                    Icon(Icons.Rounded.NoteAdd, null, tint = RavanCyan, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.size(6.dp))
                                    Text("Add Note", color = RavanCyan)
                                }
                                OutlinedButton(
                                    onClick = onImportFile,
                                    shape = CircleShape,
                                    border = BorderStroke(1.dp, RavanCyan.copy(alpha = 0.4f)),
                                    modifier = Modifier.weight(1f).height(48.dp).testTag("sources_import_file_button")
                                ) {
                                    Icon(Icons.Rounded.Link, null, tint = RavanTextPrimary, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.size(6.dp))
                                    Text("Link File", color = RavanTextPrimary)
                                }
                            }
                            OutlinedButton(
                                onClick = onDownloadProject,
                                shape = CircleShape,
                                border = BorderStroke(1.dp, RavanBorderSubtle),
                                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("sources_download_project_button")
                            ) {
                                Icon(Icons.Rounded.Download, null, tint = RavanCyan, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.size(6.dp))
                                Text("Download Project (.zip)", color = RavanTextPrimary)
                            }
                            Text(
                                text = "Linked files stay on your device (no copy, no size limit). ZIP export includes notes, chats, GSD files, and a list of linked addresses.",
                                style = MaterialTheme.typography.labelSmall,
                                color = RavanTextMuted,
                                modifier = Modifier.padding(horizontal = 4.dp)
                            )
                        }
                    }
                    if (linkedFilesError != null) {
                        item {
                            Surface(
                                color = RavanAmberBg,
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, RavanAmber.copy(alpha = 0.6f)),
                                modifier = Modifier.fillMaxWidth().testTag("linked_files_error_banner")
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                                    verticalAlignment = Alignment.Top,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.LinkOff,
                                        contentDescription = "Linked files unreadable",
                                        tint = RavanAmber,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            text = "Linked files couldn't be read",
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                            color = RavanAmber
                                        )
                                        Text(
                                            text = linkedFilesError,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = RavanTextPrimary
                                        )
                                    }
                                }
                            }
                        }
                    }
                    item {
                        Text(
                            text = ProjectFolderManager.displayFolderPath(project.name),
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                            color = RavanTextMuted,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                        )
                    }
                    items(folderFiles, key = { it.relativePath }) { file ->
                        Surface(
                            color = RavanSurface,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(
                                1.dp,
                                if (file.isLinked) RavanCyan.copy(alpha = 0.4f) else RavanBorderSubtle
                            ),
                            onClick = { onPreviewFile(file) },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = if (file.isLinked) Icons.Rounded.Link else Icons.Rounded.Description,
                                    contentDescription = if (file.isLinked) "Linked on-device file" else "Stored file",
                                    tint = if (file.isLinked || file.folderGroup == "GSD State") RavanCyan else RavanTextSecondary,
                                    modifier = Modifier.size(19.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = file.name,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                        color = RavanTextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val sizeLabel = ProjectFolderManager.formatByteSize(file.sizeBytes)
                                    val meta = if (file.isLinked) {
                                        val access = if (file.isPersistent) "Device link" else "Temp link"
                                        "$access • $sizeLabel • No copy"
                                    } else {
                                        "${file.folderGroup} • $sizeLabel"
                                    }
                                    Text(
                                        text = meta,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (file.isLinked) RavanCyan.copy(alpha = 0.85f) else RavanTextMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (file.name != "project_details.md") {
                                    IconButton(onClick = { onDeleteFile(file) }) {
                                        Icon(
                                            imageVector = if (file.isLinked) Icons.Rounded.LinkOff else Icons.Rounded.DeleteOutline,
                                            contentDescription = if (file.isLinked) "Unlink ${file.name}" else "Delete ${file.name}",
                                            tint = RavanTextMuted,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                    item { Spacer(modifier = Modifier.height(24.dp)) }
                }
            }

            FolderTab.GSD -> {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .ravanVerticalScrollbar(gsdScrollState)
                        .verticalScroll(gsdScrollState)
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        color = RavanSurface,
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(1.dp, RavanBorderGlow.copy(alpha = 0.45f)),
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
                                Text(
                                    "Offline GSD Core",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = RavanTextPrimary
                                )
                                Text(
                                    gsdBadge,
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                    color = RavanCyan
                                )
                            }
                            Text(
                                "Run the 5-step loop (Discuss → Plan → Execute → Verify → Ship) with saved Markdown state files and compact .gguf context packets.",
                                style = MaterialTheme.typography.bodySmall,
                                color = RavanTextSecondary
                            )
                            if (project.goal.isNotBlank()) {
                                Text(
                                    "Goal: ${project.goal}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = RavanTextPrimary
                                )
                            }
                            val isAutoRunningHere = gsdAutoRunState.isRunning && gsdAutoRunState.projectId == project.id
                            if (isAutoRunningHere) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        color = RavanCyan,
                                        strokeWidth = 2.dp
                                    )
                                    Text(
                                        gsdAutoRunState.statusMessage.ifBlank { "Running Auto-GSD…" },
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                        color = RavanCyan
                                    )
                                }
                                Button(
                                    onClick = onStopAutoGsd,
                                    colors = ButtonDefaults.buttonColors(containerColor = RavanRed),
                                    shape = CircleShape,
                                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("folder_tab_stop_auto_gsd_button")
                                ) {
                                    Icon(Icons.Rounded.Stop, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.size(8.dp))
                                    Text("Stop Auto-GSD", color = Color.White, fontWeight = FontWeight.SemiBold)
                                }
                            } else {
                                if (gsdAutoRunState.projectId == project.id && gsdAutoRunState.summary.isNotBlank()) {
                                    Text(
                                        gsdAutoRunState.summary,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = RavanCyan
                                    )
                                }
                                Button(
                                    onClick = onRunAutoGsd,
                                    enabled = !gsdAutoRunState.isRunning,
                                    colors = ButtonDefaults.buttonColors(containerColor = RavanCyan),
                                    shape = CircleShape,
                                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("folder_tab_run_auto_gsd_button")
                                ) {
                                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = RavanBgDeep, modifier = Modifier.size(20.dp))
                                    Spacer(modifier = Modifier.size(8.dp))
                                    Text("Run GSD Automatically", color = RavanBgDeep, fontWeight = FontWeight.SemiBold)
                                }
                            }
                            OutlinedButton(
                                onClick = onOpenGsd,
                                border = BorderStroke(1.dp, RavanCyan.copy(alpha = 0.55f)),
                                shape = CircleShape,
                                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("folder_tab_open_gsd_button")
                            ) {
                                Icon(Icons.Rounded.RocketLaunch, contentDescription = null, tint = RavanCyan, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.size(8.dp))
                                Text("Open 5-Step GSD Flow", color = RavanCyan, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(24.dp))
                }
            }
        }
    }
}

private fun formatShortDate(millis: Long): String {
    if (millis <= 0L) return ""
    val fmt = SimpleDateFormat("MMM d", Locale.getDefault())
    return fmt.format(Date(millis))
}
