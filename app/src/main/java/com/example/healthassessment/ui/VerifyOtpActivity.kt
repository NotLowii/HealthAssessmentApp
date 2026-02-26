package com.example.healthassessment.ui

import android.app.Dialog
import android.content.Intent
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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class VerifyOtpActivity : BottomSheetDialogFragment() {
    private var _binding: ActivityVerifyOtpBinding? = null
    private val binding get() = _binding!!
    private lateinit var session: SessionManager

    private var email: String = ""
    private var isResetMode = false
    private var isRegistering = false
    private var schoolId = ""
    private var name = ""
    private var phone = ""
    private var password = ""
    private var confirmPassword = ""

    private var countDownTimer: CountDownTimer? = null

    // NEW: Starts at 1 minute (60,000 ms) and increases by 1 minute on every resend
    private var currentCooldownMs: Long = 60000L

    // Force the modal to resize and expand when the keyboard pops up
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

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = ActivityVerifyOtpBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        session = SessionManager(requireContext())

        // Retrieve data from arguments (instead of intent)
        arguments?.let {
            email = it.getString("EMAIL", "")
            isResetMode = it.getBoolean("RESET_MODE", false)
            isRegistering = it.getBoolean("IS_REGISTERING", false)
            schoolId = it.getString("SCHOOL_ID", "")
            name = it.getString("NAME", "")
            phone = it.getString("PHONE", "")
            password = it.getString("PASSWORD", "")
            confirmPassword = it.getString("PASSWORD_CONFIRM", "")
        }

        binding.tvEmailDisplay.text = "Code sent to: $email"

        // CHANGE EMAIL LOGIC
        binding.tvChangeEmail.setOnClickListener {
            dismiss() // Just close the modal so they can fix their email on the form below!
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
            val otp = binding.etOtp.text.toString().trim()
            if (otp.length < 6) {
                Toast.makeText(requireContext(), "Enter valid 6-digit code", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            if (isResetMode) {
                val newPass = binding.etNewPassword.text.toString()
                if (newPass.length < 6) {
                    Toast.makeText(requireContext(), "Password too short", Toast.LENGTH_SHORT).show()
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

                // Allow them to click resend again
                binding.tvResend.isEnabled = true
                binding.tvResend.setTextColor(ContextCompat.getColor(requireContext(), R.color.purple_700))
            }
        }.start()
    }

    private fun resendCode() {
        binding.tvResend.isEnabled = false
        Toast.makeText(requireContext(), "Requesting new code...", Toast.LENGTH_SHORT).show()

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
                        Toast.makeText(requireContext(), "New code sent!", Toast.LENGTH_SHORT).show()

                        // INCREMENTAL PENALTY: Add 1 extra minute for the next time they hit resend
                        currentCooldownMs += 60000L

                        binding.btnVerify.isEnabled = true
                        binding.btnVerify.alpha = 1.0f
                        startTimer()
                    } else {
                        Toast.makeText(requireContext(), "Failed to resend code.", Toast.LENGTH_SHORT).show()
                        binding.tvResend.isEnabled = true
                    }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    Toast.makeText(requireContext(), "Network error.", Toast.LENGTH_SHORT).show()
                    binding.tvResend.isEnabled = true
                }
            }
        }
    }

    private fun completeRegistration(otp: String) {
        binding.btnVerify.isEnabled = false
        binding.btnVerify.text = "Creating Account..."

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val response = RetrofitClient.api.register(
                    RegisterRequest(school_id = schoolId, name = name, email = email, phone_number = phone, password = password, password_confirmation = confirmPassword, otp = otp)
                )

                withContext(Dispatchers.Main) {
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
                        startActivity(Intent(requireContext(), MainActivity::class.java).apply {
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                        })
                        dismiss()
                    } else {
                        Toast.makeText(requireContext(), "Invalid Code or Expired", Toast.LENGTH_LONG).show()
                    }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    binding.btnVerify.isEnabled = true
                    binding.btnVerify.text = "Verify"
                    Toast.makeText(requireContext(), "Connection Error", Toast.LENGTH_SHORT).show()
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
                        session.saveAuthToken(body.token)
                        session.saveUserId(body.user.id)
                        session.saveUserDetails(body.user.name, body.user.email)

                        val db = DatabaseHelper(requireContext())
                        val userObj = User(id = body.user.id, schoolId = body.user.school_id ?: "N/A", username = body.user.name, password = "", email = body.user.email, phone = body.user.phone_number ?: "")
                        db.addUser(userObj)

                        Toast.makeText(requireContext(), "Verified! Welcome ${body.user.name}", Toast.LENGTH_SHORT).show()
                        startActivity(Intent(requireContext(), MainActivity::class.java).apply {
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                        })
                        dismiss()
                    } else {
                        Toast.makeText(requireContext(), "Invalid Code", Toast.LENGTH_LONG).show()
                    }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    binding.btnVerify.isEnabled = true
                    binding.btnVerify.text = "Verify"
                    Toast.makeText(requireContext(), "Connection Error", Toast.LENGTH_SHORT).show()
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
                        Toast.makeText(requireContext(), "Password Changed Successfully!", Toast.LENGTH_LONG).show()
                        dismiss()
                    } else {
                        Toast.makeText(requireContext(), "Reset Failed", Toast.LENGTH_LONG).show()
                    }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    binding.btnVerify.isEnabled = true
                    binding.btnVerify.text = "Reset Password"
                    Toast.makeText(requireContext(), "Connection Error", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        countDownTimer?.cancel()
        _binding = null
    }
}