package com.example.ai_agent.service

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Log
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.core.app.NotificationCompat
import com.example.ai_agent.MainActivity
import com.example.ai_agent.R
import com.example.ai_agent.core.AIEngine
import com.example.ai_agent.core.AppConfig
import com.example.ai_agent.core.ChatMessageManager
import com.example.ai_agent.core.DualSpeechRecognizer
import com.example.ai_agent.core.PendingCommandManager
import com.example.ai_agent.core.SpeechManager
import com.example.ai_agent.ui.MiniChatView

class FloatingWindowService : Service() {
    private lateinit var windowManager: WindowManager
    private lateinit var speechRecognizer: DualSpeechRecognizer
    private lateinit var aiEngine: AIEngine
    
    private lateinit var buttonView: View
    private lateinit var windowView: View
    private lateinit var destroyZoneView: View
    private var miniChatView: MiniChatView? = null
    
    private var buttonParams: WindowManager.LayoutParams? = null
    private var windowParams: WindowManager.LayoutParams? = null
    private var destroyZoneParams: WindowManager.LayoutParams? = null
    
    private var isExpanded = false
    private var isListening = false
    private var isDragging = false
    private var isDestroying = false
    private var accumulatedSpeechText = ""
    
    private var screenWidth = 0
    private var screenHeight = 0
    private var destroyZoneY = 0
    private val mainHandler = Handler(Looper.getMainLooper())
    
    private var buttonInitialX = 0
    private var buttonInitialY = 0
    private var lastTouchX = 0f
    private var lastTouchY = 0f
    private var touchStartTime = 0L
    
    private val CLICK_THRESHOLD = 10
    private val CLICK_TIME_THRESHOLD = 200L
    private val DESTROY_ZONE_HEIGHT_DP = 80
    private val BUTTON_SIZE_DP = 56
    private val NOTIFICATION_CHANNEL_ID = "floating_window_channel"
    private val NOTIFICATION_ID = 1001
    
    override fun onBind(intent: Intent?): IBinder? = null
    
    override fun onCreate() {
        super.onCreate()
        Log.d("FloatingWindowService", "创建悬浮窗服务")
        
        createNotificationChannel()
        startForeground(NOTIFICATION_ID, createNotification())
        
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        
        val initSuccess = DualSpeechRecognizer.init(
            this,
            AppConfig.XUNFEI_APP_ID,
            AppConfig.XUNFEI_API_KEY,
            AppConfig.XUNFEI_API_SECRET
        )
        Log.d("FloatingWindowService", "语音识别SDK初始化: ${if (initSuccess) "成功" else "失败"}")
        
        speechRecognizer = DualSpeechRecognizer(this)
        aiEngine = AIEngine(this)
        
        aiEngine.setSpeechCallback { speech ->
            Log.d("FloatingWindowService", "AI speech callback: $speech")
            SpeechManager.speak(speech)
        }
        
        SpeechManager.init(this)
        ChatMessageManager.init(this)
        
        val displayMetrics = resources.displayMetrics
        screenWidth = displayMetrics.widthPixels
        screenHeight = displayMetrics.heightPixels
        destroyZoneY = screenHeight - dpToPx(DESTROY_ZONE_HEIGHT_DP)
        
        createDestroyZone()
        createFloatingButton()
        createChatWindow()
        
        Log.d("FloatingWindowService", "悬浮窗服务初始化完成")
    }
    
    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                NOTIFICATION_CHANNEL_ID,
                "AI助手悬浮窗",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "AI助手悬浮窗服务运行中"
                setShowBadge(false)
            }
            
            val notificationManager = getSystemService(NotificationManager::class.java)
            notificationManager.createNotificationChannel(channel)
        }
    }
    
    private fun createNotification(): Notification {
        val intent = Intent(this, MainActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            this, 0, intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        
        return NotificationCompat.Builder(this, NOTIFICATION_CHANNEL_ID)
            .setContentTitle("AI助手")
            .setContentText("语音助手服务运行中")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .build()
    }
    
    private fun dpToPx(dp: Int): Int {
        return (dp * resources.displayMetrics.density).toInt()
    }
    
    private fun createDestroyZone() {
        destroyZoneView = LayoutInflater.from(this).inflate(R.layout.destroy_zone, null)
        destroyZoneParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            dpToPx(DESTROY_ZONE_HEIGHT_DP),
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            } else {
                WindowManager.LayoutParams.TYPE_PHONE
            },
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.BOTTOM
            y = dpToPx(DESTROY_ZONE_HEIGHT_DP)
        }
        
        destroyZoneView.visibility = View.GONE
        windowManager.addView(destroyZoneView, destroyZoneParams)
        Log.d("FloatingWindowService", "销毁区域创建完成")
    }
    
    private fun createFloatingButton() {
        buttonView = LayoutInflater.from(this).inflate(R.layout.floating_button, null)
        
        buttonParams = WindowManager.LayoutParams(
            dpToPx(BUTTON_SIZE_DP),
            dpToPx(BUTTON_SIZE_DP),
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            } else {
                WindowManager.LayoutParams.TYPE_PHONE
            },
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = screenWidth - dpToPx(BUTTON_SIZE_DP + 16)
            y = screenHeight / 3
        }
        
        setupButtonTouchListener()
        windowManager.addView(buttonView, buttonParams)
        Log.d("FloatingWindowService", "悬浮按钮创建完成")
    }
    
    private fun createChatWindow() {
        windowView = LayoutInflater.from(this).inflate(R.layout.floating_window, null)
        
        windowParams = WindowManager.LayoutParams(
            dpToPx(320),
            dpToPx(400),
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            } else {
                WindowManager.LayoutParams.TYPE_PHONE
            },
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.CENTER
        }
        
        windowView.visibility = View.GONE
        setupChatWindowListeners()
        windowManager.addView(windowView, windowParams)
        Log.d("FloatingWindowService", "会话窗口创建完成")
    }
    
    private fun setupButtonTouchListener() {
        buttonView.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    buttonInitialX = buttonParams?.x ?: 0
                    buttonInitialY = buttonParams?.y ?: 0
                    lastTouchX = event.rawX
                    lastTouchY = event.rawY
                    touchStartTime = System.currentTimeMillis()
                    isDragging = false
                    true
                }
                
                MotionEvent.ACTION_MOVE -> {
                    val deltaX = (event.rawX - lastTouchX).toInt()
                    val deltaY = (event.rawY - lastTouchY).toInt()
                    
                    if (Math.abs(deltaX) > CLICK_THRESHOLD || Math.abs(deltaY) > CLICK_THRESHOLD) {
                        isDragging = true
                    }
                    
                    if (isDragging) {
                        buttonParams?.let { params ->
                            params.x = buttonInitialX + deltaX
                            params.y = buttonInitialY + deltaY
                            windowManager.updateViewLayout(buttonView, params)
                            
                            checkDestroyZone(event.rawY)
                        }
                    }
                    true
                }
                
                MotionEvent.ACTION_UP -> {
                    val touchDuration = System.currentTimeMillis() - touchStartTime
                    
                    if (isDestroying) {
                        performDestroyAnimation()
                    } else if (!isDragging && touchDuration < CLICK_TIME_THRESHOLD) {
                        expandWindow()
                    } else {
                        snapButtonToEdge()
                    }
                    
                    hideDestroyZone()
                    isDragging = false
                    true
                }
                
                else -> false
            }
        }
    }
    
    private fun checkDestroyZone(currentY: Float) {
        if (currentY > destroyZoneY && !isDestroying) {
            isDestroying = true
            showDestroyZone()
            animateButtonToDestroy()
        } else if (currentY <= destroyZoneY && isDestroying) {
            isDestroying = false
            resetButtonFromDestroy()
        }
    }
    
    private fun setupWindowDragListener() {
        val headerLayout = windowView.findViewById<View>(R.id.header_center)
        
        var windowInitialX = 0
        var windowInitialY = 0
        var windowLastTouchX = 0f
        var windowLastTouchY = 0f
        var windowIsDragging = false
        
        headerLayout.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    windowInitialX = windowParams?.x ?: 0
                    windowInitialY = windowParams?.y ?: 0
                    windowLastTouchX = event.rawX
                    windowLastTouchY = event.rawY
                    windowIsDragging = false
                    true
                }
                
                MotionEvent.ACTION_MOVE -> {
                    val deltaX = (event.rawX - windowLastTouchX).toInt()
                    val deltaY = (event.rawY - windowLastTouchY).toInt()
                    
                    if (Math.abs(deltaX) > CLICK_THRESHOLD || Math.abs(deltaY) > CLICK_THRESHOLD) {
                        windowIsDragging = true
                    }
                    
                    if (windowIsDragging) {
                        windowParams?.let { params ->
                            params.x = windowInitialX + deltaX
                            params.y = windowInitialY + deltaY
                            windowManager.updateViewLayout(windowView, params)
                        }
                    }
                    true
                }
                
                MotionEvent.ACTION_UP -> {
                    if (windowIsDragging) {
                        snapWindowToEdge()
                    }
                    true
                }
                
                else -> false
            }
        }
    }
    
    private fun snapWindowToEdge() {
        windowParams?.let { params ->
            val centerX = params.x + dpToPx(180)
            val rightEdge = screenWidth - dpToPx(20)
            val leftEdge = dpToPx(20)
            
            if (centerX > screenWidth / 2) {
                params.x = rightEdge - dpToPx(360)
            } else {
                params.x = leftEdge
            }
            
            windowManager.updateViewLayout(windowView, params)
        }
    }
    
    private var messageSyncReceiver: BroadcastReceiver? = null
    
    private fun setupMessageSyncReceiver() {
        messageSyncReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                when (intent?.action) {
                    "com.example.ai_agent.MESSAGE_ADDED" -> {
                        val content = intent.getStringExtra("message_content") ?: return
                        val isFromUser = intent.getBooleanExtra("is_from_user", false)
                        mainHandler.post {
                            miniChatView?.addMessage(content, isFromUser)
                        }
                    }
                    "com.example.ai_agent.MESSAGES_CLEAR" -> {
                        mainHandler.post {
                            miniChatView?.setMessages(emptyList())
                        }
                    }
                }
            }
        }
        
        val filter = IntentFilter().apply {
            addAction("com.example.ai_agent.MESSAGE_ADDED")
            addAction("com.example.ai_agent.MESSAGES_CLEAR")
        }
        
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(messageSyncReceiver, filter, Context.RECEIVER_EXPORTED)
        } else {
            registerReceiver(messageSyncReceiver, filter)
        }
    }
    
    private fun showDestroyZone() {
        destroyZoneView.visibility = View.VISIBLE
        destroyZoneParams?.y = 0
        windowManager.updateViewLayout(destroyZoneView, destroyZoneParams)
        
        val slideUp = ValueAnimator.ofInt(dpToPx(DESTROY_ZONE_HEIGHT_DP), 0)
        slideUp.duration = 200
        slideUp.interpolator = AccelerateDecelerateInterpolator()
        slideUp.addUpdateListener { animator ->
            destroyZoneView.translationY = (animator.animatedValue as Int).toFloat()
        }
        slideUp.start()
    }
    
    private fun hideDestroyZone() {
        if (destroyZoneView.visibility == View.VISIBLE) {
            val slideDown = ValueAnimator.ofInt(0, dpToPx(DESTROY_ZONE_HEIGHT_DP))
            slideDown.duration = 200
            slideDown.interpolator = AccelerateDecelerateInterpolator()
            slideDown.addUpdateListener { animator ->
                destroyZoneView.translationY = (animator.animatedValue as Int).toFloat()
            }
            slideDown.addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    destroyZoneView.visibility = View.GONE
                }
            })
            slideDown.start()
        }
    }
    
    private fun animateButtonToDestroy() {
        buttonView.animate()
            .scaleX(0.8f)
            .scaleY(0.8f)
            .alpha(0.7f)
            .setDuration(150)
            .start()
        
        val fab = buttonView.findViewById<ImageView>(R.id.fab_button)
        val drawable = fab.background as? GradientDrawable
        drawable?.setColor(0xFFFF4444.toInt())
    }
    
    private fun resetButtonFromDestroy() {
        buttonView.animate()
            .scaleX(1f)
            .scaleY(1f)
            .alpha(1f)
            .setDuration(150)
            .start()
        
        val fab = buttonView.findViewById<ImageView>(R.id.fab_button)
        val drawable = fab.background as? GradientDrawable
        drawable?.setColor(0xFF2196F3.toInt())
    }
    
    private fun performDestroyAnimation() {
        val targetY = screenHeight - dpToPx(DESTROY_ZONE_HEIGHT_DP / 2)
        val targetX = screenWidth / 2 - dpToPx(BUTTON_SIZE_DP / 2)
        
        val animatorX = ValueAnimator.ofInt(buttonParams?.x ?: 0, targetX)
        val animatorY = ValueAnimator.ofInt(buttonParams?.y ?: 0, targetY)
        
        animatorX.addUpdateListener { buttonParams?.x = it.animatedValue as Int }
        animatorY.addUpdateListener { 
            buttonParams?.y = it.animatedValue as Int
            windowManager.updateViewLayout(buttonView, buttonParams)
        }
        
        animatorX.duration = 200
        animatorY.duration = 200
        
        animatorY.addListener(object : AnimatorListenerAdapter() {
            override fun onAnimationEnd(animation: Animator) {
                buttonView.animate()
                    .scaleX(0f)
                    .scaleY(0f)
                    .alpha(0f)
                    .setDuration(200)
                    .setInterpolator(AccelerateDecelerateInterpolator())
                    .withEndAction {
                        stopSelf()
                    }
                    .start()
            }
        })
        
        animatorX.start()
        animatorY.start()
    }
    
    private fun snapButtonToEdge() {
        buttonParams?.let { params ->
            val currentX = params.x
            val buttonCenterX = currentX + dpToPx(BUTTON_SIZE_DP / 2)
            val targetX = if (buttonCenterX < screenWidth / 2) {
                dpToPx(16)
            } else {
                screenWidth - dpToPx(BUTTON_SIZE_DP + 16)
            }
            
            val animator = ValueAnimator.ofInt(currentX, targetX)
            animator.duration = 200
            animator.interpolator = OvershootInterpolator(0.8f)
            animator.addUpdateListener {
                params.x = it.animatedValue as Int
                windowManager.updateViewLayout(buttonView, params)
            }
            animator.start()
        }
    }
    
    private fun expandWindow() {
        if (isExpanded) return
        
        isExpanded = true
        buttonView.visibility = View.GONE
        
        windowParams?.let { params ->
            params.flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
            
            val buttonX = buttonParams?.x ?: (screenWidth - dpToPx(BUTTON_SIZE_DP + 16))
            val buttonY = buttonParams?.y ?: (screenHeight / 3)
            
            params.x = buttonX - dpToPx(100)
            params.y = buttonY - dpToPx(50)
            
            windowView.visibility = View.VISIBLE
            windowView.scaleX = 0.3f
            windowView.scaleY = 0.3f
            windowView.alpha = 0f
            
            windowManager.updateViewLayout(windowView, params)
            
            windowView.animate()
                .scaleX(1f)
                .scaleY(1f)
                .alpha(1f)
                .setDuration(250)
                .setInterpolator(OvershootInterpolator(0.8f))
                .withEndAction {
                    params.flags = WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH
                    windowManager.updateViewLayout(windowView, params)
                }
                .start()
        }
        
        Log.d("FloatingWindowService", "展开会话窗口")
    }
    
    private fun collapseWindow() {
        if (!isExpanded) return
        
        isExpanded = false
        
        windowView.animate()
            .scaleX(0.3f)
            .scaleY(0.3f)
            .alpha(0f)
            .setDuration(200)
            .setInterpolator(AccelerateDecelerateInterpolator())
            .withEndAction {
                windowView.visibility = View.GONE
                windowView.scaleX = 1f
                windowView.scaleY = 1f
                windowView.alpha = 1f
                buttonView.visibility = View.VISIBLE
                buttonView.scaleX = 0f
                buttonView.scaleY = 0f
                buttonView.alpha = 0f
                
                buttonParams?.x = (screenWidth - dpToPx(BUTTON_SIZE_DP + 16))
                buttonParams?.y = screenHeight / 3
                windowManager.updateViewLayout(buttonView, buttonParams)
                
                buttonView.animate()
                    .scaleX(1f)
                    .scaleY(1f)
                    .alpha(1f)
                    .setDuration(200)
                    .setInterpolator(OvershootInterpolator(0.8f))
                    .start()
            }
            .start()
        
        Log.d("FloatingWindowService", "收起会话窗口")
    }
    
    private fun setupChatWindowListeners() {
        val collapseButton = windowView.findViewById<ImageButton>(R.id.collapse_button)
        val voiceButtonContainer = windowView.findViewById<FrameLayout>(R.id.voice_button_container)
        val voiceButtonBg = windowView.findViewById<ImageView>(R.id.voice_button_bg)
        val sendButton = windowView.findViewById<ImageButton>(R.id.send_button)
        val clearButton = windowView.findViewById<ImageButton>(R.id.clear_button)
        val textInput = windowView.findViewById<EditText>(R.id.text_input)
        val voiceHint = windowView.findViewById<TextView>(R.id.voice_hint)
        
        miniChatView = windowView.findViewById(R.id.mini_chat_view)
        miniChatView?.setMessages(ChatMessageManager.getMessages())
        
        setupWindowDragListener()
        setupMessageSyncReceiver()
        
        collapseButton.setOnClickListener {
            collapseWindow()
        }
        
        clearButton.setOnClickListener {
            textInput.text.clear()
            accumulatedSpeechText = ""
        }
        
        voiceButtonContainer.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    if (!isListening) {
                        val (canStart, errorMessage) = speechRecognizer.canStartRecognition()
                        if (!canStart) {
                            Log.w("FloatingWindowService", "无法开始语音识别: $errorMessage")
                            mainHandler.post {
                                voiceHint.text = errorMessage
                                Toast.makeText(this@FloatingWindowService, errorMessage, Toast.LENGTH_SHORT).show()
                            }
                            return@setOnTouchListener true
                        }
                        SpeechManager.stop()
                        startVoiceRecognition(voiceHint, voiceButtonBg, textInput)
                    }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (isListening) {
                        stopVoiceRecognition(voiceHint, voiceButtonBg)
                    }
                    true
                }
                else -> false
            }
        }
        
        sendButton.setOnClickListener {
            val command = textInput.text.toString().trim()
            if (command.isNotEmpty()) {
                processCommand(command)
                textInput.text.clear()
                accumulatedSpeechText = ""
            }
        }
        
        textInput.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == android.view.inputmethod.EditorInfo.IME_ACTION_SEND) {
                val command = textInput.text.toString().trim()
                if (command.isNotEmpty()) {
                    processCommand(command)
                    textInput.text.clear()
                    accumulatedSpeechText = ""
                }
                true
            } else {
                false
            }
        }
    }
    
    private fun startVoiceRecognition(
        voiceHint: TextView,
        voiceButtonBg: ImageView,
        textInput: EditText
    ) {
        Log.d("FloatingWindowService", "开始语音识别")
        
        SpeechManager.stop()
        
        isListening = true
        
        voiceHint.text = "正在听..."
        voiceButtonBg.animate()
            .scaleX(1.2f)
            .scaleY(1.2f)
            .setDuration(200)
            .start()
        
        val drawable = voiceButtonBg.background as? GradientDrawable
        drawable?.setColor(0xFFFF5722.toInt())
        
        accumulatedSpeechText = ""
        
        speechRecognizer.setPartialCallback { partialText ->
            mainHandler.post {
                textInput.setText(partialText)
                textInput.setSelection(textInput.text.length)
            }
        }
        
        speechRecognizer.startListening { finalText ->
            Log.d("FloatingWindowService", "收到语音最终结果: $finalText")
            mainHandler.post {
                if (finalText.isNotEmpty()) {
                    textInput.setText(finalText)
                    textInput.setSelection(textInput.text.length)
                    accumulatedSpeechText = finalText
                }
                stopVoiceRecognition(voiceHint, voiceButtonBg)
            }
        }
    }
    
    private fun stopVoiceRecognition(
        voiceHint: TextView,
        voiceButtonBg: ImageView
    ) {
        Log.d("FloatingWindowService", "停止语音识别")
        isListening = false
        speechRecognizer.stopListening()
        
        voiceHint.text = "按住说话"
        voiceButtonBg.animate()
            .scaleX(1f)
            .scaleY(1f)
            .setDuration(200)
            .start()
        
        val drawable = voiceButtonBg.background as? GradientDrawable
        drawable?.setColor(0xFF2196F3.toInt())
    }
    
    private fun processCommand(command: String) {
        Log.d("FloatingWindowService", "处理指令: $command")

        ChatMessageManager.addUserMessage(command)

        SpeechManager.stop()

        val result = aiEngine.processCommandWithSpeech(command)

        Log.d("FloatingWindowService", "Result: recognized=${result.recognized}, executed=${result.executed}, isChat=${result.isChat}, needsPermission=${result.needsPermission}")

        if (result.recognized && !result.isChat) {
            if (result.speechOutput != null) {
                ChatMessageManager.addAssistantMessage(result.speechOutput)
                SpeechManager.speak(result.speechOutput)
            }
        }

        if (result.needsPermission != null) {
            Log.d("FloatingWindowService", "需要权限: ${result.needsPermission}")
            showPermissionRequest(result.needsPermission)
        }
    }

    private fun showPermissionRequest(permissionType: String) {
        mainHandler.post {
            Toast.makeText(this@FloatingWindowService, "需要$permissionType 权限，正在打开主界面...", Toast.LENGTH_SHORT).show()
        }

        val pending = PendingCommandManager.getPending()
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("pending_permission", permissionType)
            putExtra("pending_command", pending?.originalInput ?: "")
        }
        startActivity(intent)
    }
    
    override fun onDestroy() {
        super.onDestroy()
        Log.d("FloatingWindowService", "销毁悬浮窗服务")
        
        speechRecognizer.destroy()
        SpeechManager.release()
        
        try {
            if (messageSyncReceiver != null) {
                unregisterReceiver(messageSyncReceiver)
            }
        } catch (e: Exception) {
            Log.e("FloatingWindowService", "Error unregistering receiver", e)
        }
        
        try {
            if (::buttonView.isInitialized) {
                windowManager.removeView(buttonView)
            }
            if (::windowView.isInitialized) {
                windowManager.removeView(windowView)
            }
            if (::destroyZoneView.isInitialized) {
                windowManager.removeView(destroyZoneView)
            }
        } catch (e: Exception) {
            Log.e("FloatingWindowService", "移除视图时出错: ${e.message}")
        }
        
        Log.d("FloatingWindowService", "悬浮窗服务已销毁")
    }
}
