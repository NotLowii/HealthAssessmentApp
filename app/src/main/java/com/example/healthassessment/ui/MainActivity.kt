package com.example.healthassessment.ui

import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Color
import android.os.Bundle
import android.view.MenuItem
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.ActionBarDrawerToggle
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen // ✨ NEW: Splash Screen Import
import androidx.core.view.GravityCompat
import com.example.healthassessment.R
import com.example.healthassessment.data.DatabaseHelper
import com.example.healthassessment.data.network.RetrofitClient
import com.example.healthassessment.databinding.ActivityMainBinding
import com.google.android.material.button.MaterialButton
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
        // ✨ NEW: This MUST be called before super.onCreate() to trigger the aesthetic animation
        val splashScreen = installSplashScreen()

        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val updateManager = UpdateManager(this)
        updateManager.checkForUpdates()

        dbHelper = DatabaseHelper(this)

        toggle = ActionBarDrawerToggle(this, binding.drawerLayout, R.string.nav_open, R.string.nav_close)
        binding.drawerLayout.addDrawerListener(toggle)
        toggle.syncState()

        // ✨ AESTHETIC PARALLAX PUSH EFFECT
        binding.drawerLayout.setScrimColor(Color.parseColor("#20000000"))
        binding.drawerLayout.addDrawerListener(object : androidx.drawerlayout.widget.DrawerLayout.SimpleDrawerListener() {
            override fun onDrawerSlide(drawerView: View, slideOffset: Float) {
                super.onDrawerSlide(drawerView, slideOffset)
                // Pushes the main content to the right as the drawer opens
                binding.mainContentContainer.translationX = drawerView.width * slideOffset * 0.8f
            }
            override fun onDrawerClosed(drawerView: View) {
                super.onDrawerClosed(drawerView)
                binding.mainContentContainer.translationX = 0f
            }
        })

        updateUserInterface()
        setupListeners()
    }

    private fun updateUserInterface() {
        val userId = sessionManager.getUserId()
        val token = sessionManager.getToken()

        // Always show the container
        binding.logoutContainer.visibility = View.VISIBLE

        // DYNAMIC UI: User vs Guest State
        if (!token.isNullOrEmpty()) {
            // --- LOGGED IN STATE ---
            binding.btnLogoutCustom.apply {
                text = "Sign Out"
                setTextColor(Color.parseColor("#D32F2F")) // Professional Red
                backgroundTintList = ColorStateList.valueOf(Color.parseColor("#FFFFFF"))
                strokeWidth = 3
                strokeColor = ColorStateList.valueOf(Color.parseColor("#F0F0F0"))
                setIconResource(android.R.drawable.ic_lock_power_off)
                iconTint = ColorStateList.valueOf(Color.parseColor("#D32F2F"))
            }
        } else {
            // --- GUEST STATE ---
            binding.btnLogoutCustom.apply {
                text = "Log In / Register"
                setTextColor(Color.WHITE)
                backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(this@MainActivity, R.color.purple_700))
                strokeWidth = 0
                setIconResource(R.drawable.ic_login)
                iconTint = ColorStateList.valueOf(Color.WHITE)
            }
        }

        val userName = if (userId != -1L) dbHelper.getUsername(userId) else null

        // 1. The Big Header Text is ALWAYS just the greeting now
        binding.welcomeText.text = getDynamicGreeting()

        // 2. The Oval Badge is ALWAYS visible, but the text adapts
        binding.badgeGuestMode.visibility = View.VISIBLE
        if (!userName.isNullOrEmpty()) {
            binding.tvUserBadgeText.text = userName.uppercase()
        } else {
            binding.tvUserBadgeText.text = "GUEST MODE"
        }

        // Update Navigation Drawer Header
        val headerView = binding.navView.getHeaderView(0)

        // Use a default text if the userName is null, so it doesn't look completely empty for guests
        headerView.findViewById<TextView>(R.id.tvNavUsername)?.text = userName ?: "Welcome!"

        // Settings Icon Logic in Header
        headerView.findViewById<ImageView>(R.id.imgSettingsHeader)?.setOnClickListener {
            binding.drawerLayout.closeDrawer(GravityCompat.START)
            if (sessionManager.getToken().isNullOrEmpty()) {
                showLoginAlert("You must log in to access Settings.")
            } else {
                startActivity(Intent(this, SettingsActivity::class.java))
            }
        }
    }

    private fun getDynamicGreeting(): String {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        return when (hour) {
            in 0..11 -> "GOOD MORNING!"
            in 12..17 -> "GOOD AFTERNOON!"
            else -> "GOOD EVENING!"
        }
    }

    private fun setupListeners() {
        binding.btnMenu.setOnClickListener { binding.drawerLayout.openDrawer(GravityCompat.START) }

        // ✨ NEW: Handle Info button click to show About Dialog
        binding.btnInfoMain.setOnClickListener { showAboutDialog() }

        binding.btnLogoutCustom.setOnClickListener {
            if (!sessionManager.getToken().isNullOrEmpty()) {
                sessionManager.clearAuth()
                Toast.makeText(this, "Signed out successfully", Toast.LENGTH_SHORT).show()
                startActivity(Intent(this, AuthActivity::class.java))
                finish()
            } else {
                // Just send them to login without finishing
                startActivity(Intent(this, AuthActivity::class.java))
            }
        }

        binding.btnGetStarted.setOnClickListener {
            if (sessionManager.getToken().isNullOrEmpty()) {
                showLoginAlert("You must log in to take an assessment.")
            } else {
                checkAssessmentEligibility()
            }
        }

        binding.fabChat.setOnClickListener {
            if (sessionManager.getToken().isNullOrEmpty()) {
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

    // ✨ NEW: Function to inflate and show your About Dialog
    private fun showAboutDialog() {
        val dialogView = layoutInflater.inflate(R.layout.dialog_about_app, null)
        val dialog = AlertDialog.Builder(this)
            .setView(dialogView)
            .create()

        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)

        // Try to fetch app version dynamically, default to 1.0.0 if failed
        val versionText = dialogView.findViewById<TextView>(R.id.tvAppVersion)
        try {
            val pInfo = packageManager.getPackageInfo(packageName, 0)
            val version = pInfo.versionName
            versionText.text = "Version $version"
        } catch (e: PackageManager.NameNotFoundException) {
            versionText.text = "Version 1.0.0"
        }

        val btnClose = dialogView.findViewById<MaterialButton>(R.id.btnCloseAbout)
        btnClose.setOnClickListener {
            dialog.dismiss()
        }

        dialog.show()
    }

    private fun handleNavigationItem(item: MenuItem) {
        when (item.itemId) {
            R.id.nav_assessment -> binding.btnGetStarted.performClick()
            R.id.nav_chat -> binding.fabChat.performClick()
            R.id.nav_history -> {
                if (sessionManager.getToken().isNullOrEmpty()) showLoginAlert("You must be logged in to view history.")
                else startActivity(Intent(this, HistoryActivity::class.java))
            }
            R.id.nav_settings -> {
                if (sessionManager.getToken().isNullOrEmpty()) showLoginAlert("You must log in to access Settings.")
                else startActivity(Intent(this, SettingsActivity::class.java))
            }
            R.id.nav_guidance -> {
                startActivity(Intent(this, GuidanceActivity::class.java))
            }
        }
        binding.drawerLayout.closeDrawer(GravityCompat.START)
    }

    private fun checkAssessmentEligibility() {
        binding.btnGetStarted.isEnabled = false
        val token = sessionManager.getToken()

        CoroutineScope(Dispatchers.Main).launch {
            try {
                val response = withContext(Dispatchers.IO) {
                    RetrofitClient.api.getMyAssessments("Bearer $token")
                }

                if (response.isSuccessful && response.body() != null) {
                    val history = response.body()!!
                    if (history.isEmpty() || canTakeAssessment(history[0].created_at)) {
                        checkConsentAndStartAssessment()
                    } else {
                        showWeeklyLimitAlert(history[0].created_at)
                    }
                } else {
                    checkConsentAndStartAssessment()
                }
            } catch (e: Exception) {
                Toast.makeText(this@MainActivity, "Connection Error", Toast.LENGTH_SHORT).show()
            } finally {
                binding.btnGetStarted.isEnabled = true
            }
        }
    }

    private fun canTakeAssessment(lastDateString: String?): Boolean {
        if (lastDateString == null) return true
        val format = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
        return try {
            val lastDate = format.parse(lastDateString)
            val diff = Date().time - (lastDate?.time ?: 0L)
            TimeUnit.MILLISECONDS.toDays(diff) >= 7
        } catch (e: Exception) { true }
    }

    // ✨ UPDATED: Triggers the new modal instead of an Activity
    private fun checkConsentAndStartAssessment() {
        val accepted = getSharedPreferences("health_prefs", MODE_PRIVATE).getBoolean("assessment_consent_accepted", false)
        if (!accepted) {
            showConsentModal()
        } else {
            startActivity(Intent(this, AssessmentIntroActivity::class.java))
        }
    }

    // ✨ NEW: The logic for rendering the dialog_consent.xml modal
    private fun showConsentModal() {
        val dialog = android.app.Dialog(this)
        dialog.setContentView(R.layout.dialog_consent)

        // Transparent background so the rounded card corners show
        dialog.window?.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(Color.TRANSPARENT))
        // Set width to 90% of the screen width
        dialog.window?.setLayout((resources.displayMetrics.widthPixels * 0.9).toInt(), android.view.ViewGroup.LayoutParams.WRAP_CONTENT)

        // Prevent clicking outside to cancel; forces a button press
        dialog.setCancelable(false)

        val cbNeverShow = dialog.findViewById<android.widget.CheckBox>(R.id.cbNeverShow)
        cbNeverShow.visibility = View.VISIBLE // Make checkbox visible for assessments

        dialog.findViewById<MaterialButton>(R.id.btnDisagreeConsent).setOnClickListener {
            dialog.dismiss()
            Toast.makeText(this, "Consent is required to begin the assessment.", Toast.LENGTH_SHORT).show()
        }

        dialog.findViewById<MaterialButton>(R.id.btnAcceptConsent).setOnClickListener {
            // If they checked the box, save it so they don't see it next time
            if (cbNeverShow.isChecked) {
                getSharedPreferences("health_prefs", MODE_PRIVATE)
                    .edit()
                    .putBoolean("assessment_consent_accepted", true)
                    .apply()
            }
            dialog.dismiss()

            // Proceed to the assessment
            startActivity(Intent(this, AssessmentIntroActivity::class.java))
        }

        dialog.show()
    }

    private fun showWeeklyLimitAlert(lastDateString: String?) {
        AlertDialog.Builder(this)
            .setTitle("Weekly Limit Reached")
            .setMessage("Assessments can only be taken once a week.\nLast: $lastDateString")
            .setPositiveButton("OK", null).show()
    }

    private fun showLoginAlert(message: String) {
        val dialogView = layoutInflater.inflate(R.layout.dialog_login_required, null)
        val dialog = AlertDialog.Builder(this).setView(dialogView).create()
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)

        dialogView.findViewById<TextView>(R.id.tvDialogMessage).text = message
        dialogView.findViewById<View>(R.id.btnDialogLogin).setOnClickListener {
            dialog.dismiss()
            startActivity(Intent(this, AuthActivity::class.java))
        }
        dialogView.findViewById<View>(R.id.btnDialogCancel).setOnClickListener { dialog.dismiss() }
        dialog.show()
    }

    override fun onResume() {
        super.onResume()
        updateUserInterface()
    }
}