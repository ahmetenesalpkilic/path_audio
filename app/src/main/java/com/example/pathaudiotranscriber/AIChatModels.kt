package com.example.pathaudiotranscriber

data class ChatMessage(
    val role: ChatRole,
    val text: String,
    val timestamp: Long = System.currentTimeMillis()
)

enum class ChatRole {
    USER, ASSISTANT, SYSTEM
}
