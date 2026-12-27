package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.RagQueryResult
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.RavanAmber
import com.example.ui.theme.RavanBgDeep
import com.example.ui.theme.RavanBlue
import com.example.ui.theme.RavanBlueSoft
import com.example.ui.theme.RavanBorderSubtle
import com.example.ui.theme.RavanCyan
import com.example.ui.theme.RavanGreen
import com.example.ui.theme.RavanSurface
import com.example.ui.theme.RavanSurfaceElevated
import com.example.ui.theme.RavanTextMuted
import com.example.ui.theme.RavanTextPrimary
import com.example.ui.theme.RavanTextSecondary
import kotlinx.coroutines.launch

@Composable
fun RagLookupDialog(
    hasLinkedGgufModel: Boolean,
    linkedModelName: String,
    onRunLookup: suspend (String) -> RagQueryResult,
    onSendToChat: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var isSearching by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<RagQueryResult?>(null) }
    var copiedNotice by remember { mutableStateOf(false) }

    fun executeSearch() {
        val q = query.trim()
        if (q.isEmpty()) return
        copiedNotice = false
        isSearching = true
        scope.launch {
            result = onRunLookup(q)
            isSearching = false
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = RavanSurfaceElevated,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Offline Hybrid RAG Lookup",
                    style = MaterialTheme.typography.titleLarge,
                    color = RavanCyan
                )
                Text(
                    text = if (hasLinkedGgufModel) {
                        "Line numbers • Symbols • Context pack for $linkedModelName"
                    } else {
                        "Find exact lines, usages & earlier notes across chat & project files"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = RavanTextSecondary
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 430.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = { Text("e.g. line 482, lines 10-40, authToken", color = RavanTextMuted) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = RavanCyan,
                            unfocusedBorderColor = RavanBorderSubtle,
                            focusedTextColor = RavanTextPrimary,
                            unfocusedTextColor = RavanTextPrimary
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("rag_lookup_input")
                    )
                    Button(
                        onClick = { executeSearch() },
                        enabled = query.isNotBlank() && !isSearching,
                        colors = ButtonDefaults.buttonColors(containerColor = RavanBlue),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .height(50.dp)
                            .testTag("rag_lookup_run_button")
                    ) {
                        if (isSearching) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                color = Color.White,
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(Icons.Rounded.Search, contentDescription = "Run RAG lookup", tint = Color.White)
                        }
                    }
                }

                result?.let { res ->
                    Text(
                        text = "${res.totalLinesIndexed} lines • ${res.totalChunksIndexed} chunks • ${res.hits.size} hit(s) • ${res.latencyMs}ms",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                        color = RavanGreen
                    )

                    val ragResultsScroll = rememberScrollState()
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false)
                            .ravanVerticalScrollbar(ragResultsScroll)
                            .verticalScroll(ragResultsScroll),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (res.hits.isEmpty()) {
                            Surface(
                                color = RavanSurface,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, RavanBorderSubtle),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "No matching lines or chunks found for \"${res.query}\". Try a line number (line 12), range (lines 5-25), or variable/function name.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = RavanTextSecondary,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        } else {
                            res.hits.forEach { hit ->
                                Surface(
                                    color = RavanBgDeep,
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, RavanCyan.copy(alpha = 0.4f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = "${hit.chunk.sourceLabel} • ${hit.chunk.lineRangeLabel}",
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                                color = RavanCyan
                                            )
                                            Text(
                                                text = "%.1f".format(hit.score),
                                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                                color = RavanTextMuted
                                            )
                                        }
                                        Text(
                                            text = hit.matchReasons.joinToString(" • "),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = RavanGreen
                                        )
                                        Text(
                                            text = hit.chunk.text.lines().take(20).joinToString("\n"),
                                            style = MaterialTheme.typography.bodySmall.copy(
                                                fontFamily = MonoFontFamily,
                                                fontSize = 10.5.sp
                                            ),
                                            color = RavanTextPrimary
                                        )
                                    }
                                }
                            }
                        }

                        if (res.symbolRefs.isNotEmpty()) {
                            Surface(
                                color = RavanSurface,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, RavanBorderSubtle),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = "SYMBOL REFERENCES",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                        color = RavanAmber
                                    )
                                    res.symbolRefs.take(8).forEach { ref ->
                                        val tag = if (ref.isDefinition) "DEF" else "USE"
                                        Text(
                                            text = "[$tag] ${ref.symbol} @ ${ref.sourceLabel} L${ref.lineNumber}: ${ref.preview}",
                                            style = MaterialTheme.typography.bodySmall.copy(
                                                fontFamily = MonoFontFamily,
                                                fontSize = 10.5.sp
                                            ),
                                            color = if (ref.isDefinition) RavanGreen else RavanTextSecondary
                                        )
                                    }
                                }
                            }
                        }

                        if (res.relatedNotes.isNotEmpty()) {
                            Surface(
                                color = RavanSurface,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, RavanBorderSubtle),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = "LINKED NOTES & DISCUSSION (WHY)",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                        color = RavanBlueSoft
                                    )
                                    res.relatedNotes.forEach { note ->
                                        Text(
                                            text = "• ${note.sourceLabel}: ${note.excerpt}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = RavanTextPrimary
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                val cm = context.getSystemService(ClipboardManager::class.java)
                                cm?.setPrimaryClip(ClipData.newPlainText("RAVAN RAG Context Packet", res.contextPacket))
                                copiedNotice = true
                            },
                            border = BorderStroke(1.dp, RavanCyan.copy(alpha = 0.6f)),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f).testTag("rag_copy_packet_button")
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = null, tint = RavanCyan, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.size(4.dp))
                            Text(if (copiedNotice) "Copied" else "Copy Pack", color = RavanCyan, maxLines = 1)
                        }
                        Button(
                            onClick = {
                                onSendToChat("rag: ${res.query}")
                                onDismiss()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = RavanBlue),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f).testTag("rag_ask_chat_button")
                        ) {
                            Text("Save in Chat", color = Color.White, maxLines = 1)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = RavanCyan)
            }
        }
    )
}
