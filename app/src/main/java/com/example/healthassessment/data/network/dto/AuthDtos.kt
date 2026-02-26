package com.example.healthassessment.data.network.dto

import com.google.gson.annotations.SerializedName

// ✅ Request and Response for Checking Student ID
data class CheckIdRequest(
    val school_id: String
)

data class CheckIdResponse(
    val status: String,
    val name: String
)

// ✅ Request OTP Only (Step 1 of Registration)
data class RequestOtpRequest(
    val email: String,
    @SerializedName("phone_number") val phone_number: String,
    val school_id: String
)

// --- EXISTING DTOs ---

data class UserDto(
    val id: Long,
    val name: String,
    val email: String,

    @SerializedName("school_id")
    val school_id: String?,

    @SerializedName("phone_number")
    val phone_number: String?,

    @SerializedName("is_active")
    val is_active: Any?
)

data class RegisterRequest(
    val school_id: String,
    val name: String,
    val email: String,
    @SerializedName("phone_number") val phone_number: String,
    val password: String,
    val password_confirmation: String,
    val otp: String? = null
)

data class LoginRequest(
    val login: String,
    val password: String
)

data class AuthResponse(
    val token: String,
    val user: UserDto
)

// ✅ FIXED: SettingsActivity expects 'email' and 'otp' to be here if email changes
data class UpdateProfileRequest(
    val user_id: Long,
    val name: String,
    @SerializedName("phone_number") val phone_number: String,
    val password: String?,
    val email: String? = null,
    val otp: String? = null
)

data class UserResponse(
    val message: String?,
    val user: UserDto?
)