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
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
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

class ChatHeadService : Service() {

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
    private var isOptionsVisible = true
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
                        messages.clear()
                        if (::adapter.isInitialized) adapter.notifyDataSetChanged()
                        retryConnection()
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

    private fun retryConnection() {
        btnSendCard.isEnabled = false
        etMessage.isEnabled = false
        etMessage.hint = "Connecting..."

        floatingChatWindow.findViewById<View>(R.id.tvToggleOptions)?.visibility = View.GONE
        floatingChatWindow.findViewById<View>(R.id.optionsScrollView)?.visibility = View.GONE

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

    private fun setupFloatingOptions(context: Context, container: LinearLayout?) {
        floatingChatWindow.findViewById<View>(R.id.tvToggleOptions)?.visibility = View.GONE
        floatingChatWindow.findViewById<View>(R.id.optionsScrollView)?.visibility = View.GONE

        val tvToggle = floatingChatWindow.findViewById<TextView>(R.id.tvToggleOptions)
        val optionsScroll = floatingChatWindow.findViewById<View>(R.id.optionsScrollView)

        container?.removeAllViews()
        val readyQuestions = listOf(
            ChatOption("App Info", "What is this app about and what are its benefits?"),
            ChatOption("Assessments", "What are the PHQ-9 and GAD-7 assessments?"),
            ChatOption("My Result", "What is my assessment result and advice?"),
            ChatOption("Calm Down Steps", "Can you give me steps to calm down from stress?"),
            ChatOption("Guidance Office", "How can I contact the ACC Guidance Office?")
        )

        readyQuestions.forEach { opt ->
            val chip = com.google.android.material.chip.Chip(context).apply {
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

        btnSendCard.isEnabled = false
        etMessage.isEnabled = false
        etMessage.hint = "Connecting..."

        adapter = ChatAdapter(messages, recyclerView)
        recyclerView.layoutManager = LinearLayoutManager(context)
        recyclerView.adapter = adapter

        val optionsContainer = floatingChatWindow.findViewById<LinearLayout>(R.id.optionsContainer)
        setupFloatingOptions(themedContext, optionsContainer)

        floatingChatWindow.findViewById<ImageView>(R.id.btnRefreshChat)?.setOnClickListener {
            if (!isAiReplying) {
                retryConnection()
            } else {
                Toast.makeText(themedContext, "Please wait for ACC Care to finish typing.", Toast.LENGTH_SHORT).show()
            }
        }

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
            retryConnection()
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
        btnSendCard.isEnabled = false
        etMessage.isEnabled = false

        if (reason.contains("Internet", ignoreCase = true)) {
            etMessage.hint = "No Internet Connection"
        } else {
            etMessage.hint = "ACC Care is Offline"
        }

        floatingChatWindow.findViewById<View>(R.id.tvToggleOptions)?.visibility = View.GONE
        floatingChatWindow.findViewById<View>(R.id.optionsScrollView)?.visibility = View.GONE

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

        val container = floatingChatWindow.findViewById<LinearLayout>(R.id.optionsContainer)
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
        btnSendCard.isEnabled = true
        etMessage.isFocusable = true
        etMessage.isFocusableInTouchMode = true
        typingJob?.cancel()
        etMessage.hint = "Type a message..."

        floatingChatWindow.findViewById<View>(R.id.tvToggleOptions)?.visibility = View.VISIBLE
        if (isOptionsVisible) {
            floatingChatWindow.findViewById<View>(R.id.optionsScrollView)?.visibility = View.VISIBLE
        }

        val container = floatingChatWindow.findViewById<LinearLayout>(R.id.optionsContainer)
        container?.let {
            for (i in 0 until it.childCount) {
                val chip = it.getChildAt(i)
                chip.isEnabled = true
                chip.isClickable = true
                chip.alpha = 1.0f
            }
        }
    }

    private fun scrollToBottom() {
        recyclerView.post {
            if (messages.isNotEmpty()) {
                recyclerView.smoothScrollToPosition(messages.size - 1)
            }
        }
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