package com.kojo.assistant.ai

import org.json.JSONObject
import java.net.URI
import java.nio.charset.StandardCharsets
import javax.net.ssl.HttpsURLConnection

object AiProviderConnectionTester {
    fun test(config: AiProviderConfig): String {
        AiProviderConfigStore.validate(config)?.let { return it }
        val base = config.baseUrl.trim().trimEnd('/')
        val path = config.endpointPath.trim()
        val endpoint = runCatching { URI(base + path).toURL() }.getOrNull()
            ?: return "The API endpoint URL is invalid."
        if (endpoint.protocol != "https") return "Only HTTPS API endpoints are allowed."

        var connection: HttpsURLConnection? = null
        return try {
            connection = endpoint.openConnection() as HttpsURLConnection
            connection.connectTimeout = 15_000
            connection.readTimeout = 20_000
            connection.requestMethod = "POST"
            connection.doOutput = true
            connection.instanceFollowRedirects = false
            connection.setRequestProperty("Authorization", "Bearer ${config.apiKey}")
            connection.setRequestProperty("Content-Type", "application/json")
            connection.setRequestProperty("Accept", "application/json")
            val payload = JSONObject()
                .put("model", config.modelId)
                .put("messages", org.json.JSONArray().put(
                    JSONObject().put("role", "user").put("content", "Reply with OK.")
                ))
                .put("max_tokens", 8)
            connection.outputStream.use {
                it.write(payload.toString().toByteArray(StandardCharsets.UTF_8))
            }
            when (val code = connection.responseCode) {
                in 200..299 -> {
                    val body = connection.inputStream.bufferedReader().use { it.readText() }
                    val choices = runCatching { JSONObject(body).optJSONArray("choices") }.getOrNull()
                    if (choices != null && choices.length() > 0) {
                        "Connection successful. The provider accepted the model request."
                    } else {
                        "The endpoint responded, but its response was not in the supported chat-completions format."
                    }
                }
                in 300..399 -> "The provider redirected this request. Redirects are blocked to protect your API key."
                401 -> "Authentication failed. Check the API key."
                403 -> "The provider denied access. Check model permissions and account access."
                404 -> "Endpoint or model route not found. Check the base URL, endpoint path, and model ID."
                429 -> "Provider quota or rate limit reached. Check your provider account."
                in 500..599 -> "The provider is temporarily unavailable (HTTP $code)."
                else -> "The provider returned HTTP $code. Check the connection settings."
            }
        } catch (_: java.net.SocketTimeoutException) {
            "Connection timed out. Check the endpoint and network."
        } catch (_: java.net.UnknownHostException) {
            "The provider host could not be reached. Check the API URL and network."
        } catch (_: Exception) {
            "Connection failed. Check the HTTPS URL, endpoint path, model ID, and API key."
        } finally {
            connection?.disconnect()
        }
    }
}
