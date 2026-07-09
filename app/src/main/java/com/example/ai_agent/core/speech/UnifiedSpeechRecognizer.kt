package com.example.ai_agent.core.speech

import android.content.Context
import com.example.ai_agent.core.RecognitionState

class UnifiedSpeechRecognizer(private val context: Context) {

    companion object {
        private var isInitialized = false
        private var appId = ""
        private var apiKey = ""
        private var apiSecret = ""

        fun init(
            context: Context,
            appId: String,
            apiKey: String = "",
            apiSecret: String = ""
        ): Boolean {
            if (isInitialized) {
                return true
            }
            
            this.appId = appId
            this.apiKey = apiKey
            this.apiSecret = apiSecret

            val result = SpeechRecognitionManager.init(context, appId, apiKey, apiSecret)
            isInitialized = result

            return result
        }

        fun isAvailable(): Boolean = isInitialized
    }

    private val manager = SpeechRecognitionManager(context)
    private val wakeWordDetector = WakeWordDetector(context)

    private var legacyCallback: ((String) -> Unit)? = null
    private var legacyStateCallback: ((RecognitionState, String) -> Unit)? = null
    private var legacyVolumeCallback: ((Float) -> Unit)? = null
    private var partialCallback: ((String) -> Unit)? = null
    private var permissionRequestCallback: (() -> Unit)? = null

    init {
        manager.setStateCallback { state, message ->
            legacyStateCallback?.invoke(state, message)
        }

        manager.setVolumeCallback { volume ->
            legacyVolumeCallback?.invoke(volume)
        }

        manager.setPartialCallback { partialText ->
            partialCallback?.invoke(partialText)
            legacyStateCallback?.invoke(RecognitionState.PROCESSING, "识别中: $partialText")
        }

        manager.setPermissionRequestCallback {
            permissionRequestCallback?.invoke()
        }

        wakeWordDetector.setWakeWordCallback {
            legacyStateCallback?.invoke(RecognitionState.READY, "检测到唤醒词")
            startListening { text ->
                legacyCallback?.invoke(text)
            }
        }
    }

    fun setPermissionRequestCallback(callback: () -> Unit) {
        permissionRequestCallback = callback
    }

    fun onPermissionResult(granted: Boolean) {
        manager.onPermissionResult(granted)
    }

    fun setStateCallback(callback: (RecognitionState, String) -> Unit) {
        legacyStateCallback = callback
        manager.setStateCallback(callback)
    }

    fun setVolumeCallback(callback: (Float) -> Unit) {
        legacyVolumeCallback = callback
        manager.setVolumeCallback(callback)
    }

    fun setPartialCallback(callback: (String) -> Unit) {
        partialCallback = callback
    }

    fun setDebugCallback(callback: (String) -> Unit) {
        manager.setDebugLogCallback(callback)
    }

    fun canStartRecognition(): Pair<Boolean, String> {
        return manager.canStartRecognition()
    }

    fun startListening(callback: (String) -> Unit) {
        legacyCallback = callback

        manager.startListening { result ->
            if (result.isValid) {
                callback(result.processedText)
            } else if (result.error != null) {
                legacyStateCallback?.invoke(RecognitionState.ERROR, result.error)
            }
        }
    }

    fun startListeningWithResult(callback: (RecognitionResult) -> Unit) {
        manager.startListening(callback)
    }

    fun stopListening() {
        manager.stopListening()
    }

    fun cancel() {
        manager.cancel()
    }

    fun isCurrentlyListening(): Boolean = manager.isCurrentlyListening()

    fun getCurrentEngine(): SpeechConfig.EngineType = manager.getCurrentEngine()

    fun getNetworkStatus() = manager.getNetworkStatus()

    fun isOnline(): Boolean = manager.isOnline()

    fun setConfig(config: SpeechConfig) {
        manager.setConfig(config)
    }

    fun enableWakeWordDetection(enabled: Boolean): Boolean {
        return if (enabled) {
            wakeWordDetector.startDetection()
        } else {
            wakeWordDetector.stopDetection()
            true
        }
    }

    fun setWakeWords(words: Set<String>) {
        wakeWordDetector.setWakeWords(words)
    }

    fun addWakeWord(word: String) {
        wakeWordDetector.addWakeWord(word)
    }

    fun setWakeWordSensitivity(sensitivity: Float) {
        wakeWordDetector.setSensitivity(sensitivity)
    }

    fun destroy() {
        manager.destroy()
        wakeWordDetector.release()
        legacyCallback = null
        legacyStateCallback = null
        legacyVolumeCallback = null
    }
}
