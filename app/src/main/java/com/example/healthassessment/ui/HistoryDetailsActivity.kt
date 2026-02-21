package com.example.healthassessment.ui

import android.graphics.Color
import android.os.Bundle
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.example.healthassessment.databinding.ActivityHistoryDetailsBinding // Make sure this matches your XML name
import com.example.healthassessment.data.network.RetrofitClient
import com.example.healthassessment.data.session.SessionManager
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

        // Setup Toolbar
        binding.toolbarDetail.setNavigationOnClickListener { finish() }

        // Get ID passed from previous screen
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
                    val details = response.body()!!

                    // Update Summary UI
                    binding.tvDetailSeverity.text = details.severity
                    binding.tvDetailScore.text = "Total Score: ${details.score_total}"

                    // Format Date
                    try {
                        val inputFormat = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US)
                        val outputFormat = SimpleDateFormat("MMMM dd, yyyy - h:mm a", Locale.US)
                        val date = inputFormat.parse(details.created_at)
                        binding.tvDetailDate.text = outputFormat.format(date!!)
                    } catch (e: Exception) {
                        binding.tvDetailDate.text = details.created_at
                    }

                    // Set Color
                    val color = when(details.severity) {
                        "Severe", "Moderately Severe" -> Color.parseColor("#D32F2F")
                        "Moderate" -> Color.parseColor("#FBC02D")
                        else -> Color.parseColor("#388E3C")
                    }
                    binding.tvDetailSeverity.setTextColor(color)

                    // Add Questions to list
                    binding.layoutAnswersContainer.removeAllViews()
                    for (answer in details.answers) {
                        addAnswerView(answer.question_text, answer.answer_value)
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

    private fun addAnswerView(question: String, score: Int) {
        // Create a simple card for each question programmatically
        val container = LinearLayout(this)
        container.orientation = LinearLayout.VERTICAL
        container.setPadding(30, 30, 30, 30)
        container.background = getDrawable(android.R.drawable.dialog_holo_light_frame) // Simple background
        val params = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        params.setMargins(0, 0, 0, 24)
        container.layoutParams = params
        container.setBackgroundColor(Color.WHITE)

        val tvQ = TextView(this)
        tvQ.text = question
        tvQ.textSize = 16f
        tvQ.setTextColor(Color.BLACK)

        val tvA = TextView(this)
        tvA.text = "Your Answer: $score points"
        tvA.textSize = 14f
        tvA.setTextColor(Color.DKGRAY)
        tvA.setPadding(0, 8, 0, 0)

        container.addView(tvQ)
        container.addView(tvA)
        binding.layoutAnswersContainer.addView(container)
    }

    override fun onDestroy() {
        super.onDestroy()
        scope.cancel()
    }
}