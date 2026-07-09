package com.example.ai_agent.core

import android.content.Context
import android.util.Log
import com.example.ai_agent.core.speech.SpeechConfig
import com.example.ai_agent.core.speech.UnifiedSpeechRecognizer

enum class RecognitionEngine {
    SPARKCHAIN,
    SYSTEM
}

class DualSpeechRecognizer(private val context: Context) {

    companion object {
        private const val TAG = "DualSpeechRecognizer"
        private var isInitialized = false
        private var appId = ""
        private var apiKey = ""
        private var apiSecret = ""
        private var debugCallback: ((String) -> Unit)? = null

        fun setDebugCallback(callback: (String) -> Unit) {
            debugCallback = callback
        }

        private fun debugLog(message: String) {
            Log.d(TAG, message)
            debugCallback?.invoke(message)
        }

        fun init(context: Context, appId: String, apiKey: String = "", apiSecret: String = ""): Boolean {
            if (appId.isEmpty()) return false
            
            if (isInitialized) {
                debugLog("已初始化，跳过")
                return true
            }
            
            this.appId = appId
            this.apiKey = apiKey
            this.apiSecret = apiSecret
            debugLog("Starting UnifiedSpeechRecognizer init: appId=$appId")

            isInitialized = UnifiedSpeechRecognizer.init(context, appId, apiKey, apiSecret)
            
            if (isInitialized) {
                debugLog("UnifiedSpeechRecognizer initialized successfully!")
            } else {
                debugLog("UnifiedSpeechRecognizer init failed")
            }
            
            return isInitialized
        }

        fun isAvailable(): Boolean = isInitialized
    }

    private var unifiedRecognizer: UnifiedSpeechRecognizer? = null
    private var stateCallback: ((RecognitionState, String) -> Unit)? = null
    private var volumeCallback: ((Float) -> Unit)? = null
    private var partialCallback: ((String) -> Unit)? = null
    private var permissionRequestCallback: (() -> Unit)? = null
    private var isListening = false
    private var currentEngine: RecognitionEngine = RecognitionEngine.SYSTEM

    init {
        debugLog("=== DualSpeechRecognizer 初始化 ===")
        unifiedRecognizer = UnifiedSpeechRecognizer(context)
        
        unifiedRecognizer?.setStateCallback { state, message ->
            stateCallback?.invoke(state, message)
        }
        
        unifiedRecognizer?.setVolumeCallback { volume ->
            volumeCallback?.invoke(volume)
        }
        
        unifiedRecognizer?.setDebugCallback { message ->
            debugLog(message)
        }

        unifiedRecognizer?.setPermissionRequestCallback {
            debugLog("请求录音权限")
            permissionRequestCallback?.invoke()
        }
    }

    fun setStateCallback(callback: (RecognitionState, String) -> Unit) {
        stateCallback = callback
        unifiedRecognizer?.setStateCallback(callback)
    }

    fun setVolumeCallback(callback: (Float) -> Unit) {
        volumeCallback = callback
        unifiedRecognizer?.setVolumeCallback(callback)
    }

    fun setPartialCallback(callback: (String) -> Unit) {
        partialCallback = callback
        unifiedRecognizer?.setPartialCallback(callback)
    }

    fun setPermissionRequestCallback(callback: () -> Unit) {
        permissionRequestCallback = callback
    }

    fun onPermissionResult(granted: Boolean) {
        debugLog("权限请求结果: ${if (granted) "已授予" else "被拒绝"}")
        unifiedRecognizer?.onPermissionResult(granted)
    }

    fun canStartRecognition(): Pair<Boolean, String> {
        return unifiedRecognizer?.canStartRecognition() ?: Pair(false, "识别器未初始化")
    }

    fun startListening(callback: (String) -> Unit) {
        if (isListening) {
            debugLog("已经在监听中，先停止")
            stopListening()
            Thread.sleep(100)
        }

        isListening = true
        debugLog("开始语音识别")

        unifiedRecognizer?.startListening { text ->
            isListening = false
            callback(text)
        }
    }

    fun stopListening() {
        isListening = false
        unifiedRecognizer?.stopListening()
        stateCallback?.invoke(RecognitionState.IDLE, "已停止")
    }

    fun cancel() {
        isListening = false
        unifiedRecognizer?.cancel()
        stateCallback?.invoke(RecognitionState.IDLE, "已取消")
    }

    fun isCurrentlyListening(): Boolean = isListening

    fun getCurrentEngine(): RecognitionEngine {
        val engineType = unifiedRecognizer?.getCurrentEngine() ?: SpeechConfig.EngineType.SYSTEM
        return when (engineType) {
            SpeechConfig.EngineType.SPARKCHAIN_ONLINE -> RecognitionEngine.SPARKCHAIN
            SpeechConfig.EngineType.SYSTEM -> RecognitionEngine.SYSTEM
        }
    }

    fun destroy() {
        isListening = false
        unifiedRecognizer?.destroy()
        unifiedRecognizer = null
    }
}
