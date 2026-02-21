package com.example.healthassessment.ui

import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.example.healthassessment.R

class ResultActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_result)

        val tvResultTitle = findViewById<TextView>(R.id.tvResultTitle)
        val tvResultDetails = findViewById<TextView>(R.id.tvResultDetails)
        val btnFinish = findViewById<Button>(R.id.btnFinish)
        val btnChatAI = findViewById<Button>(R.id.btnChatAI)

        val phq9Score = intent.getIntExtra("PHQ9_SCORE", 0)
        val gad7Score = intent.getIntExtra("GAD7_SCORE", 0)
        val severity = intent.getStringExtra("SEVERITY") ?: ""


        btnFinish.setOnClickListener {
            val intent = Intent(this, MainActivity::class.java)
            intent.flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NEW_TASK
            startActivity(intent)
            finish()
        }

        btnChatAI.setOnClickListener {
            startActivity(Intent(this, ChatActivity::class.java))
        }

        val phq9Interpretation = when {
            phq9Score < 5 -> "Minimal depression"
            phq9Score < 10 -> "Mild depression"
            phq9Score < 15 -> "Moderate depression"
            phq9Score < 20 -> "Moderately severe depression"
            else -> "Severe depression"
        }

        val gad7Interpretation = when {
            gad7Score < 5 -> "Minimal anxiety"
            gad7Score < 10 -> "Mild anxiety"
            gad7Score < 15 -> "Moderate anxiety"
            else -> "Severe anxiety"
        }

        tvResultTitle.text = "Your Assessment Results"
        tvResultDetails.text =
            "PHQ-9 Score: $phq9Score → $phq9Interpretation\n\n" +
                    "GAD-7 Score: $gad7Score → $gad7Interpretation\n\n" +
                    (if (severity.isNotEmpty()) "Overall Severity: $severity" else "")

        btnFinish.setOnClickListener {
            startActivity(Intent(this, MainActivity::class.java))
            finish()
        }

        btnChatAI.setOnClickListener {
            startActivity(Intent(this, ChatActivity::class.java))
        }
    }
}
