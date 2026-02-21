package com.example.healthassessment.ui

import android.annotation.SuppressLint
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.*
import com.example.healthassessment.R
import com.example.healthassessment.data.network.RetrofitClient
import com.example.healthassessment.data.network.dto.AssessmentSubmitRequest
import kotlinx.coroutines.*

class AssessmentActivity : BaseActivity() {

    private lateinit var tvQuestion: TextView
    private lateinit var rgOptions: RadioGroup
    private lateinit var btnPrevious: Button
    private lateinit var btnNext: Button
    private lateinit var btnSubmit: Button
    private lateinit var progressBar: com.google.android.material.progressindicator.LinearProgressIndicator
    private lateinit var tvQuestionNumber: TextView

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

    private val options = listOf("Not at all", "Several days", "More than half the days", "Nearly every day")

    @SuppressLint("MissingInflatedId")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_assessment)

        val toolbar = findViewById<com.google.android.material.appbar.MaterialToolbar>(R.id.toolbarAssessment)
        setSupportActionBar(toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        toolbar.setNavigationOnClickListener { onBackPressedDispatcher.onBackPressed() }

        tvQuestion = findViewById(R.id.tvQuestion)
        rgOptions = findViewById(R.id.rgOptions)
        btnPrevious = findViewById(R.id.btnPrevious)
        btnNext = findViewById(R.id.btnNext)
        btnSubmit = findViewById(R.id.btnSubmitAssessment)
        progressBar = findViewById(R.id.progressBar)
        tvQuestionNumber = findViewById(R.id.tvQuestionNumber)

        showQuestion()

        btnPrevious.setOnClickListener {
            if (currentQuestionIndex > 0) {
                saveAnswer()
                currentQuestionIndex--
                showQuestion()
            }
        }

        btnNext.setOnClickListener {
            saveAnswer()
            if (currentQuestionIndex < questions.size - 1) {
                currentQuestionIndex++
                showQuestion()
            }
        }

        btnSubmit.setOnClickListener {
            saveAnswer()
            calculateAndSubmit()
        }
    }

    private fun showQuestion() {
        val progress = ((currentQuestionIndex + 1) * 100) / questions.size
        progressBar.progress = progress
        tvQuestionNumber.text = "QUESTION ${currentQuestionIndex + 1} OF ${questions.size}"
        tvQuestion.text = "Q${currentQuestionIndex + 1}: ${questions[currentQuestionIndex]}"

        rgOptions.setOnCheckedChangeListener(null)
        rgOptions.removeAllViews()
        rgOptions.clearCheck()

        options.forEach { option ->
            val radioButton = RadioButton(this).apply {
                text = option
                textSize = 16f
                setPadding(20, 30, 20, 30)
                layoutParams = RadioGroup.LayoutParams(RadioGroup.LayoutParams.MATCH_PARENT, RadioGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = 16 }
            }
            rgOptions.addView(radioButton)
        }

        var isAnswered = false
        answers[currentQuestionIndex]?.let { savedIndex ->
            (rgOptions.getChildAt(savedIndex) as? RadioButton)?.isChecked = true
            isAnswered = true
        }

        btnPrevious.isEnabled = currentQuestionIndex > 0
        val isLastQuestion = currentQuestionIndex == questions.size - 1

        if (isLastQuestion) {
            btnNext.visibility = View.GONE
            btnSubmit.visibility = View.VISIBLE
            btnSubmit.isEnabled = isAnswered
        } else {
            btnNext.visibility = View.VISIBLE
            btnSubmit.visibility = View.GONE
            btnNext.isEnabled = isAnswered
        }

        rgOptions.setOnCheckedChangeListener { _, checkedId ->
            val hasSelection = checkedId != -1
            if (isLastQuestion) btnSubmit.isEnabled = hasSelection else btnNext.isEnabled = hasSelection
        }
    }

    private fun saveAnswer() {
        val selectedId = rgOptions.checkedRadioButtonId
        if (selectedId != -1) {
            val selectedView = rgOptions.findViewById<View>(selectedId)
            val selectedIndex = rgOptions.indexOfChild(selectedView)
            answers[currentQuestionIndex] = selectedIndex
        }
    }

    private fun calculateAndSubmit() {
        val totalScore = answers.values.sum()
        val phq9Score = answers.filterKeys { it < 9 }.values.sum()
        val gad7Score = answers.filterKeys { it >= 9 }.values.sum()
        val severity = computeSeverity(phq9Score, gad7Score)

        submitToServer(totalScore, phq9Score, gad7Score, severity)
    }

    private fun computeSeverity(phq9: Int, gad7: Int): String {
        val scoreToCheck = maxOf(phq9, gad7)
        return when {
            scoreToCheck <= 4 -> "Minimal"
            scoreToCheck <= 9 -> "Mild"
            scoreToCheck <= 14 -> "Moderate"
            scoreToCheck <= 19 -> "Moderately Severe"
            else -> "Severe"
        }
    }

    private fun submitToServer(totalScore: Int, phq9Score: Int, gad7Score: Int, severity: String) {
        val token = sessionManager.getToken()
        if (token.isNullOrEmpty()) {
            Toast.makeText(this, "Please login again.", Toast.LENGTH_SHORT).show()
            startActivity(Intent(this, LoginActivity::class.java))
            finish()
            return
        }

        btnSubmit.isEnabled = false
        btnSubmit.text = "Submitting..."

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

                // ✅ 2. SECURITY CHECK
                if (handleAuthError(res.code())) {
                    return@launch
                }

                if (res.isSuccessful) {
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
                    btnSubmit.isEnabled = true
                    btnSubmit.text = "Submit Assessment"
                }
            } catch (e: Exception) {
                Toast.makeText(this@AssessmentActivity, "Error: ${e.message}", Toast.LENGTH_SHORT).show()
                btnSubmit.isEnabled = true
                btnSubmit.text = "Submit Assessment"
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        scope.cancel()
    }
}