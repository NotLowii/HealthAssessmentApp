package com.example.healthassessment.data.network

// ✅ This single line imports everything you need, including the new AssessmentDetailResponse!
import com.example.healthassessment.data.network.dto.*
import com.example.healthassessment.data.model.AssessmentHistoryItem
import retrofit2.Response
import retrofit2.http.*
import okhttp3.ResponseBody

interface ApiService {

    @POST("api/chatbot/ask")
    suspend fun askChatbot(
        @Header("Authorization") token: String,
        @Body request: ChatbotAskRequest
    ): Response<ChatbotAskApiResponse>


    @POST("api/chatbot/messages")
    suspend fun storeChatbotMessage(
        @Header("Authorization") token: String,
        @Body request: ChatbotMessageRequest
    ): Response<ResponseBody>

    @GET("api/chatbot/messages")
    suspend fun getChatbotMessages(
        @Header("Authorization") token: String
    ): Response<ChatbotMessagePaginatedResponse>

    @DELETE("api/chatbot/messages/clear-all/history")
    suspend fun clearChatbotHistory(
        @Header("Authorization") token: String
    ): Response<ResponseBody>

    @POST("api/request-register-otp")
    suspend fun requestRegisterOtp(@Body request: RequestOtpRequest): Response<ResponseBody>

    @POST("api/request-update-otp")
    suspend fun requestUpdateOtp(
        @Header("Authorization") token: String,
        @Body request: RequestOtpRequest
    ): Response<ResponseBody>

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
    suspend fun updateProfile(
        @Header("Authorization") token: String,
        @Body request: UpdateProfileRequest
    ): Response<UserResponse>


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

    @DELETE("api/assessments/me/clear")
    suspend fun clearMyHistory(@Header("Authorization") token: String): Response<ResponseBody>

    @DELETE("api/assessments/{id}")
    suspend fun deleteSingleAssessment(
        @Header("Authorization") token: String,
        @Path("id") id: Long
    ): Response<ResponseBody>

    @DELETE("api/user/account")
    suspend fun deleteAccount(@Header("Authorization") token: String): Response<ResponseBody>



    @GET("api/support-contacts")
    suspend fun getSupportContacts(
        @Header("Authorization") token: String
    ): retrofit2.Response<List<SupportContact>>

    @POST("api/feedback") // Replace with your exact Laravel route
    suspend fun submitFeedback(
        @Header("Authorization") token: String, // Keeping your established pattern
        @Body request: FeedbackRequest
    ): Response<ResponseBody>

}