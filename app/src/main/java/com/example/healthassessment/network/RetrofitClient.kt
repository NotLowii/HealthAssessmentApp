package com.example.healthassessment.network

import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory

object RetrofitClient {
    private const val BASE_URL = "http://192.168.100.21:5005/webhooks/rest/webhook" // Replace with your Rasa server's IP address or domain name

    val instance: RasaApi by lazy {
        Retrofit.Builder()
            .baseUrl(BASE_URL)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(RasaApi::class.java)
    }
}
