package com.example.healthassessment.ui

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.example.healthassessment.data.DatabaseHelper
import com.example.healthassessment.databinding.ActivityLoginBinding

/**
 * Login screen for the app. This activity allows the user to enter a username and password.
 * For simplicity, this example creates a new user record upon login if the username does not exist.
 */
class LoginActivity : AppCompatActivity() {

    private lateinit var binding: ActivityLoginBinding
    private lateinit var dbHelper: DatabaseHelper

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityLoginBinding.inflate(layoutInflater)
        setContentView(binding.root)

        dbHelper = DatabaseHelper(this)

        binding.btnLogin.setOnClickListener {
            val username = binding.etUsername.text?.toString()?.trim()
            val password = binding.etPassword.text?.toString()?.trim()
            if (username.isNullOrEmpty() || password.isNullOrEmpty()) {
                Toast.makeText(this, "Please enter username and password", Toast.LENGTH_SHORT).show()
            } else {
                val userId = dbHelper.addUser(username, password)
                // Save user ID for later use in SharedPreferences
                val prefs = getSharedPreferences("health_prefs", Context.MODE_PRIVATE)
                prefs.edit().putLong("user_id", userId).apply()
                // Start consent activity
                val intent = Intent(this, ConsentActivity::class.java)
                startActivity(intent)
                finish()
            }
        }
    }
}