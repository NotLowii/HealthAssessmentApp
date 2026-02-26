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
Our Privacy Policy explains how we handle and protect your information. We collect your username, email, and optional phone number solely for account management purposes. We also store your assessment responses to help you track your mental health over time. Your data is stored securely on our servers and is never shared with third parties without your consent.

The information gathered via the PHQ‑9 and GAD‑7 assessments is used to compute scores that help you understand your mental well‑being. These scores may be stored with your account so you can view trends over time. Only you and authorized administrators have access to this data.

By continuing to use this app and completing the registration process, you agree to the collection and use of your information in accordance with this policy. If you have any questions or concerns about how your data is handled, please contact our support team.
        """.trimIndent()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}