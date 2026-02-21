package com.example.healthassessment.data.model

data class AssessmentHistoryItem(
    val id: Int,
    val user_id: Int,
    val assessment_type: String,
    val score_total: Int,
    val phq9_score: Int?,
    val gad7_score: Int?,
    val severity: String,
    val created_at: String,
    val updated_at: String
)