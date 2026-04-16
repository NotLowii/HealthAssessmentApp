package com.example.healthassessment.data.network.dto

data class SupportContact(
    val id: Int,
    val name: String,
    val role: String,
    val organization: String?,
    val phone: String?,
    val email: String?,
    val address: String?,
    val facebook_url: String?,
    val profile_photo_url: String?,
    val site_photo_url: String?,
    val is_active: Any?
)