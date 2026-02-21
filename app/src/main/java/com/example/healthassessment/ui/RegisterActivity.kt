package com.example.healthassessment.ui

import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.example.healthassessment.data.network.RetrofitClient
// ✅ FIXED: Pinalitan natin ang import para makuha lahat ng nasa DTO folder (kasama ang RequestOtpRequest)
import com.example.healthassessment.data.network.dto.* import com.example.healthassessment.data.session.SessionManager
import com.example.healthassessment.databinding.ActivityRegisterBinding
import kotlinx.coroutines.*
import org.json.JSONObject

class RegisterActivity : AppCompatActivity() {

    private lateinit var binding: ActivityRegisterBinding
    private lateinit var session: SessionManager
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var isIdValid = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityRegisterBinding.inflate(layoutInflater)
        setContentView(binding.root)
        session = SessionManager(this)

        binding.etUsername.isEnabled = false

        binding.tvPrivacyPolicyLink.setOnClickListener {
            startActivity(Intent(this, PrivacyPolicyActivity::class.java))
        }

        binding.etSchoolId.addTextChangedListener(object : TextWatcher {
            private var searchJob: Job? = null

            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}

            override fun afterTextChanged(s: Editable?) {
                val schoolId = s.toString().trim()

                binding.etUsername.setText("")
                binding.etSchoolId.error = null
                isIdValid = false

                searchJob?.cancel()
                if (schoolId.length >= 4) {
                    searchJob = scope.launch {
                        delay(800)
                        checkSchoolId(schoolId)
                    }
                }
            }
        })

        binding.btnRegister.setOnClickListener {
            val name = binding.etUsername.text?.toString()?.trim().orEmpty()
            val email = binding.etEmail.text?.toString()?.trim().orEmpty()
            val phone = binding.etPhoneNumber.text?.toString()?.trim().orEmpty()
            val password = binding.etPassword.text?.toString().orEmpty()
            val confirm = binding.etConfirmPassword.text?.toString().orEmpty()
            val schoolId = binding.etSchoolId.text?.toString()?.trim().orEmpty()

            if (!isIdValid) {
                Toast.makeText(this, "Please enter a valid, unregistered School ID", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            if (schoolId.isEmpty() || name.isEmpty() || email.isEmpty() || phone.isEmpty() || password.isEmpty() || confirm.isEmpty()) {
                Toast.makeText(this, "Please fill all fields", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            val phPhoneRegex = "^09\\d{9}$".toRegex()
            if (!phone.matches(phPhoneRegex)) {
                binding.etPhoneNumber.error = "Must be 09XXXXXXXXX (11 digits)"
                Toast.makeText(this, "Invalid Philippines phone format", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            if (password != confirm) {
                Toast.makeText(this, "Passwords do not match", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            if (!binding.cbPrivacyPolicy.isChecked) {
                Toast.makeText(this, "You must accept the privacy policy", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            scope.launch {
                try {
                    binding.btnRegister.isEnabled = false
                    binding.btnRegister.text = "Sending Code..."

                    // ✅ Walang error dito dahil na-import na natin ang RequestOtpRequest sa taas
                    val res = withContext(Dispatchers.IO) {
                        RetrofitClient.api.requestRegisterOtp(
                            RequestOtpRequest(email = email, phone_number = phone, school_id = schoolId)
                        )
                    }

                    if (res.isSuccessful) {
                        Toast.makeText(this@RegisterActivity, "Code sent to email!", Toast.LENGTH_LONG).show()

                        val intent = Intent(this@RegisterActivity, VerifyOtpActivity::class.java)
                        intent.putExtra("IS_REGISTERING", true)
                        intent.putExtra("SCHOOL_ID", schoolId)
                        intent.putExtra("NAME", name)
                        intent.putExtra("EMAIL", email)
                        intent.putExtra("PHONE", phone)
                        intent.putExtra("PASSWORD", password)
                        intent.putExtra("PASSWORD_CONFIRM", confirm)
                        startActivity(intent)

                    } else {
                        val errorBody = res.errorBody()?.string()
                        var errorMessage = "Failed to send code"
                        try {
                            if (errorBody != null) {
                                val json = JSONObject(errorBody)
                                if (json.has("errors")) {
                                    val errors = json.getJSONObject("errors")
                                    errorMessage = when {
                                        errors.has("phone_number") -> errors.getJSONArray("phone_number").getString(0)
                                        errors.has("school_id") -> errors.getJSONArray("school_id").getString(0)
                                        errors.has("email") -> errors.getJSONArray("email").getString(0)
                                        else -> "Email or Phone already taken"
                                    }
                                } else {
                                    errorMessage = json.optString("message", errorMessage)
                                }
                            }
                        } catch (e: Exception) {
                            errorMessage = "Server Error: ${res.code()}"
                        }
                        Toast.makeText(this@RegisterActivity, errorMessage, Toast.LENGTH_LONG).show()
                    }
                } catch (e: Exception) {
                    Toast.makeText(this@RegisterActivity, "Connection Error", Toast.LENGTH_SHORT).show()
                } finally {
                    binding.btnRegister.isEnabled = true
                    binding.btnRegister.text = "Create Account"
                }
            }
        }

        binding.tvLoginLink.setOnClickListener {
            startActivity(Intent(this, LoginActivity::class.java))
            finish()
        }
    }

    private suspend fun checkSchoolId(schoolId: String) {
        try {
            val response = withContext(Dispatchers.IO) {
                RetrofitClient.api.checkStudentId(CheckIdRequest(schoolId))
            }

            if (response.isSuccessful && response.body() != null) {
                isIdValid = true
                binding.etUsername.setText(response.body()!!.name)
                binding.etSchoolId.error = null
            } else {
                isIdValid = false
                binding.etUsername.setText("")
                val errorMsg = if (response.code() == 409) "ID already registered" else "Invalid ID"
                binding.etSchoolId.error = errorMsg
            }
        } catch (e: Exception) {
            // Silently fail if no internet
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        scope.cancel()
    }
}