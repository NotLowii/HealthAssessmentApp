package com.example.healthassessment.network

import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory

object RetrofitClient {
    private const val BASE_URL = "https://potential-parakeet-wpq6jwvw69p3xvg-5005.app.github.dev/" // Replace with your Rasa server's IP address or domain name

    val instance: RasaApi by lazy {
        Retrofit.Builder()
            .baseUrl(BASE_URL)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(RasaApi::class.java)
    }
}
