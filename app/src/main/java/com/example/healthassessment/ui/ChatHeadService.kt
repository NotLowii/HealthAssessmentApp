package com.example.healthassessment.ui

import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.view.*
import android.view.animation.AnticipateInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.TextView
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.healthassessment.R
import com.example.healthassessment.data.network.RetrofitClient
import com.example.healthassessment.data.session.SessionManager
import com.google.android.material.card.MaterialCardView
import kotlinx.coroutines.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.hypot

class ChatHeadService : Service(), ChatAdapter.OptionClickListener {

    private lateinit var windowManager: WindowManager
    private lateinit var themedContext: ContextThemeWrapper

    private lateinit var dimOverlayView: View
    private lateinit var chatHeadView: View
    private lateinit var floatingChatWindow: View
    private lateinit var closeTargetView: View

    private lateinit var dimLayoutParams: WindowManager.LayoutParams
    private lateinit var chatHeadParams: WindowManager.LayoutParams
    private lateinit var chatWindowParams: WindowManager.LayoutParams
    private lateinit var closeLayoutParams: WindowManager.LayoutParams

    private lateinit var etMessage: EditText
    private lateinit var btnSendCard: View
    private lateinit var recyclerView: RecyclerView

    private val messages = mutableListOf<ChatUiMessage>()
    private lateinit var adapter: ChatAdapter
    private val PREFS_NAME = "acc_chat_prefs"
    private val KEY_SAVED_URL = "saved_rasa_url"
    private val serviceScope = CoroutineScope(Dispatchers.IO + Job())

    private var isAiReplying = false
    private var typingJob: Job? = null
    private var skeletonAnimator: ValueAnimator? = null

    private var RASA_URL = "https://rasaprochatbot-production-44a4.up.railway.app/webhooks/rest/webhook"
    private var RASA_HEALTH_URL = "https://rasaprochatbot-production-44a4.up.railway.app/"

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    private lateinit var sessionManager: SessionManager

    private var isMagnetized = false
    private var isChatOpen = false
    private var savedBubbleX = 0
    private var savedBubbleY = 0

    private val uiHandler = Handler(Looper.getMainLooper())

    private val showCloseTargetRunnable = Runnable {
        if (!isChatOpen) {
            closeTargetView.visibility = View.VISIBLE
            closeTargetView.alpha = 0f
            closeTargetView.translationY = 150f
            closeTargetView.animate()
                .alpha(1f)
                .translationY(0f)
                .setDuration(200)
                .setInterpolator(OvershootInterpolator())
                .start()
        }
    }

    private val inactiveRunnable = Runnable {
        if (!isChatOpen) {
            chatHeadView.animate().alpha(0.5f).setDuration(300).start()
        }
    }

    private fun resetInactiveTimer() {
        uiHandler.removeCallbacks(inactiveRunnable)
        chatHeadView.animate().alpha(1f).setDuration(100).start()
        if (!isChatOpen) {
            uiHandler.postDelayed(inactiveRunnable, 3000)
        }
    }

    private val appSyncReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                "HIDE_CHATHEAD" -> {
                    chatHeadView.visibility = View.GONE
                    floatingChatWindow.visibility = View.GONE
                    dimOverlayView.visibility = View.GONE
                    isChatOpen = false
                }
                "SHOW_CHATHEAD" -> {
                    val isFromHomeAction = intent.getBooleanExtra("from_home", false)
                    if (isChatOpen && isFromHomeAction) {
                        closeChatWindow()
                    }
                    chatHeadView.visibility = View.VISIBLE
                    resetInactiveTimer()
                    syncChatHistoryFromServer()
                    checkBotStatus(showLoading = false)
                }
                "SYNC_CHAT" -> {
                    if (sessionManager.getToken().isNullOrEmpty()) {
                        stopSelf()
                    } else {
                        syncChatHistoryFromServer()
                        checkBotStatus(showLoading = false)
                    }
                }
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        themedContext = ContextThemeWrapper(this, R.style.Theme_HealthAssessment)
        sessionManager = SessionManager(this)

        if (sessionManager.getToken().isNullOrEmpty()) {
            stopSelf()
            return
        }

        dimOverlayView = View(themedContext).apply {
            setBackgroundColor(Color.parseColor("#B3000000"))
            alpha = 0f
            fitsSystemWindows = false
            systemUiVisibility = View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
        }

        chatHeadView = LayoutInflater.from(themedContext).inflate(R.layout.layout_chathead, null)

        floatingChatWindow = object : FrameLayout(themedContext) {
            override fun dispatchKeyEvent(event: KeyEvent): Boolean {
                if (event.keyCode == KeyEvent.KEYCODE_BACK && event.action == KeyEvent.ACTION_UP) {
                    if (isChatOpen) {
                        closeChatWindow()
                        return true
                    }
                }
                return super.dispatchKeyEvent(event)
            }
        }
        LayoutInflater.from(themedContext).inflate(R.layout.layout_floating_chat, floatingChatWindow as ViewGroup)

        closeTargetView = LayoutInflater.from(themedContext).inflate(R.layout.layout_close_target, null)

        setupWindowParams()
        setupChatHeadTouchListener()
        setupFloatingChatUI(themedContext)

        windowManager.addView(dimOverlayView, dimLayoutParams)
        windowManager.addView(floatingChatWindow, chatWindowParams)
        windowManager.addView(chatHeadView, chatHeadParams)
        windowManager.addView(closeTargetView, closeLayoutParams)

        dimOverlayView.visibility = View.GONE
        floatingChatWindow.visibility = View.GONE
        closeTargetView.visibility = View.GONE

        val filter = IntentFilter().apply {
            addAction("HIDE_CHATHEAD")
            addAction("SHOW_CHATHEAD")
            addAction("SYNC_CHAT")
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            applicationContext.registerReceiver(appSyncReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            applicationContext.registerReceiver(appSyncReceiver, filter)
        }

        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        var savedUrl = prefs.getString(KEY_SAVED_URL, RASA_HEALTH_URL)!!
        if (savedUrl.contains("/webhooks/rest/webhook")) {
            savedUrl = savedUrl.substringBefore("/webhooks/rest/webhook")
        }
        RASA_HEALTH_URL = if (savedUrl.endsWith("/")) savedUrl else "$savedUrl/"
        RASA_URL = "${RASA_HEALTH_URL}webhooks/rest/webhook"

        syncChatHistoryFromServer()
        checkBotStatus(showLoading = false)
        resetInactiveTimer()

        uiHandler.postDelayed({
            if (!isChatOpen) {
                openChatWindow()
            }
        }, 200)
    }

    private fun showLoadingSkeleton() {
        val skeleton = floatingChatWindow.findViewById<View>(R.id.chatSkeleton)
        floatingChatWindow.findViewById<View>(R.id.progressCard)?.visibility = View.GONE

        skeleton?.visibility = View.VISIBLE
        recyclerView.visibility = View.GONE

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
        floatingChatWindow.findViewById<View>(R.id.chatSkeleton)?.visibility = View.GONE
        recyclerView.visibility = View.VISIBLE
    }

    private fun setupWindowParams() {
        val layoutFlag = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }
        val metrics = resources.displayMetrics

        dimLayoutParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            layoutFlag,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                    WindowManager.LayoutParams.FLAG_TRANSLUCENT_STATUS,
            PixelFormat.TRANSLUCENT
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            dimLayoutParams.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }

        chatHeadParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            layoutFlag,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        )
        chatHeadParams.gravity = Gravity.TOP or Gravity.START
        chatHeadParams.x = metrics.widthPixels
        chatHeadParams.y = 300

        chatWindowParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            layoutFlag,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        )
        chatWindowParams.gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
        chatWindowParams.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE

        closeLayoutParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            layoutFlag,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
            PixelFormat.TRANSLUCENT
        )
        closeLayoutParams.gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
        closeLayoutParams.y = 200
    }

    private fun setupChatHeadTouchListener() {
        chatHeadView.setOnTouchListener(object : View.OnTouchListener {
            private var initialX = 0
            private var initialY = 0
            private var initialTouchX = 0f
            private var initialTouchY = 0f
            private val metrics = resources.displayMetrics

            override fun onTouch(v: View, event: MotionEvent): Boolean {
                val closeCenterX = metrics.widthPixels / 2f
                val closeCenterY = metrics.heightPixels - 250f

                when (event.action) {
                    MotionEvent.ACTION_DOWN -> {
                        initialTouchX = event.rawX
                        initialTouchY = event.rawY
                        if (isChatOpen) return true

                        resetInactiveTimer()
                        initialX = chatHeadParams.x
                        initialY = chatHeadParams.y

                        uiHandler.postDelayed(showCloseTargetRunnable, 500)
                        return true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        if (isChatOpen) return true
                        resetInactiveTimer()

                        val distanceToClose = hypot((event.rawX - closeCenterX).toDouble(), (event.rawY - closeCenterY).toDouble())
                        val closeCard = closeTargetView as MaterialCardView

                        if (distanceToClose < 250) {
                            if (!isMagnetized) {
                                isMagnetized = true
                                closeCard.animate().scaleX(1.4f).scaleY(1.4f).setDuration(150).start()
                            }
                            chatHeadParams.x = (closeCenterX - (chatHeadView.width / 2)).toInt()
                            chatHeadParams.y = (closeCenterY - (chatHeadView.height / 2)).toInt()
                        } else {
                            if (isMagnetized) {
                                isMagnetized = false
                                closeCard.animate().scaleX(1.0f).scaleY(1.0f).setDuration(150).start()
                            }
                            chatHeadParams.x = initialX + (event.rawX - initialTouchX).toInt()
                            chatHeadParams.y = initialY + (event.rawY - initialTouchY).toInt()
                        }
                        windowManager.updateViewLayout(chatHeadView, chatHeadParams)
                        return true
                    }
                    MotionEvent.ACTION_UP -> {
                        uiHandler.removeCallbacks(showCloseTargetRunnable)
                        val xDiff = abs(event.rawX - initialTouchX).toInt()
                        val yDiff = abs(event.rawY - initialTouchY).toInt()

                        if (isChatOpen) {
                            if (xDiff < 20 && yDiff < 20) closeChatWindow()
                            return true
                        }

                        resetInactiveTimer()
                        closeTargetView.animate().alpha(0f).translationY(150f).setDuration(200).withEndAction { closeTargetView.visibility = View.GONE }.start()

                        if (isMagnetized) { stopSelf(); return true }
                        if (xDiff < 20 && yDiff < 20) openChatWindow() else snapToEdge(metrics.widthPixels)
                        return true
                    }
                }
                return false
            }
        })
    }

    private fun snapToEdge(screenWidth: Int) {
        val isLeftHalf = (chatHeadParams.x + chatHeadView.width / 2) < (screenWidth / 2)
        val halfBubble = chatHeadView.width / 2
        val targetX = if (isLeftHalf) -halfBubble else screenWidth - halfBubble
        val animator = ValueAnimator.ofInt(chatHeadParams.x, targetX)
        animator.duration = 200
        animator.addUpdateListener { animation ->
            chatHeadParams.x = animation.animatedValue as Int
            windowManager.updateViewLayout(chatHeadView, chatHeadParams)
        }
        animator.start()
    }

    private fun setupFloatingChatUI(context: Context) {
        val toolbar = floatingChatWindow.findViewById<androidx.appcompat.widget.Toolbar>(R.id.toolbarChat)
        val btnDashboard = floatingChatWindow.findViewById<View>(R.id.btnGoToDashboard)
        val btnMoreMenu = floatingChatWindow.findViewById<View>(R.id.btnMoreMenu)
        val dropdownMenu = floatingChatWindow.findViewById<View>(R.id.dropdownMenu)
        val menuClearChat = floatingChatWindow.findViewById<View>(R.id.menuClearChat)
        val menuInfo = floatingChatWindow.findViewById<View>(R.id.menuInfo)

        btnSendCard = floatingChatWindow.findViewById(R.id.btnSendCard)
        etMessage = floatingChatWindow.findViewById(R.id.etChatMessage)
        recyclerView = floatingChatWindow.findViewById(R.id.recyclerViewChat)

        adapter = ChatAdapter(messages, recyclerView, this)
        recyclerView.layoutManager = LinearLayoutManager(context)
        recyclerView.adapter = adapter

        toolbar?.setNavigationOnClickListener { closeChatWindow() }
        dimOverlayView.setOnClickListener { closeChatWindow() }

        floatingChatWindow.setOnTouchListener { _, event ->
            if (event.action == MotionEvent.ACTION_DOWN) {
                val topMargin = (floatingChatWindow.height * 0.10).toInt()
                if (event.y < topMargin) {
                    if (dropdownMenu.visibility == View.VISIBLE) {
                        dropdownMenu.visibility = View.GONE
                    } else {
                        closeChatWindow()
                    }
                    return@setOnTouchListener true
                }
            }
            false
        }

        btnDashboard?.setOnClickListener {
            closeChatWindow()
            val intent = Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
            }
            startActivity(intent)
        }

        btnMoreMenu?.setOnClickListener {
            dropdownMenu.visibility = if (dropdownMenu.visibility == View.VISIBLE) View.GONE else View.VISIBLE
        }

        recyclerView.setOnTouchListener { _, _ ->
            if (dropdownMenu.visibility == View.VISIBLE) dropdownMenu.visibility = View.GONE
            false
        }

        etMessage.setOnFocusChangeListener { _, hasFocus ->
            if (hasFocus) dropdownMenu.visibility = View.GONE
        }

        menuClearChat?.setOnClickListener {
            dropdownMenu.visibility = View.GONE
            val token = sessionManager.getToken()
            if (!token.isNullOrEmpty()) {
                serviceScope.launch {
                    try { RetrofitClient.api.clearChatbotHistory("Bearer $token") } catch (e: Exception) { }
                }
            }
            messages.clear()
            adapter.notifyDataSetChanged()
            syncChatHistoryFromServer()
        }

        menuInfo?.setOnClickListener {
            dropdownMenu.visibility = View.GONE
            showFloatingInfoDialog(themedContext)
        }

        btnSendCard.setOnClickListener {
            if (sessionManager.getToken().isNullOrEmpty()) {
                showFloatingLoginAlert(themedContext, "Please log in to your account to securely access this feature and manage your data.")
                return@setOnClickListener
            }

            val text = etMessage.text.toString().trim()
            if (text.isNotEmpty()) {
                sendMessage(text)
                etMessage.text.clear()
            }
        }

        floatingChatWindow.viewTreeObserver.addOnGlobalLayoutListener {
            val r = android.graphics.Rect()
            floatingChatWindow.getWindowVisibleDisplayFrame(r)
            val screenHeight = floatingChatWindow.rootView.height
            val keypadHeight = screenHeight - r.bottom
            val topMargin = (screenHeight * 0.10).toInt()

            if (keypadHeight > screenHeight * 0.15) {
                floatingChatWindow.setPadding(0, topMargin, 0, keypadHeight)
                scrollToBottom()
            } else {
                floatingChatWindow.setPadding(0, topMargin, 0, 0)
            }
        }
    }

    private fun showFloatingLoginAlert(context: Context, message: String) {
        val dialogView = LayoutInflater.from(context).inflate(R.layout.dialog_login_required, null)
        val dialog = android.app.AlertDialog.Builder(context)
            .setView(dialogView)
            .setCancelable(true)
            .create()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            dialog.window?.setType(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY)
        } else {
            @Suppress("DEPRECATION")
            dialog.window?.setType(WindowManager.LayoutParams.TYPE_PHONE)
        }

        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)

        dialogView.findViewById<TextView>(R.id.tvDialogMessage).text = message

        dialogView.findViewById<View>(R.id.btnDialogLogin).setOnClickListener {
            dialog.dismiss()
            closeChatWindow()
            val intent = Intent(this, AuthActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            startActivity(intent)
        }

        dialogView.findViewById<View>(R.id.btnDialogCancel).setOnClickListener {
            dialog.dismiss()
        }

        dialog.show()
    }

    private fun showFloatingInfoDialog(context: Context) {
        val dialogView = LayoutInflater.from(context).inflate(R.layout.dialog_disclaimer, null)
        val dialog = android.app.AlertDialog.Builder(context)
            .setView(dialogView)
            .setCancelable(true)
            .create()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            dialog.window?.setType(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY)
        } else {
            @Suppress("DEPRECATION")
            dialog.window?.setType(WindowManager.LayoutParams.TYPE_PHONE)
        }

        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)

        val btnUnderstand = dialogView.findViewById<com.google.android.material.button.MaterialButton>(R.id.btnUnderstand)
        btnUnderstand?.text = "Close"
        btnUnderstand?.setOnClickListener { dialog.dismiss() }

        dialog.show()
    }

    private fun openChatWindow() {
        if (isChatOpen) return

        if (sessionManager.getToken().isNullOrEmpty()) {
            stopSelf()
            return
        }

        isChatOpen = true
        val metrics = resources.displayMetrics
        savedBubbleX = chatHeadParams.x
        savedBubbleY = chatHeadParams.y

        dimOverlayView.visibility = View.VISIBLE
        dimOverlayView.animate().alpha(1f).setDuration(300).start()

        chatWindowParams.flags = WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH

        windowManager.updateViewLayout(floatingChatWindow, chatWindowParams)

        val isLeftHalf = (savedBubbleX + chatHeadView.width / 2) < (metrics.widthPixels / 2)
        floatingChatWindow.pivotX = if (isLeftHalf) 0f else metrics.widthPixels.toFloat()
        floatingChatWindow.pivotY = 0f

        floatingChatWindow.visibility = View.VISIBLE
        chatHeadView.visibility = View.VISIBLE
        chatHeadView.bringToFront()

        floatingChatWindow.scaleX = 0f
        floatingChatWindow.scaleY = 0f
        floatingChatWindow.alpha = 0f

        val masterAnimator = ValueAnimator.ofFloat(0f, 1f)
        masterAnimator.duration = 300
        masterAnimator.interpolator = OvershootInterpolator(1.0f)
        masterAnimator.addUpdateListener { animation ->
            val fraction = animation.animatedValue as Float
            chatHeadParams.x = (savedBubbleX + ((metrics.widthPixels - chatHeadView.width - 16) - savedBubbleX) * fraction).toInt()
            chatHeadParams.y = (savedBubbleY + ((metrics.heightPixels - (metrics.heightPixels * 0.90).toInt() - (chatHeadView.height / 2) + 24) - savedBubbleY) * fraction).toInt()
            windowManager.updateViewLayout(chatHeadView, chatHeadParams)
            floatingChatWindow.scaleX = fraction
            floatingChatWindow.scaleY = fraction
            floatingChatWindow.alpha = fraction
        }
        masterAnimator.start()
        adapter.notifyDataSetChanged()
        scrollToBottom()
    }

    private fun closeChatWindow() {
        if (!isChatOpen) return

        isChatOpen = false
        resetInactiveTimer()
        dimOverlayView.animate().alpha(0f).setDuration(200).withEndAction { dimOverlayView.visibility = View.GONE }.start()
        chatWindowParams.flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        windowManager.updateViewLayout(floatingChatWindow, chatWindowParams)

        val currentBubbleX = chatHeadParams.x
        val currentBubbleY = chatHeadParams.y
        val masterAnimator = ValueAnimator.ofFloat(1f, 0f)
        masterAnimator.duration = 200
        masterAnimator.interpolator = AnticipateInterpolator()
        masterAnimator.addUpdateListener { animation ->
            val fraction = animation.animatedValue as Float
            chatHeadParams.x = (savedBubbleX + (currentBubbleX - savedBubbleX) * fraction).toInt()
            chatHeadParams.y = (savedBubbleY + (currentBubbleY - savedBubbleY) * fraction).toInt()
            windowManager.updateViewLayout(chatHeadView, chatHeadParams)
            floatingChatWindow.scaleX = fraction
            floatingChatWindow.scaleY = fraction
            floatingChatWindow.alpha = fraction
        }
        masterAnimator.addListener(object : android.animation.AnimatorListenerAdapter() {
            override fun onAnimationEnd(animation: android.animation.Animator) {
                floatingChatWindow.visibility = View.GONE
                snapToEdge(resources.displayMetrics.widthPixels)
            }
        })
        masterAnimator.start()
    }

    private fun sendMessage(userMessage: String) {
        if (isAiReplying) return

        if (messages.lastOrNull() !is ChatUiMessage.Text || (messages.last() as ChatUiMessage.Text).text != userMessage) {
            addMessageToUi(ChatUiMessage.Text(userMessage, true))
        }

        adapter.addMessage(ChatUiMessage.Loading)
        scrollToBottom()
        lockChatUI()

        serviceScope.launch {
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

    private fun checkBotStatus(showLoading: Boolean = true) {
        if (showLoading) showLoadingSkeleton()

        serviceScope.launch {
            try {
                val token = sessionManager.getToken()
                val requestBuilder = Request.Builder().url("https://mhloucare.site/api/chatbot-config").get()
                if (!token.isNullOrEmpty()) requestBuilder.addHeader("Authorization", "Bearer $token")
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
        btnSendCard.isEnabled = false; etMessage.isEnabled = false; etMessage.hint = "ACC Care is Offline"
    }

    private suspend fun showBotMessage(message: String) { withContext(Dispatchers.Main) { addMessageToUi(ChatUiMessage.Text(message, false)) } }

    private fun addMessageToUi(message: ChatUiMessage) { adapter.addMessage(message) }

    private fun lockChatUI() {
        isAiReplying = true
        btnSendCard.isEnabled = false
        etMessage.isFocusable = false
        etMessage.isFocusableInTouchMode = false
        typingJob?.cancel()
        typingJob = CoroutineScope(Dispatchers.Main).launch {
            val baseText = "ACC Care is typing"
            var dotCount = 0
            while (isActive) {
                val dots = ".".repeat(dotCount)
                etMessage.hint = "$baseText$dots"
                dotCount = (dotCount + 1) % 4
                delay(400)
            }
        }
    }

    private fun unlockChatUI() {
        isAiReplying = false
        btnSendCard.isEnabled = true
        etMessage.isFocusable = true
        etMessage.isFocusableInTouchMode = true
        typingJob?.cancel()
        etMessage.hint = "Type a message..."
    }

    private fun scrollToBottom() {
        recyclerView.post {
            if (messages.isNotEmpty()) {
                recyclerView.smoothScrollToPosition(messages.size - 1)
            }
        }
    }

    override fun onOptionClicked(option: ChatOption) {
        if (sessionManager.getToken().isNullOrEmpty()) {
            showFloatingLoginAlert(themedContext, "Please log in to your account to securely access this feature and manage your data.")
            return
        }
        if (!isAiReplying) sendMessage(option.payload)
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

    override fun onDestroy() {
        super.onDestroy()
        typingJob?.cancel()
        uiHandler.removeCallbacksAndMessages(null)
        applicationContext.unregisterReceiver(appSyncReceiver)
        serviceScope.cancel()
        if (::dimOverlayView.isInitialized) windowManager.removeView(dimOverlayView)
        if (::chatHeadView.isInitialized) windowManager.removeView(chatHeadView)
        if (::floatingChatWindow.isInitialized) windowManager.removeView(floatingChatWindow)
        if (::closeTargetView.isInitialized) windowManager.removeView(closeTargetView)
    }
}