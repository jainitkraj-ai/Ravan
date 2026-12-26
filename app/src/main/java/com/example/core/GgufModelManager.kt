package com.example.core

import java.io.BufferedInputStream
import java.io.EOFException
import java.io.InputStream
import java.util.Locale

data class GgufHeaderInfo(
    val fileName: String,
    val fileSizeBytes: Long,
    val isValidGguf: Boolean,
    val version: Int = 0,
    val tensorCount: Long = 0L,
    val metadataKvCount: Long = 0L,
    val architecture: String = "unknown",
    val modelName: String = "",
    val contextLength: Int = 0,
    val embeddingLength: Int = 0,
    val fileTypeLabel: String = "Unknown",
    val errorMessage: String? = null
) {
    val fileSizeMb: Int get() = (fileSizeBytes / (1024L * 1024L)).toInt().coerceAtLeast(0)
    val fileSizeLabel: String
        get() = if (fileSizeBytes >= 1024L * 1024L * 1024L) {
            String.format(Locale.getDefault(), "%.2f GB", fileSizeBytes / (1024.0 * 1024.0 * 1024.0))
        } else {
            String.format(Locale.getDefault(), "%.0f MB", fileSizeBytes / (1024.0 * 1024.0))
        }
}

enum class GgufRamFit(val label: String) {
    OPTIMAL("Fits Comfortably"),
    TIGHT("Tight RAM Fit"),
    LOW_RAM("Low Free RAM")
}

data class GgufFitAssessment(
    val fit: GgufRamFit,
    val estimatedRamMb: Int,
    val note: String
)

/**
 * Plug-in runtime contract for on-device llama.cpp execution.
 * RAVAN ships with zero bundled native .so binaries in this build;
 * once you export to Android Studio and attach a compiled llama.cpp ARM64 AAR/SO,
 * register an implementation here and RAG context packets feed straight into it.
 */
interface LocalModelRuntime {
    val isNativeRuntimeAvailable: Boolean
    val runtimeName: String
    suspend fun generate(contextPacket: String, userPrompt: String, maxTokens: Int = 384): Result<String>
}

class UnlinkedLlamaCppRuntime : LocalModelRuntime {
    override val isNativeRuntimeAvailable: Boolean = false
    override val runtimeName: String = "llama.cpp Native Runtime (Not Linked)"
    override suspend fun generate(contextPacket: String, userPrompt: String, maxTokens: Int): Result<String> =
        Result.failure(
            IllegalStateException("Native llama.cpp library is not linked in this build yet.")
        )
}

object GgufFitEvaluator {
    fun evaluate(fileSizeBytes: Long, telemetry: DeviceResourceSnapshot): GgufFitAssessment {
        val modelMb = (fileSizeBytes / (1024L * 1024L)).toInt().coerceAtLeast(1)
        // Rule of thumb for Q4/Q8 GGUF: weights + KV cache + compute buffer (~1.35x + 420 MB headroom)
        val estimatedMb = (modelMb * 1.35f).toInt() + 420
        val avail = telemetry.availableRamMb
        val total = telemetry.totalRamMb
        return when {
            avail >= estimatedMb + 400 -> GgufFitAssessment(
                fit = GgufRamFit.OPTIMAL,
                estimatedRamMb = estimatedMb,
                note = "Estimated ~$estimatedMb MB needed • $avail MB currently free."
            )
            total >= estimatedMb + 700 -> GgufFitAssessment(
                fit = GgufRamFit.TIGHT,
                estimatedRamMb = estimatedMb,
                note = "Needs ~$estimatedMb MB RAM. Close heavy apps before loading ($avail MB free now)."
            )
            else -> GgufFitAssessment(
                fit = GgufRamFit.LOW_RAM,
                estimatedRamMb = estimatedMb,
                note = "Needs ~$estimatedMb MB RAM, phone reports $total MB total. Use a smaller Q4_0 / 1B model if slow."
            )
        }
    }
}

/**
 * Pure Kotlin Little-Endian GGUF v1/v2/v3 binary header parser.
 * Reads only the front metadata section (bounded safely so 1–2 GB weights are never loaded into RAM).
 */
object GgufHeaderParser {
    private const val GGUF_MAGIC = 0x46554747 // "GGUF" in little-endian
    private const val MAX_METADATA_READ = 64
    private const val MAX_STRING_BYTES = 8 * 1024
    private const val MAX_ARRAY_SKIP = 4096

    // GGUF value type IDs
    private const val T_UINT8 = 0
    private const val T_INT8 = 1
    private const val T_UINT16 = 2
    private const val T_INT16 = 3
    private const val T_UINT32 = 4
    private const val T_INT32 = 5
    private const val T_FLOAT32 = 6
    private const val T_BOOL = 7
    private const val T_STRING = 8
    private const val T_ARRAY = 9
    private const val T_UINT64 = 10
    private const val T_INT64 = 11
    private const val T_FLOAT64 = 12

    fun parseHeader(
        inputStream: InputStream,
        fileName: String,
        fileSizeBytes: Long
    ): GgufHeaderInfo {
        return try {
            val stream = BufferedInputStream(inputStream, 16 * 1024)
            val magic = readIntLE(stream)
            if (magic != GGUF_MAGIC) {
                return GgufHeaderInfo(
                    fileName = fileName,
                    fileSizeBytes = fileSizeBytes,
                    isValidGguf = false,
                    errorMessage = "Not a valid .gguf file (missing GGUF magic header)."
                )
            }
            val version = readIntLE(stream)
            val tensorCount = readLongLE(stream)
            val kvCount = readLongLE(stream)

            var arch = "unknown"
            var modelName = ""
            var contextLen = 0
            var embeddingLen = 0
            var fileTypeCode = -1

            val toRead = kvCount.coerceIn(0L, MAX_METADATA_READ.toLong()).toInt()
            for (i in 0 until toRead) {
                val key = readString(stream, capture = true) ?: break
                val type = readIntLE(stream)
                when {
                    key == "general.architecture" && type == T_STRING -> {
                        arch = readString(stream, capture = true).orEmpty().ifBlank { "unknown" }
                    }
                    key == "general.name" && type == T_STRING -> {
                        modelName = readString(stream, capture = true).orEmpty()
                    }
                    key == "general.file_type" && (type == T_UINT32 || type == T_INT32) -> {
                        fileTypeCode = readIntLE(stream)
                    }
                    key.endsWith(".context_length") && (type == T_UINT32 || type == T_INT32) -> {
                        contextLen = readIntLE(stream)
                    }
                    key.endsWith(".embedding_length") && (type == T_UINT32 || type == T_INT32) -> {
                        embeddingLen = readIntLE(stream)
                    }
                    else -> {
                        if (!skipValue(stream, type)) break
                    }
                }
            }

            GgufHeaderInfo(
                fileName = fileName,
                fileSizeBytes = fileSizeBytes,
                isValidGguf = true,
                version = version,
                tensorCount = tensorCount,
                metadataKvCount = kvCount,
                architecture = arch,
                modelName = modelName.ifBlank { fileName.removeSuffix(".gguf") },
                contextLength = contextLen,
                embeddingLength = embeddingLen,
                fileTypeLabel = fileTypeToLabel(fileTypeCode, fileName)
            )
        } catch (_: EOFException) {
            GgufHeaderInfo(
                fileName = fileName,
                fileSizeBytes = fileSizeBytes,
                isValidGguf = false,
                errorMessage = "File ended unexpectedly while reading GGUF header."
            )
        } catch (e: Exception) {
            GgufHeaderInfo(
                fileName = fileName,
                fileSizeBytes = fileSizeBytes,
                isValidGguf = false,
                errorMessage = e.localizedMessage ?: "Could not read GGUF header."
            )
        }
    }

    private fun fileTypeToLabel(code: Int, fileName: String): String {
        val fromCode = when (code) {
            0 -> "F32"
            1 -> "F16"
            2 -> "Q4_0"
            3 -> "Q4_1"
            7 -> "Q8_0"
            8 -> "Q5_0"
            9 -> "Q5_1"
            10 -> "Q2_K"
            11 -> "Q3_K_S"
            12 -> "Q3_K_M"
            13 -> "Q3_K_L"
            14 -> "Q4_K_S"
            15 -> "Q4_K_M"
            16 -> "Q5_K_S"
            17 -> "Q5_K_M"
            18 -> "Q6_K"
            else -> null
        }
        if (fromCode != null) return fromCode
        val upper = fileName.uppercase(Locale.getDefault())
        return Regex("""Q[2-8]_[01K](?:_[SML])?|F16|F32|IQ[1-4]_[A-Z]+""").find(upper)?.value ?: "Quantized"
    }

    private fun readFully(stream: InputStream, count: Int): ByteArray {
        val buf = ByteArray(count)
        var offset = 0
        while (offset < count) {
            val n = stream.read(buf, offset, count - offset)
            if (n < 0) throw EOFException()
            offset += n
        }
        return buf
    }

    private fun skipExact(stream: InputStream, count: Long) {
        var remaining = count
        val scratch = ByteArray(2048)
        while (remaining > 0L) {
            val toRead = minOf(remaining, scratch.size.toLong()).toInt()
            val n = stream.read(scratch, 0, toRead)
            if (n < 0) throw EOFException()
            remaining -= n
        }
    }

    private fun readIntLE(stream: InputStream): Int {
        val b = readFully(stream, 4)
        return (b[0].toInt() and 0xFF) or
            ((b[1].toInt() and 0xFF) shl 8) or
            ((b[2].toInt() and 0xFF) shl 16) or
            ((b[3].toInt() and 0xFF) shl 24)
    }

    private fun readLongLE(stream: InputStream): Long {
        val b = readFully(stream, 8)
        var res = 0L
        for (i in 0 until 8) {
            res = res or ((b[i].toLong() and 0xFFL) shl (i * 8))
        }
        return res
    }

    private fun readString(stream: InputStream, capture: Boolean): String? {
        val len = readLongLE(stream)
        if (len < 0L || len > 16L * 1024L * 1024L) return null
        return if (capture && len <= MAX_STRING_BYTES) {
            String(readFully(stream, len.toInt()), Charsets.UTF_8)
        } else {
            skipExact(stream, len)
            if (capture) "" else null
        }
    }

    private fun skipValue(stream: InputStream, type: Int): Boolean {
        return when (type) {
            T_UINT8, T_INT8, T_BOOL -> { skipExact(stream, 1); true }
            T_UINT16, T_INT16 -> { skipExact(stream, 2); true }
            T_UINT32, T_INT32, T_FLOAT32 -> { skipExact(stream, 4); true }
            T_UINT64, T_INT64, T_FLOAT64 -> { skipExact(stream, 8); true }
            T_STRING -> readString(stream, capture = false) != null
            T_ARRAY -> {
                val elemType = readIntLE(stream)
                val count = readLongLE(stream)
                if (count < 0L || count > 2_000_000L) return false
                when (elemType) {
                    T_UINT8, T_INT8, T_BOOL -> skipExact(stream, count)
                    T_UINT16, T_INT16 -> skipExact(stream, count * 2L)
                    T_UINT32, T_INT32, T_FLOAT32 -> skipExact(stream, count * 4L)
                    T_UINT64, T_INT64, T_FLOAT64 -> skipExact(stream, count * 8L)
                    else -> {
                        if (count > MAX_ARRAY_SKIP) return false
                        repeat(count.toInt()) {
                            if (!skipValue(stream, elemType)) return false
                        }
                    }
                }
                true
            }
            else -> false
        }
    }
}
