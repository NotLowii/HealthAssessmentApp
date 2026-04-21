package com.example.healthassessment.data.network.dto

import androidx.annotation.Keep

@Keep
data class ChatbotMessageRequest(
    val message: String,
    val response: String
)

@Keep
data class ChatbotMessageResponse(
    val id: Long,
    val user_id: Long,
    val message: String,
    val response: String,
    val created_at: String
)

@Keep
data class ChatbotMessagePaginatedResponse(
    val current_page: Int,
    val data: List<ChatbotMessageResponse>
)

@Keep
data class ChatbotAskRequest(
    val message: String
)

@Keep
data class ChatbotAskApiResponse(
    val message: String,
    val data: ChatbotMessageResponse
)
