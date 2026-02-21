package com.example.healthassessment.ui

sealed class ChatUiMessage {
    // We define this as an abstract property so every child MUST have it
    abstract val text: String

    data class Text(
        override val text: String, // Changed 'message' to 'text' and added 'override'
        val isUser: Boolean
    ) : ChatUiMessage()

    data class Options(
        val options: List<ChatOption>,
        override val text: String = "" // Options don't usually have text, so we give it a default empty string
    ) : ChatUiMessage()
}
