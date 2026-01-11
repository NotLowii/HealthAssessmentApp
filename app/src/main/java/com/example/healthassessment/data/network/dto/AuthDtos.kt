package com.example.healthassessment.data.network.dto

data class RegisterRequest(
    val name: String,
    val email: String,
    val phone_number: String?,
    val password: String,
    val password_confirmation: String
)

data class LoginRequest(
    val login: String,
    val password: String
)

data class AuthResponse(
    val token: String,
    val user: UserDto
)

data class UserDto(
    val id: Long,
    val name: String?,
    val email: String?,
    val phone_number: String?
)
