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
            The PHQ-9 (Patient Health Questionnaire) and GAD-7 (Generalized Anxiety Disorder) are widely used clinical tools designed to screen for depression and anxiety.
        
            While this self-assessment is not a medical diagnosis, it offers valuable insight into your current mental well-being and can help guide discussions with healthcare professionals.
        
            Your responses are strictly private and will be used to provide personalized support. Please answer honestly based on how you have felt over the past two weeks.
        """.trimIndent()

        // Start assessment on button click
        findViewById<Button>(R.id.btnStartAssessment).setOnClickListener {
            startActivity(Intent(this, AssessmentActivity::class.java))
            finish()
        }
    }
}