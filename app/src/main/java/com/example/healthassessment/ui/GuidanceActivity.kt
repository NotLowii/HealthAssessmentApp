package com.example.healthassessment.ui

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.healthassessment.data.network.RetrofitClient
import com.example.healthassessment.data.session.SessionManager
import com.example.healthassessment.databinding.ActivityGuidanceBinding
import com.example.healthassessment.ui.adapters.SupportContactAdapter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class GuidanceActivity : AppCompatActivity() {
    private lateinit var binding: ActivityGuidanceBinding
    private lateinit var sessionManager: SessionManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityGuidanceBinding.inflate(layoutInflater)
        setContentView(binding.root)

        sessionManager = SessionManager(this)

        // Handle Back Button
        binding.toolbarGuidance.setNavigationOnClickListener {
            onBackPressedDispatcher.onBackPressed()
        }

        // ✅ Hardcoded Primary Guidance Contact using our new bulletproof function
        binding.cardFacebook.setOnClickListener {
            openFacebookLink("https://www.facebook.com/profile.php?id=100090139669823&mibextid=ZbWKwL")
        }

        // Initialize RecyclerView
        binding.rvSupportContacts.layoutManager = LinearLayoutManager(this)

        // Fetch API Data
        fetchDynamicContacts()
    }

    private fun fetchDynamicContacts() {
        val token = sessionManager.getToken()
        if (token.isNullOrEmpty()) {
            Toast.makeText(this, "Authentication error. Please log in again.", Toast.LENGTH_SHORT).show()
            return
        }

        binding.pbLoading.visibility = View.VISIBLE

        CoroutineScope(Dispatchers.Main).launch {
            try {
                val response = withContext(Dispatchers.IO) {
                    RetrofitClient.api.getSupportContacts("Bearer $token")
                }

                if (response.isSuccessful && response.body() != null) {
                    val allContacts = response.body()!!

                    // Safely filter out inactive contacts
                    val activeContacts = allContacts.filter { contact ->
                        val activeState = contact.is_active.toString()
                        activeState == "1" || activeState == "1.0" || activeState == "true"
                    }

                    // ✅ Initialize Adapter and pass the raw database string directly into our cleaner function!
                    binding.rvSupportContacts.adapter = SupportContactAdapter(activeContacts) { clickedUrl ->
                        openFacebookLink(clickedUrl)
                    }

                } else {
                    Toast.makeText(this@GuidanceActivity, "Server Error: ${response.code()}", Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                Toast.makeText(this@GuidanceActivity, "Error: ${e.message}", Toast.LENGTH_LONG).show()
            } finally {
                binding.pbLoading.visibility = View.GONE
            }
        }
    }

    // ✅ The Bulletproof Link Opener
    private fun openFacebookLink(rawUrl: String) {
        try {
            // 1. Destroy any invisible database characters, zero-width spaces, or line breaks
            // This regex [^\\x20-\\x7E] removes anything that isn't a standard, printable keyboard character.
            var cleanUrl = rawUrl.replace(Regex("[^\\x20-\\x7E]"), "").trim()

            // 2. Add https:// if missing
            if (!cleanUrl.startsWith("http://") && !cleanUrl.startsWith("https://")) {
                cleanUrl = "https://$cleanUrl"
            }

            // 3. Fire the Intent
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(cleanUrl))

            // Force it to behave like a new screen to bypass context blocks
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

            startActivity(intent)

        } catch (e: Exception) {
            Toast.makeText(this, "Failed to open link: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }
}