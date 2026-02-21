package com.example.healthassessment.data.network.dto

import com.google.gson.annotations.SerializedName

// ✅ NEW: Request and Response for Checking Student ID
data class CheckIdRequest(
    val school_id: String
)

data class CheckIdResponse(
    val status: String,
    val name: String
)

// ✅ NEW: Request OTP Only (Step 1 of Registration)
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

    // ✅ CHANGED TO STRING: This prevents crashes if server sends "1", 1, or true
    @SerializedName("is_active")
    val is_active: Any?
)

// ✅ FIXED: Added the OTP field here!
data class RegisterRequest(
    val school_id: String,
    val name: String,
    val email: String,
    @SerializedName("phone_number") val phone_number: String,
    val password: String,
    val password_confirmation: String,
    val otp: String? = null // <-- This fixes the red line!
)

data class LoginRequest(
    val login: String,
    val password: String
)

data class AuthResponse(
    val token: String,
    val user: UserDto
)

data class UpdateProfileRequest(
    val user_id: Long,
    val name: String,
    @SerializedName("phone_number") val phone_number: String,
    val password: String?,
    @SerializedName("new_email") val new_email: String? = null
)

data class UserResponse(
    val message: String?,
    val user: UserDto?
)