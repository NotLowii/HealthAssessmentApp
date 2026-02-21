package com.example.healthassessment.data.network

import com.example.healthassessment.data.network.dto.*
import com.example.healthassessment.data.model.AssessmentHistoryItem
import com.example.healthassessment.data.model.AssessmentDetailResponse
import retrofit2.Response
import retrofit2.http.*
import okhttp3.ResponseBody

interface ApiService {

    // ✅ NEW: Request OTP without saving user
    @POST("api/request-register-otp")
    suspend fun requestRegisterOtp(@Body request: RequestOtpRequest): Response<ResponseBody>

    @POST("api/register")
    suspend fun register(@Body request: RegisterRequest): Response<AuthResponse>

    @POST("api/login")
    suspend fun login(@Body request: LoginRequest): Response<AuthResponse>

    @POST("api/assessments")
    suspend fun submitAssessment(
        @Header("Authorization") token: String,
        @Body request: AssessmentSubmitRequest
    ): Response<Void>

    @GET("api/assessments/me")
    suspend fun getMyAssessments(
        @Header("Authorization") token: String
    ): Response<List<AssessmentHistoryItem>>

    @GET("api/assessments/me")
    suspend fun checkUserStatus(
        @Header("Authorization") token: String
    ): Response<ResponseBody>

    @POST("api/update_profile")
    suspend fun updateProfile(@Body request: UpdateProfileRequest): Response<UserResponse>

    @GET("api/assessments/{id}")
    suspend fun getAssessmentDetails(
        @Header("Authorization") token: String,
        @Path("id") id: Int
    ): Response<AssessmentDetailResponse>

    @FormUrlEncoded
    @POST("api/verify-otp")
    suspend fun verifyOtp(
        @Field("email") email: String,
        @Field("otp") otp: String
    ): Response<AuthResponse>

    @FormUrlEncoded
    @POST("api/forgot-password")
    suspend fun forgotPassword(@Field("email") email: String): Response<ResponseBody>

    @FormUrlEncoded
    @POST("api/reset-password")
    suspend fun resetPassword(
        @Field("email") email: String,
        @Field("otp") otp: String,
        @Field("password") password: String
    ): Response<ResponseBody>

    @GET("api/user")
    suspend fun getUserProfile(
        @Header("Authorization") token: String
    ): Response<UserDto>

    @POST("api/check-student-id")
    suspend fun checkStudentId(@Body request: CheckIdRequest): Response<CheckIdResponse>
}