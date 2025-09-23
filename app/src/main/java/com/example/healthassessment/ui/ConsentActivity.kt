package com.example.healthassessment.ui

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import com.example.healthassessment.data.DatabaseHelper
import com.example.healthassessment.databinding.ActivityConsentBinding

class ConsentActivity : AppCompatActivity() {

    private lateinit var binding: ActivityConsentBinding
    private lateinit var dbHelper: DatabaseHelper

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityConsentBinding.inflate(layoutInflater)
        setContentView(binding.root)

        dbHelper = DatabaseHelper(this)

        // I Agree button
        binding.btnAcceptConsent.setOnClickListener {
            val prefs = getSharedPreferences("health_prefs", Context.MODE_PRIVATE)
            val userId = prefs.getLong("user_id", -1L)
            if (userId != -1L) {
                dbHelper.addConsent(userId) // Save consent in DB
            }
            // Proceed to MainActivity
            startActivity(Intent(this, MainActivity::class.java))
            finish()
        }

        // I Don't Agree button
        binding.btnDisagreeConsent.setOnClickListener {
            // Close app gracefully
            finishAffinity() // closes all activities
        }
    }
}
