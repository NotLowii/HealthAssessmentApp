package com.example.healthassessment.ui

import android.content.Context
import android.os.Bundle
import android.text.TextUtils
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.healthassessment.R
import com.example.healthassessment.data.DatabaseHelper
import com.example.healthassessment.databinding.ActivityChatBinding
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.SocketTimeoutException
import java.net.UnknownHostException

class ChatActivity : AppCompatActivity() {

    private lateinit var binding: ActivityChatBinding
    private val messages = mutableListOf<ChatMessage>()
    private lateinit var adapter: ChatAdapter
    private lateinit var dbHelper: DatabaseHelper
    private val client = OkHttpClient()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityChatBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val toolbar = binding.toolbarChat
        setSupportActionBar(toolbar)
        toolbar.setNavigationOnClickListener {
            onBackPressedDispatcher.onBackPressed()
        }

        dbHelper = DatabaseHelper(this)

        // Load chat history from DB
        loadMessages()

        adapter = ChatAdapter(messages, binding.recyclerViewChat)
        binding.recyclerViewChat.layoutManager = LinearLayoutManager(this)
        binding.recyclerViewChat.adapter = adapter

        // Scroll to bottom on initial load
        binding.recyclerViewChat.scrollToPosition(messages.size - 1)

        binding.btnSend.setOnClickListener {
            val text = binding.etChatMessage.text?.toString()?.trim()
            if (!TextUtils.isEmpty(text)) {
                sendMessage(text!!)
                binding.etChatMessage.text?.clear()
            }
        }
    }

    private fun loadMessages() {
        val prefs = getSharedPreferences("health_prefs", Context.MODE_PRIVATE)
        val userId = prefs.getLong("user_id", -1L)
        val savedMessages = dbHelper.getMessages(userId)
        messages.clear()
        messages.addAll(savedMessages.map { ChatMessage(it.message, it.isUser) })
    }

    private fun sendMessage(userMessage: String) {
        binding.progressBar.visibility = View.VISIBLE
        val prefs = getSharedPreferences("health_prefs", Context.MODE_PRIVATE)
        val userId = prefs.getLong("user_id", -1L)

        dbHelper.addMessage(userId, userMessage, true)
        adapter.addMessage(ChatMessage(userMessage, true)) // Auto-scroll handled in adapter

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val requestBodyJson = JSONObject().apply {
                    put("sender", "user1")
                    put("message", userMessage)
                }

                val body = requestBodyJson.toString()
                    .toRequestBody("application/json".toMediaTypeOrNull())

                val request = Request.Builder()
                    .url("http://192.168.100.21:5005/webhooks/rest/webhook")
                    .post(body)
                    .build()

                val response = client.newCall(request).execute()
                val responseString = response.body?.string() ?: ""

                if (responseString.isEmpty()) {
                    showBotMessage(userId, "Rasa is not responding.")
                } else {
                    val responses = JSONArray(responseString)
                    if (responses.length() == 0) {
                        showBotMessage(userId, "Rasa is not responding.")
                    } else {
                        for (i in 0 until responses.length()) {
                            val resObj = responses.getJSONObject(i)
                            val text = resObj.optString("text")
                            if (text.isNotEmpty()) {
                                showBotMessage(userId, text)
                            }
                        }
                    }
                }
            } catch (e: SocketTimeoutException) {
                showBotMessage(userId, "Rasa is not responding (timeout).")
            } catch (e: UnknownHostException) {
                showBotMessage(userId, "Unable to connect to Rasa server.")
            } catch (e: Exception) {
                showBotMessage(userId, "Error: ${e.message}")
            } finally {
                withContext(Dispatchers.Main) {
                    binding.progressBar.visibility = View.GONE
                }
            }
        }
    }

    private suspend fun showBotMessage(userId: Long, message: String) {
        withContext(Dispatchers.Main) {
            dbHelper.addMessage(userId, message, false)
            adapter.addMessage(ChatMessage(message, false)) // Auto-scroll handled in adapter
        }
    }

    override fun onCreateOptionsMenu(menu: Menu?): Boolean {
        menuInflater.inflate(R.menu.chat_menu, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        return when (item.itemId) {
            R.id.action_clear_chat -> {
                showClearChatConfirmation()
                true
            }
            else -> super.onOptionsItemSelected(item)
        }
    }

    private fun showClearChatConfirmation() {
        AlertDialog.Builder(this)
            .setTitle("Clear Chat History")
            .setMessage("Are you sure you want to clear the chat history?")
            .setPositiveButton("Yes") { _, _ ->
                clearChatHistory()
            }
            .setNegativeButton("No", null)
            .show()
    }

    private fun clearChatHistory() {
        val prefs = getSharedPreferences("health_prefs", Context.MODE_PRIVATE)
        val userId = prefs.getLong("user_id", -1L)

        dbHelper.clearMessages(userId)
        messages.clear()
        adapter.notifyDataSetChanged()
        Toast.makeText(this, "Chat history cleared", Toast.LENGTH_SHORT).show()
    }

    data class ChatMessage(val message: String, val isUser: Boolean)
}
