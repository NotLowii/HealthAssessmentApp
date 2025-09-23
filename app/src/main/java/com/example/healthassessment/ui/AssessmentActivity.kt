package com.example.healthassessment.ui

import android.content.Context
import android.os.Bundle
import android.util.TypedValue
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.cardview.widget.CardView
import androidx.core.content.res.ResourcesCompat
import com.example.healthassessment.R
import com.example.healthassessment.data.DatabaseHelper
import com.example.healthassessment.databinding.ActivityAssessmentBinding
import com.google.android.material.dialog.MaterialAlertDialogBuilder

/**
 * Presents GAD-7 and PHQ-9 questionnaires, computes scores and stores the results.
 */
class AssessmentActivity : AppCompatActivity() {
    private lateinit var binding: ActivityAssessmentBinding
    private lateinit var dbHelper: DatabaseHelper
    private val radioGroups = mutableListOf<RadioGroup>()

    private val gadQuestions = listOf(
        "Feeling nervous, anxious, or on edge",
        "Not being able to stop or control worrying",
        "Worrying too much about different things",
        "Trouble relaxing",
        "Being so restless that it is hard to sit still",
        "Becoming easily annoyed or irritable",
        "Feeling afraid as if something awful might happen"
    )

    private val phqQuestions = listOf(
        "Little interest or pleasure in doing things",
        "Feeling down, depressed, or hopeless",
        "Trouble falling or staying asleep, or sleeping too much",
        "Feeling tired or having little energy",
        "Poor appetite or overeating",
        "Feeling bad about yourself — or that you are a failure or have let yourself or your family down",
        "Trouble concentrating on things, such as reading the newspaper or watching television",
        "Moving or speaking so slowly that other people could have noticed? Or the opposite — being so fidgety or restless that you have been moving around a lot more than usual",
        "Thoughts that you would be better off dead, or of hurting yourself in some way"
    )

    private val options = listOf(
        "Not at all" to 0,
        "Several days" to 1,
        "More than half the days" to 2,
        "Nearly every day" to 3
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityAssessmentBinding.inflate(layoutInflater)
        setContentView(binding.root)

        dbHelper =  DatabaseHelper(this)

        val toolbar = findViewById<com.google.android.material.appbar.MaterialToolbar>(R.id.toolbarAssessment)
        setSupportActionBar(toolbar)
        toolbar.setNavigationOnClickListener {
            onBackPressedDispatcher.onBackPressed()
        }


        populateQuestions()

        binding.btnSubmitAssessment.setOnClickListener {
            submitAssessment()
        }
    }

    private fun populateQuestions() {
        val container: LinearLayout = binding.questionContainer

        // Add GAD-7 questions
        for ((index, question) in gadQuestions.withIndex()) {
            val tv = TextView(this)
            tv.text = "GAD-7 Q${index + 1}: $question"
            tv.setPadding(0, 8, 0, 4)
            tv.setTextColor(resources.getColor(android.R.color.white))
            tv.typeface = ResourcesCompat.getFont(this, R.font.roboto_condensed)
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            container.addView(tv)

            val group = RadioGroup(this)
            group.orientation = RadioGroup.VERTICAL
            for ((label, value) in options) {
                val rb = RadioButton(this)
                rb.text = label
                rb.tag = value
                group.addView(rb)
            }
            container.addView(group)
            radioGroups.add(group)
        }

        // Add PHQ-9 questions
        for ((index, question) in phqQuestions.withIndex()) {
            val tv = TextView(this)
            tv.text = "PHQ-9 Q${index + 1}: $question"
            tv.setPadding(0, 16, 0, 4)
            tv.setTextColor(resources.getColor(android.R.color.white))
            tv.typeface = ResourcesCompat.getFont(this, R.font.roboto_condensed)
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            container.addView(tv)

            val group = RadioGroup(this)
            group.orientation = RadioGroup.VERTICAL
            for ((label, value) in options) {
                val rb = RadioButton(this)
                rb.text = label
                rb.tag = value
                group.addView(rb)
            }
            container.addView(group)
            radioGroups.add(group)
        }
    }

    private fun submitAssessment() {
        var gadScore = 0
        var phqScore = 0
        // There are 7 GAD groups followed by 9 PHQ groups
        for (i in radioGroups.indices) {
            val group = radioGroups[i]
            val checkedId = group.checkedRadioButtonId
            if (checkedId == -1) {
                Toast.makeText(this, getString(com.example.healthassessment.R.string.error_required_fields), Toast.LENGTH_SHORT).show()
                return
            }
            val rb = group.findViewById<RadioButton>(checkedId)
            val value = rb.tag as Int
            if (i < gadQuestions.size) {
                gadScore += value
            } else {
                phqScore += value
            }
        }

        val gadCategory = when {
            gadScore <= 4 -> "No to Low risk"
            gadScore <= 9 -> "Mild"
            gadScore <= 14 -> "Moderate"
            else -> "Severe"
        }
        val phqCategory = when {
            phqScore <= 4 -> "None–minimal"
            phqScore <= 9 -> "Mild"
            phqScore <= 14 -> "Moderate"
            phqScore <= 19 -> "Moderately severe"
            else -> "Severe"
        }

        val prefs = getSharedPreferences("health_prefs", Context.MODE_PRIVATE)
        val userId = prefs.getLong("user_id", -1)
        val assessmentId = if (userId != -1L) {
            dbHelper.addAssessment(userId, gadScore, gadCategory, phqScore, phqCategory)
        } else 0L

        // Show results dialog
        val message = getString(com.example.healthassessment.R.string.gad7_result, gadCategory, gadScore) + "\n" +
                getString(com.example.healthassessment.R.string.phq9_result, phqCategory, phqScore)
        MaterialAlertDialogBuilder(this)
            .setTitle("Assessment Result")
            .setMessage(message)
            .setPositiveButton("OK") { dialog, _ ->
                dialog.dismiss()
                // Optionally ask user to fill survey after assessment
                // For simplicity we finish the activity here.
                finish()
            }
            .show()
    }
}
