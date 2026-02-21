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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class VerifyOtpActivity : AppCompatActivity() {
    private lateinit var binding: ActivityVerifyOtpBinding
    private lateinit var session: SessionManager

    private var email: String = ""
    private var isResetMode = false

    // Variables for Registration Intent
    private var isRegistering = false
    private var schoolId = ""
    private var name = ""
    private var phone = ""
    private var password = ""
    private var confirmPassword = ""

    private var countDownTimer: CountDownTimer? = null
    private val timeDuration: Long = 600000 // 10 Minutes

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityVerifyOtpBinding.inflate(layoutInflater)
        setContentView(binding.root)
        session = SessionManager(this)

        email = intent.getStringExtra("EMAIL") ?: ""
        isResetMode = intent.getBooleanExtra("RESET_MODE", false)
        isRegistering = intent.getBooleanExtra("IS_REGISTERING", false)

        if (isRegistering) {
            schoolId = intent.getStringExtra("SCHOOL_ID") ?: ""
            name = intent.getStringExtra("NAME") ?: ""
            phone = intent.getStringExtra("PHONE") ?: ""
            password = intent.getStringExtra("PASSWORD") ?: ""
            confirmPassword = intent.getStringExtra("PASSWORD_CONFIRM") ?: ""
        }

        binding.tvEmailDisplay.text = "Code sent to: $email"

        // CHANGE EMAIL LOGIC: Return explicitly to Register Activity
        binding.tvChangeEmail.setOnClickListener {
            Toast.makeText(this, "Please correct your details and try again.", Toast.LENGTH_SHORT).show()
            val intent = Intent(this, RegisterActivity::class.java)
            intent.flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            startActivity(intent)
            finish()
        }

        startTimer()

        if (isResetMode) {
            binding.etNewPassword.visibility = View.VISIBLE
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

        // ✅ RESEND LOGIC ADDED HERE
        binding.tvResend.setOnClickListener {
            resendCode()
        }
    }

    private fun startTimer() {
        binding.tvResend.isEnabled = false
        binding.tvResend.setTextColor(ContextCompat.getColor(this, android.R.color.darker_gray))

        countDownTimer = object : CountDownTimer(timeDuration, 1000) {
            override fun onTick(millisUntilFinished: Long) {
                val formattedTime = String.format(
                    "%02d:%02d",
                    TimeUnit.MILLISECONDS.toMinutes(millisUntilFinished),
                    TimeUnit.MILLISECONDS.toSeconds(millisUntilFinished) -
                            TimeUnit.MINUTES.toSeconds(TimeUnit.MILLISECONDS.toMinutes(millisUntilFinished))
                )
                binding.tvTimer.text = "Code expires in: $formattedTime"
            }

            override fun onFinish() {
                binding.tvTimer.text = "Code Expired!"
                binding.btnVerify.isEnabled = false
                binding.btnVerify.alpha = 0.5f

                binding.tvResend.isEnabled = true
                binding.tvResend.setTextColor(ContextCompat.getColor(this@VerifyOtpActivity, R.color.teal_200))
                Toast.makeText(this@VerifyOtpActivity, "Time up! Please resend code.", Toast.LENGTH_LONG).show()
            }
        }.start()
    }

    // ✅ RESEND OTP FUNCTION
    private fun resendCode() {
        binding.tvResend.isEnabled = false
        Toast.makeText(this, "Requesting new code...", Toast.LENGTH_SHORT).show()

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val response = if (isRegistering) {
                    RetrofitClient.api.requestRegisterOtp(
                        RequestOtpRequest(email = email, phone_number = phone, school_id = schoolId)
                    )
                } else {
                    RetrofitClient.api.forgotPassword(email)
                }

                withContext(Dispatchers.Main) {
                    if (response.isSuccessful) {
                        Toast.makeText(this@VerifyOtpActivity, "New code sent!", Toast.LENGTH_SHORT).show()

                        // Restart Timer and re-enable Verify button
                        binding.btnVerify.isEnabled = true
                        binding.btnVerify.alpha = 1.0f
                        startTimer()
                    } else {
                        Toast.makeText(this@VerifyOtpActivity, "Failed to resend code.", Toast.LENGTH_SHORT).show()
                        binding.tvResend.isEnabled = true
                    }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    Toast.makeText(this@VerifyOtpActivity, "Network error.", Toast.LENGTH_SHORT).show()
                    binding.tvResend.isEnabled = true
                }
            }
        }
    }

    // COMPLETES REGISTRATION USING CACHE ON LARAVEL
    private fun completeRegistration(otp: String) {
        binding.btnVerify.isEnabled = false
        binding.btnVerify.text = "Creating Account..."

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val response = RetrofitClient.api.register(
                    RegisterRequest(
                        school_id = schoolId,
                        name = name,
                        email = email,
                        phone_number = phone,
                        password = password,
                        password_confirmation = confirmPassword,
                        otp = otp
                    )
                )

                withContext(Dispatchers.Main) {
                    binding.btnVerify.isEnabled = true
                    binding.btnVerify.text = "Verify"

                    if (response.isSuccessful && response.body() != null) {
                        val body = response.body()!!
                        countDownTimer?.cancel()

                        session.saveAuthToken(body.token)
                        session.saveUserId(body.user.id)
                        session.saveUserDetails(body.user.name, body.user.email)

                        val db = DatabaseHelper(this@VerifyOtpActivity)
                        val userObj = User(
                            id = body.user.id,
                            schoolId = body.user.school_id ?: "N/A",
                            username = body.user.name,
                            password = ""
                        )
                        db.addUser(userObj)

                        Toast.makeText(this@VerifyOtpActivity, "Account Created & Verified!", Toast.LENGTH_SHORT).show()

                        val intent = Intent(this@VerifyOtpActivity, MainActivity::class.java)
                        intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                        startActivity(intent)
                        finish()
                    } else {
                        val errorBody = response.errorBody()?.string()
                        var msg = "Invalid Code or Expired"
                        try {
                            if (errorBody != null) {
                                val json = JSONObject(errorBody)
                                msg = json.optString("message", msg)
                            }
                        } catch (e: Exception) {}
                        Toast.makeText(this@VerifyOtpActivity, msg, Toast.LENGTH_LONG).show()
                    }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    binding.btnVerify.isEnabled = true
                    binding.btnVerify.text = "Verify"
                    Toast.makeText(this@VerifyOtpActivity, "Connection Error", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun verifyAccount(otp: String) {
        binding.btnVerify.isEnabled = false
        binding.btnVerify.text = "Verifying..."

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val response = RetrofitClient.api.verifyOtp(email, otp)
                withContext(Dispatchers.Main) {
                    binding.btnVerify.isEnabled = true
                    binding.btnVerify.text = "Verify"

                    if (response.isSuccessful && response.body() != null) {
                        val body = response.body()!!
                        countDownTimer?.cancel()

                        session.saveAuthToken(body.token)
                        session.saveUserId(body.user.id)
                        session.saveUserDetails(body.user.name, body.user.email)

                        val db = DatabaseHelper(this@VerifyOtpActivity)
                        val userObj = User(
                            id = body.user.id,
                            schoolId = body.user.school_id ?: "N/A",
                            username = body.user.name,
                            password = ""
                        )
                        db.addUser(userObj)

                        Toast.makeText(this@VerifyOtpActivity, "Verified! Welcome ${body.user.name}", Toast.LENGTH_SHORT).show()

                        val intent = Intent(this@VerifyOtpActivity, MainActivity::class.java)
                        intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                        startActivity(intent)
                        finish()
                    } else {
                        Toast.makeText(this@VerifyOtpActivity, "Invalid Code", Toast.LENGTH_LONG).show()
                    }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    binding.btnVerify.isEnabled = true
                    binding.btnVerify.text = "Verify"
                    Toast.makeText(this@VerifyOtpActivity, "Connection Error", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun resetPassword(otp: String, pass: String) {
        binding.btnVerify.isEnabled = false
        binding.btnVerify.text = "Resetting..."

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val response = RetrofitClient.api.resetPassword(email, otp, pass)
                withContext(Dispatchers.Main) {
                    binding.btnVerify.isEnabled = true
                    binding.btnVerify.text = "Reset Password"

                    if (response.isSuccessful) {
                        countDownTimer?.cancel()
                        Toast.makeText(this@VerifyOtpActivity, "Password Changed Successfully!", Toast.LENGTH_LONG).show()

                        val intent = Intent(this@VerifyOtpActivity, LoginActivity::class.java)
                        intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                        startActivity(intent)
                        finish()
                    } else {
                        val errorBody = response.errorBody()?.string()
                        var msg = "Reset Failed"
                        try {
                            if (errorBody != null) {
                                val json = JSONObject(errorBody)
                                msg = json.optString("message", msg)
                            }
                        } catch (e: Exception) {}
                        Toast.makeText(this@VerifyOtpActivity, msg, Toast.LENGTH_LONG).show()
                    }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    binding.btnVerify.isEnabled = true
                    binding.btnVerify.text = "Reset Password"
                    Toast.makeText(this@VerifyOtpActivity, "Connection Error", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        countDownTimer?.cancel()
    }
}