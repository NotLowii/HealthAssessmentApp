package com.example.healthassessment.ui

import android.content.Intent
import android.os.Bundle
import android.view.MenuItem
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.ActionBarDrawerToggle
import androidx.appcompat.app.AlertDialog
import androidx.core.view.GravityCompat
import com.example.healthassessment.R
import com.example.healthassessment.data.DatabaseHelper
import com.example.healthassessment.data.network.RetrofitClient
import com.example.healthassessment.databinding.ActivityMainBinding
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.*
import java.util.concurrent.TimeUnit

class MainActivity : BaseActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var toggle: ActionBarDrawerToggle
    private lateinit var dbHelper: DatabaseHelper

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)



        // Check for updates every time the app opens
        val updateManager = UpdateManager(this)
        updateManager.checkForUpdates()

        // Initialize Database Helper
        dbHelper = DatabaseHelper(this)

        // Setup Drawer Toggle
        toggle = ActionBarDrawerToggle(
            this,
            binding.drawerLayout,
            R.string.nav_open,
            R.string.nav_close
        )
        binding.drawerLayout.addDrawerListener(toggle)
        toggle.syncState()

        updateUserInterface()
        setupListeners()
    }

    private fun updateUserInterface() {
        val userId = sessionManager.getUserId()
        val token = sessionManager.getToken()

        if (!token.isNullOrEmpty()) {
            binding.logoutContainer.visibility = View.VISIBLE
        } else {
            binding.logoutContainer.visibility = View.GONE
        }

        val userName = if (userId != -1L) dbHelper.getUsername(userId) ?: "Guest" else "Guest"
        val greeting = getDynamicGreeting()

        binding.welcomeText.text = "$greeting\n$userName"

        // Update Navigation Drawer Header
        val headerView = binding.navView.getHeaderView(0)
        val navUsername = headerView.findViewById<TextView>(R.id.tvNavUsername)
        if (navUsername != null) navUsername.text = userName

        val settingsIcon = headerView.findViewById<ImageView>(R.id.imgSettingsHeader)
        settingsIcon?.setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
            binding.drawerLayout.closeDrawer(GravityCompat.START)
        }
    }

    private fun getDynamicGreeting(): String {
        val calendar = Calendar.getInstance()
        val hour = calendar.get(Calendar.HOUR_OF_DAY)
        return when (hour) {
            in 0..11 -> "GOOD MORNING!"
            in 12..17 -> "GOOD AFTERNOON!"
            else -> "GOOD EVENING!"
        }
    }

    private fun setupListeners() {
        binding.btnMenu.setOnClickListener { binding.drawerLayout.openDrawer(GravityCompat.START) }

        binding.btnLogoutCustom.setOnClickListener {
            sessionManager.clearAuth()
            startActivity(Intent(this, LoginActivity::class.java))
            finish()
        }

        binding.btnGetStarted.setOnClickListener {
            val token = sessionManager.getToken()
            if (token.isNullOrEmpty()) {
                showLoginAlert("You must log in to take an assessment.")
            } else {
                checkAssessmentEligibility()
            }
        }

        binding.fabChat.setOnClickListener {
            val token = sessionManager.getToken()
            if (token.isNullOrEmpty()) {
                showLoginAlert("You must be logged in to chat with the AI.")
            } else {
                startActivity(Intent(this, ChatActivity::class.java))
            }
        }

        binding.navView.setNavigationItemSelectedListener { menuItem ->
            handleNavigationItem(menuItem)
            true
        }
    }

    private fun handleNavigationItem(item: MenuItem) {
        when (item.itemId) {
            R.id.nav_assessment -> binding.btnGetStarted.performClick()
            R.id.nav_chat -> binding.fabChat.performClick()
            R.id.nav_history -> {
                if (sessionManager.getToken().isNullOrEmpty()) {
                    showLoginAlert("You must be logged in to view history.")
                } else {
                    startActivity(Intent(this, HistoryActivity::class.java))
                }
            }
            R.id.nav_guidance -> startActivity(Intent(this, GuidanceActivity::class.java))
            R.id.nav_settings -> startActivity(Intent(this, SettingsActivity::class.java))
        }
        binding.drawerLayout.closeDrawer(GravityCompat.START)
    }

    private fun checkAssessmentEligibility() {
        binding.btnGetStarted.isEnabled = false
        val token = sessionManager.getToken()

        CoroutineScope(Dispatchers.Main).launch {
            try {
                // Fetch assessment history from API
                val response = withContext(Dispatchers.IO) {
                    RetrofitClient.api.getMyAssessments("Bearer $token")
                }

                if (handleAuthError(response.code())) {
                    return@launch
                }

                if (response.isSuccessful && response.body() != null) {
                    val history = response.body()!!
                    if (history.isEmpty()) {
                        checkConsentAndStartAssessment()
                    } else {
                        val latestAssessment = history[0]
                        if (canTakeAssessment(latestAssessment.created_at)) {
                            checkConsentAndStartAssessment()
                        } else {
                            showWeeklyLimitAlert(latestAssessment.created_at)
                        }
                    }
                } else {
                    // Fallback if server error (e.g. offline mode)
                    checkConsentAndStartAssessment()
                }
            } catch (e: Exception) {
                Toast.makeText(this@MainActivity, "Network Error. Proceeding offline.", Toast.LENGTH_SHORT).show()
                checkConsentAndStartAssessment()
            } finally {
                binding.btnGetStarted.isEnabled = true
            }
        }
    }

    private fun canTakeAssessment(lastDateString: String?): Boolean {
        if (lastDateString == null) return true


        val formats = listOf(
            SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US),
            SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US),
            SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
        )

        var lastDate: Date? = null
        for (format in formats) {
            try {
                format.timeZone = TimeZone.getTimeZone("UTC")
                lastDate = format.parse(lastDateString)
                if (lastDate != null) break
            } catch (e: Exception) { continue }
        }

        if (lastDate == null) return true

        // Check if 7 days have passed
        val diff = Date().time - lastDate.time
        val daysDiff = TimeUnit.MILLISECONDS.toDays(diff)
        return daysDiff >= 7
    }

    private fun checkConsentAndStartAssessment() {
        val sp = getSharedPreferences("health_prefs", android.content.Context.MODE_PRIVATE)
        val accepted = sp.getBoolean("assessment_consent_accepted", false)

        if (!accepted) {
            val intent = Intent(this, ConsentActivity::class.java)
            intent.putExtra("type", "assessment")
            startActivity(intent)
        } else {
            startActivity(Intent(this, AssessmentIntroActivity::class.java))
        }
    }

    private fun showWeeklyLimitAlert(lastDateString: String?) {
        AlertDialog.Builder(this)
            .setTitle("Weekly Limit Reached")
            .setMessage("Assessments can only be taken once a week.\nLast assessment: $lastDateString")
            .setPositiveButton("OK", null)
            .show()
    }

    private fun showLoginAlert(message: String) {
        AlertDialog.Builder(this)
            .setTitle("Login Required")
            .setMessage(message)
            .setPositiveButton("Go to Login") { _, _ ->
                startActivity(Intent(this, LoginActivity::class.java))
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    override fun onResume() {
        super.onResume()
        updateUserInterface()
    }

    override fun onBackPressed() {
        if (binding.drawerLayout.isDrawerOpen(GravityCompat.START)) {
            binding.drawerLayout.closeDrawer(GravityCompat.START)
        } else {
            super.onBackPressed()
        }
    }
}