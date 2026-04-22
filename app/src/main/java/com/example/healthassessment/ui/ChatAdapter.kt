package com.example.healthassessment.ui

import android.text.method.LinkMovementMethod
import android.text.util.Linkify
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.animation.AlphaAnimation
import android.view.animation.Animation
import android.widget.TextView
import androidx.core.text.HtmlCompat
import androidx.recyclerview.widget.RecyclerView
import com.example.healthassessment.R

// ✨ Notice we removed the OptionClickListener! It's no longer needed here.
class ChatAdapter(
    private val items: MutableList<ChatUiMessage>,
    private val recyclerView: RecyclerView
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    companion object {
        private const val VIEW_USER = 1
        private const val VIEW_BOT_TEXT = 2
        private const val VIEW_LOADING = 4
    }

    override fun getItemViewType(position: Int): Int {
        return when (val item = items[position]) {
            is ChatUiMessage.Text -> if (item.isUser) VIEW_USER else VIEW_BOT_TEXT
            is ChatUiMessage.Loading -> VIEW_LOADING
            else -> VIEW_BOT_TEXT // Fallback
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return when (viewType) {
            VIEW_USER -> TextVH(inflater.inflate(R.layout.item_message_user, parent, false))
            VIEW_LOADING -> LoadingVH(inflater.inflate(R.layout.layout_chat_bot_loading, parent, false))
            else -> TextVH(inflater.inflate(R.layout.item_message_bot, parent, false))
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (val item = items[position]) {
            is ChatUiMessage.Text -> (holder as TextVH).bind(item.text)
            is ChatUiMessage.Loading -> (holder as LoadingVH).startAnimation()
            else -> {}
        }
    }

    override fun getItemCount(): Int = items.size

    fun addMessage(message: ChatUiMessage) {
        items.add(message)
        notifyItemInserted(items.size - 1)
        recyclerView.post {
            if (items.size > 0) {
                recyclerView.smoothScrollToPosition(items.size - 1)
            }
        }
    }

    fun removeLoading() {
        val position = items.indexOfFirst { it is ChatUiMessage.Loading }
        if (position != -1) {
            items.removeAt(position)
            notifyItemRemoved(position)
        }
    }

    class TextVH(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val tv: TextView = itemView.findViewById(R.id.tvMessage)

        fun bind(text: String) {
            val htmlText = text
                .replace(Regex("\\*\\*(.*?)\\*\\*"), "<b>$1</b>")
                .replace("\n", "<br>")
            tv.text = HtmlCompat.fromHtml(htmlText, HtmlCompat.FROM_HTML_MODE_LEGACY)
            Linkify.addLinks(tv, Linkify.WEB_URLS)
            tv.movementMethod = LinkMovementMethod.getInstance()
        }
    }

    class LoadingVH(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val tvLoading: TextView = itemView.findViewById(R.id.tvLoadingDots)

        fun startAnimation() {
            val anim = AlphaAnimation(0.3f, 1.0f).apply {
                duration = 600
                repeatMode = Animation.REVERSE
                repeatCount = Animation.INFINITE
            }
            tvLoading.startAnimation(anim)
        }
    }
}