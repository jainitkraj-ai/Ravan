package com.example.ui.screens

import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.NoteAdd
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.ProjectFolderFile
import com.example.core.ProjectFolderManager
import com.example.core.RavanStatus
import com.example.data.ChatThreadEntity
import com.example.data.ProjectEntity
import com.example.data.ProjectProposalEntity
import com.example.ui.components.RavanTopBar
import com.example.ui.theme.RavanAmber
import com.example.ui.theme.RavanAmberBg
import com.example.ui.theme.RavanBgDeep
import com.example.ui.theme.RavanBlue
import com.example.ui.theme.RavanBlueSoft
import com.example.ui.theme.RavanBorderSubtle
import com.example.ui.theme.RavanCyan
import com.example.ui.theme.RavanGreen
import com.example.ui.theme.RavanSurface
import com.example.ui.theme.RavanSurfaceElevated
import com.example.ui.theme.RavanSurfaceHigh
import com.example.ui.theme.RavanTextMuted
import com.example.ui.theme.RavanTextPrimary
import com.example.ui.theme.RavanTextSecondary

@Composable
fun ProjectsScreen(
    status: RavanStatus,
    projects: List<ProjectEntity>,
    threads: List<ChatThreadEntity> = emptyList(),
    proposals: List<ProjectProposalEntity>,
    filesVersion: Int = 0,
    showMenuButton: Boolean,
    onMenuClick: () -> Unit,
    onSearchClick: () -> Unit,
    onCreateProject: (name: String, goal: String, decisions: String, nextSteps: String) -> Unit,
    onUpdateProject: (ProjectEntity) -> Unit,
    onRebuildProject: (ProjectEntity) -> Unit,
    onDeleteProject: (Long) -> Unit,
    onOpenProjectChat: (project: ProjectEntity, existingThreadId: Long?) -> Unit = { _, _ -> },
    onListProjectFiles: (ProjectEntity) -> List<ProjectFolderFile> = { emptyList() },
    onReadProjectFile: (ProjectEntity, String) -> String = { _, _ -> "" },
    onSaveProjectNote: (project: ProjectEntity, title: String, content: String) -> Unit = { _, _, _ -> },
    onImportProjectFile: (project: ProjectEntity, uri: Uri, displayName: String) -> Unit = { _, _, _ -> },
    onDeleteProjectFile: (project: ProjectEntity, relativePath: String) -> Unit = { _, _ -> },
    onApproveProposal: (ProjectProposalEntity) -> Unit,
    onRejectProposal: (Long) -> Unit,
    onBeforeSystemPicker: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var showCreateDialog by remember { mutableStateOf(false) }
    var editingProject by remember { mutableStateOf<ProjectEntity?>(null) }
    var openFolderProject by remember { mutableStateOf<ProjectEntity?>(null) }
    var addNoteProject by remember { mutableStateOf<ProjectEntity?>(null) }
    var previewFile by remember { mutableStateOf<Triple<ProjectEntity, String, String>?>(null) }
    var importTargetProject by remember { mutableStateOf<ProjectEntity?>(null) }

    fun resolveDisplayName(uri: Uri): String {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull()?.takeIf { it.isNotBlank() } ?: uri.lastPathSegment ?: "project_file"
    }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        val target = importTargetProject
        importTargetProject = null
        if (uri != null && target != null) {
            onImportProjectFile(target, uri, resolveDisplayName(uri))
        }
    }

    Scaffold(
        containerColor = RavanBgDeep,
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showCreateDialog = true },
                containerColor = RavanBlue,
                contentColor = Color.White,
                modifier = Modifier.testTag("add_project_fab")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Create project folder")
            }
        },
        modifier = modifier
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = innerPadding.calculateBottomPadding())
        ) {
            RavanTopBar(
                title = "Projects & Folders",
                showMenu = showMenuButton,
                onMenuClick = onMenuClick,
                onSearchClick = onSearchClick,
                status = status
            )

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp),
                contentPadding = PaddingValues(top = 8.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (proposals.isNotEmpty()) {
                    item {
                        Text(
                            text = "Proposed Note Updates (Approval Required)",
                            style = MaterialTheme.typography.titleMedium,
                            color = RavanAmber
                        )
                    }
                    items(proposals, key = { it.id }) { prop ->
                        Surface(
                            color = RavanAmberBg,
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, RavanAmber.copy(alpha = 0.5f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("Field: ${prop.fieldName}", style = MaterialTheme.typography.labelLarge, color = RavanAmber)
                                Text(prop.proposedText, style = MaterialTheme.typography.bodyMedium, color = RavanTextPrimary)
                                Text(prop.reason, style = MaterialTheme.typography.bodySmall, color = RavanTextSecondary)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = { onApproveProposal(prop) },
                                        colors = ButtonDefaults.buttonColors(containerColor = RavanGreen),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Rounded.Check, null, modifier = Modifier.size(16.dp), tint = RavanBgDeep)
                                        Spacer(modifier = Modifier.size(4.dp))
                                        Text("Approve", color = RavanBgDeep)
                                    }
                                    OutlinedButton(
                                        onClick = { onRejectProposal(prop.id) },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Rounded.Close, null, modifier = Modifier.size(16.dp), tint = RavanTextSecondary)
                                        Spacer(modifier = Modifier.size(4.dp))
                                        Text("Reject", color = RavanTextSecondary)
                                    }
                                }
                            }
                        }
                    }
                }

                if (projects.isEmpty()) {
                    item {
                        Surface(
                            color = RavanSurface,
                            shape = RoundedCornerShape(20.dp),
                            border = BorderStroke(1.dp, RavanBorderSubtle),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 18.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Rounded.Folder, null, tint = RavanCyan, modifier = Modifier.size(38.dp))
                                Text("No project folders yet", style = MaterialTheme.typography.titleLarge, color = RavanTextPrimary)
                                Text(
                                    "Organize notes, files, and chats inside dedicated project folders.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = RavanTextSecondary
                                )
                                Button(
                                    onClick = { showCreateDialog = true },
                                    colors = ButtonDefaults.buttonColors(containerColor = RavanBlue),
                                    modifier = Modifier.padding(top = 6.dp).testTag("empty_create_project_button")
                                ) {
                                    Icon(Icons.Rounded.Add, null, tint = Color.White, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.size(6.dp))
                                    Text("Create Project Folder", color = Color.White)
                                }
                            }
                        }
                    }
                }

                items(projects, key = { it.id }) { proj ->
                    val projectFiles = remember(proj.id, proj.name, proj.updatedAt, filesVersion) {
                        onListProjectFiles(proj)
                    }
                    val projectThreads = remember(threads, proj.id) {
                        threads.filter { it.projectId == proj.id }
                    }
                    Surface(
                        color = RavanSurface,
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(1.dp, RavanBorderSubtle),
                        modifier = Modifier.fillMaxWidth().testTag("project_card_${proj.id}")
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        Icons.Rounded.Folder,
                                        contentDescription = "Project folder",
                                        tint = RavanCyan,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = proj.name,
                                            style = MaterialTheme.typography.titleLarge,
                                            color = RavanCyan,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${ProjectFolderManager.displayFolderPath(proj.name)} • ${projectFiles.size} file(s) • ${projectThreads.size} chat(s)",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = RavanTextMuted,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                Row {
                                    IconButton(onClick = { editingProject = proj }) {
                                        Icon(Icons.Rounded.Edit, contentDescription = "Edit project", tint = RavanCyan)
                                    }
                                    IconButton(onClick = { onDeleteProject(proj.id) }) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete project", tint = RavanTextMuted)
                                    }
                                }
                            }

                            if (proj.goal.isNotBlank()) ProjectField("Goal", proj.goal)
                            if (proj.decisions.isNotBlank()) ProjectField("Decisions", proj.decisions)
                            if (proj.builtSoFar.isNotBlank()) ProjectField("Built so far", proj.builtSoFar)
                            ProjectField("Status", proj.status)
                            if (proj.nextSteps.isNotBlank()) ProjectField("Next steps", proj.nextSteps)

                            Spacer(modifier = Modifier.height(2.dp))

                            // Primary workspace actions: Open Chat + Open Folder
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = {
                                        val latestThreadId = projectThreads.maxByOrNull { it.updatedAt }?.id
                                        onOpenProjectChat(proj, latestThreadId)
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = RavanCyan),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f).testTag("open_project_chat_${proj.id}")
                                ) {
                                    Icon(
                                        Icons.AutoMirrored.Rounded.Chat,
                                        contentDescription = "Chat inside project",
                                        modifier = Modifier.size(16.dp),
                                        tint = RavanBgDeep
                                    )
                                    Spacer(modifier = Modifier.size(6.dp))
                                    Text(
                                        if (projectThreads.isEmpty()) "Start Chat" else "Open Chat",
                                        color = RavanBgDeep,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                OutlinedButton(
                                    onClick = { openFolderProject = proj },
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, RavanCyan.copy(alpha = 0.6f)),
                                    modifier = Modifier.weight(1f).testTag("open_project_folder_${proj.id}")
                                ) {
                                    Icon(
                                        Icons.Rounded.FolderOpen,
                                        contentDescription = "Open project folder",
                                        modifier = Modifier.size(16.dp),
                                        tint = RavanCyan
                                    )
                                    Spacer(modifier = Modifier.size(6.dp))
                                    Text("Open Folder", color = RavanCyan)
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { addNoteProject = proj },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f).testTag("add_project_note_${proj.id}")
                                ) {
                                    Icon(Icons.Rounded.NoteAdd, null, modifier = Modifier.size(15.dp), tint = RavanBlueSoft)
                                    Spacer(modifier = Modifier.size(5.dp))
                                    Text("Add Note", color = RavanBlueSoft)
                                }
                                OutlinedButton(
                                    onClick = { onRebuildProject(proj) },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f).testTag("rebuild_project_button")
                                ) {
                                    Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(15.dp), tint = RavanTextSecondary)
                                    Spacer(modifier = Modifier.size(5.dp))
                                    Text("Sync Chats", color = RavanTextSecondary)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Folder Workspace Dialog (browse files, notes, import files, and project chats)
    openFolderProject?.let { proj ->
        val folderFiles = remember(proj.id, proj.name, proj.updatedAt, filesVersion) {
            onListProjectFiles(proj)
        }
        val projectThreads = remember(threads, proj.id) {
            threads.filter { it.projectId == proj.id }
        }

        AlertDialog(
            onDismissRequest = { openFolderProject = null },
            containerColor = RavanSurfaceElevated,
            title = {
                Column {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.FolderOpen, contentDescription = null, tint = RavanCyan)
                        Text(proj.name, color = RavanTextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Text(
                        text = ProjectFolderManager.displayFolderPath(proj.name),
                        style = MaterialTheme.typography.labelSmall,
                        color = RavanCyan
                    )
                }
            },
            text = {
                Column(
                    modifier = Modifier.height(340.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Quick actions inside folder
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedButton(
                            onClick = { addNoteProject = proj },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.NoteAdd, null, modifier = Modifier.size(15.dp), tint = RavanCyan)
                            Spacer(modifier = Modifier.size(4.dp))
                            Text("Note", color = RavanCyan)
                        }
                        OutlinedButton(
                            onClick = {
                                importTargetProject = proj
                                onBeforeSystemPicker()
                                filePicker.launch(arrayOf("*/*"))
                            },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.AttachFile, null, modifier = Modifier.size(15.dp), tint = RavanBlueSoft)
                            Spacer(modifier = Modifier.size(4.dp))
                            Text("Import", color = RavanBlueSoft)
                        }
                        Button(
                            onClick = {
                                openFolderProject = null
                                onOpenProjectChat(proj, null)
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = RavanCyan),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("+ Chat", color = RavanBgDeep, fontWeight = FontWeight.SemiBold)
                        }
                    }

                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        item {
                            Text(
                                "Project Chats (${projectThreads.size})",
                                style = MaterialTheme.typography.labelMedium,
                                color = RavanCyan
                            )
                        }
                        if (projectThreads.isEmpty()) {
                            item {
                                Text(
                                    "No chats in this project yet — tap \"+ Chat\" to start chatting inside this folder.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = RavanTextMuted
                                )
                            }
                        } else {
                            items(projectThreads, key = { "pt_${it.id}" }) { t ->
                                Surface(
                                    color = RavanSurface,
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, RavanBorderSubtle),
                                    onClick = {
                                        openFolderProject = null
                                        onOpenProjectChat(proj, t.id)
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(Icons.AutoMirrored.Rounded.Chat, null, tint = RavanCyan, modifier = Modifier.size(16.dp))
                                        Text(
                                            t.title,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = RavanTextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Text("Open", style = MaterialTheme.typography.labelSmall, color = RavanCyan)
                                    }
                                }
                            }
                        }

                        item {
                            HorizontalDivider(color = RavanBorderSubtle, modifier = Modifier.padding(vertical = 4.dp))
                            Text(
                                "Files Stored in Folder (${folderFiles.size})",
                                style = MaterialTheme.typography.labelMedium,
                                color = RavanCyan
                            )
                        }
                        items(folderFiles, key = { it.relativePath }) { file ->
                            Surface(
                                color = RavanSurfaceHigh,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, RavanBorderSubtle),
                                onClick = {
                                    if (file.isTextReadable) {
                                        val content = onReadProjectFile(proj, file.relativePath)
                                        previewFile = Triple(proj, file.name, content.ifBlank { "(Empty file)" })
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Rounded.Description, null, tint = RavanBlueSoft, modifier = Modifier.size(16.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            file.name,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = RavanTextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            "${file.folderGroup} • ${file.sizeBytes} B",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = RavanTextMuted
                                        )
                                    }
                                    if (file.name != "project_details.md") {
                                        IconButton(onClick = { onDeleteProjectFile(proj, file.relativePath) }) {
                                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete file", tint = RavanTextMuted, modifier = Modifier.size(16.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { openFolderProject = null }) {
                    Text("Close", color = RavanCyan)
                }
            }
        )
    }

    // Add Note directly into Project Folder
    addNoteProject?.let { proj ->
        var noteTitle by remember { mutableStateOf("") }
        var noteBody by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { addNoteProject = null },
            containerColor = RavanSurfaceElevated,
            title = { Text("Save Note to '${proj.name}'", color = RavanTextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Saved into ${ProjectFolderManager.displayFolderPath(proj.name)}notes/",
                        style = MaterialTheme.typography.labelSmall,
                        color = RavanCyan
                    )
                    OutlinedTextField(
                        value = noteTitle,
                        onValueChange = { noteTitle = it },
                        label = { Text("File / note title") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = noteBody,
                        onValueChange = { noteBody = it },
                        label = { Text("Content (secrets auto-masked)") },
                        minLines = 4,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (noteTitle.isNotBlank() && noteBody.isNotBlank()) {
                            onSaveProjectNote(proj, noteTitle, noteBody)
                            addNoteProject = null
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RavanBlue)
                ) { Text("Save to Folder", color = Color.White) }
            },
            dismissButton = {
                TextButton(onClick = { addNoteProject = null }) { Text("Cancel", color = RavanTextSecondary) }
            }
        )
    }

    // Preview text/md/chat file stored in project folder
    previewFile?.let { (proj, fileName, textContent) ->
        AlertDialog(
            onDismissRequest = { previewFile = null },
            containerColor = RavanSurfaceElevated,
            title = { Text("${proj.name} / $fileName", color = RavanCyan, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            text = {
                Column(
                    modifier = Modifier
                        .height(300.dp)
                        .verticalScroll(rememberScrollState())
                        .background(RavanSurface, RoundedCornerShape(12.dp))
                        .padding(12.dp)
                ) {
                    Text(textContent, style = MaterialTheme.typography.bodySmall, color = RavanTextPrimary)
                }
            },
            confirmButton = {
                TextButton(onClick = { previewFile = null }) { Text("Close", color = RavanCyan) }
            }
        )
    }

    if (showCreateDialog) {
        var name by remember { mutableStateOf("") }
        var goal by remember { mutableStateOf("") }
        var decisions by remember { mutableStateOf("") }
        var nextSteps by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            containerColor = RavanSurfaceElevated,
            title = { Text("New Project Folder", color = RavanTextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (name.isNotBlank()) {
                        Text(
                            "Folder: ${ProjectFolderManager.displayFolderPath(name)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = RavanCyan
                        )
                    }
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Project name") }, singleLine = true)
                    OutlinedTextField(value = goal, onValueChange = { goal = it }, label = { Text("Goal") }, maxLines = 3)
                    OutlinedTextField(value = decisions, onValueChange = { decisions = it }, label = { Text("Key decisions (optional)") }, maxLines = 3)
                    OutlinedTextField(value = nextSteps, onValueChange = { nextSteps = it }, label = { Text("Next steps (optional)") }, maxLines = 3)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (name.isNotBlank()) {
                            onCreateProject(name, goal, decisions, nextSteps)
                            showCreateDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RavanBlue)
                ) { Text("Create Folder", color = Color.White) }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) { Text("Cancel", color = RavanTextSecondary) }
            }
        )
    }

    editingProject?.let { proj ->
        var name by remember(proj.id) { mutableStateOf(proj.name) }
        var goal by remember(proj.id) { mutableStateOf(proj.goal) }
        var decisions by remember(proj.id) { mutableStateOf(proj.decisions) }
        var builtSoFar by remember(proj.id) { mutableStateOf(proj.builtSoFar) }
        var statusText by remember(proj.id) { mutableStateOf(proj.status) }
        var nextSteps by remember(proj.id) { mutableStateOf(proj.nextSteps) }

        AlertDialog(
            onDismissRequest = { editingProject = null },
            containerColor = RavanSurfaceElevated,
            title = { Text("Edit Project Folder", color = RavanTextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Project name") }, singleLine = true)
                    OutlinedTextField(value = goal, onValueChange = { goal = it }, label = { Text("Goal") }, maxLines = 2)
                    OutlinedTextField(value = decisions, onValueChange = { decisions = it }, label = { Text("Decisions") }, maxLines = 2)
                    OutlinedTextField(value = builtSoFar, onValueChange = { builtSoFar = it }, label = { Text("Built so far") }, maxLines = 2)
                    OutlinedTextField(value = statusText, onValueChange = { statusText = it }, label = { Text("Status") }, singleLine = true)
                    OutlinedTextField(value = nextSteps, onValueChange = { nextSteps = it }, label = { Text("Next steps") }, maxLines = 2)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (name.isNotBlank()) {
                            onUpdateProject(
                                proj.copy(
                                    name = name.trim(),
                                    goal = goal.trim(),
                                    decisions = decisions.trim(),
                                    builtSoFar = builtSoFar.trim(),
                                    status = statusText.trim().ifBlank { "Active" },
                                    nextSteps = nextSteps.trim()
                                )
                            )
                            editingProject = null
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RavanBlue)
                ) { Text("Save", color = Color.White) }
            },
            dismissButton = {
                TextButton(onClick = { editingProject = null }) { Text("Cancel", color = RavanTextSecondary) }
            }
        )
    }
}

@Composable
private fun ProjectField(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelSmall, color = RavanTextMuted)
        Text(value, style = MaterialTheme.typography.bodyMedium, color = RavanTextPrimary)
    }
}
