package com.altis.data.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.altis.domain.AiConfig
import com.altis.domain.AiProvider
import java.security.GeneralSecurityException
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class SecureKeyStore(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun readActiveProvider(): AiProvider =
        AiProvider.fromId(prefs.getString(PREF_ACTIVE_PROVIDER, AiProvider.GEMINI.id))

    fun readConfig(provider: AiProvider = readActiveProvider()): AiConfig {
        val savedModel = prefs.getString(modelPrefKey(provider), null)
            ?.takeIf { it.isNotBlank() }
            ?: provider.defaultModel
        val savedEndpoint = prefs.getString(endpointPrefKey(provider), null)
            ?.takeIf { it.isNotBlank() }
            ?: provider.defaultEndpoint
        return AiConfig(
            provider = provider,
            model = savedModel,
            customEndpoint = savedEndpoint
        )
    }

    fun saveConfig(config: AiConfig) {
        prefs.edit()
            .putString(PREF_ACTIVE_PROVIDER, config.provider.id)
            .putString(modelPrefKey(config.provider), config.resolvedModel)
            .putString(endpointPrefKey(config.provider), config.resolvedEndpoint)
            .apply()
    }

    fun hasApiKey(provider: AiProvider = readActiveProvider()): Boolean =
        !prefs.getString(apiPrefKey(provider), null).isNullOrBlank()

    fun saveApiKey(provider: AiProvider, rawKey: String) {
        val trimmed = rawKey.trim()
        if (trimmed.isEmpty()) {
            clearApiKey(provider)
            return
        }
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey())
        val iv = cipher.iv
        val ciphertext = cipher.doFinal(trimmed.toByteArray(Charsets.UTF_8))

        val combined = ByteArray(iv.size + ciphertext.size)
        System.arraycopy(iv, 0, combined, 0, iv.size)
        System.arraycopy(ciphertext, 0, combined, iv.size, ciphertext.size)

        val encoded = Base64.encodeToString(combined, Base64.NO_WRAP)
        prefs.edit().putString(apiPrefKey(provider), encoded).apply()
    }

    fun readApiKey(provider: AiProvider = readActiveProvider()): String? {
        val encoded = prefs.getString(apiPrefKey(provider), null) ?: return null
        return try {
            val combined = Base64.decode(encoded, Base64.NO_WRAP)
            if (combined.size <= GCM_IV_LENGTH) {
                clearApiKey(provider)
                return null
            }
            val iv = combined.copyOfRange(0, GCM_IV_LENGTH)
            val ciphertext = combined.copyOfRange(GCM_IV_LENGTH, combined.size)

            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateSecretKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
            String(cipher.doFinal(ciphertext), Charsets.UTF_8)
        } catch (_: GeneralSecurityException) {
            clearApiKey(provider)
            null
        } catch (_: IllegalArgumentException) {
            clearApiKey(provider)
            null
        }
    }

    fun clearApiKey(provider: AiProvider) {
        prefs.edit().remove(apiPrefKey(provider)).apply()
    }

    private fun apiPrefKey(provider: AiProvider): String = "api_key_v1_${provider.id}"
    private fun modelPrefKey(provider: AiProvider): String = "model_v1_${provider.id}"
    private fun endpointPrefKey(provider: AiProvider): String = "endpoint_v1_${provider.id}"

    private fun getOrCreateSecretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setRandomizedEncryptionRequired(true)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "altis_provider_key_aes_v1"
        private const val PREFS_NAME = "altis_secure_vault"
        private const val PREF_ACTIVE_PROVIDER = "active_provider_v1"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_IV_LENGTH = 12
        private const val GCM_TAG_BITS = 128
    }
}

