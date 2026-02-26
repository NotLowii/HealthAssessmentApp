package com.example.healthassessment.ui

sealed class ChatUiMessage {
    abstract val text: String

    data class Text(
        override val text: String,
        val isUser: Boolean
    ) : ChatUiMessage()

    data class Options(
        val options: List<ChatOption>,
        override val text: String = ""
    ) : ChatUiMessage()

    // Added: Trigger for the typing animation bubble
    object Loading : ChatUiMessage() {
        override val text: String = "..."
    }
}