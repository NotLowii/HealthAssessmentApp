package com.example.healthassessment.ui

import android.os.Bundle
import com.example.healthassessment.databinding.ActivityPrivacyPolicyBinding


class PrivacyPolicyActivity : BaseActivity() {

    private lateinit var binding: ActivityPrivacyPolicyBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityPrivacyPolicyBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // Set up toolbar with back navigation
        setSupportActionBar(binding.toolbarPrivacy)
        binding.toolbarPrivacy.setNavigationOnClickListener { finish() }

        // Set the full privacy policy text.
        binding.tvPolicyContent.text = """
    Our Privacy Policy explains how we handle and protect your information. We collect your username, email, and optional phone number solely for account management purposes. We also store your assessment responses to help you track your mental health over time. Your data is stored securely on our servers and is never shared with third parties without your consent.
    The information gathered via the PHQ‑9 and GAD‑7 assessments is used to compute scores that help you understand your mental well‑being. These scores may be stored with your account so you can view trends over time. Only you and authorized administrators have access to this data.
    By continuing to use this app and completing the registration process, you agree to the collection and use of your information in accordance with this policy. If you have any questions or concerns about how your data is handled, please contact our support team."""
    }

}
