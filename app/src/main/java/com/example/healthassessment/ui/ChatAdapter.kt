package com.example.healthassessment.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.example.healthassessment.R
import com.google.android.material.button.MaterialButton

class ChatAdapter(
    private val items: MutableList<ChatUiMessage>,
    private val recyclerView: RecyclerView,
    private val listener: OptionClickListener
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    interface OptionClickListener {
        fun onOptionClicked(option: ChatOption)
    }

    companion object {
        private const val VIEW_USER = 1
        private const val VIEW_BOT_TEXT = 2
        private const val VIEW_BOT_OPTIONS = 3
    }

    override fun getItemViewType(position: Int): Int {
        return when (val item = items[position]) {
            is ChatUiMessage.Text -> if (item.isUser) VIEW_USER else VIEW_BOT_TEXT
            is ChatUiMessage.Options -> VIEW_BOT_OPTIONS
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return when (viewType) {
            VIEW_USER -> TextVH(inflater.inflate(R.layout.item_message_user, parent, false))
            VIEW_BOT_TEXT -> TextVH(inflater.inflate(R.layout.item_message_bot, parent, false))
            else -> OptionsVH(inflater.inflate(R.layout.item_message_bot_options, parent, false))
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (val item = items[position]) {
            is ChatUiMessage.Text -> (holder as TextVH).bind(item.message)
            is ChatUiMessage.Options -> (holder as OptionsVH).bind(item.options, listener)
        }
    }

    override fun getItemCount(): Int = items.size

    fun addMessage(message: ChatUiMessage) {
        items.add(message)
        notifyItemInserted(items.size - 1)
        recyclerView.post { recyclerView.smoothScrollToPosition(items.size - 1) }
    }

    class TextVH(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val tv: TextView = itemView.findViewById(R.id.tvMessage)
        fun bind(text: String) { tv.text = text }
    }

    class OptionsVH(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val container: LinearLayout = itemView.findViewById(R.id.optionsContainer)

        fun bind(options: List<ChatOption>, listener: OptionClickListener) {
            container.removeAllViews()
            options.forEach { opt ->
                val btn = MaterialButton(itemView.context).apply {
                    text = opt.label
                    isAllCaps = false
                    setOnClickListener { listener.onOptionClicked(opt) }
                }
                container.addView(btn)
            }
        }
    }
}
