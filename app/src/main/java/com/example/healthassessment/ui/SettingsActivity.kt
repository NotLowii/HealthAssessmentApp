package com.example.healthassessment.ui

import android.os.Bundle
import android.widget.Toast
import com.example.healthassessment.data.DatabaseHelper
import com.example.healthassessment.data.network.RetrofitClient
import com.example.healthassessment.data.network.dto.UpdateProfileRequest
import com.example.healthassessment.databinding.ActivitySettingsBinding
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class SettingsActivity : BaseActivity() {
    private lateinit var binding: ActivitySettingsBinding
    private lateinit var dbHelper: DatabaseHelper

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // Toolbar
        setSupportActionBar(binding.toolbarSettings)
        binding.toolbarSettings.setNavigationOnClickListener { onBackPressedDispatcher.onBackPressed() }

        dbHelper = DatabaseHelper(this)

        val userId = sessionManager.getUserId()
        if (userId != -1L) {
            binding.etSettingsUsername.setText(dbHelper.getUsername(userId) ?: "")
            binding.etSettingsSchoolId.setText(dbHelper.getSchoolId(userId) ?: "N/A")
        }

        binding.btnSaveSettings.setOnClickListener {
            saveChanges()
        }
    }

    // BaseActivity.onResume() handles auto-logout check here automatically!

    private fun saveChanges() {
        val userId = sessionManager.getUserId()
        val token = sessionManager.getToken()

        if (token.isNullOrEmpty()) {
            handleAuthError(401)
            return
        }

        val newUsername = binding.etSettingsUsername.text.toString().trim()
        val password = binding.etSettingsPassword.text.toString().trim()
        val confirm = binding.etSettingsConfirmPassword.text.toString().trim()

        if (newUsername.isEmpty()) {
            Toast.makeText(this, "Username cannot be empty.", Toast.LENGTH_SHORT).show()
            return
        }

        if (password.isNotEmpty() && password != confirm) {
            Toast.makeText(this, "Passwords do not match.", Toast.LENGTH_SHORT).show()
            return
        }

        binding.btnSaveSettings.isEnabled = false
        binding.btnSaveSettings.text = "Saving..."

        CoroutineScope(Dispatchers.Main).launch {
            try {
                val response = withContext(Dispatchers.IO) {
                    RetrofitClient.api.updateProfile(
                        UpdateProfileRequest(
                            user_id = userId,
                            name = newUsername,
                            phone_number = "",
                            password = if (password.isEmpty()) null else password
                        )
                    )
                }

                if (handleAuthError(response.code())) return@launch

                if (response.isSuccessful) {
                    dbHelper.updateUserInfo(userId, newUsername, if (password.isEmpty()) null else password)
                    Toast.makeText(this@SettingsActivity, "Profile updated successfully!", Toast.LENGTH_SHORT).show()
                    finish()
                } else {
                    Toast.makeText(this@SettingsActivity, "Update Failed: ${response.message()}", Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                Toast.makeText(this@SettingsActivity, "Error: ${e.message}", Toast.LENGTH_SHORT).show()
            } finally {
                binding.btnSaveSettings.isEnabled = true
                binding.btnSaveSettings.text = "Save Changes"
            }
        }
    }
}