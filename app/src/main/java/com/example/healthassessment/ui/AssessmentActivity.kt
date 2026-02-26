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

    private lateinit var tvAssessmentType: TextView // ✅ Added Assessment Type View
    private lateinit var tvQuestion: TextView
    private lateinit var tvExplanation: TextView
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
        // PHQ-9 (Questions 1-9)
        "Little interest or pleasure in doing things.",
        "Feeling down, depressed, or hopeless.",
        "Trouble falling or staying asleep, or sleeping too much.",
        "Feeling tired or having little energy.",
        "Poor appetite or overeating.",
        "Feeling bad about yourself — or that you are a failure or have let yourself or your family down.",
        "Trouble concentrating on things, such as reading the newspaper or watching television.",
        "Moving or speaking so slowly that other people could have noticed? Or the opposite — being so fidgety or restless that you have been moving around a lot more than usual.",
        "Thoughts that you would be better off dead, or of hurting yourself in some way.",

        // GAD-7 (Questions 10-16)
        "Feeling nervous, anxious, or on edge.",
        "Not being able to stop or control worrying.",
        "Worrying too much about different things.",
        "Trouble relaxing.",
        "Being so restless that it is hard to sit still.",
        "Becoming easily annoyed or irritable.",
        "Feeling afraid as if something awful might happen."
    )

    private val explanations = listOf(
        // PHQ-9 Explanations
        "Think about your hobbies, work, or activities you usually enjoy.",
        "This includes feelings of sadness, emptiness, or frequent crying.",
        "Consider if you are waking up too early, tossing and turning, or sleeping much more than usual.",
        "Even when you haven't done physically exhausting tasks.",
        "Noticeable changes in your eating habits or weight without trying.",
        "Feeling like you are letting others down or experiencing intense feelings of guilt.",
        "Struggling to focus on simple tasks like reading or following a conversation.",
        "Physical restlessness or sluggishness that others might have noticed.",
        "Any thoughts of self-harm or wishing you wouldn't wake up.",

        // GAD-7 Explanations
        "A general sense of anxiety, panic, or being overwhelmed.",
        "When your anxious thoughts feel completely out of your control.",
        "Anxiety about multiple things, big or small, happening in your life.",
        "Feeling physically tense, having tight muscles, or being unable to unwind.",
        "A strong urge to move around due to inner nervous energy.",
        "Having a much shorter temper or getting frustrated easily by small things.",
        "A persistent sense of doom or expecting the worst-case scenario to happen."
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

        tvAssessmentType = findViewById(R.id.tvAssessmentType) // ✅ Bind the new view
        tvQuestion = findViewById(R.id.tvQuestion)
        tvExplanation = findViewById(R.id.tvExplanation)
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

        // Determine if it's PHQ-9 or GAD-7 based on the question index
        val assessmentType = if (currentQuestionIndex < 9) {
            "Assessment Type: PHQ-9"
        } else {
            "Assessment Type: GAD-7"
        }

        // ✅ Inject the text into their respective views
        tvAssessmentType.text = assessmentType
        tvQuestionNumber.text = "QUESTION ${currentQuestionIndex + 1} OF ${questions.size}"

        tvQuestion.text = "Q${currentQuestionIndex + 1}: ${questions[currentQuestionIndex]}"
        tvExplanation.text = explanations[currentQuestionIndex]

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

                if (handleAuthError(res.code())) {
                    btnSubmit.isEnabled = true
                    btnSubmit.text = "Submit Assessment"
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
                    val errorStr = res.errorBody()?.string() ?: "Unknown Server Error"
                    Toast.makeText(this@AssessmentActivity, "Laravel Error: $errorStr", Toast.LENGTH_LONG).show()

                    btnSubmit.isEnabled = true
                    btnSubmit.text = "Submit Assessment"
                }
            } catch (e: Exception) {
                Toast.makeText(this@AssessmentActivity, "App Error: ${e.message}", Toast.LENGTH_LONG).show()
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