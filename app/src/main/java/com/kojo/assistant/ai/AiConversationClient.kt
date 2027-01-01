package com.kojo.assistant.ai

import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.nio.charset.StandardCharsets
import javax.net.ssl.HttpsURLConnection

data class AiProviderMessage(
    val role: String,
    val content: String,
)

sealed interface AiConversationResult {
    data class Success(val text: String) : AiConversationResult
    data class Failure(val message: String) : AiConversationResult
}

interface AiProviderAdapter {
    fun reply(
        config: AiProviderConfig,
        previousMessages: List<AiProviderMessage>,
        userText: String,
    ): AiConversationResult
}

/**
 * First conversation adapter. It deliberately supports only OpenAI-compatible
 * chat-completions endpoints; provider-native protocols are added separately.
 */
object OpenAiCompatibleAdapter : AiProviderAdapter {
    private const val CONNECT_TIMEOUT_MS = 15_000
    private const val READ_TIMEOUT_MS = 25_000
    private const val MAX_RESPONSE_CHARS = 32_000
    private const val MAX_HISTORY_MESSAGES = 6
    private const val MAX_MESSAGE_CHARS = 700

    private const val SYSTEM_PROMPT =
        "You are KOJO, a concise Android assistant. Reply directly in one or two short sentences unless asked for detail. " +
        "Do not add greetings or filler. You cannot directly control the phone in this chat mode and must never claim that you performed a device action. " +
        "Known simple device commands are handled locally by KOJO. If asked to perform an unsupported phone action, explain briefly that action understanding is not enabled yet. " +
        "Never ask for API keys, passwords, or unnecessary personal information."

    override fun reply(
        config: AiProviderConfig,
        previousMessages: List<AiProviderMessage>,
        userText: String,
    ): AiConversationResult {
        AiProviderConfigStore.validate(config)?.let {
            return AiConversationResult.Failure("The active API connection is invalid. Check AI Providers in Settings.")
        }
        if (userText.isBlank()) return AiConversationResult.Failure("Enter a message first.")

        val endpoint = runCatching {
            URI(config.baseUrl.trim().trimEnd('/') + config.endpointPath.trim()).toURL()
        }.getOrNull() ?: return AiConversationResult.Failure("The active API endpoint is invalid.")
        if (endpoint.protocol != "https") {
            return AiConversationResult.Failure("Only HTTPS API endpoints are supported.")
        }

        var connection: HttpsURLConnection? = null
        return try {
            connection = endpoint.openConnection() as HttpsURLConnection
            connection.connectTimeout = CONNECT_TIMEOUT_MS
            connection.readTimeout = READ_TIMEOUT_MS
            connection.requestMethod = "POST"
            connection.doOutput = true
            connection.instanceFollowRedirects = false
            connection.setRequestProperty("Authorization", "Bearer ${config.apiKey}")
            connection.setRequestProperty("Content-Type", "application/json")
            connection.setRequestProperty("Accept", "application/json")

            val messages = JSONArray()
                .put(JSONObject().put("role", "system").put("content", SYSTEM_PROMPT))
            previousMessages.takeLast(MAX_HISTORY_MESSAGES).forEach { message ->
                if (message.role == "user" || message.role == "assistant") {
                    messages.put(
                        JSONObject()
                            .put("role", message.role)
                            .put("content", message.content.take(MAX_MESSAGE_CHARS))
                    )
                }
            }
            messages.put(
                JSONObject().put("role", "user").put("content", userText.take(MAX_MESSAGE_CHARS))
            )
            val payload = JSONObject()
                .put("model", config.modelId)
                .put("messages", messages)
                .put("max_tokens", 120)
                .put("temperature", 0.3)

            connection.outputStream.use {
                it.write(payload.toString().toByteArray(StandardCharsets.UTF_8))
            }

            val code = connection.responseCode
            if (code in 200..299) {
                val body = connection.inputStream.bufferedReader().use { it.readText().take(MAX_RESPONSE_CHARS) }
                val choices = runCatching { JSONObject(body).optJSONArray("choices") }.getOrNull()
                val content = choices?.optJSONObject(0)
                    ?.optJSONObject("message")
                    ?.optString("content")
                    ?.trim()
                    .orEmpty()
                if (content.isBlank()) {
                    AiConversationResult.Failure("The provider returned an empty or unsupported response.")
                } else {
                    AiConversationResult.Success(content.take(2_000))
                }
            } else {
                AiConversationResult.Failure(errorFor(code))
            }
        } catch (_: java.net.SocketTimeoutException) {
            AiConversationResult.Failure("The AI request timed out. Try again when your connection is stable.")
        } catch (_: java.net.UnknownHostException) {
            AiConversationResult.Failure("The AI provider could not be reached. Check your internet connection.")
        } catch (_: Exception) {
            AiConversationResult.Failure("The AI request failed. Check the active connection and try again.")
        } finally {
            connection?.disconnect()
        }
    }

    private fun errorFor(code: Int): String = when (code) {
        in 300..399 -> "The provider redirected the request. Redirects are blocked to protect your API key."
        400 -> "The provider rejected the request. Check the model ID and endpoint format."
        401 -> "AI authentication failed. Check the API key in AI Providers."
        403 -> "The provider denied access to this model."
        404 -> "The model or chat endpoint was not found. Check the model ID and endpoint path."
        408 -> "The provider timed out. Try again later."
        429 -> "The provider quota or rate limit was reached. KOJO will not switch providers automatically."
        in 500..599 -> "The AI provider is temporarily unavailable (HTTP $code)."
        else -> "The AI provider returned HTTP $code."
    }
}


/** Provider-neutral entry point. Add native adapters here without changing the UI pipeline. */
object AiConversationClient {
    private val adapter: AiProviderAdapter = OpenAiCompatibleAdapter

    fun reply(
        config: AiProviderConfig,
        previousMessages: List<AiProviderMessage>,
        userText: String,
    ): AiConversationResult = adapter.reply(config, previousMessages, userText)
}
