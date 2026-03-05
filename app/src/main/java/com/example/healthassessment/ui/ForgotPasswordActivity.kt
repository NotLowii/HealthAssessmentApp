package com.example.healthassessment.ui

import android.app.Dialog
import android.content.Intent // ✅ FIX: Added Intent import
import android.os.Bundle
import android.util.Patterns
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.Toast
import com.example.healthassessment.data.network.RetrofitClient
import com.example.healthassessment.databinding.ActivityForgotPasswordBinding
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

class ForgotPasswordActivity : BottomSheetDialogFragment() {

    private var _binding: ActivityForgotPasswordBinding? = null
    private val binding get() = _binding!!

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
        _binding = ActivityForgotPasswordBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.btnSendCode.setOnClickListener {
            val email = binding.etEmail.text.toString().trim()

            if (email.isEmpty()) {
                binding.etEmail.error = "Please enter your email"
                binding.etEmail.requestFocus()
                return@setOnClickListener
            }

            if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
                binding.etEmail.error = "Please enter a valid email format"
                binding.etEmail.requestFocus()
                return@setOnClickListener
            }

            sendCode(email)
        }
    }

    private fun sendCode(email: String) {
        binding.btnSendCode.isEnabled = false
        binding.btnSendCode.text = "Sending..."

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val response = RetrofitClient.api.forgotPassword(email)

                withContext(Dispatchers.Main) {
                    binding.btnSendCode.isEnabled = true
                    binding.btnSendCode.text = "Send Reset Code"

                    if (response.isSuccessful) {
                        Toast.makeText(requireContext(), "Code sent to email!", Toast.LENGTH_SHORT).show()

                        // ✅ FIX: Use Intent instead of Fragment arguments
                        val intent = Intent(requireContext(), VerifyOtpActivity::class.java).apply {
                            putExtra("EMAIL", email)
                            putExtra("RESET_MODE", true)
                        }
                        startActivity(intent)

                        dismiss() // Closes the forgot password modal automatically
                    } else {
                        val errorBody = response.errorBody()?.string()
                        var msg = "Failed to send reset code"

                        try {
                            if (errorBody != null) {
                                val json = JSONObject(errorBody)
                                if (json.has("errors")) {
                                    val errors = json.getJSONObject("errors")
                                    if (errors.has("email")) {
                                        msg = errors.getJSONArray("email").getString(0)
                                    }
                                } else {
                                    msg = json.optString("message", msg)
                                }
                            }
                        } catch (e: Exception) {
                            msg = "Server Error: ${response.code()}"
                        }

                        Toast.makeText(requireContext(), msg, Toast.LENGTH_LONG).show()
                        binding.etEmail.error = msg
                        binding.etEmail.requestFocus()
                    }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    binding.btnSendCode.isEnabled = true
                    binding.btnSendCode.text = "Send Reset Code"
                    Toast.makeText(requireContext(), "Connection Error: Please check your internet.", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}