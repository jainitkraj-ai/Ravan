package com.example.ui.viewmodel

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.RavanApplication
import com.example.ai.AiReply
import com.example.ai.AiRepository
import com.example.ai.ChatMode
import com.example.ai.LocalOfflineAiEngine
import com.example.ai.ProjectSnapshot
import com.example.core.AdvancedAnalysisEngine
import com.example.core.AutomationEngine
import com.example.core.AutomationMode
import com.example.core.AutomationRun
import com.example.core.AutomationStep
import com.example.core.CommandParser
import com.example.core.DeviceResourceSnapshot
import com.example.core.DeviceTelemetry
import com.example.core.GgufHeaderParser
import com.example.core.LocalModelRuntime
import com.example.core.LocalRagEngine
import com.example.core.ParsedCommand
import com.example.core.ProjectFolderFile
import com.example.core.ProjectFolderManager
import com.example.core.RagQueryResult
import com.example.core.RagSourceDocument
import com.example.core.RagSourceKind
import com.example.core.RavanLanguage
import com.example.core.RavanNotifier
import com.example.core.RavanStatus
import com.example.core.StepStatus
import com.example.core.TargetExternalApp
import com.example.core.UnlinkedLlamaCppRuntime
import com.example.data.ActivityLogEntity
import com.example.data.ChatThreadEntity
import com.example.data.CustomAnswerEntity
import com.example.data.DecryptedChatMessage
import com.example.data.MemoryNoteEntity
import com.example.data.ProjectEntity
import com.example.data.ProjectProposalEntity
import com.example.data.RavanRepository
import com.example.data.RavanSettingsState
import com.example.data.SavedWorkflowEntity
import com.example.data.SearchHit
import com.example.data.TaskResponsibilityEntity
import com.example.overlay.OverlayStateHolder
import com.example.overlay.RavanOverlayService
import com.example.voice.OnDeviceSpeechManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class LiveScreenSession(
    val sourceLabel: String = "",
    val sourceUri: String? = null,
    val extractedText: String = "",
    val question: String = "",
    val watchOnly: Boolean = false,
    val formAssistMode: Boolean = false,
    val recordedSteps: List<String> = emptyList(),
    val reply: AiReply? = null,
    val isLoading: Boolean = false
)

data class CameraCoachSession(
    val mode: String = "Inspect",
    val question: String = "",
    val reply: AiReply? = null,
    val isLoading: Boolean = false,
    val isCoachActive: Boolean = false
)

data class LiveVoiceState(
    val lastSpokenInput: String = "",
    val lastReply: AiReply? = null,
    val silenceSecondsRemaining: Int = 8,
    val isThinking: Boolean = false,
    val statusNote: String = "Tap the orb to speak (on-device private mic)."
)

data class CodeHelperState(
    val codeInput: String = "",
    val errorInput: String = "",
    val reply: AiReply? = null,
    val isLoading: Boolean = false
)

data class QueuedChatMessage(
    val id: Long = System.nanoTime(),
    val text: String,
    val attachmentName: String? = null,
    val attachmentUri: String? = null,
    val mode: ChatMode = ChatMode.DEFAULT
)

class RavanViewModel(
    private val app: Application,
    val repository: RavanRepository,
    val aiRepository: AiRepository,
    val speechManager: OnDeviceSpeechManager
) : AndroidViewModel(app) {

    val settings: StateFlow<RavanSettingsState> = repository.preferences.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), RavanSettingsState())

    val threads: StateFlow<List<ChatThreadEntity>> = repository.threads
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val memoryNotes: StateFlow<List<MemoryNoteEntity>> = repository.memoryNotes
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val customAnswers: StateFlow<List<CustomAnswerEntity>> = repository.customAnswers
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val projects: StateFlow<List<ProjectEntity>> = repository.projects
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val pendingProposals: StateFlow<List<ProjectProposalEntity>> = repository.pendingProposals
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val tasks: StateFlow<List<TaskResponsibilityEntity>> = repository.tasks
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val workflows: StateFlow<List<SavedWorkflowEntity>> = repository.workflows
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val activityLogs: StateFlow<List<ActivityLogEntity>> = repository.activityLogs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _activeThreadId = MutableStateFlow<Long?>(null)
    val activeThreadId: StateFlow<Long?> = _activeThreadId.asStateFlow()

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val activeMessages: StateFlow<List<DecryptedChatMessage>> = _activeThreadId
        .flatMapLatest { id ->
            if (id == null) flowOf(emptyList()) else repository.observeMessages(id)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _status = MutableStateFlow(RavanStatus.WAITING_FOR_PHRASE)
    val status: StateFlow<RavanStatus> = _status.asStateFlow()

    private val _isChatThinking = MutableStateFlow(false)
    val isChatThinking: StateFlow<Boolean> = _isChatThinking.asStateFlow()

    private val _queuedMessages = MutableStateFlow<List<QueuedChatMessage>>(emptyList())
    val queuedMessages: StateFlow<List<QueuedChatMessage>> = _queuedMessages.asStateFlow()

    private val _chatMode = MutableStateFlow(ChatMode.DEFAULT)
    val chatMode: StateFlow<ChatMode> = _chatMode.asStateFlow()

    private val _automationMode = MutableStateFlow(AutomationMode.HANDLE_YOURSELF)
    val automationMode: StateFlow<AutomationMode> = _automationMode.asStateFlow()

    private val _automationRun = MutableStateFlow<AutomationRun?>(null)
    val automationRun: StateFlow<AutomationRun?> = _automationRun.asStateFlow()

    private val _pendingSharedResult = MutableStateFlow<String?>(null)
    val pendingSharedResult: StateFlow<String?> = _pendingSharedResult.asStateFlow()

    private val _showFloatingPanel = MutableStateFlow(false)
    val showFloatingPanel: StateFlow<Boolean> = _showFloatingPanel.asStateFlow()

    val isSystemOverlayRunning: StateFlow<Boolean> = OverlayStateHolder.isRunning

    private val _projectFilesVersion = MutableStateFlow(0)
    val projectFilesVersion: StateFlow<Int> = _projectFilesVersion.asStateFlow()

    private var pendingOverlayQuery: String? = null

    // Lock defaults to true until settings load (fingerprint-first privacy!)
    private val _isAppLocked = MutableStateFlow(true)
    val isAppLocked: StateFlow<Boolean> = _isAppLocked.asStateFlow()

    private val _hasPendingShare = MutableStateFlow(false)
    val hasPendingShare: StateFlow<Boolean> = _hasPendingShare.asStateFlow()

    private val _navigateRequestRoute = MutableStateFlow<String?>(null)
    val navigateRequestRoute: StateFlow<String?> = _navigateRequestRoute.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    private val _pendingWakeTestPhrase = MutableStateFlow<String?>(null)
    val pendingWakeTestPhrase: StateFlow<String?> = _pendingWakeTestPhrase.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _searchFilter = MutableStateFlow("All")
    val searchFilter: StateFlow<String> = _searchFilter.asStateFlow()

    private val _searchResults = MutableStateFlow<List<SearchHit>>(emptyList())
    val searchResults: StateFlow<List<SearchHit>> = _searchResults.asStateFlow()

    private val _liveScreen = MutableStateFlow(LiveScreenSession())
    val liveScreen: StateFlow<LiveScreenSession> = _liveScreen.asStateFlow()

    private val _cameraCoach = MutableStateFlow(CameraCoachSession())
    val cameraCoach: StateFlow<CameraCoachSession> = _cameraCoach.asStateFlow()

    private val _liveVoice = MutableStateFlow(LiveVoiceState())
    val liveVoice: StateFlow<LiveVoiceState> = _liveVoice.asStateFlow()

    private val _codeHelper = MutableStateFlow(CodeHelperState())
    val codeHelper: StateFlow<CodeHelperState> = _codeHelper.asStateFlow()

    private val _telemetry = MutableStateFlow(DeviceTelemetry.snapshot(app))
    val telemetry: StateFlow<DeviceResourceSnapshot> = _telemetry.asStateFlow()

    // Plug-in hook for native llama.cpp ARM64 runtime once exported to Android Studio
    val localModelRuntime: LocalModelRuntime = UnlinkedLlamaCppRuntime()

    private val _isImportingGguf = MutableStateFlow(false)
    val isImportingGguf: StateFlow<Boolean> = _isImportingGguf.asStateFlow()

    private var silenceJob: Job? = null
    private var chatJob: Job? = null
    private var lockEvaluatedOnce = false
    private var suppressNextAutoLock = false

    val isSpeaking: StateFlow<Boolean> = speechManager.isSpeaking
    val isListening: StateFlow<Boolean> = speechManager.isListening
    val partialTranscript: StateFlow<String> = speechManager.partialTranscript
    val rmsLevel: StateFlow<Float> = speechManager.rmsLevel
    val onDeviceSpeechAvailable: StateFlow<Boolean> = speechManager.onDeviceSpeechAvailable

    init {
        viewModelScope.launch {
            settings.collect { s ->
                if (!lockEvaluatedOnce) {
                    _isAppLocked.value = s.fingerprintLockEnabled
                    lockEvaluatedOnce = true
                }
                if (!s.wakeListeningEnabled && _status.value == RavanStatus.WAITING_FOR_PHRASE) {
                    _status.value = RavanStatus.OFF
                } else if (s.wakeListeningEnabled && _status.value == RavanStatus.OFF) {
                    _status.value = RavanStatus.WAITING_FOR_PHRASE
                }
            }
        }
    }

    fun suppressAutoLockOnce() {
        suppressNextAutoLock = true
    }

    fun onAppBackgrounded() {
        if (suppressNextAutoLock) {
            suppressNextAutoLock = false
            return
        }
        if (settings.value.fingerprintLockEnabled) {
            _isAppLocked.value = true
        }
    }

    fun consumeNavigationRequest() {
        _navigateRequestRoute.value = null
    }

    fun clearToast() {
        _toastMessage.value = null
    }

    fun notify(msg: String) {
        _toastMessage.value = msg
    }

    fun refreshTelemetry() {
        _telemetry.value = DeviceTelemetry.snapshot(app)
    }

    fun unlockApp() {
        _isAppLocked.value = false
        val queuedOverlay = pendingOverlayQuery
        if (!queuedOverlay.isNullOrBlank()) {
            pendingOverlayQuery = null
            _navigateRequestRoute.value = "chats"
            sendChatMessage(queuedOverlay)
            return
        }
        if (_hasPendingShare.value) {
            _hasPendingShare.value = false
            _navigateRequestRoute.value = "live_view"
            notify("Opened shared content safely in Live View.")
        }
    }

    fun handleOverlayQuery(query: String) {
        val clean = query.trim()
        if (clean.isBlank()) return
        if (_isAppLocked.value) {
            pendingOverlayQuery = clean
            notify("Unlock with fingerprint to process your panel question.")
        } else {
            _navigateRequestRoute.value = "chats"
            sendChatMessage(clean)
        }
    }

    fun lockApp() {
        if (settings.value.fingerprintLockEnabled) {
            _isAppLocked.value = true
        } else {
            notify("Enable Fingerprint to Open App in Settings first.")
        }
    }

    fun toggleFloatingPanel(show: Boolean) {
        _showFloatingPanel.value = show
    }

    fun setPanelSize(widthFraction: Float, heightDp: Int) {
        val wf = widthFraction.coerceIn(0.68f, 1.0f)
        val hd = heightDp.coerceIn(200, 620)
        OverlayStateHolder.updateSize(wf, hd)
        app.getSharedPreferences("ravan_overlay_size", android.content.Context.MODE_PRIVATE).edit()
            .putFloat("width_fraction", wf)
            .putInt("height_dp", hd)
            .apply()
        viewModelScope.launch {
            repository.preferences.setPanelSize(wf, hd)
        }
    }

    fun syncOverlaySizeToPreferences() {
        val wf = OverlayStateHolder.lastWidthFraction.value
        val hd = OverlayStateHolder.lastHeightDp.value
        viewModelScope.launch {
            repository.preferences.setPanelSize(wf, hd)
        }
    }

    fun startSystemOverlay(startExpanded: Boolean = true) {
        suppressAutoLockOnce()
        RavanOverlayService.start(app, settings.value.wakePhrase, startExpanded)
        viewModelScope.launch {
            repository.preferences.setOverlayPanelEnabled(true)
            repository.logActivity("system", "Started resizable floating panel overlay (\"${settings.value.wakePhrase}\").")
        }
        notify("Floating RAVAN panel ON over other apps. Drag edges to resize.")
    }

    fun stopSystemOverlay() {
        RavanOverlayService.stop(app)
        viewModelScope.launch {
            repository.preferences.setOverlayPanelEnabled(false)
            repository.logActivity("system", "Stopped floating panel overlay.")
        }
        notify("Floating overlay turned OFF.")
    }

    fun selectThread(threadId: Long?) {
        _activeThreadId.value = threadId
    }

    fun summarizeSelectedChat(targetThreadId: Long, saveToNotes: Boolean = false) {
        viewModelScope.launch {
            _isChatThinking.value = true
            _status.value = RavanStatus.THINKING
            try {
                val targetTitle = threads.value.firstOrNull { it.id == targetThreadId }?.title ?: "Selected Chat"
                val transcript = repository.buildThreadTranscript(targetThreadId)
                val summary = if (transcript.isBlank()) {
                    "No messages found inside \"$targetTitle\" yet."
                } else {
                    AdvancedAnalysisEngine.analyzeAndSummarizeConversation(
                        chatTitle = targetTitle,
                        rawConversation = transcript
                    )
                }

                val destThreadId = _activeThreadId.value ?: targetThreadId.also { _activeThreadId.value = it }
                if (settings.value.saveOwnChats) {
                    repository.saveChatTurn(
                        threadId = destThreadId,
                        promptRaw = "Analyze and summarize chat: $targetTitle",
                        responseRaw = summary,
                        sourceRef = "Chat Summary"
                    )
                }
                if (saveToNotes && transcript.isNotBlank()) {
                    repository.saveMemoryNote(
                        title = "Summary: ${targetTitle.take(44)}",
                        content = summary,
                        category = "excerpt",
                        sourceChatId = targetThreadId
                    )
                    notify("Chat analyzed, summarized & saved to Notes.")
                } else {
                    notify("Summarized \"$targetTitle\" offline (no model used).")
                }
                repository.logActivity("did", "Analyzed & summarized chat '$targetTitle' locally.")
            } finally {
                _isChatThinking.value = false
                _status.value = if (settings.value.wakeListeningEnabled) RavanStatus.WAITING_FOR_PHRASE else RavanStatus.OFF
            }
        }
    }

    /**
     * Creates a new non-destructive chat branch from any existing thread.
     * The parent thread and its prior notes remain untouched. A full local summary
     * is saved to encrypted Notes and seeded into the branch for permanent context recall.
     */
    fun branchChat(parentThreadId: Long, customName: String = "") {
        viewModelScope.launch {
            _isChatThinking.value = true
            _status.value = RavanStatus.THINKING
            try {
                val parentTitle = threads.value.firstOrNull { it.id == parentThreadId }?.title ?: "Parent Chat"
                val parentInherited = repository.getBranchSummaryNotesForThread(parentThreadId)
                val parentTranscript = repository.buildThreadTranscript(parentThreadId)
                val fullContextForSummary = buildString {
                    if (parentInherited.isNotEmpty()) {
                        append("[Prior Branch Context]\n")
                        parentInherited.forEach { append("${it.content}\n\n") }
                    }
                    if (parentTranscript.isNotBlank()) {
                        append(parentTranscript)
                    }
                }.trim()

                val summary = if (fullContextForSummary.isBlank()) {
                    "No messages were saved in \"$parentTitle\" yet. Original chat remains untouched — continue exploring your new branch here."
                } else {
                    AdvancedAnalysisEngine.analyzeAndSummarizeConversation(
                        chatTitle = parentTitle,
                        rawConversation = fullContextForSummary
                    )
                }

                val branchTitle = customName.trim().ifBlank {
                    val base = "${parentTitle.take(28)} • Branch"
                    val existingTitles = threads.value.map { it.title.lowercase() }.toSet()
                    if (!existingTitles.contains(base.lowercase())) {
                        base
                    } else {
                        var num = 2
                        while (existingTitles.contains("$base #$num".lowercase())) {
                            num++
                        }
                        "$base #$num"
                    }
                }
                val newThreadId = repository.createBranchFromThread(
                    parentThreadId = parentThreadId,
                    parentTitle = parentTitle,
                    branchName = branchTitle,
                    summaryText = summary
                )
                _activeThreadId.value = newThreadId
                notify("Branched '$branchTitle' — summary saved in Notes & parent untouched.")
            } finally {
                _isChatThinking.value = false
                _status.value = if (settings.value.wakeListeningEnabled) RavanStatus.WAITING_FOR_PHRASE else RavanStatus.OFF
            }
        }
    }

    fun setChatMode(mode: ChatMode) {
        _chatMode.value = mode
        notify(
            if (mode == ChatMode.PLAN) "Plan mode ON — pulls all chat notes & auto-saves to Notes."
            else "Default mode — direct plan edits still auto-log updates."
        )
    }

    suspend fun readAttachmentPreview(uri: Uri, label: String): String {
        val isTextLike = label.endsWith(".txt", true) ||
            label.endsWith(".md", true) ||
            label.endsWith(".json", true) ||
            label.endsWith(".csv", true) ||
            label.endsWith(".log", true) ||
            label.endsWith(".kt", true) ||
            label.endsWith(".java", true) ||
            label.endsWith(".py", true) ||
            label.endsWith(".xml", true) ||
            label.endsWith(".sql", true) ||
            label.endsWith(".js", true) ||
            label.endsWith(".ts", true)
        if (!isTextLike) return ""
        return readTextFromUri(uri).take(12_000)
    }

    /**
     * Handle Share-to-RAVAN (ACTION_SEND) from Chrome, WhatsApp, Files, etc.
     * Content waits safely behind fingerprint lock when lock is enabled.
     */
    fun handleSharedContent(sharedText: String?, sharedUri: Uri?, mimeType: String?) {
        if (sharedText.isNullOrBlank() && sharedUri == null) return

        viewModelScope.launch {
            val label = when {
                sharedUri != null -> sharedUri.lastPathSegment ?: "Shared ${mimeType ?: "item"}"
                !sharedText.isNullOrBlank() -> "Shared Text"
                else -> "Shared Item"
            }

            val loadedText = when {
                !sharedText.isNullOrBlank() -> sharedText.take(64_000)
                sharedUri != null && (mimeType?.startsWith("text/") == true || mimeType == "application/json") ->
                    readTextFromUri(sharedUri)
                else -> ""
            }

            _liveScreen.value = _liveScreen.value.copy(
                sourceLabel = label,
                sourceUri = sharedUri?.toString(),
                extractedText = loadedText,
                reply = null
            )

            repository.logActivity("saw", "Received shared content: $label (kept strictly local).")

            if (loadedText.isNotBlank()) {
                val activeRun = _automationRun.value
                val waitingForHandoff = activeRun?.steps?.any {
                    it.status == StepStatus.NEEDS_HANDOFF || it.status == StepStatus.NEEDS_PERMISSION
                } == true
                if (waitingForHandoff) {
                    _pendingSharedResult.value = loadedText
                }
                askLiveScreen("Explain this shared content clearly.")
            }

            if (_isAppLocked.value) {
                _hasPendingShare.value = true
            } else {
                val hasWaitingRun = _automationRun.value?.steps?.any { it.status == StepStatus.NEEDS_HANDOFF } == true
                if (hasWaitingRun && loadedText.isNotBlank()) {
                    _navigateRequestRoute.value = "tasks"
                    notify("Shared AI reply received — review & apply to your active step.")
                } else {
                    _navigateRequestRoute.value = "live_view"
                    notify("Opened shared content in Live View.")
                }
            }
        }
    }

    private suspend fun readTextFromUri(uri: Uri): String = withContext(Dispatchers.IO) {
        runCatching {
            app.contentResolver.openInputStream(uri)?.use { stream ->
                val bytes = stream.readBytes().take(64_000).toByteArray()
                String(bytes, Charsets.UTF_8)
            }.orEmpty()
        }.getOrDefault("")
    }

    /**
     * Master Rule E: Immediate stop for speaking, listening, screen viewing, and actions.
     */
    fun stopAll() {
        speechManager.stopListening()
        speechManager.stopSpeaking()
        silenceJob?.cancel()
        chatJob?.cancel()
        chatJob = null
        _isChatThinking.value = false
        _cameraCoach.value = _cameraCoach.value.copy(isCoachActive = false, isLoading = false)
        _liveScreen.value = _liveScreen.value.copy(isLoading = false)
        _liveVoice.value = _liveVoice.value.copy(
            isThinking = false,
            silenceSecondsRemaining = 8,
            statusNote = "Stopped."
        )
        _status.value = if (settings.value.wakeListeningEnabled) RavanStatus.WAITING_FOR_PHRASE else RavanStatus.OFF
        viewModelScope.launch {
            repository.logActivity("did", "Stopped all active speech, listening, and tasks.")
        }
        notify("Stopped everything.")
    }

    fun sendChatMessage(
        rawInput: String,
        attachmentName: String? = null,
        attachmentUri: String? = null,
        overrideMode: ChatMode? = null
    ) {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty() && attachmentName == null) return
        val modeToUse = overrideMode ?: _chatMode.value

        val parsed = CommandParser.parse(trimmed, settings.value.wakePhrase)
        when (parsed) {
            is ParsedCommand.StopAll -> {
                stopAll()
                return
            }
            is ParsedCommand.WakeListeningOff -> {
                viewModelScope.launch {
                    repository.preferences.setWakeListening(false)
                    _status.value = RavanStatus.OFF
                    repository.logActivity("system", "Wake phrase listening turned OFF via command.")
                    notify("Wake listening turned OFF. Use the mic button to talk.")
                }
                return
            }
            is ParsedCommand.WakeListeningOn -> {
                viewModelScope.launch {
                    repository.preferences.setWakeListening(true)
                    _status.value = RavanStatus.WAITING_FOR_PHRASE
                    repository.logActivity("system", "Wake phrase listening turned ON.")
                    notify("Wake listening turned ON for \"${settings.value.wakePhrase}\".")
                }
                return
            }
            is ParsedCommand.SetWakePhrase -> {
                _pendingWakeTestPhrase.value = parsed.phrase
                notify("Test \"${parsed.phrase}\" aloud or tap Save Phrase.")
                return
            }
            is ParsedCommand.SetTheftPhrase -> {
                viewModelScope.launch {
                    repository.preferences.setTheftMode(true, parsed.phrase)
                    repository.logActivity("security", "Theft mode enabled with custom phrase.")
                    notify("Theft mode ON. Camera indicator always stays visible.")
                }
                return
            }
            is ParsedCommand.TheftOff -> {
                viewModelScope.launch {
                    repository.preferences.setTheftMode(false)
                    repository.logActivity("security", "Theft mode turned OFF.")
                    notify("Theft mode turned OFF.")
                }
                return
            }
            is ParsedCommand.PermissionGrant -> {
                viewModelScope.launch {
                    repository.preferences.setChatPermissionNote(parsed.scope)
                    repository.logActivity("security", "Task permission noted from chat: ${parsed.scope}")
                    notify("Permission noted. Android system switches still require manual approval.")
                }
                return
            }
            is ParsedCommand.PermissionRevoke -> {
                viewModelScope.launch {
                    repository.preferences.setChatPermissionNote("")
                    repository.logActivity("security", "Chat permission revoked by user.")
                    notify("Chat permission withdrawn.")
                }
                return
            }
            is ParsedCommand.ShareScreen -> {
                _navigateRequestRoute.value = "live_view"
                _status.value = RavanStatus.SEEING_SCREEN
                notify("Opened Live View — pick or share screen content.")
                return
            }
            is ParsedCommand.WatchOnly -> {
                _liveScreen.value = _liveScreen.value.copy(watchOnly = true)
                _navigateRequestRoute.value = "live_view"
                _status.value = RavanStatus.SEEING_SCREEN
                notify("Watch-Only mode active.")
                return
            }
            is ParsedCommand.StopSharing -> {
                _liveScreen.value = _liveScreen.value.copy(watchOnly = false)
                _status.value = if (settings.value.wakeListeningEnabled) RavanStatus.WAITING_FOR_PHRASE else RavanStatus.OFF
                notify("Screen sharing stopped.")
                return
            }
            is ParsedCommand.OpenPanel -> {
                _showFloatingPanel.value = true
                if (parsed.trailingQuery.isBlank()) {
                    notify("Panel opened! Drag edges to resize.")
                    return
                } else {
                    sendChatMessage(parsed.trailingQuery, attachmentName, attachmentUri, overrideMode)
                    return
                }
            }
            else -> Unit
        }

        if (_isChatThinking.value) {
            val item = QueuedChatMessage(
                text = trimmed,
                attachmentName = attachmentName,
                attachmentUri = attachmentUri,
                mode = modeToUse
            )
            _queuedMessages.value = _queuedMessages.value + item
            notify("Queued (#${_queuedMessages.value.size}) in ${modeToUse.label} mode.")
            return
        }

        launchChatQueueProcessor(trimmed, attachmentName, attachmentUri, modeToUse)
    }

    fun removeQueuedMessage(id: Long) {
        _queuedMessages.value = _queuedMessages.value.filterNot { it.id == id }
    }

    fun moveQueuedToTop(id: Long) {
        val current = _queuedMessages.value
        val target = current.find { it.id == id } ?: return
        _queuedMessages.value = listOf(target) + current.filterNot { it.id == id }
        notify("Moved message to front of queue.")
    }

    fun clearMessageQueue() {
        _queuedMessages.value = emptyList()
        notify("Cleared queued messages.")
    }

    private fun launchChatQueueProcessor(
        firstText: String,
        firstAttachmentName: String?,
        firstAttachmentUri: String?,
        firstMode: ChatMode
    ) {
        chatJob = viewModelScope.launch {
            var nextText: String? = firstText
            var nextAttName: String? = firstAttachmentName
            var nextAttUri: String? = firstAttachmentUri
            var nextMode: ChatMode = firstMode

            try {
                while (nextText != null) {
                    val trimmed = nextText
                    val attachmentName = nextAttName
                    val attachmentUri = nextAttUri
                    val currentMode = nextMode

                    _isChatThinking.value = true
                    _status.value = RavanStatus.THINKING

                    val isNewThread = _activeThreadId.value == null
                    val initialThreadTitle = trimmed.ifBlank { attachmentName ?: "Chat" }.take(48)
                    val threadId = _activeThreadId.value ?: repository.createThread(
                        initialThreadTitle
                    ).also { _activeThreadId.value = it }
                    val threadTitle = threads.value.firstOrNull { it.id == threadId }?.title ?: initialThreadTitle

                    val attachedPreview = if (attachmentUri != null && attachmentName != null) {
                        readAttachmentPreview(Uri.parse(attachmentUri), attachmentName)
                    } else ""
                    val promptForEngine = buildString {
                        append(trimmed.ifBlank { "Analyze attached item: $attachmentName" })
                        if (attachedPreview.isNotBlank()) {
                            append("\n\n[Attached File: $attachmentName]\n")
                            append(attachedPreview)
                        }
                    }

                    val queryMemoryMatches = repository.getRelevantMemoryMatches(promptForEngine)
                    val branchSummaries = repository.getBranchSummaryNotesForThread(threadId)
                    val memoryMatches = (branchSummaries + queryMemoryMatches).distinctBy { it.title }
                    val chatPlanNotes = repository.getPlanNotesForThread(threadId)
                    val customMatch = repository.findBestCustomAnswer(trimmed)
                    val currentThreadProjectId = threads.value.firstOrNull { it.id == threadId }?.projectId
                    val activeProject = currentThreadProjectId?.let { pid ->
                        projects.value.firstOrNull { it.id == pid }
                    } ?: projects.value.firstOrNull()
                    val projectSnapshot = activeProject?.let {
                        ProjectSnapshot(it.id, it.name, it.goal, it.decisions, it.status, it.nextSteps)
                    }
                    val activeTaskCount = tasks.value.count { it.enabled }

                    val reply = if (AdvancedAnalysisEngine.isChatSummaryCommand(trimmed)) {
                        val pastedBody = trimmed.lines().drop(1).joinToString("\n").trim()
                        val transcript = when {
                            attachedPreview.isNotBlank() -> attachedPreview
                            pastedBody.length >= 40 -> pastedBody
                            else -> buildString {
                                if (branchSummaries.isNotEmpty()) {
                                    append("[Inherited Branch Context]\n")
                                    branchSummaries.forEach { append("${it.content}\n\n") }
                                }
                                append(repository.buildThreadTranscript(threadId))
                            }.trim()
                        }
                        if (transcript.isBlank()) {
                            AiReply(
                                text = "There are no saved messages in this chat yet to analyze. Type a few messages, attach a chat `.txt` file, or tap **+ → Summarize a Chat** to pick another conversation!",
                                sourceRef = "Local Chat Analyzer (Offline)"
                            )
                        } else {
                            AiReply(
                                text = AdvancedAnalysisEngine.analyzeAndSummarizeConversation(
                                    chatTitle = threadTitle,
                                    rawConversation = transcript
                                ),
                                sourceRef = "Chat Summary"
                            )
                        }
                    } else if (LocalRagEngine.isRagQuery(trimmed)) {
                        val ragDocs = buildRagDocumentsForThread(
                            threadId = threadId,
                            extraAttachedLabel = attachmentName,
                            extraAttachedText = attachedPreview
                        )
                        val ragResult = withContext(Dispatchers.Default) {
                            LocalRagEngine.query(trimmed, ragDocs)
                        }
                        val hasModel = settings.value.ggufModelUri.isNotBlank()
                        AiReply(
                            text = LocalRagEngine.formatChatReply(ragResult, hasModel),
                            sourceRef = "Offline Hybrid RAG (${ragResult.hits.size} hit${if (ragResult.hits.size == 1) "" else "s"} • ${ragResult.latencyMs}ms)"
                        )
                    } else {
                        aiRepository.chatReply(
                            prompt = promptForEngine,
                            language = settings.value.language,
                            memoryMatches = memoryMatches,
                            customAnswerMatch = customMatch,
                            activeProject = projectSnapshot,
                            activeTaskCount = activeTaskCount,
                            chatMode = currentMode,
                            chatPlanNotes = chatPlanNotes
                        )
                    }

                    if (reply.planEntryToAppend != null) {
                        val (version, _) = repository.saveOrAppendPlanNote(
                            threadId = threadId,
                            threadTitle = threadTitle,
                            entryText = reply.planEntryToAppend,
                            modeLabel = reply.planEntryLabel ?: currentMode.label
                        )
                        notify(
                            if (version == 1) "Saved Plan v1 to encrypted Memory → Plans."
                            else "Appended Plan Update v$version — previous plans preserved."
                        )
                    } else if (reply.suggestedMemoryContent != null) {
                        repository.saveMemoryNote(
                            title = reply.suggestedMemoryTitle ?: "Saved Note",
                            content = reply.suggestedMemoryContent,
                            category = reply.suggestedMemoryCategory ?: "fact",
                            sourceChatId = threadId
                        )
                        if (currentThreadProjectId != null && activeProject != null) {
                            ProjectFolderManager.saveNoteFile(
                                app,
                                activeProject.name,
                                reply.suggestedMemoryTitle ?: "note_${System.currentTimeMillis()}",
                                reply.suggestedMemoryContent
                            )
                            _projectFilesVersion.value += 1
                        }
                    }

                    if (settings.value.saveOwnChats) {
                        val msgId = repository.saveChatTurn(
                            threadId = threadId,
                            promptRaw = trimmed.ifBlank { "Attached: $attachmentName" },
                            responseRaw = reply.text,
                            attachmentName = attachmentName,
                            attachmentUri = attachmentUri,
                            sourceRef = reply.sourceRef,
                            isSampleAi = reply.isSampleResponse,
                            updateTitleIfFirst = isNewThread || isGenericThreadTitle(threadTitle)
                        )
                        if (currentThreadProjectId != null && activeProject != null) {
                            ProjectFolderManager.appendChatTurn(
                                context = app,
                                projectName = activeProject.name,
                                threadId = threadId,
                                threadTitle = threadTitle,
                                promptText = trimmed.ifBlank { "Attached: $attachmentName" },
                                responseText = reply.text
                            )
                            _projectFilesVersion.value += 1
                        }
                        if (reply.proposedProjectNote != null && activeProject != null) {
                            repository.proposeProjectUpdate(
                                projectId = activeProject.id,
                                fieldName = reply.proposedField ?: "nextSteps",
                                proposedText = reply.proposedProjectNote,
                                reason = "Suggested from your conversation",
                                sourceChatId = msgId
                            )
                            notify("RAVAN proposed a project note update — review in Projects.")
                        }
                    }

                    if (settings.value.voiceAutoSpeak && _showFloatingPanel.value) {
                        speechManager.speak(reply.text, settings.value.language)
                    }

                    val queue = _queuedMessages.value
                    if (queue.isNotEmpty()) {
                        val popped = queue.first()
                        _queuedMessages.value = queue.drop(1)
                        nextText = popped.text
                        nextAttName = popped.attachmentName
                        nextAttUri = popped.attachmentUri
                        nextMode = popped.mode
                    } else {
                        nextText = null
                        nextAttName = null
                        nextAttUri = null
                    }
                }
            } finally {
                _isChatThinking.value = false
                _status.value = if (settings.value.wakeListeningEnabled) RavanStatus.WAITING_FOR_PHRASE else RavanStatus.OFF
                chatJob = null
            }
        }
    }

    fun confirmWakePhraseTest() {
        val phrase = _pendingWakeTestPhrase.value ?: return
        viewModelScope.launch {
            repository.preferences.setWakePhrase(phrase)
            repository.logActivity("system", "Updated wake phrase to \"$phrase\".")
            _pendingWakeTestPhrase.value = null
            notify("Wake phrase saved: \"$phrase\"")
        }
    }

    fun cancelWakePhraseTest() {
        _pendingWakeTestPhrase.value = null
    }

    // Direct dictation helper (used by ChatsScreen & Wake Phrase Tester)
    fun dictateOnce(onResult: (String) -> Unit, onError: (String) -> Unit) {
        _status.value = RavanStatus.LISTENING
        speechManager.startListening(
            language = settings.value.language,
            onResult = { text ->
                _status.value = if (settings.value.wakeListeningEnabled) RavanStatus.WAITING_FOR_PHRASE else RavanStatus.OFF
                onResult(text)
            },
            onError = { err ->
                _status.value = if (settings.value.wakeListeningEnabled) RavanStatus.WAITING_FOR_PHRASE else RavanStatus.OFF
                onError(err)
                notify(err)
            }
        )
    }

    // Selective deletion
    fun deletePromptOnly(id: Long) = viewModelScope.launch { repository.deletePromptOnly(id) }
    fun deleteResponseOnly(id: Long) = viewModelScope.launch { repository.deleteResponseOnly(id) }
    fun deleteAttachmentOnly(id: Long) = viewModelScope.launch { repository.deleteAttachmentOnly(id) }
    fun deleteMessageBoth(id: Long) = viewModelScope.launch { repository.deleteMessageBoth(id) }
    fun deleteThread(id: Long) = viewModelScope.launch {
        repository.deleteThread(id)
        if (_activeThreadId.value == id) _activeThreadId.value = null
    }

    private fun isGenericThreadTitle(title: String): Boolean {
        val clean = title.trim()
        if (clean.isBlank()) return true
        if (clean.equals("Chat", ignoreCase = true) ||
            clean.equals("New Conversation", ignoreCase = true) ||
            clean.equals("Conversation", ignoreCase = true)
        ) return true
        if (clean.endsWith("• Chat")) return true
        if (Regex(".*•\\s*Chat\\s*#\\d+$").matches(clean)) return true
        if (Regex("^\\s*Untitled.*", RegexOption.IGNORE_CASE).matches(clean)) return true
        return false
    }

    fun renameThread(threadId: Long, newTitle: String) {
        val clean = newTitle.trim()
        if (clean.isBlank()) {
            notify("Chat name cannot be empty.")
            return
        }
        viewModelScope.launch {
            repository.renameThread(threadId, clean)
            notify("Chat renamed to \"$clean\".")
        }
    }

    fun togglePinThread(threadId: Long) {
        viewModelScope.launch {
            val nowPinned = repository.preferences.togglePinThread(threadId)
            notify(if (nowPinned) "Chat pinned to top." else "Chat unpinned.")
        }
    }

    fun exportThreadToUri(threadId: Long, uri: Uri) {
        viewModelScope.launch {
            val title = threads.value.firstOrNull { it.id == threadId }?.title ?: "RAVAN Chat"
            val text = repository.buildExportDocumentText(threadId, title)
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val stream = app.contentResolver.openOutputStream(uri)
                        ?: error("Could not open selected file location.")
                    stream.use { it.write(text.toByteArray(Charsets.UTF_8)) }
                }
            }
            result.onSuccess {
                repository.logActivity("saved", "Exported chat '$title' to text file.")
                notify("Saved \"$title\" to file.")
            }.onFailure { err ->
                notify("Export failed: ${err.localizedMessage ?: "unknown error"}")
            }
        }
    }

    // Memory & Custom Answers
    fun saveNote(title: String, content: String, category: String = "fact", sourceChatId: Long? = null) {
        viewModelScope.launch {
            repository.saveMemoryNote(title, content, category, sourceChatId)
            notify("Saved to encrypted local memory.")
        }
    }

    fun updateNote(note: MemoryNoteEntity, title: String, content: String) {
        viewModelScope.launch {
            repository.updateMemoryNote(note, title, content)
            notify("Memory note updated.")
        }
    }

    fun deleteNote(id: Long) = viewModelScope.launch { repository.deleteMemoryNote(id) }

    fun saveCustomAnswer(query: String, body: String, sourceCount: Int = 1) {
        viewModelScope.launch {
            repository.saveCustomAnswer(query, body, sourceCount)
            notify("Custom answer saved word-for-word.")
        }
    }

    fun updateCustomAnswer(answer: CustomAnswerEntity, query: String, body: String) {
        viewModelScope.launch {
            repository.updateCustomAnswer(answer, query, body)
            notify("Custom answer updated.")
        }
    }

    fun deleteCustomAnswer(id: Long) = viewModelScope.launch { repository.deleteCustomAnswer(id) }

    // Projects, Folders & Project-Scoped Chats
    fun createProject(name: String, goal: String, decisions: String, nextSteps: String) {
        viewModelScope.launch {
            val cleanName = name.trim().ifBlank { "Untitled Project" }
            val newId = repository.saveProject(cleanName, goal, decisions = decisions, nextSteps = nextSteps)
            val created = ProjectEntity(
                id = newId,
                name = cleanName,
                goal = goal.trim(),
                decisions = decisions.trim(),
                builtSoFar = "",
                status = "Active",
                nextSteps = nextSteps.trim()
            )
            ProjectFolderManager.syncProjectDetails(app, created)
            _projectFilesVersion.value += 1
            notify("Created project folder: ${ProjectFolderManager.displayFolderPath(cleanName)}")
        }
    }

    fun updateProject(project: ProjectEntity) = viewModelScope.launch {
        val oldProject = projects.value.firstOrNull { it.id == project.id }
        if (oldProject != null && oldProject.name != project.name) {
            ProjectFolderManager.renameProjectFolder(app, oldProject.name, project.name)
        }
        repository.updateProject(project)
        ProjectFolderManager.syncProjectDetails(app, project)
        _projectFilesVersion.value += 1
        notify("Project details & folder updated.")
    }

    fun openOrCreateProjectChat(project: ProjectEntity, existingThreadId: Long? = null) {
        viewModelScope.launch {
            ProjectFolderManager.syncProjectDetails(app, project)
            val targetThreadId = existingThreadId ?: run {
                val existingTitles = threads.value.map { it.title.lowercase() }.toSet()
                var nextNum = threads.value.count { it.projectId == project.id } + 1
                var uniqueTitle = "${project.name.take(22)} • Chat #$nextNum"
                while (existingTitles.contains(uniqueTitle.lowercase())) {
                    nextNum++
                    uniqueTitle = "${project.name.take(22)} • Chat #$nextNum"
                }
                repository.createThread(
                    title = uniqueTitle,
                    projectId = project.id
                )
            }
            _activeThreadId.value = targetThreadId
            _navigateRequestRoute.value = "chats"
            _projectFilesVersion.value += 1
            notify("Chatting inside project folder '${project.name}'.")
        }
    }

    fun saveNoteToProjectFolder(project: ProjectEntity, title: String, content: String) {
        viewModelScope.launch {
            val res = ProjectFolderManager.saveNoteFile(app, project.name, title, content)
            res.onSuccess { file ->
                _projectFilesVersion.value += 1
                repository.logActivity("saved", "Saved '${file.name}' into project folder '${project.name}'.")
                notify("Saved '${file.name}' to ${ProjectFolderManager.displayFolderPath(project.name)}")
            }.onFailure { err ->
                notify("Failed to save note: ${err.localizedMessage ?: "error"}")
            }
        }
    }

    fun importFileToProjectFolder(project: ProjectEntity, uri: Uri, displayName: String) {
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) {
                ProjectFolderManager.importFile(app, project.name, uri, displayName)
            }
            res.onSuccess { file ->
                _projectFilesVersion.value += 1
                repository.logActivity("saved", "Imported '${file.name}' into project folder '${project.name}'.")
                notify("Stored '${file.name}' inside project folder.")
            }.onFailure { err ->
                notify(err.localizedMessage ?: "Could not import file into project folder.")
            }
        }
    }

    fun deleteFileFromProjectFolder(project: ProjectEntity, relativePath: String) {
        viewModelScope.launch {
            val ok = ProjectFolderManager.deleteFile(app, project.name, relativePath)
            _projectFilesVersion.value += 1
            if (ok) notify("Deleted file from project folder.")
        }
    }

    fun listProjectFiles(project: ProjectEntity): List<ProjectFolderFile> {
        ProjectFolderManager.syncProjectDetails(app, project)
        return ProjectFolderManager.listFiles(app, project.name)
    }

    fun readProjectFile(project: ProjectEntity, relativePath: String): String =
        ProjectFolderManager.readFileText(app, project.name, relativePath)

    fun rebuildProjectNotes(project: ProjectEntity) = viewModelScope.launch {
        val count = repository.rebuildProjectProposalsFromChats(project)
        notify(
            if (count > 0) "Proposed $count update(s) from saved chats for '${project.name}'."
            else "No saved chats mentioned '${project.name}' yet."
        )
    }

    fun deleteProject(id: Long) = viewModelScope.launch {
        projects.value.firstOrNull { it.id == id }?.let {
            ProjectFolderManager.deleteProjectFolder(app, it.name)
        }
        repository.deleteProject(id)
        _projectFilesVersion.value += 1
        notify("Project and its local folder removed.")
    }

    fun approveProposal(proposal: ProjectProposalEntity) = viewModelScope.launch {
        repository.approveProposal(proposal)
        projects.value.firstOrNull { it.id == proposal.projectId }?.let {
            ProjectFolderManager.syncProjectDetails(app, it)
        }
        _projectFilesVersion.value += 1
        notify("Project note update approved & saved to folder.")
    }
    fun rejectProposal(proposalId: Long) = viewModelScope.launch { repository.rejectProposal(proposalId) }

    // Tasks
    fun addTask(title: String, boundaries: String, requiresConfirmation: Boolean) {
        viewModelScope.launch {
            repository.addTask(title, boundaries, requiresConfirmation)
            notify("Responsibility assigned in Monitoring mode.")
        }
    }

    fun toggleTaskEnabled(task: TaskResponsibilityEntity) {
        viewModelScope.launch {
            val nextEnabled = !task.enabled
            repository.updateTask(
                task.copy(
                    enabled = nextEnabled,
                    stage = if (nextEnabled) "Monitoring" else "Paused"
                )
            )
        }
    }

    fun advanceTaskStage(task: TaskResponsibilityEntity) {
        viewModelScope.launch {
            val next = when (task.stage) {
                "Monitoring" -> "Detecting"
                "Detecting" -> "Investigating"
                "Investigating" -> "Action Proposed"
                else -> "Monitoring"
            }
            repository.updateTask(
                task.copy(
                    stage = next,
                    lastEventNote = "Updated status to $next at your request."
                )
            )
            repository.logActivity("did", "Responsibility '${task.title}' moved to $next.")
        }
    }

    fun deleteTask(id: Long) = viewModelScope.launch { repository.deleteTask(id) }
    fun clearActivityLogs() = viewModelScope.launch { repository.clearActivityLogs() }

    // Autonomous Blueprint Task Runner & External AI App Handoff
    fun setAutomationMode(mode: AutomationMode) {
        _automationMode.value = mode
        notify(
            if (mode == AutomationMode.HANDLE_YOURSELF) "Handle Yourself ON — executes all safe steps & alerts only on blockers/permissions."
            else "Guided mode — pauses for choices before major steps."
        )
    }

    fun clearPendingSharedResult() {
        _pendingSharedResult.value = null
    }

    fun runAutomationBlueprint(
        title: String,
        blueprintText: String,
        sourcePlanTitle: String = "Custom Blueprint",
        mode: AutomationMode = _automationMode.value
    ) {
        if (blueprintText.isBlank()) {
            notify("Pick a saved Plan Note or paste a blueprint first.")
            return
        }
        viewModelScope.launch {
            _status.value = RavanStatus.DOING_TASK
            val engine = (aiRepository as? LocalOfflineAiEngine) ?: LocalOfflineAiEngine()
            val noteSummaries = memoryNotes.value.take(25).map {
                it.title to repository.decryptNoteContent(it)
            }
            val run = AutomationEngine.executeBlueprint(
                title = title.ifBlank { sourcePlanTitle },
                blueprintRaw = blueprintText,
                sourcePlanTitle = sourcePlanTitle,
                mode = mode,
                localEngine = engine,
                vaultNotesSummary = noteSummaries
            )
            _automationRun.value = run
            repository.logActivity("did", "Ran blueprint '${run.title}' (${mode.label}): ${run.overallSummary}")

            // Also track in persistent responsibilities if no matching task exists
            if (tasks.value.none { it.title.equals(run.title, ignoreCase = true) }) {
                repository.addTask(
                    title = run.title.take(60),
                    boundaries = if (mode == AutomationMode.HANDLE_YOURSELF) {
                        "Handle Yourself mode: auto-run safe steps; notify on completion, serious problems, or permission gates."
                    } else {
                        "Ask before major steps or external app handoffs."
                    },
                    requiresConfirmation = true
                )
            }

            if (run.needsUserAttentionReason != null) {
                RavanNotifier.notifyPermissionOrProblem(
                    context = app,
                    title = "RAVAN Needs Your Attention",
                    detail = run.needsUserAttentionReason
                )
                notify("Alert: ${run.needsUserAttentionReason}")
            } else if (run.isComplete) {
                RavanNotifier.notifyCompleted(
                    context = app,
                    title = "RAVAN Work Completed",
                    summary = "${run.title}: ${run.overallSummary}"
                )
                notify("Blueprint completed: ${run.overallSummary}")
            } else {
                RavanNotifier.notifyCompleted(
                    context = app,
                    title = "RAVAN Progress Update",
                    summary = "${run.title}: ${run.overallSummary}"
                )
                notify(run.overallSummary)
            }
            _status.value = if (settings.value.wakeListeningEnabled) RavanStatus.WAITING_FOR_PHRASE else RavanStatus.OFF
        }
    }

    fun resolveAutomationStep(stepIndex: Int, newStatus: StepStatus, note: String) {
        val current = _automationRun.value ?: return
        val updatedSteps = current.steps.map { s ->
            if (s.index == stepIndex) {
                s.copy(
                    status = newStatus,
                    result = if (note.isNotBlank()) note else s.result,
                    problem = if (newStatus == StepStatus.DONE) "" else s.problem
                )
            } else s
        }
        finalizeUpdatedRun(current, updatedSteps, "Updated Step $stepIndex → ${newStatus.label}")
    }

    fun applyExternalResultToStep(stepIndex: Int, rawExternalReply: String) {
        val current = _automationRun.value ?: return
        viewModelScope.launch {
            val engine = (aiRepository as? LocalOfflineAiEngine) ?: LocalOfflineAiEngine()
            val (ok, summary) = AutomationEngine.inspectReturnedExternalOutput(rawExternalReply, engine)
            val updatedSteps = current.steps.map { s ->
                if (s.index == stepIndex) {
                    s.copy(
                        status = if (ok) StepStatus.DONE else StepStatus.NEEDS_PERMISSION,
                        result = summary,
                        problem = if (ok) "" else "External app reported a blocker or requested permission."
                    )
                } else s
            }
            _pendingSharedResult.value = null
            finalizeUpdatedRun(current, updatedSteps, "Applied external AI reply to Step $stepIndex")
        }
    }

    private fun finalizeUpdatedRun(
        current: AutomationRun,
        updatedSteps: List<AutomationStep>,
        logNote: String
    ) {
        val done = updatedSteps.count { it.status == StepStatus.DONE }
        val handoffs = updatedSteps.count { it.status == StepStatus.NEEDS_HANDOFF }
        val perms = updatedSteps.count { it.status == StepStatus.NEEDS_PERMISSION }
        val probs = updatedSteps.count { it.status == StepStatus.PROBLEM }
        val allDone = done == updatedSteps.size
        val summary = buildString {
            append("$done/${updatedSteps.size} step(s) completed")
            if (handoffs > 0) append(" • $handoffs awaiting external AI")
            if (perms > 0) append(" • $perms need permission")
            if (probs > 0) append(" • $probs problem(s)")
        }
        val nextBlocker = updatedSteps.firstOrNull {
            it.status == StepStatus.NEEDS_PERMISSION || it.status == StepStatus.PROBLEM
        }?.let { "Step ${it.index} (${it.status.label}): ${it.title.take(80)}" }

        val updatedRun = current.copy(
            steps = updatedSteps,
            overallSummary = summary,
            needsUserAttentionReason = nextBlocker,
            isComplete = allDone
        )
        _automationRun.value = updatedRun
        viewModelScope.launch {
            repository.logActivity("did", "$logNote — $summary")
            if (allDone) {
                RavanNotifier.notifyCompleted(
                    context = app,
                    title = "RAVAN Blueprint Completed",
                    summary = "${current.title}: All $done steps completed!"
                )
                notify("All ${updatedSteps.size} steps completed!")
            } else if (nextBlocker != null) {
                RavanNotifier.notifyPermissionOrProblem(
                    context = app,
                    title = "RAVAN Permission / Problem Alert",
                    detail = nextBlocker
                )
            }
        }
    }

    fun recordHandoffEvent(targetApp: TargetExternalApp, step: AutomationStep) {
        viewModelScope.launch {
            repository.logActivity("did", "Handed off Step ${step.index} to ${targetApp.label}: ${step.title.take(70)}")
        }
        RavanNotifier.notifyHandoffReady(app, targetApp.label, step.title)
        notify("Copied command prompt for ${targetApp.label}. Share reply back to RAVAN anytime.")
    }

    fun recordFullHandoffEvent(targetApp: TargetExternalApp) {
        val run = _automationRun.value ?: return
        viewModelScope.launch {
            repository.logActivity("did", "Sent ONE-SHOT Full & Final Output prompt for '${run.title}' to ${targetApp.label}.")
        }
        RavanNotifier.notifyHandoffReady(app, targetApp.label, "FULL FINAL OUTPUT: ${run.title}")
        notify("Full Final Output prompt copied for ${targetApp.label}. Share or Copy the reply back & tap Grab Clipboard.")
    }

    /**
     * Ingests a single COMPLETE final deliverable returned from Gemini / ChatGPT / clipboard / Share:
     * - Runs local static safety checks on any code inside it
     * - Marks ALL pending/handoff steps DONE together (keeping permission gates safe if reply says BLOCKED)
     * - Saves the final output non-destructively to encrypted Memory → Plans (never deletes older plans)
     * - Fires a real Android completion notification!
     */
    fun applyFullFinalOutput(rawExternalReply: String) {
        val current = _automationRun.value ?: return
        if (rawExternalReply.isBlank()) {
            notify("No reply text found to apply.")
            return
        }
        viewModelScope.launch {
            val engine = (aiRepository as? LocalOfflineAiEngine) ?: LocalOfflineAiEngine()
            val (ok, summary) = AutomationEngine.inspectReturnedExternalOutput(rawExternalReply, engine)
            val updatedSteps = current.steps.map { s ->
                when {
                    s.status == StepStatus.DONE -> s
                    !ok && s.status == StepStatus.NEEDS_PERMISSION -> s
                    else -> s.copy(
                        status = if (ok) StepStatus.DONE else StepStatus.PROBLEM,
                        result = if (ok) "Completed via Final Output:\n${summary.take(360)}" else summary,
                        problem = if (ok) "" else "External reply flagged a blocker or needs permission."
                    )
                }
            }
            _pendingSharedResult.value = null

            // Store the final deliverable non-destructively in encrypted Memory Notes
            val linkedThreadId = _activeThreadId.value
            if (linkedThreadId != null) {
                repository.saveOrAppendPlanNote(
                    threadId = linkedThreadId,
                    threadTitle = current.title,
                    entryText = "FINAL OUTPUT DELIVERED:\n${rawExternalReply.trim()}",
                    modeLabel = "Final Output"
                )
            } else {
                repository.saveMemoryNote(
                    title = "Final Output: ${current.title.take(44)}",
                    content = rawExternalReply.trim(),
                    category = "plan"
                )
            }

            finalizeUpdatedRun(current, updatedSteps, "Applied ONE-SHOT Full & Final Output")
        }
    }

    fun openRouteFromNotification(route: String) {
        _navigateRequestRoute.value = route
    }

    // Search
    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
        runVaultSearch()
    }

    fun updateSearchFilter(filter: String) {
        _searchFilter.value = filter
        runVaultSearch()
    }

    private fun runVaultSearch() {
        val q = _searchQuery.value
        val filter = _searchFilter.value
        viewModelScope.launch {
            _searchResults.value = repository.searchVault(q, filter)
        }
    }

    // Live Screen Understanding (reads real text from .txt/.md/.json/.log URIs!)
    fun setLiveScreenSource(label: String, uri: String?, mimeType: String? = null) {
        viewModelScope.launch {
            val text = if (uri != null && (label.endsWith(".txt", true) || label.endsWith(".md", true) || label.endsWith(".json", true) || label.endsWith(".log", true) || mimeType?.startsWith("text/") == true)) {
                readTextFromUri(Uri.parse(uri))
            } else {
                ""
            }
            _liveScreen.value = _liveScreen.value.copy(
                sourceLabel = label,
                sourceUri = uri,
                extractedText = text,
                reply = null
            )
            repository.logActivity("saw", "Selected screen/file for local inspection: $label")
        }
    }

    fun setLiveScreenText(text: String) {
        _liveScreen.value = _liveScreen.value.copy(extractedText = text)
    }

    fun setLiveScreenModes(watchOnly: Boolean, formAssist: Boolean) {
        _liveScreen.value = _liveScreen.value.copy(watchOnly = watchOnly, formAssistMode = formAssist)
    }

    fun askLiveScreen(question: String) {
        val current = _liveScreen.value
        val src = current.sourceLabel.ifBlank { "Pasted / Shared Content" }
        _liveScreen.value = current.copy(question = question, isLoading = true)
        _status.value = RavanStatus.SEEING_SCREEN
        viewModelScope.launch {
            val reply = aiRepository.explainScreen(
                descriptionOrTitle = src,
                extractedText = current.extractedText,
                question = question,
                watchOnly = current.watchOnly,
                formAssistMode = current.formAssistMode,
                language = settings.value.language
            )
            _liveScreen.value = _liveScreen.value.copy(reply = reply, isLoading = false)
            _status.value = if (settings.value.wakeListeningEnabled) RavanStatus.WAITING_FOR_PHRASE else RavanStatus.OFF
        }
    }

    fun addRecordedStep(step: String) {
        if (step.isBlank()) return
        val current = _liveScreen.value.recordedSteps
        _liveScreen.value = _liveScreen.value.copy(recordedSteps = current + step.trim())
    }

    fun saveRecordedWorkflow(name: String) {
        val steps = _liveScreen.value.recordedSteps
        if (steps.isEmpty()) return
        viewModelScope.launch {
            repository.saveWorkflow(name.ifBlank { "Saved Steps" }, steps)
            _liveScreen.value = _liveScreen.value.copy(recordedSteps = emptyList())
            notify("Workflow saved (passwords & OTPs excluded).")
        }
    }

    fun deleteWorkflow(id: Long) = viewModelScope.launch { repository.deleteWorkflow(id) }

    // Camera Understanding / Live Coach
    fun setCameraMode(mode: String) {
        _cameraCoach.value = _cameraCoach.value.copy(
            mode = mode,
            isCoachActive = mode == "Live Coach"
        )
        _status.value = if (mode == "Live Coach") RavanStatus.SEEING_SCREEN else RavanStatus.WAITING_FOR_PHRASE
    }

    fun inspectCamera(question: String) {
        val current = _cameraCoach.value
        _cameraCoach.value = current.copy(question = question, isLoading = true)
        _status.value = RavanStatus.SEEING_SCREEN
        viewModelScope.launch {
            val reply = aiRepository.inspectCameraScene(current.mode, question, settings.value.language)
            _cameraCoach.value = _cameraCoach.value.copy(reply = reply, isLoading = false)
            if (settings.value.voiceAutoSpeak) speechManager.speak(reply.text, settings.value.language)
            repository.logActivity("saw", "Camera ${current.mode} request processed (nothing saved).")
            _status.value = if (settings.value.wakeListeningEnabled) RavanStatus.WAITING_FOR_PHRASE else RavanStatus.OFF
        }
    }

    // RAVAN Live Voice
    private fun startSilenceCountdown() {
        silenceJob?.cancel()
        silenceJob = viewModelScope.launch {
            for (sec in 8 downTo 1) {
                _liveVoice.value = _liveVoice.value.copy(silenceSecondsRemaining = sec)
                delay(1000)
            }
            if (isListening.value) {
                speechManager.stopListening()
                _status.value = if (settings.value.wakeListeningEnabled) RavanStatus.WAITING_FOR_PHRASE else RavanStatus.OFF
                _liveVoice.value = _liveVoice.value.copy(statusNote = "No speech for 8 seconds — returned to standby.")
            }
        }
    }

    fun startLiveListening() {
        _status.value = RavanStatus.LISTENING
        _liveVoice.value = _liveVoice.value.copy(
            silenceSecondsRemaining = 8,
            statusNote = "Listening privately on-device…"
        )
        startSilenceCountdown()
        speechManager.startListening(
            language = settings.value.language,
            onSpeechStarted = {
                // Keep window alive once user starts speaking
                startSilenceCountdown()
            },
            onResult = { spoken ->
                silenceJob?.cancel()
                submitLiveVoiceText(spoken)
            },
            onError = { err ->
                silenceJob?.cancel()
                _status.value = if (settings.value.wakeListeningEnabled) RavanStatus.WAITING_FOR_PHRASE else RavanStatus.OFF
                _liveVoice.value = _liveVoice.value.copy(statusNote = err)
            }
        )
    }

    fun submitLiveVoiceText(spoken: String) {
        val parsed = CommandParser.parse(spoken, settings.value.wakePhrase)
        if (parsed is ParsedCommand.StopAll) {
            stopAll()
            return
        }
        if (parsed is ParsedCommand.OpenPanel) {
            _showFloatingPanel.value = true
            if (parsed.trailingQuery.isBlank()) {
                val replyText = "Hey! I'm right here — panel is open and resizable."
                _liveVoice.value = _liveVoice.value.copy(
                    lastSpokenInput = spoken,
                    statusNote = "Wake phrase \"${settings.value.wakePhrase}\" detected — panel opened."
                )
                if (settings.value.voiceAutoSpeak) speechManager.speak(replyText, settings.value.language)
                notify("Heard \"${settings.value.wakePhrase}\" — panel opened.")
                return
            } else {
                submitLiveVoiceText(parsed.trailingQuery)
                return
            }
        }
        viewModelScope.launch {
            _status.value = RavanStatus.THINKING
            _liveVoice.value = _liveVoice.value.copy(
                lastSpokenInput = spoken,
                isThinking = true,
                statusNote = "Processing locally…"
            )
            val memMatches = repository.getRelevantMemoryMatches(spoken)
            val customMatch = repository.findBestCustomAnswer(spoken)
            val reply = aiRepository.liveVoiceTurn(spoken, settings.value.language, memMatches, customMatch)
            if (reply.suggestedMemoryContent != null) {
                repository.saveMemoryNote(
                    title = reply.suggestedMemoryTitle ?: "Voice Note",
                    content = reply.suggestedMemoryContent,
                    category = reply.suggestedMemoryCategory ?: "fact"
                )
            }
            _liveVoice.value = _liveVoice.value.copy(
                lastReply = reply,
                isThinking = false,
                statusNote = "Ready"
            )
            speechManager.speak(reply.text, settings.value.language)
            _status.value = if (settings.value.wakeListeningEnabled) RavanStatus.WAITING_FOR_PHRASE else RavanStatus.OFF
        }
    }

    fun speakText(text: String) {
        speechManager.speak(text, settings.value.language)
    }

    fun stopSpeaking() {
        speechManager.stopSpeaking()
    }

    // Code Helper
    fun analyzeCode(code: String, errorText: String) {
        _codeHelper.value = _codeHelper.value.copy(codeInput = code, errorInput = errorText, isLoading = true)
        _status.value = RavanStatus.THINKING
        viewModelScope.launch {
            val reply = aiRepository.explainCode(code, errorText, settings.value.language)
            _codeHelper.value = _codeHelper.value.copy(reply = reply, isLoading = false)
            _status.value = if (settings.value.wakeListeningEnabled) RavanStatus.WAITING_FOR_PHRASE else RavanStatus.OFF
        }
    }

    // Settings updates
    fun updateProfile(name: String, subtitle: String) = viewModelScope.launch {
        repository.preferences.updateProfile(name, subtitle)
        notify("Profile updated.")
    }
    fun setSafeMode(on: Boolean) = viewModelScope.launch {
        repository.preferences.setSafeMode(on)
        notify(if (on) "Safe Mode enabled." else "Safe Mode relaxed.")
    }
    fun setOnlineMode(on: Boolean) = viewModelScope.launch {
        repository.preferences.setOnlineMode(on)
        notify("Cloud mode is disabled — everything stays on your device.")
    }
    fun setSaveOwnChats(on: Boolean) = viewModelScope.launch { repository.preferences.setSaveOwnChats(on) }
    fun setLearnFromVisibleChats(on: Boolean) = viewModelScope.launch { repository.preferences.setLearnFromVisibleChats(on) }
    fun setWakeListening(on: Boolean) = viewModelScope.launch {
        repository.preferences.setWakeListening(on)
        _status.value = if (on) RavanStatus.WAITING_FOR_PHRASE else RavanStatus.OFF
    }
    fun setWakePhrase(phrase: String) = viewModelScope.launch {
        repository.preferences.setWakePhrase(phrase)
        RavanOverlayService.updateWakePhrase(app, phrase)
        notify("Wake phrase set to \"$phrase\".")
    }
    fun setLockScreenCalls(on: Boolean) = viewModelScope.launch { repository.preferences.setLockScreenCalls(on) }
    fun setTheftMode(on: Boolean, phrase: String? = null) = viewModelScope.launch {
        repository.preferences.setTheftMode(on, phrase)
    }
    fun setFingerprintLock(on: Boolean) = viewModelScope.launch {
        repository.preferences.setFingerprintLock(on)
        if (!on) _isAppLocked.value = false
        notify(if (on) "Fingerprint required whenever RAVAN opens." else "Fingerprint lock disabled.")
    }
    fun setLanguage(language: RavanLanguage) = viewModelScope.launch { repository.preferences.setLanguage(language) }
    fun setVoiceAutoSpeak(on: Boolean) = viewModelScope.launch { repository.preferences.setVoiceAutoSpeak(on) }

    suspend fun buildRagDocumentsForThread(
        threadId: Long?,
        extraAttachedLabel: String? = null,
        extraAttachedText: String = ""
    ): List<RagSourceDocument> = withContext(Dispatchers.IO) {
        val docs = mutableListOf<RagSourceDocument>()
        if (extraAttachedText.isNotBlank() && !extraAttachedLabel.isNullOrBlank()) {
            docs += RagSourceDocument(
                sourceLabel = "Attached: $extraAttachedLabel",
                sourceKind = RagSourceKind.CHAT_CODE,
                text = extraAttachedText
            )
        }
        val activeProjId = threadId?.let { tid ->
            threads.value.firstOrNull { it.id == tid }?.projectId
        }
        if (threadId != null) {
            val msgs = repository.getMessagesForThreadOnce(threadId)
            msgs.forEachIndexed { idx, msg ->
                if (!msg.promptDeleted && msg.promptText.isNotBlank()) {
                    val isCode = LocalRagEngine.looksLikeCodeBlock(msg.promptText)
                    docs += RagSourceDocument(
                        sourceLabel = "Prompt #${idx + 1}",
                        sourceKind = if (isCode) RagSourceKind.CHAT_CODE else RagSourceKind.CHAT_MESSAGE,
                        text = msg.promptText
                    )
                }
                if (!msg.responseDeleted && msg.responseText.isNotBlank()) {
                    val isCode = LocalRagEngine.looksLikeCodeBlock(msg.responseText)
                    docs += RagSourceDocument(
                        sourceLabel = "Reply #${idx + 1}",
                        sourceKind = if (isCode) RagSourceKind.CHAT_CODE else RagSourceKind.CHAT_MESSAGE,
                        text = msg.responseText
                    )
                }
            }
            repository.getBranchSummaryNotesForThread(threadId).forEach { bn ->
                docs += RagSourceDocument(
                    sourceLabel = bn.title,
                    sourceKind = RagSourceKind.BRANCH_SUMMARY,
                    text = bn.content
                )
            }
        }
        val targetProject = activeProjId?.let { pid -> projects.value.firstOrNull { it.id == pid } }
        if (targetProject != null) {
            ProjectFolderManager.listFiles(app, targetProject.name)
                .filter { it.isTextReadable && it.sizeBytes <= 256L * 1024L }
                .take(15)
                .forEach { pf ->
                    val content = ProjectFolderManager.readFileText(app, targetProject.name, pf.relativePath)
                    if (content.isNotBlank()) {
                        docs += RagSourceDocument(
                            sourceLabel = "${targetProject.name}/${pf.name}",
                            sourceKind = RagSourceKind.PROJECT_FILE,
                            text = content
                        )
                    }
                }
        }
        memoryNotes.value.take(40).forEach { note ->
            val decrypted = repository.decryptNoteContent(note)
            if (decrypted.isNotBlank()) {
                docs += RagSourceDocument(
                    sourceLabel = note.title,
                    sourceKind = if (note.category == "branch_summary") RagSourceKind.BRANCH_SUMMARY else RagSourceKind.MEMORY_NOTE,
                    text = decrypted
                )
            }
        }
        docs
    }

    suspend fun runRagLookup(query: String, threadId: Long?): RagQueryResult {
        val docs = buildRagDocumentsForThread(threadId)
        return withContext(Dispatchers.Default) {
            LocalRagEngine.query(query, docs)
        }
    }

    fun importGgufModel(uri: Uri) = viewModelScope.launch {
        _isImportingGguf.value = true
        try {
            runCatching {
                app.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            val (fileName, fileSize) = withContext(Dispatchers.IO) {
                var name = uri.lastPathSegment ?: "model.gguf"
                var size = 0L
                app.contentResolver.query(
                    uri,
                    arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                    null, null, null
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val nIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        val sIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                        if (nIdx >= 0) cursor.getString(nIdx)?.let { if (it.isNotBlank()) name = it }
                        if (sIdx >= 0 && !cursor.isNull(sIdx)) size = cursor.getLong(sIdx)
                    }
                }
                name to size
            }
            val header = withContext(Dispatchers.IO) {
                val stream = app.contentResolver.openInputStream(uri)
                    ?: throw IllegalStateException("Unable to open selected file.")
                stream.use { GgufHeaderParser.parseHeader(it, fileName, fileSize) }
            }
            if (!header.isValidGguf) {
                notify(header.errorMessage ?: "Invalid .gguf file selected.")
                return@launch
            }
            repository.preferences.saveGgufModel(
                uri = uri.toString(),
                modelName = header.modelName,
                fileName = header.fileName,
                sizeBytes = header.fileSizeBytes,
                arch = header.architecture,
                quant = header.fileTypeLabel,
                contextLen = header.contextLength,
                version = header.version,
                tensorCount = header.tensorCount
            )
            refreshTelemetry()
            notify("Linked ${header.modelName} (${header.fileSizeLabel} • ${header.fileTypeLabel}).")
        } catch (e: Exception) {
            notify("Model import failed: ${e.localizedMessage ?: "unknown error"}")
        } finally {
            _isImportingGguf.value = false
        }
    }

    fun removeGgufModel() = viewModelScope.launch {
        repository.preferences.clearGgufModel()
        notify("Local .gguf model unlinked.")
    }

    suspend fun exportBackup(passphrase: String): Result<String> = repository.exportEncryptedBackup(passphrase)
    suspend fun importBackup(bundle: String, passphrase: String): Result<Int> = repository.importEncryptedBackup(bundle, passphrase)

    fun clearAllData() = viewModelScope.launch {
        repository.clearAllData()
        _activeThreadId.value = null
        notify("All local RAVAN data cleared.")
    }

    override fun onCleared() {
        super.onCleared()
        silenceJob?.cancel()
        chatJob?.cancel()
        speechManager.release()
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as RavanApplication
                RavanViewModel(
                    app = app,
                    repository = app.container.repository,
                    aiRepository = app.container.aiRepository,
                    speechManager = app.container.speechManager
                )
            }
        }
    }
}
