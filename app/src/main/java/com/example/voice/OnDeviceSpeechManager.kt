package com.example.voice

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.core.content.ContextCompat
import com.example.core.RavanLanguage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

/**
 * Thread-safe, offline-preferring Android SpeechRecognizer & TextToSpeech manager.
 * - All SpeechRecognizer calls run strictly on Main Looper (fixes silent failures & crashes).
 * - Uses createOnDeviceSpeechRecognizer on Android 12+ when available (zero cloud audio).
 * - Resets isSpeaking properly via UtteranceProgressListener.
 * - Queues speak() calls if TTS engine is still initializing.
 * - Exposes live rmsLevel (0..1) so the RAVAN orbital wave animates with real mic volume.
 */
class OnDeviceSpeechManager(private val context: Context) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var pendingSpeak: Pair<String, RavanLanguage>? = null
    private var speechRecognizer: SpeechRecognizer? = null

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

    private val _partialTranscript = MutableStateFlow("")
    val partialTranscript: StateFlow<String> = _partialTranscript.asStateFlow()

    private val _rmsLevel = MutableStateFlow(0f)
    val rmsLevel: StateFlow<Float> = _rmsLevel.asStateFlow()

    private val _onDeviceSpeechAvailable = MutableStateFlow(
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            SpeechRecognizer.isOnDeviceRecognitionAvailable(context)
    )
    val onDeviceSpeechAvailable: StateFlow<Boolean> = _onDeviceSpeechAvailable.asStateFlow()

    init {
        mainHandler.post {
            try {
                tts = TextToSpeech(context.applicationContext) { status ->
                    ttsReady = status == TextToSpeech.SUCCESS
                    if (ttsReady) {
                        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                            override fun onStart(utteranceId: String?) {
                                _isSpeaking.value = true
                            }
                            override fun onDone(utteranceId: String?) {
                                if (utteranceId == null || utteranceId == finalUtteranceId) {
                                    _isSpeaking.value = false
                                }
                            }
                            @Deprecated("Deprecated in Java")
                            override fun onError(utteranceId: String?) {
                                if (utteranceId == null || utteranceId == finalUtteranceId) {
                                    _isSpeaking.value = false
                                }
                            }
                            override fun onError(utteranceId: String?, errorCode: Int) {
                                if (utteranceId == null || utteranceId == finalUtteranceId) {
                                    _isSpeaking.value = false
                                }
                            }
                        })
                        pendingSpeak?.let { (text, lang) ->
                            pendingSpeak = null
                            speakInternal(text, lang)
                        }
                    }
                }
            } catch (_: Exception) {
                ttsReady = false
            }
        }
    }

    @Volatile
    private var finalUtteranceId: String? = null

    fun speak(text: String, language: RavanLanguage = RavanLanguage.AUTO) {
        mainHandler.post {
            if (!ttsReady) {
                pendingSpeak = text to language
                return@post
            }
            speakInternal(text, language)
        }
    }

    private fun speakInternal(text: String, language: RavanLanguage) {
        val chunks = splitIntoSpeechChunks(cleanTextForSpeech(text))
        if (chunks.isEmpty()) return
        val combinedSample = chunks.first()

        val locale = when (language) {
            RavanLanguage.HINDI -> Locale.forLanguageTag("hi-IN")
            RavanLanguage.ENGLISH -> Locale.US
            RavanLanguage.HINGLISH, RavanLanguage.AUTO -> {
                if (combinedSample.any { it in '\u0900'..'\u097F' }) Locale.forLanguageTag("hi-IN")
                else Locale.forLanguageTag("en-IN")
            }
        }
        try {
            val langResult = tts?.setLanguage(locale)
            if (langResult == TextToSpeech.LANG_MISSING_DATA || langResult == TextToSpeech.LANG_NOT_SUPPORTED) {
                tts?.setLanguage(Locale.US)
            }
            val batchId = System.currentTimeMillis()
            finalUtteranceId = "ravan_utt_${batchId}_${chunks.lastIndex}"
            _isSpeaking.value = true
            chunks.forEachIndexed { idx, chunk ->
                val mode = if (idx == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
                tts?.speak(chunk, mode, null, "ravan_utt_${batchId}_$idx")
            }
        } catch (_: Exception) {
            finalUtteranceId = null
            _isSpeaking.value = false
        }
    }

    fun stopSpeaking() {
        mainHandler.post {
            pendingSpeak = null
            finalUtteranceId = null
            try {
                tts?.stop()
            } catch (_: Exception) {
            }
            _isSpeaking.value = false
        }
    }

    companion object {
        const val MAX_SPEECH_CHUNK_CHARS = 360
        const val MAX_SPEECH_CHUNKS = 20

        internal fun cleanTextForSpeech(raw: String): String = raw
            .replace(Regex("```[\\s\\S]*?```"), " Code block omitted. ")
            .replace(Regex("\\[([^\\]]+)]\\([^)]+\\)"), "$1")
            .replace(Regex("(?m)^#{1,6}\\s+"), "")
            .replace("`", "")
            .replace("**", "")
            .replace("•", "")
            .replace(Regex("[ \\t]+"), " ")
            .replace(Regex("\\n{2,}"), ". ")
            .replace("\n", " ")
            .trim()

        internal fun splitIntoSpeechChunks(
            cleaned: String,
            maxChunkChars: Int = MAX_SPEECH_CHUNK_CHARS,
            maxChunks: Int = MAX_SPEECH_CHUNKS
        ): List<String> {
            val text = cleaned.trim()
            if (text.isEmpty()) return emptyList()
            if (text.length <= maxChunkChars) return listOf(text)

            val chunks = mutableListOf<String>()
            var start = 0
            while (start < text.length && chunks.size < maxChunks) {
                val endCap = minOf(text.length, start + maxChunkChars)
                if (endCap == text.length) {
                    chunks += text.substring(start).trim()
                    break
                }
                val slice = text.substring(start, endCap)
                // Prefer natural sentence terminator (. ! ? ।), then comma/semicolon, then space
                val sentenceBreak = slice.lastIndexOfAny(charArrayOf('.', '!', '?', '।'))
                val clauseBreak = slice.lastIndexOfAny(charArrayOf(';', ','))
                val spaceBreak = slice.lastIndexOf(' ')
                val splitAt = when {
                    sentenceBreak >= maxChunkChars / 2 -> sentenceBreak + 1
                    clauseBreak >= maxChunkChars / 2 -> clauseBreak + 1
                    spaceBreak > 20 -> spaceBreak
                    else -> endCap
                }
                val piece = text.substring(start, start + splitAt).trim()
                if (piece.isNotEmpty()) chunks += piece
                start += splitAt
                while (start < text.length && text[start].isWhitespace()) start++
            }
            return chunks
        }
    }

    fun startListening(
        language: RavanLanguage,
        onSpeechStarted: () -> Unit = {},
        onResult: (String) -> Unit,
        onError: (String) -> Unit
    ) {
        mainHandler.post {
            val hasPermission = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            if (!hasPermission) {
                _isListening.value = false
                onError("Microphone permission is required. Please allow it to talk.")
                return@post
            }

            val useOnDevice = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                SpeechRecognizer.isOnDeviceRecognitionAvailable(context)
            _onDeviceSpeechAvailable.value = useOnDevice

            val fallbackAvailable = SpeechRecognizer.isRecognitionAvailable(context)
            if (!useOnDevice && !fallbackAvailable) {
                _isListening.value = false
                onError("No offline speech recognition service installed on this device. Install Google Speech Services offline pack or type below.")
                return@post
            }

            stopListeningInternal()

            try {
                val recognizer = if (useOnDevice && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
                } else {
                    SpeechRecognizer.createSpeechRecognizer(context)
                }

                recognizer.setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) {
                        _isListening.value = true
                        _partialTranscript.value = ""
                        _rmsLevel.value = 0.08f
                    }

                    override fun onBeginningOfSpeech() {
                        onSpeechStarted()
                    }

                    override fun onRmsChanged(rmsdB: Float) {
                        // Normalize typical Android rmsdB (-2..10) into smooth 0f..1f
                        _rmsLevel.value = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                    }

                    override fun onBufferReceived(buffer: ByteArray?) {}

                    override fun onEndOfSpeech() {
                        _rmsLevel.value = 0f
                    }

                    override fun onError(error: Int) {
                        _isListening.value = false
                        _rmsLevel.value = 0f
                        val msg = when (error) {
                            SpeechRecognizer.ERROR_AUDIO -> "Audio recording error — check if another app holds the mic."
                            SpeechRecognizer.ERROR_CLIENT -> "Mic stopped."
                            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission is required."
                            SpeechRecognizer.ERROR_NETWORK,
                            SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Offline mode blocked network speech. Download an offline voice pack in Android Settings → Languages."
                            SpeechRecognizer.ERROR_NO_MATCH -> "Didn't catch that — try speaking clearly closer to the mic."
                            SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Mic busy — tap again in a second."
                            SpeechRecognizer.ERROR_SERVER -> "Speech service unavailable in zero-network mode."
                            SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No speech detected (8s timeout)."
                            else -> "Speech stopped (code $error)."
                        }
                        destroyRecognizerInternal()
                        onError(msg)
                    }

                    override fun onResults(results: Bundle?) {
                        _isListening.value = false
                        _rmsLevel.value = 0f
                        val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        val best = matches?.firstOrNull().orEmpty().trim()
                        _partialTranscript.value = best
                        destroyRecognizerInternal()
                        if (best.isNotBlank()) onResult(best)
                        else onError("Didn't hear any words.")
                    }

                    override fun onPartialResults(partialResults: Bundle?) {
                        val best = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            ?.firstOrNull().orEmpty()
                        if (best.isNotBlank()) {
                            _partialTranscript.value = best
                            onSpeechStarted()
                        }
                    }

                    override fun onEvent(eventType: Int, params: Bundle?) {}
                })

                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, language.localeTag)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, language.localeTag)
                    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                    putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                    putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 2200L)
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1800L)
                }

                speechRecognizer = recognizer
                _isListening.value = true
                recognizer.startListening(intent)
            } catch (e: Exception) {
                _isListening.value = false
                _rmsLevel.value = 0f
                destroyRecognizerInternal()
                onError(e.localizedMessage ?: "Unable to start microphone.")
            }
        }
    }

    fun stopListening() {
        mainHandler.post { stopListeningInternal() }
    }

    private fun stopListeningInternal() {
        try {
            speechRecognizer?.stopListening()
        } catch (_: Exception) {
        }
        destroyRecognizerInternal()
        _isListening.value = false
        _rmsLevel.value = 0f
    }

    private fun destroyRecognizerInternal() {
        try {
            speechRecognizer?.destroy()
        } catch (_: Exception) {
        }
        speechRecognizer = null
    }

    fun release() {
        mainHandler.post {
            stopListeningInternal()
            pendingSpeak = null
            try {
                tts?.stop()
                tts?.shutdown()
            } catch (_: Exception) {
            }
            _isSpeaking.value = false
        }
    }
}
