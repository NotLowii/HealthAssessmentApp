package com.example.healthassessment.network

import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory

object RetrofitClient {
    // Default fallback URL
    private var currentBaseUrl: String = "https://rasaprochatbot-production.up.railway.app/"
    private var instance: RasaApi? = null

    // Pass the new URL here to dynamically rebuild Retrofit if it changes
    fun getRasaApi(dynamicUrl: String? = null): RasaApi {
        if (dynamicUrl != null && currentBaseUrl != dynamicUrl) {
            currentBaseUrl = if (dynamicUrl.endsWith("/")) dynamicUrl else "$dynamicUrl/"
            instance = null // Reset instance so it rebuilds with the new URL
        }

        if (instance == null) {
            instance = Retrofit.Builder()
                .baseUrl(currentBaseUrl)
                .addConverterFactory(GsonConverterFactory.create())
                .build()
                .create(RasaApi::class.java)
        }
        return instance!!
    }
}