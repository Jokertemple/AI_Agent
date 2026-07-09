package com.example.ai_agent.core

import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import java.util.*

enum class TTSEngine {
    XUNFEI,
    SYSTEM,
    AUTO
}

enum class TTSState {
    IDLE,
    SPEAKING,
    ERROR
}

class DualTTSManager(private val context: Context) {
    
    companion object {
        private const val TAG = "DualTTSManager"
        
        private var isInitialized = false
        
        fun init(context: Context, appId: String): Boolean {
            if (appId.isEmpty()) {
                Log.w(TAG, "APPID is empty, skip Xunfei TTS init")
                return false
            }
            
            return try {
                val utilityClass = Class.forName("com.iflytek.cloud.SpeechUtility")
                val createMethod = utilityClass.getMethod("createUtility", Context::class.java, String::class.java)
                createMethod.invoke(null, context, "appid=$appId")
                isInitialized = true
                Log.d(TAG, "Xunfei TTS initialized successfully")
                true
            } catch (e: ClassNotFoundException) {
                Log.w(TAG, "Xunfei SDK not found, using system TTS")
                false
            } catch (e: Exception) {
                Log.e(TAG, "Xunfei TTS init failed: ${e.message}")
                false
            }
        }
        
        fun isAvailable(): Boolean {
            return try {
                Class.forName("com.iflytek.cloud.SpeechSynthesizer")
                true
            } catch (e: ClassNotFoundException) {
                false
            }
        }
    }
    
    private var systemTTS: TextToSpeech? = null
    private var xunfeiSynthesizer: Any? = null
    private var networkMonitor: NetworkMonitor? = null
    
    private var stateCallback: ((TTSState, String) -> Unit)? = null
    private var currentEngine: TTSEngine = TTSEngine.SYSTEM
    
    init {
        try {
            initSystemTTS()
            networkMonitor = NetworkMonitor(context)
            
            if (isInitialized && isAvailable()) {
                initXunfeiSynthesizer()
            } else {
                Log.d(TAG, "Using system TTS only")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Init error: ${e.message}")
        }
    }
    
    private fun initSystemTTS() {
        systemTTS = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                systemTTS?.language = Locale.CHINESE
                setupSystemTTSListener()
                Log.d(TAG, "System TTS initialized")
            } else {
                Log.e(TAG, "System TTS init failed")
            }
        }
    }
    
    private fun setupSystemTTSListener() {
        systemTTS?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                stateCallback?.invoke(TTSState.SPEAKING, "Speaking...")
            }
            
            override fun onDone(utteranceId: String?) {
                stateCallback?.invoke(TTSState.IDLE, "Done")
            }
            
            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                stateCallback?.invoke(TTSState.ERROR, "Error")
            }
            
            override fun onError(utteranceId: String?, errorCode: Int) {
                stateCallback?.invoke(TTSState.ERROR, "Error: $errorCode")
            }
        })
    }
    
    private fun initXunfeiSynthesizer() {
        try {
            val synthClass = Class.forName("com.iflytek.cloud.SpeechSynthesizer")
            val createMethod = synthClass.getMethod("createSynthesizer", Context::class.java, Any::class.java)
            
            xunfeiSynthesizer = createMethod.invoke(null, context, null)
            
            xunfeiSynthesizer?.let { synth ->
                val setParamMethod = synth.javaClass.getMethod("setParameter", String::class.java, String::class.java)
                setParamMethod.invoke(synth, "voice_name", "xiaoyan")
                setParamMethod.invoke(synth, "speed", "50")
                setParamMethod.invoke(synth, "volume", "80")
                setParamMethod.invoke(synth, "pitch", "50")
            }
            
            Log.d(TAG, "Xunfei synthesizer initialized")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to init Xunfei synthesizer: ${e.message}")
            xunfeiSynthesizer = null
        }
    }
    
    fun setStateCallback(callback: (TTSState, String) -> Unit) {
        stateCallback = callback
    }
    
    fun speak(text: String) {
        if (text.isEmpty()) return
        
        val engine = selectEngine()
        currentEngine = engine
        Log.d(TAG, "Speaking with engine: $engine")
        
        try {
            when (engine) {
                TTSEngine.XUNFEI -> {
                    if (xunfeiSynthesizer != null) {
                        speakWithXunfei(text)
                    } else {
                        speakWithSystem(text)
                    }
                }
                TTSEngine.SYSTEM, TTSEngine.AUTO -> speakWithSystem(text)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Speak error: ${e.message}")
            speakWithSystem(text)
        }
    }
    
    private fun selectEngine(): TTSEngine {
        val networkStatus = networkMonitor?.getCurrentStatus()
        
        return when {
            xunfeiSynthesizer != null && networkStatus != NetworkStatus.DISCONNECTED -> TTSEngine.XUNFEI
            else -> TTSEngine.SYSTEM
        }
    }
    
    private fun speakWithXunfei(text: String) {
        try {
            val startSpeakingMethod = xunfeiSynthesizer?.javaClass?.getMethod(
                "startSpeaking", String::class.java, Any::class.java
            )
            startSpeakingMethod?.invoke(xunfeiSynthesizer, text, null)
            stateCallback?.invoke(TTSState.SPEAKING, "Speaking...")
        } catch (e: Exception) {
            Log.e(TAG, "Xunfei speak failed: ${e.message}")
            speakWithSystem(text)
        }
    }
    
    private fun speakWithSystem(text: String) {
        currentEngine = TTSEngine.SYSTEM
        val params = Bundle()
        params.putString(TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID, UUID.randomUUID().toString())
        systemTTS?.speak(text, TextToSpeech.QUEUE_ADD, params, null)
    }
    
    fun stop() {
        try {
            systemTTS?.stop()
            
            xunfeiSynthesizer?.javaClass?.getMethod("stopSpeaking")?.invoke(xunfeiSynthesizer)
        } catch (e: Exception) {
            Log.e(TAG, "Stop error: ${e.message}")
        }
        
        stateCallback?.invoke(TTSState.IDLE, "Stopped")
    }
    
    fun isSpeaking(): Boolean {
        if (systemTTS?.isSpeaking == true) return true
        
        return try {
            val isSpeakingMethod = xunfeiSynthesizer?.javaClass?.getMethod("isSpeaking")
            isSpeakingMethod?.invoke(xunfeiSynthesizer) as? Boolean ?: false
        } catch (e: Exception) {
            false
        }
    }
    
    fun getCurrentEngine(): TTSEngine = currentEngine
    
    fun destroy() {
        Log.d(TAG, "Destroy dual TTS")
        try {
            systemTTS?.stop()
            systemTTS?.shutdown()
            
            networkMonitor?.destroy()
            
            xunfeiSynthesizer?.javaClass?.getMethod("destroy")?.invoke(xunfeiSynthesizer)
        } catch (e: Exception) {
            Log.e(TAG, "Destroy error: ${e.message}")
        }
        
        systemTTS = null
        xunfeiSynthesizer = null
        networkMonitor = null
    }
}
