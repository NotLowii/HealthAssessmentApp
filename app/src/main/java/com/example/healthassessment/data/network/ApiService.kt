package com.example.healthassessment.data.network

import com.example.healthassessment.data.network.dto.*
import retrofit2.Response
import retrofit2.http.*

interface ApiService {

    // ✅ matches: POST /api/register
    @POST("api/register")
    suspend fun register(
        @Body request: RegisterRequest
    ): Response<AuthResponse>

    // ✅ matches: POST /api/login
    @POST("api/login")
    suspend fun login(
        @Body request: LoginRequest
    ): Response<AuthResponse>

    // ✅ matches: POST /api/assessments (auth:sanctum)
    @POST("api/assessments")
    suspend fun submitAssessment(
        @Header("Authorization") bearerToken: String,
        @Body request: AssessmentSubmitRequest
    ): Response<AssessmentSubmitResponse>

    // ✅ optional (history)
    @GET("api/assessments/me")
    suspend fun getMyAssessments(
        @Header("Authorization") bearerToken: String
    ): Response<List<AssessmentHistoryItem>>
}

