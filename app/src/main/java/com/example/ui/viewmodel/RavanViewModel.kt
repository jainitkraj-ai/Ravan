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
import com.example.ai.MemoryMatch
import com.example.ai.ProjectSnapshot
import com.example.core.AdvancedAnalysisEngine
import com.example.core.AnswerContinuationHelper
import com.example.core.ArjunBackupManager
import com.example.core.ArjunKeyManager
import com.example.core.ArjunLinkConnector
import com.example.core.ArjunMemoryHit
import com.example.core.EncryptedVaultHelper
import com.example.core.AutomationEngine
import com.example.core.AutomationMode
import com.example.core.AutomationRun
import com.example.core.AutomationStep
import com.example.core.BackgroundWorkState
import com.example.core.CommandParser
import com.example.core.DeviceResourceSnapshot
import com.example.core.DeviceTelemetry
import com.example.core.GgufHeaderParser
import com.example.core.GsdAutoRunPhaseStatus
import com.example.core.GsdAutoRunState
import com.example.core.GsdAutoRunStep
import com.example.core.GsdContextPacket
import com.example.core.GsdProjectState
import com.example.core.GsdPhase
import com.example.core.GsdWorkflowEngine
import com.example.core.SensitiveDataMasker
import com.example.core.LlamaCppRuntime
import com.example.core.LocalModelRuntime
import com.example.core.LocalRagEngine
import com.example.core.ParsedCommand
import com.example.core.ProjectFolderFile
import com.example.core.ProjectFolderListing
import com.example.core.ProjectFolderManager
import com.example.core.RagQueryResult
import com.example.core.RagSourceDocument
import com.example.core.RagSourceKind
import com.example.core.RavanBackgroundService
import com.example.core.RavanLanguage
import com.example.core.RavanNotifier
import com.example.core.RavanStatus
import com.example.core.StepStatus
import com.example.core.TargetExternalApp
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
import kotlinx.coroutines.CancellationException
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
import kotlinx.coroutines.sync.Mutex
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

data class PendingExternalShare(
    val text: String? = null,
    val uri: String? = null,
    val mimeType: String? = null,
    val label: String,
    val preview: String,
    val hasWaitingTaskHandoff: Boolean = false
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

    private val _streamingPromptText = MutableStateFlow("")
    val streamingPromptText: StateFlow<String> = _streamingPromptText.asStateFlow()

    private val _streamingReplyText = MutableStateFlow("")
    val streamingReplyText: StateFlow<String> = _streamingReplyText.asStateFlow()

    private val _continuingMessageId = MutableStateFlow<Long?>(null)
    val continuingMessageId: StateFlow<Long?> = _continuingMessageId.asStateFlow()

    private val _replyVotes = MutableStateFlow<Map<Long, Int>>(emptyMap())
    val replyVotes: StateFlow<Map<Long, Int>> = _replyVotes.asStateFlow()

    // Tiny bounded map (max 30 turns) linking messageId -> ARJUN note IDs used, safe for 1 GB RAM.
    private val arjunHitIdsByMessage = object : LinkedHashMap<Long, List<Long>>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Long, List<Long>>?): Boolean = size > 30
    }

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
    val backgroundWork: StateFlow<BackgroundWorkState> = RavanBackgroundService.workState

    private val _projectFilesVersion = MutableStateFlow(0)
    val projectFilesVersion: StateFlow<Int> = _projectFilesVersion.asStateFlow()

    private var pendingOverlayQuery: String? = null

    // Lock defaults to true until settings load (fingerprint-first privacy!)
    private val _isAppLocked = MutableStateFlow(true)
    val isAppLocked: StateFlow<Boolean> = _isAppLocked.asStateFlow()

    private val _hasPendingShare = MutableStateFlow(false)
    val hasPendingShare: StateFlow<Boolean> = _hasPendingShare.asStateFlow()

    private val _pendingShareRequest = MutableStateFlow<PendingExternalShare?>(null)
    val pendingShareRequest: StateFlow<PendingExternalShare?> = _pendingShareRequest.asStateFlow()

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

    // Native ARM64 llama.cpp JNI runtime (active automatically when libllama_ravan.so is compiled)
    private val llamaRuntime = LlamaCppRuntime(app)
    val localModelRuntime: LocalModelRuntime = llamaRuntime
    val isGgufModelLoaded: StateFlow<Boolean> = llamaRuntime.isModelLoaded

    private val _isImportingGguf = MutableStateFlow(false)
    val isImportingGguf: StateFlow<Boolean> = _isImportingGguf.asStateFlow()

    private val _isLoadingGgufModel = MutableStateFlow(false)
    val isLoadingGgufModel: StateFlow<Boolean> = _isLoadingGgufModel.asStateFlow()

    private val _activeGsdState = MutableStateFlow<GsdProjectState?>(null)
    val activeGsdState: StateFlow<GsdProjectState?> = _activeGsdState.asStateFlow()

    private val _activeGsdPacket = MutableStateFlow<GsdContextPacket?>(null)
    val activeGsdPacket: StateFlow<GsdContextPacket?> = _activeGsdPacket.asStateFlow()

    private val _isRunningGsdModel = MutableStateFlow(false)
    val isRunningGsdModel: StateFlow<Boolean> = _isRunningGsdModel.asStateFlow()

    private val _gsdBadges = MutableStateFlow<Map<Long, String>>(emptyMap())
    val gsdBadges: StateFlow<Map<Long, String>> = _gsdBadges.asStateFlow()

    private val _gsdAutoRunState = MutableStateFlow(GsdAutoRunState())
    val gsdAutoRunState: StateFlow<GsdAutoRunState> = _gsdAutoRunState.asStateFlow()

    private var gsdAutoJob: Job? = null
    private var lastGsdRagResult: RagQueryResult? = null

    private var silenceJob: Job? = null
    private var chatJob: Job? = null
    private var lockEvaluatedOnce = false
    private var suppressNextAutoLock = false
    private var modelAutoLoadAttempted = false

    val isSpeaking: StateFlow<Boolean> = speechManager.isSpeaking
    val isListening: StateFlow<Boolean> = speechManager.isListening
    val partialTranscript: StateFlow<String> = speechManager.partialTranscript
    val rmsLevel: StateFlow<Float> = speechManager.rmsLevel
    val onDeviceSpeechAvailable: StateFlow<Boolean> = speechManager.onDeviceSpeechAvailable

    init {
        repository.onEncryptionFailure = { message -> notify(message) }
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
                if (!modelAutoLoadAttempted &&
                    s.ggufModelUri.isNotBlank() &&
                    llamaRuntime.isNativeRuntimeAvailable &&
                    !llamaRuntime.isModelLoaded.value &&
                    !llamaRuntime.isLowRamDevice()
                ) {
                    modelAutoLoadAttempted = true
                    loadLinkedGgufModel()
                }
            }
        }
    }

    fun suppressAutoLockOnce() {
        suppressNextAutoLock = true
    }

    fun onAppBackgrounded() {
        // Authorization is strictly required when opening RAVAN fresh (cold start) or via manual Lock,
        // never when leaving briefly for Share sheets, file pickers, or other activities.
        suppressNextAutoLock = false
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
        if (!EncryptedVaultHelper.verifyVaultKeyAvailable()) {
            _isAppLocked.value = true
            notify("Vault encryption key unavailable — RAVAN remains locked.")
            return
        }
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
            if (_pendingShareRequest.value != null) {
                notify("Choose a chat or folder chat for your shared item.")
            } else {
                _navigateRequestRoute.value = "chats"
            }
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

    private fun isScreenContextQuery(text: String): Boolean {
        val lower = text.lowercase()
        val keywords = listOf(
            "screen", "read this", "explain this", "what is this", "what's this",
            "on my screen", "error", "form", "translate", "summary", "summarize",
            "image", "photo", "picture", "pic", "object", "scene", "tasveer", "dekh",
            "kya hai", "kya dikh", "is par", "is screen", "yeh kya", "ye kya",
            "iska matlab", "samjhao", "padh", "batao kya"
        )
        return keywords.any { lower.contains(it) }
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
        if (threadId != null) {
            loadReplyVotesForThread(threadId)
        }
    }

    /**
     * Resolves stable, rename-proof ARJUN scope keys:
     * profile is always "default"; project is "project-<id>" or "general" when a chat has no project.
     * Runs a cheap one-time migration if a legacy mutable-name DB exists for this scope.
     */
    private fun resolveArjunScopeAndMigrate(activeProject: ProjectEntity?): Pair<String, String> {
        val stableProfile = "default"
        val stableProject = activeProject?.let { "project-${it.id}" } ?: "general"
        val legacyProfile = settings.value.userName.ifBlank { "default" }
        val legacyProject = activeProject?.name?.ifBlank { "general" } ?: "general"

        // Migrate current userName-scoped legacy DB (and "default" + project.name if project existed).
        ArjunKeyManager.migrateLegacyScopeIfPresent(
            context = app,
            legacyProfile = legacyProfile,
            legacyProject = legacyProject,
            targetProfile = stableProfile,
            targetProject = stableProject
        )
        if (legacyProfile != "default" && legacyProject != stableProject) {
            ArjunKeyManager.migrateLegacyScopeIfPresent(
                context = app,
                legacyProfile = "default",
                legacyProject = legacyProject,
                targetProfile = stableProfile,
                targetProject = stableProject
            )
        }
        return stableProfile to stableProject
    }

    /**
     * Hydrates persisted thumbs-up/down feedback votes from ARJUN's encrypted DB
     * so vote highlights survive app restarts with zero extra RAM cache.
     */
    private fun loadReplyVotesForThread(threadId: Long) = viewModelScope.launch {
        val activeProject = threads.value.firstOrNull { it.id == threadId }?.projectId?.let { pid ->
            projects.value.firstOrNull { it.id == pid }
        }

        val loadedVotes = withContext(Dispatchers.IO) {
            val msgs = repository.getMessagesForThreadOnce(threadId)
            if (msgs.isEmpty()) return@withContext emptyMap<Long, Int>()
            val (arjunProfile, arjunProject) = resolveArjunScopeAndMigrate(activeProject)
            ArjunKeyManager.openScoped(app, arjunProfile, arjunProject).mapCatching { memory ->
                memory.use { mem ->
                    val map = HashMap<Long, Int>()
                    msgs.forEach { m ->
                        val v = mem.getReplyVote("msg_${m.id}")
                        if (v != 0) map[m.id] = v
                    }
                    map
                }
            }.getOrDefault(emptyMap())
        }
        if (_activeThreadId.value == threadId && loadedVotes.isNotEmpty()) {
            _replyVotes.value = _replyVotes.value + loadedVotes
        }
    }

    /**
     * Protects 1 GB RAM phones from OOM kills by releasing the idle .gguf model
     * when Android signals critical memory pressure.
     */
    fun handleLowMemoryPressure(level: Int) {
        val isCritical = level >= android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL ||
            level >= android.content.ComponentCallbacks2.TRIM_MEMORY_COMPLETE
        val isLowRamBackground = level >= android.content.ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN &&
            (settings.value.lowRamModeEnabled || llamaRuntime.isLowRamDevice())
        if ((isCritical || isLowRamBackground) &&
            llamaRuntime.isModelLoaded.value &&
            !_isChatThinking.value &&
            _continuingMessageId.value == null
        ) {
            llamaRuntime.unload()
            refreshTelemetry()
            notify("Low memory detected — unloaded .gguf model to keep RAVAN stable.")
        }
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

    private fun takeWords(text: String, maxWords: Int = MAX_PREVIEW_WORDS): String {
        if (text.isBlank() || maxWords <= 0) return ""
        val matcher = Regex("\\S+").findAll(text)
        var count = 0
        var endIdx = text.length
        for (match in matcher) {
            count++
            if (count == maxWords) {
                endIdx = match.range.last + 1
                break
            }
        }
        return text.substring(0, endIdx)
    }

    suspend fun readAttachmentPreview(uri: Uri, label: String): String {
        val isTextLike = isTextPreviewable(label, null)
        if (!isTextLike) return ""
        return takeWords(readTextFromUri(uri), MAX_PREVIEW_WORDS)
    }

    private fun formatByteSize(bytes: Long): String = when {
        bytes >= 1024L * 1024L * 1024L -> String.format(java.util.Locale.getDefault(), "%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0))
        bytes >= 1024L * 1024L -> String.format(java.util.Locale.getDefault(), "%.1f MB", bytes / (1024.0 * 1024.0))
        bytes >= 1024L -> String.format(java.util.Locale.getDefault(), "%.1f KB", bytes / 1024.0)
        bytes > 0L -> "$bytes B"
        else -> "unknown size"
    }

    private fun resolveSharedFileMeta(uri: Uri, mimeType: String?): Pair<String, Long> {
        var name: String? = null
        var size = -1L
        runCatching {
            app.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null, null, null
            )?.use { c ->
                if (c.moveToFirst()) {
                    val nIdx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sIdx = c.getColumnIndex(OpenableColumns.SIZE)
                    if (nIdx >= 0 && !c.isNull(nIdx)) name = c.getString(nIdx)
                    if (sIdx >= 0 && !c.isNull(sIdx)) size = c.getLong(sIdx)
                }
            }
        }
        val safeName = name?.takeIf { it.isNotBlank() }
            ?: uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
            ?: when {
                mimeType?.startsWith("image/") == true -> "Shared Image"
                mimeType == "application/pdf" -> "Shared PDF"
                mimeType?.startsWith("text/") == true -> "Shared Text File"
                else -> "Shared File"
            }
        return safeName to size
    }

    private fun isTextPreviewable(label: String, mimeType: String?): Boolean {
        val textExt = listOf(".txt", ".md", ".json", ".csv", ".log", ".kt", ".java", ".py", ".xml", ".sql", ".js", ".ts")
        if (textExt.any { label.endsWith(it, true) }) return true
        return mimeType != null && (mimeType.startsWith("text/") || mimeType == "application/json" || mimeType == "application/xml")
    }

    /**
     * Handle Share-to-RAVAN (ACTION_SEND) from Chrome, WhatsApp, Files, Screenshots, etc.
     * Safely inspects metadata & bounded text previews (up to 6,000 words without loading large/binary files into RAM).
     */
    fun handleSharedContent(sharedText: String?, sharedUri: Uri?, mimeType: String?) {
        if (sharedText.isNullOrBlank() && sharedUri == null) return

        viewModelScope.launch {
            try {
                val (label, fileSize) = withContext(Dispatchers.IO) {
                    when {
                        sharedUri != null -> resolveSharedFileMeta(sharedUri, mimeType)
                        !sharedText.isNullOrBlank() -> "Shared Text" to sharedText.length.toLong()
                        else -> "Shared Item" to -1L
                    }
                }

                val isOversized = sharedUri != null && fileSize > MAX_SHARED_FILE_WARNING_BYTES
                val canPreviewText = sharedUri != null && isTextPreviewable(label, mimeType)
                val loadedText = when {
                    !sharedText.isNullOrBlank() -> takeWords(sharedText, MAX_PREVIEW_WORDS)
                    canPreviewText -> takeWords(readTextFromUri(sharedUri), MAX_PREVIEW_WORDS)
                    else -> ""
                }

                val sizeLabel = if (fileSize > 0L) formatByteSize(fileSize) else null
                val fallbackPreview = when {
                    loadedText.isNotBlank() -> loadedText.lineSequence().firstOrNull { it.isNotBlank() }?.take(120).orEmpty()
                    sharedUri != null && isOversized -> "Large file (${sizeLabel ?: ">50 MB"}) — linked by reference without loading full content."
                    sharedUri != null && mimeType?.startsWith("image/") == true -> "Image${sizeLabel?.let { " ($it)" }.orEmpty()} ready to attach."
                    sharedUri != null && !canPreviewText -> "Unsupported preview format${sizeLabel?.let { " ($it)" }.orEmpty()} — linked by reference only."
                    else -> ""
                }

                val activeRun = _automationRun.value
                val waitingForHandoff = activeRun?.steps?.any {
                    it.status == StepStatus.NEEDS_HANDOFF || it.status == StepStatus.NEEDS_PERMISSION
                } == true
                if (waitingForHandoff && loadedText.isNotBlank()) {
                    _pendingSharedResult.value = loadedText
                }

                _liveScreen.value = _liveScreen.value.copy(
                    sourceLabel = label,
                    sourceUri = sharedUri?.toString(),
                    extractedText = loadedText,
                    reply = null
                )

                repository.logActivity(
                    "saw",
                    "Received shared content: $label${sizeLabel?.let { " ($it)" }.orEmpty()} (kept strictly local)."
                )

                _pendingShareRequest.value = PendingExternalShare(
                    text = loadedText.takeIf { it.isNotBlank() },
                    uri = sharedUri?.toString(),
                    mimeType = mimeType,
                    label = label,
                    preview = fallbackPreview,
                    hasWaitingTaskHandoff = waitingForHandoff && loadedText.isNotBlank()
                )

                if (_isAppLocked.value) {
                    _hasPendingShare.value = true
                } else if (isOversized) {
                    notify("Large file ($label • ${sizeLabel ?: ">50 MB"}): linked safely without loading into memory.")
                } else if (sharedUri != null && !canPreviewText && mimeType?.startsWith("image/") != true) {
                    notify("File type not previewable ($label) — you can still link it to a chat.")
                } else {
                    notify("Choose a chat or folder chat for \"$label\".")
                }
            } catch (_: SecurityException) {
                notify("Can't read shared file (permission denied by source app).")
            } catch (_: OutOfMemoryError) {
                notify("Shared file is too large to preview safely.")
            } catch (e: Exception) {
                notify("Could not open shared item: ${e.localizedMessage ?: "unsupported file"}")
            }
        }
    }

    fun dismissPendingShare() {
        _pendingShareRequest.value = null
    }

    fun sendPendingShareToActiveTask() {
        val share = _pendingShareRequest.value ?: return
        if (!share.text.isNullOrBlank()) {
            _pendingSharedResult.value = share.text
        }
        _pendingShareRequest.value = null
        _navigateRequestRoute.value = "tasks"
        notify("Shared content ready — review & apply to your active task step.")
    }

    fun routePendingShareToChat(
        targetThreadId: Long?,
        projectId: Long?,
        optionalPrompt: String,
        openInLiveView: Boolean = false
    ) {
        val share = _pendingShareRequest.value ?: return
        _pendingShareRequest.value = null

        viewModelScope.launch {
            if (openInLiveView) {
                _liveScreen.value = _liveScreen.value.copy(
                    sourceLabel = share.label,
                    sourceUri = share.uri,
                    extractedText = share.text.orEmpty(),
                    reply = null
                )
                _navigateRequestRoute.value = "live_view"
                askLiveScreen(optionalPrompt.ifBlank { "Explain this shared content clearly." })
                return@launch
            }

            val destinationThreadId: Long? = when {
                targetThreadId != null -> targetThreadId
                projectId != null -> {
                    val proj = projects.value.firstOrNull { it.id == projectId }
                    if (proj != null) {
                        ProjectFolderManager.syncProjectDetails(app, proj)
                        val existingTitles = threads.value.map { it.title.lowercase() }.toSet()
                        var nextNum = threads.value.count { it.projectId == proj.id } + 1
                        var uniqueTitle = optionalPrompt.ifBlank { share.label }.take(32).ifBlank {
                            "${proj.name.take(22)} • Chat #$nextNum"
                        }
                        while (existingTitles.contains(uniqueTitle.lowercase())) {
                            nextNum++
                            uniqueTitle = "${proj.name.take(22)} • Chat #$nextNum"
                        }
                        repository.createThread(title = uniqueTitle, projectId = proj.id).also {
                            _projectFilesVersion.value += 1
                        }
                    } else null
                }
                else -> {
                    val newTitle = optionalPrompt.ifBlank { share.label }.take(42).ifBlank { "Shared Chat" }
                    repository.createThread(title = newTitle, projectId = null)
                }
            }

            _activeThreadId.value = destinationThreadId
            _navigateRequestRoute.value = "chats"

            val messageText = buildString {
                if (optionalPrompt.isNotBlank()) {
                    append(optionalPrompt)
                } else {
                    append("Analyze this shared item: ${share.label}")
                }
                val sharedBody = share.text
                if (!sharedBody.isNullOrBlank() && share.uri == null) {
                    append("\n\n")
                    append(sharedBody)
                }
            }

            sendChatMessage(
                rawInput = messageText,
                attachmentName = if (share.uri != null || !share.text.isNullOrBlank()) share.label else null,
                attachmentUri = share.uri
            )

            val targetLabel = when {
                targetThreadId != null -> threads.value.firstOrNull { it.id == targetThreadId }?.title ?: "selected chat"
                projectId != null -> projects.value.firstOrNull { it.id == projectId }?.name?.let { "folder '$it'" } ?: "folder chat"
                else -> "new chat"
            }
            notify("Shared \"${share.label}\" to $targetLabel.")
        }
    }

    fun selectTargetChatForLiveScreen(targetThreadId: Long?, projectId: Long?) {
        viewModelScope.launch {
            val destId: Long? = when {
                targetThreadId != null -> targetThreadId
                projectId != null -> {
                    val proj = projects.value.firstOrNull { it.id == projectId }
                    if (proj != null) {
                        ProjectFolderManager.syncProjectDetails(app, proj)
                        var nextNum = threads.value.count { it.projectId == proj.id } + 1
                        val existingTitles = threads.value.map { it.title.lowercase() }.toSet()
                        var title = "${proj.name.take(22)} • Screen #$nextNum"
                        while (existingTitles.contains(title.lowercase())) {
                            nextNum++
                            title = "${proj.name.take(22)} • Screen #$nextNum"
                        }
                        repository.createThread(title = title, projectId = proj.id).also {
                            _projectFilesVersion.value += 1
                        }
                    } else null
                }
                else -> repository.createThread(title = "Screen Share Chat", projectId = null)
            }
            _activeThreadId.value = destId
            val label = when {
                targetThreadId != null -> threads.value.firstOrNull { it.id == targetThreadId }?.title ?: "selected chat"
                projectId != null -> projects.value.firstOrNull { it.id == projectId }?.name?.let { "new chat in '$it'" } ?: "folder chat"
                else -> "new general chat"
            }
            notify("Screen share commands will post to $label.")
        }
    }

    private fun isLikelyBinary(bytes: ByteArray): Boolean {
        if (bytes.isEmpty()) return false
        var nulCount = 0
        var controlCount = 0
        for (b in bytes) {
            val v = b.toInt() and 0xFF
            if (v == 0) nulCount++
            if (v < 0x09 || (v in 0x0E..0x1F && v != 0x1B)) controlCount++
        }
        return nulCount > 0 || controlCount > bytes.size / 10
    }

    private suspend fun readTextFromUri(uri: Uri): String = withContext(Dispatchers.IO) {
        try {
            app.contentResolver.openInputStream(uri)?.use { stream ->
                val out = java.io.ByteArrayOutputStream(minOf(MAX_SHARED_TEXT_PREVIEW_BYTES, 16_384))
                val buf = ByteArray(8192)
                var remaining = MAX_SHARED_TEXT_PREVIEW_BYTES
                while (remaining > 0) {
                    val read = stream.read(buf, 0, minOf(buf.size, remaining))
                    if (read <= 0) break
                    out.write(buf, 0, read)
                    remaining -= read
                }
                val bytes = out.toByteArray()
                if (isLikelyBinary(bytes)) "" else String(bytes, Charsets.UTF_8)
            }.orEmpty()
        } catch (_: SecurityException) {
            ""
        } catch (_: OutOfMemoryError) {
            ""
        } catch (_: Exception) {
            ""
        }
    }

    /**
     * Master Rule E: Immediate stop for speaking, listening, screen viewing, and actions.
     */
    fun stopAll() {
        speechManager.stopListening()
        speechManager.stopSpeaking()
        llamaRuntime.cancelGeneration()
        RavanBackgroundService.stop(app)
        silenceJob?.cancel()
        chatJob?.cancel()
        chatJob = null
        _isChatThinking.value = false
        _streamingPromptText.value = ""
        _streamingReplyText.value = ""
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
                    runCatching { repository.preferences.setTheftMode(true, parsed.phrase) }
                        .onSuccess {
                            repository.logActivity("security", "Theft mode enabled with custom phrase.")
                            notify("Theft mode ON. Camera indicator always stays visible.")
                        }
                        .onFailure {
                            notify("Theft mode not saved (encryption failed).")
                        }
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

        if (attachmentUri == null && AnswerContinuationHelper.isContinueCommand(trimmed)) {
            val lastIncomplete = activeMessages.value.lastOrNull { !it.responseDeleted && it.responseText.isNotBlank() }
            if (lastIncomplete != null) {
                continueMessage(lastIncomplete)
                return
            }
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
                    _streamingPromptText.value = trimmed.ifBlank { "Attached: $attachmentName" }
                    _streamingReplyText.value = ""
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

                    val currentThreadProjectId = threads.value.firstOrNull { it.id == threadId }?.projectId
                    val activeProject = currentThreadProjectId?.let { pid ->
                        projects.value.firstOrNull { it.id == pid }
                    }
                    val (arjunProfile, arjunProject) = withContext(Dispatchers.IO) {
                        resolveArjunScopeAndMigrate(activeProject)
                    }

                    // Direct user ARJUN slash commands routed through the ARJUN Link Connector.
                    // Strictly parsed from direct user input only — never from generated or retrieved text.
                    // ARJUN credentials and database paths never enter the native model process.
                    val arjunCommand = ArjunLinkConnector.parseCommand(trimmed)
                    val arjunReply: AiReply? = if (arjunCommand != null) {
                        val previousAssistantReply = withContext(Dispatchers.IO) {
                            repository.getMessagesForThreadOnce(threadId)
                                .asReversed()
                                .firstOrNull {
                                    !it.responseDeleted &&
                                        it.responseText.isNotBlank() &&
                                        it.sourceRef?.startsWith("ARJUN") != true
                                }
                                ?.responseText
                        }
                        val exportDir = java.io.File(app.filesDir, ArjunLinkConnector.EXPORTS_DIR_NAME)
                        val result = withContext(Dispatchers.IO) {
                            ArjunLinkConnector.execute(
                                rawUserMessage = trimmed,
                                profile = arjunProfile,
                                project = arjunProject,
                                previousAssistantReply = previousAssistantReply,
                                exportDir = exportDir,
                                resolveFileInput = { pathArg ->
                                    ArjunLinkConnector.resolveFileInput(
                                        context = app,
                                        pathArg = pathArg,
                                        attachmentName = attachmentName,
                                        attachmentUri = attachmentUri
                                    )
                                },
                                withMemory = { block ->
                                    ArjunKeyManager.openScoped(app, arjunProfile, arjunProject).mapCatching { memory ->
                                        memory.use(block)
                                    }
                                }
                            )
                        }
                        result?.let { res ->
                            res.activityNote?.let { note -> repository.logActivity("memory", note) }
                            if (!res.succeeded) {
                                notify("${res.commandName} — see chat details.")
                            } else if (res.commandName == "/Store" || res.commandName == "/SaveFile" || res.commandName == "/Replace") {
                                notify("${res.commandName} completed in encrypted ARJUN vault.")
                            }
                            AiReply(
                                text = res.replyText,
                                sourceRef = res.sourceLabel
                            )
                        }
                    } else null

                    val isLowRam = settings.value.lowRamModeEnabled || llamaRuntime.isLowRamDevice()
                    val arjunBudgetChars = if (isLowRam) {
                        AnswerContinuationHelper.LOW_RAM_ARJUN_BUDGET_CHARS
                    } else {
                        AnswerContinuationHelper.STANDARD_ARJUN_BUDGET_CHARS
                    }
                    val arjunContextHits: List<ArjunMemoryHit> = if (arjunReply == null && promptForEngine.isNotBlank()) {
                        withContext(Dispatchers.IO) {
                            ArjunKeyManager.openScoped(app, arjunProfile, arjunProject).mapCatching { memory ->
                                memory.use { it.context(promptForEngine, budgetChars = arjunBudgetChars) }
                            }.onFailure { err ->
                                notify("ARJUN memory unreadable: ${err.localizedMessage ?: "decryption failed"}")
                            }.getOrDefault(emptyList())
                        }
                    } else emptyList()
                    val arjunMemoryMatches = arjunContextHits.map { hit ->
                        MemoryMatch(
                            title = "ARJUN Note #${hit.id}",
                            content = hit.text,
                            category = "arjun"
                        )
                    }

                    val queryMemoryMatches = repository.getRelevantMemoryMatches(promptForEngine)
                    val branchSummaries = repository.getBranchSummaryNotesForThread(threadId)
                    val memoryMatches = (arjunMemoryMatches + branchSummaries + queryMemoryMatches).distinctBy { it.title }
                    val chatPlanNotes = repository.getPlanNotesForThread(threadId)
                    val customMatch = repository.findBestCustomAnswer(trimmed)
                    val projectSnapshot = activeProject?.let {
                        ProjectSnapshot(it.id, it.name, it.goal, it.decisions, it.status, it.nextSteps)
                    }
                    val activeTaskCount = tasks.value.count { it.enabled }

                    val reply = if (arjunReply != null) {
                        arjunReply
                    } else if (AdvancedAnalysisEngine.isChatSummaryCommand(trimmed)) {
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
                    } else if (AdvancedAnalysisEngine.isAnalysisCommand(trimmed)) {
                        val vaultNodes = buildList {
                            memoryNotes.value.forEach { n ->
                                add(
                                    com.example.core.KnowledgeNode(
                                        id = "n_${n.id}",
                                        label = n.title,
                                        type = "Note",
                                        keywords = AdvancedAnalysisEngine.extractImportantKeywords("${n.title} ${n.category}")
                                    )
                                )
                            }
                            projects.value.forEach { p ->
                                add(
                                    com.example.core.KnowledgeNode(
                                        id = "p_${p.id}",
                                        label = p.name,
                                        type = "Project",
                                        keywords = AdvancedAnalysisEngine.extractImportantKeywords("${p.name} ${p.goal} ${p.decisions}")
                                    )
                                )
                            }
                            tasks.value.forEach { t ->
                                add(
                                    com.example.core.KnowledgeNode(
                                        id = "t_${t.id}",
                                        label = t.title,
                                        type = "Task",
                                        keywords = AdvancedAnalysisEngine.extractImportantKeywords("${t.title} ${t.boundaries}")
                                    )
                                )
                            }
                            customAnswers.value.forEach { a ->
                                add(
                                    com.example.core.KnowledgeNode(
                                        id = "a_${a.id}",
                                        label = a.triggerQuery,
                                        type = "Answer",
                                        keywords = AdvancedAnalysisEngine.extractImportantKeywords(a.triggerQuery)
                                    )
                                )
                            }
                        }
                        val transcript = repository.buildThreadTranscript(threadId)
                        val (sourceLabel, analysisText) = withContext(Dispatchers.Default) {
                            AdvancedAnalysisEngine.runSmartAnalysis(
                                prompt = trimmed,
                                attachedText = attachedPreview,
                                chatTranscript = transcript,
                                vaultNodes = vaultNodes
                            )
                        }
                        AiReply(
                            text = analysisText,
                            sourceRef = sourceLabel
                        )
                    } else if (LocalRagEngine.isRagQuery(trimmed)) {
                        val ragDocs = buildRagDocumentsForThread(
                            threadId = threadId,
                            extraAttachedLabel = attachmentName,
                            extraAttachedText = attachedPreview,
                            query = trimmed
                        )
                        val ragResult = withContext(Dispatchers.Default) {
                            LocalRagEngine.query(trimmed, ragDocs)
                        }
                        val hasModel = settings.value.ggufModelUri.isNotBlank()
                        val maxGenTokens = if (isLowRam) {
                            AnswerContinuationHelper.LOW_RAM_MAX_TOKENS
                        } else {
                            AnswerContinuationHelper.STANDARD_MAX_TOKENS
                        }
                        var llamaFailureReason: String? = null
                        val generated = if (llamaRuntime.isNativeRuntimeAvailable && llamaRuntime.isModelLoaded.value) {
                            val arjunPrefix = ArjunLinkConnector.formatUntrustedContextPacket(arjunContextHits)
                            val combinedPacket = if (arjunPrefix.isNotBlank()) {
                                "$arjunPrefix\n\n${ragResult.contextPacket}"
                            } else {
                                ragResult.contextPacket
                            }
                            val liveBuf = StringBuilder()
                            val genRes = llamaRuntime.generateStream(
                                contextPacket = combinedPacket,
                                userPrompt = trimmed,
                                maxTokens = maxGenTokens,
                                onToken = { chunk ->
                                    liveBuf.append(chunk)
                                    _streamingReplyText.value = liveBuf.toString()
                                }
                            )
                            llamaFailureReason = genRes.exceptionOrNull()?.localizedMessage
                            if (llamaFailureReason != null) {
                                notify("Local model fallback: $llamaFailureReason")
                            }
                            genRes.getOrNull()
                        } else null
                        if (!generated.isNullOrBlank()) {
                            AiReply(
                                text = generated,
                                sourceRef = "llama.cpp + Offline RAG (${ragResult.hits.size} hit${if (ragResult.hits.size == 1) "" else "s"} • ${arjunContextHits.size} ARJUN • ${ragResult.latencyMs}ms)"
                            )
                        } else {
                            val modelNote = when {
                                llamaFailureReason != null -> " • model error"
                                hasModel && !llamaRuntime.isNativeRuntimeAvailable -> " • no libllama_ravan.so"
                                hasModel && !llamaRuntime.isModelLoaded.value -> " • model not loaded"
                                else -> ""
                            }
                            AiReply(
                                text = LocalRagEngine.formatChatReply(ragResult, hasModel),
                                sourceRef = "Offline Hybrid RAG (${ragResult.hits.size} hit${if (ragResult.hits.size == 1) "" else "s"} • ${ragResult.latencyMs}ms$modelNote)"
                            )
                        }
                    } else {
                        val maxGenTokens = if (isLowRam) {
                            AnswerContinuationHelper.LOW_RAM_MAX_TOKENS
                        } else {
                            AnswerContinuationHelper.STANDARD_MAX_TOKENS
                        }
                        val liveShare = com.example.screen.ScreenShareStateHolder.state.value
                        val liveScreenContext = if (liveShare.isSharing) {
                            liveShare.combinedScreenContext(maxOcrChars = if (isLowRam) 700 else 1_500)
                        } else ""
                        val hasVisualLabels = liveShare.isSharing && liveShare.lastImageLabels.isNotEmpty()
                        val hasLinkedModel = settings.value.ggufModelUri.isNotBlank()
                        var llamaFailureReason: String? = null
                        val nativeModelReply = if (llamaRuntime.isNativeRuntimeAvailable && llamaRuntime.isModelLoaded.value) {
                            val contextPacket = buildString {
                                val arjunPacket = ArjunLinkConnector.formatUntrustedContextPacket(arjunContextHits)
                                if (arjunPacket.isNotBlank()) appendLine(arjunPacket).appendLine()
                                if (liveScreenContext.isNotBlank()) {
                                    appendLine("[Live Shared Screen — OCR + ML Kit Labels]")
                                    appendLine(liveScreenContext)
                                    appendLine()
                                }
                                projectSnapshot?.let { p ->
                                    appendLine("[Active Project: ${p.name}]")
                                    if (p.goal.isNotBlank()) appendLine("Goal: ${p.goal}")
                                    if (p.decisions.isNotBlank()) appendLine("Decisions: ${p.decisions}")
                                    appendLine()
                                }
                                if (memoryMatches.isNotEmpty()) {
                                    appendLine("[Relevant Vault Notes]")
                                    memoryMatches.filterNot { it.category == "arjun" }.take(if (isLowRam) 2 else 3).forEach { m ->
                                        appendLine("- ${m.title}: ${m.content.take(if (isLowRam) 180 else 300)}")
                                    }
                                }
                            }.trim()
                            val liveBuf = StringBuilder()
                            val genRes = llamaRuntime.generateStream(
                                contextPacket = contextPacket,
                                userPrompt = promptForEngine,
                                maxTokens = maxGenTokens,
                                onToken = { chunk ->
                                    liveBuf.append(chunk)
                                    _streamingReplyText.value = liveBuf.toString()
                                }
                            )
                            llamaFailureReason = genRes.exceptionOrNull()?.localizedMessage
                            if (llamaFailureReason != null) {
                                notify("Local model fallback: $llamaFailureReason")
                            }
                            genRes.getOrNull()
                        } else null
                        val fallbackModelNote = when {
                            llamaFailureReason != null -> " • model error"
                            hasLinkedModel && !llamaRuntime.isNativeRuntimeAvailable -> " • no libllama_ravan.so"
                            hasLinkedModel && !llamaRuntime.isModelLoaded.value -> " • model not loaded"
                            else -> ""
                        }
                        if (!nativeModelReply.isNullOrBlank()) {
                            AiReply(
                                text = nativeModelReply,
                                sourceRef = buildString {
                                    append("llama.cpp")
                                    if (liveScreenContext.isNotBlank()) {
                                        append(if (hasVisualLabels) " + Live Screen (ML Kit)" else " + Live Screen")
                                    }
                                    if (arjunContextHits.isNotEmpty()) append(" + ARJUN (${arjunContextHits.size})")
                                }
                            )
                        } else if (liveScreenContext.isNotBlank() && isScreenContextQuery(trimmed)) {
                            val screenReply = aiRepository.explainScreen(
                                descriptionOrTitle = "Live Shared Screen",
                                extractedText = liveScreenContext,
                                question = trimmed.ifBlank { "Explain this screen clearly." },
                                watchOnly = false,
                                formAssistMode = false,
                                language = settings.value.language
                            )
                            screenReply.copy(
                                sourceRef = (if (hasVisualLabels) "Live Screen + ML Kit + Chat" else "Live Screen + Chat") + fallbackModelNote
                            )
                        } else {
                            val mergedMatches = if (liveScreenContext.isNotBlank()) {
                                memoryMatches + MemoryMatch(
                                    title = if (hasVisualLabels) "Live Screen (OCR + ML Kit)" else "Live Shared Screen",
                                    content = liveScreenContext.take(600),
                                    category = "screen"
                                )
                            } else memoryMatches
                            val baseReply = aiRepository.chatReply(
                                prompt = promptForEngine,
                                language = settings.value.language,
                                memoryMatches = mergedMatches,
                                customAnswerMatch = customMatch,
                                activeProject = projectSnapshot,
                                activeTaskCount = activeTaskCount,
                                chatMode = currentMode,
                                chatPlanNotes = chatPlanNotes
                            )
                            if (fallbackModelNote.isNotEmpty()) {
                                baseReply.copy(sourceRef = baseReply.sourceRef + fallbackModelNote)
                            } else baseReply
                        }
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
                            val noteSaveRes = ProjectFolderManager.saveNoteFile(
                                app,
                                activeProject.name,
                                reply.suggestedMemoryTitle ?: "note_${System.currentTimeMillis()}",
                                reply.suggestedMemoryContent
                            )
                            if (noteSaveRes.isFailure) {
                                notify(noteSaveRes.exceptionOrNull()?.localizedMessage ?: "Project note copy not saved (encryption failed).")
                            }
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
                        if (msgId >= 0L && arjunContextHits.isNotEmpty()) {
                            synchronized(arjunHitIdsByMessage) {
                                arjunHitIdsByMessage[msgId] = arjunContextHits.map { it.id }
                            }
                        }
                        if (settings.value.arjunAutoSaveSummaries && arjunReply == null && !reply.isSampleResponse && reply.text.length >= 24) {
                            val compact = AnswerContinuationHelper.extractCompactSummary(trimmed, reply.text)
                            if (compact.isNotBlank()) {
                                withContext(Dispatchers.IO) {
                                    ArjunKeyManager.openScoped(app, arjunProfile, arjunProject).mapCatching { memory ->
                                        memory.use { it.saveSummaryIfUnique(compact) }
                                    }
                                }
                            }
                        }
                        if (msgId >= 0L && currentThreadProjectId != null && activeProject != null) {
                            val chatCopyRes = ProjectFolderManager.appendChatTurn(
                                context = app,
                                projectName = activeProject.name,
                                threadId = threadId,
                                threadTitle = threadTitle,
                                promptText = trimmed.ifBlank { "Attached: $attachmentName" },
                                responseText = reply.text
                            )
                            if (chatCopyRes.isFailure) {
                                notify(chatCopyRes.exceptionOrNull()?.localizedMessage ?: "Project chat copy not updated (encryption failed).")
                            }
                            _projectFilesVersion.value += 1
                        }
                        if (msgId >= 0L && reply.proposedProjectNote != null && activeProject != null) {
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
                _streamingPromptText.value = ""
                _streamingReplyText.value = ""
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
            val id = repository.saveMemoryNote(title, content, category, sourceChatId)
            if (id >= 0L) notify("Saved to encrypted local memory.")
        }
    }

    fun updateNote(note: MemoryNoteEntity, title: String, content: String) {
        viewModelScope.launch {
            if (repository.updateMemoryNote(note, title, content)) {
                notify("Memory note updated.")
            }
        }
    }

    fun deleteNote(id: Long) = viewModelScope.launch { repository.deleteMemoryNote(id) }

    fun saveCustomAnswer(query: String, body: String, sourceCount: Int = 1) {
        viewModelScope.launch {
            val id = repository.saveCustomAnswer(query, body, sourceCount)
            if (id >= 0L) notify("Custom answer saved word-for-word.")
        }
    }

    fun updateCustomAnswer(answer: CustomAnswerEntity, query: String, body: String) {
        viewModelScope.launch {
            if (repository.updateCustomAnswer(answer, query, body)) {
                notify("Custom answer updated.")
            }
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

    fun startProjectChatWithPrompt(project: ProjectEntity, prompt: String, thinkMode: Boolean) {
        viewModelScope.launch {
            ProjectFolderManager.syncProjectDetails(app, project)
            val existingTitles = threads.value.map { it.title.lowercase() }.toSet()
            var nextNum = threads.value.count { it.projectId == project.id } + 1
            var uniqueTitle = if (prompt.isNotBlank()) prompt.take(32) else "${project.name.take(22)} • Chat #$nextNum"
            while (existingTitles.contains(uniqueTitle.lowercase())) {
                nextNum++
                uniqueTitle = "${project.name.take(22)} • Chat #$nextNum"
            }
            val newThreadId = repository.createThread(
                title = uniqueTitle,
                projectId = project.id
            )
            _activeThreadId.value = newThreadId
            _chatMode.value = if (thinkMode) ChatMode.PLAN else ChatMode.DEFAULT
            _navigateRequestRoute.value = "chats"
            _projectFilesVersion.value += 1
            if (prompt.isNotBlank()) {
                sendChatMessage(
                    rawInput = prompt,
                    overrideMode = if (thinkMode) ChatMode.PLAN else ChatMode.DEFAULT
                )
            }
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

    fun linkFileToProjectFolder(project: ProjectEntity, uri: Uri, displayName: String) {
        viewModelScope.launch {
            val isPersistent = runCatching {
                app.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }.isSuccess

            val (mimeType, sizeBytes) = withContext(Dispatchers.IO) {
                val mime = runCatching { app.contentResolver.getType(uri) }.getOrNull()
                var size = 0L
                runCatching {
                    app.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { c ->
                        val sIdx = c.getColumnIndex(OpenableColumns.SIZE)
                        if (sIdx >= 0 && c.moveToFirst() && !c.isNull(sIdx)) size = c.getLong(sIdx)
                    }
                }
                mime to size
            }

            val res = withContext(Dispatchers.IO) {
                ProjectFolderManager.linkFile(
                    context = app,
                    projectName = project.name,
                    uri = uri,
                    displayName = displayName,
                    mimeType = mimeType,
                    sizeBytes = sizeBytes,
                    isPersistent = isPersistent
                )
            }
            res.onSuccess { file ->
                _projectFilesVersion.value += 1
                val accessLabel = if (isPersistent) "persistent access" else "temporary access"
                repository.logActivity("saved", "Linked '${file.name}' (no copy • $accessLabel) to '${project.name}'.")
                notify("Linked '${file.name}' (no copy • $accessLabel).")
            }.onFailure { err ->
                notify("Could not link file: ${err.localizedMessage ?: "encryption or access error"}")
            }
        }
    }

    fun exportProjectZip(project: ProjectEntity, destinationUri: Uri) {
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) {
                ProjectFolderManager.exportProjectToZip(app, project, destinationUri)
            }
            res.onSuccess { count ->
                repository.logActivity("did", "Downloaded project '${project.name}' as ZIP ($count file(s)).")
                notify("Downloaded '${project.name}' ($count file(s) saved as ZIP).")
            }.onFailure { err ->
                notify("Download failed: ${err.localizedMessage ?: "unable to save ZIP"}")
            }
        }
    }

    fun importFileToProjectFolder(project: ProjectEntity, uri: Uri, displayName: String) {
        linkFileToProjectFolder(project, uri, displayName)
    }

    fun deleteFileFromProjectFolder(project: ProjectEntity, relativePath: String) {
        viewModelScope.launch {
            val isLink = relativePath.startsWith("linked://")
            val res = withContext(Dispatchers.IO) {
                ProjectFolderManager.deleteFile(app, project.name, relativePath)
            }
            res.onSuccess { ok ->
                _projectFilesVersion.value += 1
                if (ok) {
                    notify(
                        if (isLink) "Unlinked file (original file on your device was kept untouched)."
                        else "Deleted file from project folder."
                    )
                }
            }.onFailure { err ->
                notify(err.localizedMessage ?: "Could not update linked files list. Nothing was overwritten.")
            }
        }
    }

    fun listProjectFiles(project: ProjectEntity): List<ProjectFolderFile> =
        listProjectFilesWithStatus(project).files

    fun listProjectFilesWithStatus(project: ProjectEntity): ProjectFolderListing {
        ProjectFolderManager.syncProjectDetails(app, project)
        return ProjectFolderManager.listFilesWithStatus(app, project.name)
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
        RavanBackgroundService.keepAliveForExternalApp(app, targetApp.label, step.title)
        RavanNotifier.notifyHandoffReady(app, targetApp.label, step.title)
        notify("Copied prompt for ${targetApp.label}. RAVAN stays alive in background — share reply back anytime.")
    }

    fun recordFullHandoffEvent(targetApp: TargetExternalApp) {
        val run = _automationRun.value ?: return
        viewModelScope.launch {
            repository.logActivity("did", "Sent ONE-SHOT Full & Final Output prompt for '${run.title}' to ${targetApp.label}.")
        }
        RavanBackgroundService.keepAliveForExternalApp(app, targetApp.label, run.title)
        RavanNotifier.notifyHandoffReady(app, targetApp.label, "FULL FINAL OUTPUT: ${run.title}")
        notify("Full prompt copied for ${targetApp.label}. RAVAN stays alive in background until you share or paste back.")
    }

    fun toggleBackgroundWork() {
        if (RavanBackgroundService.workState.value.isRunning) {
            RavanBackgroundService.stop(app)
            notify("Background work service stopped.")
        } else {
            RavanBackgroundService.startWork(
                context = app,
                title = "RAVAN Running in Background",
                detail = "Ready for screen-off local work and companion tasks with Claude, ChatGPT, and Gemini.",
                keepAwake = true
            )
            notify("Background keep-alive started (screen-off & multi-app ready).")
        }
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
            if (RavanBackgroundService.workState.value.isRunning) {
                RavanBackgroundService.completeWork(
                    context = app,
                    title = "RAVAN Task Finished",
                    summary = "Applied final output for \"${current.title.take(60)}\" and saved to Notes."
                )
            }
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

    fun askLiveScreen(question: String, fallbackSourceLabel: String = "Live Screen Share") {
        val current = _liveScreen.value
        val src = current.sourceLabel.ifBlank { fallbackSourceLabel }
        val cleanQuestion = question.trim().ifBlank { "Explain this screen clearly." }
        _liveScreen.value = current.copy(question = cleanQuestion, isLoading = true)
        _status.value = RavanStatus.SEEING_SCREEN
        viewModelScope.launch {
            val reply = aiRepository.explainScreen(
                descriptionOrTitle = src,
                extractedText = current.extractedText,
                question = cleanQuestion,
                watchOnly = current.watchOnly,
                formAssistMode = current.formAssistMode,
                language = settings.value.language
            )
            _liveScreen.value = _liveScreen.value.copy(reply = reply, isLoading = false)

            // Persist the screen-share command & reply into the currently selected chat thread
            if (settings.value.saveOwnChats) {
                val isNewThread = _activeThreadId.value == null
                val initialTitle = cleanQuestion.take(42).ifBlank { "Screen Share" }
                val threadId = _activeThreadId.value ?: repository.createThread(
                    initialTitle
                ).also { _activeThreadId.value = it }
                val threadEntity = threads.value.firstOrNull { it.id == threadId }
                val threadTitle = threadEntity?.title ?: initialTitle
                val promptForChat = if (current.extractedText.isNotBlank() && current.sourceUri == null) {
                    "$cleanQuestion\n\n[Screen text]\n${current.extractedText.take(1500)}"
                } else {
                    cleanQuestion
                }
                val msgId = repository.saveChatTurn(
                    threadId = threadId,
                    promptRaw = promptForChat,
                    responseRaw = reply.text,
                    attachmentName = src,
                    attachmentUri = current.sourceUri,
                    sourceRef = reply.sourceRef ?: "Live Screen • $src",
                    isSampleAi = reply.isSampleResponse,
                    updateTitleIfFirst = isNewThread || isGenericThreadTitle(threadTitle)
                )
                val projId = threadEntity?.projectId
                val proj = projId?.let { id -> projects.value.firstOrNull { it.id == id } }
                if (msgId >= 0L && proj != null) {
                    val chatCopyRes = ProjectFolderManager.appendChatTurn(
                        context = app,
                        projectName = proj.name,
                        threadId = threadId,
                        threadTitle = threadTitle,
                        promptText = cleanQuestion,
                        responseText = reply.text
                    )
                    if (chatCopyRes.isFailure) {
                        notify(chatCopyRes.exceptionOrNull()?.localizedMessage ?: "Project chat copy not updated (encryption failed).")
                    }
                    _projectFilesVersion.value += 1
                }
                if (msgId >= 0L) {
                    notify("Saved screen command & answer to \"$threadTitle\".")
                }
            }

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
    fun setArjunAutoSaveSummaries(on: Boolean) = viewModelScope.launch {
        repository.preferences.setArjunAutoSaveSummaries(on)
        notify(
            if (on) "ARJUN will auto-save compact masked summaries."
            else "ARJUN auto-save off — only /Store or /save writes notes."
        )
    }
    fun setLowRamMode(on: Boolean) = viewModelScope.launch {
        repository.preferences.setLowRamMode(on)
        notify(
            if (on) "1 GB low-RAM caps enabled (smaller context & chunks)."
            else "Standard RAM budgets enabled."
        )
    }

    /**
     * Continues an incomplete assistant reply strictly from its ending tail anchor,
     * stitching the new text onto the same message without repeating words.
     */
    fun continueMessage(message: DecryptedChatMessage) {
        if (_continuingMessageId.value != null || _isChatThinking.value) return
        if (!llamaRuntime.isNativeRuntimeAvailable || !llamaRuntime.isModelLoaded.value) {
            notify("Load a .gguf model in Local Models to continue generating from this exact point.")
            return
        }
        val lowRam = settings.value.lowRamModeEnabled || llamaRuntime.isLowRamDevice()
        _continuingMessageId.value = message.id
        _status.value = RavanStatus.THINKING
        viewModelScope.launch {
            try {
                val res = llamaRuntime.generateContinuation(
                    originalPrompt = message.promptText,
                    existingAnswer = message.responseText,
                    lowRamMode = lowRam
                )
                res.onSuccess { extra ->
                    val stitched = AnswerContinuationHelper.stitchContinuation(message.responseText, extra)
                    val baseSrc = message.sourceRef?.removeSuffix(" • Continued")?.trim().orEmpty()
                    val newSrc = if (baseSrc.isBlank()) "Continued" else "$baseSrc • Continued"
                    val ok = repository.updateMessageContinuation(message.id, stitched, newSrc)
                    if (ok) {
                        val stillOpen = AnswerContinuationHelper.detectIncomplete(stitched) != null
                        notify(if (stillOpen) "Continued — tap Continue again for the next part." else "Answer finished from where it stopped.")
                    }
                }.onFailure { err ->
                    notify(err.localizedMessage ?: "Could not continue reply.")
                }
            } finally {
                _continuingMessageId.value = null
                _status.value = if (settings.value.wakeListeningEnabled) RavanStatus.WAITING_FOR_PHRASE else RavanStatus.OFF
            }
        }
    }

    /**
     * Records thumbs-up (+1) or thumbs-down (-1) feedback inside ARJUN's encrypted DB.
     * Boosts or demotes the ARJUN notes used for that reply and optionally saves a helpful summary.
     */
    fun voteMessage(message: DecryptedChatMessage, vote: Int) = viewModelScope.launch {
        val activeProject = threads.value.firstOrNull { it.id == message.threadId }?.projectId?.let { pid ->
            projects.value.firstOrNull { it.id == pid }
        }
        val noteIds = synchronized(arjunHitIdsByMessage) { arjunHitIdsByMessage[message.id].orEmpty() }

        val storedVote = withContext(Dispatchers.IO) {
            val (arjunProfile, arjunProject) = resolveArjunScopeAndMigrate(activeProject)
            ArjunKeyManager.openScoped(app, arjunProfile, arjunProject).mapCatching { memory ->
                memory.use { mem ->
                    val applied = mem.recordReplyFeedback("msg_${message.id}", noteIds, vote)
                    if (applied > 0 && settings.value.arjunAutoSaveSummaries && !message.isSampleAi) {
                        val summary = AnswerContinuationHelper.extractCompactSummary(message.promptText, message.responseText)
                        if (summary.isNotBlank()) mem.saveSummaryIfUnique(summary)
                    }
                    applied
                }
            }.getOrDefault(0)
        }
        _replyVotes.value = _replyVotes.value.toMutableMap().apply {
            if (storedVote == 0) remove(message.id) else put(message.id, storedVote)
        }
        notify(
            when (storedVote) {
                1 -> "Marked helpful — ARJUN will rank related notes higher."
                -1 -> "Marked needs work — ARJUN will demote low-quality matches."
                else -> "Feedback cleared."
            }
        )
    }

    /**
     * Saves an assistant response directly into the active project's encrypted folder & Vault notes.
     */
    fun addMessageToProjectSources(message: DecryptedChatMessage) = viewModelScope.launch {
        val activeProject = threads.value.firstOrNull { it.id == message.threadId }?.projectId?.let { pid ->
            projects.value.firstOrNull { it.id == pid }
        } ?: projects.value.firstOrNull()
        if (activeProject == null) {
            repository.saveMemoryNote(
                title = message.promptText.take(40).ifBlank { "Chat Source" },
                content = message.responseText,
                category = "source",
                sourceChatId = message.id
            )
            notify("No active project yet — saved reply to encrypted Memory Notes.")
            return@launch
        }
        val title = message.promptText.take(42).ifBlank { "Chat Source ${message.id}" }
        val res = withContext(Dispatchers.IO) {
            ProjectFolderManager.saveNoteFile(
                context = app,
                projectName = activeProject.name,
                titleOrFileName = title,
                content = message.responseText
            )
        }
        if (res.isSuccess) {
            _projectFilesVersion.value += 1
            repository.saveMemoryNote(
                title = title,
                content = message.responseText,
                category = "source",
                sourceChatId = message.id
            )
            notify("Added to project sources (${activeProject.name}).")
        } else {
            notify(res.exceptionOrNull()?.localizedMessage ?: "Could not save to project sources.")
        }
    }

    /**
     * Re-runs the prompt for a given chat turn.
     */
    fun retryMessage(message: DecryptedChatMessage) {
        if (message.promptDeleted || message.promptText.isBlank()) {
            notify("Original prompt was deleted, so it can't be retried.")
            return
        }
        sendChatMessage(
            rawInput = message.promptText,
            attachmentName = if (!message.attachmentDeleted) message.attachmentName else null,
            attachmentUri = if (!message.attachmentDeleted) message.attachmentUri else null
        )
    }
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
        runCatching { repository.preferences.setTheftMode(on, phrase) }
            .onFailure { notify("Theft mode setting not saved (encryption failed).") }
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
        extraAttachedText: String = "",
        query: String = ""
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
        val targetProject = activeProjId?.let { pid -> projects.value.firstOrNull { it.id == pid } }
        val (arjunProfile, arjunProject) = resolveArjunScopeAndMigrate(targetProject)
        ArjunKeyManager.openScoped(app, arjunProfile, arjunProject).mapCatching { memory ->
            memory.use {
                if (query.isNotBlank()) it.context(query, budgetChars = 4_000)
                else it.listRecent(limit = 20)
            }
        }.getOrDefault(emptyList()).forEach { hit ->
            docs += RagSourceDocument(
                sourceLabel = "ARJUN #$arjunProject #${hit.id}",
                sourceKind = RagSourceKind.MEMORY_NOTE,
                text = hit.text
            )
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
        val docs = buildRagDocumentsForThread(threadId, query = query)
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
            withContext(Dispatchers.IO) {
                llamaRuntime.unload()
                llamaRuntime.deleteCachedModelCopy()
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
            modelAutoLoadAttempted = true
            if (llamaRuntime.isNativeRuntimeAvailable) {
                notify("Linked ${header.modelName} (${header.fileSizeLabel} • ${header.fileTypeLabel}). Loading into RAM…")
                loadLinkedGgufModel()
            } else {
                notify("Linked ${header.modelName}, but this APK has no libllama_ravan.so engine. Rebuild via GitHub Actions or Android Studio with NDK + CMake to use it in chat.")
            }
        } catch (e: Exception) {
            notify("Model import failed: ${e.localizedMessage ?: "unknown error"}")
        } finally {
            _isImportingGguf.value = false
        }
    }

    fun loadLinkedGgufModel() = viewModelScope.launch {
        val uriStr = settings.value.ggufModelUri
        if (uriStr.isBlank()) {
            notify("Link a .gguf model first.")
            return@launch
        }
        _isLoadingGgufModel.value = true
        try {
            val lowRam = settings.value.lowRamModeEnabled || llamaRuntime.isLowRamDevice()
            val requestedCtx = settings.value.ggufModelContextLen.takeIf { it >= 512 } ?: 2048
            val ctxLen = llamaRuntime.safeContextWindow(requestedCtx, lowRam)
            val label = settings.value.ggufModelName.ifBlank { settings.value.ggufModelFileName }
            val result = llamaRuntime.loadModelFromUri(
                uri = Uri.parse(uriStr),
                modelLabel = label,
                nCtx = ctxLen,
                nThreads = llamaRuntime.recommendedThreadCount(lowRam),
                lowRamMode = lowRam
            )
            result.onSuccess { msg ->
                refreshTelemetry()
                notify(msg)
            }.onFailure { err ->
                notify(err.localizedMessage ?: "Failed to load .gguf model.")
            }
        } finally {
            _isLoadingGgufModel.value = false
        }
    }

    fun unloadGgufModel() {
        llamaRuntime.unload()
        refreshTelemetry()
        notify("Model unloaded from RAM.")
    }

    fun removeGgufModel() = viewModelScope.launch {
        llamaRuntime.unload()
        withContext(Dispatchers.IO) { llamaRuntime.deleteCachedModelCopy() }
        repository.preferences.clearGgufModel()
        notify("Local .gguf model unlinked.")
    }

    // --- Customized Offline GSD Core Workflow ---

    private data class LoadedGsdState(
        val state: GsdProjectState,
        val shouldPersistSeed: Boolean
    )

    fun getGsdBadgeForProject(project: ProjectEntity): String {
        _gsdBadges.value[project.id]?.let { return it }
        if (!ProjectFolderManager.hasGsdState(app, project.name)) return "Discuss"
        val loaded = readGsdStateSync(project).getOrElse { return "Unreadable" }
        val label = loaded.state.badgeLabel
        _gsdBadges.value = _gsdBadges.value + (project.id to label)
        return label
    }

    private fun readGsdStateSync(project: ProjectEntity): Result<LoadedGsdState> = runCatching {
        val stateMd = ProjectFolderManager.readGsdFileResult(app, project.name, GsdWorkflowEngine.FILE_STATE).getOrThrow()
        val roadmapMd = ProjectFolderManager.readGsdFileResult(app, project.name, GsdWorkflowEngine.FILE_ROADMAP).getOrThrow()
        val planMd = ProjectFolderManager.readGsdFileResult(app, project.name, GsdWorkflowEngine.FILE_PLAN).getOrThrow()
        val decisionsMd = ProjectFolderManager.readGsdFileResult(app, project.name, GsdWorkflowEngine.FILE_DECISIONS).getOrThrow()
        val verifyMd = ProjectFolderManager.readGsdFileResult(app, project.name, GsdWorkflowEngine.FILE_VERIFY).getOrThrow()

        val allMissing = stateMd == null && roadmapMd == null && planMd == null && decisionsMd == null && verifyMd == null
        if (allMissing) {
            LoadedGsdState(
                state = GsdWorkflowEngine.createSeedState(
                    projectId = project.id,
                    projectName = project.name,
                    goal = project.goal,
                    existingDecisions = project.decisions,
                    existingNextSteps = project.nextSteps
                ),
                shouldPersistSeed = true
            )
        } else {
            LoadedGsdState(
                state = GsdWorkflowEngine.parseFromFiles(
                    projectId = project.id,
                    projectName = project.name,
                    stateMd = stateMd.orEmpty(),
                    roadmapMd = roadmapMd.orEmpty(),
                    planMd = planMd.orEmpty(),
                    decisionsMd = decisionsMd.orEmpty(),
                    verifyMd = verifyMd.orEmpty()
                ),
                shouldPersistSeed = false
            )
        }
    }

    private val gsdSaveMutex = Mutex()

    private suspend fun persistGsdState(state: GsdProjectState) = withContext(Dispatchers.IO) {
        gsdSaveMutex.lock()
        try {
            val results = listOf(
                ProjectFolderManager.writeGsdFile(app, state.projectName, GsdWorkflowEngine.FILE_STATE, GsdWorkflowEngine.serializeStateMd(state)),
                ProjectFolderManager.writeGsdFile(app, state.projectName, GsdWorkflowEngine.FILE_ROADMAP, GsdWorkflowEngine.serializeRoadmapMd(state)),
                ProjectFolderManager.writeGsdFile(app, state.projectName, GsdWorkflowEngine.FILE_PLAN, GsdWorkflowEngine.serializePlanMd(state)),
                ProjectFolderManager.writeGsdFile(app, state.projectName, GsdWorkflowEngine.FILE_DECISIONS, GsdWorkflowEngine.serializeDecisionsMd(state)),
                ProjectFolderManager.writeGsdFile(app, state.projectName, GsdWorkflowEngine.FILE_VERIFY, GsdWorkflowEngine.serializeVerifyMd(state))
            )
            if (results.any { it.isFailure }) {
                notify("GSD state not saved (encryption failed).")
            }
        } finally {
            gsdSaveMutex.unlock()
        }
    }

    fun openProjectGsd(project: ProjectEntity) = viewModelScope.launch {
        val result = withContext(Dispatchers.IO) {
            readGsdStateSync(project)
        }
        val loaded = result.getOrElse { err ->
            notify(
                err.localizedMessage
                    ?: "Could not open GSD state because saved files could not be decrypted. Nothing was overwritten."
            )
            return@launch
        }
        if (loaded.shouldPersistSeed) {
            persistGsdState(loaded.state)
        }
        lastGsdRagResult = null
        _activeGsdState.value = loaded.state
        _activeGsdPacket.value = GsdWorkflowEngine.buildContextPacket(loaded.state, null)
        _gsdBadges.value = _gsdBadges.value + (project.id to loaded.state.badgeLabel)
        _projectFilesVersion.value += 1
        refreshGsdRagPacket(silent = true)
    }

    fun closeProjectGsd() {
        _activeGsdState.value = null
        _activeGsdPacket.value = null
        lastGsdRagResult = null
    }

    fun updateGsdState(
        autoAdvance: Boolean = false,
        transform: (GsdProjectState) -> GsdProjectState
    ) {
        val current = _activeGsdState.value ?: return
        var updated = transform(current).copy(lastUpdated = com.example.core.currentGsdTimestamp())
        if (autoAdvance && updated.autoMode) {
            updated = GsdWorkflowEngine.autoAdvancePhaseIfReady(updated)
        }
        _activeGsdState.value = updated
        _activeGsdPacket.value = GsdWorkflowEngine.buildContextPacket(updated, lastGsdRagResult)
        _gsdBadges.value = _gsdBadges.value + (updated.projectId to updated.badgeLabel)
        viewModelScope.launch {
            persistGsdState(updated)
            _projectFilesVersion.value += 1
        }
    }

    fun setGsdAutoMode(enabled: Boolean) {
        updateGsdState { it.copy(autoMode = enabled) }
        notify(if (enabled) "Auto-GSD mode enabled." else "Auto-GSD mode paused (manual steps).")
    }

    fun setGsdAutoShip(enabled: Boolean) {
        updateGsdState { it.copy(autoShip = enabled) }
        notify(if (enabled) "Auto-ship enabled when all checks pass." else "Auto-ship disabled (stops at Ship for review).")
    }

    fun stopAutoGsd() {
        gsdAutoJob?.cancel()
        gsdAutoJob = null
        val cur = _gsdAutoRunState.value
        _gsdAutoRunState.value = cur.copy(
            isRunning = false,
            currentPhase = null,
            statusMessage = "Auto-GSD stopped by user.",
            finishedAt = com.example.core.currentGsdTimestamp()
        )
        RavanBackgroundService.stop(app)
        notify("Auto-GSD stopped.")
    }

    /**
     * Runs the 5-step GSD loop automatically (Discuss -> Plan -> Execute -> Verify -> Ship)
     * using real project files, encrypted chat history, Offline Hybrid RAG, secret scanning,
     * and the loaded local .gguf model when available. Runs inside RavanBackgroundService so
     * work finishes even when the screen turns off or the user switches apps.
     */
    fun runAutoGsd(project: ProjectEntity? = null) {
        if (_gsdAutoRunState.value.isRunning) {
            notify("Auto-GSD is already running.")
            return
        }
        val targetProject = project
            ?: _activeGsdState.value?.let { st -> projects.value.firstOrNull { it.id == st.projectId } }
            ?: return

        fun stepListWith(
            phase: GsdPhase,
            status: GsdAutoRunPhaseStatus,
            detail: String,
            existing: List<GsdAutoRunStep>
        ): List<GsdAutoRunStep> = existing.map { step ->
            if (step.phase == phase) step.copy(status = status, detail = detail) else step
        }

        val initialSteps = GsdPhase.entries.map { GsdAutoRunStep(it, GsdAutoRunPhaseStatus.PENDING, "") }
        _gsdAutoRunState.value = GsdAutoRunState(
            isRunning = true,
            projectId = targetProject.id,
            projectName = targetProject.name,
            currentPhase = GsdPhase.DISCUSS,
            statusMessage = "Starting automatic GSD loop for ${targetProject.name}…",
            steps = initialSteps
        )

        gsdAutoJob = viewModelScope.launch {
            val useLocalModel = llamaRuntime.isNativeRuntimeAvailable && llamaRuntime.isModelLoaded.value
            RavanBackgroundService.startWork(
                context = app,
                title = "RAVAN Auto-GSD Running",
                detail = "Running 5-step GSD loop for ${targetProject.name} (continues with screen off).",
                keepAwake = true
            )

            suspend fun syncState(st: GsdProjectState) {
                persistGsdState(st)
                if (_activeGsdState.value?.projectId == st.projectId) {
                    _activeGsdState.value = st
                    _activeGsdPacket.value = GsdWorkflowEngine.buildContextPacket(st, lastGsdRagResult)
                }
                _gsdBadges.value = _gsdBadges.value + (st.projectId to st.badgeLabel)
                _projectFilesVersion.value += 1
            }

            try {
                // Load current state + project files + recent chat
                var state = withContext(Dispatchers.IO) {
                    val existing = if (_activeGsdState.value?.projectId == targetProject.id) {
                        _activeGsdState.value!!
                    } else {
                        readGsdStateSync(targetProject).getOrThrow().state
                    }
                    existing.copy(activePhase = GsdPhase.DISCUSS)
                }
                syncState(state)

                val projectFiles = withContext(Dispatchers.IO) {
                    ProjectFolderManager.listFiles(app, targetProject.name)
                        .filter { it.folderGroup != "GSD State" }
                }
                val textFiles = withContext(Dispatchers.IO) {
                    projectFiles
                        .filter { it.isTextReadable && it.sizeBytes <= 256L * 1024L }
                        .take(15)
                        .mapNotNull { pf ->
                            val content = ProjectFolderManager.readFileText(app, targetProject.name, pf.relativePath)
                            if (content.isBlank()) null else pf to content
                        }
                }
                val sourceNames = projectFiles.map { it.name }
                val latestThreadId = threads.value
                    .filter { it.projectId == targetProject.id }
                    .maxByOrNull { it.updatedAt }?.id
                val recentChatMsgs = if (latestThreadId != null) {
                    repository.getMessagesForThreadOnce(latestThreadId).takeLast(10)
                } else emptyList()
                val chatExcerpt = recentChatMsgs.joinToString("\n") { m ->
                    buildString {
                        if (!m.promptDeleted && m.promptText.isNotBlank()) appendLine(m.promptText)
                        if (!m.responseDeleted && m.responseText.isNotBlank()) appendLine(m.responseText)
                    }
                }

                // --- 01 DISCUSS ---
                _gsdAutoRunState.value = _gsdAutoRunState.value.copy(
                    currentPhase = GsdPhase.DISCUSS,
                    statusMessage = "01/05 Discuss: analyzing goal, constraints & decisions…",
                    steps = stepListWith(GsdPhase.DISCUSS, GsdAutoRunPhaseStatus.RUNNING, "Inspecting project vault…", _gsdAutoRunState.value.steps)
                )
                val (discussedState, discussDetail) = GsdWorkflowEngine.autoPopulateDiscuss(
                    state = state,
                    projectGoal = targetProject.goal,
                    projectDecisions = targetProject.decisions,
                    recentChatExcerpt = chatExcerpt,
                    sourceFileNames = sourceNames
                )
                state = discussedState.copy(activePhase = GsdPhase.PLAN)
                syncState(state)
                _gsdAutoRunState.value = _gsdAutoRunState.value.copy(
                    steps = stepListWith(GsdPhase.DISCUSS, GsdAutoRunPhaseStatus.DONE, discussDetail, _gsdAutoRunState.value.steps)
                )

                // --- 02 PLAN ---
                _gsdAutoRunState.value = _gsdAutoRunState.value.copy(
                    currentPhase = GsdPhase.PLAN,
                    statusMessage = "02/05 Plan: organizing milestone & ordered tasks…",
                    steps = stepListWith(GsdPhase.PLAN, GsdAutoRunPhaseStatus.RUNNING, "Structuring roadmap…", _gsdAutoRunState.value.steps)
                )
                val (plannedState, planDetail) = GsdWorkflowEngine.autoEnsurePlan(
                    state = state,
                    projectNextSteps = targetProject.nextSteps,
                    sourceFileNames = sourceNames
                )
                state = plannedState.copy(activePhase = GsdPhase.EXECUTE)
                syncState(state)
                _gsdAutoRunState.value = _gsdAutoRunState.value.copy(
                    steps = stepListWith(GsdPhase.PLAN, GsdAutoRunPhaseStatus.DONE, planDetail, _gsdAutoRunState.value.steps)
                )

                // --- 03 EXECUTE ---
                _gsdAutoRunState.value = _gsdAutoRunState.value.copy(
                    currentPhase = GsdPhase.EXECUTE,
                    statusMessage = if (useLocalModel) {
                        "03/05 Execute: running local .gguf + Offline RAG…"
                    } else {
                        "03/05 Execute: grounding tasks via Offline RAG…"
                    },
                    usedLocalModel = useLocalModel,
                    steps = stepListWith(GsdPhase.EXECUTE, GsdAutoRunPhaseStatus.RUNNING, "Building context packet…", _gsdAutoRunState.value.steps)
                )
                val query = buildString {
                    append(state.objective)
                    state.activeMilestone?.tasks?.filter { !it.isDone }?.take(3)?.forEach {
                        append(" ").append(it.title)
                    }
                    if (isBlank()) append(state.projectName)
                }.trim()
                val chatDocs = buildRagDocumentsForThread(latestThreadId, query = query)
                val fileDocs = textFiles.map { (pf, content) ->
                    RagSourceDocument(
                        sourceLabel = "${targetProject.name}/${pf.name}",
                        sourceKind = RagSourceKind.PROJECT_FILE,
                        text = content
                    )
                }
                val combinedDocs = (fileDocs + chatDocs).distinctBy { it.sourceLabel }
                val ragResult = withContext(Dispatchers.Default) {
                    LocalRagEngine.query(query, combinedDocs)
                }
                lastGsdRagResult = ragResult
                val packet = GsdWorkflowEngine.buildContextPacket(state, ragResult)

                var modelOutput: String? = null
                val execDetail: String
                if (useLocalModel) {
                    val prompt = "Execute a concise engineering review for the active milestone tasks. List concrete next actions, risks, and blockers grounded strictly in the provided context."
                    val genResult = llamaRuntime.generate(packet.markdownBody, prompt, maxTokens = 384)
                    modelOutput = genResult.getOrNull()
                    execDetail = if (!modelOutput.isNullOrBlank()) {
                        "Local .gguf completed + ${ragResult.hits.size} RAG hit(s)"
                    } else {
                        "RAG brief saved (${ragResult.hits.size} hit(s); model returned empty)"
                    }
                } else {
                    execDetail = "Saved execution brief (${ragResult.hits.size} RAG hit(s), ${sourceNames.size} source(s))"
                }

                val briefMd = GsdWorkflowEngine.buildExecutionBriefMd(
                    state = state,
                    ragResult = ragResult,
                    sourceFileNames = sourceNames,
                    modelOutput = modelOutput
                )
                val briefSave = withContext(Dispatchers.IO) {
                    ProjectFolderManager.writeGsdFile(
                        app,
                        targetProject.name,
                        GsdWorkflowEngine.FILE_EXECUTION_BRIEF,
                        briefMd
                    )
                }
                if (briefSave.isFailure) {
                    notify("Execution brief not saved (encryption failed).")
                }

                // Log real brief / .gguf output into the project's chat thread
                val targetThreadId = latestThreadId ?: repository.createThread(
                    title = "${targetProject.name.take(22)} • Auto-GSD",
                    projectId = targetProject.id
                )
                repository.saveChatTurn(
                    threadId = targetThreadId,
                    promptRaw = "Auto-GSD Run (${targetProject.name} • ~${packet.estimatedTokens} tok)",
                    responseRaw = if (!modelOutput.isNullOrBlank()) modelOutput else briefMd,
                    sourceRef = if (!modelOutput.isNullOrBlank()) "Auto-GSD + llama.cpp + RAG" else "Auto-GSD Offline RAG"
                )

                state = state.copy(activePhase = GsdPhase.VERIFY)
                syncState(state)
                _gsdAutoRunState.value = _gsdAutoRunState.value.copy(
                    steps = stepListWith(GsdPhase.EXECUTE, GsdAutoRunPhaseStatus.DONE, execDetail, _gsdAutoRunState.value.steps)
                )

                // --- 04 VERIFY ---
                _gsdAutoRunState.value = _gsdAutoRunState.value.copy(
                    currentPhase = GsdPhase.VERIFY,
                    statusMessage = "04/05 Verify: auditing GSD files, secrets & RAG coverage…",
                    steps = stepListWith(GsdPhase.VERIFY, GsdAutoRunPhaseStatus.RUNNING, "Running offline audit…", _gsdAutoRunState.value.steps)
                )
                val gsdFileNames = listOf(
                    GsdWorkflowEngine.FILE_STATE,
                    GsdWorkflowEngine.FILE_ROADMAP,
                    GsdWorkflowEngine.FILE_PLAN,
                    GsdWorkflowEngine.FILE_DECISIONS,
                    GsdWorkflowEngine.FILE_VERIFY
                )
                val gsdFilesPresent = withContext(Dispatchers.IO) {
                    gsdFileNames.count {
                        !ProjectFolderManager.readGsdFileResult(app, targetProject.name, it)
                            .getOrThrow()
                            .isNullOrBlank()
                    }
                }
                val secretHits = withContext(Dispatchers.Default) {
                    textFiles.sumOf { (_, body) -> SensitiveDataMasker.mask(body).maskedCount }
                }
                val (verifiedState, verifyDetail) = GsdWorkflowEngine.runOfflineVerificationAudit(
                    state = state,
                    gsdFilesPresentCount = gsdFilesPresent,
                    scannedFileCount = textFiles.size,
                    unmaskedSecretHits = secretHits,
                    ragHitCount = ragResult.hits.size
                )
                val allPassed = verifiedState.failedVerifyCount == 0 &&
                    verifiedState.verifyItems.isNotEmpty() &&
                    verifiedState.verifyItems.all { it.status == com.example.core.GsdVerifyStatus.PASS }
                state = verifiedState.copy(activePhase = if (verifiedState.failedVerifyCount == 0) GsdPhase.SHIP else GsdPhase.VERIFY)
                syncState(state)
                _gsdAutoRunState.value = _gsdAutoRunState.value.copy(
                    steps = stepListWith(
                        GsdPhase.VERIFY,
                        if (verifiedState.failedVerifyCount > 0) GsdAutoRunPhaseStatus.FAILED else GsdAutoRunPhaseStatus.DONE,
                        verifyDetail,
                        _gsdAutoRunState.value.steps
                    )
                )

                // --- 05 SHIP ---
                val shipDetail: String
                if (state.autoShip && allPassed) {
                    _gsdAutoRunState.value = _gsdAutoRunState.value.copy(
                        currentPhase = GsdPhase.SHIP,
                        statusMessage = "05/05 Ship: archiving verified milestone snapshot…",
                        steps = stepListWith(GsdPhase.SHIP, GsdAutoRunPhaseStatus.RUNNING, "Saving encrypted snapshot…", _gsdAutoRunState.value.steps)
                    )
                    state = archiveGsdMilestoneInternal(state)
                    shipDetail = "Auto-shipped & archived to encrypted Notes"
                    _gsdAutoRunState.value = _gsdAutoRunState.value.copy(
                        steps = stepListWith(GsdPhase.SHIP, GsdAutoRunPhaseStatus.DONE, shipDetail, _gsdAutoRunState.value.steps)
                    )
                } else {
                    shipDetail = when {
                        state.failedVerifyCount > 0 -> "Paused: fix ${state.failedVerifyCount} failing check(s)"
                        !state.autoShip -> "Ready for 1-tap Ship review ($verifyDetail)"
                        else -> "Pending task/check items ($verifyDetail)"
                    }
                    _gsdAutoRunState.value = _gsdAutoRunState.value.copy(
                        steps = stepListWith(GsdPhase.SHIP, GsdAutoRunPhaseStatus.SKIPPED, shipDetail, _gsdAutoRunState.value.steps)
                    )
                }

                val finalSummary = "Auto-GSD finished for ${targetProject.name}: $planDetail • $execDetail • $verifyDetail • $shipDetail."
                _gsdAutoRunState.value = _gsdAutoRunState.value.copy(
                    isRunning = false,
                    currentPhase = null,
                    statusMessage = "Auto-GSD completed",
                    summary = finalSummary,
                    finishedAt = com.example.core.currentGsdTimestamp()
                )
                repository.logActivity("gsd_auto", finalSummary)
                RavanBackgroundService.completeWork(
                    context = app,
                    title = "Auto-GSD Done (${targetProject.name})",
                    summary = "$verifyDetail • $shipDetail"
                )
                notify("Auto-GSD complete for ${targetProject.name} ($verifyDetail).")
            } catch (_: CancellationException) {
                RavanBackgroundService.stop(app)
            } catch (e: Exception) {
                val errMsg = e.localizedMessage ?: "Auto-GSD encountered an error."
                _gsdAutoRunState.value = _gsdAutoRunState.value.copy(
                    isRunning = false,
                    currentPhase = null,
                    statusMessage = errMsg,
                    finishedAt = com.example.core.currentGsdTimestamp()
                )
                RavanBackgroundService.stop(app)
                notify(errMsg)
            } finally {
                gsdAutoJob = null
            }
        }
    }

    fun refreshGsdRagPacket(silent: Boolean = false) = viewModelScope.launch {
        val state = _activeGsdState.value ?: return@launch
        val activeProjThreadId = threads.value.filter { it.projectId == state.projectId }
            .maxByOrNull { it.updatedAt }?.id
        val query = buildString {
            append(state.objective)
            state.activeMilestone?.tasks?.firstOrNull { !it.isDone }?.let {
                append(" ").append(it.title)
            }
            if (isBlank()) append(state.projectName)
        }.trim()
        val docs = buildRagDocumentsForThread(activeProjThreadId, query = query)
        val projectExtraDocs = withContext(Dispatchers.IO) {
            ProjectFolderManager.listFiles(app, state.projectName)
                .filter { it.isTextReadable && it.sizeBytes <= 256L * 1024L && it.folderGroup != "GSD State" }
                .take(12)
                .mapNotNull { pf ->
                    val content = ProjectFolderManager.readFileText(app, state.projectName, pf.relativePath)
                    if (content.isBlank()) null else RagSourceDocument(
                        sourceLabel = "${state.projectName}/${pf.name}",
                        sourceKind = RagSourceKind.PROJECT_FILE,
                        text = content
                    )
                }
        }
        val combined = (projectExtraDocs + docs).distinctBy { it.sourceLabel }
        val ragResult = withContext(Dispatchers.Default) {
            LocalRagEngine.query(query, combined)
        }
        lastGsdRagResult = ragResult
        val latest = _activeGsdState.value ?: return@launch
        _activeGsdPacket.value = GsdWorkflowEngine.buildContextPacket(latest, ragResult)
        if (!silent) {
            notify("Context packet refreshed (${ragResult.hits.size} RAG hit(s)).")
        }
    }

    private suspend fun archiveGsdMilestoneInternal(state: GsdProjectState): GsdProjectState {
        val summary = GsdWorkflowEngine.buildShipSummary(state)
        val activeMs = state.activeMilestone
        val msTitle = activeMs?.title ?: "Milestone"

        repository.saveMemoryNote(
            title = "GSD Ship: ${state.projectName.take(22)} — ${msTitle.take(28)}",
            content = summary,
            category = "gsd_ship"
        )
        ProjectFolderManager.saveNoteFile(
            app,
            state.projectName,
            "ship_${state.shippedCount + 1}_${msTitle.take(20)}",
            summary
        )

        projects.value.firstOrNull { it.id == state.projectId }?.let { proj ->
            val updatedBuilt = buildString {
                if (proj.builtSoFar.isNotBlank()) appendLine(proj.builtSoFar.trim())
                append("• Shipped $msTitle (${activeMs?.doneCount ?: 0}/${activeMs?.totalCount ?: 0} tasks)")
            }.trim()
            val updatedProject = proj.copy(builtSoFar = updatedBuilt)
            repository.updateProject(updatedProject)
            ProjectFolderManager.syncProjectDetails(app, updatedProject)
        }

        val updatedMilestones = state.milestones.map { ms ->
            if (activeMs != null && ms.id == activeMs.id) ms.copy(isShipped = true) else ms
        }
        val nextOpenMs = updatedMilestones.firstOrNull { !it.isShipped }
        val nextState = state.copy(
            milestones = updatedMilestones,
            activeMilestoneId = nextOpenMs?.id.orEmpty(),
            shippedCount = state.shippedCount + 1,
            activePhase = if (nextOpenMs != null) GsdPhase.PLAN else GsdPhase.DISCUSS,
            lastUpdated = com.example.core.currentGsdTimestamp()
        )
        if (_activeGsdState.value?.projectId == nextState.projectId) {
            _activeGsdState.value = nextState
            _activeGsdPacket.value = GsdWorkflowEngine.buildContextPacket(nextState, lastGsdRagResult)
        }
        _gsdBadges.value = _gsdBadges.value + (nextState.projectId to nextState.badgeLabel)
        persistGsdState(nextState)
        _projectFilesVersion.value += 1
        repository.logActivity("saved", "Archived GSD milestone '$msTitle' for '${state.projectName}'.")
        return nextState
    }

    fun shipActiveGsdMilestone() = viewModelScope.launch {
        val state = _activeGsdState.value ?: return@launch
        archiveGsdMilestoneInternal(state)
        notify("Milestone shipped & saved to encrypted Notes.")
    }

    fun sendGsdPacketToChat(packet: GsdContextPacket) = viewModelScope.launch {
        val state = _activeGsdState.value ?: return@launch
        val proj = projects.value.firstOrNull { it.id == state.projectId } ?: return@launch
        val existingId = threads.value.filter { it.projectId == proj.id }
            .maxByOrNull { it.updatedAt }?.id
        val targetThreadId = existingId ?: repository.createThread(
            title = "${proj.name.take(22)} • GSD ${packet.phase.label}",
            projectId = proj.id
        )
        repository.saveChatTurn(
            threadId = targetThreadId,
            promptRaw = "GSD ${packet.phase.label} Context Packet (~${packet.estimatedTokens} tok)",
            responseRaw = packet.markdownBody,
            sourceRef = "GSD Core (${packet.phase.label} • ${packet.ragHitCount} RAG)"
        )
        closeProjectGsd()
        _activeThreadId.value = targetThreadId
        _navigateRequestRoute.value = "chats"
        _projectFilesVersion.value += 1
        notify("Seeded fresh GSD context packet in project chat.")
    }

    fun runGsdPacketWithLocalModel(packet: GsdContextPacket) = viewModelScope.launch {
        val state = _activeGsdState.value ?: return@launch
        if (!llamaRuntime.isNativeRuntimeAvailable || !llamaRuntime.isModelLoaded.value) {
            notify("Load a .gguf model in Local Models first — or use To Chat for offline RAG.")
            return@launch
        }
        _isRunningGsdModel.value = true
        RavanBackgroundService.startWork(
            context = app,
            title = "RAVAN Local Model Running",
            detail = "Processing GSD ${packet.phase.label} for ${state.projectName} (keeps running with screen off).",
            keepAwake = true
        )
        try {
            val prompt = "Review this ${packet.phase.label} state and give clear next step recommendations grounded strictly in the provided context."
            val result = llamaRuntime.generate(packet.markdownBody, prompt, maxTokens = 384)
            result.onSuccess { answer ->
                val proj = projects.value.firstOrNull { it.id == state.projectId } ?: return@onSuccess
                val threadId = threads.value.filter { it.projectId == proj.id }
                    .maxByOrNull { it.updatedAt }?.id ?: repository.createThread(
                    title = "${proj.name.take(22)} • GSD",
                    projectId = proj.id
                )
                repository.saveChatTurn(
                    threadId = threadId,
                    promptRaw = "GSD ${packet.phase.label} Review (${state.projectName})",
                    responseRaw = answer,
                    sourceRef = "llama.cpp + GSD Core"
                )
                RavanBackgroundService.completeWork(
                    context = app,
                    title = "GSD Review Complete (${state.projectName})",
                    summary = "Local .gguf finished ${packet.phase.label} review and saved it in your project chat."
                )
                closeProjectGsd()
                _activeThreadId.value = threadId
                _navigateRequestRoute.value = "chats"
                notify("Local .gguf review saved to project chat.")
            }.onFailure { err ->
                RavanBackgroundService.stop(app)
                notify(err.localizedMessage ?: "Local .gguf execution failed.")
            }
        } finally {
            _isRunningGsdModel.value = false
        }
    }

    suspend fun exportBackup(passphrase: String): Result<String> = repository.exportEncryptedBackup(passphrase)
    suspend fun importBackup(bundle: String, passphrase: String): Result<Int> = repository.importEncryptedBackup(bundle, passphrase)

    suspend fun createArjunBackup(): Result<String> = withContext(Dispatchers.IO) {
        val sourceDir = ArjunKeyManager.rootDir(app)
        val backupDir = java.io.File(app.filesDir, "arjun_backup")
        ArjunBackupManager.createVerifiedBackup(sourceDir, backupDir).map { dir ->
            val count = dir.listFiles()?.count { it.name == "arjun.key" || it.name.endsWith(".db") } ?: 0
            "Local ARJUN recovery copy saved ($count file(s) with SHA-256 manifest). Tied to this phone only."
        }
    }

    suspend fun restoreArjunBackup(): Result<Int> = withContext(Dispatchers.IO) {
        val backupDir = java.io.File(app.filesDir, "arjun_backup")
        val targetDir = ArjunKeyManager.rootDir(app)
        ArjunBackupManager.restoreVerifiedBackup(backupDir, targetDir)
    }

    fun clearAllData() = viewModelScope.launch {
        llamaRuntime.unload()
        repository.clearAllData()
        repository.preferences.clearPinnedThreads()
        withContext(Dispatchers.IO) {
            llamaRuntime.deleteCachedModelCopy()
            ProjectFolderManager.deleteAllProjectFolders(app)
            ArjunKeyManager.deleteAll(app)
            java.io.File(app.filesDir, ArjunLinkConnector.EXPORTS_DIR_NAME).deleteRecursively()
            java.io.File(app.filesDir, "arjun_backup").deleteRecursively()
        }
        synchronized(arjunHitIdsByMessage) { arjunHitIdsByMessage.clear() }
        _replyVotes.value = emptyMap()
        _activeThreadId.value = null
        _activeGsdState.value = null
        _activeGsdPacket.value = null
        _gsdBadges.value = emptyMap()
        _projectFilesVersion.value += 1
        notify("All local RAVAN data cleared.")
    }

    override fun onCleared() {
        super.onCleared()
        silenceJob?.cancel()
        chatJob?.cancel()
        llamaRuntime.unload()
        speechManager.release()
    }

    companion object {
        const val MAX_PREVIEW_WORDS = 6_000 // 6,000-word preview limit for chats & shared text
        const val MAX_SHARED_TEXT_PREVIEW_BYTES = 256_000 // 256 KB bounded read cap (fits 6,000 UTF-8 words)
        const val MAX_SHARED_FILE_WARNING_BYTES = 50L * 1024L * 1024L // 50 MB reference-only warning notice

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
