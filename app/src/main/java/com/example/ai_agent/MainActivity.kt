package com.example.ai_agent

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.*
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.example.ai_agent.core.*
import com.example.ai_agent.service.FloatingWindowService
import com.example.ai_agent.ui.theme.AI_agentTheme

@OptIn(ExperimentalMaterial3Api::class)
class MainActivity : ComponentActivity() {
    
    private lateinit var speechRecognizer: DualSpeechRecognizer
    private lateinit var ttsManager: DualTTSManager
    private lateinit var networkMonitor: NetworkMonitor
    private lateinit var aiEngine: AIEngine
    
    private var isSpeechRecognizerDestroyed = false
    
    private val llmStatusState = mutableStateOf("初始化中...")
    private val networkStatusState = mutableStateOf(NetworkStatus.DISCONNECTED)
    private val networkInfoState = mutableStateOf<NetworkInfo?>(null)

    private val REQUEST_RECORD_AUDIO_PERMISSION = 200

    private fun requestPermission(permissionType: String) {
        val permissionHelper = PermissionHelper(this)
        Log.d("MainActivity", "请求权限: $permissionType")
        Toast.makeText(this, permissionHelper.getPermissionDescription(permissionType), Toast.LENGTH_SHORT).show()
        when (permissionType) {
            "录音" -> {
                ActivityCompat.requestPermissions(
                    this,
                    arrayOf(Manifest.permission.RECORD_AUDIO),
                    REQUEST_RECORD_AUDIO_PERMISSION
                )
            }
            "短信" -> permissionHelper.requestSmsPermission(this)
            "电话" -> permissionHelper.requestCallPermission(this)
            "相机" -> permissionHelper.requestCameraPermission(this)
            "设置" -> permissionHelper.requestWriteSettingsPermission()
            "悬浮窗" -> permissionHelper.requestOverlayPermission()
            "通讯录" -> permissionHelper.requestContactsPermission(this)
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        when (requestCode) {
            REQUEST_RECORD_AUDIO_PERMISSION -> {
                val granted = grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED
                if (granted) {
                    Log.d("MainActivity", "录音权限已授予")
                    Toast.makeText(this, "录音权限已授予", Toast.LENGTH_SHORT).show()
                } else {
                    Log.e("MainActivity", "录音权限被拒绝")
                    Toast.makeText(this, "需要录音权限才能使用语音识别", Toast.LENGTH_LONG).show()
                }
                if (::speechRecognizer.isInitialized) {
                    speechRecognizer.onPermissionResult(granted)
                }
            }
            PermissionHelper.REQUEST_CODE_SMS -> {
                if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                    Toast.makeText(this, "短信权限已授予", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(this, "短信权限被拒绝", Toast.LENGTH_SHORT).show()
                }
                PendingCommandManager.clear()
            }
            PermissionHelper.REQUEST_CODE_CALL -> {
                if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                    Toast.makeText(this, "电话权限已授予", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(this, "电话权限被拒绝", Toast.LENGTH_SHORT).show()
                }
                PendingCommandManager.clear()
            }
            PermissionHelper.REQUEST_CODE_CAMERA -> {
                if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                    Toast.makeText(this, "相机权限已授予", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(this, "相机权限被拒绝", Toast.LENGTH_SHORT).show()
                }
                PendingCommandManager.clear()
            }
            PermissionHelper.REQUEST_CODE_READ_CONTACTS -> {
                if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                    Toast.makeText(this, "通讯录权限已授予", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(this, "通讯录权限被拒绝，将无法搜索联系人", Toast.LENGTH_SHORT).show()
                }
                PendingCommandManager.clear()
            }
        }
    }
    
    override fun onPause() {
        super.onPause()
        Log.d("MainActivity", "onPause: App进入后台")

        if (::speechRecognizer.isInitialized && !isSpeechRecognizerDestroyed) {
            Log.d("MainActivity", "销毁语音识别器，释放录音资源")
            speechRecognizer.destroy()
            isSpeechRecognizerDestroyed = true
        }

        // 不要在onPause中停止TTS，让它继续播放
        // if (::ttsManager.isInitialized) {
        //     ttsManager.stop()
        // }
    }
    
    override fun onResume() {
        super.onResume()
        checkAndRestorePendingCommand()
        
        if (isSpeechRecognizerDestroyed) {
            Log.d("MainActivity", "onResume: 重新初始化语音识别器")
            initSpeechRecognizerOnly()
            isSpeechRecognizerDestroyed = false
        } else {
            Log.d("MainActivity", "onResume: 语音识别器已初始化")
        }
    }
    
    private fun checkAndRestorePendingCommand() {
        val pending = PendingCommandManager.getPending()
        if (pending != null) {
            Log.d("MainActivity", "Found pending command to restore: ${pending.command}")
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        ChatMessageManager.init(this)
        checkPermissions()
        checkFloatingWindowPermission()

        if (!::speechRecognizer.isInitialized) {
            initSDK()
        }

        setContent {
            AI_agentTheme {
                var isListening by remember { mutableStateOf(false) }
                var recognitionState by remember { mutableStateOf(RecognitionState.IDLE) }
                var statusMessage by remember { mutableStateOf("请点击开始按钮开始语音指令") }
                var lastCommand by remember { mutableStateOf("") }
                var ttsState by remember { mutableStateOf(TTSState.IDLE) }
                val networkStatus = networkStatusState.value
                val networkInfo = networkInfoState.value
                var currentEngine by remember { mutableStateOf(RecognitionEngine.SPARKCHAIN) }
                var currentTTSEngine by remember { mutableStateOf(TTSEngine.SYSTEM) }
                var isTTSEnabled by remember { mutableStateOf(true) }
                var debugLog by remember { mutableStateOf("") }
                var volumeLevel by remember { mutableStateOf(0f) }
                var textInput by remember { mutableStateOf(TextFieldValue("")) }
                var showTextInput by remember { mutableStateOf(true) }
                var accumulatedSpeechText by remember { mutableStateOf("") }
                val llmStatusText = llmStatusState.value
                val chatMessages by ChatMessageManager.messages.collectAsStateWithLifecycle()
                var pendingCommandHandled by remember { mutableStateOf(false) }
                
                LaunchedEffect(Unit) {
                    llmStatusState.value = aiEngine.getLLMStatus()
                    
                    if (!pendingCommandHandled && PendingCommandManager.hasPending()) {
                        pendingCommandHandled = true
                        val pending = PendingCommandManager.getPending()
                        if (pending != null) {
                            ChatMessageManager.addUserMessage(pending.originalInput)
                            val result = aiEngine.processCommandWithSpeech(pending.originalInput)
                            PendingCommandManager.clear()

                            val responseText = when {
                                !result.recognized -> "抱歉，我无法识别这个指令"
                                result.needsConfirmation -> result.speechOutput ?: "请确认"
                                result.executed -> result.speechOutput ?: "执行成功"
                                else -> result.speechOutput ?: "执行失败"
                            }

                            ChatMessageManager.addAssistantMessage(responseText)

                            if (isTTSEnabled && result.speechOutput != null) {
                                ttsManager.speak(result.speechOutput)
                            }
                        }
                    }
                }
                
                fun processAndRespond(command: String, isVoice: Boolean = true) {
                    Log.d("MainActivity", "${if (isVoice) "语音" else "文字"}指令: $command")
                    lastCommand = "${if (isVoice) "语音" else "文字"}指令: $command"
                    ChatMessageManager.addUserMessage(command)
                    
                    val result = aiEngine.processCommandWithSpeech(command)
                    
                    Log.d("MainActivity", "Result: recognized=${result.recognized}, executed=${result.executed}, isChat=${result.isChat}, speechOutput=${result.speechOutput}")
                    
                    if (result.recognized && !result.isChat) {
                        lastCommand += if (result.executed) "\n✓ 执行成功" else if (result.needsConfirmation) "\n⏳ 等待确认" else "\n✗ 执行失败"
                        
                        if (result.speechOutput != null) {
                            Log.d("MainActivity", "Adding message and speaking: ${result.speechOutput}")
                            ChatMessageManager.addAssistantMessage(result.speechOutput)
                            if (isTTSEnabled) {
                                Log.d("MainActivity", "Calling ttsManager.speak()")
                                ttsManager.speak(result.speechOutput)
                            } else {
                                Log.d("MainActivity", "TTS is disabled")
                            }
                        }
                    } else if (result.isChat) {
                        Log.d("MainActivity", "Chat mode result, TTS handled by ChatEngine")
                    }
                    
                    if (result.needsPermission != null) {
                        lastCommand += "\n需要${result.needsPermission}权限"
                        requestPermission(result.needsPermission)
                    }
                }

                LaunchedEffect(Unit) {
                    DualSpeechRecognizer.setDebugCallback { message ->
                        debugLog = "[${System.currentTimeMillis() % 100000}] $message\n$debugLog"
                    }
                    initSDK()
                    
                    if (::speechRecognizer.isInitialized) {
                        speechRecognizer.setStateCallback { state, message ->
                            recognitionState = state
                            statusMessage = message
                            if (state == RecognitionState.IDLE || state == RecognitionState.ERROR) {
                                isListening = false
                            }
                        }
                        speechRecognizer.setVolumeCallback { volume ->
                            volumeLevel = volume
                        }
                    }
                    
                    if (::ttsManager.isInitialized) {
                        ttsManager.setStateCallback { state, message ->
                            ttsState = state
                        }
                    }
                }

                Scaffold(
                    topBar = {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(64.dp)
                                .background(
                                    brush = Brush.verticalGradient(
                                        colors = listOf(
                                            Color(0xFFFFC0CB),
                                            Color(0xFFFFFFFF)
                                        )
                                    )
                                )
                        ) {
                            TopAppBar(
                                title = {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Image(
                                            painter = painterResource(id = R.drawable.xiaocai),
                                            contentDescription = "App Icon",
                                            modifier = Modifier.size(36.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = "小彩",
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                },
                                colors = TopAppBarDefaults.topAppBarColors(
                                    containerColor = Color.Transparent
                                )
                            )
                        }
                    }
                ) { padding ->
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(padding),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        // 顶部状态栏
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // 网络状态 - 直接显示网络类型
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = when (networkStatus) {
                                    NetworkStatus.EXCELLENT -> MaterialTheme.colorScheme.primaryContainer
                                    NetworkStatus.GOOD -> MaterialTheme.colorScheme.secondaryContainer
                                    NetworkStatus.POOR -> MaterialTheme.colorScheme.tertiaryContainer
                                    NetworkStatus.DISCONNECTED -> MaterialTheme.colorScheme.errorContainer
                                },
                                modifier = Modifier.defaultMinSize(minWidth = 60.dp)
                            ) {
                                Text(
                                    text = when (networkStatus) {
                                        NetworkStatus.DISCONNECTED -> "断网"
                                        else -> networkInfo?.type ?: "未知"
                                    },
                                    fontSize = 12.sp,
                                    fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                            
                            // LLM状态
                            val isOnlineMode = llmStatusText.contains("在线") || llmStatusText.contains("混合")
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = when {
                                    llmStatusText.contains("已就绪") || llmStatusText.contains("混合模式") -> {
                                        if (networkStatus == NetworkStatus.DISCONNECTED) 
                                            MaterialTheme.colorScheme.tertiaryContainer
                                        else 
                                            MaterialTheme.colorScheme.primaryContainer
                                    }
                                    llmStatusText.contains("加载中") || llmStatusText.contains("初始化") -> MaterialTheme.colorScheme.tertiaryContainer
                                    else -> MaterialTheme.colorScheme.errorContainer
                                },
                                modifier = Modifier.defaultMinSize(minWidth = 50.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        when {
                                            llmStatusText.contains("混合模式") -> "在线+离线"
                                            llmStatusText.contains("在线模型") -> "在线"
                                            llmStatusText.contains("离线模型已就绪") -> "离线"
                                            llmStatusText.contains("离线模式") -> "离线"
                                            else -> llmStatusText
                                        },
                                        fontSize = 12.sp,
                                        fontWeight = androidx.compose.ui.text.font.FontWeight.Bold
                                    )
                                    if (isOnlineMode && networkStatus != NetworkStatus.DISCONNECTED) {
                                        Text(" 🟢", fontSize = 10.sp)
                                    }
                                }
                            }
                            
                            Spacer(modifier = Modifier.weight(1f))
                            
                            var showCommandHistory by remember { mutableStateOf(false) }
                            
                            IconButton(
                                onClick = { showCommandHistory = true },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Text("📋", fontSize = 16.sp)
                            }
                            
                            if (showCommandHistory) {
                                com.example.ai_agent.ui.CommandHistoryDialog(
                                    onDismiss = { showCommandHistory = false }
                                )
                            }
                            
                            // 引擎状态 - 固定宽度防止撑大
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.defaultMinSize(minWidth = 100.dp)
                            ) {
                                Text(
                                    "识别:${currentEngine.name}", 
                                    fontSize = 11.sp, 
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                                Text(
                                    "TTS:${currentTTSEngine.name}", 
                                    fontSize = 11.sp, 
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                        }

                        // 聊天界面 - 占据剩余空间
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                        ) {
                            com.example.ai_agent.ui.ChatScreen(
                                messages = chatMessages,
                                isListening = isListening,
                                onSendMessage = { command ->
                                    if (command.isNotEmpty()) {
                                        processAndRespond(command, false)
                                        textInput = TextFieldValue("")
                                    }
                                },
                                modifier = Modifier.fillMaxSize()
                            )
                        }

                        // 底部控制区域
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            // 文字输入区域
                            if (showTextInput) {
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = CardDefaults.cardColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceVariant
                                    )
                                ) {
                                    Column(
                                        modifier = Modifier.padding(8.dp)
                                    ) {
                                        OutlinedTextField(
                                            value = textInput,
                                            onValueChange = { textInput = it },
                                            modifier = Modifier.fillMaxWidth(),
                                            placeholder = { Text("输入指令...", fontSize = 14.sp) },
                                            maxLines = 2,
                                            singleLine = false
                                        )
                                        
                                        Spacer(modifier = Modifier.height(4.dp))
                                        
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.End
                                        ) {
                                            TextButton(
                                                onClick = { 
                                                    textInput = TextFieldValue("")
                                                    accumulatedSpeechText = ""  // 同时清空累积的语音文本
                                                }
                                            ) {
                                                Text("清空", fontSize = 12.sp)
                                            }
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Button(
                                                onClick = {
                                                    val command = textInput.text.trim()
                                                    if (command.isNotEmpty()) {
                                                        processAndRespond(command, false)
                                                        textInput = TextFieldValue("")
                                                        accumulatedSpeechText = ""  // 发送后清空累积文本
                                                    }
                                                },
                                                enabled = textInput.text.trim().isNotEmpty()
                                            ) {
                                                Text("发送", fontSize = 12.sp)
                                            }
                                        }
                                    }
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                            }

                            // 控制按钮行
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                // 文字输入开关
                                TextButton(
                                    onClick = { showTextInput = !showTextInput }
                                ) {
                                    Text(
                                        text = if (showTextInput) "▼ 收起" else "▲ 输入",
                                        fontSize = 12.sp
                                    )
                                }
                                
                                // 语音播报开关
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text("语音播报", fontSize = 12.sp)
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Switch(
                                        checked = isTTSEnabled,
                                        onCheckedChange = { isTTSEnabled = it },
                                        modifier = Modifier.height(24.dp)
                                    )
                                }
                                
                                // 悬浮窗按钮
                                Button(
                                    onClick = { 
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this@MainActivity)) {
                                            checkFloatingWindowPermission()
                                        } else {
                                            startFloatingWindowService()
                                        }
                                    }
                                ) {
                                    Text("悬浮窗", fontSize = 12.sp)
                                }
                            }
                            
                            Spacer(modifier = Modifier.height(8.dp))
                            
                            var showMemoryMonitor by remember { mutableStateOf(false) }
                            
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                VoiceButton(
                                    isListening = isListening,
                                    state = recognitionState,
                                    volumeLevel = volumeLevel,
                                    onPressStart = {
                                        try {
                                            if (!isListening && ::speechRecognizer.isInitialized) {
                                                val (canStart, errorMessage) = speechRecognizer.canStartRecognition()
                                                
                                                if (!canStart) {
                                                    Log.w("MainActivity", "无法开始语音识别: $errorMessage")
                                                    lastCommand = errorMessage
                                                    Toast.makeText(this@MainActivity, errorMessage, Toast.LENGTH_SHORT).show()
                                                    return@VoiceButton
                                                }
                                                
                                                Log.d("MainActivity", "开始语音识别")
                                                
                                                if (::ttsManager.isInitialized) {
                                                    ttsManager.stop()
                                                }
                                                
                                                isListening = true
                                                
                                                speechRecognizer.setPartialCallback { partialText ->
                                                    textInput = TextFieldValue(accumulatedSpeechText + partialText)
                                                }
                                                
                                                speechRecognizer.startListening { finalText ->
                                                    currentEngine = speechRecognizer.getCurrentEngine()
                                                    if (finalText.isNotEmpty()) {
                                                        accumulatedSpeechText += finalText
                                                        textInput = TextFieldValue(accumulatedSpeechText)
                                                    }
                                                }
                                            }
                                        } catch (e: Exception) {
                                            Log.e("MainActivity", "语音识别错误: ${e.message}", e)
                                            isListening = false
                                            lastCommand = "错误: ${e.message}"
                                        }
                                    },
                                    onPressEnd = {
                                        try {
                                            Log.d("MainActivity", "停止语音识别")
                                            if (::speechRecognizer.isInitialized) {
                                                speechRecognizer.stopListening()
                                            }
                                            isListening = false
                                        } catch (e: Exception) {
                                            Log.e("MainActivity", "停止语音识别错误: ${e.message}", e)
                                            isListening = false
                                        }
                                    }
                                )
                                
                                Spacer(modifier = Modifier.width(16.dp))
                                
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    IconButton(
                                        onClick = { showMemoryMonitor = true },
                                        modifier = Modifier
                                            .size(48.dp)
                                            .background(
                                                MaterialTheme.colorScheme.primaryContainer,
                                                RoundedCornerShape(12.dp)
                                            )
                                    ) {
                                        Text("📊", fontSize = 20.sp)
                                    }
                                    Text(
                                        text = "内存",
                                        fontSize = 10.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            
                            if (showMemoryMonitor) {
                                com.example.ai_agent.ui.MemoryMonitorDialog(
                                    onDismiss = { showMemoryMonitor = false }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    private fun initSDK() {
        speechRecognizer = DualSpeechRecognizer(this)
        ttsManager = DualTTSManager(this)
        networkMonitor = NetworkMonitor(this)
        aiEngine = AIEngine(this)
        
        MemoryMonitor.init(this)
        
        val initSuccess = DualSpeechRecognizer.init(
            this,
            AppConfig.XUNFEI_APP_ID,
            AppConfig.XUNFEI_API_KEY,
            AppConfig.XUNFEI_API_SECRET
        )
        Log.d("MainActivity", "语音识别SDK初始化: ${if (initSuccess) "成功" else "失败"}")
        
        speechRecognizer.setPermissionRequestCallback {
            runOnUiThread {
                Log.d("MainActivity", "语音识别器请求录音权限")
                ActivityCompat.requestPermissions(
                    this,
                    arrayOf(Manifest.permission.RECORD_AUDIO),
                    REQUEST_RECORD_AUDIO_PERMISSION
                )
            }
        }
        
        networkMonitor.addStatusListener { status, info ->
            Log.d("MainActivity", "Network status changed: $status, info: $info")
            runOnUiThread {
                networkStatusState.value = status
                networkInfoState.value = info
            }
        }
        
        aiEngine.setSpeechCallback { speech ->
            ttsManager.speak(speech)
        }
        
        aiEngine.setPermissionRequestCallback { permission ->
            runOnUiThread {
                requestPermission(permission)
            }
        }
        
        aiEngine.setStatusCallback { status ->
            runOnUiThread {
                llmStatusState.value = status
            }
        }
    }
    
    private fun initSpeechRecognizerOnly() {
        speechRecognizer = DualSpeechRecognizer(this)
        
        val initSuccess = DualSpeechRecognizer.init(
            this,
            AppConfig.XUNFEI_APP_ID,
            AppConfig.XUNFEI_API_KEY,
            AppConfig.XUNFEI_API_SECRET
        )
        Log.d("MainActivity", "语音识别SDK重新初始化: ${if (initSuccess) "成功" else "失败"}")
        
        speechRecognizer.setPermissionRequestCallback {
            runOnUiThread {
                Log.d("MainActivity", "语音识别器请求录音权限")
                ActivityCompat.requestPermissions(
                    this,
                    arrayOf(Manifest.permission.RECORD_AUDIO),
                    REQUEST_RECORD_AUDIO_PERMISSION
                )
            }
        }
    }

    private fun checkPermissions() {
        Log.d("MainActivity", "检查录音权限")
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            Log.d("MainActivity", "请求录音权限")
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.RECORD_AUDIO), REQUEST_RECORD_AUDIO_PERMISSION)
        } else {
            Log.d("MainActivity", "录音权限已授予")
        }
    }

    private fun checkFloatingWindowPermission() {
        Log.d("MainActivity", "检查悬浮窗权限")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this)) {
            Log.d("MainActivity", "请求悬浮窗权限")
            val intent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
            startActivity(intent)
        } else {
            Log.d("MainActivity", "悬浮窗权限已授予")
        }
    }
    
    private fun startFloatingWindowService() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this)) {
            Log.d("MainActivity", "悬浮窗权限未授予，重新请求")
            checkFloatingWindowPermission()
        } else {
            Log.d("MainActivity", "启动悬浮窗服务")
            val intent = Intent(this, FloatingWindowService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                Log.d("MainActivity", "使用startForegroundService启动悬浮窗服务")
                startForegroundService(intent)
            } else {
                Log.d("MainActivity", "使用startService启动悬浮窗服务")
                startService(intent)
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        if (::aiEngine.isInitialized) {
            aiEngine.destroy()
        }
        if (::speechRecognizer.isInitialized) {
            speechRecognizer.destroy()
        }
        if (::ttsManager.isInitialized) {
            ttsManager.stop()
        }
        if (::networkMonitor.isInitialized) {
            networkMonitor.destroy()
        }
        MemoryMonitor.release()
        SparkChainManager.unInit()
    }

    @Composable
    fun VoiceButton(
        isListening: Boolean,
        state: RecognitionState,
        volumeLevel: Float = 0f,
        onPressStart: () -> Unit,
        onPressEnd: () -> Unit
    ) {
        val infiniteTransition = rememberInfiniteTransition(label = "voice")
        val scale by infiniteTransition.animateFloat(
            initialValue = 1f,
            targetValue = if (isListening) 1.1f else 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(500),
                repeatMode = RepeatMode.Reverse
            ),
            label = "scale"
        )
        
        val buttonColor = when (state) {
            RecognitionState.LISTENING -> MaterialTheme.colorScheme.error
            RecognitionState.READY -> MaterialTheme.colorScheme.primary
            RecognitionState.PROCESSING -> MaterialTheme.colorScheme.tertiary
            RecognitionState.ERROR -> MaterialTheme.colorScheme.error
            else -> MaterialTheme.colorScheme.primary
        }
        
        Box(
            modifier = Modifier
                .padding(16.dp)
                .scale(scale)
                .size(120.dp)
                .background(buttonColor, CircleShape)
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent()
                            when (event.type) {
                                androidx.compose.ui.input.pointer.PointerEventType.Press -> {
                                    onPressStart()
                                }
                                androidx.compose.ui.input.pointer.PointerEventType.Release -> {
                                    onPressEnd()
                                }
                            }
                        }
                    }
                }
                .clip(CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = if (isListening) "松开结束" else "按住说话",
                    fontSize = 16.sp,
                    color = Color.White
                )
                if (isListening) {
                    Text(
                        text = when (state) {
                            RecognitionState.READY -> "准备中..."
                            RecognitionState.LISTENING -> "正在听..."
                            RecognitionState.PROCESSING -> "识别中..."
                            RecognitionState.ERROR -> "错误"
                            else -> ""
                        },
                        fontSize = 12.sp,
                        color = Color.White
                    )
                    // 音量指示器
                    Row(
                        modifier = Modifier.padding(top = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        repeat(10) { index ->
                            val barHeight = if (volumeLevel > 0f) {
                                (volumeLevel * (index + 1) / 10f).coerceIn(0.2f, 1f)
                            } else 0.2f
                            Box(
                                modifier = Modifier
                                    .width(4.dp)
                                    .height((20 * barHeight).dp)
                                    .background(
                                        if (volumeLevel > 0f && index < volumeLevel * 10) 
                                            MaterialTheme.colorScheme.onPrimary 
                                        else 
                                            MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.3f),
                                        shape = RoundedCornerShape(2.dp)
                                    )
                            )
                        }
                    }
                }
            }
        }
    }
}
