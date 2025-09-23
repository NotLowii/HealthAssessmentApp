package com.example.healthassessment.ui

import android.annotation.SuppressLint
import android.content.Intent
import android.os.Bundle
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import com.example.healthassessment.R

class AssessmentActivity : AppCompatActivity() {

    private lateinit var tvQuestion: TextView
    private lateinit var rgOptions: RadioGroup
    private lateinit var btnPrevious: Button
    private lateinit var btnNext: Button
    private lateinit var btnSubmit: Button

    private var currentQuestionIndex = 0
    private val answers = mutableMapOf<Int, Int>()

    // ✅ PHQ-9 + GAD-7 questions combined (16 total)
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

    // ✅ Standard response options for PHQ-9 / GAD-7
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

        val toolbar = findViewById<com.google.android.material.appbar.MaterialToolbar>(R.id.toolbarAssessment)
        setSupportActionBar(toolbar)

        // Enable the back arrow
        supportActionBar?.setDisplayHomeAsUpEnabled(true)

        // Handle the back arrow click
        toolbar.setNavigationOnClickListener {
            onBackPressed() // or finish()
        }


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
            if (currentQuestionIndex < questions.size - 1) {
                saveAnswer()
                currentQuestionIndex++
                showQuestion()
            }
        }

        btnSubmit.setOnClickListener {
            saveAnswer()
            val totalScore = answers.values.sum()

            val phq9Score = answers.filterKeys { it < 9 }.values.sum()
            val gad7Score = answers.filterKeys { it >= 9 }.values.sum()

            val intent = Intent(this, ResultActivity::class.java).apply {
                putExtra("TOTAL_SCORE", totalScore)
                putExtra("PHQ9_SCORE", phq9Score)
                putExtra("GAD7_SCORE", gad7Score)
            }
            startActivity(intent)
            finish()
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
                id = currentQuestionIndex * 10 + index   // ✅ unique ID
                buttonTintList = resources.getColorStateList(R.color.black, theme)
            }
            rgOptions.addView(radioButton)
        }

        // ✅ Restore previous selection if exists
        answers[currentQuestionIndex]?.let { savedIndex ->
            rgOptions.check(currentQuestionIndex * 10 + savedIndex)
        }

        btnPrevious.isEnabled = currentQuestionIndex > 0
        btnNext.isEnabled = currentQuestionIndex < questions.size - 1
        btnSubmit.visibility = if (currentQuestionIndex == questions.size - 1) Button.VISIBLE else Button.GONE
    }

    private fun saveAnswer() {
        val selectedId = rgOptions.checkedRadioButtonId
        if (selectedId != -1) {
            val selectedIndex = selectedId % 10   // ✅ extract index (0–3)
            answers[currentQuestionIndex] = selectedIndex
        }
    }
}
