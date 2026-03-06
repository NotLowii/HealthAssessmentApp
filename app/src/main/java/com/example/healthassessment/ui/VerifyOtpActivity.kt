package com.example.healthassessment.ui

import android.app.Dialog
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Bundle
import android.os.CountDownTimer
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.Toast
import androidx.core.content.ContextCompat
import com.example.healthassessment.R
import com.example.healthassessment.data.DatabaseHelper
import com.example.healthassessment.data.User
import com.example.healthassessment.data.network.RetrofitClient
import com.example.healthassessment.data.network.dto.RegisterRequest
import com.example.healthassessment.data.network.dto.RequestOtpRequest
import com.example.healthassessment.data.session.SessionManager
import com.example.healthassessment.databinding.ActivityVerifyOtpBinding
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import kotlinx.coroutines.*
import java.util.concurrent.TimeUnit

class VerifyOtpActivity : BottomSheetDialogFragment() {

    private var _binding: ActivityVerifyOtpBinding? = null
    private val binding get() = _binding!!

    private lateinit var session: SessionManager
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

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val dialog = super.onCreateDialog(savedInstanceState) as BottomSheetDialog

        dialog.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)

        dialog.setOnShowListener {
            val bottomSheet = dialog.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)
            bottomSheet?.let {
                val behavior = BottomSheetBehavior.from(it)
                behavior.state = BottomSheetBehavior.STATE_EXPANDED
                behavior.skipCollapsed = true
            }
        }
        return dialog
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = ActivityVerifyOtpBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        session = SessionManager(requireContext())

        // Retrieve data from arguments (Bundle) instead of Intent
        email = arguments?.getString("EMAIL") ?: ""
        isResetMode = arguments?.getBoolean("RESET_MODE") ?: false
        isRegistering = arguments?.getBoolean("IS_REGISTERING") ?: false
        schoolId = arguments?.getString("SCHOOL_ID") ?: ""
        name = arguments?.getString("NAME") ?: ""
        phone = arguments?.getString("PHONE") ?: ""
        password = arguments?.getString("PASSWORD") ?: ""
        confirmPassword = arguments?.getString("PASSWORD_CONFIRM") ?: ""

        binding.tvEmailDisplay.text = "Code sent to: $email"

        binding.tvChangeEmail.setOnClickListener {
            dismiss() // Close the modal
        }

        startTimer()

        if (isResetMode) {
            binding.tilNewPassword.visibility = View.VISIBLE
            binding.tvTitle.text = "Reset Password"
            binding.btnVerify.text = "Reset Password"
            binding.tvEmailDisplay.visibility = View.GONE
            binding.llChangeEmail.visibility = View.GONE
        }

        binding.btnVerify.setOnClickListener {
            if (!isNetworkAvailable()) {
                Toast.makeText(requireContext(), "No internet connection.", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            // Clear previous errors
            binding.tilNewPassword.isErrorEnabled = false

            val otp = binding.etOtp.text.toString().trim()
            if (otp.length < 6) {
                Toast.makeText(requireContext(), "Enter valid 6-digit code", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            if (isResetMode) {
                val newPass = binding.etNewPassword.text.toString()
                if (!isPasswordStrong(newPass)) {
                    // ✅ FIX: Setting the error on the outer wrapper (tilNewPassword) so it appears below the input nicely.
                    binding.tilNewPassword.error = "Must be at least 8 chars, 1 number, and 1 uppercase letter"
                    Toast.makeText(requireContext(), "Please choose a stronger password", Toast.LENGTH_LONG).show()
                    return@setOnClickListener
                }
                resetPassword(otp, newPass)
            } else if (isRegistering) {
                completeRegistration(otp)
            } else {
                verifyAccount(otp)
            }
        }

        binding.tvResend.setOnClickListener {
            if (!isNetworkAvailable()) {
                Toast.makeText(requireContext(), "No internet connection.", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            resendCode()
        }
    }

    private fun isNetworkAvailable(): Boolean {
        val connectivityManager = requireContext().getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = connectivityManager.activeNetwork ?: return false
        val capabilities = connectivityManager.getNetworkCapabilities(network) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun isPasswordStrong(password: String): Boolean {
        return password.length >= 8 && password.any { it.isUpperCase() } && password.any { it.isDigit() }
    }

    private fun startTimer() {
        binding.tvResend.isEnabled = false
        binding.tvResend.setTextColor(ContextCompat.getColor(requireContext(), android.R.color.darker_gray))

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
                binding.tvResend.setTextColor(ContextCompat.getColor(requireContext(), R.color.purple_700))
            }
        }.start()
    }

    private fun resendCode() {
        binding.tvResend.isEnabled = false
        Toast.makeText(requireContext(), "Requesting new code...", Toast.LENGTH_SHORT).show()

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
                    Toast.makeText(requireContext(), "New code sent!", Toast.LENGTH_SHORT).show()
                    currentCooldownMs += 60000L
                    binding.btnVerify.isEnabled = true
                    binding.btnVerify.alpha = 1.0f
                    startTimer()
                } else {
                    Toast.makeText(requireContext(), "Failed to resend code.", Toast.LENGTH_SHORT).show()
                    binding.tvResend.isEnabled = true
                }
            } catch (e: Exception) {
                Toast.makeText(requireContext(), "Network error.", Toast.LENGTH_SHORT).show()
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

                    val db = DatabaseHelper(requireContext())
                    val userObj = User(id = body.user.id, schoolId = body.user.school_id ?: "N/A", username = body.user.name, password = password, email = body.user.email, phone = body.user.phone_number ?: "")
                    db.addUser(userObj)

                    Toast.makeText(requireContext(), "Account Created & Verified!", Toast.LENGTH_SHORT).show()

                    val intent = Intent(requireContext(), MainActivity::class.java)
                    intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                    startActivity(intent)
                    requireActivity().finish()
                } else {
                    val errorBody = response.errorBody()?.string()
                    var errorMessage = "Registration Failed"

                    try {
                        if (errorBody != null) {
                            val json = org.json.JSONObject(errorBody)
                            errorMessage = json.optString("message", errorMessage)

                            if (json.has("errors")) {
                                val errors = json.getJSONObject("errors")
                                val firstKey = errors.keys().next()
                                errorMessage = errors.getJSONArray(firstKey).getString(0)
                            }
                        }
                    } catch (e: Exception) {
                        errorMessage = "Server Error: ${response.code()}"
                    }

                    Toast.makeText(requireContext(), errorMessage, Toast.LENGTH_LONG).show()
                }
            } catch (e: Exception) {
                binding.btnVerify.isEnabled = true
                binding.btnVerify.text = "Verify"
                Toast.makeText(requireContext(), "Connection Error: ${e.message}", Toast.LENGTH_LONG).show()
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

                    val db = DatabaseHelper(requireContext())
                    val userObj = User(id = body.user.id, schoolId = body.user.school_id ?: "N/A", username = body.user.name, password = "", email = body.user.email, phone = body.user.phone_number ?: "")
                    db.addUser(userObj)

                    Toast.makeText(requireContext(), "Verified! Welcome ${body.user.name}", Toast.LENGTH_SHORT).show()

                    val intent = Intent(requireContext(), MainActivity::class.java)
                    intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                    startActivity(intent)
                    requireActivity().finish()
                } else {
                    Toast.makeText(requireContext(), "Invalid Code", Toast.LENGTH_LONG).show()
                }
            } catch (e: Exception) {
                binding.btnVerify.isEnabled = true
                binding.btnVerify.text = "Verify"
                Toast.makeText(requireContext(), "Connection Error", Toast.LENGTH_SHORT).show()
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
                    Toast.makeText(requireContext(), "Password Changed Successfully!", Toast.LENGTH_LONG).show()
                    dismiss()
                } else {
                    Toast.makeText(requireContext(), "Reset Failed", Toast.LENGTH_LONG).show()
                }
            } catch (e: Exception) {
                binding.btnVerify.isEnabled = true
                binding.btnVerify.text = "Reset Password"
                Toast.makeText(requireContext(), "Connection Error", Toast.LENGTH_SHORT).show()
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        countDownTimer?.cancel()
        scope.cancel()
        _binding = null
    }
}