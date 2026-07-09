package com.example.ai_agent.core.speech

import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.example.ai_agent.core.NetworkMonitor
import com.example.ai_agent.core.NetworkStatus
import com.example.ai_agent.core.RecognitionState
import com.example.ai_agent.core.SparkChainManager
import java.util.concurrent.atomic.AtomicBoolean

class SpeechRecognitionManager(private val context: Context) {

    companion object {
        private const val TAG = "SpeechRecognitionManager"
        private const val SAMPLE_RATE = 16000

        private var isSparkChainInitialized = false
        private var appId = ""
        private var apiKey = ""
        private var apiSecret = ""

        fun init(
            context: Context,
            appId: String,
            apiKey: String = "",
            apiSecret: String = ""
        ): Boolean {
            this.appId = appId
            this.apiKey = apiKey
            this.apiSecret = apiSecret

            if (isSparkChainInitialized) {
                Log.d(TAG, "SparkChain 已初始化，跳过")
                return true
            }

            var success = true

            if (appId.isNotEmpty() && apiKey.isNotEmpty() && apiSecret.isNotEmpty()) {
                isSparkChainInitialized = SparkChainManager.init(context)
                if (!isSparkChainInitialized) {
                    Log.w(TAG, "SparkChain 初始化失败")
                    success = false
                }
            }

            return success
        }

        fun isOnlineRecognitionAvailable(): Boolean {
            return try {
                Class.forName("com.iflytek.sparkchain.core.asr.ASR")
                isSparkChainInitialized
            } catch (e: Exception) {
                false
            }
        }
    }

    private val networkMonitor = NetworkMonitor(context)
    private val resultProcessor = RecognitionResultProcessor()
    private val systemRecognizer = EnhancedSystemRecognizer(context)
    private val handler = Handler(Looper.getMainLooper())

    private var sparkchainAsr: Any? = null
    private var audioRecord: AudioRecord? = null
    private var recordingThread: Thread? = null
    private var isRecording = AtomicBoolean(false)

    private var config: SpeechConfig = SpeechConfig()
    private var isListening = AtomicBoolean(false)
    private var currentEngine: SpeechConfig.EngineType = SpeechConfig.EngineType.SYSTEM

    private var resultCallback: ((RecognitionResult) -> Unit)? = null
    private var stateCallback: ((RecognitionState, String) -> Unit)? = null
    private var volumeCallback: ((Float) -> Unit)? = null
    private var partialCallback: ((String) -> Unit)? = null
    private var permissionRequestCallback: (() -> Unit)? = null
    private var networkStatusCallback: ((NetworkStatus) -> Unit)? = null

    private var debugLogCallback: ((String) -> Unit)? = null

    init {
        Log.d(TAG, "=== SpeechRecognitionManager 初始化 ===")

        systemRecognizer.setStateCallback { state, message ->
            stateCallback?.invoke(state, message)
        }
        systemRecognizer.setVolumeCallback { volume ->
            volumeCallback?.invoke(volume)
        }
        systemRecognizer.setPartialCallback { partial ->
            partialCallback?.invoke(partial)
        }
        systemRecognizer.setPermissionRequestCallback {
            permissionRequestCallback?.invoke()
        }

        networkMonitor.addStatusListener { status, _ ->
            Log.d(TAG, "网络状态变化: $status")
            handler.post {
                networkStatusCallback?.invoke(status)
            }
        }
    }

    fun setConfig(newConfig: SpeechConfig) {
        config = newConfig
    }

    fun setDebugLogCallback(callback: (String) -> Unit) {
        debugLogCallback = callback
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

    fun setPermissionRequestCallback(callback: () -> Unit) {
        permissionRequestCallback = callback
    }

    fun setNetworkStatusCallback(callback: (NetworkStatus) -> Unit) {
        networkStatusCallback = callback
    }

    fun onPermissionResult(granted: Boolean) {
        debugLog("权限请求结果: ${if (granted) "已授予" else "被拒绝"}")
        systemRecognizer.onPermissionResult(granted)
    }

    fun canStartRecognition(): Pair<Boolean, String> {
        val networkStatus = networkMonitor.getCurrentStatus()
        
        return when {
            networkStatus == NetworkStatus.DISCONNECTED -> {
                Pair(false, "当前网络已断开，无法进行语音识别")
            }
            else -> {
                Pair(true, "")
            }
        }
    }

    fun startListening(callback: (RecognitionResult) -> Unit) {
        if (isListening.get()) {
            debugLog("已经在监听中，先停止")
            stopListening()
            Thread.sleep(100)
        }

        resultCallback = callback
        val engine = selectEngine()
        currentEngine = engine
        debugLog("选择引擎: $engine")

        isListening.set(true)

        when (engine) {
            SpeechConfig.EngineType.SPARKCHAIN_ONLINE -> {
                if (!startSparkChainRecognition()) {
                    fallbackToSystemEngine()
                }
            }
            SpeechConfig.EngineType.SYSTEM -> {
                startSystemRecognition()
            }
        }
    }

    private fun selectEngine(): SpeechConfig.EngineType {
        val networkStatus = networkMonitor.getCurrentStatus()
        debugLog("网络状态: $networkStatus")

        if (isOnlineRecognitionAvailable() && networkStatus != NetworkStatus.DISCONNECTED) {
            return SpeechConfig.EngineType.SPARKCHAIN_ONLINE
        }

        return SpeechConfig.EngineType.SYSTEM
    }

    private fun startSparkChainRecognition(): Boolean {
        if (!isOnlineRecognitionAvailable()) {
            debugLog("在线识别不可用")
            return false
        }

        return try {
            val asrClass = Class.forName("com.iflytek.sparkchain.core.asr.ASR")
            val constructor = asrClass.getConstructor()
            sparkchainAsr = constructor.newInstance()

            val asr = sparkchainAsr ?: return false
            stateCallback?.invoke(RecognitionState.READY, "正在初始化在线识别...")

            setupSparkChainCallbacks(asr)

            asrClass.getMethod("language", String::class.java).invoke(asr, "zh_cn")
            asrClass.getMethod("domain", String::class.java).invoke(asr, "iat")
            asrClass.getMethod("accent", String::class.java).invoke(asr, "mandarin")
            asrClass.getMethod("vinfo", Boolean::class.java).invoke(asr, true)
            asrClass.getMethod("dwa", String::class.java).invoke(asr, "wpgs")

            debugLog("ASR参数设置完成，准备启动")

            val startMethod = asrClass.methods.find { 
                it.name == "start" && it.parameterTypes.size == 1 && it.parameterTypes[0] == Object::class.java 
            }
            val startResult = startMethod?.invoke(asr, System.currentTimeMillis().toString()) as? Int ?: -1

            if (startResult == 0) {
                debugLog("在线识别启动成功，开始录音...")
                stateCallback?.invoke(RecognitionState.LISTENING, "在线识别中...")
                
                startAudioRecordingAndWrite(asr)
                return true
            } else {
                debugLog("在线识别启动失败: $startResult")
                return false
            }
        } catch (e: Exception) {
            debugLog("在线识别异常: ${e.message}")
            e.printStackTrace()
            false
        }
    }

    private fun startAudioRecordingAndWrite(asr: Any) {
        try {
            debugLog("开始创建 AudioRecord...")
            
            val bufferSize = AudioRecord.getMinBufferSize(
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )

            audioRecord = AudioRecord(
                MediaRecorder.AudioSource.VOICE_RECOGNITION,
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                bufferSize * 2
            )

            if (audioRecord?.state != AudioRecord.STATE_INITIALIZED) {
                debugLog("AudioRecord 初始化失败，state=${audioRecord?.state}，尝试使用 MIC 音源")
                audioRecord?.release()
                audioRecord = null
                
                audioRecord = AudioRecord(
                    MediaRecorder.AudioSource.MIC,
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    bufferSize * 2
                )
                
                if (audioRecord?.state != AudioRecord.STATE_INITIALIZED) {
                    debugLog("AudioRecord 使用 MIC 也失败")
                    audioRecord?.release()
                    audioRecord = null
                    return
                }
            }

            debugLog("AudioRecord 创建成功，开始录音...")
            audioRecord?.startRecording()
            
            val recordingState = audioRecord?.recordingState ?: -1
            debugLog("AudioRecord 录音状态: $recordingState (1=RECORDSTATE_RECORDING)")
            
            if (recordingState != AudioRecord.RECORDSTATE_RECORDING) {
                debugLog("AudioRecord 未进入录音状态")
                audioRecord?.release()
                audioRecord = null
                return
            }
            
            isRecording.set(true)

            recordingThread = Thread {
                android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_URGENT_AUDIO)
                val buffer = ByteArray(bufferSize)
                val asrClass = asr.javaClass
                val writeMethod = asrClass.getMethod("write", ByteArray::class.java)

                debugLog("录音线程开始运行")
                var totalRead = 0
                var zeroReadCount = 0
                
                while (isRecording.get()) {
                    val readCount = audioRecord?.read(buffer, 0, bufferSize) ?: -1
                    if (readCount > 0) {
                        totalRead += readCount
                        
                        var sumSquares = 0.0
                        var nonZeroSamples = 0
                        for (i in 0 until readCount - 1 step 2) {
                            val sample = ((buffer[i].toInt() and 0xFF) or (buffer[i + 1].toInt() shl 8)).toShort()
                            sumSquares += sample.toDouble() * sample.toDouble()
                            if (sample != 0.toShort()) nonZeroSamples++
                        }
                        
                        if (nonZeroSamples < readCount / 4) {
                            zeroReadCount++
                            if (zeroReadCount < 3) {
                                debugLog("警告: 检测到静音数据 ($zeroReadCount 次)")
                            }
                        } else {
                            zeroReadCount = 0
                        }
                        
                        val dataToSend = buffer.copyOf(readCount)
                        writeMethod.invoke(asr, dataToSend)

                        val rms = kotlin.math.sqrt(sumSquares / (readCount / 2))
                        val volume = (rms / 32767.0).coerceIn(0.0, 1.0).toFloat()
                        handler.post { volumeCallback?.invoke(volume) }
                    } else {
                        debugLog("录音读取失败: readCount=$readCount")
                    }
                }
                
                debugLog("录音线程结束，总共读取 $totalRead 字节")
            }.apply {
                name = "SparkChainAudioThread-${System.currentTimeMillis()}"
                start()
            }

            debugLog("录音线程已启动: ${recordingThread?.name}")
        } catch (e: Exception) {
            debugLog("启动录音失败: ${e.message}")
            e.printStackTrace()
        }
    }

    private fun stopAudioRecording() {
        isRecording.set(false)

        try {
            recordingThread?.join(1000)
        } catch (e: Exception) {
            Log.w(TAG, "等待录音线程结束失败: ${e.message}")
        }
        recordingThread = null

        try {
            audioRecord?.stop()
        } catch (e: Exception) {
            Log.w(TAG, "停止 AudioRecord 失败: ${e.message}")
        }
        try {
            audioRecord?.release()
        } catch (e: Exception) {
            Log.w(TAG, "释放 AudioRecord 失败: ${e.message}")
        }
        audioRecord = null
    }

    private fun setupSparkChainCallbacks(asr: Any) {
        try {
            val asrClass = asr.javaClass
            val callbacksClass = Class.forName("com.iflytek.sparkchain.core.asr.AsrCallbacks")

            val listener = java.lang.reflect.Proxy.newProxyInstance(
                callbacksClass.classLoader,
                arrayOf(callbacksClass)
            ) { _, method, args ->
                debugLog("收到回调: ${method.name}")

                when (method.name) {
                    "onResult" -> {
                        try {
                            if (args == null || args.isEmpty()) {
                                debugLog("onResult 参数为空")
                                return@newProxyInstance null
                            }

                            val resultObj = args[0]
                            val status = resultObj?.javaClass?.getMethod("getStatus")
                                ?.invoke(resultObj) as? Int ?: -1
                            val bestText = resultObj?.javaClass?.getMethod("getBestMatchText")
                                ?.invoke(resultObj) as? String ?: ""

                            debugLog("识别结果: '$bestText', status: $status")

                            if (bestText.isNotEmpty()) {
                                val result = resultProcessor.process(
                                    text = bestText,
                                    confidence = 1.0f,
                                    engine = SpeechConfig.EngineType.SPARKCHAIN_ONLINE
                                )
                                
                                if (status == 2) {
                                    debugLog("最终结果: ${result.processedText}")
                                    resultCallback?.invoke(result)
                                    stopAudioRecording()
                                    isListening.set(false)
                                    stateCallback?.invoke(RecognitionState.IDLE, "识别完成")
                                } else {
                                    debugLog("中间结果: ${result.processedText}")
                                    partialCallback?.invoke(result.processedText)
                                }
                            }
                        } catch (e: Exception) {
                            debugLog("处理结果异常: ${e.message}")
                        }
                    }
                    "onError" -> {
                        try {
                            if (args != null && args.isNotEmpty()) {
                                val errorObj = args[0]
                                val code = errorObj?.javaClass?.getMethod("getCode")?.invoke(errorObj) as? Int ?: -1
                                val msg = errorObj?.javaClass?.getMethod("getErrMsg")?.invoke(errorObj) as? String ?: "未知错误"
                                debugLog("识别错误: code=$code, msg=$msg")
                            }
                        } catch (e: Exception) {
                            debugLog("解析错误异常: ${e.message}")
                        }
                        stopAudioRecording()
                        isListening.set(false)
                        stateCallback?.invoke(RecognitionState.ERROR, "识别错误")
                    }
                    "onBeginOfSpeech" -> {
                        debugLog("检测到语音开始")
                        stateCallback?.invoke(RecognitionState.LISTENING, "正在聆听...")
                    }
                    "onEndOfSpeech" -> {
                        debugLog("语音结束")
                        stateCallback?.invoke(RecognitionState.PROCESSING, "识别中...")
                    }
                }
                null
            }

            asrClass.getMethod("registerCallbacks", callbacksClass).invoke(asr, listener)
            debugLog("回调注册成功")
        } catch (e: Exception) {
            debugLog("设置回调异常: ${e.message}")
            e.printStackTrace()
        }
    }

    private fun startSystemRecognition() {
        debugLog("启动系统识别器")
        currentEngine = SpeechConfig.EngineType.SYSTEM

        systemRecognizer.startListening { result ->
            resultCallback?.invoke(result)
            isListening.set(false)
        }
    }

    private fun fallbackToSystemEngine() {
        debugLog("在线识别失败，回退到系统识别器")
        isListening.set(false)
        currentEngine = SpeechConfig.EngineType.SYSTEM

        handler.post {
            startSystemRecognition()
        }
    }

    fun stopListening() {
        debugLog("停止监听")
        isListening.set(false)

        stopAudioRecording()
        try {
            sparkchainAsr?.javaClass?.getMethod("stop", Boolean::class.javaPrimitiveType)
                ?.invoke(sparkchainAsr, false)
        } catch (e: Exception) {
            Log.w(TAG, "停止 ASR 失败: ${e.message}")
        }

        systemRecognizer.stopListening()

        stateCallback?.invoke(RecognitionState.IDLE, "已停止")
    }

    fun cancel() {
        debugLog("取消识别")
        isListening.set(false)

        stopAudioRecording()
        try {
            sparkchainAsr?.javaClass?.getMethod("stop", Boolean::class.javaPrimitiveType)
                ?.invoke(sparkchainAsr, true)
        } catch (e: Exception) {
            Log.w(TAG, "取消 ASR 失败: ${e.message}")
        }

        systemRecognizer.cancel()
        stateCallback?.invoke(RecognitionState.IDLE, "已取消")
    }

    fun isCurrentlyListening(): Boolean = isListening.get()

    fun getCurrentEngine(): SpeechConfig.EngineType = currentEngine

    fun getNetworkStatus(): NetworkStatus = networkMonitor.getCurrentStatus()

    fun isOnline(): Boolean = networkMonitor.isOnline()

    fun destroy() {
        debugLog("销毁 SpeechRecognitionManager")

        isListening.set(false)
        stopAudioRecording()
        
        try {
            sparkchainAsr?.javaClass?.getMethod("stop", Boolean::class.javaPrimitiveType)
                ?.invoke(sparkchainAsr, true)
        } catch (e: Exception) {
            Log.w(TAG, "销毁 ASR 失败: ${e.message}")
        }
        
        systemRecognizer.destroy()
        networkMonitor.destroy()

        sparkchainAsr = null
        resultCallback = null
        stateCallback = null
        volumeCallback = null
        partialCallback = null
        permissionRequestCallback = null
        networkStatusCallback = null
        debugLogCallback = null
    }

    private fun debugLog(message: String) {
        Log.d(TAG, message)
        debugLogCallback?.invoke(message)
    }
}
