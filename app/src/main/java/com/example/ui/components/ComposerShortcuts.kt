package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.view.KeyEvent as AndroidKeyEvent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardReturn
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.example.ui.theme.RavanBorderSubtle
import com.example.ui.theme.RavanCyan
import com.example.ui.theme.RavanGreen
import com.example.ui.theme.RavanSurface
import com.example.ui.theme.RavanTextSecondary

object ComposerClipboard {
    fun write(context: Context, text: String) {
        val cm = context.getSystemService(ClipboardManager::class.java)
        cm?.setPrimaryClip(ClipData.newPlainText("RAVAN", text))
    }

    fun read(context: Context): String {
        val cm = context.getSystemService(ClipboardManager::class.java)
        val clip = cm?.primaryClip ?: return ""
        if (clip.itemCount == 0) return ""
        return clip.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
    }

    fun insertAtCursor(current: TextFieldValue, snippet: String): TextFieldValue {
        val text = current.text
        val start = current.selection.min.coerceIn(0, text.length)
        val end = current.selection.max.coerceIn(start, text.length)
        val updated = text.replaceRange(start, end, snippet)
        val newCursor = (start + snippet.length).coerceIn(0, updated.length)
        return TextFieldValue(updated, TextRange(newCursor))
    }

    fun paste(context: Context, current: TextFieldValue): Pair<TextFieldValue, String> {
        val pasted = read(context)
        return if (pasted.isNotEmpty()) {
            insertAtCursor(current, pasted) to "Pasted"
        } else {
            current to "Clipboard empty"
        }
    }

    fun copy(context: Context, current: TextFieldValue): String {
        val text = current.text
        if (text.isEmpty()) return "Nothing to copy"
        val start = current.selection.min.coerceIn(0, text.length)
        val end = current.selection.max.coerceIn(start, text.length)
        val slice = if (end > start) text.substring(start, end) else text
        write(context, slice)
        return if (end > start) "Copied selection" else "Copied text"
    }

    fun cut(context: Context, current: TextFieldValue): Pair<TextFieldValue, String> {
        val text = current.text
        if (text.isEmpty()) return current to "Nothing to cut"
        val start = current.selection.min.coerceIn(0, text.length)
        val end = current.selection.max.coerceIn(start, text.length)
        return if (end > start) {
            write(context, text.substring(start, end))
            TextFieldValue(text.removeRange(start, end), TextRange(start)) to "Cut selection"
        } else {
            write(context, text)
            TextFieldValue("") to "Cut text"
        }
    }

    fun selectAll(current: TextFieldValue): Pair<TextFieldValue, String> {
        if (current.text.isEmpty()) return current to "Nothing to select"
        return current.copy(selection = TextRange(0, current.text.length)) to "Selected all"
    }
}

/**
 * Reliable key event handler covering both Compose Key codes and raw Android KeyEvent codes
 * (fixes forwarded hardware keys and streaming emulator keyboards).
 */
fun handleComposerKeyEvent(
    event: KeyEvent,
    context: Context,
    current: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    onSend: () -> Unit,
    onFeedback: (String) -> Unit
): Boolean {
    val nativeCode = event.nativeKeyEvent.keyCode
    val isEnter = event.key == Key.Enter ||
        event.key == Key.NumPadEnter ||
        nativeCode == AndroidKeyEvent.KEYCODE_ENTER ||
        nativeCode == AndroidKeyEvent.KEYCODE_NUMPAD_ENTER
    val isShift = event.isShiftPressed || event.nativeKeyEvent.isShiftPressed
    val isCtrl = event.isCtrlPressed || event.isMetaPressed ||
        event.nativeKeyEvent.isCtrlPressed || event.nativeKeyEvent.isMetaPressed

    // Consume matching KeyUp on Enter so it never leaks a stray newline into BasicTextField
    if (event.type == KeyEventType.KeyUp) {
        return isEnter && !isShift && !isCtrl
    }
    if (event.type != KeyEventType.KeyDown) return false

    if (isEnter) {
        return if (isShift && !isCtrl) {
            onValueChange(ComposerClipboard.insertAtCursor(current, "\n"))
            onFeedback("New line")
            true
        } else if (!isCtrl) {
            onSend()
            true
        } else {
            // Ctrl+Enter also sends reliably
            onSend()
            true
        }
    }

    if (isCtrl) {
        return when {
            event.key == Key.V || nativeCode == AndroidKeyEvent.KEYCODE_V -> {
                val (next, msg) = ComposerClipboard.paste(context, current)
                onValueChange(next)
                onFeedback(msg)
                true
            }
            event.key == Key.C || nativeCode == AndroidKeyEvent.KEYCODE_C -> {
                onFeedback(ComposerClipboard.copy(context, current))
                true
            }
            event.key == Key.X || nativeCode == AndroidKeyEvent.KEYCODE_X -> {
                val (next, msg) = ComposerClipboard.cut(context, current)
                onValueChange(next)
                onFeedback(msg)
                true
            }
            event.key == Key.A || nativeCode == AndroidKeyEvent.KEYCODE_A -> {
                val (next, msg) = ComposerClipboard.selectAll(current)
                onValueChange(next)
                onFeedback(msg)
                true
            }
            else -> false
        }
    }
    return false
}

/**
 * Compact one-tap shortcut strip right beneath the composer so Copy, Cut, Paste,
 * Select All, and New Line work reliably on BOTH touchscreens and keyboards.
 */
@Composable
fun ComposerShortcutBar(
    hasText: Boolean,
    feedback: String?,
    onPaste: () -> Unit,
    onCopy: () -> Unit,
    onCut: () -> Unit,
    onSelectAll: () -> Unit,
    onNewLine: () -> Unit,
    tagPrefix: String,
    modifier: Modifier = Modifier
) {
    val scroll = rememberScrollState()
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(scroll)
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        ShortcutChip(Icons.Rounded.ContentPaste, "Paste", onPaste, "${tagPrefix}_shortcut_paste")
        if (hasText) {
            ShortcutChip(Icons.Rounded.ContentCopy, "Copy", onCopy, "${tagPrefix}_shortcut_copy")
            ShortcutChip(Icons.Rounded.ContentCut, "Cut", onCut, "${tagPrefix}_shortcut_cut")
            ShortcutChip(Icons.Rounded.SelectAll, "All", onSelectAll, "${tagPrefix}_shortcut_all")
        }
        ShortcutChip(Icons.AutoMirrored.Rounded.KeyboardReturn, "Line", onNewLine, "${tagPrefix}_shortcut_newline")
        if (!feedback.isNullOrBlank()) {
            Text(
                text = feedback,
                style = MaterialTheme.typography.labelSmall,
                color = RavanGreen,
                modifier = Modifier.padding(start = 4.dp)
            )
        }
    }
}

@Composable
private fun ShortcutChip(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    tag: String
) {
    Surface(
        color = RavanSurface.copy(alpha = 0.85f),
        shape = RoundedCornerShape(50.dp),
        border = BorderStroke(1.dp, RavanBorderSubtle.copy(alpha = 0.65f)),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .heightIn(min = 36.dp)
            .clickable(onClick = onClick)
            .testTag(tag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = label, tint = RavanCyan, modifier = Modifier.size(14.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text(label, style = MaterialTheme.typography.labelSmall, color = RavanTextSecondary)
        }
    }
}
