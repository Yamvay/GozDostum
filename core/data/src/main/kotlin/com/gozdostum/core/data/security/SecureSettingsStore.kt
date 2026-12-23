package com.gozdostum.core.data.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton

data class UserSettings(
    val speechRate: Float = 1.05f,
    val hapticsEnabled: Boolean = true,
    val hapticIntensity: Float = 1.0f,
    val autoTorchOnDark: Boolean = true,
    val volumeSosEnabled: Boolean = true,
    val hasCloudCredential: Boolean = false,
    val brokerUrl: String = "",
    val liveModelName: String = "gemini-3.8-live",
    val multimodalModelName: String = "gemini-4-hydrogen"
)

/**
 * Stores user credentials (Gemini API key or Ephemeral Token Broker auth) using
 * hardware-backed Android Keystore AES-256-GCM encryption. Never stores plaintext secrets.
 */
@Singleton
class SecureSettingsStore @Inject constructor(
    @ApplicationContext context: Context
) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(loadSettings())
    val settings: StateFlow<UserSettings> = _settings.asStateFlow()

    private fun loadSettings(): UserSettings = UserSettings(
        speechRate = prefs.getFloat(KEY_SPEECH_RATE, 1.05f),
        hapticsEnabled = prefs.getBoolean(KEY_HAPTICS_ENABLED, true),
        hapticIntensity = prefs.getFloat(KEY_HAPTIC_INTENSITY, 1.0f),
        autoTorchOnDark = prefs.getBoolean(KEY_AUTO_TORCH, true),
        volumeSosEnabled = prefs.getBoolean(KEY_VOLUME_SOS, true),
        hasCloudCredential = !prefs.getString(KEY_API_KEY_ENC, null).isNullOrBlank() ||
            !prefs.getString(KEY_BROKER_URL, null).isNullOrBlank(),
        brokerUrl = prefs.getString(KEY_BROKER_URL, "").orEmpty(),
        liveModelName = prefs.getString(KEY_LIVE_MODEL, "gemini-3.8-live").orEmpty(),
        multimodalModelName = prefs.getString(KEY_MULTIMODAL_MODEL, "gemini-4-hydrogen").orEmpty()
    )

    fun saveApiKey(rawKey: String) {
        val trimmed = rawKey.trim()
        if (trimmed.isEmpty()) {
            prefs.edit().remove(KEY_API_KEY_ENC).apply()
        } else {
            val encrypted = encrypt(trimmed)
            prefs.edit().putString(KEY_API_KEY_ENC, encrypted).apply()
        }
        _settings.value = loadSettings()
    }

    fun getApiKey(): String? {
        val blob = prefs.getString(KEY_API_KEY_ENC, null) ?: return null
        return runCatching { decrypt(blob) }.getOrNull()?.takeIf { it.isNotBlank() }
    }

    fun saveBrokerUrl(url: String) {
        val trimmed = url.trim()
        prefs.edit().putString(KEY_BROKER_URL, trimmed).apply()
        _settings.value = loadSettings()
    }

    fun updateSpeechRate(rate: Float) {
        prefs.edit().putFloat(KEY_SPEECH_RATE, rate.coerceIn(0.6f, 2.0f)).apply()
        _settings.value = loadSettings()
    }

    fun updateHaptics(enabled: Boolean, intensity: Float = _settings.value.hapticIntensity) {
        prefs.edit()
            .putBoolean(KEY_HAPTICS_ENABLED, enabled)
            .putFloat(KEY_HAPTIC_INTENSITY, intensity.coerceIn(0.3f, 1.0f))
            .apply()
        _settings.value = loadSettings()
    }

    fun updateAutoTorch(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_TORCH, enabled).apply()
        _settings.value = loadSettings()
    }

    fun updateVolumeSos(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_VOLUME_SOS, enabled).apply()
        _settings.value = loadSettings()
    }

    private fun getOrCreateKey(): SecretKey {
        val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = ks.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    private fun encrypt(plainText: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val iv = cipher.iv
        val encrypted = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
        val combined = ByteArray(iv.size + encrypted.size)
        System.arraycopy(iv, 0, combined, 0, iv.size)
        System.arraycopy(encrypted, 0, combined, iv.size, encrypted.size)
        return Base64.encodeToString(combined, Base64.NO_WRAP)
    }

    private fun decrypt(encoded: String): String {
        val combined = Base64.decode(encoded, Base64.NO_WRAP)
        require(combined.size > GCM_IV_LENGTH) { "Encrypted payload corrupted" }
        val iv = combined.copyOfRange(0, GCM_IV_LENGTH)
        val ciphertext = combined.copyOfRange(GCM_IV_LENGTH, combined.size)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
        return String(cipher.doFinal(ciphertext), Charsets.UTF_8)
    }

    companion object {
        private const val PREFS_NAME = "gozdostum_secure_prefs"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "gozdostum_aes_gcm_key_v1"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_IV_LENGTH = 12
        private const val GCM_TAG_BITS = 128

        private const val KEY_API_KEY_ENC = "gemini_api_key_enc"
        private const val KEY_BROKER_URL = "ephemeral_broker_url"
        private const val KEY_SPEECH_RATE = "speech_rate"
        private const val KEY_HAPTICS_ENABLED = "haptics_enabled"
        private const val KEY_HAPTIC_INTENSITY = "haptic_intensity"
        private const val KEY_AUTO_TORCH = "auto_torch_dark"
        private const val KEY_VOLUME_SOS = "volume_sos_enabled"
        private const val KEY_LIVE_MODEL = "live_model"
        private const val KEY_MULTIMODAL_MODEL = "multimodal_model"
    }
}
