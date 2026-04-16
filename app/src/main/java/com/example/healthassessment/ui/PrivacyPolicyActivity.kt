package com.example.healthassessment.ui

import android.app.Dialog
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import com.example.healthassessment.databinding.ActivityPrivacyPolicyBinding
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.bottomsheet.BottomSheetDialogFragment

class PrivacyPolicyActivity : BottomSheetDialogFragment() {

    private var _binding: ActivityPrivacyPolicyBinding? = null
    private val binding get() = _binding!!

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val dialog = super.onCreateDialog(savedInstanceState) as BottomSheetDialog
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
        _binding = ActivityPrivacyPolicyBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // User Agrees -> Send signal = true
        binding.btnAgree.setOnClickListener {
            val result = Bundle().apply { putBoolean("DID_AGREE", true) }
            parentFragmentManager.setFragmentResult("PRIVACY_REQUEST", result)
            dismiss()
        }

        // User Declines -> Send signal = false
        binding.btnDecline.setOnClickListener {
            val result = Bundle().apply { putBoolean("DID_AGREE", false) }
            parentFragmentManager.setFragmentResult("PRIVACY_REQUEST", result)
            dismiss()
        }

        binding.tvPolicyContent.text = """
Privacy Policy for ACC Care

1. Information We Collect
Our Privacy Policy explains how we handle and protect your information. We collect your username, email, and optional phone number solely for account management purposes. We also store your assessment responses to help you track your well-being over time. Your data is stored securely on our servers and is never shared with third parties without your explicit consent.

2. How We Use Your Data (Assessments & AI Chatbot)
The information gathered via the PHQ‑9 and GAD‑7 assessments is used to compute scores that help you understand your mental well‑being trends. Additionally, when you interact with the ACC Care AI Chatbot, your conversation data is processed solely to provide relevant responses and support. Only you and authorized administrators have access to your assessment scores and account data.

3. Medical Disclaimer
ACC Care is an academic capstone project designed for educational and self-awareness purposes. It is not a diagnostic tool and does not provide professional medical advice, diagnosis, or treatment. Always seek the advice of a qualified health provider with any questions you may have regarding a medical condition.

4. Data Retention and Deletion
You have the right to request the deletion of your personal data at any time. If you wish to delete your account, assessment scores, and associated data, you may do so through your account settings. If you encounter any issues, please contact us at cabardolouie@gmail.com . We will process your deletion request promptly.

5. Consent
By continuing to use this app and completing the registration process, you agree to the collection and use of your information in accordance with this policy. If you have any questions or concerns about how your data is handled, please contact our support team at cabardolouie@gmail.com .
        """.trimIndent()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}