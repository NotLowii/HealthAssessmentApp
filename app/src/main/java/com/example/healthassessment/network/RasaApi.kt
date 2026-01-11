package com.example.healthassessment.network

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.POST

interface RasaApi {

    @POST("webhooks/rest/webhook")
    suspend fun sendMessage(
        @Body messageRequest: MessageRequest
    ): Response<List<MessageResponse>>
}

data class MessageRequest(
    val sender: String,
    val message: String
)

data class MessageResponse(
    val recipient_id: String?,
    val text: String?,
    val image: String?
)
