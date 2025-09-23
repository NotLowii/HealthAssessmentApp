package com.example.healthassessment.network

import retrofit2.Call
import retrofit2.http.Body
import retrofit2.http.POST

interface RasaApi {
    @POST("webhooks/rest/webhook")
    fun sendMessage(@Body messageRequest: MessageRequest): Call<List<MessageResponse>>
}

// Request object for the message
data class MessageRequest(
    val sender: String,
    val message: String
)

// Response object from Rasa
data class MessageResponse(
    val recipient_id: String?,
    val text: String?,
    val image: String?
)
