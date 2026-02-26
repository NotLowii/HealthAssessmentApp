package com.example.healthassessment.ui

import android.os.Bundle
import android.os.CountDownTimer
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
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

    // --- PRO MODAL EDIT SYSTEM USING BOTTOM SHEET ---
    private fun showEditProfileModal() {
        // Upgrade from basic Dialog to BottomSheetDialog
        val dialog = BottomSheetDialog(this)
        val view = layoutInflater.inflate(R.layout.dialog_edit_profile, null)
        dialog.setContentView(view)

        // Force resize for keyboard
        dialog.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)

        // Force expanded state
        val bottomSheet = dialog.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)
        bottomSheet?.let {
            val behavior = BottomSheetBehavior.from(it)
            behavior.state = BottomSheetBehavior.STATE_EXPANDED
            behavior.skipCollapsed = true
        }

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

            dialog.dismiss()

            if (newEmail != originalEmail) {
                triggerOtpFlow(newEmail, newPhone, pass)
            } else {
                executeProfileUpdate(newEmail, newPhone, pass, null)
            }
        }
        dialog.show()
    }

    private fun triggerOtpFlow(newEmail: String, newPhone: String, password: String) {
        val timeSinceLastRequest = System.currentTimeMillis() - lastOtpRequestTime
        if (timeSinceLastRequest < OTP_COOLDOWN_MS) {
            val secondsLeft = (OTP_COOLDOWN_MS - timeSinceLastRequest) / 1000
            Toast.makeText(this, "Wait ${secondsLeft}s before requesting a new code.", Toast.LENGTH_SHORT).show()
            showOtpDialog(newEmail, newPhone, password)
            return
        }

        binding.btnOpenEditModal.text = "Processing..."
        binding.btnOpenEditModal.isEnabled = false

        CoroutineScope(Dispatchers.Main).launch {
            val success = sendOtpNetworkCall(newEmail)
            binding.btnOpenEditModal.text = "Edit Profile Settings"
            binding.btnOpenEditModal.isEnabled = true

            if (success) {
                lastOtpRequestTime = System.currentTimeMillis()
                showOtpDialog(newEmail, newPhone, password)
            } else {
                Toast.makeText(this@SettingsActivity, "Failed to send OTP.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private suspend fun sendOtpNetworkCall(email: String): Boolean {
        return try {
            val userId = sessionManager.getUserId()
            val schoolId = dbHelper.getSchoolId(userId) ?: ""
            val token = sessionManager.getToken() ?: ""

            val request = RequestOtpRequest(email = email, phone_number = originalPhone, school_id = schoolId)
            val response = withContext(Dispatchers.IO) {
                RetrofitClient.api.requestUpdateOtp("Bearer $token", request)
            }
            response.isSuccessful
        } catch (e: Exception) { false }
    }

    // --- PRO MODAL OTP VERIFICATION USING BOTTOM SHEET ---
    private fun showOtpDialog(newEmail: String, newPhone: String, password: String) {
        // Automatically injects your activity_verify_otp XML into a Bottom Sheet!
        val dialog = BottomSheetDialog(this)
        val view = layoutInflater.inflate(R.layout.activity_verify_otp, null)
        dialog.setContentView(view)

        dialog.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        val bottomSheet = dialog.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)
        bottomSheet?.let {
            val behavior = BottomSheetBehavior.from(it)
            behavior.state = BottomSheetBehavior.STATE_EXPANDED
            behavior.skipCollapsed = true
        }

        val tvEmailDisplay = view.findViewById<TextView>(R.id.tvEmailDisplay)
        val etOtp = view.findViewById<EditText>(R.id.etOtp)
        val btnVerify = view.findViewById<Button>(R.id.btnVerify)
        val tvTimer = view.findViewById<TextView>(R.id.tvTimer)
        val tvResend = view.findViewById<TextView>(R.id.tvResend)
        val llChangeEmail = view.findViewById<View>(R.id.llChangeEmail)

        // Hide password field logic since it's just verifying profile update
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
                if (sendOtpNetworkCall(newEmail)) {
                    lastOtpRequestTime = System.currentTimeMillis()
                    startOtpTimer(tvTimer, tvResend)
                } else {
                    tvResend.isEnabled = true
                    tvResend.alpha = 1.0f
                }
            }
        }

        btnVerify.setOnClickListener {
            val otpCode = etOtp.text.toString()
            if (otpCode.length == 6) {
                dialog.dismiss()
                executeProfileUpdate(newEmail, newPhone, password, otpCode)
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

    private fun executeProfileUpdate(email: String, phone: String, password: String, otp: String?) {
        val userId = sessionManager.getUserId()
        val token = sessionManager.getToken() ?: return

        binding.btnOpenEditModal.text = "Saving..."
        binding.btnOpenEditModal.isEnabled = false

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

                    Toast.makeText(this@SettingsActivity, "Profile Updated!", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(this@SettingsActivity, "Update Failed: Invalid OTP", Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                Toast.makeText(this@SettingsActivity, "Error connecting to server", Toast.LENGTH_SHORT).show()
            } finally {
                binding.btnOpenEditModal.text = "Edit Profile Settings"
                binding.btnOpenEditModal.isEnabled = true
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        otpTimer?.cancel()
    }
}