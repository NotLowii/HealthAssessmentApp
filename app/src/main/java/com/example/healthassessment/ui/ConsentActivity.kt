package com.example.healthassessment.ui

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import com.example.healthassessment.data.DatabaseHelper
import com.example.healthassessment.databinding.ActivityConsentBinding

/**
 * Shows consent information to the user. When the user accepts, a consent record is stored
 * and the main activity is launched.
 */
class ConsentActivity : AppCompatActivity() {

    private lateinit var binding: ActivityConsentBinding
    private lateinit var dbHelper: DatabaseHelper

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityConsentBinding.inflate(layoutInflater)
        setContentView(binding.root)

        dbHelper = DatabaseHelper(this)

        binding.btnAcceptConsent.setOnClickListener {
            val prefs = getSharedPreferences("health_prefs", Context.MODE_PRIVATE)
            val userId = prefs.getLong("user_id", -1)
            if (userId != -1L) {
                dbHelper.addConsent(userId)
            }
            val intent = Intent(this, MainActivity::class.java)
            startActivity(intent)
            finish()
        }
    }
}