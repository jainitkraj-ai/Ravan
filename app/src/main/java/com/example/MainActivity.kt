package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.content.ContextCompat
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.components.BiometricLockScreen
import com.example.ui.components.FloatingAssistantPanelOverlay
import com.example.ui.components.RavanSidebarContent
import com.example.ui.components.ShareToChatDialog
import com.example.ui.navigation.RavanDestination
import com.example.ui.screens.AboutScreen
import com.example.ui.screens.ChatsScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.LiveViewScreen
import com.example.ui.screens.LocalModelsScreen
import com.example.ui.screens.MemoryScreen
import com.example.core.GsdDecision
import com.example.core.GsdMilestone
import com.example.core.GsdTaskItem
import com.example.core.GsdVerifyItem
import com.example.core.GsdWorkflowEngine
import com.example.ui.screens.ProjectGsdScreen
import com.example.ui.screens.ProjectsScreen
import com.example.ui.screens.RavanLiveScreen
import com.example.ui.screens.RealWorldScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.TasksScreen
import com.example.ui.screens.ToolsScreen
import com.example.ui.screens.VaultSearchSheet
import com.example.core.RavanNotifier
import com.example.data.ChatThreadEntity
import com.example.overlay.RavanOverlayService
import com.example.ui.theme.RavanBgDeep
import com.example.ui.theme.RavanTheme
import com.example.ui.viewmodel.RavanViewModel
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val viewModel: RavanViewModel by viewModels { RavanViewModel.Factory }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Strictly block screenshots, screen recording, and Recents thumbnails in release builds.
        // Debug builds skip FLAG_SECURE so emulator/streaming viewers can render the lock screen visibly.
        if (!BuildConfig.DEBUG) {
            window.setFlags(
                WindowManager.LayoutParams.FLAG_SECURE,
                WindowManager.LayoutParams.FLAG_SECURE
            )
        }
        enableEdgeToEdge()
        handleIncomingIntent(intent)
        setContent {
            RavanTheme {
                RavanAppRoot(viewModel = viewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        viewModel.handleLowMemoryPressure(level)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        val openRoute = intent.getStringExtra(RavanNotifier.EXTRA_OPEN_ROUTE)
            ?: intent.getStringExtra(RavanOverlayService.EXTRA_OPEN_ROUTE)
        if (!openRoute.isNullOrBlank()) {
            viewModel.openRouteFromNotification(openRoute)
        }
        val overlayQuery = intent.getStringExtra(RavanOverlayService.EXTRA_OVERLAY_QUERY)
        if (!overlayQuery.isNullOrBlank()) {
            viewModel.handleOverlayQuery(overlayQuery)
            intent.removeExtra(RavanOverlayService.EXTRA_OVERLAY_QUERY)
        }
        if (intent.action != Intent.ACTION_SEND) return
        val mime = intent.type
        val text = intent.getStringExtra(Intent.EXTRA_TEXT)
        val uri: Uri? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(Intent.EXTRA_STREAM)
        }
        viewModel.handleSharedContent(text, uri, mime)
        // Clear consumed share action/extras so rotation does not re-open the picker
        intent.action = null
        intent.removeExtra(Intent.EXTRA_TEXT)
        intent.removeExtra(Intent.EXTRA_STREAM)
    }
}

@Composable
private fun RavanAppRoot(viewModel: RavanViewModel) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val status by viewModel.status.collectAsStateWithLifecycle()
    val threads by viewModel.threads.collectAsStateWithLifecycle()
    val activeThreadId by viewModel.activeThreadId.collectAsStateWithLifecycle()
    val activeMessages by viewModel.activeMessages.collectAsStateWithLifecycle()
    val isChatThinking by viewModel.isChatThinking.collectAsStateWithLifecycle()
    val streamingPromptText by viewModel.streamingPromptText.collectAsStateWithLifecycle()
    val streamingReplyText by viewModel.streamingReplyText.collectAsStateWithLifecycle()
    val queuedMessages by viewModel.queuedMessages.collectAsStateWithLifecycle()
    val chatMode by viewModel.chatMode.collectAsStateWithLifecycle()
    val memoryNotes by viewModel.memoryNotes.collectAsStateWithLifecycle()
    val customAnswers by viewModel.customAnswers.collectAsStateWithLifecycle()
    val projects by viewModel.projects.collectAsStateWithLifecycle()
    val pendingProposals by viewModel.pendingProposals.collectAsStateWithLifecycle()
    val tasks by viewModel.tasks.collectAsStateWithLifecycle()
    val automationMode by viewModel.automationMode.collectAsStateWithLifecycle()
    val automationRun by viewModel.automationRun.collectAsStateWithLifecycle()
    val pendingSharedResult by viewModel.pendingSharedResult.collectAsStateWithLifecycle()
    val workflows by viewModel.workflows.collectAsStateWithLifecycle()
    val activityLogs by viewModel.activityLogs.collectAsStateWithLifecycle()
    val showFloatingPanel by viewModel.showFloatingPanel.collectAsStateWithLifecycle()
    val isSystemOverlayRunning by viewModel.isSystemOverlayRunning.collectAsStateWithLifecycle()
    val projectFilesVersion by viewModel.projectFilesVersion.collectAsStateWithLifecycle()
    val isAppLocked by viewModel.isAppLocked.collectAsStateWithLifecycle()
    val pendingShareRequest by viewModel.pendingShareRequest.collectAsStateWithLifecycle()
    val navigateRequestRoute by viewModel.navigateRequestRoute.collectAsStateWithLifecycle()
    val toastMessage by viewModel.toastMessage.collectAsStateWithLifecycle()
    val pendingWakeTestPhrase by viewModel.pendingWakeTestPhrase.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val searchFilter by viewModel.searchFilter.collectAsStateWithLifecycle()
    val searchResults by viewModel.searchResults.collectAsStateWithLifecycle()
    val liveScreen by viewModel.liveScreen.collectAsStateWithLifecycle()
    val cameraCoach by viewModel.cameraCoach.collectAsStateWithLifecycle()
    val liveVoice by viewModel.liveVoice.collectAsStateWithLifecycle()
    val codeHelper by viewModel.codeHelper.collectAsStateWithLifecycle()
    val telemetry by viewModel.telemetry.collectAsStateWithLifecycle()
    val isImportingGguf by viewModel.isImportingGguf.collectAsStateWithLifecycle()
    val isGgufModelLoaded by viewModel.isGgufModelLoaded.collectAsStateWithLifecycle()
    val isLoadingGgufModel by viewModel.isLoadingGgufModel.collectAsStateWithLifecycle()
    val activeGsdState by viewModel.activeGsdState.collectAsStateWithLifecycle()
    val activeGsdPacket by viewModel.activeGsdPacket.collectAsStateWithLifecycle()
    val gsdAutoRunState by viewModel.gsdAutoRunState.collectAsStateWithLifecycle()
    val isRunningGsdModel by viewModel.isRunningGsdModel.collectAsStateWithLifecycle()
    val backgroundWork by viewModel.backgroundWork.collectAsStateWithLifecycle()
    val isSpeaking by viewModel.isSpeaking.collectAsStateWithLifecycle()
    val isListening by viewModel.isListening.collectAsStateWithLifecycle()
    val partialTranscript by viewModel.partialTranscript.collectAsStateWithLifecycle()
    val rmsLevel by viewModel.rmsLevel.collectAsStateWithLifecycle()
    val replyVotes by viewModel.replyVotes.collectAsStateWithLifecycle()
    val continuingMessageId by viewModel.continuingMessageId.collectAsStateWithLifecycle()

    val context = androidx.compose.ui.platform.LocalContext.current
    var currentDestination by rememberSaveable { mutableStateOf(RavanDestination.HOME) }
    var memoryInitialTab by rememberSaveable { mutableStateOf("Notes") }
    var showSearchSheet by remember { mutableStateOf(false) }
    var liveMicTrigger by remember { mutableStateOf(0) }
    var pendingExportThread by remember { mutableStateOf<ChatThreadEntity?>(null) }

    val exportChatLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        val thread = pendingExportThread
        pendingExportThread = null
        if (uri != null && thread != null) {
            viewModel.exportThreadToUri(thread.id, uri)
        }
    }

    val downloadThread: (ChatThreadEntity) -> Unit = { thread ->
        val safeName = thread.title
            .replace(Regex("[^a-zA-Z0-9._ -]+"), "_")
            .trim()
            .take(40)
            .ifBlank { "ravan_chat" }
        pendingExportThread = thread
        viewModel.suppressAutoLockOnce()
        exportChatLauncher.launch("$safeName.txt")
    }

    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val lifecycleOwner = LocalLifecycleOwner.current

    fun launchOrGuideOverlay() {
        if (!Settings.canDrawOverlays(context)) {
            viewModel.suppressAutoLockOnce()
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:${context.packageName}")
            )
            runCatching { context.startActivity(intent) }
            viewModel.notify("Allow 'Display over other apps' for RAVAN, then tap Float Over Apps again.")
            return
        }
        viewModel.startSystemOverlay(startExpanded = true)
    }

    val overlayMicPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            launchOrGuideOverlay()
        } else {
            viewModel.notify("Microphone permission is required for hands-free \"${settings.wakePhrase}\" overlay listening.")
        }
    }

    val toggleSystemOverlay: () -> Unit = {
        if (isSystemOverlayRunning) {
            viewModel.stopSystemOverlay()
        } else {
            val hasMic = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            if (!hasMic) {
                viewModel.suppressAutoLockOnce()
                overlayMicPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
            } else {
                launchOrGuideOverlay()
            }
        }
    }

    // Auto-lock on background & sync any overlay resize back into DataStore
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                viewModel.onAppBackgrounded()
            } else if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.syncOverlaySizeToPreferences()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(navigateRequestRoute) {
        val route = navigateRequestRoute
        if (route != null) {
            RavanDestination.entries.find { it.route == route }?.let {
                currentDestination = it
            }
            viewModel.consumeNavigationRequest()
        }
    }

    LaunchedEffect(toastMessage) {
        val msg = toastMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearToast()
        }
    }

    if (isAppLocked) {
        BiometricLockScreen(
            onUnlocked = { viewModel.unlockApp() }
        )
        return
    }

    BackHandler(enabled = currentDestination != RavanDestination.HOME) {
        currentDestination = RavanDestination.HOME
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize().background(RavanBgDeep)) {
        val isExpanded = maxWidth >= 840.dp

        val navigateTo: (RavanDestination) -> Unit = { dest ->
            if (dest == RavanDestination.LIVE) {
                currentDestination = RavanDestination.CHATS
                liveMicTrigger++
            } else {
                if (dest == RavanDestination.MEMORY && currentDestination != RavanDestination.CHATS) {
                    memoryInitialTab = "Notes"
                }
                currentDestination = dest
            }
            scope.launch { drawerState.close() }
        }

        val screenContent: @Composable (showMenuButton: Boolean) -> Unit = { showMenu ->
            when (currentDestination) {
                RavanDestination.HOME -> HomeScreen(
                    settings = settings,
                    status = status,
                    tasks = tasks,
                    pendingProposalsCount = pendingProposals.size,
                    threadCount = threads.size,
                    memoryCount = memoryNotes.size,
                    projectCount = projects.size,
                    queuedCount = queuedMessages.size,
                    isListening = isListening,
                    isSpeaking = isSpeaking,
                    rmsLevel = rmsLevel,
                    partialTranscript = partialTranscript,
                    showMenuButton = showMenu,
                    onMenuClick = { scope.launch { drawerState.open() } },
                    onSearchClick = { showSearchSheet = true },
                    onNavigate = navigateTo,
                    onSendPrompt = { text, attName, attUri ->
                        viewModel.sendChatMessage(text, attName, attUri)
                    },
                    onDictate = { onResult, onError -> viewModel.dictateOnce(onResult, onError) },
                    onStopAll = { viewModel.stopAll() },
                    onOpenFloatingPanel = { viewModel.toggleFloatingPanel(true) },
                    onBeforeSystemPicker = { viewModel.suppressAutoLockOnce() }
                )

                RavanDestination.CHATS -> ChatsScreen(
                    settings = settings,
                    status = status,
                    threads = threads,
                    activeThreadId = activeThreadId,
                    messages = activeMessages,
                    queuedMessages = queuedMessages,
                    chatMode = chatMode,
                    vaultNotes = memoryNotes,
                    repository = viewModel.repository,
                    isThinking = isChatThinking,
                    streamingPromptText = streamingPromptText,
                    streamingReplyText = streamingReplyText,
                    isSpeaking = isSpeaking,
                    isListening = isListening,
                    rmsLevel = rmsLevel,
                    partialTranscript = partialTranscript,
                    liveMicTrigger = liveMicTrigger,
                    onConsumeLiveMicTrigger = { liveMicTrigger = 0 },
                    pendingWakeTestPhrase = pendingWakeTestPhrase,
                    showMenuButton = showMenu,
                    onMenuClick = { scope.launch { drawerState.open() } },
                    onSearchClick = { showSearchSheet = true },
                    onSelectThread = { viewModel.selectThread(it) },
                    onDeleteThread = { viewModel.deleteThread(it) },
                    onSetChatMode = { viewModel.setChatMode(it) },
                    onSendMessage = { text, attName, attUri ->
                        viewModel.sendChatMessage(text, attName, attUri)
                    },
                    onRemoveQueuedMessage = { viewModel.removeQueuedMessage(it) },
                    onMoveQueuedToTop = { viewModel.moveQueuedToTop(it) },
                    onClearQueue = { viewModel.clearMessageQueue() },
                    onDictate = { onResult, onError -> viewModel.dictateOnce(onResult, onError) },
                    onDeletePromptOnly = { viewModel.deletePromptOnly(it) },
                    onDeleteResponseOnly = { viewModel.deleteResponseOnly(it) },
                    onDeleteAttachmentOnly = { viewModel.deleteAttachmentOnly(it) },
                    onDeleteBoth = { viewModel.deleteMessageBoth(it) },
                    onSaveToNotes = { title, content, msgId ->
                        viewModel.saveNote(title, content, "excerpt", msgId)
                    },
                    onSaveCustomAnswer = { q, body, count ->
                        viewModel.saveCustomAnswer(q, body, count)
                    },
                    onSpeak = { viewModel.speakText(it) },
                    replyVotes = replyVotes,
                    continuingMessageId = continuingMessageId,
                    onVoteMessage = { msg, vote -> viewModel.voteMessage(msg, vote) },
                    onContinueMessage = { msg -> viewModel.continueMessage(msg) },
                    onRetryMessage = { msg -> viewModel.retryMessage(msg) },
                    onAddToProjectSources = { msg -> viewModel.addMessageToProjectSources(msg) },
                    onStopAll = { viewModel.stopAll() },
                    onOpenLive = { navigateTo(RavanDestination.LIVE) },
                    onOpenCamera = { navigateTo(RavanDestination.REAL_WORLD) },
                    onOpenTools = { navigateTo(RavanDestination.TOOLS) },
                    onOpenMemoryPlans = {
                        memoryInitialTab = "Plans"
                        currentDestination = RavanDestination.MEMORY
                    },
                    onSummarizeThread = { id, save -> viewModel.summarizeSelectedChat(id, save) },
                    onBranchChat = { parentId, name -> viewModel.branchChat(parentId, name) },
                    onRunRagLookup = { query, tid -> viewModel.runRagLookup(query, tid) },
                    onBeforeSystemPicker = { viewModel.suppressAutoLockOnce() },
                    onConfirmWakePhrase = { viewModel.confirmWakePhraseTest() },
                    onCancelWakePhrase = { viewModel.cancelWakePhraseTest() }
                )

                RavanDestination.LIVE -> RavanLiveScreen(
                    settings = settings,
                    status = status,
                    voiceState = liveVoice,
                    isListening = isListening,
                    isSpeaking = isSpeaking,
                    rmsLevel = rmsLevel,
                    partialTranscript = partialTranscript,
                    showMenuButton = showMenu,
                    onMenuClick = { scope.launch { drawerState.open() } },
                    onSearchClick = { showSearchSheet = true },
                    onStartListening = { viewModel.startLiveListening() },
                    onSubmitVoiceText = { viewModel.submitLiveVoiceText(it) },
                    onStopAll = { viewModel.stopAll() },
                    onSpeak = { viewModel.speakText(it) },
                    onOpenFloatingPanel = { viewModel.toggleFloatingPanel(true) }
                )

                RavanDestination.LIVE_VIEW -> LiveViewScreen(
                    status = status,
                    session = liveScreen,
                    workflows = workflows,
                    showMenuButton = showMenu,
                    onMenuClick = { scope.launch { drawerState.open() } },
                    onSearchClick = { showSearchSheet = true },
                    onSelectSource = { label, uri, mime ->
                        viewModel.suppressAutoLockOnce()
                        viewModel.setLiveScreenSource(label, uri, mime)
                    },
                    onSetExtractedText = { viewModel.setLiveScreenText(it) },
                    onSetModes = { watch, form -> viewModel.setLiveScreenModes(watch, form) },
                    onAskScreen = { viewModel.askLiveScreen(it) },
                    onAddStep = { viewModel.addRecordedStep(it) },
                    onSaveWorkflow = { viewModel.saveRecordedWorkflow(it) },
                    onDeleteWorkflow = { viewModel.deleteWorkflow(it) },
                    threads = threads,
                    projects = projects,
                    activeThreadId = activeThreadId,
                    pinnedThreadIds = settings.pinnedThreadIds,
                    onSelectTargetChat = { targetThreadId, projectId ->
                        viewModel.selectTargetChatForLiveScreen(targetThreadId, projectId)
                    },
                    onOpenSelectedChat = { navigateTo(RavanDestination.CHATS) },
                    onBeforeSystemPicker = { viewModel.suppressAutoLockOnce() }
                )

                RavanDestination.REAL_WORLD -> RealWorldScreen(
                    status = status,
                    session = cameraCoach,
                    showMenuButton = showMenu,
                    onMenuClick = { scope.launch { drawerState.open() } },
                    onSearchClick = { showSearchSheet = true },
                    onSetMode = { viewModel.setCameraMode(it) },
                    onInspect = { viewModel.inspectCamera(it) }
                )

                RavanDestination.PROJECTS -> {
                    val gsdState = activeGsdState
                    val gsdPacket = activeGsdPacket
                    if (gsdState != null && gsdPacket != null) {
                        ProjectGsdScreen(
                            state = gsdState,
                            packet = gsdPacket,
                            autoRunState = gsdAutoRunState,
                            nativeModelReady = viewModel.localModelRuntime.isNativeRuntimeAvailable && isGgufModelLoaded,
                            isRunningLocalModel = isRunningGsdModel,
                            onBack = { viewModel.closeProjectGsd() },
                            onSelectPhase = { phase -> viewModel.updateGsdState { it.copy(activePhase = phase) } },
                            onChangeTokenBudget = { cap -> viewModel.updateGsdState { it.copy(tokenBudget = cap) } },
                            onSetAutoMode = { viewModel.setGsdAutoMode(it) },
                            onSetAutoShip = { viewModel.setGsdAutoShip(it) },
                            onRunAutoGsd = { viewModel.runAutoGsd() },
                            onStopAutoGsd = { viewModel.stopAutoGsd() },
                            onUpdateDiscussFields = { obj, cons, qs ->
                                viewModel.updateGsdState(autoAdvance = true) { it.copy(objective = obj.trim(), constraints = cons.trim(), openQuestions = qs.trim()) }
                                viewModel.notify("GSD scope saved.")
                            },
                            onAddDecision = { title, rationale ->
                                viewModel.updateGsdState { it.copy(decisions = it.decisions + GsdDecision(title = title, rationale = rationale)) }
                                viewModel.notify("Decision recorded in DECISIONS.md.")
                            },
                            onDeleteDecision = { id ->
                                viewModel.updateGsdState { st -> st.copy(decisions = st.decisions.filterNot { it.id == id }) }
                            },
                            onGenerateStarterPlan = {
                                viewModel.updateGsdState { GsdWorkflowEngine.generateStarterPlan(it) }
                                viewModel.notify("Generated offline starter plan.")
                            },
                            onAddMilestone = { title, summary ->
                                val ms = GsdMilestone(title = title, summary = summary)
                                viewModel.updateGsdState { it.copy(milestones = it.milestones + ms, activeMilestoneId = ms.id) }
                                viewModel.notify("Added milestone '$title'.")
                            },
                            onSelectMilestone = { id -> viewModel.updateGsdState { it.copy(activeMilestoneId = id) } },
                            onAddTask = { msId, title ->
                                viewModel.updateGsdState { st ->
                                    st.copy(milestones = st.milestones.map { ms ->
                                        if (ms.id == msId) ms.copy(tasks = ms.tasks + GsdTaskItem(title = title)) else ms
                                    })
                                }
                            },
                            onToggleTask = { msId, taskId ->
                                viewModel.updateGsdState(autoAdvance = true) { st ->
                                    st.copy(milestones = st.milestones.map { ms ->
                                        if (ms.id == msId) ms.copy(tasks = ms.tasks.map { t ->
                                            if (t.id == taskId) t.copy(isDone = !t.isDone) else t
                                        }) else ms
                                    })
                                }
                            },
                            onDeleteTask = { msId, taskId ->
                                viewModel.updateGsdState { st ->
                                    st.copy(milestones = st.milestones.map { ms ->
                                        if (ms.id == msId) ms.copy(tasks = ms.tasks.filterNot { it.id == taskId }) else ms
                                    })
                                }
                            },
                            onUpdateBlocker = { msId, taskId, blocker ->
                                viewModel.updateGsdState { st ->
                                    st.copy(milestones = st.milestones.map { ms ->
                                        if (ms.id == msId) ms.copy(tasks = ms.tasks.map { t ->
                                            if (t.id == taskId) t.copy(blocker = blocker) else t
                                        }) else ms
                                    })
                                }
                            },
                            onGenerateVerifyChecks = {
                                viewModel.updateGsdState { GsdWorkflowEngine.generateVerifyChecklistFromMilestone(it) }
                                viewModel.notify("Updated verification checklist from active plan.")
                            },
                            onAddVerifyItem = { criterion ->
                                viewModel.updateGsdState { it.copy(verifyItems = it.verifyItems + GsdVerifyItem(criterion = criterion)) }
                            },
                            onUpdateVerifyStatus = { id, statusVal, ev ->
                                viewModel.updateGsdState(autoAdvance = true) { st ->
                                    st.copy(verifyItems = st.verifyItems.map { v ->
                                        if (v.id == id) v.copy(status = statusVal, evidence = ev) else v
                                    })
                                }
                            },
                            onDeleteVerifyItem = { id ->
                                viewModel.updateGsdState { st -> st.copy(verifyItems = st.verifyItems.filterNot { it.id == id }) }
                            },
                            onShipMilestone = { viewModel.shipActiveGsdMilestone() },
                            onRefreshRagPacket = { viewModel.refreshGsdRagPacket(silent = false) },
                            onSendPacketToChat = { viewModel.sendGsdPacketToChat(it) },
                            onRunPacketWithLocalModel = { viewModel.runGsdPacketWithLocalModel(it) },
                            onNotify = { viewModel.notify(it) }
                        )
                    } else {
                        ProjectsScreen(
                            status = status,
                            projects = projects,
                            threads = threads,
                            proposals = pendingProposals,
                            filesVersion = projectFilesVersion,
                            showMenuButton = showMenu,
                            onMenuClick = { scope.launch { drawerState.open() } },
                            onSearchClick = { showSearchSheet = true },
                            onCreateProject = { n, g, d, next -> viewModel.createProject(n, g, d, next) },
                            onUpdateProject = { viewModel.updateProject(it) },
                            onRebuildProject = { viewModel.rebuildProjectNotes(it) },
                            onDeleteProject = { viewModel.deleteProject(it) },
                            onOpenProjectChat = { proj, existingId -> viewModel.openOrCreateProjectChat(proj, existingId) },
                            onStartProjectChatWithPrompt = { proj, prompt, think ->
                                viewModel.startProjectChatWithPrompt(proj, prompt, think)
                            },
                            onDictate = { onResult ->
                                viewModel.dictateOnce(
                                    onResult = onResult,
                                    onError = { msg -> viewModel.notify(msg) }
                                )
                            },
                            onOpenProjectGsd = { proj -> viewModel.openProjectGsd(proj) },
                            gsdBadgeForProject = { proj -> viewModel.getGsdBadgeForProject(proj) },
                            gsdAutoRunState = gsdAutoRunState,
                            onRunAutoGsd = { proj -> viewModel.runAutoGsd(proj) },
                            onStopAutoGsd = { viewModel.stopAutoGsd() },
                            onListProjectFiles = { viewModel.listProjectFiles(it) },
                            onListProjectFilesWithStatus = { viewModel.listProjectFilesWithStatus(it) },
                            onReadProjectFile = { proj, rel -> viewModel.readProjectFile(proj, rel) },
                            onSaveProjectNote = { proj, title, body -> viewModel.saveNoteToProjectFolder(proj, title, body) },
                            onImportProjectFile = { proj, uri, name -> viewModel.linkFileToProjectFolder(proj, uri, name) },
                            onDownloadProject = { proj, destUri -> viewModel.exportProjectZip(proj, destUri) },
                            onDeleteProjectFile = { proj, rel -> viewModel.deleteFileFromProjectFolder(proj, rel) },
                            onApproveProposal = { viewModel.approveProposal(it) },
                            onRejectProposal = { viewModel.rejectProposal(it) },
                            onBeforeSystemPicker = { viewModel.suppressAutoLockOnce() }
                        )
                    }
                }

                RavanDestination.MEMORY -> MemoryScreen(
                    status = status,
                    settings = settings,
                    repository = viewModel.repository,
                    notes = memoryNotes,
                    customAnswers = customAnswers,
                    showMenuButton = showMenu,
                    onMenuClick = { scope.launch { drawerState.open() } },
                    onSearchClick = { showSearchSheet = true },
                    onSaveNote = { t, c, cat -> viewModel.saveNote(t, c, cat) },
                    onUpdateNote = { n, t, c -> viewModel.updateNote(n, t, c) },
                    onDeleteNote = { viewModel.deleteNote(it) },
                    onUpdateCustomAnswer = { ca, q, b -> viewModel.updateCustomAnswer(ca, q, b) },
                    onDeleteCustomAnswer = { viewModel.deleteCustomAnswer(it) },
                    onSetLearnFromVisibleChats = { viewModel.setLearnFromVisibleChats(it) },
                    initialTab = memoryInitialTab
                )

                RavanDestination.TASKS -> TasksScreen(
                    status = status,
                    tasks = tasks,
                    activityLogs = activityLogs,
                    memoryNotes = memoryNotes,
                    repository = viewModel.repository,
                    automationMode = automationMode,
                    automationRun = automationRun,
                    pendingSharedResult = pendingSharedResult,
                    showMenuButton = showMenu,
                    onMenuClick = { scope.launch { drawerState.open() } },
                    onSearchClick = { showSearchSheet = true },
                    onSetAutomationMode = { viewModel.setAutomationMode(it) },
                    onRunBlueprint = { title, bp, src -> viewModel.runAutomationBlueprint(title, bp, src) },
                    onResolveStep = { idx, st, note -> viewModel.resolveAutomationStep(idx, st, note) },
                    onApplyExternalResult = { idx, reply -> viewModel.applyExternalResultToStep(idx, reply) },
                    onApplyFullOutput = { reply -> viewModel.applyFullFinalOutput(reply) },
                    onRecordHandoff = { target, step -> viewModel.recordHandoffEvent(target, step) },
                    onRecordFullHandoff = { target -> viewModel.recordFullHandoffEvent(target) },
                    onDismissSharedResult = { viewModel.clearPendingSharedResult() },
                    onBeforeSystemPicker = { viewModel.suppressAutoLockOnce() },
                    onAddTask = { t, b, req -> viewModel.addTask(t, b, req) },
                    onToggleTask = { viewModel.toggleTaskEnabled(it) },
                    onAdvanceStage = { viewModel.advanceTaskStage(it) },
                    onDeleteTask = { viewModel.deleteTask(it) },
                    onClearHistory = { viewModel.clearActivityLogs() }
                )

                RavanDestination.TOOLS -> ToolsScreen(
                    settings = settings,
                    status = status,
                    codeState = codeHelper,
                    showMenuButton = showMenu,
                    onMenuClick = { scope.launch { drawerState.open() } },
                    onSearchClick = { showSearchSheet = true },
                    onAnalyzeCode = { c, e -> viewModel.analyzeCode(c, e) },
                    onSetWakePhrase = { viewModel.setWakePhrase(it) },
                    onTestWakePhraseMic = { onResult, onError -> viewModel.dictateOnce(onResult, onError) },
                    onSetWakeListening = { viewModel.setWakeListening(it) },
                    onSetTheftMode = { on, p -> viewModel.setTheftMode(on, p) },
                    onExportBackup = { viewModel.exportBackup(it) },
                    onImportBackup = { bundle, pass -> viewModel.importBackup(bundle, pass) },
                    onCreateArjunBackup = { viewModel.createArjunBackup() },
                    onRestoreArjunBackup = { viewModel.restoreArjunBackup() },
                    projects = projects,
                    notes = memoryNotes,
                    tasks = tasks,
                    onSaveDiagramNote = { title, body -> viewModel.saveNote(title, body, "diagram") },
                    onBeforeSystemPicker = { viewModel.suppressAutoLockOnce() }
                )

                RavanDestination.LOCAL_MODELS -> LocalModelsScreen(
                    status = status,
                    settings = settings,
                    telemetry = telemetry,
                    isImportingGguf = isImportingGguf,
                    nativeRuntimeAvailable = viewModel.localModelRuntime.isNativeRuntimeAvailable,
                    isModelLoaded = isGgufModelLoaded,
                    isLoadingModel = isLoadingGgufModel,
                    runtimeName = viewModel.localModelRuntime.runtimeName,
                    showMenuButton = showMenu,
                    onMenuClick = { scope.launch { drawerState.open() } },
                    onSearchClick = { showSearchSheet = true },
                    onRefreshTelemetry = { viewModel.refreshTelemetry() },
                    onImportGgufModel = { viewModel.importGgufModel(it) },
                    onRemoveGgufModel = { viewModel.removeGgufModel() },
                    onLoadModel = { viewModel.loadLinkedGgufModel() },
                    onUnloadModel = { viewModel.unloadGgufModel() },
                    onBeforeSystemPicker = { viewModel.suppressAutoLockOnce() }
                )

                RavanDestination.SETTINGS -> SettingsScreen(
                    status = status,
                    settings = settings,
                    showMenuButton = showMenu,
                    onMenuClick = { scope.launch { drawerState.open() } },
                    onSearchClick = { showSearchSheet = true },
                    onUpdateProfile = { n, s -> viewModel.updateProfile(n, s) },
                    onSetSafeMode = { viewModel.setSafeMode(it) },
                    onSetOnlineMode = { viewModel.setOnlineMode(it) },
                    onSetSaveOwnChats = { viewModel.setSaveOwnChats(it) },
                    onSetLearnFromVisibleChats = { viewModel.setLearnFromVisibleChats(it) },
                    onSetArjunAutoSaveSummaries = { viewModel.setArjunAutoSaveSummaries(it) },
                    onSetLowRamMode = { viewModel.setLowRamMode(it) },
                    onSetWakeListening = { viewModel.setWakeListening(it) },
                    onSetWakePhrase = { viewModel.setWakePhrase(it) },
                    onTestWakePhraseMic = { onResult, onError -> viewModel.dictateOnce(onResult, onError) },
                    onSetTheftMode = { on, p -> viewModel.setTheftMode(on, p) },
                    onSetLockScreenCalls = { viewModel.setLockScreenCalls(it) },
                    onSetFingerprintLock = { viewModel.setFingerprintLock(it) },
                    onSetLanguage = { viewModel.setLanguage(it) },
                    onSetVoiceAutoSpeak = { viewModel.setVoiceAutoSpeak(it) },
                    isSystemOverlayRunning = isSystemOverlayRunning,
                    onToggleSystemOverlay = toggleSystemOverlay,
                    isBackgroundWorkRunning = backgroundWork.isRunning,
                    backgroundWorkDetail = backgroundWork.detail,
                    onToggleBackgroundWork = { viewModel.toggleBackgroundWork() }
                )

                RavanDestination.ABOUT -> AboutScreen(
                    status = status,
                    showMenuButton = showMenu,
                    onMenuClick = { scope.launch { drawerState.open() } },
                    onSearchClick = { showSearchSheet = true },
                    onClearAllData = { viewModel.clearAllData() }
                )
            }
        }

        Scaffold(
            containerColor = RavanBgDeep,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            snackbarHost = { SnackbarHost(snackbarHostState) }
        ) { innerPadding ->
            if (isExpanded) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    RavanSidebarContent(
                        currentDestination = currentDestination,
                        settings = settings,
                        pendingProposalCount = pendingProposals.size,
                        threads = threads,
                        projects = projects,
                        activeThreadId = activeThreadId,
                        onNewChat = {
                            viewModel.selectThread(null)
                            navigateTo(RavanDestination.CHATS)
                        },
                        onNewChatInProject = { project ->
                            viewModel.openOrCreateProjectChat(project, null)
                        },
                        onSelectThread = { id ->
                            viewModel.selectThread(id)
                            navigateTo(RavanDestination.CHATS)
                        },
                        onRenameThread = { id, newTitle ->
                            viewModel.renameThread(id, newTitle)
                        },
                        onTogglePinThread = { id ->
                            viewModel.togglePinThread(id)
                        },
                        onDownloadThread = downloadThread,
                        onDeleteThread = { viewModel.deleteThread(it) },
                        onNavigate = navigateTo,
                        onProfileClick = { navigateTo(RavanDestination.SETTINGS) },
                        onLockClick = { viewModel.lockApp() },
                        onSearchClick = { showSearchSheet = true }
                    )
                    Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                        screenContent(false)
                    }
                }
            } else {
                ModalNavigationDrawer(
                    drawerState = drawerState,
                    modifier = Modifier.padding(innerPadding),
                    scrimColor = Color.Black.copy(alpha = 0.65f),
                    drawerContent = {
                        ModalDrawerSheet(drawerContainerColor = Color.Transparent) {
                            RavanSidebarContent(
                                currentDestination = currentDestination,
                                settings = settings,
                                pendingProposalCount = pendingProposals.size,
                                threads = threads,
                                projects = projects,
                                activeThreadId = activeThreadId,
                                onNewChat = {
                                    viewModel.selectThread(null)
                                    navigateTo(RavanDestination.CHATS)
                                },
                                onNewChatInProject = { project ->
                                    scope.launch { drawerState.close() }
                                    viewModel.openOrCreateProjectChat(project, null)
                                },
                                onSelectThread = { id ->
                                    viewModel.selectThread(id)
                                    navigateTo(RavanDestination.CHATS)
                                },
                                onRenameThread = { id, newTitle ->
                                    viewModel.renameThread(id, newTitle)
                                },
                                onTogglePinThread = { id ->
                                    viewModel.togglePinThread(id)
                                },
                                onDownloadThread = downloadThread,
                                onDeleteThread = { viewModel.deleteThread(it) },
                                onNavigate = navigateTo,
                                onProfileClick = { navigateTo(RavanDestination.SETTINGS) },
                                onSearchClick = {
                                    scope.launch { drawerState.close() }
                                    showSearchSheet = true
                                },
                                onLockClick = {
                                    scope.launch { drawerState.close() }
                                    viewModel.lockApp()
                                }
                            )
                        }
                    }
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        screenContent(true)
                    }
                }
            }
        }

        if (showFloatingPanel) {
            Box(modifier = Modifier.fillMaxSize()) {
                FloatingAssistantPanelOverlay(
                    status = status,
                    wakePhrase = settings.wakePhrase,
                    panelWidthFraction = settings.panelWidthFraction,
                    panelHeightDp = settings.panelHeightDp,
                    isSystemOverlayRunning = isSystemOverlayRunning,
                    onResizePanel = { wf, hd -> viewModel.setPanelSize(wf, hd) },
                    onToggleSystemOverlay = toggleSystemOverlay,
                    onDismiss = { viewModel.toggleFloatingPanel(false) },
                    onSendText = { text ->
                        viewModel.sendChatMessage(text)
                        currentDestination = RavanDestination.CHATS
                    },
                    onMicClick = {
                        viewModel.toggleFloatingPanel(false)
                        currentDestination = RavanDestination.LIVE
                        viewModel.startLiveListening()
                    },
                    onShareScreenClick = {
                        viewModel.toggleFloatingPanel(false)
                        currentDestination = RavanDestination.LIVE_VIEW
                    },
                    onStopClick = { viewModel.stopAll() },
                    onOpenFullAppClick = { viewModel.toggleFloatingPanel(false) }
                )
            }
        }

        if (showSearchSheet) {
            VaultSearchSheet(
                query = searchQuery,
                activeFilter = searchFilter,
                results = searchResults,
                onQueryChange = { viewModel.updateSearchQuery(it) },
                onFilterChange = { viewModel.updateSearchFilter(it) },
                onSelectHit = { hit ->
                    showSearchSheet = false
                    when {
                        hit.targetThreadId != null -> {
                            viewModel.selectThread(hit.targetThreadId)
                            currentDestination = RavanDestination.CHATS
                        }
                        hit.type == "Project" -> currentDestination = RavanDestination.PROJECTS
                        hit.type == "Task" -> currentDestination = RavanDestination.TASKS
                        hit.type == "Workflow" -> currentDestination = RavanDestination.LIVE_VIEW
                        else -> currentDestination = RavanDestination.MEMORY
                    }
                },
                onDismiss = { showSearchSheet = false }
            )
        }

        val shareRequest = pendingShareRequest
        if (shareRequest != null) {
            ShareToChatDialog(
                pendingShare = shareRequest,
                threads = threads,
                projects = projects,
                activeThreadId = activeThreadId,
                pinnedThreadIds = settings.pinnedThreadIds,
                hasWaitingTaskHandoff = shareRequest.hasWaitingTaskHandoff,
                onSelectDestination = { targetThreadId, projectId, promptNote ->
                    viewModel.routePendingShareToChat(
                        targetThreadId = targetThreadId,
                        projectId = projectId,
                        optionalPrompt = promptNote,
                        openInLiveView = false
                    )
                },
                onOpenInLiveView = { promptNote ->
                    viewModel.routePendingShareToChat(
                        targetThreadId = activeThreadId,
                        projectId = null,
                        optionalPrompt = promptNote,
                        openInLiveView = true
                    )
                },
                onSendToActiveTask = {
                    viewModel.sendPendingShareToActiveTask()
                },
                onDismiss = { viewModel.dismissPendingShare() }
            )
        }
    }
}
