package com.example.healthassessment.network

import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory

object RetrofitClient {
    private const val BASE_URL = "https://rasaprochatbot-production.up.railway.app/" // Replace with your Rasa server's IP address or domain name

    val instance: RasaApi by lazy {
        Retrofit.Builder()
            .baseUrl(BASE_URL)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(RasaApi::class.java)
    }
}
