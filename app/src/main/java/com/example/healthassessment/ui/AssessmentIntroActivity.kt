package com.example.healthassessment.ui

import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.TextView
import com.example.healthassessment.R

class AssessmentIntroActivity : BaseActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_assessment_intro)

        // Set up the top app bar
        val toolbar = findViewById<com.google.android.material.appbar.MaterialToolbar>(R.id.toolbarAssessmentIntro)
        setSupportActionBar(toolbar)
        toolbar.setNavigationOnClickListener { onBackPressedDispatcher.onBackPressed() }

        val tvIntro: TextView = findViewById(R.id.tvAssessmentIntro)
        tvIntro.text = """
            The PHQ‑9 (Patient Health Questionnaire) and GAD‑7 (General Anxiety Disorder) questionnaires
            are widely used clinical tools designed to screen for depression and anxiety.

            Each assessment asks about your experiences over the last two weeks. Your responses help
            gauge the severity of symptoms and can guide discussions with healthcare professionals.

            This self‑assessment is not a diagnosis but can provide insight into your current mental well‑being.
        """.trimIndent()

        // Start assessment on button click
        findViewById<Button>(R.id.btnStartAssessment).setOnClickListener {
            startActivity(Intent(this, AssessmentActivity::class.java))
            finish()
        }
    }
}