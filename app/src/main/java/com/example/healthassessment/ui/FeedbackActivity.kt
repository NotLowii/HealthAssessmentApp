package com.example.healthassessment.ui

import android.os.Bundle
import android.widget.Toast
import com.example.healthassessment.databinding.ActivityFeedbackBinding
import com.example.healthassessment.data.network.RetrofitClient
import com.example.healthassessment.data.network.dto.FeedbackRequest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class FeedbackActivity : BaseActivity() { // Inheriting from BaseActivity to use sessionManager

    private lateinit var binding: ActivityFeedbackBinding
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityFeedbackBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // Handle Back Button
        binding.toolbarFeedback.setNavigationOnClickListener {
            onBackPressedDispatcher.onBackPressed()
        }

        // Handle Submit Button
        binding.btnSubmitFeedback.setOnClickListener {
            submitFeedbackToServer()
        }
    }

    private fun submitFeedbackToServer() {
        val feedbackText = binding.etFeedbackMessage.text.toString().trim()
        val rating = binding.ratingBar.rating.toInt()

        // Validate Rating
        if (rating == 0) {
            Toast.makeText(this, "Please select a star rating", Toast.LENGTH_SHORT).show()
            return
        }

        // Validate Message (Your Laravel backend requires this field)
        if (feedbackText.isEmpty()) {
            binding.etFeedbackMessage.error = "Please enter your feedback"
            return
        }

        // Get Auth Token
        val token = sessionManager.getToken()
        if (token.isNullOrEmpty()) {
            Toast.makeText(this, "Authentication error. Please log in again.", Toast.LENGTH_SHORT).show()
            return
        }

        // Update UI to show loading state
        binding.btnSubmitFeedback.isEnabled = false
        binding.btnSubmitFeedback.text = "Submitting..."

        // Launch Coroutine to send data to Laravel
        scope.launch {
            try {
                val request = FeedbackRequest(message = feedbackText, rating = rating)

                val response = withContext(Dispatchers.IO) {
                    RetrofitClient.api.submitFeedback("Bearer $token", request)
                }

                if (response.isSuccessful) {
                    Toast.makeText(this@FeedbackActivity, "Thank you for your feedback!", Toast.LENGTH_SHORT).show()
                    finish() // Close the screen and return to settings
                } else {
                    // Reset UI on failure
                    binding.btnSubmitFeedback.isEnabled = true
                    binding.btnSubmitFeedback.text = "Submit Feedback"
                    Toast.makeText(this@FeedbackActivity, "Failed to send feedback. Try again.", Toast.LENGTH_SHORT).show()
                }

            } catch (e: Exception) {
                // Reset UI on network error
                binding.btnSubmitFeedback.isEnabled = true
                binding.btnSubmitFeedback.text = "Submit Feedback"
                Toast.makeText(this@FeedbackActivity, "Network error: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        scope.cancel() // Prevent memory leaks when leaving the screen
    }
}