package com.example.healthassessment.ui

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import com.example.healthassessment.ui.LoginActivity
import com.example.healthassessment.data.network.RetrofitClient
import com.example.healthassessment.data.session.SessionManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

open class BaseActivity : AppCompatActivity() {

    lateinit var sessionManager: SessionManager

    override fun onCreate(savedInstanceState: Bundle?) {
        val prefs = getSharedPreferences("health_prefs", Context.MODE_PRIVATE)
        val darkMode = prefs.getBoolean("dark_mode", false)
        val mode = if (darkMode) AppCompatDelegate.MODE_NIGHT_YES else AppCompatDelegate.MODE_NIGHT_NO
        AppCompatDelegate.setDefaultNightMode(mode)

        super.onCreate(savedInstanceState)
        sessionManager = SessionManager(this)
    }

    override fun onResume() {
        super.onResume()
        checkSessionValidity()
    }

    private fun checkSessionValidity() {
        val token = sessionManager.getToken()
        if (token.isNullOrEmpty()) return

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val response = RetrofitClient.api.getUserProfile("Bearer $token")

                withContext(Dispatchers.Main) {
                    // 1. Handle 401/403 (Token Expired)
                    if (response.code() == 401 || response.code() == 403) {
                        performForceLogout()
                        return@withContext
                    }

                    // 2. Handle User Status Check
                    if (response.isSuccessful && response.body() != null) {
                        val user = response.body()!!

                        // Convert to string and Lowercase to handle "False", "false", 0, "0"
                        val status = user.is_active?.toString()?.lowercase() ?: "1"

                        // CHECK FOR BOTH "0" AND "false"
                        if (status == "0" || status == "false") {
                            Toast.makeText(this@BaseActivity, "Account deactivated by admin.", Toast.LENGTH_LONG).show()
                            performForceLogout()
                        }
                    }
                }
            } catch (e: Exception) {
                // Log error but don't crash
                Log.e("BaseActivity", "Check failed: ${e.message}")
            }
        }
    }

    fun handleAuthError(responseCode: Int): Boolean {
        if (responseCode == 401 || responseCode == 403) {
            performForceLogout()
            return true
        }
        return false
    }

    private fun performForceLogout() {
        if (sessionManager.getToken().isNullOrEmpty()) return

        sessionManager.clearAuth()
        val chatPrefs = getSharedPreferences("acc_chat_prefs", Context.MODE_PRIVATE)
        chatPrefs.edit().clear().apply()

        val intent = Intent(this, LoginActivity::class.java)
        intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        startActivity(intent)
        finish()
    }


}