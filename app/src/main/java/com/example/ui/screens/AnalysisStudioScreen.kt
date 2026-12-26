package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.AdvancedAnalysisEngine
import com.example.core.DataAnalysisResult
import com.example.core.DeviceResourceSnapshot
import com.example.core.DiffAnalysisResult
import com.example.core.DiffLineKind
import com.example.core.JsonValidationResult
import com.example.core.KnowledgeNode
import com.example.core.LogTriageResult
import com.example.core.RavanStatus
import com.example.core.TextAnalysisResult
import com.example.data.CustomAnswerEntity
import com.example.data.MemoryNoteEntity
import com.example.data.ProjectEntity
import com.example.data.RavanRepository
import com.example.data.TaskResponsibilityEntity
import com.example.ui.components.RavanTopBar
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.RavanAmber
import com.example.ui.theme.RavanAmberBg
import com.example.ui.theme.RavanBgDeep
import com.example.ui.theme.RavanBgNavy
import com.example.ui.theme.RavanBlue
import com.example.ui.theme.RavanBlueSoft
import com.example.ui.theme.RavanBorderGlow
import com.example.ui.theme.RavanBorderSubtle
import com.example.ui.theme.RavanCyan
import com.example.ui.theme.RavanGreen
import com.example.ui.theme.RavanGreenBg
import com.example.ui.theme.RavanRed
import com.example.ui.theme.RavanSurface
import com.example.ui.theme.RavanSurfaceElevated
import com.example.ui.theme.RavanTextMuted
import com.example.ui.theme.RavanTextPrimary
import com.example.ui.theme.RavanTextSecondary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val studioTabs = listOf("01 Text", "02 Data", "03 JSON/Logs", "04 Diff", "05 Graph")

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AnalysisStudioScreen(
    status: RavanStatus,
    telemetry: DeviceResourceSnapshot,
    repository: RavanRepository,
    notes: List<MemoryNoteEntity>,
    projects: List<ProjectEntity>,
    tasks: List<TaskResponsibilityEntity>,
    customAnswers: List<CustomAnswerEntity>,
    showMenuButton: Boolean,
    onMenuClick: () -> Unit,
    onSearchClick: () -> Unit,
    onSaveToMemory: (title: String, content: String, category: String) -> Unit,
    onNotify: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var activeTab by remember { mutableIntStateOf(0) }
    val consoleLogs = remember { mutableStateListOf<String>() }
    val timeFmt = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }

    fun logRun(line: String) {
        consoleLogs.add(0, "[${timeFmt.format(Date())}] $line")
        if (consoleLogs.size > 12) consoleLogs.removeAt(consoleLogs.lastIndex)
    }

    // Tab 0: Text Lab
    var textInput by remember { mutableStateOf("") }
    var summarySentences by remember { mutableFloatStateOf(3f) }
    var textResult by remember { mutableStateOf<TextAnalysisResult?>(null) }

    // Tab 1: Data Lab
    var dataInput by remember { mutableStateOf("") }
    var dataResult by remember { mutableStateOf<DataAnalysisResult?>(null) }

    // Tab 2: JSON / Logs Lab
    var devMode by remember { mutableStateOf("JSON") }
    var devInput by remember { mutableStateOf("") }
    var jsonResult by remember { mutableStateOf<JsonValidationResult?>(null) }
    var logResult by remember { mutableStateOf<LogTriageResult?>(null) }

    // Tab 3: Diff Lab
    var diffA by remember { mutableStateOf("") }
    var diffB by remember { mutableStateOf("") }
    var diffResult by remember { mutableStateOf<DiffAnalysisResult?>(null) }

    // Tab 4: Live Knowledge Graph from encrypted Room vault
    val graphResult = remember(notes, projects, tasks, customAnswers) {
        val nodes = mutableListOf<KnowledgeNode>()
        notes.forEach { n ->
            val body = repository.decryptNoteContent(n)
            nodes += KnowledgeNode(
                id = "n_${n.id}",
                label = n.title,
                type = if (n.category == "correction") "Correction" else "Note",
                keywords = AdvancedAnalysisEngine.extractImportantKeywords("${n.title} $body")
            )
        }
        projects.forEach { p ->
            nodes += KnowledgeNode(
                id = "p_${p.id}",
                label = p.name,
                type = "Project",
                keywords = AdvancedAnalysisEngine.extractImportantKeywords("${p.name} ${p.goal} ${p.decisions} ${p.nextSteps}")
            )
        }
        tasks.forEach { t ->
            nodes += KnowledgeNode(
                id = "t_${t.id}",
                label = t.title,
                type = "Task",
                keywords = AdvancedAnalysisEngine.extractImportantKeywords("${t.title} ${t.boundaries}")
            )
        }
        customAnswers.forEach { ca ->
            val body = repository.decryptCustomAnswer(ca)
            nodes += KnowledgeNode(
                id = "c_${ca.id}",
                label = ca.triggerQuery,
                type = "Answer",
                keywords = AdvancedAnalysisEngine.extractImportantKeywords("${ca.triggerQuery} $body")
            )
        }
        AdvancedAnalysisEngine.buildKnowledgeGraph(nodes)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(RavanBgDeep)
    ) {
        RavanTopBar(
            title = "Analysis Lab",
            showMenu = showMenuButton,
            onMenuClick = onMenuClick,
            onSearchClick = onSearchClick,
            status = status
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Workbench Header Banner (Model-Training Studio Aesthetic — Honest Model-Free Label)
            Surface(
                color = Color(0xFF061522),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, RavanBorderGlow.copy(alpha = 0.55f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(RavanBlue.copy(alpha = 0.25f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.Hub, contentDescription = null, tint = RavanCyan, modifier = Modifier.size(22.dp))
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Analysis Lab",
                            style = MaterialTheme.typography.titleMedium,
                            color = RavanTextPrimary
                        )
                        Text(
                            text = "Text analysis • Stats • JSON/Logs • Diff • Knowledge Graph",
                            style = MaterialTheme.typography.bodySmall,
                            color = RavanCyan
                        )
                    }
                    Surface(color = RavanGreenBg, shape = RoundedCornerShape(50.dp)) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(RavanGreen))
                            Text(
                                text = "READY",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily, fontSize = 9.sp),
                                color = RavanGreen
                            )
                        }
                    }
                }
            }

            // Live Studio Telemetry Strip
            val lastLatency = when (activeTab) {
                0 -> textResult?.latencyMs
                1 -> dataResult?.latencyMs
                2 -> if (devMode == "JSON") jsonResult?.latencyMs else logResult?.latencyMs
                3 -> diffResult?.latencyMs
                else -> graphResult.latencyMs
            } ?: 0L
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StudioMetricTile("Nodes", graphResult.nodes.size.toString(), RavanCyan, Modifier.weight(1f))
                StudioMetricTile("Links", graphResult.edges.size.toString(), RavanGreen, Modifier.weight(1f))
                StudioMetricTile("Latency", "${lastLatency}ms", RavanBlueSoft, Modifier.weight(1f))
                StudioMetricTile("Heap", "${telemetry.appUsedRamMb}MB", RavanAmber, Modifier.weight(1f))
            }

            // Pipeline Stage Selector Bar
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                itemsIndexed(studioTabs) { idx, title ->
                    FilterChip(
                        selected = activeTab == idx,
                        onClick = { activeTab = idx },
                        label = {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily)
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = RavanBlue.copy(alpha = 0.28f),
                            selectedLabelColor = RavanCyan
                        ),
                        modifier = Modifier.testTag("studio_tab_$idx")
                    )
                }
            }

            // Active Workbench Panel
            when (activeTab) {
                0 -> {
                    Surface(
                        color = RavanSurface,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, RavanBorderSubtle),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("INGEST & EXTRACT", style = MaterialTheme.typography.labelLarge.copy(fontFamily = MonoFontFamily), color = RavanCyan)
                                OutlinedButton(
                                    onClick = {
                                        textInput = "Project RAVAN milestone review on 2026-12-28. Budget reserve is ₹4,500 for studio equipment. Contact ops@ravan.app for notes. Next: finalize design review before launch."
                                    }
                                ) { Text("Sample", color = RavanCyan) }
                            }
                            OutlinedTextField(
                                value = textInput,
                                onValueChange = { textInput = it },
                                placeholder = { Text("Paste any article, notes, shared message, or report…", color = RavanTextMuted) },
                                minLines = 4,
                                maxLines = 8,
                                colors = studioFieldColors(),
                                modifier = Modifier.fillMaxWidth().testTag("studio_text_input")
                            )
                            Text(
                                text = "Summary Sentences: ${summarySentences.toInt()}",
                                style = MaterialTheme.typography.labelMedium,
                                color = RavanTextSecondary
                            )
                            Slider(
                                value = summarySentences,
                                onValueChange = { summarySentences = it },
                                valueRange = 1f..6f,
                                steps = 4,
                                colors = SliderDefaults.colors(thumbColor = RavanCyan, activeTrackColor = RavanBlue)
                            )
                            Button(
                                onClick = {
                                    val res = AdvancedAnalysisEngine.analyzeText(textInput, summarySentences.toInt())
                                    textResult = res
                                    logRun("Text Lab • ${res.wordCount} words • ${res.entities.totalCount} entities • ${res.latencyMs}ms • OK")
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = RavanBlue),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("studio_run_button")
                            ) {
                                Icon(Icons.Rounded.PlayArrow, null, tint = Color.White, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.size(6.dp))
                                Text("Run Analysis Pipeline", color = Color.White)
                            }
                        }
                    }

                    textResult?.let { res ->
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StudioMetricTile("Words", res.wordCount.toString(), RavanCyan, Modifier.weight(1f))
                            StudioMetricTile("Read", "${res.readingMinutes}m", RavanGreen, Modifier.weight(1f))
                            StudioMetricTile("Entities", res.entities.totalCount.toString(), RavanAmber, Modifier.weight(1f))
                        }
                        Surface(
                            color = RavanSurface,
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, RavanBorderSubtle),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("EXTRACTIVE SUMMARY • ${res.readabilityLabel}", style = MaterialTheme.typography.labelLarge.copy(fontFamily = MonoFontFamily), color = RavanGreen)
                                res.summarySentences.forEachIndexed { idx, s ->
                                    Text("${idx + 1}. $s", style = MaterialTheme.typography.bodySmall, color = RavanTextPrimary)
                                }
                                OutlinedButton(
                                    onClick = {
                                        onSaveToMemory(
                                            "Lab Summary (${res.wordCount} words)",
                                            res.summarySentences.joinToString("\n"),
                                            "fact"
                                        )
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Rounded.BookmarkAdd, null, tint = RavanCyan, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.size(6.dp))
                                    Text("Save Summary to Encrypted Memory", color = RavanCyan)
                                }
                            }
                        }
                        if (res.topKeywords.isNotEmpty()) {
                            KeywordWeightChart(res.topKeywords)
                        }
                        if (res.entities.totalCount > 0) {
                            Surface(
                                color = RavanSurface,
                                shape = RoundedCornerShape(16.dp),
                                border = BorderStroke(1.dp, RavanBorderSubtle),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("EXTRACTED ENTITIES", style = MaterialTheme.typography.labelLarge.copy(fontFamily = MonoFontFamily), color = RavanAmber)
                                    EntityChipGroup("Dates", res.entities.dates, RavanCyan)
                                    EntityChipGroup("Amounts", res.entities.amounts, RavanGreen)
                                    EntityChipGroup("Links", res.entities.urls, RavanBlueSoft)
                                    EntityChipGroup("Emails", res.entities.emails, RavanCyan)
                                    EntityChipGroup("Phones", res.entities.phones, RavanAmber)
                                    EntityChipGroup("Action Items", res.entities.actionItems, RavanAmber)
                                    EntityChipGroup("Questions", res.entities.questions, RavanBlueSoft)
                                }
                            }
                        }
                    }
                }

                1 -> {
                    Surface(
                        color = RavanSurface,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, RavanBorderSubtle),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("CSV / NUMBERS ANALYZER", style = MaterialTheme.typography.labelLarge.copy(fontFamily = MonoFontFamily), color = RavanCyan)
                                OutlinedButton(
                                    onClick = {
                                        dataInput = "Rent, 8500, Housing\nGroceries, 2400, Food\nInternet, 799, Utility\nLunch, 350, Food\nLaptop, 19500, Tech\nTransport, 620, Travel"
                                    }
                                ) { Text("Sample", color = RavanCyan) }
                            }
                            OutlinedTextField(
                                value = dataInput,
                                onValueChange = { dataInput = it },
                                placeholder = { Text("Format: Item, Value, Category (one per line) or raw numbers", color = RavanTextMuted) },
                                minLines = 5,
                                maxLines = 10,
                                colors = studioFieldColors(),
                                modifier = Modifier.fillMaxWidth()
                            )
                            Button(
                                onClick = {
                                    val res = AdvancedAnalysisEngine.analyzeData(dataInput)
                                    dataResult = res
                                    logRun("Data Lab • ${res.count} rows • ${res.outlierCount} outlier(s) • ${res.latencyMs}ms • OK")
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = RavanBlue),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth().height(48.dp)
                            ) {
                                Icon(Icons.Rounded.PlayArrow, null, tint = Color.White, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.size(6.dp))
                                Text("Analyze Dataset", color = Color.White)
                            }
                        }
                    }

                    dataResult?.let { res ->
                        if (res.count > 0) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                StudioMetricTile("Sum", "%.0f".format(res.sum), RavanCyan, Modifier.weight(1f))
                                StudioMetricTile("Mean", "%.1f".format(res.mean), RavanGreen, Modifier.weight(1f))
                                StudioMetricTile("StdDev", "%.1f".format(res.stdDev), RavanAmber, Modifier.weight(1f))
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                StudioMetricTile("Min", "%.0f".format(res.minValue), RavanBlueSoft, Modifier.weight(1f))
                                StudioMetricTile("Median", "%.1f".format(res.median), RavanCyan, Modifier.weight(1f))
                                StudioMetricTile("Max", "%.0f".format(res.maxValue), RavanAmber, Modifier.weight(1f))
                            }
                            DataDistributionChart(res.points)
                            Surface(
                                color = RavanSurface,
                                shape = RoundedCornerShape(16.dp),
                                border = BorderStroke(1.dp, RavanBorderSubtle),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(res.trendNote, style = MaterialTheme.typography.titleSmall, color = RavanGreen)
                                    Text("Outliers flagged: ${res.outlierCount}", style = MaterialTheme.typography.bodySmall, color = RavanAmber)
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text("CATEGORY BREAKDOWN", style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily), color = RavanCyan)
                                    res.categoryTotals.entries.take(6).forEach { (cat, total) ->
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Text(cat, style = MaterialTheme.typography.bodySmall, color = RavanTextPrimary)
                                            Text("%.2f".format(total), style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily), color = RavanCyan)
                                        }
                                    }
                                }
                            }
                        } else {
                            Text(res.trendNote, style = MaterialTheme.typography.bodySmall, color = RavanAmber)
                        }
                    }
                }

                2 -> {
                    Surface(
                        color = RavanSurface,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, RavanBorderSubtle),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf("JSON", "Logs").forEach { mode ->
                                    FilterChip(
                                        selected = devMode == mode,
                                        onClick = { devMode = mode },
                                        label = { Text(mode) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = RavanBlue.copy(alpha = 0.25f),
                                            selectedLabelColor = RavanCyan
                                        )
                                    )
                                }
                                Spacer(modifier = Modifier.weight(1f))
                                OutlinedButton(
                                    onClick = {
                                        devInput = if (devMode == "JSON") {
                                            "{\"app\":\"RAVAN\",\"network\":false,\"modules\":[\"vault\",\"search\",\"graph\"],\"ramBudgetMb\":1024}"
                                        } else {
                                            "I/RAVAN: Vault initialized (AES-256-GCM)\nW/Audio: On-device mic fallback enabled\nE/AndroidRuntime: java.lang.NullPointerException: Attempt to invoke method on null\nE/Worker: Task timeout after 5000ms"
                                        }
                                    }
                                ) { Text("Sample", color = RavanCyan) }
                            }
                            OutlinedTextField(
                                value = devInput,
                                onValueChange = { devInput = it },
                                placeholder = { Text(if (devMode == "JSON") "Paste JSON to validate & format…" else "Paste logcat / stack trace…", color = RavanTextMuted) },
                                minLines = 5,
                                maxLines = 10,
                                textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                                colors = studioFieldColors(),
                                modifier = Modifier.fillMaxWidth()
                            )
                            Button(
                                onClick = {
                                    if (devMode == "JSON") {
                                        val res = AdvancedAnalysisEngine.validateJson(devInput)
                                        jsonResult = res
                                        logRun("JSON Check • valid=${res.isValid} • keys=${res.keyCount} • ${res.latencyMs}ms")
                                    } else {
                                        val res = AdvancedAnalysisEngine.triageLogs(devInput)
                                        logResult = res
                                        logRun("Log Triage • ERR=${res.errorCount} WARN=${res.warnCount} • ${res.latencyMs}ms")
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = RavanBlue),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth().height(48.dp)
                            ) {
                                Text(if (devMode == "JSON") "Validate & Pretty-Print" else "Triage Logs", color = Color.White)
                            }
                        }
                    }

                    if (devMode == "JSON") {
                        jsonResult?.let { res ->
                            Surface(
                                color = RavanBgNavy,
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, if (res.isValid) RavanGreen.copy(alpha = 0.5f) else RavanRed.copy(alpha = 0.6f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = if (res.isValid) "VALID • ${res.keyCount} keys • depth ${res.maxDepth}" else "SYNTAX ERROR",
                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                            color = if (res.isValid) RavanGreen else RavanRed
                                        )
                                        OutlinedButton(
                                            onClick = {
                                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                                cm.setPrimaryClip(ClipData.newPlainText("Formatted JSON", res.formattedOrError))
                                                onNotify("Formatted output copied.")
                                            }
                                        ) {
                                            Icon(Icons.Rounded.ContentCopy, null, tint = RavanCyan, modifier = Modifier.size(14.dp))
                                            Spacer(modifier = Modifier.size(4.dp))
                                            Text("Copy", color = RavanCyan)
                                        }
                                    }
                                    Text(
                                        text = res.formattedOrError,
                                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                                        color = RavanTextPrimary
                                    )
                                }
                            }
                        }
                    } else {
                        logResult?.let { res ->
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                StudioMetricTile("Errors", res.errorCount.toString(), RavanRed, Modifier.weight(1f))
                                StudioMetricTile("Warnings", res.warnCount.toString(), RavanAmber, Modifier.weight(1f))
                                StudioMetricTile("Info", res.infoCount.toString(), RavanCyan, Modifier.weight(1f))
                            }
                            Surface(
                                color = RavanSurface,
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, RavanBorderSubtle),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("ROOT CAUSE HINT", style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily), color = RavanAmber)
                                    Text(res.topRootCause, style = MaterialTheme.typography.bodySmall, color = RavanTextPrimary)
                                    res.highlightedLines.forEach { ln ->
                                        Text(
                                            text = ln,
                                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily, fontSize = 11.sp),
                                            color = if (ln.uppercase().contains("WARN")) RavanAmber else RavanRed
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                3 -> {
                    Surface(
                        color = RavanSurface,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, RavanBorderSubtle),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("TEXT / CODE DIFF COMPARATOR", style = MaterialTheme.typography.labelLarge.copy(fontFamily = MonoFontFamily), color = RavanCyan)
                            OutlinedTextField(
                                value = diffA,
                                onValueChange = { diffA = it },
                                label = { Text("Version A (Original)") },
                                minLines = 3,
                                maxLines = 6,
                                textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                                colors = studioFieldColors(),
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = diffB,
                                onValueChange = { diffB = it },
                                label = { Text("Version B (Updated)") },
                                minLines = 3,
                                maxLines = 6,
                                textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                                colors = studioFieldColors(),
                                modifier = Modifier.fillMaxWidth()
                            )
                            Button(
                                onClick = {
                                    val res = AdvancedAnalysisEngine.diffTexts(diffA, diffB)
                                    diffResult = res
                                    logRun("Diff Lab • +${res.addedCount} -${res.removedCount} =${res.unchangedCount} • ${res.latencyMs}ms")
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = RavanBlue),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth().height(48.dp)
                            ) { Text("Compare Versions", color = Color.White) }
                        }
                    }

                    diffResult?.let { res ->
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StudioMetricTile("Added", "+${res.addedCount}", RavanGreen, Modifier.weight(1f))
                            StudioMetricTile("Removed", "-${res.removedCount}", RavanRed, Modifier.weight(1f))
                            StudioMetricTile("Same", "=${res.unchangedCount}", RavanTextSecondary, Modifier.weight(1f))
                        }
                        Surface(
                            color = RavanBgNavy,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, RavanBorderSubtle),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                res.lines.take(80).forEach { dl ->
                                    val prefix = when (dl.kind) {
                                        DiffLineKind.ADDED -> "+"
                                        DiffLineKind.REMOVED -> "-"
                                        DiffLineKind.SAME -> " "
                                    }
                                    val color = when (dl.kind) {
                                        DiffLineKind.ADDED -> RavanGreen
                                        DiffLineKind.REMOVED -> RavanRed
                                        DiffLineKind.SAME -> RavanTextSecondary
                                    }
                                    Text(
                                        text = "$prefix ${dl.lineNumber}: ${dl.text}",
                                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily, fontSize = 11.5.sp),
                                        color = color
                                    )
                                }
                            }
                        }
                    }
                }

                else -> {
                    KnowledgeGraphCanvas(graphResult)
                    if (graphResult.potentialConflicts.isNotEmpty()) {
                        Surface(
                            color = RavanAmberBg,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, RavanAmber.copy(alpha = 0.55f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("CORRECTION OVERLAPS", style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily), color = RavanAmber)
                                graphResult.potentialConflicts.forEach { c ->
                                    Text("• $c", style = MaterialTheme.typography.bodySmall, color = RavanTextPrimary)
                                }
                            }
                        }
                    }
                    if (graphResult.topClusters.isNotEmpty()) {
                        Surface(
                            color = RavanSurface,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, RavanBorderSubtle),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("TOP SHARED CONCEPTS", style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily), color = RavanCyan)
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    graphResult.topClusters.forEach { (term, cnt) ->
                                        Surface(
                                            color = RavanSurfaceElevated,
                                            shape = RoundedCornerShape(50.dp),
                                            border = BorderStroke(1.dp, RavanBorderSubtle)
                                        ) {
                                            Text(
                                                text = "$term ($cnt)",
                                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                                color = RavanCyan,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Pipeline Run Console
            Surface(
                color = RavanBgNavy,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, RavanBorderSubtle),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Rounded.Terminal, null, tint = RavanGreen, modifier = Modifier.size(16.dp))
                        Text(
                            text = "PIPELINE CONSOLE",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily, letterSpacing = 0.8.sp),
                            color = RavanGreen
                        )
                    }
                    if (consoleLogs.isEmpty()) {
                        Text(
                            text = "> Ready. Pick a lab stage above and tap Run.",
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily, fontSize = 11.sp),
                            color = RavanTextMuted
                        )
                    } else {
                        consoleLogs.take(5).forEach { entry ->
                            Text(
                                text = entry,
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily, fontSize = 11.sp),
                                color = RavanTextSecondary
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@Composable
private fun studioFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = RavanCyan,
    unfocusedBorderColor = RavanBorderSubtle,
    focusedTextColor = RavanTextPrimary,
    unfocusedTextColor = RavanTextPrimary
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EntityChipGroup(label: String, items: List<String>, color: Color) {
    if (items.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = RavanTextSecondary)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items.forEach { v ->
                Surface(
                    color = color.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, color.copy(alpha = 0.4f))
                ) {
                    Text(
                        text = v,
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                        color = color,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
        }
    }
}
