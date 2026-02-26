package com.example.healthassessment.ui

import android.content.res.ColorStateList
import android.graphics.Color
import android.os.Bundle
import android.view.View
import android.widget.TextView
import android.widget.Toast
import com.example.healthassessment.R
import com.example.healthassessment.databinding.ActivityHistoryDetailsBinding
import com.example.healthassessment.data.network.RetrofitClient
import com.example.healthassessment.data.session.SessionManager
// ✅ FIXED: We are explicitly importing the NEW response from the DTO folder!
import com.example.healthassessment.data.network.dto.AssessmentDetailResponse
import kotlinx.coroutines.*
import java.text.SimpleDateFormat
import java.util.*

class HistoryDetailsActivity : BaseActivity() {

    private lateinit var binding: ActivityHistoryDetailsBinding
    private lateinit var session: SessionManager
    private val scope = CoroutineScope(Dispatchers.Main)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityHistoryDetailsBinding.inflate(layoutInflater)
        setContentView(binding.root)
        session = SessionManager(this)

        binding.toolbarDetail.setNavigationOnClickListener { finish() }

        val assessmentId = intent.getIntExtra("ASSESSMENT_ID", -1)
        if (assessmentId != -1) {
            fetchDetails(assessmentId)
        } else {
            Toast.makeText(this, "Error: Assessment not found", Toast.LENGTH_SHORT).show()
            finish()
        }
    }

    private fun fetchDetails(id: Int) {
        val token = session.getToken()
        binding.progressBarDetail.visibility = View.VISIBLE

        scope.launch {
            try {
                val response = withContext(Dispatchers.IO) {
                    RetrofitClient.api.getAssessmentDetails("Bearer $token", id)
                }

                if (response.isSuccessful && response.body() != null) {
                    val details: AssessmentDetailResponse = response.body()!!

                    // ✅ Update Header Aesthetics
                    binding.tvDetailSeverity.text = details.severity.uppercase()
                    val (txtCol, bgCol) = getSeverityColors(details.severity)
                    binding.tvDetailSeverity.setTextColor(Color.parseColor(txtCol))
                    binding.tvDetailSeverity.backgroundTintList = ColorStateList.valueOf(Color.parseColor(bgCol))

                    // ✅ Bind the Scores (Total, PHQ9, GAD7)
                    binding.tvDetailScore.text = details.score_total.toString()
                    binding.tvPhq9Score.text = details.phq9_score.toString()
                    binding.tvGad7Score.text = details.gad7_score.toString()

                    // Format Date
                    try {
                        val inputFormat = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US)
                        inputFormat.timeZone = TimeZone.getTimeZone("UTC")
                        val outputFormat = SimpleDateFormat("MMMM dd, yyyy • h:mm a", Locale.US)
                        val date = inputFormat.parse(details.created_at)
                        binding.tvDetailDate.text = outputFormat.format(date!!)
                    } catch (e: Exception) {
                        binding.tvDetailDate.text = details.created_at
                    }

                    // ✅ Inject the Aesthetic Answer Cards
                    binding.layoutAnswersContainer.removeAllViews()
                    details.answers.forEachIndexed { index, answer ->
                        addAnswerView(index + 1, answer.question_text, answer.answer_value)
                    }

                } else {
                    Toast.makeText(this@HistoryDetailsActivity, "Failed to load details", Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                Toast.makeText(this@HistoryDetailsActivity, "Error: ${e.message}", Toast.LENGTH_SHORT).show()
            } finally {
                binding.progressBarDetail.visibility = View.GONE
            }
        }
    }

    // ✅ Inflates the beautiful XML card we created instead of ugly plain text
    private fun addAnswerView(number: Int, question: String, score: Int) {
        val cardView = layoutInflater.inflate(R.layout.item_history_answer, binding.layoutAnswersContainer, false)

        val tvNumber = cardView.findViewById<TextView>(R.id.tvQuestionNumber)
        val tvText = cardView.findViewById<TextView>(R.id.tvQuestionText)
        val tvAnswer = cardView.findViewById<TextView>(R.id.tvAnswerText)
        val tvPoints = cardView.findViewById<TextView>(R.id.tvAnswerPoints)

        tvNumber.text = "Question ${String.format("%02d", number)}"
        tvText.text = question

        // Translate the raw score into the human-readable answer
        tvAnswer.text = when(score) {
            0 -> "Not at all"
            1 -> "Several days"
            2 -> "More than half the days"
            3 -> "Nearly every day"
            else -> "Unknown"
        }

        tvPoints.text = "+$score pt"

        // Dynamic point colors
        val ptCol = when(score) {
            3 -> "#D32F2F" // Red for high severity
            2 -> "#FB8C00" // Orange
            else -> "#11AB49" // Green
        }
        tvPoints.setTextColor(Color.parseColor(ptCol))

        binding.layoutAnswersContainer.addView(cardView)
    }

    // ✅ Helper function for perfect badge colors
    private fun getSeverityColors(severity: String): Pair<String, String> {
        return when {
            severity.contains("Severe", ignoreCase = true) -> Pair("#D32F2F", "#FFEBEE")
            severity.contains("Moderate", ignoreCase = true) -> Pair("#F57C00", "#FFF3E0")
            else -> Pair("#388E3C", "#E8F5E9")
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        scope.cancel()
    }
}