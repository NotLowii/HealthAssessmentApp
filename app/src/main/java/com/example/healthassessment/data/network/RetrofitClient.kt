package com.example.healthassessment.data.network

import android.content.Intent
import com.example.healthassessment.MyApplication
import com.example.healthassessment.data.session.SessionManager
import com.example.healthassessment.ui.LoginActivity
import com.google.gson.GsonBuilder
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Response
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

object RetrofitClient {

    private const val BASE_URL = "https://mhloucare.site/"

    // ✅ GLOBAL GUARD: Checks every response for "Inactive" (403) or "Deleted" (401)
    private val authInterceptor = Interceptor { chain ->
        val request = chain.request()
        val response = chain.proceed(request)

        // If the server says Unauthorized (401) or Forbidden (403)
        // AND we are not currently trying to login (avoids loop)
        if ((response.code == 401 || response.code == 403) && !request.url.encodedPath.contains("/login")) {

            // 1. Get Context
            val context = MyApplication.getAppContext()

            // 2. Clear Session
            val session = SessionManager(context)
            session.clearAuth()

            // 3. Force Redirect to Login
            val intent = Intent(context, LoginActivity::class.java)
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            context.startActivity(intent)
        }
        response
    }

    private val logging = HttpLoggingInterceptor().apply {
        level = HttpLoggingInterceptor.Level.BODY
    }

    private val client = OkHttpClient.Builder()
        .addInterceptor(logging)
        .addInterceptor(authInterceptor) // ✅ Add the Guard here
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