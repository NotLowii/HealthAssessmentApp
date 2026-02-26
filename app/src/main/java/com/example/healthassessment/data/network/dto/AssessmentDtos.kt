package com.example.healthassessment.data.network.dto

data class AssessmentSubmitRequest(
    val assessment_type: String,
    val score_total: Int,
    val phq9_score: Int,
    val gad7_score: Int,
    val severity: String,
    val answers_json: Map<Int, Int>
)

data class AssessmentSubmitResponse(
    val message: String,
    val assessment_id: Long
)

data class AssessmentHistoryItem(
    val id: Long,
    val assessment_type: String,
    val severity: String,
    val score_total: Int,
    val phq9_score: Int,
    val gad7_score: Int,
    val created_at: String
)


data class AssessmentDetailResponse(
    val id: Int,
    val score_total: Int,
    val phq9_score: Int,
    val gad7_score: Int,
    val severity: String,
    val created_at: String,
    val answers: List<AnswerItem> // Maps the formatted questions and answers
)

// Represents the individual question cards
data class AnswerItem(
    val id: Int,
    val question_text: String,
    val answer_value: Int
)