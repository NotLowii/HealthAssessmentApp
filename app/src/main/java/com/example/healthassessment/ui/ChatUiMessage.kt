package com.example.healthassessment.ui

sealed class ChatUiMessage {
    data class Text(val message: String, val isUser: Boolean) : ChatUiMessage()
    data class Options(val options: List<ChatOption>) : ChatUiMessage()
}
