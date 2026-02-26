package com.example.healthassessment.ui

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.example.healthassessment.data.DatabaseHelper
import com.example.healthassessment.data.User
import com.example.healthassessment.data.network.RetrofitClient
import com.example.healthassessment.data.network.dto.LoginRequest
import com.example.healthassessment.data.session.SessionManager
import com.example.healthassessment.databinding.ActivityLoginBinding
import kotlinx.coroutines.*
import org.json.JSONObject

class LoginActivity : AppCompatActivity() {

    private lateinit var binding: ActivityLoginBinding
    private lateinit var session: SessionManager
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityLoginBinding.inflate(layoutInflater)
        setContentView(binding.root)

        session = SessionManager(this)

        binding.tvForgotPassword.setOnClickListener {
            val intent = Intent(this, ForgotPasswordActivity::class.java)
            startActivity(intent)
        }

        binding.btnLogin.setOnClickListener {
            val loginInput = binding.etUsername.text.toString().trim()
            val password = binding.etPassword.text.toString()

            if (loginInput.isEmpty() || password.isEmpty()) {
                Toast.makeText(this, "Please enter Student ID/Email and Password", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            scope.launch {
                try {
                    binding.btnLogin.isEnabled = false
                    binding.btnLogin.text = "Signing In..."

                    val res = withContext(Dispatchers.IO) {
                        RetrofitClient.api.login(LoginRequest(login = loginInput, password = password))
                    }

                    binding.btnLogin.isEnabled = true
                    binding.btnLogin.text = "Sign In"

                    if (res.isSuccessful && res.body() != null) {
                        val body = res.body()!!

                        val db = DatabaseHelper(this@LoginActivity)

                        // ✅ FIX: Now saving Email and Phone to the local Database for the Settings screen!
                        val userObj = User(
                            id = body.user.id,
                            schoolId = body.user.school_id ?: "N/A",
                            username = body.user.name,
                            password = password,
                            email = body.user.email,                   // Added
                            phone = body.user.phone_number ?: ""       // Added
                        )
                        db.addUser(userObj)

                        session.saveAuthToken(body.token)
                        session.saveUserId(body.user.id)
                        session.saveUserDetails(body.user.name, body.user.email) // ✅ Fixes "Guest" issue

                        Toast.makeText(this@LoginActivity, "Welcome back, ${body.user.name}!", Toast.LENGTH_SHORT).show()

                        startActivity(Intent(this@LoginActivity, MainActivity::class.java))
                        finish()
                    } else {
                        // ERROR HANDLING
                        val errorBody = res.errorBody()?.string()

                        if (res.code() == 403) {
                            // Account Not Verified -> Redirect to OTP Screen
                            try {
                                val json = JSONObject(errorBody ?: "{}")
                                val msg = json.optString("message", "Verification Required")
                                val emailFromServer = json.optString("email", "") // Backend sends this now!

                                Toast.makeText(this@LoginActivity, msg, Toast.LENGTH_LONG).show()

                                val intent = Intent(this@LoginActivity, VerifyOtpActivity::class.java)

                                if (emailFromServer.isNotEmpty()) {
                                    intent.putExtra("EMAIL", emailFromServer)
                                } else {
                                    intent.putExtra("EMAIL", loginInput)
                                }
                                intent.putExtra("RESET_MODE", false)
                                startActivity(intent)

                            } catch (e: Exception) {
                                Toast.makeText(this@LoginActivity, "Account not verified. Please verify email.", Toast.LENGTH_LONG).show()
                            }
                        } else {
                            // Standard Login Failed
                            var msg = "Invalid Login Credentials"
                            try {
                                if (errorBody != null) {
                                    val json = JSONObject(errorBody)
                                    msg = json.optString("message", msg)
                                }
                            } catch (e: Exception) {
                                msg = "Server Error: ${res.code()}"
                            }
                            Toast.makeText(this@LoginActivity, msg, Toast.LENGTH_LONG).show()
                        }
                    }
                } catch (e: Exception) {
                    binding.btnLogin.isEnabled = true
                    binding.btnLogin.text = "Sign In"
                    Toast.makeText(this@LoginActivity, "Connection Error: ${e.message}", Toast.LENGTH_SHORT).show()
                }
            }
        }

        binding.tvRegisterLink.setOnClickListener {
            startActivity(Intent(this, RegisterActivity::class.java))
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        scope.cancel()
    }
}