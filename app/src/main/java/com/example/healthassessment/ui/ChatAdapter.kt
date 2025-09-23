package com.example.healthassessment.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.example.healthassessment.R

class ChatAdapter(private val items: MutableList<ChatActivity.ChatMessage>, private val recyclerView: RecyclerView) :
    RecyclerView.Adapter<ChatAdapter.MessageViewHolder>() {

    override fun getItemViewType(position: Int): Int {
        return if (items[position].isUser) 1 else 0  // 1 for user, 0 for bot
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): MessageViewHolder {
        val layout = if (viewType == 1) R.layout.item_message_user else R.layout.item_message_bot
        val view = LayoutInflater.from(parent.context).inflate(layout, parent, false)
        return MessageViewHolder(view)
    }

    override fun onBindViewHolder(holder: MessageViewHolder, position: Int) {
        holder.bind(items[position])
    }

    override fun getItemCount(): Int = items.size

    fun addMessage(message: ChatActivity.ChatMessage) {
        items.add(message)
        notifyItemInserted(items.size - 1)
        recyclerView.post {
            recyclerView.smoothScrollToPosition(items.size - 1)
        }
    }

    class MessageViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val tv: TextView = itemView.findViewById(R.id.tvMessage)

        fun bind(msg: ChatActivity.ChatMessage) {
            tv.text = msg.message
        }
    }
}
