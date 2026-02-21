package com.example.healthassessment.ui

import android.content.Intent
import android.os.Bundle
import android.util.Patterns
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.example.healthassessment.data.network.RetrofitClient
import com.example.healthassessment.databinding.ActivityForgotPasswordBinding
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

class ForgotPasswordActivity : AppCompatActivity() {
    private lateinit var binding: ActivityForgotPasswordBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityForgotPasswordBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.btnSendCode.setOnClickListener {
            val email = binding.etEmail.text.toString().trim()

            // 1. Basic empty check
            if (email.isEmpty()) {
                binding.etEmail.error = "Please enter your email"
                binding.etEmail.requestFocus()
                return@setOnClickListener
            }

            // 2. Android format check (makes sure it has @ and .)
            if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
                binding.etEmail.error = "Please enter a valid email format"
                binding.etEmail.requestFocus()
                return@setOnClickListener
            }

            // If it passes local checks, send to server to verify existence
            sendCode(email)
        }
    }

    private fun sendCode(email: String) {
        binding.btnSendCode.isEnabled = false
        binding.btnSendCode.text = "Sending..."

        CoroutineScope(Dispatchers.IO).launch {
            try {
                // Call API
                val response = RetrofitClient.api.forgotPassword(email)

                withContext(Dispatchers.Main) {
                    binding.btnSendCode.isEnabled = true
                    binding.btnSendCode.text = "Send Reset Code"

                    if (response.isSuccessful) {
                        // SUCCESS: Email exists and OTP was sent
                        Toast.makeText(this@ForgotPasswordActivity, "Code sent to email!", Toast.LENGTH_SHORT).show()

                        val intent = Intent(this@ForgotPasswordActivity, VerifyOtpActivity::class.java)
                        intent.putExtra("EMAIL", email)
                        intent.putExtra("RESET_MODE", true)
                        startActivity(intent)
                        finish()
                    } else {
                        // ERROR: Read the specific validation error from Laravel
                        val errorBody = response.errorBody()?.string()
                        var msg = "Failed to send reset code"

                        try {
                            if (errorBody != null) {
                                val json = JSONObject(errorBody)

                                // Laravel validation errors are nested inside an "errors" object
                                if (json.has("errors")) {
                                    val errors = json.getJSONObject("errors")
                                    if (errors.has("email")) {
                                        // Get the first error message for the email field
                                        msg = errors.getJSONArray("email").getString(0)
                                    }
                                } else {
                                    // Fallback if the server sends a generic message
                                    msg = json.optString("message", msg)
                                }
                            }
                        } catch (e: Exception) {
                            msg = "Server Error: ${response.code()}"
                        }

                        // Show the error (e.g., "The selected email is invalid" or "Email not found")
                        Toast.makeText(this@ForgotPasswordActivity, msg, Toast.LENGTH_LONG).show()
                        binding.etEmail.error = msg
                        binding.etEmail.requestFocus()
                    }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    binding.btnSendCode.isEnabled = true
                    binding.btnSendCode.text = "Send Reset Code"
                    Toast.makeText(this@ForgotPasswordActivity, "Connection Error: Please check your internet.", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }
}