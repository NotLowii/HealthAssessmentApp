package com.example.healthassessment.ui

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import com.example.healthassessment.databinding.ActivityGuidanceBinding

class GuidanceActivity : AppCompatActivity() {
    private lateinit var binding: ActivityGuidanceBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityGuidanceBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // Back button in the toolbar
        binding.toolbarGuidance.setNavigationOnClickListener {
            onBackPressedDispatcher.onBackPressed()
        }

        // Open the guidance Facebook page when the entire card is clicked
        binding.cardFacebook.setOnClickListener {
            val url = "https://www.facebook.com/profile.php?id=100090139669823&mibextid=ZbWKwL"
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
            startActivity(intent)
        }
    }
}