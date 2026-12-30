package com.example.screen

import android.graphics.Bitmap
import com.example.core.SensitiveDataMasker
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Zero-network, bundled on-device OCR for live screen share snapshots.
 * Uses ML Kit's bundled Latin recognizer (no internet or model download required).
 * Always masks sensitive credentials/OTPs/tokens via [SensitiveDataMasker] before exposing text.
 */
object OfflineScreenOcr {
    private const val MAX_OCR_CHARS = 4_000
    private val lock = Any()

    @Volatile
    private var recognizer: TextRecognizer? = null

    private fun getOrCreateRecognizer(): TextRecognizer {
        recognizer?.let { return it }
        return synchronized(lock) {
            recognizer ?: TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
                .also { recognizer = it }
        }
    }

    suspend fun recognizeMaskedText(bitmap: Bitmap): Result<String> = runCatching {
        if (bitmap.isRecycled) return@runCatching ""
        val client = getOrCreateRecognizer()
        val image = InputImage.fromBitmap(bitmap, 0)
        val raw = suspendCancellableCoroutine { cont ->
            client.process(image)
                .addOnSuccessListener { visionText ->
                    if (cont.isActive) cont.resume(visionText.text.orEmpty())
                }
                .addOnFailureListener { err ->
                    if (cont.isActive) cont.resumeWithException(err)
                }
        }
        sanitizeExtractedText(raw)
    }

    internal fun sanitizeExtractedText(raw: String): String {
        if (raw.isBlank()) return ""
        val normalized = raw
            .lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .joinToString("\n")
            .take(MAX_OCR_CHARS)
        return SensitiveDataMasker.mask(normalized).sanitizedText
    }

    fun close() {
        synchronized(lock) {
            runCatching { recognizer?.close() }
            recognizer = null
        }
    }
}
