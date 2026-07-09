package com.example.ai_agent.core.speech

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.example.ai_agent.core.RecognitionState

class EnhancedSystemRecognizer(private val context: Context) {

    companion object {
        private const val TAG = "EnhancedSystemRecognizer"
        const val REQUEST_RECORD_AUDIO_PERMISSION = 200
        const val REQUEST_SPEECH_RECOGNITION = 201
    }

    private var speechRecognizer: SpeechRecognizer? = null
    private var isListening = false
    private var permissionRequestInProgress = false
    private var pendingCallback: ((RecognitionResult) -> Unit)? = null
    private var stateCallback: ((RecognitionState, String) -> Unit)? = null
    private var volumeCallback: ((Float) -> Unit)? = null
    private var partialCallback: ((String) -> Unit)? = null
    private var permissionRequestCallback: (() -> Unit)? = null

    private val handler = Handler(Looper.getMainLooper())
    private val resultProcessor = RecognitionResultProcessor()
    private val config: SpeechConfig = SpeechConfig()

    private var lastPartialResult: String = ""

    init {
        Log.d(TAG, "EnhancedSystemRecognizer 初始化")
    }

    fun setPermissionRequestCallback(callback: () -> Unit) {
        permissionRequestCallback = callback
    }

    private fun checkAudioPermission(): Boolean {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        Log.d(TAG, "录音权限检查: ${if (granted) "已授权" else "未授权"}")
        return granted
    }

    private fun requestAudioPermission() {
        Log.d(TAG, "请求录音权限")
        permissionRequestInProgress = true
        
        permissionRequestCallback?.invoke()
        
        if (context is Activity) {
            ActivityCompat.requestPermissions(
                context,
                arrayOf(Manifest.permission.RECORD_AUDIO),
                REQUEST_RECORD_AUDIO_PERMISSION
            )
        } else {
            Log.d(TAG, "Context 不是 Activity，跳过权限请求，直接检查权限状态")
            val granted = checkAudioPermission()
            onPermissionResult(granted)
        }
    }

    fun onPermissionResult(granted: Boolean) {
        Log.d(TAG, "权限请求结果: ${if (granted) "已授予" else "被拒绝"}")
        permissionRequestInProgress = false
        
        if (granted && pendingCallback != null) {
            handler.postDelayed({
                doStartListening()
            }, 300)
        } else if (!granted) {
            val result = RecognitionResult(
                originalText = "",
                processedText = "",
                confidence = 0f,
                engine = SpeechConfig.EngineType.SYSTEM,
                error = "录音权限被拒绝，请在设置中手动开启"
            )
            pendingCallback?.invoke(result)
            stateCallback?.invoke(RecognitionState.ERROR, "录音权限被拒绝")
            resetState()
        }
    }

    private fun createRecognizer(): Boolean {
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            Log.e(TAG, "系统语音识别不可用")
            return false
        }

        try {
            speechRecognizer?.destroy()
            speechRecognizer = SpeechRecognizer.createSpeechRecognizer(context)
            setupRecognitionListener()
            Log.d(TAG, "SpeechRecognizer 创建成功")
            return true
        } catch (e: Exception) {
            Log.e(TAG, "创建 SpeechRecognizer 失败: ${e.message}")
            return false
        }
    }

    private fun setupRecognitionListener() {
        speechRecognizer?.setRecognitionListener(object : RecognitionListener {

            override fun onReadyForSpeech(params: Bundle?) {
                Log.d(TAG, "onReadyForSpeech - 准备就绪")
                stateCallback?.invoke(RecognitionState.READY, "请说话...")
            }

            override fun onBeginningOfSpeech() {
                Log.d(TAG, "onBeginningOfSpeech - 检测到语音")
                stateCallback?.invoke(RecognitionState.LISTENING, "正在聆听...")
            }

            override fun onRmsChanged(rmsdB: Float) {
                val normalizedVolume = ((rmsdB + 5) / 15f).coerceIn(0f, 1f)
                volumeCallback?.invoke(normalizedVolume)
            }

            override fun onBufferReceived(buffer: ByteArray?) {}

            override fun onEndOfSpeech() {
                Log.d(TAG, "onEndOfSpeech - 语音结束")
                stateCallback?.invoke(RecognitionState.PROCESSING, "识别中...")
            }

            override fun onError(error: Int) {
                handleRecognitionError(error)
            }

            override fun onResults(results: Bundle?) {
                handleRecognitionResults(results)
            }

            override fun onPartialResults(partialResults: Bundle?) {
                val partialMatches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val partialText = partialMatches?.firstOrNull() ?: ""

                if (partialText.isNotEmpty() && partialText != lastPartialResult) {
                    lastPartialResult = partialText
                    partialCallback?.invoke(partialText)
                    stateCallback?.invoke(RecognitionState.PROCESSING, "识别中: $partialText")
                }
            }

            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
    }

    private fun handleRecognitionError(error: Int) {
        val errorMessage = getErrorMessage(error)
        Log.e(TAG, "识别错误: $error - $errorMessage")

        if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
            if (!checkAudioPermission()) {
                stateCallback?.invoke(RecognitionState.ERROR, "正在请求录音权限...")
                requestAudioPermission()
                return
            }
        }

        val result = RecognitionResult(
            originalText = "",
            processedText = "",
            confidence = 0f,
            engine = SpeechConfig.EngineType.SYSTEM,
            error = errorMessage
        )

        pendingCallback?.invoke(result)
        stateCallback?.invoke(RecognitionState.ERROR, errorMessage)
        volumeCallback?.invoke(0f)
        resetState()
    }

    private fun handleRecognitionResults(results: Bundle?) {
        val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
        val confidences = results?.getFloatArray(SpeechRecognizer.CONFIDENCE_SCORES)

        Log.d(TAG, "识别结果: $matches")

        val bestMatch = matches?.firstOrNull()
        val confidence = confidences?.firstOrNull() ?: 0.5f

        if (bestMatch.isNullOrBlank()) {
            val result = RecognitionResult(
                originalText = "",
                processedText = "",
                confidence = 0f,
                engine = SpeechConfig.EngineType.SYSTEM,
                error = "未识别到语音"
            )
            pendingCallback?.invoke(result)
        } else {
            val alternatives = matches.drop(1).take(3)

            val result = resultProcessor.process(
                text = bestMatch,
                confidence = confidence,
                engine = SpeechConfig.EngineType.SYSTEM,
                isPartial = false,
                alternatives = alternatives
            )

            pendingCallback?.invoke(result)
        }

        stateCallback?.invoke(RecognitionState.IDLE, "识别完成")
        volumeCallback?.invoke(0f)
        resetState()
    }

    private fun getErrorMessage(error: Int): String {
        return when (error) {
            SpeechRecognizer.ERROR_NETWORK -> "网络错误"
            SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "网络超时"
            SpeechRecognizer.ERROR_AUDIO -> "音频错误"
            SpeechRecognizer.ERROR_SERVER -> "服务器错误"
            SpeechRecognizer.ERROR_CLIENT -> "客户端错误"
            SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "未检测到语音"
            SpeechRecognizer.ERROR_NO_MATCH -> "无法识别"
            SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "识别器忙碌"
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "权限不足"
            SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED -> "语言不支持"
            SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE -> "语言不可用"
            11 -> "识别器忙碌，请稍后重试"
            else -> "未知错误($error)"
        }
    }

    fun setStateCallback(callback: (RecognitionState, String) -> Unit) {
        stateCallback = callback
    }

    fun setVolumeCallback(callback: (Float) -> Unit) {
        volumeCallback = callback
    }

    fun setPartialCallback(callback: (String) -> Unit) {
        partialCallback = callback
    }

    fun startListening(callback: (RecognitionResult) -> Unit) {
        Log.d(TAG, "startListening 被调用")

        if (!checkAudioPermission()) {
            Log.d(TAG, "没有录音权限，请求权限")
            pendingCallback = callback
            stateCallback?.invoke(RecognitionState.ERROR, "正在请求录音权限...")
            requestAudioPermission()
            return
        }

        if (permissionRequestInProgress) {
            pendingCallback = callback
            return
        }

        pendingCallback = callback
        lastPartialResult = ""
        doStartListening()
    }

    private fun doStartListening() {
        stateCallback?.invoke(RecognitionState.READY, "初始化中...")

        if (!createRecognizer()) {
            val result = RecognitionResult(
                originalText = "",
                processedText = "",
                confidence = 0f,
                engine = SpeechConfig.EngineType.SYSTEM,
                error = "无法创建语音识别器"
            )
            pendingCallback?.invoke(result)
            stateCallback?.invoke(RecognitionState.ERROR, "无法创建语音识别器")
            return
        }

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, config.language)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
        }

        try {
            Log.d(TAG, "开始监听...")
            speechRecognizer?.startListening(intent)
            isListening = true
            Log.d(TAG, "监听已启动")
        } catch (e: Exception) {
            Log.e(TAG, "启动监听失败: ${e.message}")
            
            val result = RecognitionResult(
                originalText = "",
                processedText = "",
                confidence = 0f,
                engine = SpeechConfig.EngineType.SYSTEM,
                error = "启动失败: ${e.message}"
            )
            pendingCallback?.invoke(result)
            stateCallback?.invoke(RecognitionState.ERROR, "启动失败")
        }
    }

    fun stopListening() {
        if (!isListening) return

        Log.d(TAG, "停止监听")
        try {
            speechRecognizer?.stopListening()
        } catch (e: Exception) {
            Log.e(TAG, "停止监听失败: ${e.message}")
        }

        isListening = false
        volumeCallback?.invoke(0f)
        stateCallback?.invoke(RecognitionState.IDLE, "已停止")
    }

    fun cancel() {
        Log.d(TAG, "取消识别")
        try {
            speechRecognizer?.cancel()
        } catch (e: Exception) {
            Log.e(TAG, "取消识别失败: ${e.message}")
        }
        resetState()
        stateCallback?.invoke(RecognitionState.IDLE, "已取消")
    }

    private fun resetState() {
        isListening = false
        pendingCallback = null
        lastPartialResult = ""
    }

    fun isCurrentlyListening(): Boolean = isListening

    fun destroy() {
        Log.d(TAG, "销毁识别器")
        resetState()
        try {
            speechRecognizer?.destroy()
        } catch (e: Exception) {
            Log.e(TAG, "销毁识别器失败: ${e.message}")
        }
        speechRecognizer = null
        stateCallback = null
        volumeCallback = null
        partialCallback = null
        permissionRequestCallback = null
    }
}
