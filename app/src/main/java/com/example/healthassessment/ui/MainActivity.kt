package com.example.healthassessment.ui

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Color
import android.os.Bundle
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.ActionBarDrawerToggle
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.GravityCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import com.example.healthassessment.R
import com.example.healthassessment.data.DatabaseHelper
import com.example.healthassessment.data.network.RetrofitClient
import com.example.healthassessment.databinding.ActivityMainBinding
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.progressindicator.CircularProgressIndicator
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

    // Flag to track if the dashboard is loading for the first time
    private var isFirstLoad = true

    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // 👇 FLAWLESS EDGE-TO-EDGE FIX FOR COORDINATOR LAYOUT
        window.navigationBarColor = Color.TRANSPARENT
        window.statusBarColor = Color.TRANSPARENT
        WindowCompat.setDecorFitsSystemWindows(window, false)

        ViewCompat.setOnApplyWindowInsetsListener(binding.mainContentContainer) { _, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            val density = resources.displayMetrics.density

            // 1. Push Menu Button down safely
            val btnMenu = findViewById<View>(R.id.btnMenu)
            val menuParams = btnMenu.layoutParams as ViewGroup.MarginLayoutParams
            menuParams.topMargin = (28 * density).toInt() + systemBars.top
            btnMenu.layoutParams = menuParams

            // 2. Push Info Button down safely
            val btnInfo = findViewById<View>(R.id.btnInfoMain)
            val infoParams = btnInfo.layoutParams as ViewGroup.MarginLayoutParams
            infoParams.topMargin = (28 * density).toInt() + systemBars.top
            btnInfo.layoutParams = infoParams

            // 3. Push Chat FAB up safely
            val fab = findViewById<View>(R.id.fabChat)
            val fabParams = fab.layoutParams as ViewGroup.MarginLayoutParams
            fabParams.bottomMargin = (24 * density).toInt() + systemBars.bottom
            fab.layoutParams = fabParams

            // 4. Safely pad the ScrollView so your content doesn't get hidden behind bottom bars
            val scrollView = findViewById<View>(R.id.scroll_view)
            scrollView.setPadding(
                scrollView.paddingLeft,
                (85 * density).toInt() + systemBars.top,
                scrollView.paddingRight,
                (90 * density).toInt() + systemBars.bottom
            )

            insets
        }
        // 👆 END OF EDGE-TO-EDGE FIX

        val updateManager = UpdateManager(this)
        updateManager.checkForUpdates()

        dbHelper = DatabaseHelper(this)

        toggle = ActionBarDrawerToggle(this, binding.drawerLayout, R.string.nav_open, R.string.nav_close)
        binding.drawerLayout.addDrawerListener(toggle)
        toggle.syncState()

        binding.drawerLayout.setScrimColor(Color.parseColor("#20000000"))
        binding.drawerLayout.addDrawerListener(object : androidx.drawerlayout.widget.DrawerLayout.SimpleDrawerListener() {
            override fun onDrawerSlide(drawerView: View, slideOffset: Float) {
                super.onDrawerSlide(drawerView, slideOffset)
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

    override fun onResume() {
        super.onResume()
        updateUserInterface()
        loadDashboardData()
    }

    private fun updateUserInterface() {
        val userId = sessionManager.getUserId()
        val token = sessionManager.getToken()

        binding.logoutContainer.visibility = View.VISIBLE

        if (!token.isNullOrEmpty()) {
            binding.btnLogoutCustom.apply {
                text = "Sign Out"
                setTextColor(Color.parseColor("#D32F2F"))
                backgroundTintList = ColorStateList.valueOf(Color.parseColor("#FFFFFF"))
                strokeWidth = 3
                strokeColor = ColorStateList.valueOf(Color.parseColor("#F0F0F0"))
                setIconResource(android.R.drawable.ic_lock_power_off)
                iconTint = ColorStateList.valueOf(Color.parseColor("#D32F2F"))
            }
        } else {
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
        binding.welcomeText.text = getDynamicGreeting()

        binding.badgeGuestMode.visibility = View.VISIBLE
        if (!userName.isNullOrEmpty()) {
            findViewById<TextView>(R.id.tvUserBadgeText).text = userName.uppercase()
        } else {
            findViewById<TextView>(R.id.tvUserBadgeText).text = "GUEST MODE"
        }

        val headerView = binding.navView.getHeaderView(0)
        headerView.findViewById<TextView>(R.id.tvNavUsername)?.text = userName ?: "Welcome!"

        headerView.findViewById<ImageView>(R.id.imgSettingsHeader)?.setOnClickListener {
            binding.drawerLayout.closeDrawer(GravityCompat.START)
            if (sessionManager.getToken().isNullOrEmpty()) {
                showLoginAlert("You must log in to access Settings.")
            } else {
                startActivity(Intent(this, SettingsActivity::class.java))
            }
        }
    }

    // --- Elegant Loading & Crossfade Animations ---
    private fun showLoadingState() {
        if (!isFirstLoad) return

        findViewById<View>(R.id.layout_loading).visibility = View.VISIBLE
        findViewById<View>(R.id.layout_dashboard).visibility = View.GONE
        findViewById<View>(R.id.layout_no_assessment).visibility = View.GONE
    }

    private fun crossfadeToView(viewToShow: View) {
        if (!isFirstLoad) {
            findViewById<View>(R.id.layout_loading).visibility = View.GONE
            findViewById<View>(R.id.layout_dashboard).visibility = if (viewToShow.id == R.id.layout_dashboard) View.VISIBLE else View.GONE
            findViewById<View>(R.id.layout_no_assessment).visibility = if (viewToShow.id == R.id.layout_no_assessment) View.VISIBLE else View.GONE
            return
        }

        val loadingView = findViewById<View>(R.id.layout_loading)

        viewToShow.alpha = 0f
        viewToShow.visibility = View.VISIBLE

        viewToShow.animate()
            .alpha(1f)
            .setDuration(400)
            .setListener(null)

        loadingView.animate()
            .alpha(0f)
            .setDuration(300)
            .setListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    loadingView.visibility = View.GONE
                }
            })

        isFirstLoad = false
    }

    private fun getOverallHealthScore(phq9: Int, gad7: Int): Int {
        val phq9Penalty = (phq9.toFloat() / 27f) * 100f
        val gad7Penalty = (gad7.toFloat() / 21f) * 100f
        val moodScore = (100f - phq9Penalty).toInt().coerceIn(0, 100)
        val stressScore = (100f - gad7Penalty).toInt().coerceIn(0, 100)
        val sleepScore = (100f - (phq9Penalty * 0.8f) - (gad7Penalty * 0.2f)).toInt().coerceIn(0, 100)
        val energyScore = (100f - (phq9Penalty * 0.9f)).toInt().coerceIn(0, 100)
        return (moodScore + stressScore + sleepScore + energyScore) / 4
    }

    // 👇 FIXED AND ROBUST DATE PARSER
    private fun formatGraphDate(dateString: String?): String {
        if (dateString.isNullOrEmpty()) return "..."
        return try {
            val cleanDate = if (dateString.contains("T")) {
                dateString.substringBefore("T")
            } else {
                dateString.substringBefore(" ")
            }

            val formatIn = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            val formatOut = SimpleDateFormat("MMM d", Locale.US)
            val date = formatIn.parse(cleanDate)
            if (date != null) formatOut.format(date) else "..."
        } catch (e: Exception) {
            "..."
        }
    }

    private fun loadDashboardData() {
        val token = sessionManager.getToken()
        val layoutDashboard = findViewById<View>(R.id.layout_dashboard)
        val layoutNoAssessment = findViewById<View>(R.id.layout_no_assessment)
        val subtext = findViewById<TextView>(R.id.tvSubtext)

        showLoadingState()

        if (token.isNullOrEmpty()) {
            subtext.text = "Take a moment for yourself. You're not alone."
            crossfadeToView(layoutNoAssessment)
            return
        }

        CoroutineScope(Dispatchers.Main).launch {
            try {
                val response = withContext(Dispatchers.IO) {
                    RetrofitClient.api.getMyAssessments("Bearer $token")
                }

                if (response.isSuccessful && response.body() != null) {
                    val history = response.body()!!
                    if (history.isNotEmpty()) {
                        subtext.text = "Here's your assessment summary."
                        val latest = history[0]

                        try {
                            val phq9Value = latest.javaClass.getMethod("getPhq9_score").invoke(latest) as? Int ?: 0
                            val gad7Value = latest.javaClass.getMethod("getGad7_score").invoke(latest) as? Int ?: 0

                            findViewById<TextView>(R.id.tvPhq9Score).text = "$phq9Value"
                            findViewById<TextView>(R.id.tvGad7Score).text = "$gad7Value"
                            findViewById<TextView>(R.id.tvPhq9Severity).text = getSeverityString(phq9Value, isPhq9 = true)
                            findViewById<TextView>(R.id.tvGad7Severity).text = getSeverityString(gad7Value, isPhq9 = false)

                            val todayOverall = getOverallHealthScore(phq9Value, gad7Value)

                            findViewById<CircularProgressIndicator>(R.id.progressOverall).progress = todayOverall
                            findViewById<TextView>(R.id.tvOverallScore).text = "$todayOverall"

                            val tvOverallLabel = findViewById<TextView>(R.id.tvOverallLabel)
                            val ivOverallIcon = findViewById<ImageView>(R.id.ivOverallIcon)


                            when {
                                todayOverall >= 80 -> {
                                    tvOverallLabel.text = "Excellent"
                                    tvOverallLabel.setTextColor(Color.parseColor("#4CAF50"))
                                    ivOverallIcon.setImageResource(R.drawable.ic_sparkles)
                                    ivOverallIcon.setColorFilter(Color.parseColor("#4CAF50"))
                                }
                                todayOverall >= 60 -> {
                                    tvOverallLabel.text = "Fair"
                                    tvOverallLabel.setTextColor(Color.parseColor("#FFB300"))
                                    ivOverallIcon.setImageResource(R.drawable.ic_leaf)
                                    ivOverallIcon.setColorFilter(Color.parseColor("#FFB300"))
                                }
                                todayOverall >= 40 -> {
                                    tvOverallLabel.text = "Needs Attention"
                                    tvOverallLabel.setTextColor(Color.parseColor("#F57C00"))
                                    ivOverallIcon.setImageResource(R.drawable.ic_warning_alert)
                                    ivOverallIcon.setColorFilter(Color.parseColor("#F57C00"))
                                }
                                else -> {
                                    tvOverallLabel.text = "Struggling"
                                    tvOverallLabel.setTextColor(Color.parseColor("#E53935"))
                                    ivOverallIcon.setImageResource(R.drawable.ic_cloud_rain)
                                    ivOverallIcon.setColorFilter(Color.parseColor("#E53935"))
                                }
                            }

                            val tvWhatThisMeansDesc = findViewById<TextView>(R.id.tvWhatThisMeansDesc)
                            val tvWhatThisMeansPill = findViewById<TextView>(R.id.tvWhatThisMeansPill)

                            if (tvWhatThisMeansDesc != null && tvWhatThisMeansPill != null) {
                                if (todayOverall >= 80) {
                                    tvWhatThisMeansDesc.text = "Your results look fantastic! You are managing your mental well-being effectively right now."
                                    tvWhatThisMeansPill.text = "You're doing great!\nKeep up the good work."
                                } else if (todayOverall >= 50) {
                                    tvWhatThisMeansDesc.text = "You are doing okay, but you might be experiencing some mild stress or fatigue. Make sure to take breaks."
                                    tvWhatThisMeansPill.text = "Take a deep breath.\nYou're doing your best."
                                } else {
                                    tvWhatThisMeansDesc.text = "Your results suggest you may be facing some emotional challenges. It's okay to prioritize your health right now."
                                    tvWhatThisMeansPill.text = "It's okay to not be okay.\nYou're not alone."
                                }
                            }

                            val phq9Penalty = (phq9Value.toFloat() / 27f) * 100f
                            val gad7Penalty = (gad7Value.toFloat() / 21f) * 100f

                            val calcMood = (100f - phq9Penalty).toInt().coerceIn(0, 100)
                            val calcStress = (100f - gad7Penalty).toInt().coerceIn(0, 100)
                            val calcSleep = (100f - (phq9Penalty * 0.8f) - (gad7Penalty * 0.2f)).toInt().coerceIn(0, 100)
                            val calcEnergy = (100f - (phq9Penalty * 0.9f)).toInt().coerceIn(0, 100)

                            findViewById<ProgressBar>(R.id.progressMood).progress = calcMood
                            findViewById<TextView>(R.id.tvMoodScore).text = "$calcMood"

                            findViewById<ProgressBar>(R.id.progressStress).progress = calcStress
                            findViewById<TextView>(R.id.tvStressScore).text = "$calcStress"

                            findViewById<ProgressBar>(R.id.progressSleep).progress = calcSleep
                            findViewById<TextView>(R.id.tvSleepScore).text = "$calcSleep"

                            findViewById<ProgressBar>(R.id.progressEnergy).progress = calcEnergy
                            findViewById<TextView>(R.id.tvEnergyScore).text = "$calcEnergy"

                            // 👇 FIXED HISTORY GRAPH & COLORS
                            findViewById<TextView>(R.id.tvGraphScoreToday).text = "$todayOverall"
                            var oldestScore = todayOverall

                            if (history.size > 1) {
                                findViewById<View>(R.id.layoutPoint1).visibility = View.VISIBLE
                                val phq = history[1].javaClass.getMethod("getPhq9_score").invoke(history[1]) as? Int ?: 0
                                val gad = history[1].javaClass.getMethod("getGad7_score").invoke(history[1]) as? Int ?: 0
                                val dateStr = history[1].javaClass.getMethod("getCreated_at").invoke(history[1]) as? String
                                val score = getOverallHealthScore(phq, gad)
                                oldestScore = score
                                findViewById<TextView>(R.id.tvGraphScore1).text = "$score"
                                findViewById<TextView>(R.id.tvGraphDate1).text = formatGraphDate(dateStr)
                            }

                            if (history.size > 2) {
                                findViewById<View>(R.id.layoutPoint2).visibility = View.VISIBLE
                                val linePoint2 = findViewById<View>(R.id.linePoint2)
                                linePoint2.visibility = View.VISIBLE
                                linePoint2.setBackgroundColor(ContextCompat.getColor(this@MainActivity, R.color.purple_700))

                                val phq = history[2].javaClass.getMethod("getPhq9_score").invoke(history[2]) as? Int ?: 0
                                val gad = history[2].javaClass.getMethod("getGad7_score").invoke(history[2]) as? Int ?: 0
                                val dateStr = history[2].javaClass.getMethod("getCreated_at").invoke(history[2]) as? String
                                val score = getOverallHealthScore(phq, gad)
                                oldestScore = score
                                findViewById<TextView>(R.id.tvGraphScore2).text = "$score"
                                findViewById<TextView>(R.id.tvGraphDate2).text = formatGraphDate(dateStr)
                            }

                            if (history.size > 3) {
                                findViewById<View>(R.id.layoutPoint3).visibility = View.VISIBLE
                                val linePoint3 = findViewById<View>(R.id.linePoint3)
                                linePoint3.visibility = View.VISIBLE
                                linePoint3.setBackgroundColor(ContextCompat.getColor(this@MainActivity, R.color.purple_700))

                                val phq = history[3].javaClass.getMethod("getPhq9_score").invoke(history[3]) as? Int ?: 0
                                val gad = history[3].javaClass.getMethod("getGad7_score").invoke(history[3]) as? Int ?: 0
                                val dateStr = history[3].javaClass.getMethod("getCreated_at").invoke(history[3]) as? String
                                val score = getOverallHealthScore(phq, gad)
                                oldestScore = score
                                findViewById<TextView>(R.id.tvGraphScore3).text = "$score"
                                findViewById<TextView>(R.id.tvGraphDate3).text = formatGraphDate(dateStr)
                            }

                            val improvementCard = findViewById<MaterialCardView>(R.id.cardImprovement)
                            val tvImprovement = findViewById<TextView>(R.id.tvImprovementText)

                            // 👇 FIXED IMPROVEMENT TEXT 3-LINE FORMATTING
                            if (history.size > 1) {
                                improvementCard.visibility = View.VISIBLE
                                val diff = todayOverall - oldestScore
                                if (diff > 0) {
                                    tvImprovement.text = "You've improved\n$diff points this month!\nKeep going!"
                                    tvImprovement.setTextColor(ContextCompat.getColor(this@MainActivity, R.color.purple_700))
                                } else if (diff < 0) {
                                    tvImprovement.text = "Your score dropped\n${-diff} points this month.\nBe kind to yourself."
                                    tvImprovement.setTextColor(Color.parseColor("#E65100"))
                                } else {
                                    tvImprovement.text = "You're holding steady\nthis month!\nConsistency is key."
                                    tvImprovement.setTextColor(ContextCompat.getColor(this@MainActivity, R.color.purple_700))
                                }
                            } else {
                                improvementCard.visibility = View.INVISIBLE
                            }

                        } catch (e: Exception) { e.printStackTrace() }

                        crossfadeToView(layoutDashboard)
                    } else {
                        subtext.text = "Take a moment for yourself. You're not alone."
                        crossfadeToView(layoutNoAssessment)
                    }
                } else {
                    subtext.text = "Take a moment for yourself. You're not alone."
                    crossfadeToView(layoutNoAssessment)
                }
            } catch (e: Exception) {
                subtext.text = "Take a moment for yourself. You're not alone."
                crossfadeToView(layoutNoAssessment)
            }
        }
    }

    private fun getSeverityString(score: Int, isPhq9: Boolean): String {
        val suffix = if (isPhq9) "Depression" else "Anxiety"
        return when {
            score <= 4 -> "Minimal $suffix"
            score <= 9 -> "Mild $suffix"
            score <= 14 -> "Moderate $suffix"
            score <= 19 -> "Moderately Severe $suffix"
            else -> "Severe $suffix"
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
        findViewById<View>(R.id.btnMenu)?.setOnClickListener {
            binding.drawerLayout.openDrawer(GravityCompat.START)
        }

        findViewById<View>(R.id.btnInfoMain)?.setOnClickListener {
            showAboutDialog()
        }

        findViewById<View>(R.id.tvViewHistory)?.setOnClickListener {
            if (sessionManager.getToken().isNullOrEmpty()) showLoginAlert("You must be logged in to view history.")
            else startActivity(Intent(this, HistoryActivity::class.java))
        }

        binding.btnLogoutCustom.setOnClickListener {
            if (!sessionManager.getToken().isNullOrEmpty()) {
                sessionManager.clearAuth()
                Toast.makeText(this, "Signed out successfully", Toast.LENGTH_SHORT).show()
                startActivity(Intent(this, AuthActivity::class.java))
                finish()
            } else {
                startActivity(Intent(this, AuthActivity::class.java))
            }
        }

        findViewById<View>(R.id.btnGetStarted)?.setOnClickListener {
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

    private fun showAboutDialog() {
        val dialogView = layoutInflater.inflate(R.layout.dialog_about_app, null)
        val dialog = AlertDialog.Builder(this)
            .setView(dialogView)
            .create()

        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)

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
            R.id.nav_assessment -> {
                if (sessionManager.getToken().isNullOrEmpty()) showLoginAlert("You must log in to take an assessment.")
                else checkAssessmentEligibility()
            }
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
        val token = sessionManager.getToken()

        CoroutineScope(Dispatchers.Main).launch {
            try {
                val response = withContext(Dispatchers.IO) {
                    RetrofitClient.api.getMyAssessments("Bearer $token")
                }

                if (response.isSuccessful && response.body() != null) {
                    val history = response.body()!!
                    if (history.isEmpty() || canTakeAssessment(history[0].javaClass.getMethod("getCreated_at").invoke(history[0]) as? String)) {
                        checkConsentAndStartAssessment()
                    } else {
                        val lastDateStr = history[0].javaClass.getMethod("getCreated_at").invoke(history[0]) as? String
                        showWeeklyLimitAlert(lastDateStr)
                    }
                } else {
                    checkConsentAndStartAssessment()
                }
            } catch (e: Exception) {
                Toast.makeText(this@MainActivity, "Connection Error", Toast.LENGTH_SHORT).show()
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

    private fun checkConsentAndStartAssessment() {
        val accepted = getSharedPreferences("health_prefs", MODE_PRIVATE).getBoolean("assessment_consent_accepted", false)
        if (!accepted) {
            showConsentModal()
        } else {
            startActivity(Intent(this, AssessmentIntroActivity::class.java))
        }
    }

    private fun showConsentModal() {
        val dialog = android.app.Dialog(this)
        dialog.setContentView(R.layout.dialog_consent)
        dialog.window?.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(Color.TRANSPARENT))
        dialog.window?.setLayout((resources.displayMetrics.widthPixels * 0.9).toInt(), android.view.ViewGroup.LayoutParams.WRAP_CONTENT)
        dialog.setCancelable(false)

        val cbNeverShow = dialog.findViewById<android.widget.CheckBox>(R.id.cbNeverShow)
        cbNeverShow.visibility = View.VISIBLE

        dialog.findViewById<MaterialButton>(R.id.btnDisagreeConsent).setOnClickListener {
            dialog.dismiss()
            Toast.makeText(this, "Consent is required to begin the assessment.", Toast.LENGTH_SHORT).show()
        }

        dialog.findViewById<MaterialButton>(R.id.btnAcceptConsent).setOnClickListener {
            if (cbNeverShow.isChecked) {
                getSharedPreferences("health_prefs", MODE_PRIVATE)
                    .edit()
                    .putBoolean("assessment_consent_accepted", true)
                    .apply()
            }
            dialog.dismiss()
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
}