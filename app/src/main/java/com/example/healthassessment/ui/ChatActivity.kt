package com.example.healthassessment.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.TextUtils
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.widget.Toast
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.healthassessment.R
import com.example.healthassessment.data.network.RetrofitClient
import com.example.healthassessment.databinding.ActivityChatBinding
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class ChatActivity : BaseActivity(), ChatAdapter.OptionClickListener {

    private lateinit var binding: ActivityChatBinding
    private val messages = mutableListOf<ChatUiMessage>()
    private lateinit var adapter: ChatAdapter
    private val PREFS_NAME = "acc_chat_prefs"
    private val KEY_HISTORY = "chat_history"
    private val KEY_SAVED_URL = "saved_rasa_url"
    private val gson = Gson()

    private var isAiReplying = false

    private var RASA_URL = "https://rasaprochatbot-production.up.railway.app/webhooks/rest/webhook"
    private var RASA_HEALTH_URL = "https://rasaprochatbot-production.up.railway.app/"

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    companion object {
        private const val OVERLAY_PERMISSION_REQ_CODE = 1000
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityChatBinding.inflate(layoutInflater)
        setContentView(binding.root)

        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { v, insets ->
            val immInsets = insets.getInsets(WindowInsetsCompat.Type.ime())
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(0, 0, 0, immInsets.bottom + systemBars.bottom)
            insets
        }

        setSupportActionBar(binding.toolbarChat)
        // Hides the default action bar title to prevent double titles
        supportActionBar?.setDisplayShowTitleEnabled(false)
        binding.toolbarChat.setNavigationOnClickListener { onBackPressedDispatcher.onBackPressed() }

        adapter = ChatAdapter(messages, binding.recyclerViewChat, this)
        binding.recyclerViewChat.layoutManager = LinearLayoutManager(this)
        binding.recyclerViewChat.adapter = adapter

        // Trigger the disclaimer dialog on activity start
        showDisclaimerDialog()

        verifyAccountStatus()
        loadChatHistory()

        if (messages.isEmpty()) {
            checkBotStatus(showLoading = true)
        } else {
            val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val savedUrl = prefs.getString(KEY_SAVED_URL, RASA_HEALTH_URL)!!
            RASA_HEALTH_URL = savedUrl
            RASA_URL = "${savedUrl}webhooks/rest/webhook"

            unlockChatUI()
            scrollToBottom()
            checkBotStatus(showLoading = false)
        }

        binding.btnSend.setOnClickListener {
            val text = binding.etChatMessage.text?.toString()?.trim()
            if (!TextUtils.isEmpty(text)) {
                sendMessage(text!!)
                binding.etChatMessage.text?.clear()
            }
        }
    }

    private fun verifyAccountStatus() {
        val token = sessionManager.getToken()
        if (token.isNullOrEmpty()) return

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val profileResponse = RetrofitClient.api.getUserProfile("Bearer $token")
                if (profileResponse.isSuccessful && profileResponse.body() != null) {
                    val isActive = profileResponse.body()!!.is_active?.toString() ?: "1"
                    if (isActive == "0") {
                        withContext(Dispatchers.Main) { handleAuthError(401) }
                    }
                } else if (profileResponse.code() == 401 || profileResponse.code() == 403) {
                    withContext(Dispatchers.Main) { handleAuthError(profileResponse.code()) }
                }
            } catch (e: Exception) { }
        }
    }

    private fun sendMessage(userMessage: String) {
        if (isAiReplying) return

        val lastMsg = messages.lastOrNull()
        val isDuplicate = lastMsg is ChatUiMessage.Text && lastMsg.text == userMessage

        if (!isDuplicate && !userMessage.startsWith("/")) {
            addMessageToUi(ChatUiMessage.Text(userMessage, true))
        }

        adapter.addMessage(ChatUiMessage.Loading)
        scrollToBottom()
        lockChatUI()

        CoroutineScope(Dispatchers.IO).launch {
            val token = sessionManager.getToken()
            if (!token.isNullOrEmpty()) {
                try {
                    val profileResponse = RetrofitClient.api.getUserProfile("Bearer $token")
                    if (profileResponse.isSuccessful && profileResponse.body() != null) {
                        val isActive = profileResponse.body()!!.is_active?.toString() ?: "1"
                        if (isActive == "0") {
                            withContext(Dispatchers.Main) {
                                handleAuthError(401)
                                unlockChatUI()
                            }
                            return@launch
                        }
                    } else if (profileResponse.code() == 401 || profileResponse.code() == 403) {
                        withContext(Dispatchers.Main) {
                            handleAuthError(profileResponse.code())
                            unlockChatUI()
                        }
                        return@launch
                    }
                } catch (e: Exception) { }
            }

            try {
                val studentId = sessionManager.getUserId()?.toString() ?: "default_user"

                val json = JSONObject().apply {
                    put("sender", studentId)
                    put("message", userMessage)
                }

                val body = json.toString().toRequestBody("application/json".toMediaType())
                val request = Request.Builder().url(RASA_URL).post(body).build()

                val response = client.newCall(request).execute()
                val responseString = response.body?.string().orEmpty()

                withContext(Dispatchers.Main) {
                    adapter.removeLoading()
                    unlockChatUI()

                    if (!response.isSuccessful) {
                        showBotMessage("ACC Care just went offline. Please try again later.")
                        return@withContext
                    }

                    val responses = JSONArray(responseString)
                    val firstNewMessageIndex = messages.size
                    var hasNewMessages = false

                    for (i in 0 until responses.length()) {
                        val text = responses.getJSONObject(i).optString("text")
                        if (text.isNotEmpty()) {
                            messages.add(ChatUiMessage.Text(text, false))
                            adapter.notifyItemInserted(messages.size - 1)
                            hasNewMessages = true
                        }
                    }

                    if (hasNewMessages) {
                        saveChatHistory()
                        val layoutManager = binding.recyclerViewChat.layoutManager as LinearLayoutManager
                        layoutManager.scrollToPositionWithOffset(firstNewMessageIndex, 0)
                    }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    adapter.removeLoading()
                    unlockChatUI()
                    showBotMessage("Connection lost.")
                }
            }
        }
    }

    private fun lockChatUI() {
        isAiReplying = true
        binding.btnSend.isEnabled = false
        binding.etChatMessage.isEnabled = false
        binding.etChatMessage.hint = "ACC Care is typing..."
    }

    private fun unlockChatUI() {
        isAiReplying = false
        binding.btnSend.isEnabled = true
        binding.etChatMessage.isEnabled = true
        binding.etChatMessage.hint = "Type a message..."
    }

    private fun checkBotStatus(showLoading: Boolean = true) {
        if (showLoading) {
            binding.progressBar.visibility = View.VISIBLE
        }

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val token = sessionManager.getToken()
                val requestBuilder = Request.Builder()
                    .url("https://mhloucare.site/api/chatbot-config")
                    .get()

                if (!token.isNullOrEmpty()) {
                    requestBuilder.addHeader("Authorization", "Bearer $token")
                }

                val configRequest = requestBuilder.build()
                val configResponse = client.newCall(configRequest).execute()

                if (configResponse.isSuccessful) {
                    val json = JSONObject(configResponse.body?.string().orEmpty())
                    val dynamicUrl = json.getString("rasa_url")

                    RASA_HEALTH_URL = if (dynamicUrl.endsWith("/")) dynamicUrl else "$dynamicUrl/"
                    RASA_URL = "${RASA_HEALTH_URL}webhooks/rest/webhook"

                    val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    prefs.edit().putString(KEY_SAVED_URL, RASA_HEALTH_URL).apply()
                }
            } catch (e: Exception) {
                val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                val savedUrl = prefs.getString(KEY_SAVED_URL, RASA_HEALTH_URL)!!
                RASA_HEALTH_URL = savedUrl
                RASA_URL = "${savedUrl}webhooks/rest/webhook"
            }

            val isOnline = try {
                val request = Request.Builder().url(RASA_HEALTH_URL).get().build()
                val response = client.newCall(request).execute()
                response.isSuccessful
            } catch (e: Exception) { false }

            withContext(Dispatchers.Main) {
                binding.progressBar.visibility = View.GONE
                if (isOnline) setChatOnline() else setChatOffline()
            }
        }
    }

    private fun setChatOnline() {
        unlockChatUI()

        if (messages.isEmpty()) {
            addMessageToUi(ChatUiMessage.Text("Hi! I'm ACC Care. I am currently Online. How can I help you today?", false))

            val readyQuestions = listOf(
                ChatOption("App Info", "What is this app about and what are its benefits?"),
                ChatOption("Assessments", "What are the PHQ-9 and GAD-7 assessments?"),
                ChatOption("Calm Down Steps", "Can you give me steps to calm down from stress?"),
                ChatOption("Guidance Office", "How can I contact the ACC Guidance Office?")
            )

            addMessageToUi(ChatUiMessage.Options(readyQuestions))
        }
    }

    private fun setChatOffline() {
        if (messages.isEmpty()) {
            addMessageToUi(ChatUiMessage.Text("ACC Care is currently offline. Please try again later.", false))
        }
        binding.btnSend.isEnabled = false
        binding.etChatMessage.isEnabled = false
        binding.etChatMessage.hint = "System Unavailable"
    }

    private suspend fun showBotMessage(message: String) {
        withContext(Dispatchers.Main) {
            addMessageToUi(ChatUiMessage.Text(message, false))
        }
    }

    private fun addMessageToUi(message: ChatUiMessage) {
        adapter.addMessage(message)
        saveChatHistory()
    }

    data class ChatHistoryItem(val type: String, val text: String, val isUser: Boolean, val options: List<ChatOption>? = null)

    private fun saveChatHistory() {
        val historyItems = messages.map { msg ->
            when (msg) {
                is ChatUiMessage.Text -> ChatHistoryItem("TEXT", msg.text, msg.isUser)
                is ChatUiMessage.Options -> ChatHistoryItem("OPTIONS", "", false, msg.options)
                is ChatUiMessage.Loading -> ChatHistoryItem("LOADING", "", false)
            }
        }.filter { it.type != "LOADING" }

        val json = gson.toJson(historyItems)
        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_HISTORY, json).apply()

        // ✨ THE FIX: Tell the floating bubble to sync its messages!
        sendBroadcast(Intent("SYNC_CHAT"))
    }

    private fun loadChatHistory() {
        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val json = prefs.getString(KEY_HISTORY, null)
        if (json != null) {
            val type = object : TypeToken<List<ChatHistoryItem>>() {}.type
            val historyItems: List<ChatHistoryItem> = gson.fromJson(json, type)
            messages.clear()
            historyItems.forEach { item ->
                if (item.type == "TEXT") messages.add(ChatUiMessage.Text(item.text, item.isUser))
                else if (item.type == "OPTIONS" && item.options != null) messages.add(ChatUiMessage.Options(item.options))
            }
            adapter.notifyDataSetChanged()
            scrollToBottom()
        }
    }

    override fun onOptionClicked(option: ChatOption) {
        if (isAiReplying) return
        sendMessage(option.payload)
    }

    override fun onCreateOptionsMenu(menu: Menu?): Boolean {
        menuInflater.inflate(R.menu.chat_menu, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        return when (item.itemId) {
            R.id.action_open_chathead -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this)) {
                    // Ask user for permission to draw over other apps
                    val intent = Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:$packageName")
                    )
                    startActivityForResult(intent, OVERLAY_PERMISSION_REQ_CODE)
                    Toast.makeText(this, "Please allow overlay permission to use the chathead.", Toast.LENGTH_LONG).show()
                } else {
                    // Permission granted, start the service and minimize app
                    startService(Intent(this, ChatHeadService::class.java))
                    moveTaskToBack(true)
                }
                true
            }
            R.id.action_clear_chat -> {
                val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                prefs.edit().remove(KEY_HISTORY).apply()
                messages.clear()
                adapter.notifyDataSetChanged()
                checkBotStatus(showLoading = true)

                // ✨ THE FIX: Clear the bubble's chat too!
                sendBroadcast(Intent("SYNC_CHAT"))
                true
            }
            R.id.action_info -> {
                showDisclaimerDialog(forceShow = true)
                true
            }
            else -> super.onOptionsItemSelected(item)
        }
    }

    private fun scrollToBottom() {
        if (messages.isNotEmpty()) {
            binding.recyclerViewChat.scrollToPosition(messages.size - 1)
        }
    }

    private fun showDisclaimerDialog(forceShow: Boolean = false) {
        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val hasSeenDisclaimer = prefs.getBoolean("has_seen_disclaimer", false)

        if (!hasSeenDisclaimer || forceShow) {
            val dialogView = layoutInflater.inflate(R.layout.dialog_disclaimer, null)

            val dialog = android.app.AlertDialog.Builder(this)
                .setView(dialogView)
                .setCancelable(forceShow)
                .create()

            dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)

            val btnUnderstand = dialogView.findViewById<com.google.android.material.button.MaterialButton>(R.id.btnUnderstand)

            if (forceShow) {
                btnUnderstand.text = "Close"
            }

            btnUnderstand.setOnClickListener {
                if (!hasSeenDisclaimer) {
                    prefs.edit().putBoolean("has_seen_disclaimer", true).apply()
                }
                dialog.dismiss()
            }

            dialog.show()
        }
    }

    override fun onResume() {
        super.onResume()
        // Keep this so the chat history syncs if you typed something in the bubble!
        loadChatHistory()
    }
}