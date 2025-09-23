package com.example.healthassessment.ui

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.example.healthassessment.databinding.ActivityGuidanceBinding

/**
 * Provides contact information for the guidance office.
 */
class GuidanceActivity : AppCompatActivity() {
    private lateinit var binding: ActivityGuidanceBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityGuidanceBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // ✅ Back button in toolbar
        binding.toolbarGuidance.setNavigationOnClickListener {
            onBackPressedDispatcher.onBackPressed()
        }

        // ✅ Send email button
        binding.btnSendMail.setOnClickListener {
            val message = binding.etMessage.text.toString().trim()
            if (message.isNotEmpty()) {
                val email = binding.tvGuidanceEmail.text.toString()
                val intent = Intent(Intent.ACTION_SENDTO).apply {
                    data = Uri.parse("mailto:$email")
                    putExtra(Intent.EXTRA_SUBJECT, "Student Inquiry")
                    putExtra(Intent.EXTRA_TEXT, message)
                }
                try {
                    startActivity(Intent.createChooser(intent, "Send Email via"))
                } catch (e: Exception) {
                    Toast.makeText(this, "No email app found.", Toast.LENGTH_SHORT).show()
                }
            } else {
                Toast.makeText(this, "Please write a message first.", Toast.LENGTH_SHORT).show()
            }
        }
    }
}
