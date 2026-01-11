package com.example.healthassessment.ui

import android.annotation.SuppressLint
import android.content.Intent
import android.os.Bundle
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import com.example.healthassessment.R
import com.example.healthassessment.data.network.RetrofitClient
import com.example.healthassessment.data.network.dto.AssessmentSubmitRequest
import com.example.healthassessment.data.session.SessionManager
import kotlinx.coroutines.*

class AssessmentActivity : AppCompatActivity() {

    private lateinit var tvQuestion: TextView
    private lateinit var rgOptions: RadioGroup
    private lateinit var btnPrevious: Button
    private lateinit var btnNext: Button
    private lateinit var btnSubmit: Button

    private lateinit var session: SessionManager
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private var currentQuestionIndex = 0
    private val answers = mutableMapOf<Int, Int>()

    private val questions = listOf(
        "Little interest or pleasure in doing things.",
        "Feeling down, depressed, or hopeless.",
        "Trouble falling or staying asleep, or sleeping too much.",
        "Feeling tired or having little energy.",
        "Poor appetite or overeating.",
        "Feeling bad about yourself — or that you are a failure or have let yourself or your family down.",
        "Trouble concentrating on things, such as reading the newspaper or watching television.",
        "Moving or speaking so slowly that other people could have noticed? Or the opposite — being so fidgety or restless that you have been moving around a lot more than usual.",
        "Thoughts that you would be better off dead, or of hurting yourself in some way.",
        "Feeling nervous, anxious, or on edge.",
        "Not being able to stop or control worrying.",
        "Worrying too much about different things.",
        "Trouble relaxing.",
        "Being so restless that it is hard to sit still.",
        "Becoming easily annoyed or irritable.",
        "Feeling afraid as if something awful might happen."
    )

    private val options = listOf(
        "Not at all",
        "Several days",
        "More than half the days",
        "Nearly every day"
    )

    @SuppressLint("MissingInflatedId")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_assessment)

        session = SessionManager(this)

        val toolbar = findViewById<com.google.android.material.appbar.MaterialToolbar>(R.id.toolbarAssessment)
        setSupportActionBar(toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        toolbar.setNavigationOnClickListener { onBackPressed() }

        tvQuestion = findViewById(R.id.tvQuestion)
        rgOptions = findViewById(R.id.rgOptions)
        btnPrevious = findViewById(R.id.btnPrevious)
        btnNext = findViewById(R.id.btnNext)
        btnSubmit = findViewById(R.id.btnSubmitAssessment)

        showQuestion()

        btnPrevious.setOnClickListener {
            if (currentQuestionIndex > 0) {
                saveAnswer()
                currentQuestionIndex--
                showQuestion()
            }
        }

        btnNext.setOnClickListener {
            val selectedId = rgOptions.checkedRadioButtonId
            if (selectedId == -1) {
                Toast.makeText(this, "Please choose an answer before proceeding.", Toast.LENGTH_SHORT).show()
            } else {
                saveAnswer()
                if (currentQuestionIndex < questions.size - 1) {
                    currentQuestionIndex++
                    showQuestion()
                }
            }
        }

        btnSubmit.setOnClickListener {
            val selectedId = rgOptions.checkedRadioButtonId
            if (selectedId == -1) {
                Toast.makeText(this, "Please choose an answer before submitting.", Toast.LENGTH_SHORT).show()
            } else {
                saveAnswer()

                val totalScore = answers.values.sum()
                val phq9Score = answers.filterKeys { it < 9 }.values.sum()
                val gad7Score = answers.filterKeys { it >= 9 }.values.sum()

                val severity = computeSeverity(phq9Score, gad7Score)

                submitToServer(
                    totalScore = totalScore,
                    phq9Score = phq9Score,
                    gad7Score = gad7Score,
                    severity = severity
                )
            }
        }
    }

    private fun showQuestion() {
        tvQuestion.text = "Q${currentQuestionIndex + 1}: ${questions[currentQuestionIndex]}"
        rgOptions.removeAllViews()

        options.forEachIndexed { index, option ->
            val radioButton = RadioButton(this).apply {
                text = option
                textSize = 16f
                setTextColor(resources.getColor(R.color.black, theme))
                id = currentQuestionIndex * 10 + index
                buttonTintList = resources.getColorStateList(R.color.black, theme)
            }
            rgOptions.addView(radioButton)
        }

        answers[currentQuestionIndex]?.let { savedIndex ->
            rgOptions.check(currentQuestionIndex * 10 + savedIndex)
        }

        btnPrevious.isEnabled = currentQuestionIndex > 0
        btnNext.isEnabled = currentQuestionIndex < questions.size - 1
        btnSubmit.visibility = if (currentQuestionIndex == questions.size - 1) Button.VISIBLE else Button.GONE

        btnNext.isEnabled = answers.containsKey(currentQuestionIndex) && currentQuestionIndex < questions.size - 1
        btnSubmit.isEnabled = answers.containsKey(currentQuestionIndex) && currentQuestionIndex == questions.size - 1

        rgOptions.setOnCheckedChangeListener { _, _ ->
            btnNext.isEnabled = currentQuestionIndex < questions.size - 1
            btnSubmit.isEnabled = currentQuestionIndex == questions.size - 1
        }
    }

    private fun saveAnswer() {
        val selectedId = rgOptions.checkedRadioButtonId
        if (selectedId != -1) {
            val selectedIndex = selectedId % 10
            answers[currentQuestionIndex] = selectedIndex
        }
    }

    private fun computeSeverity(phq9: Int, gad7: Int): String {
        // Simple combined rule (you can change to your own)
        val max = maxOf(phq9, gad7)
        return when {
            max < 5 -> "Minimal"
            max < 10 -> "Mild"
            max < 15 -> "Moderate"
            max < 20 -> "Moderately Severe"
            else -> "Severe"
        }
    }

    private fun submitToServer(totalScore: Int, phq9Score: Int, gad7Score: Int, severity: String) {
        val token = session.getToken()
        if (token.isNullOrEmpty()) {
            Toast.makeText(this, "Please login again.", Toast.LENGTH_SHORT).show()
            startActivity(Intent(this, LoginActivity::class.java))
            finish()
            return
        }

        btnSubmit.isEnabled = false

        scope.launch {
            try {
                val req = AssessmentSubmitRequest(
                    assessment_type = "PHQ-9 + GAD-7",
                    score_total = totalScore,
                    phq9_score = phq9Score,
                    gad7_score = gad7Score,
                    severity = severity,
                    answers_json = answers
                )

                val res = withContext(Dispatchers.IO) {
                    RetrofitClient.api.submitAssessment("Bearer $token", req)
                }

                if (res.isSuccessful) {
                    // go to result screen
                    val intent = Intent(this@AssessmentActivity, ResultActivity::class.java).apply {
                        putExtra("TOTAL_SCORE", totalScore)
                        putExtra("PHQ9_SCORE", phq9Score)
                        putExtra("GAD7_SCORE", gad7Score)
                        putExtra("SEVERITY", severity)
                    }
                    startActivity(intent)
                    finish()
                } else {
                    Toast.makeText(this@AssessmentActivity, "Submit failed: ${res.code()}", Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                Toast.makeText(this@AssessmentActivity, "Error: ${e.message}", Toast.LENGTH_SHORT).show()
            } finally {
                btnSubmit.isEnabled = true
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        scope.cancel()
    }
}
