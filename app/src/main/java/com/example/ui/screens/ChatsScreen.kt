package com.example.ui.screens

import android.Manifest
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardReturn
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AltRoute
import androidx.compose.material.icons.rounded.Analytics
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CompareArrows
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.NoteAlt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.ScreenShare
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.StopScreenShare
import androidx.compose.material.icons.rounded.Summarize
import androidx.compose.material.icons.rounded.ThumbDown
import androidx.compose.material.icons.rounded.ThumbDownOffAlt
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material.icons.rounded.ThumbUpOffAlt
import androidx.compose.material.icons.rounded.ViewInAr
import androidx.compose.material.icons.rounded.VolumeUp
import android.content.Intent
import com.example.core.AnswerContinuationHelper
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ai.ChatMode
import com.example.core.RavanStatus
import com.example.data.ChatThreadEntity
import com.example.data.DecryptedChatMessage
import com.example.data.MemoryNoteEntity
import com.example.data.RavanRepository
import com.example.data.RavanSettingsState
import com.example.core.RagQueryResult
import com.example.ui.components.ComposerClipboard
import com.example.ui.components.ComposerShortcutBar
import com.example.ui.components.FirebaseRequiredNoticeBanner
import com.example.ui.components.LiveMicBanner
import com.example.ui.components.RagLookupDialog
import com.example.ui.components.RavanTopBar
import com.example.ui.components.handleComposerKeyEvent
import com.example.ui.components.ravanLazyVerticalScrollbar
import com.example.ui.components.ravanVerticalScrollbar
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
    streamingPromptText: String = "",
    streamingReplyText: String = "",
    isSpeaking: Boolean,
    isListening: Boolean,
    rmsLevel: Float = 0f,
    partialTranscript: String = "",
    liveMicTrigger: Int = 0,
    onConsumeLiveMicTrigger: () -> Unit = {},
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
    replyVotes: Map<Long, Int> = emptyMap(),
    continuingMessageId: Long? = null,
    onVoteMessage: (DecryptedChatMessage, Int) -> Unit = { _, _ -> },
    onContinueMessage: (DecryptedChatMessage) -> Unit = {},
    onRetryMessage: (DecryptedChatMessage) -> Unit = {},
    onAddToProjectSources: (DecryptedChatMessage) -> Unit = {},
    onStopAll: () -> Unit,
    onOpenLive: () -> Unit,
    onOpenCamera: () -> Unit = {},
    onOpenTools: () -> Unit = {},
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
    val shareState by com.example.screen.ScreenShareStateHolder.state.collectAsStateWithLifecycle()
    val chatScreenShareLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val data = result.data
        if (result.resultCode == Activity.RESULT_OK && data != null) {
            com.example.screen.RavanScreenShareService.start(context, result.resultCode, data)
        } else {
            com.example.screen.ScreenShareStateHolder.markStopped("Screen share permission cancelled.")
        }
    }
    var inputValue by remember { mutableStateOf(TextFieldValue("")) }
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

    var micErrorText by remember { mutableStateOf<String?>(null) }
    var liveAutoSend by remember { mutableStateOf(false) }
    var shortcutFeedback by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(shortcutFeedback) {
        if (shortcutFeedback != null) {
            kotlinx.coroutines.delay(1800L)
            shortcutFeedback = null
        }
    }

    fun startInlineMic(autoSend: Boolean) {
        micErrorText = null
        liveAutoSend = autoSend
        onDictate(
            { spoken ->
                micErrorText = null
                val clean = spoken.trim()
                if (clean.isNotEmpty()) {
                    if (autoSend) {
                        liveAutoSend = false
                        onSendMessage(clean, attachedLabel, attachedUri)
                        attachedLabel = null
                        attachedUri = null
                    } else {
                        val cur = inputValue.text
                        val next = if (cur.isBlank()) clean else "$cur $clean"
                        inputValue = TextFieldValue(next, TextRange(next.length))
                    }
                }
            },
            { err ->
                liveAutoSend = false
                micErrorText = err
            }
        )
    }

    val micPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            startInlineMic(autoSend = liveAutoSend)
        } else {
            liveAutoSend = false
            micErrorText = "Microphone permission is needed for live voice."
        }
    }

    fun triggerMic(autoSend: Boolean) {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            startInlineMic(autoSend = autoSend)
        } else {
            liveAutoSend = autoSend
            onBeforeSystemPicker()
            micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    LaunchedEffect(liveMicTrigger) {
        if (liveMicTrigger > 0) {
            onConsumeLiveMicTrigger()
            triggerMic(autoSend = true)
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
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            attachedUri = uri.toString()
            attachedLabel = resolveDisplayName(uri, "File Attachment")
        }
    }

    fun sendCurrent() {
        if (inputValue.text.isNotBlank() || attachedLabel != null) {
            onSendMessage(inputValue.text, attachedLabel, attachedUri)
            inputValue = TextFieldValue("")
            attachedLabel = null
            attachedUri = null
        }
    }

    fun copyToClipboard(text: String) {
        val cm = context.getSystemService(ClipboardManager::class.java)
        cm?.setPrimaryClip(ClipData.newPlainText("RAVAN", text))
    }

    fun insertAtCursor(snippet: String) {
        val text = inputValue.text
        val start = inputValue.selection.start.coerceIn(0, text.length)
        val end = inputValue.selection.end.coerceIn(start, text.length)
        val updated = text.replaceRange(start, end, snippet)
        val newCursor = (start + snippet.length).coerceIn(0, updated.length)
        inputValue = TextFieldValue(updated, TextRange(newCursor))
    }

    fun pasteFromClipboard() {
        val cm = context.getSystemService(ClipboardManager::class.java)
        val pasted = cm?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
        if (pasted.isNotEmpty()) {
            insertAtCursor(pasted)
        }
    }

    fun copySelectedOrDraft() {
        val text = inputValue.text
        if (text.isEmpty()) return
        val start = inputValue.selection.min.coerceIn(0, text.length)
        val end = inputValue.selection.max.coerceIn(start, text.length)
        val slice = if (end > start) text.substring(start, end) else text
        copyToClipboard(slice)
    }

    fun cutSelectedOrDraft() {
        val text = inputValue.text
        if (text.isEmpty()) return
        val start = inputValue.selection.min.coerceIn(0, text.length)
        val end = inputValue.selection.max.coerceIn(start, text.length)
        if (end > start) {
            copyToClipboard(text.substring(start, end))
            val updated = text.removeRange(start, end)
            inputValue = TextFieldValue(updated, TextRange(start))
        } else {
            copyToClipboard(text)
            inputValue = TextFieldValue("")
        }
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

        // Auto-scroll smoothly as new messages arrive or live tokens stream in (FCFS)
        LaunchedEffect(messages.size, isThinking, streamingReplyText.length) {
            val total = messages.size + if (isThinking || streamingReplyText.isNotEmpty()) 1 else 0
            if (total > 0) {
                if (streamingReplyText.isNotEmpty()) {
                    listState.scrollToItem(total - 1)
                } else {
                    listState.animateScrollToItem(total - 1)
                }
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
                        onSpeak = { onSpeak(msg.responseText) },
                        currentVote = replyVotes[msg.id] ?: 0,
                        isContinuing = continuingMessageId == msg.id,
                        onVote = { vote -> onVoteMessage(msg, vote) },
                        onContinue = { onContinueMessage(msg) },
                        onRetry = { onRetryMessage(msg) },
                        onBranch = {
                            val tid = activeThreadId ?: msg.threadId
                            val label = msg.promptText.take(24).ifBlank { "Branch" }
                            onBranchChat(tid, "Branch: $label")
                        },
                        onAddToProjectSources = { onAddToProjectSources(msg) }
                    )
                }

                if (isThinking || streamingReplyText.isNotEmpty()) {
                    item(key = "streaming_turn") {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (streamingPromptText.isNotBlank()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End
                                ) {
                                    Surface(
                                        color = RavanSurfaceHigh,
                                        shape = RoundedCornerShape(18.dp, 18.dp, 4.dp, 18.dp),
                                        border = BorderStroke(1.dp, RavanBorderSubtle),
                                        modifier = Modifier.fillMaxWidth(0.86f)
                                    ) {
                                        Text(
                                            text = streamingPromptText,
                                            style = MaterialTheme.typography.bodyLarge,
                                            color = RavanTextPrimary,
                                            modifier = Modifier.padding(12.dp)
                                        )
                                    }
                                }
                            }

                            if (streamingReplyText.isNotEmpty()) {
                                Surface(
                                    color = RavanSurface,
                                    shape = RoundedCornerShape(18.dp, 18.dp, 18.dp, 4.dp),
                                    border = BorderStroke(1.dp, RavanCyan.copy(alpha = 0.55f)),
                                    modifier = Modifier
                                        .fillMaxWidth(0.95f)
                                        .testTag("streaming_reply_card")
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
                                                    text = "LIVE",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = RavanBlueSoft
                                                )
                                                CircularProgressIndicator(
                                                    modifier = Modifier.size(11.dp),
                                                    color = RavanCyan,
                                                    strokeWidth = 1.5.dp
                                                )
                                            }
                                            Text(
                                                text = "Stop",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = RavanAmber,
                                                modifier = Modifier
                                                    .minimumInteractiveComponentSize()
                                                    .clickable { onStopAll() }
                                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                                                    .testTag("streaming_stop_button")
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(
                                            text = "$streamingReplyText ●",
                                            style = MaterialTheme.typography.bodyLarge,
                                            color = RavanTextPrimary
                                        )
                                    }
                                }
                            } else {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(14.dp),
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
                                        inputValue = TextFieldValue(q.text, TextRange(q.text.length))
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

            // Sleek floating pill composer bar + live mic banner + full-width + menu sheet
            val isPlanMode = chatMode == ChatMode.PLAN
            val menuScrollState = rememberScrollState()
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                com.example.ui.components.LiveScreenChatBar(
                    shareState = shareState,
                    onScanNow = { com.example.screen.ScreenShareStateHolder.requestSnapshotCapture() },
                    onStopShare = { com.example.screen.RavanScreenShareService.stop(context) }
                )
                LiveMicBanner(
                    isListening = isListening,
                    isSpeaking = isSpeaking,
                    rmsLevel = rmsLevel,
                    partialTranscript = partialTranscript,
                    autoSendActive = liveAutoSend,
                    errorText = micErrorText,
                    onStop = {
                        micErrorText = null
                        liveAutoSend = false
                        onStopAll()
                    }
                )
                AnimatedVisibility(
                    visible = showAttachMenu,
                    enter = fadeIn() + expandVertically(expandFrom = Alignment.Bottom),
                    exit = fadeOut() + shrinkVertically(shrinkTowards = Alignment.Bottom)
                ) {
                    Surface(
                        color = RavanSurfaceElevated,
                        shape = RoundedCornerShape(22.dp),
                        border = BorderStroke(1.dp, RavanBorderGlow.copy(alpha = 0.42f)),
                        shadowElevation = 14.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("composer_action_sheet")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 340.dp)
                                .ravanVerticalScrollbar(menuScrollState)
                                .verticalScroll(menuScrollState)
                                .padding(horizontal = 8.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            RichComposerMenuItem(
                                icon = Icons.Rounded.CameraAlt,
                                iconTint = RavanCyan,
                                title = "Camera",
                                subtitle = "Capture & inspect live",
                                onClick = {
                                    showAttachMenu = false
                                    onOpenCamera()
                                }
                            )
                            RichComposerMenuItem(
                                icon = Icons.Rounded.Image,
                                iconTint = RavanCyan,
                                title = "Add photos & screenshots",
                                subtitle = "Pick from gallery",
                                onClick = {
                                    showAttachMenu = false
                                    onBeforeSystemPicker()
                                    photoPicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                }
                            )
                            RichComposerMenuItem(
                                icon = Icons.Rounded.Description,
                                iconTint = RavanBlueSoft,
                                title = "Files, PDF & code",
                                subtitle = "Attach local document",
                                onClick = {
                                    showAttachMenu = false
                                    onBeforeSystemPicker()
                                    filePicker.launch(arrayOf("text/*", "application/json", "application/pdf", "*/*"))
                                }
                            )
                            if (vaultNotes.isNotEmpty() && repository != null) {
                                RichComposerMenuItem(
                                    icon = Icons.Rounded.NoteAlt,
                                    iconTint = RavanAmber,
                                    title = "Add from vault",
                                    subtitle = "Insert saved note or plan",
                                    onClick = {
                                        showAttachMenu = false
                                        showNotePickerDialog = true
                                    }
                                )
                            }
                            RichComposerMenuItem(
                                icon = Icons.Rounded.Analytics,
                                iconTint = RavanCyan,
                                title = "Analyze anything",
                                subtitle = "Text, JSON, CSV, logs, vault",
                                onClick = {
                                    showAttachMenu = false
                                    val prefix = if (inputValue.text.isBlank()) "Analyze " else "Analyze:\n${inputValue.text}"
                                    inputValue = TextFieldValue(prefix, TextRange(prefix.length))
                                }
                            )
                            RichComposerMenuItem(
                                icon = Icons.Rounded.Psychology,
                                iconTint = if (isPlanMode) RavanCyan else RavanBlueSoft,
                                title = "Deep plan",
                                subtitle = if (isPlanMode) "Active • tap to exit" else "Think & GSD planning",
                                highlighted = isPlanMode,
                                onClick = {
                                    showAttachMenu = false
                                    onSetChatMode(if (isPlanMode) ChatMode.DEFAULT else ChatMode.PLAN)
                                }
                            )
                            RichComposerMenuItem(
                                icon = Icons.Rounded.Search,
                                iconTint = RavanCyan,
                                title = "RAG lookup",
                                subtitle = "Exact lines & symbols",
                                onClick = {
                                    showAttachMenu = false
                                    showRagDialog = true
                                }
                            )
                            RichComposerMenuItem(
                                icon = Icons.Rounded.ViewInAr,
                                iconTint = RavanBlueSoft,
                                title = "3D diagram studio",
                                subtitle = "Vault graph & custom flow",
                                onClick = {
                                    showAttachMenu = false
                                    onOpenTools()
                                }
                            )
                            if (threads.isNotEmpty()) {
                                RichComposerMenuItem(
                                    icon = Icons.Rounded.Summarize,
                                    iconTint = RavanCyan,
                                    title = "Summarize a chat",
                                    subtitle = "Recap & action items",
                                    onClick = {
                                        showAttachMenu = false
                                        showSummarizeChatDialog = true
                                    }
                                )
                                RichComposerMenuItem(
                                    icon = Icons.Rounded.AltRoute,
                                    iconTint = RavanCyan,
                                    title = "Branch a chat",
                                    subtitle = "Fork safely with summary",
                                    onClick = {
                                        showAttachMenu = false
                                        branchTargetThreadId = activeThreadId ?: threads.firstOrNull()?.id
                                        showBranchDialog = true
                                    }
                                )
                            }
                            HorizontalDivider(
                                color = RavanBorderSubtle.copy(alpha = 0.55f),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                            RichComposerMenuItem(
                                icon = Icons.Rounded.ContentPaste,
                                iconTint = RavanTextSecondary,
                                title = "Paste clipboard",
                                subtitle = "Ctrl + V",
                                onClick = {
                                    showAttachMenu = false
                                    pasteFromClipboard()
                                }
                            )
                            RichComposerMenuItem(
                                icon = Icons.Rounded.ContentCopy,
                                iconTint = RavanTextSecondary,
                                title = "Copy draft",
                                subtitle = "Ctrl + C",
                                onClick = {
                                    showAttachMenu = false
                                    copySelectedOrDraft()
                                }
                            )
                            RichComposerMenuItem(
                                icon = Icons.AutoMirrored.Rounded.KeyboardReturn,
                                iconTint = RavanTextSecondary,
                                title = "New line",
                                subtitle = "Shift + Enter",
                                onClick = {
                                    showAttachMenu = false
                                    insertAtCursor("\n")
                                }
                            )
                        }
                    }
                }

                Surface(
                    color = RavanSurface,
                    shape = RoundedCornerShape(24.dp),
                    border = BorderStroke(
                        1.dp,
                        if (isPlanMode || showAttachMenu) RavanCyan.copy(alpha = 0.65f) else RavanBorderGlow.copy(alpha = 0.45f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 8.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            if (inputValue.text.isEmpty()) {
                                Text(
                                    text = when {
                                        isThinking -> "Queue a follow-up…"
                                        isPlanMode -> "Describe your plan…"
                                        else -> "Ask RAVAN"
                                    },
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = RavanTextMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            BasicTextField(
                                value = inputValue,
                                onValueChange = { inputValue = it },
                                textStyle = MaterialTheme.typography.bodyLarge.copy(color = RavanTextPrimary),
                                cursorBrush = SolidColor(RavanCyan),
                                maxLines = 6,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Default),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .onPreviewKeyEvent { event ->
                                        handleComposerKeyEvent(
                                            event = event,
                                            context = context,
                                            current = inputValue,
                                            onValueChange = { inputValue = it },
                                            onSend = { sendCurrent() },
                                            onFeedback = { shortcutFeedback = it }
                                        )
                                    }
                                    .testTag("chat_input")
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            IconButton(
                                onClick = { showAttachMenu = !showAttachMenu },
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(if (showAttachMenu) RavanBlue.copy(alpha = 0.22f) else Color.Transparent)
                                    .testTag("chat_attach_button")
                            ) {
                                Icon(
                                    imageVector = if (showAttachMenu) Icons.Rounded.Close else Icons.Rounded.Add,
                                    contentDescription = if (showAttachMenu) "Close action menu" else "Add files, analyze, or tools",
                                    tint = if (showAttachMenu) RavanCyan else RavanTextPrimary
                                )
                            }

                            // Compact Think / Plan pill toggle
                            Surface(
                                color = if (isPlanMode) RavanCyan.copy(alpha = 0.16f) else Color.Transparent,
                                shape = CircleShape,
                                border = BorderStroke(
                                    1.dp,
                                    if (isPlanMode) RavanCyan.copy(alpha = 0.65f) else Color.Transparent
                                ),
                                onClick = {
                                    onSetChatMode(if (isPlanMode) ChatMode.DEFAULT else ChatMode.PLAN)
                                },
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("composer_think_toggle")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.Psychology,
                                        contentDescription = "Toggle Think / Plan mode",
                                        tint = if (isPlanMode) RavanCyan else RavanTextMuted,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = "Think",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (isPlanMode) RavanCyan else RavanTextMuted
                                    )
                                }
                            }

                            IconButton(
                                onClick = {
                                    if (shareState.isSharing) {
                                        com.example.screen.RavanScreenShareService.stop(context)
                                    } else {
                                        onBeforeSystemPicker()
                                        val mgr = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                                        chatScreenShareLauncher.launch(mgr.createScreenCaptureIntent())
                                    }
                                },
                                modifier = Modifier.testTag("chat_screen_share_button")
                            ) {
                                Icon(
                                    imageVector = if (shareState.isSharing) Icons.Rounded.StopScreenShare else Icons.Rounded.ScreenShare,
                                    contentDescription = if (shareState.isSharing) "Stop live screen share" else "Share live screen in this chat",
                                    tint = if (shareState.isSharing) RavanCyan else RavanTextMuted,
                                    modifier = Modifier.size(20.dp)
                                )
                            }

                            Spacer(modifier = Modifier.weight(1f))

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
                                    onClick = { triggerMic(autoSend = true) },
                                    modifier = Modifier.testTag("chat_mic_button")
                                ) {
                                    Icon(Icons.Rounded.Mic, contentDescription = "Auto-send voice in chat", tint = RavanCyan)
                                }
                            }

                            IconButton(
                                onClick = { sendCurrent() },
                                modifier = Modifier
                                    .padding(end = 2.dp)
                                    .clip(CircleShape)
                                    .background(if (isPlanMode) RavanCyan else RavanBlue)
                                    .testTag("chat_send_button")
                            ) {
                                Icon(
                                    imageVector = if (isThinking) Icons.Rounded.Schedule else Icons.AutoMirrored.Rounded.Send,
                                    contentDescription = if (isThinking) "Queue message" else "Send",
                                    tint = if (isPlanMode) RavanBgDeep else Color.White,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
                ComposerShortcutBar(
                    hasText = inputValue.text.isNotEmpty(),
                    feedback = shortcutFeedback,
                    onPaste = {
                        val (next, msg) = ComposerClipboard.paste(context, inputValue)
                        inputValue = next
                        shortcutFeedback = msg
                    },
                    onCopy = { shortcutFeedback = ComposerClipboard.copy(context, inputValue) },
                    onCut = {
                        val (next, msg) = ComposerClipboard.cut(context, inputValue)
                        inputValue = next
                        shortcutFeedback = msg
                    },
                    onSelectAll = {
                        val (next, msg) = ComposerClipboard.selectAll(inputValue)
                        inputValue = next
                        shortcutFeedback = msg
                    },
                    onNewLine = {
                        inputValue = ComposerClipboard.insertAtCursor(inputValue, "\n")
                        shortcutFeedback = "New line"
                    },
                    tagPrefix = "chat"
                )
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
                    val sumListState = rememberLazyListState()
                    LazyColumn(
                        state = sumListState,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .height(220.dp)
                            .ravanLazyVerticalScrollbar(sumListState)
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
                    val branchListState = rememberLazyListState()
                    LazyColumn(
                        state = branchListState,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .height(160.dp)
                            .ravanLazyVerticalScrollbar(branchListState)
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
                val noteListState = rememberLazyListState()
                LazyColumn(
                    state = noteListState,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .heightIn(max = 280.dp)
                        .ravanLazyVerticalScrollbar(noteListState)
                ) {
                    items(vaultNotes.take(25), key = { it.id }) { note ->
                        val body = remember(note.id, note.updatedAt) { repository.decryptNoteContent(note) }
                        Surface(
                            color = RavanSurface,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, RavanBorderSubtle),
                            onClick = {
                                val snippet = "[Note: ${note.title} (${note.category})]\n${body.take(800)}"
                                val cur = inputValue.text
                                val next = if (cur.isBlank()) snippet else "$cur\n\n$snippet"
                                inputValue = TextFieldValue(next, TextRange(next.length))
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
    onSpeak: () -> Unit,
    currentVote: Int = 0,
    isContinuing: Boolean = false,
    onVote: (Int) -> Unit = {},
    onContinue: () -> Unit = {},
    onRetry: () -> Unit = {},
    onBranch: () -> Unit = {},
    onAddToProjectSources: () -> Unit = {}
) {
    val context = LocalContext.current
    var menuExpanded by remember { mutableStateOf(false) }
    val incompleteReason = remember(message.responseText) {
        AnswerContinuationHelper.detectIncomplete(message.responseText)
    }
    val formattedTime = remember(message.createdAt) {
        formatChatTimestamp(message.createdAt)
    }
    val shareResponse: () -> Unit = {
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, message.responseText)
        }
        context.startActivity(Intent.createChooser(shareIntent, "Share RAVAN reply"))
    }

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

                        if (incompleteReason != null) {
                            Surface(
                                color = RavanCyan.copy(alpha = 0.14f),
                                shape = RoundedCornerShape(999.dp),
                                border = BorderStroke(1.dp, RavanCyan.copy(alpha = 0.4f))
                            ) {
                                Text(
                                    text = "Incomplete",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = RavanCyan,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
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

                    if (incompleteReason != null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Surface(
                            onClick = onContinue,
                            enabled = !isContinuing,
                            color = RavanBlue.copy(alpha = 0.2f),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, RavanCyan.copy(alpha = 0.55f)),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("continue_answer_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (isContinuing) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = RavanCyan
                                    )
                                } else {
                                    Icon(
                                        Icons.Rounded.PlayArrow,
                                        contentDescription = "Continue answer",
                                        tint = RavanCyan,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Text(
                                    text = if (isContinuing) "Continuing from here…" else "Continue from here (${incompleteReason.label})",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = RavanCyan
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

                    Spacer(modifier = Modifier.height(4.dp))
                    // Bottom feedback & action bar matching the reference layout:
                    // Copy • Thumbs Up • Thumbs Down • Speak • Share • ... More
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Start
                    ) {
                        IconButton(
                            onClick = onCopy,
                            modifier = Modifier.testTag("reply_copy_button")
                        ) {
                            Icon(
                                Icons.Rounded.ContentCopy,
                                contentDescription = "Copy response",
                                tint = RavanTextSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(
                            onClick = { onVote(1) },
                            modifier = Modifier.testTag("reply_thumb_up_button")
                        ) {
                            Icon(
                                if (currentVote == 1) Icons.Rounded.ThumbUp else Icons.Rounded.ThumbUpOffAlt,
                                contentDescription = "Helpful answer",
                                tint = if (currentVote == 1) RavanCyan else RavanTextSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(
                            onClick = { onVote(-1) },
                            modifier = Modifier.testTag("reply_thumb_down_button")
                        ) {
                            Icon(
                                if (currentVote == -1) Icons.Rounded.ThumbDown else Icons.Rounded.ThumbDownOffAlt,
                                contentDescription = "Answer needs work",
                                tint = if (currentVote == -1) RavanRed else RavanTextSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(
                            onClick = onSpeak,
                            modifier = Modifier.testTag("reply_speak_button")
                        ) {
                            Icon(
                                Icons.Rounded.VolumeUp,
                                contentDescription = "Read answer aloud",
                                tint = RavanTextSecondary,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        IconButton(
                            onClick = shareResponse,
                            modifier = Modifier.testTag("reply_share_button")
                        ) {
                            Icon(
                                Icons.Rounded.Share,
                                contentDescription = "Share answer",
                                tint = RavanTextSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Box {
                            IconButton(
                                onClick = { menuExpanded = true },
                                modifier = Modifier.testTag("reply_more_button")
                            ) {
                                Surface(
                                    color = if (menuExpanded) RavanSurfaceHigh else Color.Transparent,
                                    shape = CircleShape
                                ) {
                                    Icon(
                                        Icons.Rounded.MoreHoriz,
                                        contentDescription = "More reply actions",
                                        tint = if (menuExpanded) RavanCyan else RavanTextSecondary,
                                        modifier = Modifier.padding(4.dp).size(19.dp)
                                    )
                                }
                            }
                            DropdownMenu(
                                expanded = menuExpanded,
                                onDismissRequest = { menuExpanded = false },
                                shape = RoundedCornerShape(18.dp),
                                containerColor = RavanSurfaceElevated,
                                border = BorderStroke(1.dp, RavanBorderSubtle)
                            ) {
                                Text(
                                    text = formattedTime,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = RavanTextMuted,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                                )
                                DropdownMenuItem(
                                    leadingIcon = {
                                        Icon(
                                            Icons.Rounded.Refresh,
                                            contentDescription = null,
                                            tint = RavanTextPrimary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    },
                                    text = { Text("Retry", color = RavanTextPrimary) },
                                    onClick = { menuExpanded = false; onRetry() },
                                    modifier = Modifier.testTag("reply_menu_retry")
                                )
                                DropdownMenuItem(
                                    leadingIcon = {
                                        Icon(
                                            Icons.Rounded.AltRoute,
                                            contentDescription = null,
                                            tint = RavanTextPrimary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    },
                                    text = { Text("Branch in new chat", color = RavanTextPrimary) },
                                    onClick = { menuExpanded = false; onBranch() },
                                    modifier = Modifier.testTag("reply_menu_branch")
                                )
                                DropdownMenuItem(
                                    leadingIcon = {
                                        Icon(
                                            Icons.Rounded.CreateNewFolder,
                                            contentDescription = null,
                                            tint = RavanTextPrimary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    },
                                    text = { Text("Add to project sources", color = RavanTextPrimary) },
                                    onClick = { menuExpanded = false; onAddToProjectSources() },
                                    modifier = Modifier.testTag("reply_menu_add_source")
                                )
                                HorizontalDivider(color = RavanBorderSubtle, modifier = Modifier.padding(vertical = 4.dp))
                                DropdownMenuItem(
                                    leadingIcon = {
                                        Icon(
                                            Icons.Rounded.BookmarkAdd,
                                            contentDescription = null,
                                            tint = RavanBlueSoft,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    },
                                    text = { Text("Save to notes", color = RavanTextPrimary) },
                                    onClick = { menuExpanded = false; onSaveToNotes() }
                                )
                                if (!message.promptDeleted) {
                                    DropdownMenuItem(
                                        text = { Text("Delete prompt only", color = RavanTextSecondary) },
                                        onClick = { menuExpanded = false; onDeletePromptOnly() }
                                    )
                                }
                                DropdownMenuItem(
                                    text = { Text("Delete response only", color = RavanTextSecondary) },
                                    onClick = { menuExpanded = false; onDeleteResponseOnly() }
                                )
                                if (message.attachmentName != null) {
                                    DropdownMenuItem(
                                        text = { Text("Remove attached copy only", color = RavanTextSecondary) },
                                        onClick = { menuExpanded = false; onDeleteAttachmentOnly() }
                                    )
                                }
                                DropdownMenuItem(
                                    leadingIcon = {
                                        Icon(
                                            Icons.Rounded.DeleteOutline,
                                            contentDescription = null,
                                            tint = RavanRed,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    },
                                    text = { Text("Delete both", color = RavanRed) },
                                    onClick = { menuExpanded = false; onDeleteBoth() }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun formatChatTimestamp(timestampMs: Long): String {
    val msgCal = Calendar.getInstance().apply { timeInMillis = timestampMs }
    val nowCal = Calendar.getInstance()
    val timeText = SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(timestampMs))
    val sameYear = msgCal.get(Calendar.YEAR) == nowCal.get(Calendar.YEAR)
    return when {
        sameYear && msgCal.get(Calendar.DAY_OF_YEAR) == nowCal.get(Calendar.DAY_OF_YEAR) ->
            "Today, $timeText"
        sameYear && msgCal.get(Calendar.DAY_OF_YEAR) == nowCal.get(Calendar.DAY_OF_YEAR) - 1 ->
            "Yesterday, $timeText"
        else -> SimpleDateFormat("MMM d, h:mm a", Locale.getDefault()).format(Date(timestampMs))
    }
}

@Composable
private fun RichComposerMenuItem(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    subtitle: String,
    highlighted: Boolean = false,
    onClick: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(if (highlighted) RavanBlue.copy(alpha = 0.22f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .testTag("composer_menu_${title.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_')}")
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(20.dp)
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = if (highlighted) RavanCyan else RavanTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = RavanTextMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

