package com.example.data.local.preferences

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.nio.ByteBuffer
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Manages user-configured preferences including AI backend URLs
 * and audio settings with persistent on-device SharedPreferences storage.
 */
class UserPreferencesManager(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val _interfaceScale = MutableStateFlow(
        InterfaceScale.fromPreference(prefs.getString(KEY_INTERFACE_SCALE, null))
    )
    val interfaceScale: StateFlow<InterfaceScale> = _interfaceScale.asStateFlow()
    private val _batterySaverEnabled =
        MutableStateFlow(prefs.getBoolean(KEY_BATTERY_SAVER_ENABLED, false))
    val batterySaverEnabled: StateFlow<Boolean> = _batterySaverEnabled.asStateFlow()
    private val _animationMode = MutableStateFlow(
        AppAnimationMode.fromPreference(prefs.getString(KEY_ANIMATION_MODE, null))
    )
    val animationMode: StateFlow<AppAnimationMode> = _animationMode.asStateFlow()

    companion object {
        private const val PREFS_NAME = "echonotes_user_prefs"
        private const val KEY_QWEN_BASE_URL = "qwen_base_url"
        private const val KEY_ADDIS_BASE_URL = "addis_base_url"
        private const val KEY_CUSTOM_DEEPGRAM_API_KEY = "custom_deepgram_api_key"
        private const val KEY_LIVE_CAPTION_PROVIDER = "live_caption_provider"
        private const val DEEPGRAM_KEY_ALIAS = "echonotes_deepgram_key"

        private const val KEY_SUBTITLE_LANGUAGE = "subtitle_language"
        private const val KEY_TRANSLATION_ENABLED = "translation_enabled"
        private const val KEY_TRANSLATION_LANGUAGE = "translation_language"
        private const val KEY_SUBTITLE_TEXT_SIZE = "subtitle_text_size"
        private const val KEY_SUBTITLE_POSITION = "subtitle_position"
        private const val KEY_RECORDING_COUNTDOWN = "recording_countdown"
        private const val KEY_INTERFACE_SCALE = "interface_scale"
        private const val KEY_BATTERY_SAVER_ENABLED = "battery_saver_enabled"
        private const val KEY_ANIMATION_MODE = "animation_mode"
        private const val KEY_OFFLINE_WHISPER_MODEL = "offline_whisper_model"
        private const val KEY_TRANSCRIPTION_LANGUAGE = "transcription_language"
        private const val KEY_TRANSCRIPTION_MODEL = "transcription_model"
        private const val KEY_TRANSCRIPTION_MODE = "transcription_mode"
        private const val KEY_INSTALLED_TRANSCRIPTION_MODELS = "installed_transcription_models"
        private const val KEY_INSTALLED_TRANSCRIPTION_MODEL_INFO = "installed_transcription_model_info"
        private val SUPPORTED_TRANSCRIPTION_LANGUAGES = setOf(
            "am", "om", "ti", "sid", "wal", "en", "fr", "es", "de", "it", "pt", "ru",
            "zh", "ja", "ko", "ar", "hi", "sw", "tr", "nl", "pl", "uk", "vi", "id",
            "bn", "fa", "he", "el", "sv", "no", "da", "fi", "ca", "cs", "ro", "hu",
            "ta", "th", "hr", "bg", "ms", "af", "oc", "ka", "be", "tg", "sd", "gu",
            "yi", "lo", "uz", "fo", "ht", "ps", "tk", "nn", "mt", "sa", "lb", "my",
            "bo", "tl", "mg", "as", "tt", "haw", "ln", "ha", "ba", "jw", "su", "mi",
            "ml", "cy", "sk", "te", "br", "eu", "is", "hy", "ne", "mn", "bs", "kk",
            "sq", "gl", "mr", "pa", "si", "km", "sn", "yo", "so", "kn", "et", "mk",
            "lt", "lv", "sr", "az", "sl"
        )
        private val SUPPORTED_TRANSCRIPTION_MODELS =
            setOf("automatic", "addis-scribe", "whisper-tiny", "shook-tiny-amharic")

        @Volatile
        private var instance: UserPreferencesManager? = null

        fun getInstance(context: Context): UserPreferencesManager {
            return instance ?: synchronized(this) {
                instance ?: UserPreferencesManager(context).also { instance = it }
            }
        }
    }

    /** Qwen3 OpenAI-compatible backend URL, e.g. http://10.0.2.2:8000/ */
    fun getQwenBaseUrl(): String = normalizeBaseUrl(prefs.getString(KEY_QWEN_BASE_URL, "") ?: "")

    fun setQwenBaseUrl(url: String) {
        prefs.edit().putString(KEY_QWEN_BASE_URL, normalizeBaseUrl(url)).apply()
    }

    /** Addis Scribe backend URL, e.g. http://10.0.2.2:8001/ */
    fun getAddisBaseUrl(): String = normalizeBaseUrl(prefs.getString(KEY_ADDIS_BASE_URL, "") ?: "")

    fun setAddisBaseUrl(url: String) {
        prefs.edit().putString(KEY_ADDIS_BASE_URL, normalizeBaseUrl(url)).apply()
    }

    private fun normalizeBaseUrl(value: String): String {
        val clean = value.trim()
        if (clean.isBlank()) return ""
        require(clean.startsWith("http://") || clean.startsWith("https://")) {
            "Backend URL must start with http:// or https://"
        }
        return if (clean.endsWith("/")) clean else "$clean/"
    }

    fun getCustomDeepgramApiKey(): String {
        val encrypted = prefs.getString(KEY_CUSTOM_DEEPGRAM_API_KEY, null) ?: return ""
        return try {
            val payload = Base64.decode(encrypted, Base64.NO_WRAP)
            val buffer = ByteBuffer.wrap(payload)
            val ivSize = buffer.int
            require(ivSize in 12..buffer.remaining()) { "Invalid encrypted Deepgram key." }
            val iv = ByteArray(ivSize).also(buffer::get)
            val ciphertext = ByteArray(buffer.remaining()).also(buffer::get)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateDeepgramKey(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(ciphertext), Charsets.UTF_8)
        } catch (e: Exception) {
            throw IllegalStateException("Could not decrypt the saved Deepgram API key.", e)
        }
    }

    fun setCustomDeepgramApiKey(apiKey: String) {
        val sanitized = apiKey.trim().trim('"', '\'')
        if (sanitized.isBlank()) {
            clearCustomDeepgramApiKey()
            return
        }
        try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateDeepgramKey())
            val ciphertext = cipher.doFinal(sanitized.toByteArray(Charsets.UTF_8))
            val payload = ByteBuffer.allocate(Int.SIZE_BYTES + cipher.iv.size + ciphertext.size)
                .putInt(cipher.iv.size)
                .put(cipher.iv)
                .put(ciphertext)
                .array()
            prefs.edit()
                .putString(KEY_CUSTOM_DEEPGRAM_API_KEY, Base64.encodeToString(payload, Base64.NO_WRAP))
                .apply()
        } catch (e: Exception) {
            throw IllegalStateException("Could not securely save the Deepgram API key.", e)
        }
    }

    fun clearCustomDeepgramApiKey() {
        prefs.edit().remove(KEY_CUSTOM_DEEPGRAM_API_KEY).apply()
    }

    fun hasCustomDeepgramApiKey(): Boolean = getCustomDeepgramApiKey().isNotEmpty()

    fun getLiveCaptionProvider(): String =
        when (prefs.getString(KEY_LIVE_CAPTION_PROVIDER, "addis") ?: "addis") {
            "gemini", "addis" -> "addis" // migrate the old live-caption provider preference
            "deepgram" -> "deepgram"
            else -> "addis"
        }

    fun setLiveCaptionProvider(provider: String) {
        require(provider in setOf("addis", "deepgram")) { "Unsupported live caption provider: $provider" }
        prefs.edit().putString(KEY_LIVE_CAPTION_PROVIDER, provider).apply()
    }

    private fun getOrCreateDeepgramKey(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (keyStore.getKey(DEEPGRAM_KEY_ALIAS, null) as? SecretKey)?.let { return it }

        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        keyGenerator.init(
            KeyGenParameterSpec.Builder(
                DEEPGRAM_KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build()
        )
        return keyGenerator.generateKey()
    }

    fun getSubtitleLanguage(): String = prefs.getString(KEY_SUBTITLE_LANGUAGE, "auto") ?: "auto"

    fun setSubtitleLanguage(language: String) {
        require(language in setOf("auto", "en", "am", "om")) { "Unsupported subtitle language: $language" }
        prefs.edit().putString(KEY_SUBTITLE_LANGUAGE, language).apply()
    }

    fun isLiveTranslationEnabled(): Boolean = prefs.getBoolean(KEY_TRANSLATION_ENABLED, false)

    fun setLiveTranslationEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_TRANSLATION_ENABLED, enabled).apply()
    }

    fun getTranslationLanguage(): String = prefs.getString(KEY_TRANSLATION_LANGUAGE, "en") ?: "en"

    fun setTranslationLanguage(language: String) {
        require(language in setOf("en", "am", "om")) { "Unsupported translation language: $language" }
        prefs.edit().putString(KEY_TRANSLATION_LANGUAGE, language).apply()
    }

    fun getTranscriptionLanguage(): String =
        prefs.getString(KEY_TRANSCRIPTION_LANGUAGE, "en") ?: "en"

    fun setTranscriptionLanguage(language: String) {
        require(language in SUPPORTED_TRANSCRIPTION_LANGUAGES) {
            "Unsupported transcription language: $language"
        }
        prefs.edit().putString(KEY_TRANSCRIPTION_LANGUAGE, language).apply()
    }

    fun getTranscriptionModel(): String =
        prefs.getString(KEY_TRANSCRIPTION_MODEL, "automatic") ?: "automatic"

    fun setTranscriptionModel(modelId: String) {
        require(modelId in SUPPORTED_TRANSCRIPTION_MODELS) {
            "Unsupported transcription model: $modelId"
        }
        prefs.edit().putString(KEY_TRANSCRIPTION_MODEL, modelId).apply()
    }

    fun getTranscriptionMode(): String =
        prefs.getString(KEY_TRANSCRIPTION_MODE, "automatic") ?: "automatic"

    fun setTranscriptionMode(mode: String) {
        require(mode in setOf("automatic", "online", "offline")) {
            "Unsupported transcription mode: $mode"
        }
        prefs.edit().putString(KEY_TRANSCRIPTION_MODE, mode).apply()
    }

    fun getInstalledTranscriptionModels(): Set<String> =
        prefs.getStringSet(KEY_INSTALLED_TRANSCRIPTION_MODELS, emptySet())?.toSet() ?: emptySet()

    fun getInstalledTranscriptionModelInfo(): Map<String, String> {
        val json = org.json.JSONObject(
            prefs.getString(KEY_INSTALLED_TRANSCRIPTION_MODEL_INFO, "{}") ?: "{}"
        )
        return json.keys().asSequence().associateWith { json.optString(it) }
    }

    fun setTranscriptionModelInstalled(
        modelId: String,
        installed: Boolean,
        modelInfo: String? = null
    ) {
        require(modelId in SUPPORTED_TRANSCRIPTION_MODELS) {
            "Unsupported transcription model: $modelId"
        }
        val models = getInstalledTranscriptionModels().toMutableSet()
        if (installed) models.add(modelId) else models.remove(modelId)
        val info = org.json.JSONObject().apply {
            getInstalledTranscriptionModelInfo().forEach { (id, value) -> put(id, value) }
            if (installed && modelInfo != null) put(modelId, modelInfo) else remove(modelId)
        }
        prefs.edit()
            .putStringSet(KEY_INSTALLED_TRANSCRIPTION_MODELS, models)
            .putString(KEY_INSTALLED_TRANSCRIPTION_MODEL_INFO, info.toString())
            .apply()
    }

    fun getSubtitleTextSizeSp(): Float = prefs.getFloat(KEY_SUBTITLE_TEXT_SIZE, 22f).coerceIn(16f, 36f)

    fun setSubtitleTextSizeSp(sizeSp: Float) {
        require(sizeSp in 16f..36f) { "Subtitle text size must be between 16 and 36 sp." }
        prefs.edit().putFloat(KEY_SUBTITLE_TEXT_SIZE, sizeSp).apply()
    }

    fun getSubtitlePosition(): String = prefs.getString(KEY_SUBTITLE_POSITION, "bottom") ?: "bottom"

    fun setSubtitlePosition(position: String) {
        require(position in setOf("top", "bottom")) { "Unsupported subtitle position: $position" }
        prefs.edit().putString(KEY_SUBTITLE_POSITION, position).apply()
    }

    fun getRecordingCountdown(): Int = prefs.getInt(KEY_RECORDING_COUNTDOWN, 0)

    fun setRecordingCountdown(seconds: Int) {
        require(seconds in setOf(0, 3, 5, 10)) { "Invalid recording countdown seconds: $seconds" }
        prefs.edit().putInt(KEY_RECORDING_COUNTDOWN, seconds).apply()
    }

    fun setInterfaceScale(scale: InterfaceScale) {
        prefs.edit().putString(KEY_INTERFACE_SCALE, scale.preferenceValue).apply()
        _interfaceScale.value = scale
    }

    fun setBatterySaverEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_BATTERY_SAVER_ENABLED, enabled).apply()
        _batterySaverEnabled.value = enabled
    }

    fun setAnimationMode(mode: AppAnimationMode) {
        prefs.edit().putString(KEY_ANIMATION_MODE, mode.preferenceValue).apply()
        _animationMode.value = mode
    }
    fun getOfflineWhisperModel(): String =
        prefs.getString(KEY_OFFLINE_WHISPER_MODEL, "whisper-base") ?: "whisper-base"

    fun setOfflineWhisperModel(modelId: String) {
        prefs.edit().putString(KEY_OFFLINE_WHISPER_MODEL, modelId).apply()
    }
}
