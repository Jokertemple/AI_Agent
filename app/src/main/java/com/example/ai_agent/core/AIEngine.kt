package com.example.ai_agent.core

import android.app.ActivityManager
import android.content.Context
import android.content.Intent as AndroidIntent
import android.media.AudioManager
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.AlarmClock
import android.provider.MediaStore
import android.provider.Settings
import android.util.Log
import com.example.ai_agent.core.nlu.NLUEngine
import com.example.ai_agent.core.nlu.Intent as NLUIntent
import com.example.ai_agent.data.AppDatabase
import com.example.ai_agent.data.entity.CommandHistoryEntity
import com.example.ai_agent.core.chat.ChatEngine
import com.example.ai_agent.core.chat.ChatCallback
import com.example.ai_agent.core.chat.ChatMode
import com.example.ai_agent.core.chat.IntentAnalysisResult
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

class AIEngine(private val context: Context) {
    private val commandHandlers = mutableMapOf<String, (String) -> CommandResult>()
    private val executor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())
    private var speechCallback: ((String) -> Unit)? = null
    private var permissionRequestCallback: ((String) -> Unit)? = null
    private var confirmationCallback: ConfirmationCallback? = null
    private var pendingMusicApps: List<MusicAppDetector.MusicApp>? = null
    private var pendingContacts: List<ContactDetector.Contact>? = null
    private var pendingContactAction: String? = null
    private var pendingSmsMessage: String = ""
    private val nlMatcher = NaturalLanguageMatcher()
    private val nluEngine = NLUEngine()
    private val chatEngine: ChatEngine
    private val permissionHelper: PermissionHelper
    private val networkMonitor: NetworkMonitor
    private var isChatMode = false
    private var pendingChatResponse = StringBuilder()
    
    data class CommandResult(
        val recognized: Boolean,
        val executed: Boolean,
        val speechOutput: String? = null,
        val needsPermission: String? = null,
        val needsConfirmation: Boolean = false,
        val pendingApps: List<Any>? = null,
        val isChat: Boolean = false
    )
    
    init {
        Log.d("AIEngine", "Init AI Engine with NLU and Chat")
        permissionHelper = PermissionHelper(context)
        networkMonitor = NetworkMonitor(context)
        chatEngine = ChatEngine(context)
        initChatEngine()
        registerDefaultCommands()
    }
    
    private fun initChatEngine() {
        chatEngine.init()
        chatEngine.setCallback(object : ChatCallback {
            override fun onMessage(message: String, isComplete: Boolean) {
                Log.d("AIEngine", "ChatCallback onMessage: $message, isComplete: $isComplete")
                pendingChatResponse.append(message)
                if (isComplete) {
                    val response = pendingChatResponse.toString()
                    pendingChatResponse.clear()
                    Log.d("AIEngine", "Complete response: $response")
                    mainHandler.post {
                        ChatMessageManager.addAssistantMessage(response)
                        speechCallback?.invoke(response)
                    }
                }
            }
            
            override fun onError(error: String) {
                Log.d("AIEngine", "ChatCallback onError: $error")
                mainHandler.post {
                    ChatMessageManager.addAssistantMessage(error)
                    speechCallback?.invoke(error)
                }
            }
            
            override fun onModeChanged(mode: ChatMode) {
                Log.d("AIEngine", "Chat mode changed to: $mode")
                mainHandler.post {
                    statusCallback?.invoke(getLLMStatus())
                }
            }
            
            override fun onStatusChanged(status: String) {
                Log.d("AIEngine", "Chat status: $status")
                mainHandler.post {
                    statusCallback?.invoke(getLLMStatus())
                }
            }
            
            override fun onIntentAnalyzed(result: IntentAnalysisResult) {
                Log.d("AIEngine", "Intent analyzed: ${result.intentName}")
            }
        })
    }
    
    private var statusCallback: ((String) -> Unit)? = null
    
    fun setStatusCallback(callback: (String) -> Unit) {
        statusCallback = callback
    }
    
    fun getLLMStatus(): String {
        val chatMode = chatEngine.getCurrentMode()
        val offlineStatus = "离线规则引擎已就绪"
        
        val onlineStatus = when (chatMode) {
            ChatMode.ONLINE -> "在线模型已就绪"
            ChatMode.HYBRID -> "混合模式(在线+离线)"
            ChatMode.OFFLINE -> "仅离线模式"
        }
        
        return if (chatMode == ChatMode.OFFLINE) {
            offlineStatus
        } else {
            onlineStatus
        }
    }
    
    fun getDetailedStatus(): Map<String, String> {
        val chatMode = chatEngine.getCurrentMode()
        return mapOf(
            "offline_engine" to "规则引擎已就绪",
            "online_model" to when (chatMode) {
                ChatMode.ONLINE -> "已就绪"
                ChatMode.HYBRID -> "已就绪"
                ChatMode.OFFLINE -> "不可用"
            },
            "chat_mode" to when (chatMode) {
                ChatMode.ONLINE -> "在线模式"
                ChatMode.HYBRID -> "混合模式"
                ChatMode.OFFLINE -> "离线模式"
            }
        )
    }
    
    fun setSpeechCallback(callback: (String) -> Unit) {
        speechCallback = callback
    }
    
    fun setPermissionRequestCallback(callback: (String) -> Unit) {
        permissionRequestCallback = callback
    }
    
    fun setConfirmationCallback(callback: ConfirmationCallback?) {
        confirmationCallback = callback
        ConfidenceEvaluator.setConfirmationCallback(callback)
    }
    
    fun hasPendingConfirmation(): Boolean = ConfidenceEvaluator.hasPendingConfirmation()
    
    fun clearPendingConfirmation() = ConfidenceEvaluator.clearPendingConfirmation()
    
    private fun registerDefaultCommands() {
        Log.d("AIEngine", "Register default commands")
        
        commandHandlers["打开应用"] = { appName -> 
            Log.d("AIEngine", "Execute open command: $appName")
            if (appName.isEmpty()) {
                CommandResult(true, false, "请告诉我您想打开哪个应用")
            } else {
                val result = ActionExecutor.openApp(context, appName)
                CommandResult(true, result, if (result) "正在打开$appName" else "无法打开$appName")
            }
        }
        
        commandHandlers["关闭应用"] = { appName ->
            Log.d("AIEngine", "Execute close command: $appName")
            if (appName.isEmpty()) {
                CommandResult(true, false, "请告诉我您想关闭哪个应用")
            } else {
                val result = killApp(context, appName)
                CommandResult(true, result, if (result) "已关闭$appName" else "无法关闭$appName")
            }
        }
        
        commandHandlers["发送短信"] = { input ->
            Log.d("AIEngine", "Execute send SMS command: $input")
            if (!permissionHelper.hasSmsPermission()) {
                PendingCommandManager.setPending("发送短信", input)
                permissionRequestCallback?.invoke("短信")
                CommandResult(true, false, "发送短信需要短信权限", "短信")
            } else {
                val (recipient, message) = parseSmsInput(input)
                
                if (recipient.isEmpty()) {
                    CommandResult(true, false, "请告诉我您想发送给谁")
                } else {
                    val isPhoneNumber = ContactDetector.isPhoneNumber(recipient)
                    
                    if (isPhoneNumber) {
                        val result = ActionExecutor.sendSms(context, recipient, message)
                        val response = if (message.isEmpty()) {
                            if (result) "已打开给${recipient}的短信页面" else "无法打开短信页面"
                        } else {
                            if (result) "短信已准备好，请确认发送" else "短信发送失败"
                        }
                        CommandResult(true, result, response)
                    } else {
                        if (!permissionHelper.hasContactsPermission()) {
                            PendingCommandManager.setPending("发送短信", input)
                            permissionRequestCallback?.invoke("通讯录")
                            CommandResult(true, false, "搜索联系人需要通讯录权限", "通讯录")
                        } else {
                            val contacts = ContactDetector.searchContacts(context, recipient)
                            when {
                                contacts.isEmpty() -> {
                                    CommandResult(true, false, "未找到联系人: $recipient")
                                }
                                contacts.size == 1 -> {
                                    val contact = contacts[0]
                                    val result = ActionExecutor.sendSms(context, contact.phoneNumber, message)
                                    val response = if (message.isEmpty()) {
                                        if (result) "已打开给${contact.name}的短信页面" else "无法打开短信页面"
                                    } else {
                                        if (result) "短信已准备好，请确认发送给${contact.name}" else "短信发送失败"
                                    }
                                    CommandResult(true, result, response)
                                }
                                else -> {
                                    pendingContacts = contacts
                                    pendingContactAction = "SMS"
                                    pendingSmsMessage = message
                                    val names = contacts.take(3).joinToString(", ") { it.name }
                                    CommandResult(true, false, "找到多个联系人：$names，请说姓名或序号", needsConfirmation = true)
                                }
                            }
                        }
                    }
                }
            }
        }
        
        commandHandlers["拨打电话"] = { input ->
            Log.d("AIEngine", "Execute call command: $input")
            if (!permissionHelper.hasCallPermission()) {
                PendingCommandManager.setPending("拨打电话", input)
                permissionRequestCallback?.invoke("电话")
                CommandResult(true, false, "拨打电话需要电话权限", "电话")
            } else if (input.isEmpty()) {
                CommandResult(true, false, "请告诉我您想拨打给谁")
            } else {
                val extractedNumber = ContactDetector.extractPhoneNumber(input)
                val isPhoneNumber = ContactDetector.isPhoneNumber(input)

                if (isPhoneNumber && extractedNumber != null) {
                    Log.d("AIEngine", "识别为电话号码: $extractedNumber")
                    val result = ActionExecutor.makeCall(context, extractedNumber)
                    CommandResult(true, result, if (result) "正在拨打$extractedNumber" else "无法拨打$extractedNumber")
                } else {
                    if (!permissionHelper.hasContactsPermission()) {
                        PendingCommandManager.setPending("拨打电话", input)
                        permissionRequestCallback?.invoke("通讯录")
                        CommandResult(true, false, "搜索联系人需要通讯录权限", "通讯录")
                    } else {
                        val contacts = ContactDetector.searchContacts(context, input)
                        when {
                            contacts.isEmpty() -> {
                                if (extractedNumber != null) {
                                    Log.d("AIEngine", "未找到联系人，但输入包含数字，尝试作为号码拨打: $extractedNumber")
                                    val result = ActionExecutor.makeCall(context, extractedNumber)
                                    CommandResult(true, result, if (result) "正在拨打$extractedNumber" else "无法拨打$extractedNumber")
                                } else {
                                    CommandResult(true, false, "未找到联系人: $input")
                                }
                            }
                            contacts.size == 1 -> {
                                val contact = contacts[0]
                                val result = ActionExecutor.makeCall(context, contact.phoneNumber)
                                CommandResult(true, result, if (result) "正在拨打${contact.name}" else "无法拨打${contact.name}")
                            }
                            else -> {
                                pendingContacts = contacts
                                pendingContactAction = "CALL"
                                val names = contacts.take(3).joinToString(", ") { it.name }
                                CommandResult(true, false, "找到多个联系人：$names，请说姓名或序号", needsConfirmation = true)
                            }
                        }
                    }
                }
            }
        }
        
        commandHandlers["查看应用列表"] = { _ ->
            val apps = ActionExecutor.getInstalledApps(context)
            val sharedPreferences = context.getSharedPreferences("app_list", Context.MODE_PRIVATE)
            val appListString = StringBuilder("已安装应用：\n")
            for (i in 0 until minOf(apps.size, 10)) {
                appListString.append("${apps[i].first}\n")
            }
            sharedPreferences.edit().putString("app_list", appListString.toString()).apply()
            CommandResult(true, true, "共找到${apps.size}个应用")
        }
        
        commandHandlers["停止"] = { _ ->
            CommandResult(true, true, "好的，已停止")
        }
        
        commandHandlers["查询时间"] = { _ ->
            val sdf = SimpleDateFormat("HH:mm", Locale.CHINA)
            CommandResult(true, true, "现在时间是${sdf.format(Date())}")
        }
        
        commandHandlers["查询日期"] = { _ ->
            val sdf = SimpleDateFormat("yyyy年MM月dd日 EEEE", Locale.CHINA)
            CommandResult(true, true, "今天是${sdf.format(Date())}")
        }
        
        commandHandlers["播放音乐"] = { songName ->
            try {
                val musicApps = MusicAppDetector.detectMusicApps(context)
                
                // 检测用户是否明确指定了音乐应用
                val specifiedApp = if (songName.isNotEmpty()) {
                    MusicAppDetector.findAppByName(songName, musicApps)
                } else null
                
                when {
                    musicApps.isEmpty() -> {
                        CommandResult(true, false, "未找到音乐应用，请先安装音乐应用")
                    }
                    specifiedApp != null -> {
                        // 明确指定了应用，直接打开并播放
                        MusicAppDetector.openMusicApp(context, specifiedApp.packageName)
                        MusicAppDetector.autoPlayMusic(context)
                        CommandResult(true, true, "正在打开${specifiedApp.appName}并播放音乐")
                    }
                    musicApps.size == 1 -> {
                        // 只有一个应用，直接打开
                        val app = musicApps[0]
                        MusicAppDetector.openMusicApp(context, app.packageName)
                        MusicAppDetector.autoPlayMusic(context)
                        CommandResult(true, true, "正在打开${app.appName}并播放音乐")
                    }
                    else -> {
                        // 多个应用，询问用户选择
                        val message = MusicAppDetector.buildMusicAppSelectionMessage(musicApps)
                        pendingMusicApps = musicApps
                        CommandResult(true, false, message, needsConfirmation = true)
                    }
                }
            } catch (e: Exception) {
                CommandResult(true, false, "播放音乐失败: ${e.message}")
            }
        }
        
        commandHandlers["搜索"] = { query ->
            if (query.isEmpty()) {
                CommandResult(true, false, "请告诉我搜索内容")
            } else {
                try {
                    val intent = AndroidIntent(AndroidIntent.ACTION_VIEW)
                    intent.data = Uri.parse("https://www.baidu.com/s?wd=${Uri.encode(query)}")
                    intent.addFlags(AndroidIntent.FLAG_ACTIVITY_NEW_TASK)
                    if (intent.resolveActivity(context.packageManager) != null) {
                        context.startActivity(intent)
                        CommandResult(true, true, "正在搜索$query")
                    } else {
                        CommandResult(true, false, "找不到浏览器")
                    }
                } catch (e: Exception) {
                    CommandResult(true, false, "搜索失败")
                }
            }
        }
        
        commandHandlers["拍照"] = { _ ->
            if (!permissionHelper.hasCameraPermission()) {
                PendingCommandManager.setPending("拍照", "")
                permissionRequestCallback?.invoke("相机")
                CommandResult(true, false, "需要相机权限", "相机")
            } else {
                try {
                    val intent = AndroidIntent(MediaStore.ACTION_IMAGE_CAPTURE)
                    intent.addFlags(AndroidIntent.FLAG_ACTIVITY_NEW_TASK)
                    if (intent.resolveActivity(context.packageManager) != null) {
                        context.startActivity(intent)
                        CommandResult(true, true, "正在打开相机")
                    } else {
                        CommandResult(true, false, "找不到相机")
                    }
                } catch (e: Exception) {
                    CommandResult(true, false, "打开相机失败")
                }
            }
        }
        
        commandHandlers["调节音量"] = { direction ->
            try {
                val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
                when (direction) {
                    "up" -> {
                        audioManager.adjustVolume(AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI)
                        CommandResult(true, true, "音量已调大")
                    }
                    "down" -> {
                        audioManager.adjustVolume(AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI)
                        CommandResult(true, true, "音量已调小")
                    }
                    "mute" -> {
                        audioManager.adjustVolume(AudioManager.ADJUST_MUTE, AudioManager.FLAG_SHOW_UI)
                        CommandResult(true, true, "已静音")
                    }
                    else -> CommandResult(true, true, "当前音量${audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)}")
                }
            } catch (e: Exception) {
                CommandResult(true, false, "调节音量失败")
            }
        }
        
        commandHandlers["调节亮度"] = { direction ->
            Log.d("AIEngine", "调节亮度命令执行, direction: $direction, hasPermission: ${permissionHelper.hasWriteSettingsPermission()}")
            if (!permissionHelper.hasWriteSettingsPermission()) {
                Log.w("AIEngine", "没有 WRITE_SETTINGS 权限，请求权限")
                PendingCommandManager.setPending("调节亮度", direction)
                permissionRequestCallback?.invoke("设置")
                CommandResult(true, false, "需要设置权限来调节亮度，请在设置中授权", "设置")
            } else {
                try {
                    val current = Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS)
                    val actualDirection = direction.ifEmpty { "up" }
                    val newBrightness = when (actualDirection) {
                        "up" -> (current + 30).coerceIn(0, 255)
                        "down" -> (current - 30).coerceIn(1, 255)
                        else -> current
                    }
                    Log.d("AIEngine", "亮度调节: 当前=$current, 方向=$actualDirection, 新值=$newBrightness")
                    
                    Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
                    Log.d("AIEngine", "已关闭自动亮度模式")
                    
                    val success = Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, newBrightness)
                    Log.d("AIEngine", "写入亮度设置结果: $success")
                    
                    val message = when (actualDirection) {
                        "up" -> "亮度已调高"
                        "down" -> "亮度已调低"
                        else -> "亮度未改变"
                    }
                    CommandResult(true, true, message)
                } catch (e: Exception) {
                    Log.e("AIEngine", "调节亮度失败: ${e.message}", e)
                    CommandResult(true, false, "调节亮度失败: ${e.message}")
                }
            }
        }
        
    }
    
    private fun processNLUIntent(intent: NLUIntent): CommandResult? {
        Log.d("AIEngine", "Processing NLU intent: ${intent.name}")
        
        return when (intent.name) {
            "OPEN_APP" -> {
                val appName = intent.slots["app"] ?: ""
                if (appName.isEmpty()) {
                    CommandResult(true, false, "请告诉我您想打开哪个应用")
                } else {
                    val result = ActionExecutor.openApp(context, appName)
                    CommandResult(true, result, if (result) "正在打开$appName" else "无法打开$appName")
                }
            }
            "CLOSE_APP" -> {
                val appName = intent.slots["app"] ?: ""
                if (appName.isEmpty()) {
                    CommandResult(true, false, "请告诉我您想关闭哪个应用")
                } else {
                    val result = killApp(context, appName)
                    CommandResult(true, result, if (result) "已关闭$appName" else "无法关闭$appName")
                }
            }
            "ADJUST_VOLUME" -> {
                val direction = intent.slots["direction"] ?: ""
                commandHandlers["调节音量"]?.invoke(direction)
            }
            "ADJUST_BRIGHTNESS" -> {
                val direction = intent.slots["direction"] ?: ""
                commandHandlers["调节亮度"]?.invoke(direction)
            }
            "QUERY_TIME" -> commandHandlers["查询时间"]?.invoke("")
            "QUERY_DATE" -> commandHandlers["查询日期"]?.invoke("")
            "SEARCH" -> {
                val query = intent.slots["query"] ?: ""
                commandHandlers["搜索"]?.invoke(query)
            }
            "PLAY_MUSIC" -> {
                val song = intent.slots["song"] ?: ""
                commandHandlers["播放音乐"]?.invoke(song)
            }
            "TAKE_PHOTO" -> commandHandlers["拍照"]?.invoke("")
            else -> null
        }
    }
    
    private fun processLLMIntent(intentName: String, slots: Map<String, String>): CommandResult? {
        Log.d("AIEngine", "Processing LLM intent: $intentName, slots: $slots")
        
        return when (intentName) {
            "OPEN_APP" -> {
                val appName = slots["app"] ?: ""
                if (appName.isEmpty()) {
                    CommandResult(true, false, "请告诉我您想打开哪个应用")
                } else {
                    val result = ActionExecutor.openApp(context, appName)
                    CommandResult(true, result, if (result) "正在打开$appName" else "无法打开$appName")
                }
            }
            "CLOSE_APP" -> {
                val appName = slots["app"] ?: ""
                if (appName.isEmpty()) {
                    CommandResult(true, false, "请告诉我您想关闭哪个应用")
                } else {
                    val result = killApp(context, appName)
                    CommandResult(true, result, if (result) "已关闭$appName" else "无法关闭$appName")
                }
            }
            "ADJUST_VOLUME" -> {
                val direction = slots["direction"] ?: "up"
                commandHandlers["调节音量"]?.invoke(direction)
            }
            "ADJUST_BRIGHTNESS" -> {
                val direction = slots["direction"] ?: "up"
                commandHandlers["调节亮度"]?.invoke(direction)
            }
            "QUERY_TIME" -> commandHandlers["查询时间"]?.invoke("")
            "QUERY_DATE" -> commandHandlers["查询日期"]?.invoke("")
            "SEARCH" -> {
                val query = slots["query"] ?: ""
                commandHandlers["搜索"]?.invoke(query)
            }
            "PLAY_MUSIC" -> {
                val song = slots["song"] ?: ""
                commandHandlers["播放音乐"]?.invoke(song)
            }
            "TAKE_PHOTO" -> commandHandlers["拍照"]?.invoke("")
            "MAKE_CALL" -> {
                val number = slots["number"] ?: ""
                commandHandlers["拨打电话"]?.invoke(number)
            }
            "SEND_SMS" -> {
                val contact = slots["contact"] ?: ""
                commandHandlers["发送短信"]?.invoke(contact)
            }
            else -> null
        }
    }
    
    private fun killApp(context: Context, appName: String): Boolean {
        try {
            val packageManager = context.packageManager
            val launcherIntent = AndroidIntent(AndroidIntent.ACTION_MAIN)
            launcherIntent.addCategory(AndroidIntent.CATEGORY_LAUNCHER)
            val resolveInfoList = packageManager.queryIntentActivities(launcherIntent, 0)
            
            for (resolveInfo in resolveInfoList) {
                val activityLabel = resolveInfo.loadLabel(packageManager).toString()
                val packageName = resolveInfo.activityInfo.packageName
                
                if (activityLabel.equals(appName, ignoreCase = true) || 
                    activityLabel.contains(appName, ignoreCase = true)) {
                    val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
                    activityManager.killBackgroundProcesses(packageName)
                    return true
                }
            }
            return false
        } catch (e: Exception) {
            Log.e("AIEngine", "Kill app error: ${e.message}")
            return false
        }
    }
    
    fun processCommandAsync(command: String, onComplete: (CommandResult) -> Unit) {
        executor.execute {
            val result = processCommandInternal(command)
            mainHandler.post { onComplete(result) }
        }
    }

    fun processCommand(command: String): Pair<Boolean, Boolean> {
        val result = processCommandInternal(command)
        return Pair(result.recognized, result.executed)
    }

    private fun processCommandInternal(command: String): CommandResult {
        Log.d("AIEngine", "Process command: $command")

        val nluIntent = nluEngine.understand(command)
        if (nluIntent != null && nluIntent.confidence > 0.3f) {
            Log.d("AIEngine", "NLU matched: ${nluIntent.name}")
            val result = processNLUIntent(nluIntent)
            if (result != null) {
                return result
            }
        }

        val matchResult = nlMatcher.match(command)
        if (matchResult != null) {
            val (commandName, param) = matchResult
            val handler = commandHandlers[commandName]
            if (handler != null) {
                return handler(param)
            }
        }

        return CommandResult(false, false, "抱歉，我无法识别这个指令")
    }

    fun processCommandWithSpeech(command: String): CommandResult {
        Log.d("AIEngine", "Process command with speech: $command")

        val musicApps = pendingMusicApps
        if (musicApps != null && musicApps.isNotEmpty()) {
            pendingMusicApps = null
            val selectedApp = MusicAppDetector.parseUserSelection(command, musicApps)
            return if (selectedApp != null) {
                MusicAppDetector.openMusicApp(context, selectedApp.packageName)
                MusicAppDetector.autoPlayMusic(context)
                val message = "正在打开${selectedApp.appName}并播放音乐"
                CommandResult(true, true, message)
            } else {
                CommandResult(false, false, "无法识别您选择的应用")
            }
        }

        val contacts = pendingContacts
        if (contacts != null && contacts.isNotEmpty()) {
            pendingContacts = null
            val action = pendingContactAction
            pendingContactAction = null
            val smsMessage = pendingSmsMessage
            pendingSmsMessage = ""
            
            val selectedContact = parseUserContactSelection(command, contacts)
            return if (selectedContact != null) {
                when (action) {
                    "SMS" -> {
                        val result = ActionExecutor.sendSms(context, selectedContact.phoneNumber, smsMessage)
                        val message = if (smsMessage.isEmpty()) {
                            if (result) "已打开给${selectedContact.name}的短信页面" else "无法打开短信页面"
                        } else {
                            if (result) "短信已准备好，请确认发送给${selectedContact.name}" else "短信发送失败"
                        }
                        CommandResult(true, result, message)
                    }
                    else -> {
                        val result = ActionExecutor.makeCall(context, selectedContact.phoneNumber)
                        val message = if (result) "正在拨打${selectedContact.name}" else "无法拨打${selectedContact.name}"
                        CommandResult(true, result, message)
                    }
                }
            } else {
                CommandResult(false, false, "无法识别您选择的联系人")
            }
        }

        if (ConfidenceEvaluator.hasPendingConfirmation()) {
            val action = ConfidenceEvaluator.handleUserResponse(command) { pending ->
                executePendingConfirmation(pending)
            }
            
            return when (action) {
                is ConfirmationAction.Executed -> {
                    CommandResult(true, action.success, action.message ?: "执行完成")
                }
                is ConfirmationAction.Denied -> {
                    CommandResult(false, false, action.message)
                }
                is ConfirmationAction.InvalidResponse -> {
                    CommandResult(false, false, "请回答是或否")
                }
                else -> {
                    CommandResult(false, false, "处理失败")
                }
            }
        }

        val chatMode = chatEngine.getCurrentMode()
        val isNetworkAvailable = networkMonitor.isOnline()
        Log.d("AIEngine", "chatMode: $chatMode, isNetworkAvailable: $isNetworkAvailable")

        if ((chatMode == ChatMode.HYBRID || chatMode == ChatMode.ONLINE) && isNetworkAvailable) {
            Log.d("AIEngine", "Using AI-first intent analysis (online)")
            processWithAIIntentAnalysis(command)
            return CommandResult(true, true, "", isChat = true)
        }

        Log.d("AIEngine", "Using offline intent analysis (fallback)")
        val offlineResult = detectAndExecuteCommand(command)
        if (offlineResult != null) {
            Log.d("AIEngine", "Offline command detected: ${offlineResult.speechOutput}")
            saveCommandHistory(command, offlineResult)
            return offlineResult.copy(isChat = false)
        }

        Log.d("AIEngine", "No command detected, entering offline chat mode")
        chatEngine.chat(command)
        return CommandResult(true, true, "", isChat = true)
    }
    
    private fun processWithAIIntentAnalysis(command: String) {
        Log.d("AIEngine", "=== processWithAIIntentAnalysis START === command: $command")
        Log.d("AIEngine", "Calling chatEngine.analyzeIntent()...")
        chatEngine.analyzeIntent(command) { analysisResult ->
            Log.d("AIEngine", "=== AI intent analysis result === isCommand=${analysisResult.isCommand}, intent=${analysisResult.intentName}, slots=${analysisResult.slots}")
            
            if (analysisResult.isCommand && analysisResult.intentName != null) {
                Log.d("AIEngine", "AI detected command: ${analysisResult.intentName}, processing...")
                val cmdResult = processIntentFromAnalysis(analysisResult.intentName!!, analysisResult.slots)
                if (cmdResult != null) {
                    Log.d("AIEngine", "Command executed: ${cmdResult.speechOutput}")
                    saveCommandHistory(command, cmdResult)
                    ChatMessageManager.addAssistantMessage(cmdResult.speechOutput ?: "好的")
                    speechCallback?.invoke(cmdResult.speechOutput ?: "好的")
                    return@analyzeIntent
                }
            }
            
            Log.d("AIEngine", "AI determined this is not a command, trying offline command detection")
            val offlineResult = detectAndExecuteCommand(command)
            if (offlineResult != null) {
                Log.d("AIEngine", "Offline command detected: ${offlineResult.speechOutput}")
                saveCommandHistory(command, offlineResult)
                ChatMessageManager.addAssistantMessage(offlineResult.speechOutput ?: "好的")
                speechCallback?.invoke(offlineResult.speechOutput ?: "好的")
                return@analyzeIntent
            }
            
            Log.d("AIEngine", "No command detected, entering chat mode")
            chatEngine.chat(command)
        }
    }
    
    private fun detectAndExecuteCommand(command: String): CommandResult? {
        val nluIntent = nluEngine.understand(command)
        if (nluIntent != null && nluIntent.confidence > 0.5f) {
            Log.d("AIEngine", "NLU detected command: ${nluIntent.name}, confidence: ${nluIntent.confidence}")
            val result = processNLUIntent(nluIntent)
            if (result != null) return result
        }

        val matchResult = nlMatcher.match(command)
        if (matchResult != null) {
            val (commandName, param) = matchResult
            val handler = commandHandlers[commandName]
            if (handler != null) {
                return handler(param)
            }
        }

        return null
    }
    
    private fun saveCommandHistory(userInput: String, result: CommandResult) {
        val intentName = detectIntentName(userInput)
        val slots = detectSlots(userInput)
        
        executor.execute {
            try {
                val database = AppDatabase.getInstance(context)
                kotlinx.coroutines.runBlocking {
                    database.commandHistoryDao().insertHistory(
                        CommandHistoryEntity(
                            userInput = userInput,
                            intentName = intentName,
                            slots = slots,
                            executionResult = result.executed,
                            responseMessage = result.speechOutput ?: ""
                        )
                    )
                }
                Log.d("AIEngine", "Command history saved: $intentName")
            } catch (e: Exception) {
                Log.e("AIEngine", "Failed to save command history: ${e.message}")
            }
        }
    }
    
    private fun detectIntentName(input: String): String {
        val nluIntent = nluEngine.understand(input)
        if (nluIntent != null) return nluIntent.name
        
        val matchResult = nlMatcher.match(input)
        if (matchResult != null) return matchResult.first
        
        return "UNKNOWN"
    }
    
    private fun detectSlots(input: String): String {
        val nluIntent = nluEngine.understand(input)
        if (nluIntent != null && nluIntent.slots.isNotEmpty()) {
            return nluIntent.slots.entries.joinToString(";") { "${it.key}=${it.value}" }
        }
        return ""
    }
    
    private fun processIntentFromAnalysis(intentName: String, slots: Map<String, String>): CommandResult? {
        Log.d("AIEngine", "Processing intent from analysis: $intentName, slots: $slots")
        
        return when (intentName) {
            "OPEN_APP" -> {
                val appName = slots["app"] ?: ""
                if (appName.isEmpty()) {
                    CommandResult(true, false, "请告诉我您想打开哪个应用")
                } else {
                    val result = ActionExecutor.openApp(context, appName)
                    val message = if (result) "正在打开$appName" else "无法打开$appName"
                    CommandResult(true, result, message)
                }
            }
            "CLOSE_APP" -> {
                val appName = slots["app"] ?: ""
                if (appName.isEmpty()) {
                    CommandResult(true, false, "请告诉我您想关闭哪个应用")
                } else {
                    val result = killApp(context, appName)
                    val message = if (result) "已关闭$appName" else "无法关闭$appName"
                    CommandResult(true, result, message)
                }
            }
            "ADJUST_VOLUME" -> {
                val direction = slots["direction"] ?: ""
                commandHandlers["调节音量"]?.invoke(direction)
            }
            "ADJUST_BRIGHTNESS" -> {
                val direction = slots["direction"] ?: ""
                commandHandlers["调节亮度"]?.invoke(direction)
            }
            "QUERY_TIME" -> {
                commandHandlers["查询时间"]?.invoke("")
            }
            "QUERY_DATE" -> {
                commandHandlers["查询日期"]?.invoke("")
            }
            "SEARCH" -> {
                val query = slots["query"] ?: ""
                commandHandlers["搜索"]?.invoke(query)
            }
            "PLAY_MUSIC" -> {
                val song = slots["song"] ?: slots["app"] ?: ""
                commandHandlers["播放音乐"]?.invoke(song)
            }
            "TAKE_PHOTO" -> {
                commandHandlers["拍照"]?.invoke("")
            }
            "MAKE_CALL" -> {
                val number = slots["number"] ?: ""
                commandHandlers["拨打电话"]?.invoke(number)
            }
            "SEND_SMS" -> {
                val contact = slots["contact"] ?: ""
                commandHandlers["发送短信"]?.invoke(contact)
            }
            else -> null
        }
    }
    
    private fun executePendingConfirmation(pending: PendingConfirmation): ConfirmationResult {
        val commandName = translateIntentToCommand(pending.intentName)
        val param = pending.slots["app"] ?: pending.slots["param"] ?: 
                    pending.slots["direction"] ?: pending.slots["query"] ?: ""
        
        val handler = commandHandlers[commandName]
        return if (handler != null) {
            val result = handler(param)
            ConfirmationResult(result.recognized, result.executed, result.speechOutput)
        } else {
            ConfirmationResult(false, false, "无法执行该命令")
        }
    }
    
    private fun parseUserContactSelection(response: String, contacts: List<ContactDetector.Contact>): ContactDetector.Contact? {
        val lowerResponse = response.lowercase()
        
        for (contact in contacts) {
            if (lowerResponse.contains(contact.name.lowercase())) {
                return contact
            }
        }

        val firstKeywords = listOf("第一个", "第一个联系人", "1", "一")
        if (firstKeywords.any { lowerResponse.contains(it) } && contacts.isNotEmpty()) {
            return contacts[0]
        }

        val secondKeywords = listOf("第二个", "2", "二")
        if (secondKeywords.any { lowerResponse.contains(it) } && contacts.size > 1) {
            return contacts[1]
        }

        val thirdKeywords = listOf("第三个", "3", "三")
        if (thirdKeywords.any { lowerResponse.contains(it) } && contacts.size > 2) {
            return contacts[2]
        }

        if (contacts.size == 1) {
            return contacts[0]
        }

        return null
    }
    
    private fun parseSmsInput(input: String): Pair<String, String> {
        if (input.isEmpty()) return Pair("", "")
        
        val keywords = listOf("说", "内容是", "发", "告诉")
        var recipient = input
        var message = ""
        
        for (keyword in keywords) {
            if (input.contains(keyword)) {
                val parts = input.split(keyword, limit = 2)
                if (parts.size == 2) {
                    recipient = parts[0].trim()
                    message = parts[1].trim()
                    break
                }
            }
        }
        
        recipient = recipient
            .replace("给", "")
            .replace("发短信", "")
            .replace("发消息", "")
            .replace("发信息", "")
            .replace("短信", "")
            .replace("消息", "")
            .replace("信息", "")
            .trim()
        
        val suffixes = listOf("吧", "呀", "啊", "呢", "哦", "嘛", "哈", "呗", "啦", "噢")
        for (suffix in suffixes) {
            if (recipient.endsWith(suffix) && recipient.length > 1) {
                recipient = recipient.dropLast(1)
                break
            }
        }
        
        Log.d("AIEngine", "parseSmsInput: input=$input, recipient=$recipient, message=$message")
        return Pair(recipient.trim(), message.trim())
    }
    
    private fun translateIntentToCommand(intentName: String): String {
        return when (intentName) {
            "OPEN_APP", "da kai ying yong" -> "打开应用"
            "CLOSE_APP", "guan bi ying yong" -> "关闭应用"
            "ADJUST_VOLUME", "tiao jie yin liang" -> "调节音量"
            "ADJUST_BRIGHTNESS", "tiao jie liang du" -> "调节亮度"
            "SEND_SMS", "fa song duan xin" -> "发送短信"
            "MAKE_CALL", "bo da dian hua" -> "拨打电话"
            "SEARCH", "sou suo" -> "搜索"
            "PLAY_MUSIC", "bo fang yin yue" -> "播放音乐"
            "TAKE_PHOTO", "pai zhao" -> "拍照"
            "GREETING", "wen hou" -> "问候"
            "HELP", "bang zhu" -> "帮助"
            else -> intentName
        }
    }
    
    fun processCommandWithSpeechAsync(command: String, onComplete: (CommandResult) -> Unit) {
        val result = processCommandWithSpeech(command)
        onComplete(result)
    }

    fun registerCommand(keyword: String, handler: (String) -> CommandResult) {
        commandHandlers[keyword] = handler
    }

    fun getSupportedCommands(): List<String> = commandHandlers.keys.toList()

    fun getCommandKeywords(commandName: String): List<String> = nlMatcher.getCommandKeywords(commandName)

    fun getPermissionHelper(): PermissionHelper = permissionHelper
    
    fun getChatMode(): ChatMode = chatEngine.getCurrentMode()
    
    fun setChatMode(mode: ChatMode) {
        chatEngine.setMode(mode)
    }
    
    fun clearChatHistory() {
        chatEngine.clearHistory()
    }
    
    fun destroy() {
        chatEngine.destroy()
        networkMonitor.destroy()
    }
}
