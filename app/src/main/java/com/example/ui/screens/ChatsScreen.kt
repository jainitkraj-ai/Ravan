package com.example.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.pm.PackageManager
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AltRoute
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CompareArrows
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.NoteAlt
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Summarize
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import androidx.core.content.ContextCompat
import com.example.ai.ChatMode
import com.example.core.RavanStatus
import com.example.data.ChatThreadEntity
import com.example.data.DecryptedChatMessage
import com.example.data.MemoryNoteEntity
import com.example.data.RavanRepository
import com.example.data.RavanSettingsState
import com.example.core.RagQueryResult
import com.example.ui.components.FirebaseRequiredNoticeBanner
import com.example.ui.components.RagLookupDialog
import com.example.ui.components.RavanTopBar
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.RavanAmber
import com.example.ui.theme.RavanBgDeep
import com.example.ui.theme.RavanBgNavy
import com.example.ui.theme.RavanBlue
import com.example.ui.theme.RavanBlueSoft
import com.example.ui.theme.RavanBorderGlow
import com.example.ui.theme.RavanBorderSubtle
import com.example.ui.theme.RavanCyan
import com.example.ui.theme.RavanRed
import com.example.ui.theme.RavanSurface
import com.example.ui.theme.RavanSurfaceElevated
import com.example.ui.theme.RavanSurfaceHigh
import com.example.ui.theme.RavanTextMuted
import com.example.ui.theme.RavanTextPrimary
import com.example.ui.theme.RavanTextSecondary
import com.example.ui.viewmodel.QueuedChatMessage

@Composable
fun ChatsScreen(
    settings: RavanSettingsState,
    status: RavanStatus,
    threads: List<ChatThreadEntity>,
    activeThreadId: Long?,
    messages: List<DecryptedChatMessage>,
    queuedMessages: List<QueuedChatMessage>,
    chatMode: ChatMode = ChatMode.DEFAULT,
    vaultNotes: List<MemoryNoteEntity> = emptyList(),
    repository: RavanRepository? = null,
    isThinking: Boolean,
    isSpeaking: Boolean,
    isListening: Boolean,
    pendingWakeTestPhrase: String?,
    showMenuButton: Boolean,
    onMenuClick: () -> Unit,
    onSearchClick: () -> Unit,
    onSelectThread: (Long?) -> Unit,
    onDeleteThread: (Long) -> Unit,
    onSetChatMode: (ChatMode) -> Unit = {},
    onSendMessage: (String, String?, String?) -> Unit,
    onRemoveQueuedMessage: (Long) -> Unit,
    onMoveQueuedToTop: (Long) -> Unit,
    onClearQueue: () -> Unit,
    onDictate: ((String) -> Unit, (String) -> Unit) -> Unit,
    onDeletePromptOnly: (Long) -> Unit,
    onDeleteResponseOnly: (Long) -> Unit,
    onDeleteAttachmentOnly: (Long) -> Unit,
    onDeleteBoth: (Long) -> Unit,
    onSaveToNotes: (String, String, Long) -> Unit,
    onSaveCustomAnswer: (String, String, Int) -> Unit,
    onSpeak: (String) -> Unit,
    onStopAll: () -> Unit,
    onOpenLive: () -> Unit,
    onOpenMemoryPlans: () -> Unit = {},
    onSummarizeThread: (threadId: Long, saveToNotes: Boolean) -> Unit = { _, _ -> },
    onBranchChat: (parentThreadId: Long, branchName: String) -> Unit = { _, _ -> },
    onRunRagLookup: suspend (query: String, threadId: Long?) -> RagQueryResult = { q, _ ->
        RagQueryResult(q, null, 0, 0, emptyList(), emptyList(), emptyList(), "", 0L)
    },
    onBeforeSystemPicker: () -> Unit = {},
    onConfirmWakePhrase: () -> Unit,
    onCancelWakePhrase: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var input by remember { mutableStateOf("") }
    var attachedLabel by remember { mutableStateOf<String?>(null) }
    var attachedUri by remember { mutableStateOf<String?>(null) }
    var compareMode by remember { mutableStateOf(false) }
    val selectedForCompare = remember { mutableStateListOf<DecryptedChatMessage>() }
    var showCompareDialog by remember { mutableStateOf(false) }
    var showModeMenu by remember { mutableStateOf(false) }
    var showAttachMenu by remember { mutableStateOf(false) }
    var showNotePickerDialog by remember { mutableStateOf(false) }
    var showSummarizeChatDialog by remember { mutableStateOf(false) }
    var showBranchDialog by remember { mutableStateOf(false) }
    var showRagDialog by remember { mutableStateOf(false) }
    var branchTargetThreadId by remember { mutableStateOf<Long?>(null) }

    val activeThreadPlanCount = remember(vaultNotes, activeThreadId) {
        if (activeThreadId == null) 0
        else vaultNotes.count { it.category == "plan" && it.sourceChatId == activeThreadId }
    }
    val activeThreadHasBranchSummary = remember(vaultNotes, activeThreadId) {
        activeThreadId != null && vaultNotes.any { it.category == "branch_summary" && it.sourceChatId == activeThreadId }
    }

    fun resolveDisplayName(uri: android.net.Uri, fallback: String): String {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull()?.takeIf { it.isNotBlank() } ?: uri.lastPathSegment ?: fallback
    }

    val micPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            onDictate({ spoken ->
                input = if (input.isBlank()) spoken else "$input $spoken"
            }, {})
        }
    }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            attachedUri = uri.toString()
            attachedLabel = resolveDisplayName(uri, "Image Attachment")
        }
    }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            attachedUri = uri.toString()
            attachedLabel = resolveDisplayName(uri, "File Attachment")
        }
    }

    fun sendCurrent() {
        if (input.isNotBlank() || attachedLabel != null) {
            onSendMessage(input, attachedLabel, attachedUri)
            input = ""
            attachedLabel = null
            attachedUri = null
        }
    }

    fun copyToClipboard(text: String) {
        val cm = context.getSystemService(ClipboardManager::class.java)
        cm?.setPrimaryClip(ClipData.newPlainText("RAVAN", text))
    }

    val activeThreadTitle = remember(threads, activeThreadId) {
        threads.firstOrNull { it.id == activeThreadId }?.title ?: "New Chat"
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(RavanBgDeep)
            .imePadding()
    ) {
        RavanTopBar(
            title = activeThreadTitle,
            showMenu = showMenuButton,
            onMenuClick = onMenuClick,
            onSearchClick = onSearchClick,
            status = status
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 4.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                item {
                    FilterChip(
                        selected = compareMode,
                        onClick = {
                            compareMode = !compareMode
                            if (!compareMode) selectedForCompare.clear()
                        },
                        label = { Text(if (compareMode) "Compare (${selectedForCompare.size})" else "Compare") },
                        leadingIcon = { Icon(Icons.Rounded.CompareArrows, null, modifier = Modifier.size(16.dp)) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = RavanCyan.copy(alpha = 0.22f),
                            selectedLabelColor = RavanCyan
                        )
                    )
                }
                if (activeThreadId != null) {
                    item {
                        FilterChip(
                            selected = false,
                            onClick = { showRagDialog = true },
                            label = { Text("RAG Lookup") },
                            leadingIcon = {
                                Icon(
                                    Icons.Rounded.NoteAlt,
                                    contentDescription = "Offline Hybrid RAG lookup",
                                    tint = RavanCyan,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = RavanSurfaceElevated,
                                labelColor = RavanCyan
                            ),
                            modifier = Modifier.testTag("chat_rag_lookup_chip")
                        )
                    }
                    item {
                        FilterChip(
                            selected = false,
                            onClick = {
                                branchTargetThreadId = activeThreadId
                                showBranchDialog = true
                            },
                            label = { Text("Branch") },
                            leadingIcon = {
                                Icon(
                                    Icons.Rounded.AltRoute,
                                    contentDescription = "Branch current chat",
                                    tint = RavanCyan,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = RavanSurfaceElevated,
                                labelColor = RavanCyan
                            ),
                            modifier = Modifier.testTag("chat_branch_chip")
                        )
                    }
                }
            }

            if (compareMode && selectedForCompare.size >= 2) {
                Button(
                    onClick = { showCompareDialog = true },
                    colors = ButtonDefaults.buttonColors(containerColor = RavanBlue),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Compare ${selectedForCompare.size} Responses & Save Custom Answer", color = Color.White)
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        val listState = rememberLazyListState()
        val scrollScope = rememberCoroutineScope()
        val canScroll by remember {
            derivedStateOf { listState.canScrollForward || listState.canScrollBackward }
        }

        // Auto-scroll to latest message when new messages arrive
        LaunchedEffect(messages.size, isThinking) {
            val total = messages.size + if (isThinking) 1 else 0
            if (total > 0) {
                listState.animateScrollToItem(total - 1)
            }
        }

        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            val density = LocalDensity.current
            val trackHeightPx = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)

            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(
                    start = 14.dp,
                    end = 24.dp, // reserve clean space for the visible scrollbar
                    top = 4.dp,
                    bottom = 16.dp
                ),
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("chat_messages_list"),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (activeThreadHasBranchSummary) {
                    item {
                        Surface(
                            color = RavanSurfaceElevated,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, RavanCyan.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("branch_context_banner")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.AltRoute,
                                    contentDescription = "Branched chat",
                                    tint = RavanCyan,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "Branched chat • Inherited summary & prior notes stay loaded for context.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = RavanTextPrimary
                                )
                            }
                        }
                    }
                }

                if (messages.isEmpty()) {
                    item {
                        Surface(
                            color = RavanSurface,
                            shape = RoundedCornerShape(20.dp),
                            border = BorderStroke(1.dp, RavanBorderSubtle),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 22.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(22.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(Icons.Rounded.Lock, null, tint = RavanCyan, modifier = Modifier.size(32.dp))
                                Text("Encrypted Chat", style = MaterialTheme.typography.titleLarge, color = RavanTextPrimary)
                                Text(
                                    "Ask in English, हिंदी, or Hinglish. Sensitive details are masked before saving.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = RavanTextSecondary
                                )
                            }
                        }
                    }
                }

                items(messages, key = { it.id }) { msg ->
                    val isSelectedCompare = selectedForCompare.any { it.id == msg.id }
                    ChatTurnCard(
                        message = msg,
                        compareMode = compareMode,
                        isSelectedForCompare = isSelectedCompare,
                        onToggleCompare = {
                            if (isSelectedCompare) selectedForCompare.removeAll { it.id == msg.id }
                            else selectedForCompare.add(msg)
                        },
                        onCopy = { copyToClipboard(msg.responseText) },
                        onDeletePromptOnly = { onDeletePromptOnly(msg.id) },
                        onDeleteResponseOnly = { onDeleteResponseOnly(msg.id) },
                        onDeleteAttachmentOnly = { onDeleteAttachmentOnly(msg.id) },
                        onDeleteBoth = { onDeleteBoth(msg.id) },
                        onSaveToNotes = {
                            onSaveToNotes(
                                msg.promptText.take(40).ifBlank { "Saved Reply" },
                                msg.responseText,
                                msg.id
                            )
                        },
                        onSpeak = { onSpeak(msg.responseText) }
                    )
                }

                if (isThinking) {
                    item {
                        Row(
                            modifier = Modifier.padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                color = RavanCyan,
                                strokeWidth = 2.dp
                            )
                            Text(
                                "Thinking…",
                                style = MaterialTheme.typography.bodySmall,
                                color = RavanCyan
                            )
                        }
                    }
                }
            }

            // Visible interactive vertical scrollbar (works with both touch & mouse!)
            if (canScroll) {
                val scrollbarMetrics by remember {
                    derivedStateOf {
                        val layoutInfo = listState.layoutInfo
                        val totalItems = layoutInfo.totalItemsCount.coerceAtLeast(1)
                        val visibleItems = layoutInfo.visibleItemsInfo.size.coerceAtLeast(1)
                        val firstIdx = listState.firstVisibleItemIndex.toFloat()
                        val minThumbPx = with(density) { 44.dp.toPx() }
                        val thumbPx = ((visibleItems.toFloat() / totalItems.toFloat()) * trackHeightPx)
                            .coerceIn(minThumbPx, (trackHeightPx * 0.65f).coerceAtLeast(minThumbPx))
                        val scrollableRangePx = (trackHeightPx - thumbPx).coerceAtLeast(1f)
                        val maxIdx = (totalItems - visibleItems).coerceAtLeast(1).toFloat()
                        val fraction = (firstIdx / maxIdx).coerceIn(0f, 1f)
                        thumbPx to (fraction * scrollableRangePx)
                    }
                }
                val (thumbPx, offsetYPx) = scrollbarMetrics
                val thumbDp = with(density) { thumbPx.toDp() }

                Box(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .fillMaxHeight()
                        .width(22.dp)
                        .padding(end = 3.dp, top = 4.dp, bottom = 4.dp)
                        .pointerInput(messages.size) {
                            detectTapGestures { pos ->
                                val total = listState.layoutInfo.totalItemsCount
                                if (total > 0) {
                                    val target = ((pos.y / trackHeightPx) * total)
                                        .roundToInt()
                                        .coerceIn(0, total - 1)
                                    scrollScope.launch { listState.animateScrollToItem(target) }
                                }
                            }
                        }
                        .pointerInput(messages.size) {
                            detectVerticalDragGestures { change, _ ->
                                change.consume()
                                val total = listState.layoutInfo.totalItemsCount
                                if (total > 0) {
                                    val target = ((change.position.y / trackHeightPx) * total)
                                        .roundToInt()
                                        .coerceIn(0, total - 1)
                                    scrollScope.launch { listState.scrollToItem(target) }
                                }
                            }
                        }
                        .testTag("chat_scrollbar"),
                    contentAlignment = Alignment.TopCenter
                ) {
                    // Subtle visible track
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .width(4.dp)
                            .clip(RoundedCornerShape(50.dp))
                            .background(RavanBorderSubtle.copy(alpha = 0.55f))
                    )
                    // Glowing cyan draggable thumb
                    Box(
                        modifier = Modifier
                            .offset { IntOffset(0, offsetYPx.roundToInt()) }
                            .width(6.dp)
                            .height(thumbDp)
                            .clip(RoundedCornerShape(50.dp))
                            .background(RavanCyan.copy(alpha = 0.85f))
                    )
                }
            }

            // Quick "Jump to Bottom" button when scrolled up
            if (listState.canScrollForward) {
                Surface(
                    color = RavanSurfaceElevated,
                    shape = CircleShape,
                    border = BorderStroke(1.dp, RavanCyan.copy(alpha = 0.7f)),
                    onClick = {
                        val total = listState.layoutInfo.totalItemsCount
                        if (total > 0) {
                            scrollScope.launch { listState.animateScrollToItem(total - 1) }
                        }
                    },
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 28.dp, bottom = 10.dp)
                        .size(48.dp)
                        .testTag("chat_scroll_bottom_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.ArrowDownward,
                            contentDescription = "Scroll to latest message",
                            tint = RavanCyan,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }

        // Queued Messages Strip (FIFO follow-up queue!)
        if (queuedMessages.isNotEmpty()) {
            Surface(
                color = RavanBgNavy,
                shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp),
                border = BorderStroke(1.dp, RavanBorderGlow.copy(alpha = 0.55f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp)
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Rounded.Schedule, null, tint = RavanCyan, modifier = Modifier.size(15.dp))
                            Text(
                                text = "Queued Messages (${queuedMessages.size})",
                                style = MaterialTheme.typography.labelLarge,
                                color = RavanCyan
                            )
                        }
                        Text(
                            text = "Clear",
                            style = MaterialTheme.typography.labelSmall,
                            color = RavanTextSecondary,
                            modifier = Modifier
                                .clickable { onClearQueue() }
                                .padding(horizontal = 6.dp, vertical = 4.dp)
                        )
                    }

                    queuedMessages.forEachIndexed { idx, q ->
                        Surface(
                            color = RavanSurfaceElevated,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, RavanBorderSubtle),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 10.dp, end = 2.dp, top = 4.dp, bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${idx + 1}. [${q.mode.label}] ${q.text.ifBlank { q.attachmentName.orEmpty() }}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = RavanTextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                if (idx > 0) {
                                    IconButton(onClick = { onMoveQueuedToTop(q.id) }) {
                                        Icon(
                                            Icons.Rounded.ArrowUpward,
                                            contentDescription = "Move to front of queue",
                                            tint = RavanBlueSoft,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = {
                                        input = q.text
                                        onRemoveQueuedMessage(q.id)
                                    }
                                ) {
                                    Icon(
                                        Icons.Rounded.Edit,
                                        contentDescription = "Edit queued message",
                                        tint = RavanTextSecondary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                IconButton(onClick = { onRemoveQueuedMessage(q.id) }) {
                                    Icon(
                                        Icons.Rounded.Close,
                                        contentDescription = "Remove queued message",
                                        tint = RavanRed,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Composer Bar
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(RavanBgNavy.copy(alpha = 0.96f))
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Mode Selector Row: crisp "Default ▾" / "Plan ▾" pill matching reference + Plans badge
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Box {
                    Surface(
                        color = if (chatMode == ChatMode.PLAN) RavanBlue.copy(alpha = 0.22f) else RavanSurfaceElevated,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(
                            1.dp,
                            if (chatMode == ChatMode.PLAN) RavanCyan.copy(alpha = 0.75f) else RavanBorderSubtle
                        ),
                        onClick = { showModeMenu = true },
                        modifier = Modifier.testTag("chat_mode_selector")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (chatMode == ChatMode.PLAN) {
                                Icon(
                                    imageVector = Icons.Rounded.EditNote,
                                    contentDescription = null,
                                    tint = RavanCyan,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            Text(
                                text = chatMode.label,
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = if (chatMode == ChatMode.PLAN) RavanCyan else RavanTextPrimary
                            )
                            Icon(
                                imageVector = Icons.Rounded.KeyboardArrowDown,
                                contentDescription = "Choose chat mode",
                                tint = if (chatMode == ChatMode.PLAN) RavanCyan else RavanTextSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    DropdownMenu(
                        expanded = showModeMenu,
                        onDismissRequest = { showModeMenu = false },
                        modifier = Modifier.background(RavanSurfaceElevated)
                    ) {
                        ChatMode.entries.forEach { mode ->
                            DropdownMenuItem(
                                text = {
                                    Column {
                                        Text(
                                            text = mode.label,
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = if (chatMode == mode) RavanCyan else RavanTextPrimary
                                        )
                                        Text(
                                            text = mode.description,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = RavanTextSecondary
                                        )
                                    }
                                },
                                trailingIcon = if (chatMode == mode) {
                                    { Icon(Icons.Rounded.Check, contentDescription = null, tint = RavanCyan, modifier = Modifier.size(18.dp)) }
                                } else null,
                                onClick = {
                                    showModeMenu = false
                                    onSetChatMode(mode)
                                }
                            )
                        }
                    }
                }

                Surface(
                    color = RavanSurfaceElevated,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, if (activeThreadPlanCount > 0) RavanCyan.copy(alpha = 0.55f) else RavanBorderSubtle),
                    onClick = onOpenMemoryPlans,
                    modifier = Modifier.testTag("chat_view_plans_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.NoteAlt,
                            contentDescription = "Open saved plans",
                            tint = if (activeThreadPlanCount > 0) RavanCyan else RavanTextSecondary,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = if (activeThreadPlanCount > 0) "Plans ($activeThreadPlanCount)" else "Plans",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (activeThreadPlanCount > 0) RavanCyan else RavanTextSecondary
                        )
                    }
                }
            }

            if (chatMode == ChatMode.PLAN) {
                Text(
                    text = "Plan mode: reads all saved plan notes for this chat & auto-appends new versions to Memory → Plans.",
                    style = MaterialTheme.typography.labelSmall,
                    color = RavanCyan,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }

            if (attachedLabel != null) {
                Surface(
                    color = RavanSurfaceElevated,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, RavanBorderSubtle),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Attached: $attachedLabel",
                            style = MaterialTheme.typography.labelSmall,
                            color = RavanCyan,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "Remove",
                            style = MaterialTheme.typography.labelSmall,
                            color = RavanTextSecondary,
                            modifier = Modifier
                                .clickable {
                                    attachedLabel = null
                                    attachedUri = null
                                }
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box {
                    IconButton(
                        onClick = { showAttachMenu = true },
                        modifier = Modifier.testTag("chat_attach_button")
                    ) {
                        Icon(Icons.Rounded.AttachFile, contentDescription = "Add files, photos, or notes", tint = RavanTextPrimary)
                    }
                    DropdownMenu(
                        expanded = showAttachMenu,
                        onDismissRequest = { showAttachMenu = false },
                        modifier = Modifier.background(RavanSurfaceElevated)
                    ) {
                        DropdownMenuItem(
                            leadingIcon = { Icon(Icons.Rounded.Image, contentDescription = null, tint = RavanCyan) },
                            text = { Text("Photo / Screenshot", color = RavanTextPrimary) },
                            onClick = {
                                showAttachMenu = false
                                onBeforeSystemPicker()
                                photoPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            }
                        )
                        DropdownMenuItem(
                            leadingIcon = { Icon(Icons.Rounded.Description, contentDescription = null, tint = RavanBlueSoft) },
                            text = { Text("File / PDF / Code", color = RavanTextPrimary) },
                            onClick = {
                                showAttachMenu = false
                                onBeforeSystemPicker()
                                filePicker.launch(arrayOf("text/*", "application/json", "application/pdf", "*/*"))
                            }
                        )
                        if (vaultNotes.isNotEmpty() && repository != null) {
                            DropdownMenuItem(
                                leadingIcon = { Icon(Icons.Rounded.NoteAlt, contentDescription = null, tint = RavanAmber) },
                                text = { Text("Note / Plan from Vault", color = RavanTextPrimary) },
                                onClick = {
                                    showAttachMenu = false
                                    showNotePickerDialog = true
                                }
                            )
                        }
                        if (threads.isNotEmpty()) {
                            DropdownMenuItem(
                                leadingIcon = { Icon(Icons.Rounded.AltRoute, contentDescription = null, tint = RavanCyan) },
                                text = { Text("Branch a Chat", color = RavanCyan, fontWeight = FontWeight.SemiBold) },
                                onClick = {
                                    showAttachMenu = false
                                    branchTargetThreadId = activeThreadId ?: threads.firstOrNull()?.id
                                    showBranchDialog = true
                                }
                            )
                            DropdownMenuItem(
                                leadingIcon = { Icon(Icons.Rounded.Summarize, contentDescription = null, tint = RavanCyan) },
                                text = { Text("Summarize a Chat", color = RavanCyan, fontWeight = FontWeight.SemiBold) },
                                onClick = {
                                    showAttachMenu = false
                                    showSummarizeChatDialog = true
                                }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    placeholder = {
                        Text(
                            when {
                                isThinking -> "Queue a follow-up message…"
                                chatMode == ChatMode.PLAN -> "Describe your plan (Enter sends)…"
                                else -> "Ask RAVAN (Enter sends)…"
                            },
                            color = RavanTextMuted
                        )
                    },
                    shape = RoundedCornerShape(22.dp),
                    maxLines = 4,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { sendCurrent() }),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = if (chatMode == ChatMode.PLAN) RavanCyan else RavanBlue,
                        unfocusedBorderColor = if (chatMode == ChatMode.PLAN) RavanCyan.copy(alpha = 0.55f) else RavanBorderSubtle,
                        focusedTextColor = RavanTextPrimary,
                        unfocusedTextColor = RavanTextPrimary,
                        focusedContainerColor = RavanSurface,
                        unfocusedContainerColor = RavanSurface
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .onPreviewKeyEvent { event ->
                            if (event.type == KeyEventType.KeyDown &&
                                (event.key == Key.Enter || event.key == Key.NumPadEnter) &&
                                !event.isShiftPressed
                            ) {
                                sendCurrent()
                                true
                            } else false
                        }
                        .testTag("chat_input")
                )

                if (isSpeaking || isListening) {
                    IconButton(
                        onClick = onStopAll,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(RavanRed.copy(alpha = 0.2f))
                    ) {
                        Icon(Icons.Rounded.Stop, contentDescription = "Stop", tint = RavanRed)
                    }
                } else {
                    IconButton(
                        onClick = {
                            val granted = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.RECORD_AUDIO
                            ) == PackageManager.PERMISSION_GRANTED
                            if (granted) {
                                onDictate({ spoken ->
                                    input = if (input.isBlank()) spoken else "$input $spoken"
                                }, {})
                            } else {
                                onBeforeSystemPicker()
                                micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        },
                        modifier = Modifier.testTag("chat_mic_button")
                    ) {
                        Icon(Icons.Rounded.Mic, contentDescription = "Dictate message", tint = RavanCyan)
                    }
                }

                IconButton(
                    onClick = { sendCurrent() },
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (chatMode == ChatMode.PLAN) RavanCyan else RavanBlue)
                        .testTag("chat_send_button")
                ) {
                    Icon(
                        imageVector = if (isThinking) Icons.Rounded.Schedule else Icons.AutoMirrored.Rounded.Send,
                        contentDescription = if (isThinking) "Queue message" else "Send",
                        tint = if (chatMode == ChatMode.PLAN) RavanBgDeep else Color.White
                    )
                }
            }
        }
    }

    if (showSummarizeChatDialog) {
        var saveSummaryToNotes by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { showSummarizeChatDialog = false },
            containerColor = RavanSurfaceElevated,
            title = { Text("Analyze & Summarize Chat", color = RavanTextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Pick any saved conversation. RAVAN analyzes speakers, topics, decisions, action items, blockers & dates locally (no model, offline) and summarizes it.",
                        style = MaterialTheme.typography.bodySmall,
                        color = RavanTextSecondary
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { saveSummaryToNotes = !saveSummaryToNotes }
                    ) {
                        Checkbox(
                            checked = saveSummaryToNotes,
                            onCheckedChange = { saveSummaryToNotes = it }
                        )
                        Text(
                            "Also save summary to encrypted Notes",
                            style = MaterialTheme.typography.bodySmall,
                            color = RavanTextPrimary
                        )
                    }
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.height(220.dp)
                    ) {
                        items(threads, key = { it.id }) { thread ->
                            val isCurrent = thread.id == activeThreadId
                            Surface(
                                color = if (isCurrent) RavanBlue.copy(alpha = 0.2f) else RavanSurface,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, if (isCurrent) RavanCyan else RavanBorderSubtle),
                                onClick = {
                                    showSummarizeChatDialog = false
                                    onSummarizeThread(thread.id, saveSummaryToNotes)
                                },
                                modifier = Modifier.fillMaxWidth().testTag("summarize_thread_${thread.id}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Rounded.Summarize, contentDescription = null, tint = RavanCyan, modifier = Modifier.size(18.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = if (isCurrent) "${thread.title} (Current)" else thread.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = RavanTextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "Tap to analyze & summarize offline",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = RavanTextMuted
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSummarizeChatDialog = false }) {
                    Text("Close", color = RavanTextSecondary)
                }
            }
        )
    }

    if (showRagDialog) {
        RagLookupDialog(
            hasLinkedGgufModel = settings.ggufModelUri.isNotBlank(),
            linkedModelName = settings.ggufModelName.ifBlank { settings.ggufModelFileName },
            onRunLookup = { q -> onRunRagLookup(q, activeThreadId) },
            onSendToChat = { prompt -> onSendMessage(prompt, null, null) },
            onDismiss = { showRagDialog = false }
        )
    }

    if (showBranchDialog && threads.isNotEmpty()) {
        val initialParentId = branchTargetThreadId ?: activeThreadId ?: threads.first().id
        var selectedParentId by remember(initialParentId) { mutableStateOf(initialParentId) }
        val selectedParentTitle = threads.firstOrNull { it.id == selectedParentId }?.title ?: "Chat"
        var branchName by remember(selectedParentId) { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showBranchDialog = false },
            containerColor = RavanSurfaceElevated,
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.AltRoute, contentDescription = null, tint = RavanCyan)
                    Text("Branch Chat (Non-Destructive)", color = RavanTextPrimary)
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Original chat & prior notes stay untouched. A full summary is saved to Memory → Branches & Notes, and loaded into the new branch so nothing is forgotten.",
                        style = MaterialTheme.typography.bodySmall,
                        color = RavanTextSecondary
                    )
                    OutlinedTextField(
                        value = branchName,
                        onValueChange = { branchName = it },
                        label = { Text("Branch name (optional)") },
                        placeholder = { Text("${selectedParentTitle.take(28)} • Branch") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("branch_name_input")
                    )
                    Text(
                        "Source chat:",
                        style = MaterialTheme.typography.labelMedium,
                        color = RavanCyan
                    )
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.height(160.dp)
                    ) {
                        items(threads, key = { it.id }) { thread ->
                            val isSelected = thread.id == selectedParentId
                            val isCurrent = thread.id == activeThreadId
                            Surface(
                                color = if (isSelected) RavanBlue.copy(alpha = 0.24f) else RavanSurface,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, if (isSelected) RavanCyan else RavanBorderSubtle),
                                onClick = { selectedParentId = thread.id },
                                modifier = Modifier.fillMaxWidth().testTag("branch_source_${thread.id}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isSelected) Icons.Rounded.Check else Icons.Rounded.AltRoute,
                                        contentDescription = null,
                                        tint = if (isSelected) RavanCyan else RavanTextMuted,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = if (isCurrent) "${thread.title} (Current)" else thread.title,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = RavanTextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { showBranchDialog = false }) {
                    Text("Cancel", color = RavanTextSecondary)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showBranchDialog = false
                        onBranchChat(selectedParentId, branchName)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RavanBlue),
                    modifier = Modifier.testTag("confirm_create_branch_button")
                ) {
                    Text("Create Branch", color = Color.White)
                }
            }
        )
    }

    if (showNotePickerDialog && repository != null) {
        AlertDialog(
            onDismissRequest = { showNotePickerDialog = false },
            containerColor = RavanSurfaceElevated,
            title = { Text("Attach Note or Plan from Vault", color = RavanTextPrimary) },
            text = {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(vaultNotes.take(25), key = { it.id }) { note ->
                        val body = remember(note.id, note.updatedAt) { repository.decryptNoteContent(note) }
                        Surface(
                            color = RavanSurface,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, RavanBorderSubtle),
                            onClick = {
                                val snippet = "[Note: ${note.title} (${note.category})]\n${body.take(800)}"
                                input = if (input.isBlank()) snippet else "$input\n\n$snippet"
                                showNotePickerDialog = false
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    text = "${note.title} • ${note.category}",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = RavanCyan,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = body.take(120),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = RavanTextSecondary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showNotePickerDialog = false }) {
                    Text("Close", color = RavanTextSecondary)
                }
            }
        )
    }

    if (pendingWakeTestPhrase != null) {
        AlertDialog(
            onDismissRequest = onCancelWakePhrase,
            containerColor = RavanSurfaceElevated,
            title = { Text("Test New Wake Phrase", color = RavanTextPrimary) },
            text = {
                Text(
                    "New phrase: \"$pendingWakeTestPhrase\". Say it aloud to verify it won't trigger by mistake. Confirm to replace \"${settings.wakePhrase}\".",
                    color = RavanTextSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = onConfirmWakePhrase,
                    colors = ButtonDefaults.buttonColors(containerColor = RavanBlue)
                ) { Text("Save Phrase", color = Color.White) }
            },
            dismissButton = {
                TextButton(onClick = onCancelWakePhrase) { Text("Cancel", color = RavanTextSecondary) }
            }
        )
    }

    if (showCompareDialog) {
        var customQuery by remember {
            mutableStateOf(selectedForCompare.firstOrNull()?.promptText?.take(80).orEmpty())
        }
        var customCombined by remember {
            mutableStateOf(selectedForCompare.joinToString("\n\n---\n\n") { it.responseText })
        }
        AlertDialog(
            onDismissRequest = { showCompareDialog = false },
            containerColor = RavanSurfaceElevated,
            title = { Text("Compare & Save Custom Answer", color = RavanTextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = customQuery,
                        onValueChange = { customQuery = it },
                        label = { Text("When asked…") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = customCombined,
                        onValueChange = { customCombined = it },
                        label = { Text("Edit combined word-for-word answer") },
                        minLines = 5,
                        maxLines = 9,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSaveCustomAnswer(customQuery, customCombined, selectedForCompare.size)
                        showCompareDialog = false
                        compareMode = false
                        selectedForCompare.clear()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RavanBlue)
                ) { Text("Save Answer", color = Color.White) }
            },
            dismissButton = {
                TextButton(onClick = { showCompareDialog = false }) { Text("Cancel", color = RavanTextSecondary) }
            }
        )
    }
}

@Composable
private fun ChatTurnCard(
    message: DecryptedChatMessage,
    compareMode: Boolean,
    isSelectedForCompare: Boolean,
    onToggleCompare: () -> Unit,
    onCopy: () -> Unit,
    onDeletePromptOnly: () -> Unit,
    onDeleteResponseOnly: () -> Unit,
    onDeleteAttachmentOnly: () -> Unit,
    onDeleteBoth: () -> Unit,
    onSaveToNotes: () -> Unit,
    onSpeak: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (!message.promptDeleted) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                Surface(
                    color = RavanSurfaceHigh,
                    shape = RoundedCornerShape(18.dp, 18.dp, 4.dp, 18.dp),
                    border = BorderStroke(1.dp, RavanBorderSubtle),
                    modifier = Modifier.fillMaxWidth(0.86f)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = message.promptText,
                            style = MaterialTheme.typography.bodyLarge,
                            color = RavanTextPrimary
                        )
                        if (message.attachmentName != null) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "📎 ${message.attachmentName}",
                                style = MaterialTheme.typography.labelSmall,
                                color = RavanCyan
                            )
                        }
                        if (message.maskedItemsCount > 0) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "🛡 ${message.maskedItemsCount} sensitive item(s) masked before saving",
                                style = MaterialTheme.typography.labelSmall,
                                color = RavanAmber
                            )
                        }
                    }
                }
            }
        }

        if (!message.responseDeleted) {
            Surface(
                color = if (isSelectedForCompare) RavanBlue.copy(alpha = 0.2f) else RavanSurface,
                shape = RoundedCornerShape(18.dp, 18.dp, 18.dp, 4.dp),
                border = BorderStroke(1.dp, if (isSelectedForCompare) RavanCyan else RavanBorderSubtle),
                modifier = Modifier
                    .fillMaxWidth(0.95f)
                    .clickable(enabled = compareMode) { onToggleCompare() }
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "RAVAN",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = RavanCyan
                            )
                            Text(
                                text = "LOCAL",
                                style = MaterialTheme.typography.labelSmall,
                                color = RavanBlueSoft
                            )
                        }

                        Box {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(onClick = onCopy) {
                                    Icon(
                                        Icons.Rounded.ContentCopy,
                                        contentDescription = "Copy response",
                                        tint = RavanTextSecondary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                IconButton(onClick = onSpeak) {
                                    Icon(
                                        Icons.Rounded.VolumeUp,
                                        contentDescription = "Speak response",
                                        tint = RavanBlueSoft,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                IconButton(onClick = onSaveToNotes) {
                                    Icon(
                                        Icons.Rounded.BookmarkAdd,
                                        contentDescription = "Save to notes",
                                        tint = RavanTextSecondary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                IconButton(onClick = { menuExpanded = true }) {
                                    Icon(
                                        Icons.Rounded.MoreVert,
                                        contentDescription = "Selective delete options",
                                        tint = RavanTextSecondary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            DropdownMenu(
                                expanded = menuExpanded,
                                onDismissRequest = { menuExpanded = false },
                                modifier = Modifier.background(RavanSurfaceElevated)
                            ) {
                                if (!message.promptDeleted) {
                                    DropdownMenuItem(
                                        text = { Text("Delete prompt only", color = RavanTextPrimary) },
                                        onClick = { menuExpanded = false; onDeletePromptOnly() }
                                    )
                                }
                                DropdownMenuItem(
                                    text = { Text("Delete response only", color = RavanTextPrimary) },
                                    onClick = { menuExpanded = false; onDeleteResponseOnly() }
                                )
                                if (message.attachmentName != null) {
                                    DropdownMenuItem(
                                        text = { Text("Remove attached copy only", color = RavanTextPrimary) },
                                        onClick = { menuExpanded = false; onDeleteAttachmentOnly() }
                                    )
                                }
                                DropdownMenuItem(
                                    text = { Text("Delete both", color = RavanRed) },
                                    onClick = { menuExpanded = false; onDeleteBoth() }
                                )
                            }
                        }
                    }

                    // Render plain text and fenced code blocks distinctly
                    val parts = remember(message.responseText) {
                        message.responseText.split("```")
                    }
                    parts.forEachIndexed { idx, chunk ->
                        if (chunk.isNotBlank()) {
                            if (idx % 2 == 1) {
                                Surface(
                                    color = RavanBgDeep,
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, RavanBorderSubtle),
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                                ) {
                                    Text(
                                        text = chunk.trim(),
                                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                                        color = RavanCyan,
                                        modifier = Modifier.padding(10.dp)
                                    )
                                }
                            } else {
                                Text(
                                    text = chunk.trim(),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = RavanTextPrimary
                                )
                            }
                        }
                    }

                    if (message.sourceRef != null) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Source: ${message.sourceRef}",
                            style = MaterialTheme.typography.labelSmall,
                            color = RavanTextMuted
                        )
                    }
                }
            }
        }
    }
}
