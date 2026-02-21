package com.example.healthassessment.ui

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
// Removed unused AppCompatActivity import; BaseActivity handles theme switching
import com.example.healthassessment.data.DatabaseHelper
import com.example.healthassessment.databinding.ActivityConsentBinding


class ConsentActivity : BaseActivity() {

    private lateinit var binding: ActivityConsentBinding
    private lateinit var dbHelper: DatabaseHelper

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityConsentBinding.inflate(layoutInflater)
        setContentView(binding.root)

        dbHelper = DatabaseHelper(this)

        // Determine whether this consent is for an assessment or general use
        val type = intent.getStringExtra("type") ?: ""
        if (type == "assessment") {
            binding.cbNeverShow.visibility = View.VISIBLE
        } else {
            binding.cbNeverShow.visibility = View.GONE
        }

        binding.btnAcceptConsent.setOnClickListener {
            val prefs = getSharedPreferences("health_prefs", Context.MODE_PRIVATE)
            val userId = prefs.getLong("user_id", -1L)
            if (userId != -1L) {
                dbHelper.addConsent(userId)
            }

            if (type == "assessment") {
                val neverShow = binding.cbNeverShow.isChecked
                prefs.edit()
                    .putBoolean("assessment_consent_accepted", true)
                    .putBoolean("assessment_consent_never_show_again", neverShow)
                    .apply()
                // Launch intro before assessment
                startActivity(Intent(this, AssessmentIntroActivity::class.java))
            } else {
                prefs.edit().putBoolean("general_consent_accepted", true).apply()
                startActivity(Intent(this, MainActivity::class.java))
            }
            finish()
        }

        binding.btnDisagreeConsent.setOnClickListener {
            // Simply close if user disagrees
            finish()
        }
    }
}