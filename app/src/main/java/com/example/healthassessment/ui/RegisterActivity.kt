package com.example.healthassessment.ui

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.example.healthassessment.data.network.RetrofitClient
import com.example.healthassessment.data.network.dto.RegisterRequest
import com.example.healthassessment.data.session.SessionManager
import com.example.healthassessment.databinding.ActivityRegisterBinding
import kotlinx.coroutines.*

class RegisterActivity : AppCompatActivity() {

    private lateinit var binding: ActivityRegisterBinding
    private lateinit var session: SessionManager
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityRegisterBinding.inflate(layoutInflater)
        setContentView(binding.root)

        session = SessionManager(this)

        binding.btnRegister.setOnClickListener {
            val name = binding.etUsername.text?.toString()?.trim().orEmpty()
            val email = binding.etEmail.text?.toString()?.trim().orEmpty()
            val phone = binding.etPhoneNumber.text?.toString()?.trim().orEmpty()
            val password = binding.etPassword.text?.toString().orEmpty()
            val confirm = binding.etConfirmPassword.text?.toString().orEmpty()

            if (name.isEmpty() || email.isEmpty() || phone.isEmpty() || password.isEmpty() || confirm.isEmpty()) {
                Toast.makeText(this, "Please fill all fields", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            if (password != confirm) {
                Toast.makeText(this, "Passwords do not match", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            scope.launch {
                try {
                    val res = withContext(Dispatchers.IO) {
                        RetrofitClient.api.register(
                            RegisterRequest(
                                name = name,
                                email = email,
                                phone_number = phone,
                                password = password,
                                password_confirmation = confirm
                            )
                        )
                    }

                    if (res.isSuccessful && res.body() != null) {
                        val body = res.body()!!
                        session.saveAuth(body.token, body.user.id)

                        Toast.makeText(this@RegisterActivity, "Registration successful!", Toast.LENGTH_SHORT).show()
                        startActivity(Intent(this@RegisterActivity, ConsentActivity::class.java))
                        finish()
                    } else {
                        val errorText = res.errorBody()?.string()
                        Toast.makeText(
                            this@RegisterActivity,
                            "Registration failed (${res.code()}): $errorText",
                            Toast.LENGTH_LONG
                        ).show()

                    }
                } catch (e: Exception) {
                    Toast.makeText(this@RegisterActivity, "Error: ${e.message}", Toast.LENGTH_SHORT).show()
                }
            }
        }

        binding.tvLoginLink.setOnClickListener {
            startActivity(Intent(this, LoginActivity::class.java))
            finish()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        scope.cancel()
    }
}
