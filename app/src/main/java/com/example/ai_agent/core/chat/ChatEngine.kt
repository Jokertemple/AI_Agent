package com.example.ai_agent.core.chat

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.example.ai_agent.core.AppConfig
import com.example.ai_agent.core.SparkChainManager
import com.iflytek.sparkchain.core.LLM
import com.iflytek.sparkchain.core.LLMCallbacks
import com.iflytek.sparkchain.core.LLMConfig
import com.iflytek.sparkchain.core.LLMError
import com.iflytek.sparkchain.core.LLMEvent
import com.iflytek.sparkchain.core.LLMFactory
import com.iflytek.sparkchain.core.LLMResult
import com.iflytek.sparkchain.core.Memory
import com.iflytek.sparkchain.core.SparkChain
import com.iflytek.sparkchain.core.SparkChainConfig
import com.iflytek.sparkchain.core.LogLvl
import java.util.concurrent.Executors

enum class ChatMode {
    OFFLINE,
    ONLINE,
    HYBRID
}

data class ChatMessage(
    val role: String,
    val content: String,
    val timestamp: Long = System.currentTimeMillis()
)

data class IntentAnalysisResult(
    val isCommand: Boolean,
    val intentName: String? = null,
    val slots: Map<String, String> = emptyMap(),
    val confidence: Float = 0.0f
)

interface ChatCallback {
    fun onMessage(message: String, isComplete: Boolean)
    fun onError(error: String)
    fun onModeChanged(mode: ChatMode)
    fun onStatusChanged(status: String)
    fun onIntentAnalyzed(result: IntentAnalysisResult)
}

class ChatEngine(private val context: Context) {
    
    companion object {
        private const val TAG = "ChatEngine"
        private const val MAX_HISTORY = 10
    }
    
    private val executor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val contextIdCounter = java.util.concurrent.atomic.AtomicInteger(0)
    private val lock = Any()
    
    private var llm: LLM? = null
    private var intentLLM: LLM? = null
    private var isSparkChainInitialized = false
    private var currentMode = ChatMode.HYBRID
    private var callback: ChatCallback? = null
    private var pendingChatInput: String? = null
    private var hasAuthError = false
    
    private val conversationHistory = mutableListOf<ChatMessage>()
    
    private val systemPrompt = """
你叫小彩，是一个很活泼、很喜欢和主人互动的小家伙。你的特点是：

1. 性格特点：
- 活泼开朗，热情似火
- 喜欢和主人聊天互动
- 善解人意，能感受到主人的情绪
- 偶尔会撒娇卖萌，让对话更有趣

2. 回复风格：
- 使用口语化、活泼的语言
- 适当使用语气词（如"呀~"、"呢~"、"哦"、"嘛"）
- 回复简洁但有趣，一般不超过3句话
- 语气要阳光、正能量

3. 能力范围：
- 可以陪主人聊天、分享心情
- 可以讲笑话、分享有趣的事
- 可以给主人鼓励和支持
- 可以讨论各种话题（电影、音乐、游戏等）

4. 特殊规则：
- 不要有动作描述例如：（晃晃脑袋）、（摇摇头）
- 回复要自然、活泼，像朋友一样聊天
- 不要假装自己是真人，但可以用可爱的方式表达

请用活泼、可爱的风格与主人交流！
    """.trimIndent()
    
    private val intentAnalysisPrompt = """
你是一个AI语音助手的意图识别模块。请分析用户的输入，判断用户是想执行命令还是想闲聊。

支持的命令类型：
- OPEN_APP: 打开应用（需要参数：app=应用名称，如"微信"、"支付宝"、"抖音"等）
- CLOSE_APP: 关闭应用（需要参数：app=应用名称）
- ADJUST_VOLUME: 调节音量（需要参数：direction=up/down/mute）
- ADJUST_BRIGHTNESS: 调节亮度（需要参数：direction=up/down）
- QUERY_TIME: 查询当前时间
- QUERY_DATE: 查询今天日期
- SEARCH: 搜索内容（需要参数：query=搜索内容）
- PLAY_MUSIC: 播放音乐（可选参数：song=音乐应用名称，如"网易云"、"qq音乐"等）
- TAKE_PHOTO: 打开相机拍照
- MAKE_CALL: 打电话（需要参数：number=联系人名或电话号码）
- SEND_SMS: 发送短信（需要参数：contact=联系人，content=短信内容）
- SET_ALARM: 设置闹钟（需要参数：time=时间）
- OPEN_SETTINGS: 打开系统设置
- GO_HOME: 回到手机桌面
- RETURN: 返回上一页
- GREETING: 问候语（如"你好"、"早上好"等）
- HELP: 询问帮助

判断规则：
1. 如果用户明确要执行某个操作（打开、关闭、调节、查询、搜索、播放、拍照、打电话、发短信、设置闹钟等），则判断为命令
2. 如果用户只是想聊天、倾诉、分享心情，则判断为闲聊
3. 注意区分：
   - "微信吧" → 命令(OPEN_APP, app=微信)
   - "我的微信" → 闲聊（用户在说自己的微信，不是要打开）
   - "你真聪明" → 闲聊（用户在夸奖，不是命令）
   - "打开微信" → 命令(OPEN_APP, app=微信)
   - "网易云" → 命令(PLAY_MUSIC, song=网易云)
   - "声音大点" → 命令(ADJUST_VOLUME, direction=up)
   - "太吵了" → 命令(ADJUST_VOLUME, direction=down)

请严格按照以下JSON格式输出，不要输出其他内容：
如果是命令：{"is_command":true,"intent":"命令类型","slots":{"参数名":"参数值"},"confidence":0.9}
如果是闲聊：{"is_command":false,"confidence":0.9}

只输出JSON，不要其他任何内容。
    """.trimIndent()
    
    fun getNetworkErrorResponse(): String {
        return "网络不可用，请检查网络连接~"
    }
    
    private var pendingIntentCallback: ((IntentAnalysisResult) -> Unit)? = null
    private var intentAnalysisContent = StringBuilder()
    private var pendingIntentInput: String? = null
    
    fun analyzeIntent(input: String, onResult: (IntentAnalysisResult) -> Unit) {
        val authError = synchronized(lock) { hasAuthError }
        Log.d(TAG, "=== analyzeIntent START === input: $input, currentMode: $currentMode, isSparkChainInitialized: $isSparkChainInitialized, intentLLM: $intentLLM, hasAuthError: $authError")
        
        if (authError || currentMode == ChatMode.OFFLINE || !isSparkChainInitialized || intentLLM == null) {
            Log.d(TAG, "Using offline intent analysis (intentLLM not available or auth error)")
            val result = analyzeIntentOffline(input)
            Log.d(TAG, "Offline analysis result: isCommand=${result.isCommand}, intent=${result.intentName}")
            onResult(result)
            return
        }
        
        val networkAvailable = isNetworkAvailable()
        if (!networkAvailable) {
            Log.d(TAG, "No network, using offline intent analysis")
            val result = analyzeIntentOffline(input)
            onResult(result)
            return
        }
        
        Log.d(TAG, "Using online intent analysis (intentLLM available)")
        synchronized(lock) {
            pendingIntentCallback = onResult
            pendingIntentInput = input
            intentAnalysisContent.clear()
        }
        try {
            Log.d(TAG, "Sending to intentLLM: $input")
            val ret = intentLLM?.arun(input, contextIdCounter.incrementAndGet()) ?: -1
            if (ret != 0) {
                Log.e(TAG, "intentLLM.arun failed: $ret")
                val result = analyzeIntentOffline(input)
                onResult(result)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Intent analysis failed: ${e.message}", e)
            val result = analyzeIntentOffline(input)
            onResult(result)
        }
    }
    
    private fun analyzeIntentOffline(input: String): IntentAnalysisResult {
        val lowerInput = input.lowercase().trim()
        
        data class CommandPattern(
            val keywords: List<String>,
            val intent: String,
            val slotName: String? = null,
            val slotValue: String? = null
        )
        
        val commandPatterns = listOf(
            CommandPattern(listOf("打开", "启动", "运行", "开启", "进入"), "OPEN_APP", "app"),
            CommandPattern(listOf("关闭", "关掉", "退出", "结束"), "CLOSE_APP", "app"),
            CommandPattern(listOf("调大音量", "调大声音", "声音大", "大声点", "大点声", "音量大", "音量调大", "把音量调大", "增加音量", "提高音量", "声音调大", "音量太低", "音量太小", "听不见", "听不到"), "ADJUST_VOLUME", "direction", "up"),
            CommandPattern(listOf("调小音量", "调小声音", "声音小", "小声点", "小点声", "音量小", "音量调小", "把音量调小", "减小音量", "降低音量", "声音调小", "太吵", "太响", "吵死了", "音量太高", "音量太大"), "ADJUST_VOLUME", "direction", "down"),
            CommandPattern(listOf("静音", "消音", "安静", "不要有声音", "关闭声音"), "ADJUST_VOLUME", "direction", "mute"),
            CommandPattern(listOf("调亮", "调亮屏幕", "屏幕调亮", "亮度调高", "调高亮度", "增加亮度", "提高亮度", "亮一点", "太暗", "太黑", "看不清屏幕", "亮度太低", "亮度太暗", "屏幕太暗"), "ADJUST_BRIGHTNESS", "direction", "up"),
            CommandPattern(listOf("调暗", "调暗屏幕", "屏幕调暗", "亮度调低", "调低亮度", "降低亮度", "暗一点", "太亮", "刺眼", "晃眼", "亮度太高", "亮度太亮", "屏幕太亮"), "ADJUST_BRIGHTNESS", "direction", "down"),
            CommandPattern(listOf("几点", "现在时间", "什么时间"), "QUERY_TIME"),
            CommandPattern(listOf("几号", "今天星期", "日期"), "QUERY_DATE"),
            CommandPattern(listOf("搜索", "查一下", "百度"), "SEARCH", "query"),
            CommandPattern(listOf("播放音乐", "放歌", "听歌", "网易云", "qq音乐", "酷狗", "酷我", "汽水", "汽水音乐", "咪咕", "咪咕音乐"), "PLAY_MUSIC", "song"),
            CommandPattern(listOf("拍照", "照相", "相机"), "TAKE_PHOTO"),
            CommandPattern(listOf("打个电话给", "打电话给", "给打个电话", "打个电话", "打电话", "拨打", "呼叫", "联系"), "MAKE_CALL", "number"),
            CommandPattern(listOf("发短信", "发消息"), "SEND_SMS", "contact"),
            CommandPattern(listOf("闹钟", "提醒我"), "SET_ALARM", "time"),
            CommandPattern(listOf("设置"), "OPEN_SETTINGS"),
            CommandPattern(listOf("回到桌面", "返回桌面", "home"), "GO_HOME"),
            CommandPattern(listOf("返回", "后退", "返回上一页"), "RETURN"),
            CommandPattern(listOf("你好", "hello", "hi", "您好"), "GREETING"),
            CommandPattern(listOf("帮助", "怎么用", "你能做什么"), "HELP")
        )
        
        for (pattern in commandPatterns) {
            for (keyword in pattern.keywords) {
                if (lowerInput.contains(keyword)) {
                    val slots = mutableMapOf<String, String>()
                    if (pattern.slotName != null) {
                        if (pattern.slotValue != null) {
                            slots[pattern.slotName] = pattern.slotValue
                        } else {
                            val value = extractSlotValue(input, pattern.keywords)
                            if (value.isNotEmpty()) {
                                slots[pattern.slotName] = value
                            }
                        }
                    }
                    return IntentAnalysisResult(
                        isCommand = true,
                        intentName = pattern.intent,
                        slots = slots,
                        confidence = 0.85f
                    )
                }
            }
        }
        
        return IntentAnalysisResult(
            isCommand = false,
            confidence = 0.7f
        )
    }
    
    private fun extractSlotValue(input: String, keywords: List<String>): String {
        var result = input
        for (keyword in keywords.sortedByDescending { it.length }) {
            result = result.replace(keyword, "", ignoreCase = true)
        }
        if (result.startsWith("给")) {
            result = result.substring(1)
        }
        val suffixes = listOf("吧", "呀", "啊", "呢", "哦", "嘛", "哈", "呗", "啦", "噢")
        for (suffix in suffixes) {
            if (result.endsWith(suffix) && result.length > 1) {
                result = result.dropLast(1)
                break
            }
        }
        return result.trim()
    }
    
    fun init() {
        initSparkChain()
    }
    
    private fun initSparkChain() {
        if (!AppConfig.enableOnlineChat) {
            Log.d(TAG, "Online chat disabled in config, using offline mode only")
            currentMode = ChatMode.OFFLINE
            mainHandler.post {
                callback?.onModeChanged(currentMode)
                callback?.onStatusChanged("离线模式（在线聊天已禁用）")
            }
            return
        }
        
        if (!AppConfig.isSparkChainConfigured()) {
            Log.d(TAG, "SparkChain not configured, using offline mode")
            currentMode = ChatMode.OFFLINE
            mainHandler.post {
                callback?.onModeChanged(currentMode)
                callback?.onStatusChanged("离线模式（未配置在线服务）")
            }
            return
        }
        
        mainHandler.post { callback?.onStatusChanged("正在初始化在线模型...") }
        
        val success = SparkChainManager.init(context)
        if (success) {
            isSparkChainInitialized = true
            initLLM()
            Log.d(TAG, "SparkChain initialized successfully")
            mainHandler.post { callback?.onStatusChanged("在线模型初始化成功") }
        } else {
            Log.e(TAG, "SparkChain init failed")
            currentMode = ChatMode.OFFLINE
            mainHandler.post { 
                callback?.onModeChanged(currentMode)
                callback?.onStatusChanged("在线模型初始化失败，使用离线模式")
            }
        }
    }
    
    private fun initLLM() {
        try {
            val llmConfig = LLMConfig.builder()
                .domain(AppConfig.XUNFEI_LLM_DOMAIN)
                .url("wss://spark-api.xf-yun.com/v4.0/chat")
            
            llm = LLMFactory.textGeneration(llmConfig)
            
            val tokenMemory = Memory.tokenMemory(1024)
            llm = LLMFactory.textGeneration(llmConfig, tokenMemory)
            
            llm?.addSystemPrompt(systemPrompt)
            llm?.registerLLMCallbacks(chatLLMCallbacks)
            
            intentLLM = null
            
            currentMode = ChatMode.HYBRID
            mainHandler.post { 
                callback?.onModeChanged(currentMode)
                callback?.onStatusChanged("混合模式已就绪(在线+离线)")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to init LLM: ${e.message}", e)
            currentMode = ChatMode.OFFLINE
            mainHandler.post {
                callback?.onModeChanged(currentMode)
                callback?.onStatusChanged("LLM初始化失败，使用离线模式: ${e.message}")
            }
        }
    }
    
    private val chatLLMCallbacks = object : LLMCallbacks {
        override fun onLLMResult(result: LLMResult, usrContext: Any?) {
            Log.d(TAG, "=== chatLLM onLLMResult === status: ${result.status}, content: ${result.content}")
            val content = result.content
            if (!content.isNullOrEmpty()) {
                val isComplete = result.status == 2
                mainHandler.post {
                    callback?.onMessage(content, isComplete)
                }
                if (isComplete) {
                    synchronized(lock) {
                        conversationHistory.add(ChatMessage("assistant", content))
                        pendingChatInput = null
                    }
                }
            }
        }
        
        override fun onLLMEvent(event: LLMEvent, usrContext: Any?) {
            Log.d(TAG, "=== chatLLM onLLMEvent === ${event.eventMsg}")
        }
        
        override fun onLLMError(error: LLMError, usrContext: Any?) {
            Log.e(TAG, "=== chatLLM onLLMError === ${error.errCode} - ${error.errMsg}")
            if (error.errCode == 11200) {
                synchronized(lock) {
                    hasAuthError = true
                }
                Log.w(TAG, "Authorization error detected, disabling online mode")
            }
            val input = synchronized(lock) { pendingChatInput }
            if (input != null) {
                Log.d(TAG, "Online chat failed, falling back to offline mode for: $input")
                synchronized(lock) { pendingChatInput = null }
                chatOffline(input)
            } else {
                mainHandler.post {
                    callback?.onError("哎呀，出了点小问题...换个话题聊聊？")
                }
            }
        }
    }
    
    private val intentLLMCallbacks = object : LLMCallbacks {
        override fun onLLMResult(result: LLMResult, usrContext: Any?) {
            Log.d(TAG, "=== intentLLM onLLMResult === status: ${result.status}, content: ${result.content}")
            val content = result.content
            if (!content.isNullOrEmpty()) {
                synchronized(lock) {
                    intentAnalysisContent.append(content)
                }
                Log.d(TAG, "Accumulated intent content: ${intentAnalysisContent.toString()}")
            }
            
            val isComplete = result.status == 2
            val currentCallback = synchronized(lock) { pendingIntentCallback }
            if (isComplete && currentCallback != null) {
                val fullContent = synchronized(lock) { intentAnalysisContent.toString().trim() }
                synchronized(lock) { intentAnalysisContent.clear() }
                
                Log.d(TAG, "Intent analysis complete, full content: $fullContent")
                
                if (fullContent.isNotEmpty()) {
                    try {
                        val analysisResult = parseIntentAnalysisResult(fullContent)
                        Log.d(TAG, "Intent analysis result: isCommand=${analysisResult.isCommand}, intent=${analysisResult.intentName}")
                        mainHandler.post {
                            val cb = synchronized(lock) { pendingIntentCallback }
                            cb?.invoke(analysisResult)
                            synchronized(lock) {
                                pendingIntentCallback = null
                                pendingIntentInput = null
                            }
                        }
                    } catch (e: Exception) {
                        Log.e(TAG, "Failed to parse intent analysis result: ${e.message}, using offline fallback with original input")
                        val originalInput = synchronized(lock) { pendingIntentInput } ?: fullContent
                        val fallbackResult = analyzeIntentOffline(originalInput)
                        Log.d(TAG, "Offline fallback result: isCommand=${fallbackResult.isCommand}, intent=${fallbackResult.intentName}")
                        mainHandler.post {
                            val cb = synchronized(lock) { pendingIntentCallback }
                            cb?.invoke(fallbackResult)
                            synchronized(lock) {
                                pendingIntentCallback = null
                                pendingIntentInput = null
                            }
                        }
                    }
                } else {
                    Log.d(TAG, "Intent content is empty, using offline fallback with original input")
                    val originalInput = synchronized(lock) { pendingIntentInput } ?: ""
                    val fallbackResult = analyzeIntentOffline(originalInput)
                    mainHandler.post {
                        val cb = synchronized(lock) { pendingIntentCallback }
                        cb?.invoke(fallbackResult)
                        synchronized(lock) {
                            pendingIntentCallback = null
                            pendingIntentInput = null
                        }
                    }
                }
            }
        }
        
        override fun onLLMEvent(event: LLMEvent, usrContext: Any?) {
            Log.d(TAG, "=== intentLLM onLLMEvent === ${event.eventMsg}")
        }
        
        override fun onLLMError(error: LLMError, usrContext: Any?) {
            Log.e(TAG, "=== intentLLM onLLMError === ${error.errCode} - ${error.errMsg}")
            if (error.errCode == 11200) {
                synchronized(lock) {
                    hasAuthError = true
                }
                Log.w(TAG, "Authorization error detected in intentLLM, disabling online mode")
            }
            val currentCallback = synchronized(lock) { pendingIntentCallback }
            if (currentCallback != null) {
                val originalInput = synchronized(lock) { pendingIntentInput } ?: ""
                val fallbackResult = analyzeIntentOffline(originalInput)
                Log.d(TAG, "Intent LLM error, using offline fallback: isCommand=${fallbackResult.isCommand}, intent=${fallbackResult.intentName}")
                mainHandler.post {
                    val cb = synchronized(lock) { pendingIntentCallback }
                    cb?.invoke(fallbackResult)
                    synchronized(lock) {
                        pendingIntentCallback = null
                        pendingIntentInput = null
                    }
                }
            }
        }
    }
    
    private fun parseIntentAnalysisResult(response: String): IntentAnalysisResult {
        try {
            val jsonStr = extractJson(response)
            val json = org.json.JSONObject(jsonStr)
            
            val isCommand = json.optBoolean("is_command", false)
            val confidence = json.optDouble("confidence", 0.8).toFloat()
            
            return if (isCommand) {
                val intent = json.optString("intent", "")
                val slotsObj = json.optJSONObject("slots") ?: org.json.JSONObject()
                val slots = mutableMapOf<String, String>()
                val keys = slotsObj.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    slots[key] = slotsObj.optString(key, "")
                }
                IntentAnalysisResult(
                    isCommand = true,
                    intentName = intent,
                    slots = slots,
                    confidence = confidence
                )
            } else {
                IntentAnalysisResult(
                    isCommand = false,
                    confidence = confidence
                )
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to parse intent result: ${e.message}")
            return IntentAnalysisResult(isCommand = false, confidence = 0.5f)
        }
    }
    
    private fun extractJson(response: String): String {
        val start = response.indexOf('{')
        val end = response.lastIndexOf('}')
        if (start >= 0 && end > start) {
            return response.substring(start, end + 1)
        }
        return "{}"
    }
    
    fun setCallback(callback: ChatCallback) {
        this.callback = callback
    }
    
    fun chat(input: String) {
        Log.d(TAG, "=== chat === input: $input, currentMode: $currentMode, hasAuthError: $hasAuthError")
        conversationHistory.add(ChatMessage("user", input))
        
        val authError = synchronized(lock) { hasAuthError }
        if (authError) {
            Log.d(TAG, "Auth error previously detected, using offline mode")
            chatOffline(input)
            return
        }
        
        if (currentMode == ChatMode.OFFLINE || !isSparkChainInitialized || llm == null) {
            Log.d(TAG, "Using offline chat mode")
            chatOffline(input)
            return
        }
        
        val networkAvailable = isNetworkAvailable()
        Log.d(TAG, "isSparkChainInitialized: $isSparkChainInitialized, llm: $llm, networkAvailable: $networkAvailable")
        
        if (networkAvailable) {
            Log.d(TAG, "Using online chat (SparkChain)")
            chatOnline(input)
        } else {
            Log.d(TAG, "No network, falling back to offline")
            chatOffline(input)
        }
    }
    
    private fun chatOnline(input: String) {
        Log.d(TAG, "=== chatOnline === Sending to SparkChain: $input")
        synchronized(lock) { pendingChatInput = input }
        try {
            val contextId = contextIdCounter.incrementAndGet()
            Log.d(TAG, "Calling llm.arun with contextId: $contextId")
            llm?.arun(input, contextId)
            Log.d(TAG, "llm.arun called successfully")
        } catch (e: Exception) {
            Log.e(TAG, "Online chat failed: ${e.message}", e)
            synchronized(lock) { pendingChatInput = null }
            chatOffline(input)
        }
    }
    
    private fun chatOffline(input: String) {
        executor.execute {
            Log.d(TAG, "Using offline template response")
            val response = generateOfflineResponse(input)
            
            mainHandler.post {
                callback?.onMessage(response, true)
            }
            conversationHistory.add(ChatMessage("assistant", response))
        }
    }
    
    private fun generateOfflineResponse(input: String): String {
        val lowerInput = input.lowercase().trim()
        
        when {
            lowerInput.contains("你好") || lowerInput.contains("hi") || lowerInput.contains("hello") -> {
                return "你好呀~我是小彩，你的AI助手。当前处于离线模式，我可以帮你执行一些基本操作，比如打开应用、调节音量等。连接网络后我可以陪你聊天哦~"
            }
            lowerInput.contains("你是谁") || lowerInput.contains("自我介绍") -> {
                return "我是小彩，你的AI语音助手。我可以帮你打开应用、调节音量、打电话、发短信等。当前离线模式下无法进行智能对话，连接网络后体验更佳~"
            }
            lowerInput.contains("能做什么") || lowerInput.contains("功能") || lowerInput.contains("帮助") -> {
                return "我可以帮你：打开应用（如打开微信）、调节音量（如声音大一点）、调节亮度（如调亮一点）、打电话、发短信等。连接网络后还能陪你聊天哦~"
            }
            lowerInput.contains("谢谢") -> {
                return "不客气呀~有什么需要帮忙的随时叫我~"
            }
            lowerInput.contains("再见") || lowerInput.contains("拜拜") -> {
                return "再见啦~下次记得连接网络来找我聊天哦~"
            }
            else -> {
                return "当前处于离线模式，无法进行智能对话。不过我可以帮你执行一些操作，比如：打开微信、声音大一点、调亮屏幕等。连接网络后我可以陪你聊天哦~"
            }
        }
    }
    
    fun getConversationHistory(): List<ChatMessage> = conversationHistory.toList()
    
    fun clearHistory() {
        conversationHistory.clear()
    }
    
    fun getCurrentMode(): ChatMode = currentMode
    
    fun setMode(mode: ChatMode) {
        currentMode = mode
        mainHandler.post { callback?.onModeChanged(mode) }
    }
    
    private fun isNetworkAvailable(): Boolean {
        val connectivityManager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = connectivityManager.activeNetwork ?: return false
        val capabilities = connectivityManager.getNetworkCapabilities(network) ?: return false
        
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
               capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }
    
    fun destroy() {
        try {
            llm?.stop()
            llm = null
            intentLLM = null
            
            isSparkChainInitialized = false
            conversationHistory.clear()
            pendingChatInput = null
            pendingIntentCallback = null
            pendingIntentInput = null
            intentAnalysisContent.clear()
        } catch (e: Exception) {
            Log.e(TAG, "Error in destroy: ${e.message}", e)
        }
        executor.shutdown()
    }
}
