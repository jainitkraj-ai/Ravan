package com.example.ui.screens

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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.RavanStatus
import com.example.data.CustomAnswerEntity
import com.example.data.MemoryNoteEntity
import com.example.data.RavanRepository
import com.example.data.RavanSettingsState
import com.example.ui.components.RavanTopBar
import com.example.ui.components.ravanLazyVerticalScrollbar
import com.example.ui.theme.RavanBgDeep
import com.example.ui.theme.RavanBlue
import com.example.ui.theme.RavanBorderSubtle
import com.example.ui.theme.RavanCyan
import com.example.ui.theme.RavanSurface
import com.example.ui.theme.RavanSurfaceElevated
import com.example.ui.theme.RavanTextMuted
import com.example.ui.theme.RavanTextPrimary
import com.example.ui.theme.RavanTextSecondary

@Composable
fun MemoryScreen(
    status: RavanStatus,
    settings: RavanSettingsState,
    repository: RavanRepository,
    notes: List<MemoryNoteEntity>,
    customAnswers: List<CustomAnswerEntity>,
    showMenuButton: Boolean,
    onMenuClick: () -> Unit,
    onSearchClick: () -> Unit,
    onSaveNote: (title: String, content: String, category: String) -> Unit,
    onUpdateNote: (MemoryNoteEntity, String, String) -> Unit,
    onDeleteNote: (Long) -> Unit,
    onUpdateCustomAnswer: (CustomAnswerEntity, String, String) -> Unit,
    onDeleteCustomAnswer: (Long) -> Unit,
    onSetLearnFromVisibleChats: (Boolean) -> Unit,
    initialTab: String = "Notes",
    modifier: Modifier = Modifier
) {
    var selectedTab by remember(initialTab) { mutableStateOf(initialTab) }
    var searchFilter by remember { mutableStateOf("") }
    var showAddDialog by remember { mutableStateOf(false) }
    var editingNote by remember { mutableStateOf<Pair<MemoryNoteEntity, String>?>(null) }
    var editingAnswer by remember { mutableStateOf<Pair<CustomAnswerEntity, String>?>(null) }

    Scaffold(
        containerColor = RavanBgDeep,
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showAddDialog = true },
                containerColor = RavanBlue,
                contentColor = Color.White,
                modifier = Modifier.testTag("add_memory_fab")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Add memory note")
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
                title = "My Memory",
                showMenu = showMenuButton,
                onMenuClick = onMenuClick,
                onSearchClick = onSearchClick,
                status = status
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, top = 4.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(listOf("Notes", "Plans", "Branches", "Custom Answers", "Corrections")) { tab ->
                        FilterChip(
                            selected = selectedTab == tab,
                            onClick = { selectedTab = tab },
                            label = { Text(tab) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = RavanBlue.copy(alpha = 0.28f),
                                selectedLabelColor = RavanCyan
                            ),
                            modifier = Modifier.testTag("memory_tab_${tab.lowercase().replace(" ", "_")}")
                        )
                    }
                }

                // Learning from visible chats toggle (OFF by default in Safe Mode!)
                Surface(
                    color = RavanSurface,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, RavanBorderSubtle),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Learn from visible chats", style = MaterialTheme.typography.titleMedium, color = RavanTextPrimary)
                            Text(
                                "Never saves passwords or OTPs.",
                                style = MaterialTheme.typography.bodySmall,
                                color = RavanTextSecondary
                            )
                        }
                        Switch(
                            checked = settings.learnFromVisibleChats,
                            onCheckedChange = onSetLearnFromVisibleChats,
                            colors = SwitchDefaults.colors(checkedTrackColor = RavanBlue)
                        )
                    }
                }
                OutlinedTextField(
                    value = searchFilter,
                    onValueChange = { searchFilter = it },
                    placeholder = { Text("Search notes & custom answers…", color = RavanTextMuted) },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = "Search memory", tint = RavanCyan) },
                    trailingIcon = {
                        if (searchFilter.isNotEmpty()) {
                            IconButton(onClick = { searchFilter = "" }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Clear search", tint = RavanTextMuted)
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().testTag("memory_search_input")
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            val q = searchFilter.trim().lowercase()
            val decryptedAnswers = remember(customAnswers) {
                customAnswers.map { it to repository.decryptCustomAnswer(it) }
            }
            val decryptedNotes = remember(notes) {
                notes.map { it to repository.decryptNoteContent(it) }
            }

            val memoryListState = rememberLazyListState()
            LazyColumn(
                state = memoryListState,
                modifier = Modifier
                    .fillMaxSize()
                    .ravanLazyVerticalScrollbar(memoryListState)
                    .padding(horizontal = 16.dp),
                contentPadding = PaddingValues(top = 4.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (selectedTab == "Custom Answers") {
                    val filteredAnswers = decryptedAnswers
                        .filter { (ca, body) ->
                            q.isEmpty() || ca.triggerQuery.lowercase().contains(q) || body.lowercase().contains(q)
                        }
                    if (filteredAnswers.isEmpty()) {
                        item {
                            EmptyMemoryCard(
                                if (q.isNotEmpty()) "No custom answers match \"$searchFilter\"."
                                else "No custom answers saved yet. Use Compare mode in Chats to combine and save word-for-word answers."
                            )
                        }
                    }
                    items(filteredAnswers, key = { it.first.id }) { (ca, body) ->
                        Surface(
                            color = RavanSurface,
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, RavanBorderSubtle),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.Top) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(ca.triggerQuery, style = MaterialTheme.typography.titleMedium, color = RavanCyan)
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(body, style = MaterialTheme.typography.bodySmall, color = RavanTextPrimary)
                                }
                                Row {
                                    IconButton(onClick = { editingAnswer = ca to body }) {
                                        Icon(Icons.Rounded.Edit, contentDescription = "Edit custom answer", tint = RavanCyan)
                                    }
                                    IconButton(onClick = { onDeleteCustomAnswer(ca.id) }) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete custom answer", tint = RavanTextMuted)
                                    }
                                }
                            }
                        }
                    }
                } else {
                    val filtered = decryptedNotes
                        .filter { (note, _) ->
                            when (selectedTab) {
                                "Corrections" -> note.category == "correction"
                                "Plans" -> note.category == "plan"
                                "Branches" -> note.category == "branch_summary"
                                else -> note.category != "correction"
                            }
                        }
                        .filter { (note, body) ->
                            q.isEmpty() ||
                                note.title.lowercase().contains(q) ||
                                note.category.lowercase().contains(q) ||
                                body.lowercase().contains(q)
                        }
                    if (filtered.isEmpty()) {
                        item {
                            EmptyMemoryCard(
                                when {
                                    q.isNotEmpty() -> "No memory notes match \"$searchFilter\"."
                                    selectedTab == "Corrections" -> "No corrections saved yet."
                                    selectedTab == "Plans" -> "No saved plans yet. Use Plan mode in a chat to record versioned plans."
                                    selectedTab == "Branches" -> "No branch summaries yet. Tap Branch in any chat to create one."
                                    else -> "Your memory vault is empty. Tap + to add a note."
                                }
                            )
                        }
                    }
                    items(filtered, key = { it.first.id }) { (note, body) ->
                        Surface(
                            color = RavanSurface,
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, RavanBorderSubtle),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.Top) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        "${note.title} • ${note.category}",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = RavanCyan
                                    )
                                    if (note.category == "plan") {
                                        val updateCount = remember(body) {
                                            1 + Regex("---\\s*Update v\\d+").findAll(body).count()
                                        }
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = "$updateCount version(s) preserved (non-destructive history)",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = RavanTextSecondary
                                        )
                                    } else if (note.category == "branch_summary") {
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = "Inherited branch summary • auto-loaded so the chat keeps prior context",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = RavanTextSecondary
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(body, style = MaterialTheme.typography.bodySmall, color = RavanTextPrimary)
                                }
                                Row {
                                    IconButton(onClick = { editingNote = note to body }) {
                                        Icon(Icons.Rounded.Edit, contentDescription = "Edit memory note", tint = RavanCyan)
                                    }
                                    IconButton(onClick = { onDeleteNote(note.id) }) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete memory note", tint = RavanTextMuted)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        var title by remember { mutableStateOf("") }
        var content by remember { mutableStateOf("") }
        var category by remember {
            mutableStateOf(
                when (selectedTab) {
                    "Corrections" -> "correction"
                    "Plans" -> "plan"
                    else -> "fact"
                }
            )
        }

        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            containerColor = RavanSurfaceElevated,
            title = { Text("Add Encrypted Memory", color = RavanTextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Title") }, singleLine = true)
                    OutlinedTextField(value = content, onValueChange = { content = it }, label = { Text("Content (secrets auto-masked)") }, minLines = 3)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(listOf("fact", "plan", "preference", "correction")) { cat ->
                            FilterChip(
                                selected = category == cat,
                                onClick = { category = cat },
                                label = { Text(cat) }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (title.isNotBlank() && content.isNotBlank()) {
                            onSaveNote(title, content, category)
                            showAddDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RavanBlue)
                ) { Text("Save", color = Color.White) }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) { Text("Cancel", color = RavanTextSecondary) }
            }
        )
    }

    editingNote?.let { (note, initialBody) ->
        var title by remember(note.id) { mutableStateOf(note.title) }
        var content by remember(note.id) { mutableStateOf(initialBody) }

        AlertDialog(
            onDismissRequest = { editingNote = null },
            containerColor = RavanSurfaceElevated,
            title = { Text("Edit Memory Note", color = RavanTextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Title") }, singleLine = true)
                    OutlinedTextField(value = content, onValueChange = { content = it }, label = { Text("Content (secrets auto-masked)") }, minLines = 3)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (title.isNotBlank() && content.isNotBlank()) {
                            onUpdateNote(note, title.trim(), content.trim())
                            editingNote = null
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RavanBlue)
                ) { Text("Save", color = Color.White) }
            },
            dismissButton = {
                TextButton(onClick = { editingNote = null }) { Text("Cancel", color = RavanTextSecondary) }
            }
        )
    }

    editingAnswer?.let { (answer, initialBody) ->
        var query by remember(answer.id) { mutableStateOf(answer.triggerQuery) }
        var body by remember(answer.id) { mutableStateOf(initialBody) }

        AlertDialog(
            onDismissRequest = { editingAnswer = null },
            containerColor = RavanSurfaceElevated,
            title = { Text("Edit Custom Answer", color = RavanTextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = query, onValueChange = { query = it }, label = { Text("Trigger question / keyword") }, singleLine = true)
                    OutlinedTextField(value = body, onValueChange = { body = it }, label = { Text("Saved answer (word-for-word)") }, minLines = 3)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (query.isNotBlank() && body.isNotBlank()) {
                            onUpdateCustomAnswer(answer, query.trim(), body.trim())
                            editingAnswer = null
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RavanBlue)
                ) { Text("Save", color = Color.White) }
            },
            dismissButton = {
                TextButton(onClick = { editingAnswer = null }) { Text("Cancel", color = RavanTextSecondary) }
            }
        )
    }
}

@Composable
private fun EmptyMemoryCard(message: String) {
    Surface(
        color = RavanSurface,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, RavanBorderSubtle),
        modifier = Modifier.fillMaxWidth().padding(top = 14.dp)
    ) {
        Column(
            modifier = Modifier.padding(22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(Icons.Rounded.Psychology, null, tint = RavanCyan, modifier = Modifier.size(34.dp))
            Text(message, style = MaterialTheme.typography.bodyMedium, color = RavanTextSecondary)
        }
    }
}
