package com.example.myaichatbox.data

import kotlinx.serialization.Serializable
import java.util.UUID

@Serializable
data class Conversation(
    val id: String = UUID.randomUUID().toString(),
    val configId: String,
    val title: String = "新对话",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val messages: List<ChatMessage> = emptyList()
) {
    companion object {
        const val DEFAULT_TITLE = "新对话"

        fun deriveTitle(firstMessage: String): String {
            val cleaned = firstMessage.trim().replace("\n", " ")
            return if (cleaned.length <= 30) cleaned else cleaned.take(28) + "…"
        }
    }
}
