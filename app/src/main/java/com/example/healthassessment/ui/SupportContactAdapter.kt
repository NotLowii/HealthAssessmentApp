package com.example.healthassessment.ui.adapters

import android.content.Intent
import android.net.Uri
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.TextView
import android.widget.Toast
import androidx.recyclerview.widget.RecyclerView
import com.example.healthassessment.R
import com.example.healthassessment.data.network.dto.SupportContact

class SupportContactAdapter(
    private val contacts: List<SupportContact>,
    private val onFacebookClick: (String) -> Unit // Passes the click back to the Activity
) : RecyclerView.Adapter<SupportContactAdapter.ViewHolder>() {

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val tvName: TextView = view.findViewById(R.id.tvContactName)
        val tvRole: TextView = view.findViewById(R.id.tvContactRole)
        val tvOrg: TextView = view.findViewById(R.id.tvContactOrg)
        val btnCall: ImageButton = view.findViewById(R.id.btnCall)
        val btnEmail: ImageButton = view.findViewById(R.id.btnEmail)
        val btnFacebook: ImageButton = view.findViewById(R.id.btnFacebook)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_support_contact, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val contact = contacts[position]
        val context = holder.itemView.context

        holder.tvName.text = contact.name
        holder.tvRole.text = contact.role.uppercase()

        if (!contact.organization.isNullOrEmpty()) {
            holder.tvOrg.text = contact.organization
            holder.tvOrg.visibility = View.VISIBLE
        } else {
            holder.tvOrg.visibility = View.GONE
        }

        // Make sure the whole card itself is NOT clickable
        holder.itemView.setOnClickListener(null)

        // Phone Button - Added literal "null" check
        if (!contact.phone.isNullOrEmpty() && contact.phone.lowercase() != "null") {
            holder.btnCall.visibility = View.VISIBLE
            holder.btnCall.setOnClickListener {
                try {
                    val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${contact.phone.trim()}"))
                    context.startActivity(intent)
                } catch (e: Exception) {
                    Toast.makeText(context, "Unable to open dialer", Toast.LENGTH_SHORT).show()
                }
            }
        } else {
            holder.btnCall.visibility = View.GONE
        }

        // Email Button - Added literal "null" check
        if (!contact.email.isNullOrEmpty() && contact.email.lowercase() != "null") {
            holder.btnEmail.visibility = View.VISIBLE
            holder.btnEmail.setOnClickListener {
                try {
                    val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:${contact.email.trim()}"))
                    context.startActivity(intent)
                } catch (e: Exception) {
                    Toast.makeText(context, "No email app found", Toast.LENGTH_SHORT).show()
                }
            }
        } else {
            holder.btnEmail.visibility = View.GONE
        }

        // Facebook Button - Extracts string safely and checks for "null"
        val fbUrl = contact.facebook_url?.trim()
        if (!fbUrl.isNullOrEmpty() && fbUrl.lowercase() != "null") {
            holder.btnFacebook.visibility = View.VISIBLE
            holder.btnFacebook.setOnClickListener {
                onFacebookClick(fbUrl) // Hand it off to GuidanceActivity
            }
        } else {
            holder.btnFacebook.visibility = View.GONE
        }
    }

    override fun getItemCount() = contacts.size
}