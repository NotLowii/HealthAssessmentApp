package com.example.healthassessment.ui

import android.animation.ObjectAnimator
import android.animation.ValueAnimator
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
    private val KEY_SAVED_URL = "saved_rasa_url"

    private var isAiReplying = false
    private var skeletonAnimator: ValueAnimator? = null

    private var RASA_URL = "https://rasaprochatbot-production-44a4.up.railway.app/webhooks/rest/webhook"
    private var RASA_HEALTH_URL = "https://rasaprochatbot-production-44a4.up.railway.app/"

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
        supportActionBar?.setDisplayShowTitleEnabled(false)
        binding.toolbarChat.setNavigationOnClickListener { onBackPressedDispatcher.onBackPressed() }

        adapter = ChatAdapter(messages, binding.recyclerViewChat, this)
        binding.recyclerViewChat.layoutManager = LinearLayoutManager(this)
        binding.recyclerViewChat.adapter = adapter

        showDisclaimerDialog()
        verifyAccountStatus()

        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        var savedUrl = prefs.getString(KEY_SAVED_URL, RASA_HEALTH_URL)!!

        if (savedUrl.contains("/webhooks/rest/webhook")) {
            savedUrl = savedUrl.substringBefore("/webhooks/rest/webhook")
        }

        RASA_HEALTH_URL = if (savedUrl.endsWith("/")) savedUrl else "$savedUrl/"
        RASA_URL = "${RASA_HEALTH_URL}webhooks/rest/webhook"

        binding.btnSend.setOnClickListener {
            val text = binding.etChatMessage.text?.toString()?.trim()
            if (!TextUtils.isEmpty(text)) {
                sendMessage(text!!)
                binding.etChatMessage.text?.clear()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        syncChatHistoryFromServer()
        checkBotStatus(showLoading = false)
    }

    private fun showLoadingSkeleton() {
        val skeleton = binding.root.findViewById<View>(R.id.chatSkeleton)
        binding.root.findViewById<View>(R.id.progressBar)?.visibility = View.GONE

        skeleton?.visibility = View.VISIBLE
        binding.recyclerViewChat.visibility = View.GONE

        skeletonAnimator?.cancel()
        skeletonAnimator = ObjectAnimator.ofFloat(skeleton, "alpha", 0.4f, 1.0f).apply {
            duration = 700
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.REVERSE
            start()
        }
    }

    private fun hideLoadingSkeleton() {
        skeletonAnimator?.cancel()
        binding.root.findViewById<View>(R.id.chatSkeleton)?.visibility = View.GONE
        binding.recyclerViewChat.visibility = View.VISIBLE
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
            if (token.isNullOrEmpty()) {
                withContext(Dispatchers.Main) {
                    adapter.removeLoading()
                    unlockChatUI()
                    showBotMessage("Please log in first.")
                }
                return@launch
            }

            val msgLower = userMessage.lowercase()
            val assessmentKeywords = listOf("assessment", "result", "score", "result advice")
            val isAskingAboutAssessment = assessmentKeywords.any { msgLower.contains(it) }

            try {
                if (isAskingAboutAssessment) {
                    val response = RetrofitClient.api.askChatbot(
                        "Bearer $token",
                        com.example.healthassessment.data.network.dto.ChatbotAskRequest(userMessage)
                    )

                    withContext(Dispatchers.Main) {
                        adapter.removeLoading()
                        unlockChatUI()

                        if (!response.isSuccessful) {
                            showBotMessage("ACC Care is having trouble loading your assessment right now.")
                            return@withContext
                        }

                        val botReply = response.body()?.data?.response.orEmpty()
                        if (botReply.isBlank()) {
                            showBotMessage("I couldn't generate a response right now. Please try again.")
                            return@withContext
                        }

                        addMessageToUi(ChatUiMessage.Text(botReply, false))
                        scrollToBottom()
                    }

                } else {
                    val studentId = sessionManager.getUserId().toString()
                    val json = JSONObject().apply { put("sender", studentId); put("message", userMessage) }
                    val body = json.toString().toRequestBody("application/json".toMediaType())
                    val request = Request.Builder().url(RASA_URL).post(body).build()

                    val response = client.newCall(request).execute()
                    val responseString = response.body?.string().orEmpty()

                    withContext(Dispatchers.Main) {
                        adapter.removeLoading()
                        unlockChatUI()

                        if (!response.isSuccessful) {
                            val code = response.code
                            showBotMessage("Rasa Error $code! Railway rejected the message.\nURL Used: $RASA_URL")
                            return@withContext
                        }

                        val responses = JSONArray(responseString)
                        var combinedRasaResponse = ""

                        // ✨ FIXED: Combine everything into one single message box first
                        for (i in 0 until responses.length()) {
                            val text = responses.getJSONObject(i).optString("text")
                            if (text.isNotEmpty()) {
                                combinedRasaResponse += if (combinedRasaResponse.isEmpty()) text else "\n\n$text"
                            }
                        }

                        // ✨ FIXED: Add the unified bubble to the UI
                        if (combinedRasaResponse.isNotEmpty()) {
                            addMessageToUi(ChatUiMessage.Text(combinedRasaResponse, false))
                            scrollToBottom()

                            CoroutineScope(Dispatchers.IO).launch {
                                try {
                                    RetrofitClient.api.storeChatbotMessage(
                                        "Bearer $token",
                                        com.example.healthassessment.data.network.dto.ChatbotMessageRequest(userMessage, combinedRasaResponse)
                                    )
                                } catch (e: Exception) { }
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    adapter.removeLoading()
                    unlockChatUI()
                    showBotMessage("Connection lost: ${e.message}")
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
        if (showLoading) showLoadingSkeleton()

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val token = sessionManager.getToken()
                val requestBuilder = Request.Builder().url("https://mhloucare.site/api/chatbot-config").get()
                if (!token.isNullOrEmpty()) {
                    requestBuilder.addHeader("Authorization", "Bearer $token")
                }
                val configResponse = client.newCall(requestBuilder.build()).execute()
                if (configResponse.isSuccessful) {
                    val json = JSONObject(configResponse.body?.string().orEmpty())
                    var dynamicUrl = json.getString("rasa_url")

                    if (dynamicUrl.contains("/webhooks/rest/webhook")) {
                        dynamicUrl = dynamicUrl.substringBefore("/webhooks/rest/webhook")
                    }

                    RASA_HEALTH_URL = if (dynamicUrl.endsWith("/")) dynamicUrl else "$dynamicUrl/"
                    RASA_URL = "${RASA_HEALTH_URL}webhooks/rest/webhook"

                    val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    prefs.edit().putString(KEY_SAVED_URL, RASA_HEALTH_URL).apply()
                }
            } catch (e: Exception) { }

            val isOnline = try {
                val response = client.newCall(Request.Builder().url(RASA_HEALTH_URL).get().build()).execute()
                response.isSuccessful && response.body?.string()?.contains("Rasa", ignoreCase = true) == true
            } catch (e: Exception) { false }

            withContext(Dispatchers.Main) {
                if (showLoading) hideLoadingSkeleton()
                if (isOnline) unlockChatUI() else setChatOffline()
            }
        }
    }

    private fun setChatOffline() {
        binding.btnSend.isEnabled = false
        binding.etChatMessage.isEnabled = false
        binding.etChatMessage.hint = "ACC Care is Offline"
    }

    private suspend fun showBotMessage(message: String) {
        withContext(Dispatchers.Main) { addMessageToUi(ChatUiMessage.Text(message, false)) }
    }

    private fun addMessageToUi(message: ChatUiMessage) {
        adapter.addMessage(message)
    }

    private fun syncChatHistoryFromServer() {
        val token = sessionManager.getToken()
        if (token.isNullOrEmpty()) {
            setupInitialWelcomeScreen()
            return
        }

        showLoadingSkeleton()

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val response = RetrofitClient.api.getChatbotMessages("Bearer $token")
                withContext(Dispatchers.Main) {
                    messages.clear()
                    setupInitialWelcomeScreen()

                    if (response.isSuccessful && response.body() != null) {
                        val serverMessages = response.body()!!.data.reversed()
                        serverMessages.forEach { msg ->
                            messages.add(ChatUiMessage.Text(msg.message, true)) // User message
                            // ✨ FIXED: Display the AI response as one solid bubble without splitting
                            messages.add(ChatUiMessage.Text(msg.response, false))
                        }
                    }

                    if (::adapter.isInitialized) {
                        adapter.notifyDataSetChanged()
                        scrollToBottom()
                    }
                    hideLoadingSkeleton()
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    if (messages.isEmpty()) setupInitialWelcomeScreen()
                    if (::adapter.isInitialized) adapter.notifyDataSetChanged()
                    hideLoadingSkeleton()
                }
            }
        }
    }

    private fun setupInitialWelcomeScreen() {
        if (messages.isEmpty()) {
            messages.add(ChatUiMessage.Text("Hi! I'm ACC Care. I am currently Online. How can I help you today?", false))
            val readyQuestions = listOf(
                ChatOption("App Info", "What is this app about and what are its benefits?"),
                ChatOption("Assessments", "What are the PHQ-9 and GAD-7 assessments?"),
                ChatOption("My Result", "What is my assessment result and advice?"),
                ChatOption("Calm Down Steps", "Can you give me steps to calm down from stress?"),
                ChatOption("Guidance Office", "How can I contact the ACC Guidance Office?")
            )
            messages.add(ChatUiMessage.Options(readyQuestions))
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
                    val intent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
                    startActivityForResult(intent, OVERLAY_PERMISSION_REQ_CODE)
                    Toast.makeText(this, "Please allow overlay permission to use the chathead.", Toast.LENGTH_LONG).show()
                } else {
                    startService(Intent(this, ChatHeadService::class.java))
                    moveTaskToBack(true)
                }
                true
            }
            R.id.action_clear_chat -> {
                val token = sessionManager.getToken()
                if (!token.isNullOrEmpty()) {
                    CoroutineScope(Dispatchers.IO).launch {
                        try { RetrofitClient.api.clearChatbotHistory("Bearer $token") } catch (e: Exception) { }
                    }
                }
                messages.clear()
                adapter.notifyDataSetChanged()
                syncChatHistoryFromServer()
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
            if (forceShow) btnUnderstand.text = "Close"

            btnUnderstand.setOnClickListener {
                if (!hasSeenDisclaimer) prefs.edit().putBoolean("has_seen_disclaimer", true).apply()
                dialog.dismiss()
            }
            dialog.show()
        }
    }
}