package com.example.healthassessment.data.network

import android.content.Intent
import com.example.healthassessment.MyApplication
import com.example.healthassessment.data.session.SessionManager
import com.example.healthassessment.ui.AuthActivity // ✅ FIX: Imported the new AuthActivity
import com.google.gson.GsonBuilder
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

object RetrofitClient {

    private const val BASE_URL = "https://mhloucare.site/"

    // ✅ PRO FIX: Automatically attaches Token AND forces JSON communication
    private val tokenInterceptor = Interceptor { chain ->
        val context = MyApplication.getAppContext()
        val session = SessionManager(context)
        val token = session.getToken()

        val requestBuilder = chain.request().newBuilder()

        // 1. Force Laravel to read and send JSON (Fixes the HTML/400 errors)
        requestBuilder.addHeader("Accept", "application/json")
        requestBuilder.addHeader("Content-Type", "application/json")

        // 2. Attach the Authorization token securely
        if (!token.isNullOrEmpty()) {
            // Using .header instead of .addHeader prevents duplicate tokens
            requestBuilder.header("Authorization", "Bearer $token")
        }

        chain.proceed(requestBuilder.build())
    }

    // ✅ GLOBAL GUARD: Checks every response for "Inactive" (403) or "Deleted" (401)
    private val authInterceptor = Interceptor { chain ->
        val request = chain.request()
        val response = chain.proceed(request)

        if ((response.code == 401 || response.code == 403) && !request.url.encodedPath.contains("/login")) {
            val context = MyApplication.getAppContext()
            val session = SessionManager(context)
            session.clearAuth()

            // ✅ FIX: Redirects to AuthActivity instead of the deleted LoginActivity
            val intent = Intent(context, AuthActivity::class.java)
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            context.startActivity(intent)
        }
        response
    }

    // ✅ LOGGING: Prints the EXACT network traffic to your Android Studio
    private val logging = HttpLoggingInterceptor().apply {
        level = HttpLoggingInterceptor.Level.BODY
    }

    private val client = OkHttpClient.Builder()
        .addInterceptor(logging)
        .addInterceptor(tokenInterceptor) // Injects Headers
        .addInterceptor(authInterceptor)  // Guards against unauthorized
        .connectTimeout(60, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()

    private val gson = GsonBuilder()
        .setLenient()
        .create()

    val api: ApiService by lazy {
        Retrofit.Builder()
            .baseUrl(BASE_URL)
            .client(client)
            .addConverterFactory(GsonConverterFactory.create(gson))
            .build()
            .create(ApiService::class.java)
    }
}