package com.example.healthassessment.ui

import android.graphics.Color
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.example.healthassessment.databinding.ItemHistoryBinding
import com.example.healthassessment.data.model.AssessmentHistoryItem
import java.text.SimpleDateFormat
import java.util.*

class HistoryAdapter(
    private val items: List<AssessmentHistoryItem>,
    private val onClick: (AssessmentHistoryItem) -> Unit,
    private val onDeleteClick: (AssessmentHistoryItem) -> Unit // ✅ Added Delete Listener
) : RecyclerView.Adapter<HistoryAdapter.HistoryViewHolder>() {

    inner class HistoryViewHolder(val binding: ItemHistoryBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): HistoryViewHolder {
        val binding = ItemHistoryBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return HistoryViewHolder(binding)
    }

    override fun onBindViewHolder(holder: HistoryViewHolder, position: Int) {
        val item = items[position]

        // Date Parsing
        val inputFormat = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US)
        inputFormat.timeZone = TimeZone.getTimeZone("UTC")

        val outputFormat = SimpleDateFormat("MMM dd, yyyy • h:mm a", Locale.US)
        outputFormat.timeZone = TimeZone.getDefault()
        var formattedDate = item.created_at
        try {
            if (item.created_at.isNotEmpty()) {
                val date = inputFormat.parse(item.created_at)
                if (date != null) formattedDate = outputFormat.format(date)
            }
        } catch (e: Exception) { }

        holder.binding.tvDate.text = formattedDate
        holder.binding.tvSeverity.text = item.severity
        holder.binding.tvScore.text = "Score: ${item.score_total}"

        val color = when(item.severity) {
            "Severe", "Moderately Severe" -> Color.parseColor("#D32F2F")
            "Moderate" -> Color.parseColor("#FBC02D")
            else -> Color.parseColor("#388E3C")
        }
        holder.binding.tvSeverity.setTextColor(color)
        holder.binding.viewStatusIndicator.setBackgroundColor(color)

        // ✅ Button Click Listeners
        holder.binding.btnDeleteRecord.setOnClickListener { onDeleteClick(item) }
        holder.itemView.setOnClickListener { onClick(item) }
    }

    override fun getItemCount() = items.size

    fun getItemAt(position: Int): AssessmentHistoryItem {
        return items[position]
    }
}