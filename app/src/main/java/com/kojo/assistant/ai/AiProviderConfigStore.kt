package com.kojo.assistant.ai

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.security.KeyStore
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class AiProviderConfig(
    val id: String,
    val displayName: String,
    val providerPreset: String,
    val baseUrl: String,
    val endpointPath: String,
    val modelId: String,
    val apiKey: String,
    val credentialAvailable: Boolean = true,
)

class AiProviderConfigStore(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)

    @Synchronized
    fun list(): List<AiProviderConfig> {
        val saved = runCatching { JSONArray(preferences.getString(KEY_CONFIGS, "[]")) }.getOrDefault(JSONArray())
        return buildList {
            for (index in 0 until saved.length()) {
                val item = saved.optJSONObject(index) ?: continue
                val iv = item.optString("keyIv")
                val ciphertext = item.optString("keyCiphertext")
                val decrypted = runCatching { decrypt(iv, ciphertext) }
                add(
                    AiProviderConfig(
                        id = item.optString("id"),
                        displayName = item.optString("displayName"),
                        providerPreset = item.optString("providerPreset"),
                        baseUrl = item.optString("baseUrl"),
                        endpointPath = item.optString("endpointPath", DEFAULT_ENDPOINT),
                        modelId = item.optString("modelId"),
                        apiKey = decrypted.getOrNull().orEmpty(),
                        credentialAvailable = decrypted.isSuccess,
                    )
                )
            }
        }
    }

    fun active(): AiProviderConfig? {
        val activeId = preferences.getString(KEY_ACTIVE_ID, null) ?: return null
        return list().firstOrNull { it.id == activeId }
    }

    @Synchronized
    fun save(config: AiProviderConfig): AiProviderConfig {
        val validation = validate(config)
        require(validation == null) { validation ?: "Invalid API configuration." }
        val existing = list().toMutableList()
        val id = config.id.ifBlank { UUID.randomUUID().toString() }
        val encrypted = encrypt(config.apiKey)
        val item = JSONObject()
            .put("id", id)
            .put("displayName", config.displayName.trim())
            .put("providerPreset", config.providerPreset.trim())
            .put("baseUrl", config.baseUrl.trim().trimEnd('/'))
            .put("endpointPath", config.endpointPath.trim())
            .put("modelId", config.modelId.trim())
            .put("keyIv", Base64.encodeToString(encrypted.first, Base64.NO_WRAP))
            .put("keyCiphertext", Base64.encodeToString(encrypted.second, Base64.NO_WRAP))

        val array = JSONArray()
        var replaced = false
        existing.forEach { old ->
            if (old.id == id) {
                array.put(item)
                replaced = true
            } else {
                array.put(encodeExisting(old))
            }
        }
        if (!replaced) array.put(item)
        preferences.edit().putString(KEY_CONFIGS, array.toString()).apply()
        return config.copy(id = id, displayName = config.displayName.trim(), apiKey = config.apiKey)
    }

    @Synchronized
    fun activate(id: String) {
        require(list().any { it.id == id && it.credentialAvailable && it.apiKey.isNotBlank() }) {
            "This connection needs a valid API key before it can be activated."
        }
        preferences.edit().putString(KEY_ACTIVE_ID, id).apply()
    }

    @Synchronized
    fun delete(id: String) {
        val array = JSONArray()
        list().filterNot { it.id == id }.forEach { array.put(encodeExisting(it)) }
        val editor = preferences.edit().putString(KEY_CONFIGS, array.toString())
        if (preferences.getString(KEY_ACTIVE_ID, null) == id) editor.remove(KEY_ACTIVE_ID)
        editor.apply()
    }

    private fun encodeExisting(config: AiProviderConfig): JSONObject {
        val saved = runCatching { JSONArray(preferences.getString(KEY_CONFIGS, "[]")) }.getOrDefault(JSONArray())
        for (index in 0 until saved.length()) {
            val item = saved.optJSONObject(index) ?: continue
            if (item.optString("id") == config.id) return item
        }
        return JSONObject()
            .put("id", config.id)
            .put("displayName", config.displayName)
            .put("providerPreset", config.providerPreset)
            .put("baseUrl", config.baseUrl)
            .put("endpointPath", config.endpointPath)
            .put("modelId", config.modelId)
            .put("keyIv", "")
            .put("keyCiphertext", "")
    }

    private fun encrypt(value: String): Pair<ByteArray, ByteArray> {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        val key = try {
            getOrCreateKey()
        } catch (error: Exception) {
            throw IllegalStateException("Secure API-key storage is unavailable on this device.", error)
        }
        try {
            cipher.init(Cipher.ENCRYPT_MODE, key)
        } catch (_: java.security.InvalidKeyException) {
            // A device restore or key invalidation can leave ciphertext without a usable key.
            // Rotate the local key; existing entries then correctly require key replacement.
            val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            if (keyStore.containsAlias(KEY_ALIAS)) keyStore.deleteEntry(KEY_ALIAS)
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        }
        return cipher.iv to cipher.doFinal(value.toByteArray(Charsets.UTF_8))
    }

    private fun decrypt(ivText: String, ciphertextText: String): String {
        require(ivText.isNotBlank() && ciphertextText.isNotBlank()) { "API key is not available on this install." }
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(
            Cipher.DECRYPT_MODE,
            getOrCreateKey(),
            GCMParameterSpec(128, Base64.decode(ivText, Base64.NO_WRAP)),
        )
        return cipher.doFinal(Base64.decode(ciphertextText, Base64.NO_WRAP)).toString(Charsets.UTF_8)
    }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (keyStore.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build()
        )
        return generator.generateKey()
    }

    companion object {
        private const val PREFERENCES = "kojo_ai_provider_connections"
        private const val KEY_CONFIGS = "connections"
        private const val KEY_ACTIVE_ID = "active_connection_id"
        private const val KEY_ALIAS = "kojo.ai.provider.keys.v1"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val DEFAULT_ENDPOINT = "/v1/chat/completions"

        fun validate(config: AiProviderConfig): String? {
            if (config.displayName.isBlank()) return "Enter a name for this connection."
            if (config.providerPreset.isBlank()) return "Enter a provider or preset name."
            if (config.modelId.isBlank()) return "Enter the exact model ID required by your provider."
            if (config.apiKey.isBlank()) return "Enter your API key."
            val uri = runCatching { URI(config.baseUrl.trim()) }.getOrNull()
                ?: return "Enter a valid HTTPS API base URL."
            if (!uri.scheme.equals("https", true) || uri.host.isNullOrBlank() ||
                uri.userInfo != null || uri.query != null || uri.fragment != null
            ) return "The API base URL must use HTTPS and must not contain credentials, a query, or a fragment."
            if (!config.endpointPath.startsWith("/") || config.endpointPath.contains("?") ||
                config.endpointPath.contains("#")
            ) return "The endpoint path must start with / and must not contain a query or fragment."
            return null
        }
    }
}
