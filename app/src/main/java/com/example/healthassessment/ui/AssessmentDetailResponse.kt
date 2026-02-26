package com.example.healthassessment.data.model

data class AssessmentDetailResponse(
    val id: Int,
    val score_total: Int,
    val phq9_score: Int,
    val gad7_score: Int,
    val severity: String,
    val created_at: String,
    val answers: List<AssessmentAnswer> // The list of Q&A
)

data class AssessmentAnswer(
    val id: Int,
    val question_text: String, // The question asked
    val answer_value: Int      // The score (0-3)
)