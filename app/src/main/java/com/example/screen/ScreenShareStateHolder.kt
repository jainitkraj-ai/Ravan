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
    val lastStopReason: String? = null,
    val latestBitmap: Bitmap? = null,
    val statusText: String = "Idle — Android asks for capture approval each time."
)

/**
 * In-memory only state holder for active MediaProjection screen sharing.
 * Nothing is written to disk. Screen-off immediately clears the session.
 */
object ScreenShareStateHolder {
    private val _state = MutableStateFlow(LiveShareState())
    val state: StateFlow<LiveShareState> = _state.asStateFlow()

    fun markStarted(width: Int, height: Int) {
        _state.value = LiveShareState(
            isSharing = true,
            startedAtMs = System.currentTimeMillis(),
            lastCapturedWidth = width,
            lastCapturedHeight = height,
            snapshotsCaptured = 0,
            lastStopReason = null,
            latestBitmap = null,
            statusText = "Sharing live screen (${width}×${height}) • In-memory only"
        )
    }

    fun updateSnapshot(bitmap: Bitmap) {
        val current = _state.value
        _state.value = current.copy(
            lastCapturedWidth = bitmap.width,
            lastCapturedHeight = bitmap.height,
            snapshotsCaptured = current.snapshotsCaptured + 1,
            latestBitmap = bitmap,
            statusText = "Snapshot #${current.snapshotsCaptured + 1} captured (${bitmap.width}×${bitmap.height})"
        )
    }

    fun markStopped(reason: String) {
        _state.value = LiveShareState(
            isSharing = false,
            startedAtMs = 0L,
            lastCapturedWidth = 0,
            lastCapturedHeight = 0,
            snapshotsCaptured = 0,
            lastStopReason = reason,
            latestBitmap = null,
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
