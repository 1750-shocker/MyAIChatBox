package com.example.myaichatbox.data

import kotlinx.serialization.Serializable
import java.util.UUID

object Providers {
    const val OPENAI = "openai"
    const val ANTHROPIC = "anthropic"
    val ALL = listOf(OPENAI, ANTHROPIC)

    fun displayName(provider: String): String = when (provider) {
        ANTHROPIC -> "Anthropic (Claude)"
        else -> "OpenAI-compatible"
    }

    fun defaultBaseUrl(provider: String): String = when (provider) {
        ANTHROPIC -> "https://api.anthropic.com/v1"
        else -> "https://api.openai.com/v1"
    }
}

@Serializable
data class ApiConfig(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val provider: String = Providers.OPENAI,
    val baseUrl: String,
    val apiKey: String,
    val models: List<String> = emptyList(),
    val selectedModel: String = "",
    val maxTokens: Int = 4096
)

@Serializable
data class ChatMessage(
    val id: String = UUID.randomUUID().toString(),
    val role: String,
    val content: String,
    val timestamp: Long = System.currentTimeMillis()
)
