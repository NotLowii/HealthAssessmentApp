package com.example.healthassessment.ui

import android.content.Intent
import android.os.Bundle
import android.os.CountDownTimer
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.example.healthassessment.R
import com.example.healthassessment.data.DatabaseHelper
import com.example.healthassessment.data.User
import com.example.healthassessment.data.network.RetrofitClient
import com.example.healthassessment.data.network.dto.RegisterRequest
import com.example.healthassessment.data.network.dto.RequestOtpRequest
import com.example.healthassessment.data.session.SessionManager
import com.example.healthassessment.databinding.ActivityVerifyOtpBinding
import kotlinx.coroutines.*
import java.util.concurrent.TimeUnit

// ✅ FIX 1: Changed from BottomSheetDialogFragment to AppCompatActivity
class VerifyOtpActivity : AppCompatActivity() {

    private lateinit var binding: ActivityVerifyOtpBinding
    private lateinit var session: SessionManager

    // ✅ FIX 2: Added proper CoroutineScope management to prevent memory leaks
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private var email: String = ""
    private var isResetMode = false
    private var isRegistering = false
    private var schoolId = ""
    private var name = ""
    private var phone = ""
    private var password = ""
    private var confirmPassword = ""

    private var countDownTimer: CountDownTimer? = null
    private var currentCooldownMs: Long = 60000L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // ✅ FIX 3: Standard Activity Binding
        binding = ActivityVerifyOtpBinding.inflate(layoutInflater)
        setContentView(binding.root)

        session = SessionManager(this)

        // ✅ FIX 4: Retrieve data from intent instead of fragment arguments
        email = intent.getStringExtra("EMAIL") ?: ""
        isResetMode = intent.getBooleanExtra("RESET_MODE", false)
        isRegistering = intent.getBooleanExtra("IS_REGISTERING", false)
        schoolId = intent.getStringExtra("SCHOOL_ID") ?: ""
        name = intent.getStringExtra("NAME") ?: ""
        phone = intent.getStringExtra("PHONE") ?: ""
        password = intent.getStringExtra("PASSWORD") ?: ""
        confirmPassword = intent.getStringExtra("PASSWORD_CONFIRM") ?: ""

        binding.tvEmailDisplay.text = "Code sent to: $email"

        // CHANGE EMAIL LOGIC
        binding.tvChangeEmail.setOnClickListener {
            finish() // ✅ FIX 5: Use finish() instead of dismiss() to close the Activity
        }

        startTimer()

        // UI Adjustments for Reset Mode
        if (isResetMode) {
            binding.tilNewPassword.visibility = View.VISIBLE
            binding.tvTitle.text = "Reset Password"
            binding.btnVerify.text = "Reset Password"
            binding.tvEmailDisplay.visibility = View.GONE
            binding.llChangeEmail.visibility = View.GONE
        }

        binding.btnVerify.setOnClickListener {
            val otp = binding.etOtp.text.toString().trim()
            if (otp.length < 6) {
                Toast.makeText(this, "Enter valid 6-digit code", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            if (isResetMode) {
                val newPass = binding.etNewPassword.text.toString()
                if (newPass.length < 6) {
                    Toast.makeText(this, "Password too short", Toast.LENGTH_SHORT).show()
                } else {
                    resetPassword(otp, newPass)
                }
            } else if (isRegistering) {
                completeRegistration(otp)
            } else {
                verifyAccount(otp)
            }
        }

        binding.tvResend.setOnClickListener {
            resendCode()
        }
    }

    private fun startTimer() {
        binding.tvResend.isEnabled = false
        binding.tvResend.setTextColor(ContextCompat.getColor(this, android.R.color.darker_gray))

        countDownTimer?.cancel()
        countDownTimer = object : CountDownTimer(currentCooldownMs, 1000) {
            override fun onTick(millisUntilFinished: Long) {
                val formattedTime = String.format(
                    "%02d:%02d",
                    TimeUnit.MILLISECONDS.toMinutes(millisUntilFinished),
                    TimeUnit.MILLISECONDS.toSeconds(millisUntilFinished) % 60
                )
                binding.tvTimer.text = "Resend available in: $formattedTime"
            }

            override fun onFinish() {
                binding.tvTimer.text = "Didn't receive the code?"
                binding.tvResend.isEnabled = true
                binding.tvResend.setTextColor(ContextCompat.getColor(this@VerifyOtpActivity, R.color.purple_700))
            }
        }.start()
    }

    private fun resendCode() {
        binding.tvResend.isEnabled = false
        Toast.makeText(this, "Requesting new code...", Toast.LENGTH_SHORT).show()

        scope.launch {
            try {
                val response = withContext(Dispatchers.IO) {
                    if (isRegistering) {
                        RetrofitClient.api.requestRegisterOtp(
                            RequestOtpRequest(email = email, phone_number = phone, school_id = schoolId)
                        )
                    } else {
                        RetrofitClient.api.forgotPassword(email)
                    }
                }

                if (response.isSuccessful) {
                    Toast.makeText(this@VerifyOtpActivity, "New code sent!", Toast.LENGTH_SHORT).show()
                    currentCooldownMs += 60000L
                    binding.btnVerify.isEnabled = true
                    binding.btnVerify.alpha = 1.0f
                    startTimer()
                } else {
                    Toast.makeText(this@VerifyOtpActivity, "Failed to resend code.", Toast.LENGTH_SHORT).show()
                    binding.tvResend.isEnabled = true
                }
            } catch (e: Exception) {
                Toast.makeText(this@VerifyOtpActivity, "Network error.", Toast.LENGTH_SHORT).show()
                binding.tvResend.isEnabled = true
            }
        }
    }

    private fun completeRegistration(otp: String) {
        binding.btnVerify.isEnabled = false
        binding.btnVerify.text = "Creating Account..."

        scope.launch {
            try {
                val response = withContext(Dispatchers.IO) {
                    RetrofitClient.api.register(
                        RegisterRequest(school_id = schoolId, name = name, email = email, phone_number = phone, password = password, password_confirmation = confirmPassword, otp = otp)
                    )
                }

                binding.btnVerify.isEnabled = true
                binding.btnVerify.text = "Verify"

                if (response.isSuccessful && response.body() != null) {
                    val body = response.body()!!
                    session.saveAuthToken(body.token)
                    session.saveUserId(body.user.id)
                    session.saveUserDetails(body.user.name, body.user.email)

                    val db = DatabaseHelper(this@VerifyOtpActivity)
                    val userObj = User(id = body.user.id, schoolId = body.user.school_id ?: "N/A", username = body.user.name, password = password, email = body.user.email, phone = body.user.phone_number ?: "")
                    db.addUser(userObj)

                    Toast.makeText(this@VerifyOtpActivity, "Account Created & Verified!", Toast.LENGTH_SHORT).show()

                    val intent = Intent(this@VerifyOtpActivity, MainActivity::class.java)
                    intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                    startActivity(intent)
                    finish()
                } else {
                    Toast.makeText(this@VerifyOtpActivity, "Invalid Code or Expired", Toast.LENGTH_LONG).show()
                }
            } catch (e: Exception) {
                binding.btnVerify.isEnabled = true
                binding.btnVerify.text = "Verify"
                Toast.makeText(this@VerifyOtpActivity, "Connection Error", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun verifyAccount(otp: String) {
        binding.btnVerify.isEnabled = false
        binding.btnVerify.text = "Verifying..."

        scope.launch {
            try {
                val response = withContext(Dispatchers.IO) {
                    RetrofitClient.api.verifyOtp(email, otp)
                }

                binding.btnVerify.isEnabled = true
                binding.btnVerify.text = "Verify"

                if (response.isSuccessful && response.body() != null) {
                    val body = response.body()!!
                    session.saveAuthToken(body.token)
                    session.saveUserId(body.user.id)
                    session.saveUserDetails(body.user.name, body.user.email)

                    val db = DatabaseHelper(this@VerifyOtpActivity)
                    val userObj = User(id = body.user.id, schoolId = body.user.school_id ?: "N/A", username = body.user.name, password = "", email = body.user.email, phone = body.user.phone_number ?: "")
                    db.addUser(userObj)

                    Toast.makeText(this@VerifyOtpActivity, "Verified! Welcome ${body.user.name}", Toast.LENGTH_SHORT).show()

                    val intent = Intent(this@VerifyOtpActivity, MainActivity::class.java)
                    intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                    startActivity(intent)
                    finish()
                } else {
                    Toast.makeText(this@VerifyOtpActivity, "Invalid Code", Toast.LENGTH_LONG).show()
                }
            } catch (e: Exception) {
                binding.btnVerify.isEnabled = true
                binding.btnVerify.text = "Verify"
                Toast.makeText(this@VerifyOtpActivity, "Connection Error", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun resetPassword(otp: String, pass: String) {
        binding.btnVerify.isEnabled = false
        binding.btnVerify.text = "Resetting..."

        scope.launch {
            try {
                val response = withContext(Dispatchers.IO) {
                    RetrofitClient.api.resetPassword(email, otp, pass)
                }

                binding.btnVerify.isEnabled = true
                binding.btnVerify.text = "Reset Password"

                if (response.isSuccessful) {
                    Toast.makeText(this@VerifyOtpActivity, "Password Changed Successfully!", Toast.LENGTH_LONG).show()
                    finish()
                } else {
                    Toast.makeText(this@VerifyOtpActivity, "Reset Failed", Toast.LENGTH_LONG).show()
                }
            } catch (e: Exception) {
                binding.btnVerify.isEnabled = true
                binding.btnVerify.text = "Reset Password"
                Toast.makeText(this@VerifyOtpActivity, "Connection Error", Toast.LENGTH_SHORT).show()
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        countDownTimer?.cancel()
        scope.cancel() // Clean up coroutines
    }
}