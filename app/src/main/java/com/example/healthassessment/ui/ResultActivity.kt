package com.example.healthassessment.ui

import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.os.Bundle
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.example.healthassessment.R
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView

class ResultActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_result)

        // Setup Toolbar Navigation
        val toolbar = findViewById<com.google.android.material.appbar.MaterialToolbar>(R.id.toolbarResult)
        toolbar.setNavigationOnClickListener {
            goToDashboard()
        }

        // Bind UI Elements
        val tvPhq9Score = findViewById<TextView>(R.id.tvPhq9Score)
        val tvPhq9Label = findViewById<TextView>(R.id.tvPhq9Label)
        val tvGad7Score = findViewById<TextView>(R.id.tvGad7Score)
        val tvGad7Label = findViewById<TextView>(R.id.tvGad7Label)
        val tvOverallSeverity = findViewById<TextView>(R.id.tvOverallSeverity)
        val tvComfortMessage = findViewById<TextView>(R.id.tvComfortMessage)

        // ✅ CRITICAL FIX: This is now a MaterialCardView, matching the 3D XML!
        val llComfortBox = findViewById<MaterialCardView>(R.id.llComfortBox)

        val btnFinish = findViewById<MaterialButton>(R.id.btnFinish)
        val btnChatAI = findViewById<MaterialButton>(R.id.btnChatAI)

        // Get Data from Intent
        val phq9Score = intent.getIntExtra("PHQ9_SCORE", 0)
        val gad7Score = intent.getIntExtra("GAD7_SCORE", 0)
        val severity = intent.getStringExtra("SEVERITY") ?: "Minimal"

        // Setup Interpretations
        val phq9Interpretation = when {
            phq9Score < 5 -> "Minimal"
            phq9Score < 10 -> "Mild"
            phq9Score < 15 -> "Moderate"
            phq9Score < 20 -> "Moderately Severe"
            else -> "Severe"
        }

        val gad7Interpretation = when {
            gad7Score < 5 -> "Minimal"
            gad7Score < 10 -> "Mild"
            gad7Score < 15 -> "Moderate"
            else -> "Severe"
        }

        // Apply Scores and Labels to UI
        tvPhq9Score.text = phq9Score.toString()
        tvPhq9Label.text = phq9Interpretation

        tvGad7Score.text = gad7Score.toString()
        tvGad7Label.text = gad7Interpretation

        tvOverallSeverity.text = severity.uppercase()

        // Generate Dynamic Color and Comfort Message (with ACC Care mentioned)
        when (severity) {
            "Minimal" -> {
                tvOverallSeverity.setTextColor(Color.parseColor("#11AB49"))
                tvOverallSeverity.backgroundTintList = ColorStateList.valueOf(Color.parseColor("#E8F5E9"))

                // ✅ Changed to setCardBackgroundColor to work with the new MaterialCardView
                llComfortBox.setCardBackgroundColor(Color.parseColor("#E8F5E9"))
                tvComfortMessage.text = "Your results show minimal signs of distress. Keep up your healthy routines and take time to relax. You can also chat with our AI Chatbot, ACC Care, for daily wellness tips!"
            }
            "Mild" -> {
                tvOverallSeverity.setTextColor(Color.parseColor("#1976D2"))
                tvOverallSeverity.backgroundTintList = ColorStateList.valueOf(Color.parseColor("#E3F2FD"))

                llComfortBox.setCardBackgroundColor(Color.parseColor("#E3F2FD"))
                tvComfortMessage.text = "You are experiencing some mild symptoms. Be kind to yourself and monitor how you feel. For extra support and coping strategies, you can chat with our AI Chatbot, ACC Care."
            }
            "Moderate" -> {
                tvOverallSeverity.setTextColor(Color.parseColor("#F57C00"))
                tvOverallSeverity.backgroundTintList = ColorStateList.valueOf(Color.parseColor("#FFF3E0"))

                llComfortBox.setCardBackgroundColor(Color.parseColor("#FFF3E0"))
                tvComfortMessage.text = "Your results indicate moderate symptoms. Consider taking a step back to breathe and practice coping strategies. You can always chat with our AI Chatbot, ACC Care, to vent or find helpful exercises."
            }
            "Moderately Severe", "Severe" -> {
                tvOverallSeverity.setTextColor(Color.parseColor("#D32F2F"))
                tvOverallSeverity.backgroundTintList = ColorStateList.valueOf(Color.parseColor("#FFEBEE"))

                llComfortBox.setCardBackgroundColor(Color.parseColor("#FFEBEE"))
                tvComfortMessage.text = "You are experiencing significant symptoms right now. Please know that you don't have to carry this alone. We strongly recommend reaching out to the Guidance Office. In the meantime, you can chat with our AI Chatbot, ACC Care, for immediate comforting exercises."
            }
        }

        // Button Clicks
        btnFinish.setOnClickListener {
            goToDashboard()
        }

        btnChatAI.setOnClickListener {
            startActivity(Intent(this, ChatActivity::class.java))
        }
    }

    // Helper to safely navigate back
    private fun goToDashboard() {
        val intent = Intent(this, MainActivity::class.java)
        intent.flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NEW_TASK
        startActivity(intent)
        finish()
    }

    // Capture the hardware back button
    override fun onBackPressed() {
        goToDashboard()
    }
}