package com.example.healthassessment.ui

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.example.healthassessment.data.network.RetrofitClient
import com.example.healthassessment.data.network.dto.LoginRequest
import com.example.healthassessment.data.session.SessionManager
import com.example.healthassessment.databinding.ActivityLoginBinding
import kotlinx.coroutines.*
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

class LoginActivity : AppCompatActivity() {

    private lateinit var binding: ActivityLoginBinding
    private lateinit var session: SessionManager
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityLoginBinding.inflate(layoutInflater)
        setContentView(binding.root)

        session = SessionManager(this)

        binding.btnLogin.setOnClickListener {
            val login = binding.etUsername.text.toString().trim()
            val password = binding.etPassword.text.toString()

            if (login.isEmpty() || password.isEmpty()) {
                Toast.makeText(this, "Enter phone/email and password", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            // ✅ True internet check
            if (!hasInternet(this)) {
                Toast.makeText(this, "Error: You are offline", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            scope.launch {
                try {
                    val res = withContext(Dispatchers.IO) {
                        RetrofitClient.api.login(LoginRequest(login = login, password = password))
                    }

                    if (res.isSuccessful && res.body() != null) {
                        val body = res.body()!!
                        session.saveAuth(body.token, body.user.id)

                        Toast.makeText(this@LoginActivity, "Login successful", Toast.LENGTH_SHORT).show()
                        startActivity(Intent(this@LoginActivity, ConsentActivity::class.java))
                        finish()
                    } else {
                        // ✅ Show server message if any (very important)
                        val msg = res.errorBody()?.string()
                        val pretty = if (!msg.isNullOrBlank()) msg else "Invalid login"
                        Toast.makeText(this@LoginActivity, pretty, Toast.LENGTH_LONG).show()
                    }

                } catch (e: UnknownHostException) {
                    // Domain not reachable / DNS / wrong base URL
                    Toast.makeText(this@LoginActivity, "Cannot reach server. Check your domain/base URL.", Toast.LENGTH_LONG).show()

                } catch (e: SocketTimeoutException) {
                    Toast.makeText(this@LoginActivity, "Server timeout. Try again.", Toast.LENGTH_SHORT).show()

                } catch (e: IOException) {
                    // Network exists but call failed: SSL/HTTP blocked/server down
                    Toast.makeText(this@LoginActivity, "Network error: cannot connect to server.", Toast.LENGTH_LONG).show()

                } catch (e: Exception) {
                    Toast.makeText(this@LoginActivity, "Error: ${e.message}", Toast.LENGTH_SHORT).show()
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

    private fun hasInternet(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val network = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(network) ?: return false

            val hasInternet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            val isValidated = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)

            return hasInternet && isValidated
        } else {
            @Suppress("DEPRECATION")
            val netInfo = cm.activeNetworkInfo
            @Suppress("DEPRECATION")
            return netInfo != null && netInfo.isConnected
        }
    }
}
