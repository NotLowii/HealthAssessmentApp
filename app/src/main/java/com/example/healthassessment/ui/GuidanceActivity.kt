package com.example.healthassessment.ui

import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import com.bumptech.glide.Glide
import com.bumptech.glide.load.engine.DiskCacheStrategy
import com.bumptech.glide.load.resource.drawable.DrawableTransitionOptions
import com.example.healthassessment.R
import com.example.healthassessment.data.network.RetrofitClient
import com.example.healthassessment.data.network.dto.SupportContact
import com.example.healthassessment.data.session.SessionManager
import com.example.healthassessment.databinding.ActivityGuidanceBinding
import com.example.healthassessment.ui.adapters.SupportContactAdapter
import com.google.android.material.bottomsheet.BottomSheetDialog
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

        binding.toolbarGuidance.setNavigationOnClickListener {
            onBackPressedDispatcher.onBackPressed()
        }

        binding.cardFacebook.setOnClickListener {
            openFacebookLink("https://www.facebook.com/profile.php?id=100090139669823&mibextid=ZbWKwL")
        }

        binding.rvSupportContacts.layoutManager = LinearLayoutManager(this)

        fetchDynamicContacts()
    }

    private fun fetchDynamicContacts() {
        val token = sessionManager.getToken()
        val authHeader = if (token.isNullOrEmpty()) "" else "Bearer $token"

        binding.pbLoading.visibility = View.VISIBLE

        CoroutineScope(Dispatchers.Main).launch {
            try {
                val response = withContext(Dispatchers.IO) {
                    RetrofitClient.api.getSupportContacts(authHeader)
                }

                if (response.isSuccessful && response.body() != null) {
                    val allContacts = response.body()!!
                    val activeContacts = allContacts.filter { contact ->
                        val activeState = contact.is_active.toString()
                        activeState == "1" || activeState == "1.0" || activeState == "true"
                    }

                    binding.rvSupportContacts.adapter = SupportContactAdapter(
                        contacts = activeContacts,
                        onFacebookClick = { clickedUrl -> openFacebookLink(clickedUrl) },
                        onCardClick = { contact -> showContactModal(contact) }
                    )

                } else {
                    Toast.makeText(this@GuidanceActivity, "Server Error: Unable to load contacts.", Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                // ✨ PROFESSIONAL OFFLINE CHECK
                if (e is java.net.UnknownHostException || e is java.net.ConnectException || e is java.net.SocketTimeoutException) {
                    Toast.makeText(this@GuidanceActivity, "No Internet Connection. Please check your network and try again.", Toast.LENGTH_LONG).show()
                } else {
                    Toast.makeText(this@GuidanceActivity, "Something went wrong. Please try again later.", Toast.LENGTH_LONG).show()
                }
            } finally {
                binding.pbLoading.visibility = View.GONE
            }
        }
    }


    private fun showContactModal(contact: SupportContact) {
        val bottomSheetDialog = BottomSheetDialog(this)
        val view = layoutInflater.inflate(R.layout.dialog_contact_details, null)

        val ivProfilePhoto = view.findViewById<ImageView>(R.id.ivDialogProfilePhoto)
        val ivSitePhoto = view.findViewById<ImageView>(R.id.ivDialogSitePhoto)
        val tvName = view.findViewById<TextView>(R.id.tvDialogName)
        val tvRole = view.findViewById<TextView>(R.id.tvDialogRole)
        val tvOrg = view.findViewById<TextView>(R.id.tvDialogOrg)

        // Interactive Elements
        val tvPhone = view.findViewById<TextView>(R.id.tvDialogPhone)
        val tvEmail = view.findViewById<TextView>(R.id.tvDialogEmail)
        val tvFacebook = view.findViewById<View>(R.id.tvDialogFacebook)
        val tvAddress = view.findViewById<TextView>(R.id.tvDialogAddress)

        // Set Basic Text Data with safe fallbacks
        tvName.text = contact.name ?: "ACC Support"
        tvRole.text = contact.role?.uppercase() ?: "STAFF"

        if (!contact.organization.isNullOrEmpty()) {
            tvOrg.text = contact.organization
            tvOrg.visibility = View.VISIBLE
        } else {
            tvOrg.visibility = View.GONE
        }

        // Check & Setup Phone
        if (!contact.phone.isNullOrEmpty() && contact.phone.lowercase() != "null") {
            tvPhone.text = contact.phone
            tvPhone.visibility = View.VISIBLE
            tvPhone.setOnClickListener {
                try {
                    val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${contact.phone.trim()}"))
                    startActivity(intent)
                } catch (e: Exception) {
                    Toast.makeText(this, "Unable to open dialer", Toast.LENGTH_SHORT).show()
                }
            }
        } else {
            tvPhone.visibility = View.GONE
        }

        // Check & Setup Email
        if (!contact.email.isNullOrEmpty() && contact.email.lowercase() != "null") {
            tvEmail.text = contact.email
            tvEmail.visibility = View.VISIBLE
            tvEmail.setOnClickListener {
                try {
                    val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:${contact.email.trim()}"))
                    startActivity(intent)
                } catch (e: Exception) {
                    Toast.makeText(this, "No email app found", Toast.LENGTH_SHORT).show()
                }
            }
        } else {
            tvEmail.visibility = View.GONE
        }

        // Check & Setup Facebook
        val fbUrl = contact.facebook_url?.trim()
        if (!fbUrl.isNullOrEmpty() && fbUrl.lowercase() != "null") {
            tvFacebook.visibility = View.VISIBLE
            tvFacebook.setOnClickListener {
                openFacebookLink(fbUrl) // Reuses your existing safe URL function
            }
        } else {
            tvFacebook.visibility = View.GONE
        }

        // Check & Setup Address
        if (!contact.address.isNullOrEmpty() && contact.address.lowercase() != "null") {
            tvAddress.text = contact.address
            tvAddress.visibility = View.VISIBLE
        } else {
            tvAddress.visibility = View.GONE
        }

        // 🌟 Load Profile Photo Smoothly with Crossfade
        val profileUrl = contact.profile_photo_url
        if (!profileUrl.isNullOrEmpty() && profileUrl.lowercase() != "null") {
            Glide.with(this)
                .load(profileUrl)
                .transition(DrawableTransitionOptions.withCrossFade(300))
                .diskCacheStrategy(DiskCacheStrategy.ALL)
                .placeholder(R.drawable.ic_person)
                .error(R.drawable.ic_person)
                .into(ivProfilePhoto)
        } else {
            // Fallback if missing
            Glide.with(this).clear(ivProfilePhoto)
            ivProfilePhoto.setImageResource(R.drawable.ic_person)
        }

        // 🌟 THE FIX: Load Site Photo (Header Banner) Safely
        val siteUrl = contact.site_photo_url

        // ALWAYS keep it visible so the ConstraintLayout doesn't collapse on itself
        ivSitePhoto.visibility = View.VISIBLE

        if (!siteUrl.isNullOrEmpty() && siteUrl.lowercase() != "null") {
            Glide.with(this)
                .load(siteUrl)
                .transition(DrawableTransitionOptions.withCrossFade(400))
                .diskCacheStrategy(DiskCacheStrategy.ALL)
                .centerCrop()
                .into(ivSitePhoto)
        } else {
            // If there's no photo, clear the ImageView so it just shows the clean #F8FAFC background color
            Glide.with(this).clear(ivSitePhoto)
            ivSitePhoto.setImageDrawable(null)
        }

        bottomSheetDialog.setContentView(view)

        // Ensures the bottom sheet parent is transparent so your layout's top rounded corners show perfectly
        (view.parent as? View)?.setBackgroundColor(Color.TRANSPARENT)

        bottomSheetDialog.show()
    }

    private fun openFacebookLink(rawUrl: String) {
        try {
            var cleanUrl = rawUrl.replace(Regex("[^\\x20-\\x7E]"), "")
                .replace("\\/", "/")
                .trim()

            if (!cleanUrl.startsWith("http://") &&
                !cleanUrl.startsWith("https://") &&
                !cleanUrl.startsWith("fb://")) {
                cleanUrl = "https://$cleanUrl"
            }

            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(cleanUrl))
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(intent)

        } catch (e: Exception) {
            Toast.makeText(this, "Failed to open link: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }
}