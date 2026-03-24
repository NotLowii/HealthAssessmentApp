package com.example.healthassessment.ui

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import com.example.healthassessment.data.network.RetrofitClient
import com.example.healthassessment.data.session.SessionManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat

open class BaseActivity : AppCompatActivity() {

    lateinit var sessionManager: SessionManager

    // --- SECURE INACTIVITY TIMEOUT LOGIC ---
    private val INACTIVITY_TIMEOUT_MS = 30 * 60 * 1000L
    private val inactivityHandler = Handler(Looper.getMainLooper())
    private val inactivityRunnable = Runnable {
        if (!sessionManager.getToken().isNullOrEmpty()) {
            Toast.makeText(this, "Session expired due to inactivity.", Toast.LENGTH_LONG).show()
            performForceLogout()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val prefs = getSharedPreferences("health_prefs", Context.MODE_PRIVATE)
        val darkMode = prefs.getBoolean("dark_mode", false)
        val mode = if (darkMode) AppCompatDelegate.MODE_NIGHT_YES else AppCompatDelegate.MODE_NIGHT_NO
        AppCompatDelegate.setDefaultNightMode(mode)

        super.onCreate(savedInstanceState)
        sessionManager = SessionManager(this)

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(android.R.id.content)) { view, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())

            // Apply padding to the entire activity content
            view.setPadding(
                systemBars.left,
                systemBars.top,
                systemBars.right,
                systemBars.bottom
            )
            insets
        }
    }

    override fun onResume() {
        super.onResume()
        checkSessionValidity()

        // BACKGROUND SECURITY: Check if they were minimized for more than 30 mins
        val lastActive = sessionManager.prefs.getLong("LAST_ACTIVE_TIME", System.currentTimeMillis())
        if (System.currentTimeMillis() - lastActive > INACTIVITY_TIMEOUT_MS && !sessionManager.getToken().isNullOrEmpty()) {
            Toast.makeText(this, "Session expired. Please log in again for your security.", Toast.LENGTH_LONG).show()
            performForceLogout()
            return // Stop execution so they don't see protected data
        }

        // Start the timer for the active screen
        startInactivityTimer()
    }

    override fun onPause() {
        super.onPause()
        stopInactivityTimer()
        // Record the exact time the app is minimized or the activity changes
        sessionManager.prefs.edit().putLong("LAST_ACTIVE_TIME", System.currentTimeMillis()).apply()
    }

    // FOREGROUND SECURITY: Detects ANY touch, scroll, or typing on the screen
    override fun onUserInteraction() {
        super.onUserInteraction()
        resetInactivityTimer()
    }

    private fun startInactivityTimer() {
        inactivityHandler.postDelayed(inactivityRunnable, INACTIVITY_TIMEOUT_MS)
    }

    private fun stopInactivityTimer() {
        inactivityHandler.removeCallbacks(inactivityRunnable)
    }

    private fun resetInactivityTimer() {
        stopInactivityTimer()
        startInactivityTimer()
    }

    private fun checkSessionValidity() {
        val token = sessionManager.getToken()
        if (token.isNullOrEmpty()) return

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val response = RetrofitClient.api.getUserProfile("Bearer $token")

                withContext(Dispatchers.Main) {
                    if (response.code() == 401 || response.code() == 403) {
                        performForceLogout()
                        return@withContext
                    }

                    if (response.isSuccessful && response.body() != null) {
                        val user = response.body()!!
                        val status = user.is_active?.toString()?.lowercase() ?: "1"

                        if (status == "0" || status == "false") {
                            Toast.makeText(this@BaseActivity, "Account deactivated by admin.", Toast.LENGTH_LONG).show()
                            performForceLogout()
                        }
                    }
                }
            } catch (e: Exception) {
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

        // ✅ BUG FIX: Changed LoginActivity to AuthActivity to match your new modal structure!
        val intent = Intent(this, AuthActivity::class.java)
        intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        startActivity(intent)
        finish()
    }
}