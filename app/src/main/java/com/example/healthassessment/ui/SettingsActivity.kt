package com.example.healthassessment.ui

import android.app.Dialog
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.os.CountDownTimer
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity

import com.example.healthassessment.R

import com.example.healthassessment.data.DatabaseHelper
import com.example.healthassessment.data.network.RetrofitClient
import com.example.healthassessment.data.network.dto.RequestOtpRequest
import com.example.healthassessment.data.network.dto.UpdateProfileRequest
import com.example.healthassessment.databinding.ActivitySettingsBinding
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.button.MaterialButton
import com.google.android.material.textfield.TextInputEditText
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

class SettingsActivity : BaseActivity() {
    private lateinit var binding: ActivitySettingsBinding
    private lateinit var dbHelper: DatabaseHelper

    private var originalEmail: String = ""
    private var originalPhone: String = ""
    private var originalName: String = ""

    private var otpTimer: CountDownTimer? = null
    private var lastOtpRequestTime: Long = 0

    private val OTP_COOLDOWN_MS = 60000L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setSupportActionBar(binding.toolbarSettings)
        binding.toolbarSettings.setNavigationOnClickListener { onBackPressedDispatcher.onBackPressed() }

        dbHelper = DatabaseHelper(this)

        loadUserData()
        setupNotificationSwitch()

        binding.btnOpenEditModal.setOnClickListener {
            showEditProfileModal()
        }

        // Removed binding.btnDeleteAccount.setOnClickListener here
    }

    override fun onCreateOptionsMenu(menu: Menu?): Boolean {
        menuInflater.inflate(R.menu.menu_settings, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        return when (item.itemId) {
            R.id.action_about_app -> {
                showAboutAppDialog()
                true
            }
            R.id.action_feedback -> {
                startActivity(Intent(this, FeedbackActivity::class.java))
                true
            }
            // Added menu action for Request Deletion
            R.id.action_request_deletion -> {
                showDeleteAccountModal()
                true
            }
            else -> super.onOptionsItemSelected(item)
        }
    }

    private fun showAboutAppDialog() {
        val dialog = Dialog(this)
        dialog.setContentView(R.layout.dialog_about_app)
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        dialog.window?.setLayout((resources.displayMetrics.widthPixels * 0.9).toInt(), ViewGroup.LayoutParams.WRAP_CONTENT)

        val tvVersion = dialog.findViewById<TextView>(R.id.tvAppVersion)

        // Use PackageManager to reliably get the version name from your app
        val versionName = try {
            val pInfo = packageManager.getPackageInfo(packageName, 0)
            pInfo.versionName
        } catch (e: Exception) {
            "1.0.0" // Fallback just in case
        }

        tvVersion.text = "Version $versionName"

        dialog.findViewById<MaterialButton>(R.id.btnCloseAbout).setOnClickListener {
            dialog.dismiss()
        }

        dialog.show()
    }

    private fun loadUserData() {
        val userId = sessionManager.getUserId()
        if (userId != -1L) {
            originalName = dbHelper.getUsername(userId) ?: "User"
            originalEmail = dbHelper.getEmail(userId) ?: ""
            originalPhone = dbHelper.getPhone(userId) ?: ""

            binding.tvSettingsName.text = originalName
            binding.tvSettingsSchoolId.text = "Student ID: " + (dbHelper.getSchoolId(userId) ?: "N/A")
            binding.tvSettingsEmail.text = originalEmail
            binding.tvSettingsPhone.text = originalPhone
        }
    }

    private fun setupNotificationSwitch() {
        val isNotifEnabled = sessionManager.prefs.getBoolean("NOTIFICATIONS_ENABLED", true)
        binding.switchNotification.isChecked = isNotifEnabled

        binding.switchNotification.setOnCheckedChangeListener { _, isChecked ->
            sessionManager.prefs.edit().putBoolean("NOTIFICATIONS_ENABLED", isChecked).apply()
        }
    }

    private fun showDeleteAccountModal() {
        val dialog = Dialog(this)
        dialog.setContentView(R.layout.dialog_delete_confirmation)
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        dialog.window?.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)

        // Dynamically override XML defaults for Account Deletion
        dialog.findViewById<TextView>(R.id.tvDialogTitle).text = "Request Deletion"
        dialog.findViewById<TextView>(R.id.tvDialogMessage).text = "Are you sure you want to request account deletion? Your data will be archived and removed from active use."
        dialog.findViewById<MaterialButton>(R.id.btnConfirmDelete).text = "Request"

        dialog.findViewById<MaterialButton>(R.id.btnCancel).setOnClickListener {
            dialog.dismiss()
        }

        dialog.findViewById<MaterialButton>(R.id.btnConfirmDelete).setOnClickListener {
            dialog.dismiss()
            deleteUserAccount()
        }

        dialog.show()
    }

    @Suppress("DEPRECATION")
    private fun showEditProfileModal() {
        val dialog = BottomSheetDialog(this)
        val view = layoutInflater.inflate(R.layout.dialog_edit_profile, null)
        dialog.setContentView(view)

        dialog.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)

        dialog.behavior.state = BottomSheetBehavior.STATE_EXPANDED
        dialog.behavior.skipCollapsed = true

        val etEmail = view.findViewById<TextInputEditText>(R.id.etModalEmail)
        val etPhone = view.findViewById<TextInputEditText>(R.id.etModalPhone)
        val etPassword = view.findViewById<TextInputEditText>(R.id.etModalPassword)
        val etConfirm = view.findViewById<TextInputEditText>(R.id.etModalConfirmPassword)
        val btnCancel = view.findViewById<MaterialButton>(R.id.btnModalCancel)
        val btnSave = view.findViewById<MaterialButton>(R.id.btnModalSave)

        etEmail.setText(originalEmail)
        etPhone.setText(originalPhone)

        btnCancel.setOnClickListener { dialog.dismiss() }

        btnSave.setOnClickListener {
            val newEmail = etEmail.text.toString().trim()
            val newPhone = etPhone.text.toString().trim()
            val pass = etPassword.text.toString().trim()
            val conf = etConfirm.text.toString().trim()

            if (newEmail.isEmpty() || newPhone.isEmpty()) {
                Toast.makeText(this, "Email and Phone cannot be empty", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            if (pass.isNotEmpty() && pass != conf) {
                Toast.makeText(this, "Passwords do not match", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            if (newEmail != originalEmail) {
                triggerOtpFlow(newEmail, newPhone, pass, dialog, etEmail)
            } else {
                executeProfileUpdate(newEmail, newPhone, pass, null, dialog, etPhone)
            }
        }
        dialog.show()
    }

    private fun triggerOtpFlow(newEmail: String, newPhone: String, password: String, editDialog: BottomSheetDialog, etEmail: EditText) {
        val timeSinceLastRequest = System.currentTimeMillis() - lastOtpRequestTime
        if (timeSinceLastRequest < OTP_COOLDOWN_MS) {
            val secondsLeft = (OTP_COOLDOWN_MS - timeSinceLastRequest) / 1000
            Toast.makeText(this, "Wait ${secondsLeft}s before requesting a new code.", Toast.LENGTH_SHORT).show()

            editDialog.dismiss()
            showOtpDialog(newEmail, newPhone, password)
            return
        }

        val btnSave = editDialog.findViewById<Button>(R.id.btnModalSave)
        btnSave?.text = "Checking Email..."
        btnSave?.isEnabled = false

        CoroutineScope(Dispatchers.Main).launch {
            val userId = sessionManager.getUserId()
            val schoolId = dbHelper.getSchoolId(userId) ?: ""
            val token = sessionManager.getToken() ?: ""

            try {
                val request = RequestOtpRequest(email = newEmail, phone_number = originalPhone, school_id = schoolId)
                val response = withContext(Dispatchers.IO) {
                    RetrofitClient.api.requestUpdateOtp("Bearer $token", request)
                }

                if (response.isSuccessful) {
                    lastOtpRequestTime = System.currentTimeMillis()
                    editDialog.dismiss()
                    showOtpDialog(newEmail, newPhone, password)
                } else {
                    val errorBody = response.errorBody()?.string()
                    var errorMessage = "Failed to send OTP."

                    try {
                        if (errorBody != null) {
                            val json = JSONObject(errorBody)
                            if (json.has("errors")) {
                                val errors = json.getJSONObject("errors")
                                errorMessage = when {
                                    errors.has("email") -> errors.getJSONArray("email").getString(0)
                                    errors.has("phone_number") -> errors.getJSONArray("phone_number").getString(0)
                                    else -> "Email or Phone already taken"
                                }
                            } else {
                                errorMessage = json.optString("message", errorMessage)
                            }
                        }
                    } catch (e: Exception) {
                        errorMessage = "Server Error: ${response.code()}"
                    }

                    etEmail.error = errorMessage
                    etEmail.requestFocus()
                    Toast.makeText(this@SettingsActivity, errorMessage, Toast.LENGTH_LONG).show()
                }
            } catch (e: Exception) {
                Toast.makeText(this@SettingsActivity, "Network error. Please try again.", Toast.LENGTH_SHORT).show()
            } finally {
                btnSave?.text = "Save Changes"
                btnSave?.isEnabled = true
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun showOtpDialog(newEmail: String, newPhone: String, password: String) {
        val dialog = BottomSheetDialog(this)
        val view = layoutInflater.inflate(R.layout.activity_verify_otp, null)
        dialog.setContentView(view)

        dialog.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)

        dialog.behavior.state = BottomSheetBehavior.STATE_EXPANDED
        dialog.behavior.skipCollapsed = true

        val tvEmailDisplay = view.findViewById<TextView>(R.id.tvEmailDisplay)
        val etOtp = view.findViewById<EditText>(R.id.etOtp)
        val btnVerify = view.findViewById<Button>(R.id.btnVerify)
        val tvTimer = view.findViewById<TextView>(R.id.tvTimer)
        val tvResend = view.findViewById<TextView>(R.id.tvResend)
        val llChangeEmail = view.findViewById<View>(R.id.llChangeEmail)

        val tilNewPassword = view.findViewById<View>(R.id.tilNewPassword)
        val etNewPassword = view.findViewById<EditText>(R.id.etNewPassword)
        tilNewPassword?.visibility = View.GONE
        etNewPassword?.visibility = View.GONE

        tvEmailDisplay.text = "Code sent to: $newEmail"
        btnVerify.text = "Verify & Save"

        llChangeEmail.setOnClickListener { dialog.dismiss() }

        startOtpTimer(tvTimer, tvResend)

        tvResend.setOnClickListener {
            val timeSince = System.currentTimeMillis() - lastOtpRequestTime
            if (timeSince < OTP_COOLDOWN_MS) {
                val secondsLeft = (OTP_COOLDOWN_MS - timeSince) / 1000
                Toast.makeText(this, "Please wait ${secondsLeft}s before resending.", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            tvResend.isEnabled = false
            tvResend.alpha = 0.5f

            CoroutineScope(Dispatchers.Main).launch {
                val userId = sessionManager.getUserId()
                val schoolId = dbHelper.getSchoolId(userId) ?: ""
                val token = sessionManager.getToken() ?: ""

                try {
                    val request = RequestOtpRequest(email = newEmail, phone_number = originalPhone, school_id = schoolId)
                    val response = withContext(Dispatchers.IO) {
                        RetrofitClient.api.requestUpdateOtp("Bearer $token", request)
                    }

                    if (response.isSuccessful) {
                        lastOtpRequestTime = System.currentTimeMillis()
                        startOtpTimer(tvTimer, tvResend)
                        Toast.makeText(this@SettingsActivity, "New code sent!", Toast.LENGTH_SHORT).show()
                    } else {
                        tvResend.isEnabled = true
                        tvResend.alpha = 1.0f
                        Toast.makeText(this@SettingsActivity, "Failed to resend code.", Toast.LENGTH_SHORT).show()
                    }
                } catch (e: Exception) {
                    tvResend.isEnabled = true
                    tvResend.alpha = 1.0f
                    Toast.makeText(this@SettingsActivity, "Network Error", Toast.LENGTH_SHORT).show()
                }
            }
        }

        btnVerify.setOnClickListener {
            val otpCode = etOtp.text.toString()
            if (otpCode.length == 6) {
                executeProfileUpdate(newEmail, newPhone, password, otpCode, dialog, etOtp)
            } else {
                Toast.makeText(this, "Enter valid 6-digit code", Toast.LENGTH_SHORT).show()
            }
        }

        dialog.setOnDismissListener { otpTimer?.cancel() }
        dialog.show()
    }

    private fun startOtpTimer(tvTimer: TextView, tvResend: TextView) {
        otpTimer?.cancel()
        tvResend.isEnabled = false
        tvResend.alpha = 0.5f

        otpTimer = object : CountDownTimer(OTP_COOLDOWN_MS, 1000) {
            override fun onTick(millisUntilFinished: Long) {
                val mins = millisUntilFinished / 1000 / 60
                val secs = (millisUntilFinished / 1000) % 60
                tvTimer.text = String.format("%02d:%02d", mins, secs)
            }
            override fun onFinish() {
                tvTimer.text = "00:00"
                tvResend.isEnabled = true
                tvResend.alpha = 1.0f
            }
        }.start()
    }

    private fun executeProfileUpdate(email: String, phone: String, password: String, otp: String?, activeDialog: BottomSheetDialog? = null, etInputErrorTarget: EditText? = null) {
        val userId = sessionManager.getUserId()
        val token = sessionManager.getToken() ?: return

        val btnSave = activeDialog?.findViewById<Button>(if (otp != null) R.id.btnVerify else R.id.btnModalSave)
        btnSave?.text = if (otp != null) "Verifying..." else "Saving..."
        btnSave?.isEnabled = false

        CoroutineScope(Dispatchers.Main).launch {
            try {
                val response = withContext(Dispatchers.IO) {
                    RetrofitClient.api.updateProfile(
                        "Bearer $token",
                        UpdateProfileRequest(
                            user_id = userId, name = originalName, email = email,
                            phone_number = phone, password = if (password.isEmpty()) null else password,
                            otp = otp
                        )
                    )
                }

                if (response.isSuccessful) {
                    originalEmail = email
                    originalPhone = phone
                    dbHelper.updateUserInfo(userId, originalName, if(password.isEmpty()) null else password, email, phone)
                    loadUserData()

                    lastOtpRequestTime = 0L
                    activeDialog?.dismiss()

                    Toast.makeText(this@SettingsActivity, "Profile Updated!", Toast.LENGTH_SHORT).show()
                } else {
                    val errorBody = response.errorBody()?.string()
                    var errorMessage = "Update Failed"

                    try {
                        if (errorBody != null) {
                            val json = JSONObject(errorBody)
                            if (json.has("errors")) {
                                val errors = json.getJSONObject("errors")
                                errorMessage = when {
                                    errors.has("email") -> errors.getJSONArray("email").getString(0)
                                    errors.has("phone_number") -> errors.getJSONArray("phone_number").getString(0)
                                    else -> "Invalid Request"
                                }
                            } else {
                                errorMessage = json.optString("message", errorMessage)
                            }
                        }
                    } catch (e: Exception) {}

                    etInputErrorTarget?.error = errorMessage
                    etInputErrorTarget?.requestFocus()
                    Toast.makeText(this@SettingsActivity, errorMessage, Toast.LENGTH_LONG).show()
                }
            } catch (e: Exception) {
                Toast.makeText(this@SettingsActivity, "Error connecting to server", Toast.LENGTH_SHORT).show()
            } finally {
                btnSave?.text = if (otp != null) "Verify & Save" else "Save Changes"
                btnSave?.isEnabled = true
            }
        }
    }

    private fun deleteUserAccount() {
        val token = sessionManager.getToken() ?: return

        CoroutineScope(Dispatchers.Main).launch {
            try {
                val response = withContext(Dispatchers.IO) {
                    RetrofitClient.api.deleteAccount("Bearer $token")
                }

                if (response.isSuccessful) {

                    Toast.makeText(this@SettingsActivity, "Your account is on process to delete by admin.", Toast.LENGTH_LONG).show()

                    sessionManager.clearSession()
                    dbHelper.clearDatabase()

                    val intent = Intent(this@SettingsActivity, AuthActivity::class.java)
                    intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                    startActivity(intent)
                    finish()
                } else {
                    Toast.makeText(this@SettingsActivity, "Failed to request account deletion", Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                Toast.makeText(this@SettingsActivity, "Network Error", Toast.LENGTH_SHORT).show()
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        otpTimer?.cancel()
    }
}