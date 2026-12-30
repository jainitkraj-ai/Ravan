package com.example.screen

import android.graphics.Bitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.label.ImageLabeling
import com.google.mlkit.vision.label.ImageLabeler
import com.google.mlkit.vision.label.defaults.ImageLabelerOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.roundToInt

data class ScreenImageLabel(
    val text: String,
    val confidencePercent: Int
)

/**
 * Zero-network, bundled on-device ML Kit Image Labeling for live screen share frames.
 * Works alongside [OfflineScreenOcr] and the main chat model (llama.cpp / offline engine)
 * to describe objects and scenes even when a shared image contains little or no text.
 */
object OfflineImageLabeler {
    private const val MIN_CONFIDENCE = 0.55f
    private const val MAX_LABELS = 6
    private val lock = Any()

    @Volatile
    private var labeler: ImageLabeler? = null

    private fun getOrCreateLabeler(): ImageLabeler {
        labeler?.let { return it }
        return synchronized(lock) {
            labeler ?: ImageLabeling.getClient(
                ImageLabelerOptions.Builder()
                    .setConfidenceThreshold(MIN_CONFIDENCE)
                    .build()
            ).also { labeler = it }
        }
    }

    suspend fun labelImage(bitmap: Bitmap): Result<List<ScreenImageLabel>> = runCatching {
        if (bitmap.isRecycled) return@runCatching emptyList()
        val client = getOrCreateLabeler()
        val image = InputImage.fromBitmap(bitmap, 0)
        val rawLabels = suspendCancellableCoroutine { cont ->
            client.process(image)
                .addOnSuccessListener { labels ->
                    if (cont.isActive) cont.resume(labels)
                }
                .addOnFailureListener { err ->
                    if (cont.isActive) cont.resumeWithException(err)
                }
        }
        rawLabels
            .sortedByDescending { it.confidence }
            .take(MAX_LABELS)
            .mapNotNull { item ->
                val clean = item.text.trim()
                if (clean.isEmpty()) null
                else ScreenImageLabel(
                    text = clean,
                    confidencePercent = (item.confidence * 100f).roundToInt().coerceIn(0, 100)
                )
            }
    }

    fun formatLabelsForDisplay(labels: List<ScreenImageLabel>): String {
        if (labels.isEmpty()) return ""
        return labels.joinToString(", ") { "${it.text} (${it.confidencePercent}%)" }
    }

    fun formatShortTags(labels: List<ScreenImageLabel>, maxTags: Int = 3): String {
        if (labels.isEmpty()) return ""
        return labels.take(maxTags).joinToString(", ") { it.text }
    }

    /**
     * Combines masked OCR text with ML Kit visual labels so both the local GGUF model
     * and the offline screen analyzer receive complete text + scene context.
     */
    fun combineScreenContext(
        maskedOcrText: String,
        labels: List<ScreenImageLabel>,
        maxOcrChars: Int = 4_000
    ): String {
        val cleanOcr = maskedOcrText.trim().take(maxOcrChars)
        val formattedLabels = formatLabelsForDisplay(labels)
        return buildString {
            if (formattedLabels.isNotBlank()) {
                append("[Visual Objects / Scenes (ML Kit): ")
                append(formattedLabels)
                append("]")
            }
            if (cleanOcr.isNotBlank()) {
                if (isNotEmpty()) append("\n\n")
                append(cleanOcr)
            }
        }
    }

    fun close() {
        synchronized(lock) {
            runCatching { labeler?.close() }
            labeler = null
        }
    }
}
