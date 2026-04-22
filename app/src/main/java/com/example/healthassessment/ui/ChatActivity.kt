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
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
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

class ChatActivity : BaseActivity() {

    private lateinit var binding: ActivityChatBinding
    private val messages = mutableListOf<ChatUiMessage>()
    private lateinit var adapter: ChatAdapter
    private val PREFS_NAME = "acc_chat_prefs"
    private val KEY_SAVED_URL = "saved_rasa_url"

    private var isAiReplying = false
    private var isOptionsVisible = true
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

        adapter = ChatAdapter(messages, binding.recyclerViewChat)
        binding.recyclerViewChat.layoutManager = LinearLayoutManager(this)
        binding.recyclerViewChat.adapter = adapter

        binding.btnSend.isEnabled = false
        binding.etChatMessage.isEnabled = false
        binding.etChatMessage.hint = "Connecting..."

        setupFloatingOptions()
        showDisclaimerDialog()
        verifyAccountStatus()

        binding.root.findViewById<ImageView>(R.id.btnRefreshChat)?.setOnClickListener {
            if (!isAiReplying) {
                retryConnection()
            } else {
                Toast.makeText(this, "Please wait for ACC Care to finish typing.", Toast.LENGTH_SHORT).show()
            }
        }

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

    private fun retryConnection() {
        binding.btnSend.isEnabled = false
        binding.etChatMessage.isEnabled = false
        binding.etChatMessage.hint = "Connecting..."

        binding.root.findViewById<View>(R.id.tvToggleOptions)?.visibility = View.GONE
        binding.root.findViewById<View>(R.id.optionsScrollView)?.visibility = View.GONE

        val idx = messages.indexOfFirst {
            it is ChatUiMessage.Text && (it.text.contains("Establishing a secure connection") || it.text.contains("Online", ignoreCase = true) || it.text.contains("offline", ignoreCase = true) || it.text.contains("Internet", ignoreCase = true))
        }
        if (idx != -1) {
            messages[idx] = ChatUiMessage.Text("Establishing a secure connection...", false)
            if (::adapter.isInitialized) adapter.notifyItemChanged(idx)
        } else if (messages.isEmpty()) {
            setupInitialWelcomeScreen()
            if (::adapter.isInitialized) adapter.notifyItemInserted(0)
        }

        checkBotStatus(showLoading = true)
    }

    private fun setupFloatingOptions() {
        binding.root.findViewById<View>(R.id.tvToggleOptions)?.visibility = View.GONE
        binding.root.findViewById<View>(R.id.optionsScrollView)?.visibility = View.GONE

        val container = binding.root.findViewById<LinearLayout>(R.id.optionsContainer)
        val tvToggle = binding.root.findViewById<TextView>(R.id.tvToggleOptions)
        val optionsScroll = binding.root.findViewById<View>(R.id.optionsScrollView)

        container?.removeAllViews()

        val readyQuestions = listOf(
            ChatOption("App Info", "What is this app about and what are its benefits?"),
            ChatOption("Assessments", "What are the PHQ-9 and GAD-7 assessments?"),
            ChatOption("My Result", "What is my assessment result and advice?"),
            ChatOption("Calm Down Steps", "Can you give me steps to calm down from stress?"),
            ChatOption("Guidance Office", "How can I contact the ACC Guidance Office?")
        )

        readyQuestions.forEach { opt ->
            val chip = com.google.android.material.chip.Chip(this).apply {
                text = opt.label
                isCheckable = false
                isClickable = true
                chipBackgroundColor = android.content.res.ColorStateList.valueOf(android.graphics.Color.parseColor("#FFFFFF"))
                setTextColor(android.graphics.Color.parseColor("#7B1FA2"))
                chipStrokeWidth = 2f
                chipStrokeColor = android.content.res.ColorStateList.valueOf(android.graphics.Color.parseColor("#7B1FA2"))

                setOnClickListener {
                    if (!isAiReplying) sendMessage(opt.payload)
                }
            }
            val params = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                setMargins(0, 0, 24, 0)
            }
            container?.addView(chip, params)
        }

        tvToggle?.setOnClickListener {
            isOptionsVisible = !isOptionsVisible
            if (isOptionsVisible) {
                optionsScroll?.visibility = View.VISIBLE
                tvToggle.text = "Hide Suggestions"
            } else {
                optionsScroll?.visibility = View.GONE
                tvToggle.text = "Show Suggestions"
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


            val msgLower = userMessage.lowercase().trim()
            val specificTriggers = listOf(
                // English
                "what is my assessment result", "what is my score", "whats my score", "what's my score",
                "show my score", "show my result", "provide my assessment score", "know my result",
                "drop my score", "what did i get", "score reveal", "gimme my score",
                "what is my assessment result?", "what is my score?", "whats my score?", "what's my score?",
                "show my score?", "show my result?", "provide my assessment score?", "know my result?",
                "drop my score?", "what did i get?", "score reveal?", "gimme my score?",

                // Tagalog
                "ano ang resulta ng assessment", "ano ang resulta ko", "ano ang score ko", "ano aking marka",
                "malaman ang aking iskor", "patingin ng score ko", "patingin ng result ko", "ilan nakuha ko",
                "ilan score ko", "ano nakuha ko sa assessment", "resulta ko nga", "score ko nga",
                "ano ang resulta ng assessment?", "ano ang resulta ko?", "ano ang score ko?", "ano aking marka?",
                "malaman ang aking iskor?", "patingin ng score ko?", "patingin ng result ko?", "ilan nakuha ko?",
                "ilan score ko?", "ano nakuha ko sa assessment?", "resulta ko nga?", "score ko nga?",

                // Bisaya
                "unsa ang resulta sa akong assessment", "unsa akong resulta", "unsa akong score",
                "ipakita ang akong iskor", "pilay score nako", "pilay nakuha nako", "pila akong score",
                "akoang resulta", "tan aw kos akong score", "unsa akong nakuha",
                "unsa ang resulta sa akong assessment?", "unsa akong resulta?", "unsa akong score?",
                "ipakita ang akong iskor?", "pilay score nako?", "pilay nakuha nako?", "pila akong score?",
                "akoang resulta?", "tan aw kos akong score?", "unsa akong nakuha?",

                // Waray
                "ano it resulta hit akon assessment", "ano it akon resulta", "ano it akon score",
                "mahibaroan it akon score", "pira it akon score", "pira it akon nakuha", "pakita daw hit akon score",
                "ano it resulta hit akon assessment?", "ano it akon resulta?", "ano it akon score?",
                "mahibaroan it akon score?", "pira it akon score?", "pira it akon nakuha?", "pakita daw hit akon score?"
            )

            // Extremely Strict Check: Will ONLY fire on direct matches or if the sentence contains the specific phrase
            val isAskingAboutAssessment = userMessage == "What is my assessment result and advice?" ||
                    specificTriggers.any { msgLower.contains(it) } ||
                    msgLower == "my result" || msgLower == "my score" ||
                    msgLower == "resulta ko" || msgLower == "akong resulta" || msgLower == "akon resulta" ||
                    msgLower == "score ko"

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
                            showBotMessage("I am currently experiencing connection issues. Please try again later.")
                            return@withContext
                        }

                        val responses = JSONArray(responseString)
                        var combinedRasaResponse = ""

                        for (i in 0 until responses.length()) {
                            val text = responses.getJSONObject(i).optString("text")
                            if (text.isNotEmpty()) {
                                combinedRasaResponse += if (combinedRasaResponse.isEmpty()) text else "\n\n$text"
                            }
                        }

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
                    if (e is java.net.UnknownHostException || e is java.net.ConnectException || e is java.net.SocketTimeoutException) {
                        showBotMessage("No Internet Connection. Please check your network and try again.")
                    } else {
                        showBotMessage("Something went wrong. Please try again.")
                    }
                }
            }
        }
    }

    private fun lockChatUI() {
        isAiReplying = true
        binding.btnSend.isEnabled = false
        binding.etChatMessage.isEnabled = false
        binding.etChatMessage.hint = "ACC Care is typing..."

        val container = binding.root.findViewById<LinearLayout>(R.id.optionsContainer)
        container?.let {
            for (i in 0 until it.childCount) {
                val chip = it.getChildAt(i)
                chip.isEnabled = false
                chip.isClickable = false
                chip.alpha = 0.5f
            }
        }
    }

    private fun unlockChatUI() {
        isAiReplying = false
        binding.btnSend.isEnabled = true
        binding.etChatMessage.isEnabled = true
        binding.etChatMessage.hint = "Type a message..."

        binding.root.findViewById<View>(R.id.tvToggleOptions)?.visibility = View.VISIBLE
        if (isOptionsVisible) {
            binding.root.findViewById<View>(R.id.optionsScrollView)?.visibility = View.VISIBLE
        }

        val container = binding.root.findViewById<LinearLayout>(R.id.optionsContainer)
        container?.let {
            for (i in 0 until it.childCount) {
                val chip = it.getChildAt(i)
                chip.isEnabled = true
                chip.isClickable = true
                chip.alpha = 1.0f
            }
        }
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

            var offlineReason = ""
            val isOnline = try {
                val response = client.newCall(Request.Builder().url(RASA_HEALTH_URL).get().build()).execute()
                if (response.isSuccessful && response.body?.string()?.contains("Rasa", ignoreCase = true) == true) {
                    true
                } else {
                    offlineReason = "ACC Care is currently offline. Please try again later."
                    false
                }
            } catch (e: Exception) {
                if (e is java.net.UnknownHostException || e is java.net.ConnectException || e is java.net.SocketTimeoutException) {
                    offlineReason = "No Internet Connection. Please check your network and try again."
                } else {
                    offlineReason = "ACC Care is currently offline. Please try again later."
                }
                false
            }

            withContext(Dispatchers.Main) {
                if (showLoading) hideLoadingSkeleton()
                if (isOnline) {
                    val idx = messages.indexOfFirst { it is ChatUiMessage.Text && (it.text.contains("Establishing a secure connection") || it.text.contains("Internet", ignoreCase = true)) }
                    if (idx != -1) {
                        messages[idx] = ChatUiMessage.Text("Hi! I'm ACC Care. I am currently Online. How can I help you today?", false)
                        if (::adapter.isInitialized) adapter.notifyItemChanged(idx)
                    }
                    unlockChatUI()
                } else {
                    setChatOffline(offlineReason)
                }
            }
        }
    }

    private fun setChatOffline(reason: String) {
        binding.btnSend.isEnabled = false
        binding.etChatMessage.isEnabled = false

        if (reason.contains("Internet", ignoreCase = true)) {
            binding.etChatMessage.hint = "No Internet Connection"
        } else {
            binding.etChatMessage.hint = "ACC Care is Offline"
        }

        binding.root.findViewById<View>(R.id.tvToggleOptions)?.visibility = View.GONE
        binding.root.findViewById<View>(R.id.optionsScrollView)?.visibility = View.GONE

        val idx = messages.indexOfFirst {
            it is ChatUiMessage.Text && (it.text.contains("Establishing a secure connection") || it.text.contains("Online", ignoreCase = true) || it.text.contains("offline", ignoreCase = true) || it.text.contains("Internet", ignoreCase = true))
        }
        if (idx != -1) {
            messages[idx] = ChatUiMessage.Text(reason, false)
            if (::adapter.isInitialized) adapter.notifyItemChanged(idx)
        } else if (messages.isEmpty()) {
            messages.add(ChatUiMessage.Text(reason, false))
            if (::adapter.isInitialized) adapter.notifyItemInserted(0)
        }
    }

    private suspend fun showBotMessage(message: String) {
        withContext(Dispatchers.Main) { addMessageToUi(ChatUiMessage.Text(message, false)) }
    }

    private fun addMessageToUi(message: ChatUiMessage) {
        adapter.addMessage(message)
    }

    private fun setupInitialWelcomeScreen() {
        if (messages.isEmpty()) {
            messages.add(ChatUiMessage.Text("Establishing a secure connection...", false))
        }
    }

    private fun syncChatHistoryFromServer() {
        val token = sessionManager.getToken()
        if (token.isNullOrEmpty()) {
            setupInitialWelcomeScreen()
            return
        }

        showLoadingSkeleton()
        setupInitialWelcomeScreen()

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val response = RetrofitClient.api.getChatbotMessages("Bearer $token")
                withContext(Dispatchers.Main) {
                    if (response.isSuccessful && response.body() != null && response.body()!!.data.isNotEmpty()) {
                        messages.clear()
                        val serverMessages = response.body()!!.data.reversed()
                        serverMessages.forEach { msg ->
                            messages.add(ChatUiMessage.Text(msg.message, true))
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
                    if (::adapter.isInitialized) adapter.notifyDataSetChanged()
                    hideLoadingSkeleton()
                }
            }
        }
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
                retryConnection()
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