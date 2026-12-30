package com.example.screen

import android.graphics.Bitmap
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class LiveShareState(
    val isSharing: Boolean = false,
    val startedAtMs: Long = 0L,
    val lastCapturedWidth: Int = 0,
    val lastCapturedHeight: Int = 0,
    val snapshotsCaptured: Int = 0,
    val autoCaptureEnabled: Boolean = true,
    val isOcrRunning: Boolean = false,
    val lastOcrText: String = "",
    val lastOcrTimestampMs: Long = 0L,
    val lastOcrError: String? = null,
    val lastImageLabels: List<ScreenImageLabel> = emptyList(),
    val lastImageLabelError: String? = null,
    val lastStopReason: String? = null,
    val latestBitmap: Bitmap? = null,
    val statusText: String = "Idle — Android asks for capture approval each time."
) {
    fun combinedScreenContext(maxOcrChars: Int = 4_000): String {
        return OfflineImageLabeler.combineScreenContext(lastOcrText, lastImageLabels, maxOcrChars)
    }
}

/**
 * In-memory only state holder for active MediaProjection screen sharing.
 * Nothing is written to disk. Screen-off immediately clears the session.
 */
object ScreenShareStateHolder {
    private val _state = MutableStateFlow(LiveShareState())
    val state: StateFlow<LiveShareState> = _state.asStateFlow()

    fun markStarted(width: Int, height: Int) {
        val keepAuto = _state.value.autoCaptureEnabled
        _state.value = LiveShareState(
            isSharing = true,
            startedAtMs = System.currentTimeMillis(),
            lastCapturedWidth = width,
            lastCapturedHeight = height,
            snapshotsCaptured = 0,
            autoCaptureEnabled = keepAuto,
            statusText = if (keepAuto) {
                "Auto-sharing (${width}×${height}) every 2s • OCR + ML Kit labels"
            } else {
                "Sharing live screen (${width}×${height}) • Paused (tap Snapshot)"
            }
        )
    }

    fun setAutoCaptureEnabled(enabled: Boolean) {
        val current = _state.value
        _state.value = current.copy(
            autoCaptureEnabled = enabled,
            statusText = if (current.isSharing) {
                if (enabled) {
                    "Auto-sharing (${current.lastCapturedWidth}×${current.lastCapturedHeight}) every 2s • OCR + ML Kit"
                } else {
                    "Auto-capture paused • Tap Snapshot anytime"
                }
            } else {
                current.statusText
            }
        )
    }

    fun updateSnapshot(bitmap: Bitmap) {
        val current = _state.value
        val nextCount = current.snapshotsCaptured + 1
        _state.value = current.copy(
            lastCapturedWidth = bitmap.width,
            lastCapturedHeight = bitmap.height,
            snapshotsCaptured = nextCount,
            latestBitmap = bitmap,
            statusText = if (current.autoCaptureEnabled) {
                "Live frame #$nextCount (${bitmap.width}×${bitmap.height}) • Auto 2s"
            } else {
                "Snapshot #$nextCount captured (${bitmap.width}×${bitmap.height})"
            }
        )
    }

    fun setOcrRunning(running: Boolean) {
        val current = _state.value
        if (current.isSharing) {
            _state.value = current.copy(isOcrRunning = running)
        }
    }

    fun updateOcrResult(maskedText: String, timestampMs: Long) {
        val current = _state.value
        if (!current.isSharing) return
        _state.value = current.copy(
            isOcrRunning = false,
            lastOcrText = maskedText,
            lastOcrTimestampMs = timestampMs,
            lastOcrError = null
        )
    }

    fun updateVisionResult(
        maskedText: String,
        ocrError: String?,
        labels: List<ScreenImageLabel>,
        labelError: String?,
        timestampMs: Long
    ) {
        val current = _state.value
        if (!current.isSharing) return
        _state.value = current.copy(
            isOcrRunning = false,
            lastOcrText = maskedText,
            lastOcrTimestampMs = timestampMs,
            lastOcrError = ocrError,
            lastImageLabels = labels,
            lastImageLabelError = labelError
        )
    }

    fun updateOcrError(message: String) {
        val current = _state.value
        if (!current.isSharing) return
        _state.value = current.copy(
            isOcrRunning = false,
            lastOcrError = message
        )
    }

    fun markStopped(reason: String) {
        val keepAuto = _state.value.autoCaptureEnabled
        _state.value = LiveShareState(
            isSharing = false,
            autoCaptureEnabled = keepAuto,
            lastStopReason = reason,
            statusText = reason
        )
    }

    private var captureRequestCallback: (() -> Unit)? = null

    fun registerCaptureCallback(callback: (() -> Unit)?) {
        captureRequestCallback = callback
    }

    fun requestSnapshotCapture() {
        captureRequestCallback?.invoke()
    }
}
