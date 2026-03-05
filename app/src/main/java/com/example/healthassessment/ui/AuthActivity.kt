package com.example.healthassessment.ui

import android.animation.ObjectAnimator
import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.view.animation.AccelerateDecelerateInterpolator
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.example.healthassessment.data.DatabaseHelper
import com.example.healthassessment.data.User
import com.example.healthassessment.data.network.RetrofitClient
import com.example.healthassessment.data.network.dto.*
import com.example.healthassessment.data.session.SessionManager
import com.example.healthassessment.databinding.ActivityAuthBinding
import kotlinx.coroutines.*
import org.json.JSONObject

class AuthActivity : AppCompatActivity() {

    private lateinit var binding: ActivityAuthBinding
    private lateinit var session: SessionManager
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private var isLoginState = true
    private var isIdValid = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityAuthBinding.inflate(layoutInflater)
        setContentView(binding.root)

        session = SessionManager(this)

        binding.btnToggle.setOnClickListener {
            toggleState()
        }

        setupLoginLogic()
        setupRegisterLogic()
    }

    private fun toggleState() {
        val screenHeight = resources.displayMetrics.heightPixels
        val slideDistance = screenHeight * 0.65f

        if (isLoginState) {
            ObjectAnimator.ofFloat(binding.slidingOverlay, "translationY", 0f, slideDistance).apply {
                duration = 600
                interpolator = AccelerateDecelerateInterpolator()
                start()
            }
            binding.loginContainer.animate().alpha(0f).setDuration(300).withEndAction {
                binding.loginContainer.visibility = View.GONE
            }
            binding.registerContainer.visibility = View.VISIBLE
            binding.registerContainer.animate().alpha(1f).setDuration(600).start()

            binding.tvOverlayTitle.text = "Hello Again!"
            binding.tvOverlayDesc.text = "Already have an account?"
            binding.btnToggle.text = "Login"

        } else {
            ObjectAnimator.ofFloat(binding.slidingOverlay, "translationY", slideDistance, 0f).apply {
                duration = 600
                interpolator = AccelerateDecelerateInterpolator()
                start()
            }
            binding.registerContainer.animate().alpha(0f).setDuration(300).withEndAction {
                binding.registerContainer.visibility = View.GONE
            }
            binding.loginContainer.visibility = View.VISIBLE
            binding.loginContainer.animate().alpha(1f).setDuration(600).start()

            binding.tvOverlayTitle.text = "Welcome!"
            binding.tvOverlayDesc.text = "No Account? Register here."
            binding.btnToggle.text = "Register"
        }
        isLoginState = !isLoginState
    }

    private fun setupLoginLogic() {
        binding.tvForgotPassword.setOnClickListener {
            val bottomSheet = ForgotPasswordActivity()
            bottomSheet.show(supportFragmentManager, "ForgotPassModal")
        }

        binding.tvRegisterHere.setOnClickListener {
            toggleState()
        }

        binding.btnLogin.setOnClickListener {
            val loginInput = binding.etLoginUsername.text.toString().trim()
            val password = binding.etLoginPassword.text.toString()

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
                        val db = DatabaseHelper(this@AuthActivity)

                        val userObj = User(
                            id = body.user.id,
                            schoolId = body.user.school_id ?: "N/A",
                            username = body.user.name,
                            password = password,
                            email = body.user.email,
                            phone = body.user.phone_number ?: ""
                        )
                        db.addUser(userObj)

                        session.saveAuthToken(body.token)
                        session.saveUserId(body.user.id)
                        session.saveUserDetails(body.user.name, body.user.email)

                        Toast.makeText(this@AuthActivity, "Welcome back, ${body.user.name}!", Toast.LENGTH_SHORT).show()

                        startActivity(Intent(this@AuthActivity, MainActivity::class.java))
                        finish()
                    } else {
                        val errorBody = res.errorBody()?.string()

                        if (res.code() == 403) {
                            try {
                                val json = JSONObject(errorBody ?: "{}")
                                val msg = json.optString("message", "Verification Required")
                                val emailFromServer = json.optString("email", "")

                                Toast.makeText(this@AuthActivity, msg, Toast.LENGTH_LONG).show()

                                val intent = Intent(this@AuthActivity, VerifyOtpActivity::class.java).apply {
                                    putExtra("EMAIL", if (emailFromServer.isNotEmpty()) emailFromServer else loginInput)
                                    putExtra("RESET_MODE", false)
                                }
                                startActivity(intent)

                            } catch (e: Exception) {
                                Toast.makeText(this@AuthActivity, "Account not verified.", Toast.LENGTH_LONG).show()
                            }
                        } else {
                            var msg = "Invalid Login Credentials"
                            try {
                                if (errorBody != null) {
                                    val json = JSONObject(errorBody)
                                    msg = json.optString("message", msg)
                                }
                            } catch (e: Exception) {
                                msg = "Server Error: ${res.code()}"
                            }
                            Toast.makeText(this@AuthActivity, msg, Toast.LENGTH_LONG).show()
                        }
                    }
                } catch (e: Exception) {
                    binding.btnLogin.isEnabled = true
                    binding.btnLogin.text = "Sign In"
                    Toast.makeText(this@AuthActivity, "Connection Error: ${e.message}", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun setupRegisterLogic() {

        supportFragmentManager.setFragmentResultListener("PRIVACY_REQUEST", this) { _, bundle ->
            val didAgree = bundle.getBoolean("DID_AGREE", false)
            binding.cbPrivacyPolicy.isChecked = didAgree
        }

        binding.tvPrivacyPolicyLink.setOnClickListener {
            val policyModal = PrivacyPolicyActivity()
            policyModal.show(supportFragmentManager, "PrivacyPolicyModal")
        }

        // ✅ FIX: Safe text updates with Kotlin null-safety handled
        binding.etRegSchoolId.addTextChangedListener(object : TextWatcher {
            private var searchJob: Job? = null
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}

            override fun afterTextChanged(s: Editable?) {
                val schoolId = s?.toString()?.trim() ?: ""

                searchJob?.cancel()

                if (schoolId.length < 4) {
                    isIdValid = false
                    // Null-safe check before updating the UI
                    if (binding.etRegUsername.text.toString().isNotEmpty()) {
                        binding.etRegUsername.setText("")
                    }
                    if (binding.etRegSchoolId.error != null) {
                        binding.etRegSchoolId.error = null
                    }
                    return
                }

                searchJob = scope.launch {
                    delay(800)
                    checkSchoolId(schoolId)
                }
            }
        })

        binding.btnRegister.setOnClickListener {
            val name = binding.etRegUsername.text?.toString()?.trim().orEmpty()
            val email = binding.etRegEmail.text?.toString()?.trim().orEmpty()
            val phone = binding.etRegPhone.text?.toString()?.trim().orEmpty()
            val password = binding.etRegPassword.text?.toString().orEmpty()
            val confirm = binding.etRegConfirm.text?.toString().orEmpty()
            val schoolId = binding.etRegSchoolId.text?.toString()?.trim().orEmpty()

            if (!isIdValid) {
                Toast.makeText(this, "Please enter a valid, unregistered School ID", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            if (schoolId.isEmpty() || name.isEmpty() || email.isEmpty() || phone.isEmpty() || password.isEmpty() || confirm.isEmpty()) {
                Toast.makeText(this, "Please fill all fields", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            if (!phone.matches("^09\\d{9}$".toRegex())) {
                binding.etRegPhone.error = "Must be 09XXXXXXXXX (11 digits)"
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

                    val res = withContext(Dispatchers.IO) {
                        RetrofitClient.api.requestRegisterOtp(
                            RequestOtpRequest(email = email, phone_number = phone, school_id = schoolId)
                        )
                    }

                    if (res.isSuccessful) {
                        Toast.makeText(this@AuthActivity, "Code sent to email!", Toast.LENGTH_LONG).show()

                        val intent = Intent(this@AuthActivity, VerifyOtpActivity::class.java).apply {
                            putExtra("IS_REGISTERING", true)
                            putExtra("SCHOOL_ID", schoolId)
                            putExtra("NAME", name)
                            putExtra("EMAIL", email)
                            putExtra("PHONE", phone)
                            putExtra("PASSWORD", password)
                            putExtra("PASSWORD_CONFIRM", confirm)
                        }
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
                        Toast.makeText(this@AuthActivity, errorMessage, Toast.LENGTH_LONG).show()
                    }
                } catch (e: Exception) {
                    Toast.makeText(this@AuthActivity, "Connection Error", Toast.LENGTH_SHORT).show()
                } finally {
                    binding.btnRegister.isEnabled = true
                    binding.btnRegister.text = "Create Account"
                }
            }
        }
    }

    // ✅ FIX: Safe UI updates from network call with Kotlin null-safety handled
    private suspend fun checkSchoolId(schoolId: String) {
        try {
            val response = withContext(Dispatchers.IO) {
                RetrofitClient.api.checkStudentId(CheckIdRequest(schoolId))
            }

            if (response.isSuccessful && response.body() != null) {
                isIdValid = true
                val studentName = response.body()?.name ?: ""

                if (binding.etRegUsername.text.toString() != studentName) {
                    binding.etRegUsername.setText(studentName)
                }
                if (binding.etRegSchoolId.error != null) {
                    binding.etRegSchoolId.error = null
                }
            } else {
                isIdValid = false
                if (binding.etRegUsername.text.toString().isNotEmpty()) {
                    binding.etRegUsername.setText("")
                }

                val errorMsg = if (response.code() == 409) "ID already registered" else "Invalid ID"
                if (binding.etRegSchoolId.error != errorMsg) {
                    binding.etRegSchoolId.error = errorMsg
                }
            }
        } catch (e: Exception) {
            isIdValid = false
            // Gracefully ignore network drops so the app doesn't crash
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        scope.cancel()
    }
}