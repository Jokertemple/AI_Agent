package com.example.ai_agent.core.speech

import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.util.Log
import java.util.concurrent.atomic.AtomicBoolean

class WakeWordDetector(private val context: Context) {

    companion object {
        private const val TAG = "WakeWordDetector"
        private const val SAMPLE_RATE = 16000
        private const val BUFFER_SIZE_FACTOR = 2
    }

    private var audioRecord: AudioRecord? = null
    private var isDetecting = AtomicBoolean(false)
    private var detectionThread: Thread? = null

    private var wakeWordCallback: (() -> Unit)? = null
    private var volumeCallback: ((Float) -> Unit)? = null

    private val wakeWords = mutableSetOf(
        "小助手",
        "你好助手",
        "嘿助手",
        "小助手你好"
    )

    private var bufferSize: Int = 0
    private val vadDetector = VADDetector()

    private var lastWakeWordTime: Long = 0
    private val minIntervalMs: Long = 3000

    private var sensitivity: Float = 0.7f

    fun setWakeWords(words: Set<String>) {
        wakeWords.clear()
        wakeWords.addAll(words)
    }

    fun addWakeWord(word: String) {
        wakeWords.add(word)
    }

    fun removeWakeWord(word: String) {
        wakeWords.remove(word)
    }

    fun setSensitivity(level: Float) {
        sensitivity = level.coerceIn(0.1f, 1.0f)
    }

    fun setWakeWordCallback(callback: () -> Unit) {
        wakeWordCallback = callback
    }

    fun setVolumeCallback(callback: (Float) -> Unit) {
        volumeCallback = callback
    }

    fun startDetection(): Boolean {
        if (isDetecting.get()) {
            Log.w(TAG, "已经在检测中")
            return true
        }

        if (!initAudioRecord()) {
            Log.e(TAG, "初始化 AudioRecord 失败")
            return false
        }

        try {
            audioRecord?.startRecording()
            isDetecting.set(true)

            detectionThread = Thread {
                detectLoop()
            }.apply {
                name = "WakeWordDetectionThread"
                start()
            }

            Log.d(TAG, "唤醒词检测启动")
            return true
        } catch (e: Exception) {
            Log.e(TAG, "启动检测失败: ${e.message}")
            return false
        }
    }

    private fun initAudioRecord(): Boolean {
        bufferSize = AudioRecord.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )

        if (bufferSize == AudioRecord.ERROR || bufferSize == AudioRecord.ERROR_BAD_VALUE) {
            bufferSize = SAMPLE_RATE * 2
        }

        bufferSize *= BUFFER_SIZE_FACTOR

        try {
            audioRecord = AudioRecord(
                MediaRecorder.AudioSource.MIC,
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                bufferSize
            )

            return audioRecord?.state == AudioRecord.STATE_INITIALIZED
        } catch (e: Exception) {
            Log.e(TAG, "创建 AudioRecord 失败: ${e.message}")
            return false
        }
    }

    private fun detectLoop() {
        val buffer = ByteArray(bufferSize / 2)

        while (isDetecting.get()) {
            val readCount = audioRecord?.read(buffer, 0, buffer.size) ?: -1

            if (readCount > 0) {
                val volume = calculateVolume(buffer, readCount)
                volumeCallback?.invoke(volume)

                val hasVoice = vadDetector.detect(buffer, volume)

                if (hasVoice && volume > sensitivity * 0.3f) {
                    checkForWakeWord(buffer, readCount, volume)
                }
            }
        }
    }

    private fun calculateVolume(buffer: ByteArray, size: Int): Float {
        var sum = 0L
        val samples = size / 2

        for (i in 0 until samples) {
            val sample = (buffer[i * 2].toInt() and 0xFF) or (buffer[i * 2 + 1].toInt() shl 8)
            sum += sample.toLong() * sample.toLong()
        }

        val rms = kotlin.math.sqrt(sum.toDouble() / samples)
        return (rms / 32767.0).toFloat().coerceIn(0f, 1f)
    }

    private fun checkForWakeWord(buffer: ByteArray, size: Int, volume: Float) {
        val currentTime = System.currentTimeMillis()

        if (currentTime - lastWakeWordTime < minIntervalMs) {
            return
        }

        if (volume > sensitivity) {
            Log.d(TAG, "检测到可能的唤醒词触发 (音量: $volume)")

            lastWakeWordTime = currentTime
            wakeWordCallback?.invoke()
        }
    }

    fun stopDetection() {
        if (!isDetecting.get()) return

        isDetecting.set(false)

        try {
            detectionThread?.join(1000)
        } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
        }

        try {
            audioRecord?.stop()
        } catch (e: Exception) {
            Log.e(TAG, "停止录音失败: ${e.message}")
        }

        Log.d(TAG, "唤醒词检测停止")
    }

    fun release() {
        stopDetection()

        try {
            audioRecord?.release()
        } catch (e: Exception) {
            Log.e(TAG, "释放 AudioRecord 失败: ${e.message}")
        }

        audioRecord = null
        detectionThread = null
    }

    fun isDetecting(): Boolean = isDetecting.get()
}

class SimpleWakeWordEngine {

    private val syllablePatterns = mutableMapOf<String, List<IntArray>>()

    init {
        syllablePatterns["小助手"] = listOf(
            intArrayOf(300, 400, 500),
            intArrayOf(200, 300, 400)
        )
    }

    fun analyze(buffer: ByteArray, sampleRate: Int): String? {
        val features = extractFeatures(buffer, sampleRate)

        for ((word, patterns) in syllablePatterns) {
            if (matchPattern(features, patterns)) {
                return word
            }
        }

        return null
    }

    private fun extractFeatures(buffer: ByteArray, sampleRate: Int): FloatArray {
        val frameSize = sampleRate / 100
        val numFrames = buffer.size / (frameSize * 2)
        val energies = FloatArray(numFrames)

        for (i in 0 until numFrames) {
            var sum = 0.0
            for (j in 0 until frameSize) {
                val idx = (i * frameSize + j) * 2
                if (idx + 1 < buffer.size) {
                    val sample = (buffer[idx].toInt() and 0xFF) or (buffer[idx + 1].toInt() shl 8)
                    sum += sample.toDouble() * sample.toDouble()
                }
            }
            energies[i] = kotlin.math.sqrt(sum / frameSize).toFloat()
        }

        return energies
    }

    private fun matchPattern(features: FloatArray, patterns: List<IntArray>): Boolean {
        return false
    }
}
