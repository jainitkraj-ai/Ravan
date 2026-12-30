package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.core.EncryptedVaultHelper
import com.example.core.RavanLanguage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.ravanPrefsStore by preferencesDataStore(name = "ravan_settings")

data class RavanSettingsState(
    val userName: String = "Raj",
    val userSubtitle: String = "Creator • Explorer",
    val safeModeEnabled: Boolean = true,
    val onlineModeEnabled: Boolean = false,
    val saveOwnChats: Boolean = true,
    val learnFromVisibleChats: Boolean = false,
    val wakeListeningEnabled: Boolean = true,
    val wakePhrase: String = "hey dude",
    val lockScreenCallsEnabled: Boolean = false,
    val theftModeEnabled: Boolean = false,
    val theftPhrase: String = "",
    val fingerprintLockEnabled: Boolean = true,
    val language: RavanLanguage = RavanLanguage.AUTO,
    val voiceAutoSpeak: Boolean = true,
    val watchOnlyDefault: Boolean = false,
    val chatPermissionsGranted: String = "",
    val panelWidthFraction: Float = 0.94f,
    val panelHeightDp: Int = 275,
    val overlayPanelEnabled: Boolean = false,
    val pinnedThreadIds: Set<Long> = emptySet(),
    val ggufModelUri: String = "",
    val ggufModelName: String = "",
    val ggufModelFileName: String = "",
    val ggufModelSizeBytes: Long = 0L,
    val ggufModelArch: String = "",
    val ggufModelQuant: String = "",
    val ggufModelContextLen: Int = 0,
    val ggufModelVersion: Int = 0,
    val ggufModelTensorCount: Long = 0L,
    val arjunAutoSaveSummaries: Boolean = false,
    val lowRamModeEnabled: Boolean = true
)

class RavanPreferences(private val context: Context) {
    private object Keys {
        val USER_NAME = stringPreferencesKey("user_name")
        val USER_SUBTITLE = stringPreferencesKey("user_subtitle")
        val SAFE_MODE = booleanPreferencesKey("safe_mode")
        val ONLINE_MODE = booleanPreferencesKey("online_mode")
        val SAVE_CHATS = booleanPreferencesKey("save_chats")
        val LEARN_VISIBLE = booleanPreferencesKey("learn_visible_chats")
        val WAKE_ENABLED = booleanPreferencesKey("wake_listening_enabled")
        val WAKE_PHRASE = stringPreferencesKey("wake_phrase")
        val LOCK_CALLS = booleanPreferencesKey("lock_screen_calls")
        val THEFT_ENABLED = booleanPreferencesKey("theft_mode_enabled")
        val THEFT_PHRASE = stringPreferencesKey("theft_phrase")
        val FINGERPRINT_LOCK = booleanPreferencesKey("fingerprint_lock")
        val LANGUAGE = stringPreferencesKey("language_mode")
        val VOICE_AUTO_SPEAK = booleanPreferencesKey("voice_auto_speak")
        val WATCH_ONLY_DEFAULT = booleanPreferencesKey("watch_only_default")
        val CHAT_PERMS = stringPreferencesKey("chat_permissions")
        val PANEL_WIDTH_FRACTION = floatPreferencesKey("panel_width_fraction")
        val PANEL_HEIGHT_DP = intPreferencesKey("panel_height_dp")
        val OVERLAY_PANEL_ENABLED = booleanPreferencesKey("overlay_panel_enabled")
        val PINNED_THREAD_IDS = stringSetPreferencesKey("pinned_thread_ids")
        val GGUF_URI = stringPreferencesKey("gguf_model_uri")
        val GGUF_NAME = stringPreferencesKey("gguf_model_name")
        val GGUF_FILE_NAME = stringPreferencesKey("gguf_model_file_name")
        val GGUF_SIZE = longPreferencesKey("gguf_model_size_bytes")
        val GGUF_ARCH = stringPreferencesKey("gguf_model_arch")
        val GGUF_QUANT = stringPreferencesKey("gguf_model_quant")
        val GGUF_CTX = intPreferencesKey("gguf_model_context_len")
        val GGUF_VER = intPreferencesKey("gguf_model_version")
        val GGUF_TENSORS = longPreferencesKey("gguf_model_tensor_count")
        val ARJUN_AUTO_SAVE = booleanPreferencesKey("arjun_auto_save_summaries")
        val LOW_RAM_MODE = booleanPreferencesKey("low_ram_mode_enabled")
    }

    val settingsFlow: Flow<RavanSettingsState> = context.ravanPrefsStore.data.map { prefs ->
        val langName = prefs[Keys.LANGUAGE] ?: RavanLanguage.AUTO.name
        val lang = RavanLanguage.entries.find { it.name == langName } ?: RavanLanguage.AUTO
        RavanSettingsState(
            userName = prefs[Keys.USER_NAME] ?: "Raj",
            userSubtitle = prefs[Keys.USER_SUBTITLE] ?: "Creator • Explorer",
            safeModeEnabled = prefs[Keys.SAFE_MODE] ?: true,
            onlineModeEnabled = prefs[Keys.ONLINE_MODE] ?: false,
            saveOwnChats = prefs[Keys.SAVE_CHATS] ?: true,
            learnFromVisibleChats = prefs[Keys.LEARN_VISIBLE] ?: false,
            wakeListeningEnabled = prefs[Keys.WAKE_ENABLED] ?: true,
            wakePhrase = prefs[Keys.WAKE_PHRASE] ?: "hey dude",
            lockScreenCallsEnabled = prefs[Keys.LOCK_CALLS] ?: false,
            theftModeEnabled = prefs[Keys.THEFT_ENABLED] ?: false,
            theftPhrase = prefs[Keys.THEFT_PHRASE]?.let { stored ->
                if (stored.isBlank()) "" else EncryptedVaultHelper.decryptStrict(stored).getOrDefault("")
            } ?: "",
            fingerprintLockEnabled = prefs[Keys.FINGERPRINT_LOCK] ?: true,
            language = lang,
            voiceAutoSpeak = prefs[Keys.VOICE_AUTO_SPEAK] ?: true,
            watchOnlyDefault = prefs[Keys.WATCH_ONLY_DEFAULT] ?: false,
            chatPermissionsGranted = prefs[Keys.CHAT_PERMS] ?: "",
            panelWidthFraction = (prefs[Keys.PANEL_WIDTH_FRACTION] ?: 0.94f).coerceIn(0.68f, 1.0f),
            panelHeightDp = (prefs[Keys.PANEL_HEIGHT_DP] ?: 275).coerceIn(200, 620),
            overlayPanelEnabled = prefs[Keys.OVERLAY_PANEL_ENABLED] ?: false,
            pinnedThreadIds = prefs[Keys.PINNED_THREAD_IDS]?.mapNotNull { it.toLongOrNull() }?.toSet() ?: emptySet(),
            ggufModelUri = prefs[Keys.GGUF_URI] ?: "",
            ggufModelName = prefs[Keys.GGUF_NAME] ?: "",
            ggufModelFileName = prefs[Keys.GGUF_FILE_NAME] ?: "",
            ggufModelSizeBytes = prefs[Keys.GGUF_SIZE] ?: 0L,
            ggufModelArch = prefs[Keys.GGUF_ARCH] ?: "",
            ggufModelQuant = prefs[Keys.GGUF_QUANT] ?: "",
            ggufModelContextLen = prefs[Keys.GGUF_CTX] ?: 0,
            ggufModelVersion = prefs[Keys.GGUF_VER] ?: 0,
            ggufModelTensorCount = prefs[Keys.GGUF_TENSORS] ?: 0L,
            arjunAutoSaveSummaries = prefs[Keys.ARJUN_AUTO_SAVE] ?: false,
            lowRamModeEnabled = prefs[Keys.LOW_RAM_MODE] ?: true
        )
    }

    suspend fun updateProfile(name: String, subtitle: String) {
        context.ravanPrefsStore.edit {
            it[Keys.USER_NAME] = name.trim().ifBlank { "Raj" }
            it[Keys.USER_SUBTITLE] = subtitle.trim().ifBlank { "Creator • Explorer" }
        }
    }

    suspend fun setSafeMode(enabled: Boolean) {
        context.ravanPrefsStore.edit {
            it[Keys.SAFE_MODE] = enabled
            if (enabled) {
                it[Keys.ONLINE_MODE] = false
                it[Keys.LEARN_VISIBLE] = false
                it[Keys.LOCK_CALLS] = false
            }
        }
    }

    suspend fun setOnlineMode(enabled: Boolean) {
        context.ravanPrefsStore.edit {
            it[Keys.ONLINE_MODE] = enabled
            if (enabled) it[Keys.SAFE_MODE] = false
        }
    }

    suspend fun setSaveOwnChats(enabled: Boolean) {
        context.ravanPrefsStore.edit { it[Keys.SAVE_CHATS] = enabled }
    }

    suspend fun setLearnFromVisibleChats(enabled: Boolean) {
        context.ravanPrefsStore.edit {
            it[Keys.LEARN_VISIBLE] = enabled
            if (enabled) it[Keys.SAFE_MODE] = false
        }
    }

    suspend fun setWakeListening(enabled: Boolean) {
        context.ravanPrefsStore.edit { it[Keys.WAKE_ENABLED] = enabled }
    }

    suspend fun setWakePhrase(phrase: String) {
        context.ravanPrefsStore.edit {
            it[Keys.WAKE_PHRASE] = phrase.trim().lowercase().ifBlank { "hey dude" }
        }
    }

    suspend fun setLockScreenCalls(enabled: Boolean) {
        context.ravanPrefsStore.edit {
            it[Keys.LOCK_CALLS] = enabled
            if (enabled) it[Keys.SAFE_MODE] = false
        }
    }

    suspend fun setTheftMode(enabled: Boolean, phrase: String? = null) {
        val encryptedPhrase = phrase?.trim()?.lowercase()?.let { clean ->
            if (clean.isEmpty()) "" else EncryptedVaultHelper.encrypt(clean)
        }
        context.ravanPrefsStore.edit {
            it[Keys.THEFT_ENABLED] = enabled
            if (encryptedPhrase != null) it[Keys.THEFT_PHRASE] = encryptedPhrase
        }
    }

    suspend fun setFingerprintLock(enabled: Boolean) {
        context.ravanPrefsStore.edit { it[Keys.FINGERPRINT_LOCK] = enabled }
    }

    suspend fun setLanguage(language: RavanLanguage) {
        context.ravanPrefsStore.edit { it[Keys.LANGUAGE] = language.name }
    }

    suspend fun setVoiceAutoSpeak(enabled: Boolean) {
        context.ravanPrefsStore.edit { it[Keys.VOICE_AUTO_SPEAK] = enabled }
    }

    suspend fun setChatPermissionNote(note: String) {
        context.ravanPrefsStore.edit { it[Keys.CHAT_PERMS] = note }
    }

    suspend fun setPanelSize(widthFraction: Float, heightDp: Int) {
        context.ravanPrefsStore.edit {
            it[Keys.PANEL_WIDTH_FRACTION] = widthFraction.coerceIn(0.68f, 1.0f)
            it[Keys.PANEL_HEIGHT_DP] = heightDp.coerceIn(200, 620)
        }
    }

    suspend fun setOverlayPanelEnabled(enabled: Boolean) {
        context.ravanPrefsStore.edit { it[Keys.OVERLAY_PANEL_ENABLED] = enabled }
    }

    suspend fun togglePinThread(threadId: Long): Boolean {
        var nowPinned = false
        context.ravanPrefsStore.edit { prefs ->
            val current = prefs[Keys.PINNED_THREAD_IDS]?.toMutableSet() ?: mutableSetOf()
            val key = threadId.toString()
            if (current.contains(key)) {
                current.remove(key)
                nowPinned = false
            } else {
                current.add(key)
                nowPinned = true
            }
            prefs[Keys.PINNED_THREAD_IDS] = current
        }
        return nowPinned
    }

    suspend fun unpinThread(threadId: Long) {
        context.ravanPrefsStore.edit { prefs ->
            val current = prefs[Keys.PINNED_THREAD_IDS]?.toMutableSet() ?: return@edit
            if (current.remove(threadId.toString())) {
                prefs[Keys.PINNED_THREAD_IDS] = current
            }
        }
    }

    suspend fun clearPinnedThreads() {
        context.ravanPrefsStore.edit { prefs ->
            prefs.remove(Keys.PINNED_THREAD_IDS)
        }
    }

    suspend fun saveGgufModel(
        uri: String,
        modelName: String,
        fileName: String,
        sizeBytes: Long,
        arch: String,
        quant: String,
        contextLen: Int,
        version: Int,
        tensorCount: Long
    ) {
        context.ravanPrefsStore.edit {
            it[Keys.GGUF_URI] = uri
            it[Keys.GGUF_NAME] = modelName
            it[Keys.GGUF_FILE_NAME] = fileName
            it[Keys.GGUF_SIZE] = sizeBytes
            it[Keys.GGUF_ARCH] = arch
            it[Keys.GGUF_QUANT] = quant
            it[Keys.GGUF_CTX] = contextLen
            it[Keys.GGUF_VER] = version
            it[Keys.GGUF_TENSORS] = tensorCount
        }
    }

    suspend fun clearGgufModel() {
        context.ravanPrefsStore.edit {
            it.remove(Keys.GGUF_URI)
            it.remove(Keys.GGUF_NAME)
            it.remove(Keys.GGUF_FILE_NAME)
            it.remove(Keys.GGUF_SIZE)
            it.remove(Keys.GGUF_ARCH)
            it.remove(Keys.GGUF_QUANT)
            it.remove(Keys.GGUF_CTX)
            it.remove(Keys.GGUF_VER)
            it.remove(Keys.GGUF_TENSORS)
        }
    }

    suspend fun setArjunAutoSaveSummaries(enabled: Boolean) {
        context.ravanPrefsStore.edit { it[Keys.ARJUN_AUTO_SAVE] = enabled }
    }

    suspend fun setLowRamMode(enabled: Boolean) {
        context.ravanPrefsStore.edit { it[Keys.LOW_RAM_MODE] = enabled }
    }
}
