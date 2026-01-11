package com.example.healthassessment.ui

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
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit

class ChatActivity : AppCompatActivity(), ChatAdapter.OptionClickListener {

    private lateinit var binding: ActivityChatBinding
    private val messages = mutableListOf<ChatUiMessage>()
    private lateinit var adapter: ChatAdapter

    private var selectedTopic: String? = null

    // ✅ Rasa REST webhook (Codespaces public URL)
    private val RASA_URL =
        "https://potential-parakeet-wpq6jwvw69p3xvg-5005.app.github.dev/webhooks/rest/webhook"

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityChatBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setSupportActionBar(binding.toolbarChat)
        binding.toolbarChat.setNavigationOnClickListener {
            onBackPressedDispatcher.onBackPressed()
        }

        adapter = ChatAdapter(messages, binding.recyclerViewChat, this)
        binding.recyclerViewChat.layoutManager = LinearLayoutManager(this)
        binding.recyclerViewChat.adapter = adapter

        // ✅ Show topic menu first
        showWelcomeAndTopics()

        binding.btnSend.setOnClickListener {
            val text = binding.etChatMessage.text?.toString()?.trim()
            if (!TextUtils.isEmpty(text)) {
                sendMessage(text!!)
                binding.etChatMessage.text?.clear()
            }
        }
    }

    private fun showWelcomeAndTopics() {
        adapter.addMessage(ChatUiMessage.Text("Hi! I am an AI assistant created for an academic purpose and cannot provide medical advice or diagnosis.", false))
        adapter.addMessage(ChatUiMessage.Text("Please choose a topic below:", false))
        adapter.addMessage(
            ChatUiMessage.Options(
                listOf(
                    ChatOption("Anxiety", "/select_topic{\"topic\":\"anxiety\"}"),
                    ChatOption("Depression", "/select_topic{\"topic\":\"depression\"}"),
                    ChatOption("Stress", "/select_topic{\"topic\":\"stress\"}"),
                    ChatOption("Panic Attack", "/select_topic{\"topic\":\"panic_attack\"}"),
                    ChatOption("Burnout", "/select_topic{\"topic\":\"burnout\"}"),
                    ChatOption("Assessment (PHQ-9 / GAD-7)", "/select_topic{\"topic\":\"assessment\"}"),
                    ChatOption("Guidance Contact", "/select_topic{\"topic\":\"guidance\"}")
                )
            )
        )
    }

    override fun onOptionClicked(option: ChatOption) {
        // show as user click
        adapter.addMessage(ChatUiMessage.Text(option.label, true))

        // store local topic (optional)
        selectedTopic = when {
            option.payload.contains("\"topic\":\"anxiety\"") -> "anxiety"
            option.payload.contains("\"topic\":\"depression\"") -> "depression"
            option.payload.contains("\"topic\":\"stress\"") -> "stress"
            option.payload.contains("\"topic\":\"panic_attack\"") -> "panic_attack"
            option.payload.contains("\"topic\":\"burnout\"") -> "burnout"
            option.payload.contains("\"topic\":\"assessment\"") -> "assessment"
            option.payload.contains("\"topic\":\"guidance\"") -> "guidance"
            else -> null
        }

        // send payload to Rasa
        sendMessage(option.payload)
    }

    private fun sendMessage(userMessage: String) {
        binding.progressBar.visibility = View.VISIBLE

        // If user typed "change topic", show menu again locally
        if (userMessage.equals("change topic", true) || userMessage.equals("switch topic", true)) {
            adapter.addMessage(ChatUiMessage.Text("Okay, choose a new topic:", false))
            showWelcomeAndTopics()
            binding.progressBar.visibility = View.GONE
            return
        }

        // show user text ONLY if it was typed (not payload click)
        if (!userMessage.startsWith("/")) {
            adapter.addMessage(ChatUiMessage.Text(userMessage, true))
        }

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val json = JSONObject().apply {
                    put("sender", "android_user")
                    put("message", userMessage)
                }

                val body = json.toString().toRequestBody("application/json".toMediaType())

                val request = Request.Builder()
                    .url(RASA_URL)
                    .post(body)
                    .addHeader("Accept", "application/json")
                    .build()

                val response = client.newCall(request).execute()
                val responseString = response.body?.string().orEmpty()

                if (!response.isSuccessful) {
                    showBotMessage("Rasa error: HTTP ${response.code}")
                    return@launch
                }

                if (responseString.startsWith("<", true)) {
                    showBotMessage("Rasa returned a web page. Make sure port 5005 is PUBLIC.")
                    return@launch
                }

                if (responseString.isBlank()) {
                    showBotMessage("Rasa is not responding.")
                    return@launch
                }

                val responses = JSONArray(responseString)
                if (responses.length() == 0) {
                    showBotMessage("Rasa is not responding.")
                    return@launch
                }

                for (i in 0 until responses.length()) {
                    val obj = responses.getJSONObject(i)
                    val text = obj.optString("text")
                    if (text.isNotEmpty()) showBotMessage(text)
                }

            } catch (e: SocketTimeoutException) {
                showBotMessage("Rasa timeout. Please try again.")
            } catch (e: UnknownHostException) {
                showBotMessage("Cannot reach Rasa server.")
            } catch (e: Exception) {
                showBotMessage("Error: ${e.message}")
            } finally {
                withContext(Dispatchers.Main) { binding.progressBar.visibility = View.GONE }
            }
        }
    }

    private suspend fun showBotMessage(message: String) {
        withContext(Dispatchers.Main) {
            adapter.addMessage(ChatUiMessage.Text(message, false))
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
            .setTitle("Clear Chat")
            .setMessage("Clear current chat messages?")
            .setPositiveButton("Yes") { _, _ -> clearChat() }
            .setNegativeButton("No", null)
            .show()
    }

    private fun clearChat() {
        messages.clear()
        adapter.notifyDataSetChanged()
        selectedTopic = null
        Toast.makeText(this, "Chat cleared", Toast.LENGTH_SHORT).show()
        showWelcomeAndTopics()
    }
}
