package com.kojo.assistant.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AiProviderConfigValidationTest {
    private fun validConfig() = AiProviderConfig(
        id = "",
        displayName = "Personal API",
        providerPreset = "Custom OpenAI-compatible",
        baseUrl = "https://api.example.com/v1",
        endpointPath = "/chat/completions",
        modelId = "provider/model-id",
        apiKey = "test-key",
    )

    @Test
    fun acceptsHttpsEndpointAndExplicitModelId() {
        assertNull(AiProviderConfigStore.validate(validConfig()))
    }

    @Test
    fun rejectsPlainHttpEndpoints() {
        val error = AiProviderConfigStore.validate(validConfig().copy(baseUrl = "http://api.example.com"))
        assertTrue(error?.contains("HTTPS") == true)
    }

    @Test
    fun rejectsCredentialsEmbeddedInBaseUrl() {
        val error = AiProviderConfigStore.validate(validConfig().copy(baseUrl = "https://user:pass@api.example.com"))
        assertTrue(error?.contains("HTTPS") == true)
    }

    @Test
    fun requiresExplicitEndpointPath() {
        val error = AiProviderConfigStore.validate(validConfig().copy(endpointPath = "chat/completions"))
        assertTrue(error?.contains("endpoint path") == true)
    }

    @Test
    fun requiresApiKeyAndModelId() {
        assertEquals("Enter your API key.", AiProviderConfigStore.validate(validConfig().copy(apiKey = "")))
        assertEquals(
            "Enter the exact model ID required by your provider.",
            AiProviderConfigStore.validate(validConfig().copy(modelId = "")),
        )
    }
}
