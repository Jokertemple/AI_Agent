package com.example.ai_agent.core.speech

import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.util.Log
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs
import kotlin.math.sqrt

class AudioPreprocessor(private val config: SpeechConfig.AudioConfig = SpeechConfig.AudioConfig()) {

    companion object {
        private const val TAG = "AudioPreprocessor"
        const val SAMPLE_RATE = 16000
        const val CHANNEL_CONFIG = AudioFormat.CHANNEL_IN_MONO
        const val AUDIO_FORMAT = AudioFormat.ENCODING_PCM_16BIT
    }

    private var audioRecord: AudioRecord? = null
    private var isRecording = AtomicBoolean(false)
    private var recordingThread: Thread? = null
    private var audioDataCallback: ((ByteArray, Int) -> Unit)? = null
    private var volumeCallback: ((Float) -> Unit)? = null
    private var vadCallback: ((Boolean) -> Unit)? = null

    private val vadDetector = VADDetector()
    private val gainController = GainController(config.gainLevel)
    private val noiseSuppressor = NoiseSuppressor(config.noiseThreshold)

    private var bufferSize: Int = 0
    private var lastVoiceActivityTime: Long = 0
    private var isVoiceActive: Boolean = false

    fun init(): Boolean {
        bufferSize = AudioRecord.getMinBufferSize(SAMPLE_RATE, CHANNEL_CONFIG, AUDIO_FORMAT)
        if (bufferSize == AudioRecord.ERROR || bufferSize == AudioRecord.ERROR_BAD_VALUE) {
            bufferSize = SAMPLE_RATE * 2
        }
        bufferSize = bufferSize.coerceAtLeast(3200)

        try {
            audioRecord = AudioRecord(
                MediaRecorder.AudioSource.MIC,
                SAMPLE_RATE,
                CHANNEL_CONFIG,
                AUDIO_FORMAT,
                bufferSize * 2
            )

            if (audioRecord?.state != AudioRecord.STATE_INITIALIZED) {
                Log.e(TAG, "AudioRecord 初始化失败")
                return false
            }

            Log.d(TAG, "AudioPreprocessor 初始化成功, bufferSize: $bufferSize")
            return true
        } catch (e: Exception) {
            Log.e(TAG, "AudioRecord 初始化异常: ${e.message}")
            return false
        }
    }

    fun setAudioDataCallback(callback: (ByteArray, Int) -> Unit) {
        audioDataCallback = callback
    }

    fun setVolumeCallback(callback: (Float) -> Unit) {
        volumeCallback = callback
    }

    fun setVADCallback(callback: (Boolean) -> Unit) {
        vadCallback = callback
    }

    fun startRecording(): Boolean {
        if (isRecording.get()) {
            Log.w(TAG, "已经在录音中")
            return true
        }

        if (audioRecord == null) {
            if (!init()) {
                return false
            }
        }

        try {
            audioRecord?.startRecording()
            isRecording.set(true)
            lastVoiceActivityTime = System.currentTimeMillis()

            recordingThread = Thread {
                processAudioLoop()
            }.apply {
                name = "AudioPreprocessorThread"
                start()
            }

            Log.d(TAG, "开始录音")
            return true
        } catch (e: Exception) {
            Log.e(TAG, "启动录音失败: ${e.message}")
            isRecording.set(false)
            return false
        }
    }

    private fun processAudioLoop() {
        val buffer = ByteArray(bufferSize)

        while (isRecording.get()) {
            val readCount = audioRecord?.read(buffer, 0, bufferSize) ?: -1

            if (readCount > 0) {
                var processedBuffer = buffer.copyOf(readCount)

                if (config.noiseSuppressionEnabled) {
                    processedBuffer = noiseSuppressor.process(processedBuffer)
                }

                if (config.gainControlEnabled) {
                    processedBuffer = gainController.process(processedBuffer)
                }

                val volume = calculateVolume(processedBuffer)
                volumeCallback?.invoke(volume)

                val hasVoice = vadDetector.detect(processedBuffer, volume)
                val currentTime = System.currentTimeMillis()

                if (hasVoice) {
                    lastVoiceActivityTime = currentTime
                    if (!isVoiceActive) {
                        isVoiceActive = true
                        vadCallback?.invoke(true)
                        Log.d(TAG, "VAD: 检测到语音开始")
                    }
                } else {
                    if (isVoiceActive && currentTime - lastVoiceActivityTime > 1500) {
                        isVoiceActive = false
                        vadCallback?.invoke(false)
                        Log.d(TAG, "VAD: 检测到语音结束")
                    }
                }

                audioDataCallback?.invoke(processedBuffer, readCount)
            } else if (readCount < 0) {
                Log.e(TAG, "读取音频数据错误: $readCount")
                break
            }
        }
    }

    private fun calculateVolume(buffer: ByteArray): Float {
        var sum = 0L
        val samples = buffer.size / 2

        for (i in 0 until samples) {
            val sample = (buffer[i * 2].toInt() and 0xFF) or (buffer[i * 2 + 1].toInt() shl 8)
            sum += sample.toLong() * sample.toLong()
        }

        val rms = sqrt(sum.toDouble() / samples)
        val normalizedVolume = (rms / 32767.0).coerceIn(0.0, 1.0)
        return normalizedVolume.toFloat()
    }

    fun stopRecording() {
        if (!isRecording.get()) return

        isRecording.set(false)

        try {
            recordingThread?.join(1000)
        } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
        }

        try {
            audioRecord?.stop()
        } catch (e: Exception) {
            Log.e(TAG, "停止录音异常: ${e.message}")
        }

        isVoiceActive = false
        vadCallback?.invoke(false)
        Log.d(TAG, "停止录音")
    }

    fun release() {
        stopRecording()
        try {
            audioRecord?.release()
        } catch (e: Exception) {
            Log.e(TAG, "释放AudioRecord异常: ${e.message}")
        }
        audioRecord = null
        recordingThread = null
    }

    fun isRecording(): Boolean = isRecording.get()

    fun isVoiceActive(): Boolean = isVoiceActive

    fun getBufferSize(): Int = bufferSize
}

class VADDetector {
    private var energyThreshold = 500.0
    private var zeroCrossingThreshold = 30
    private val frameSize = 320
    private val historySize = 10
    private val energyHistory = mutableListOf<Double>()
    private var noiseFloor = 100.0
    private var adaptationRate = 0.1

    fun detect(buffer: ByteArray, volume: Float): Boolean {
        if (buffer.size < frameSize) return false

        var energy = 0.0
        var zeroCrossings = 0
        val samples = buffer.size / 2

        var prevSample = 0
        for (i in 0 until samples) {
            val sample = (buffer[i * 2].toInt() and 0xFF) or (buffer[i * 2 + 1].toInt() shl 8)
            energy += sample.toDouble() * sample.toDouble()

            if (i > 0 && ((prevSample < 0 && sample >= 0) || (prevSample >= 0 && sample < 0))) {
                zeroCrossings++
            }
            prevSample = sample
        }

        energy = sqrt(energy / samples)

        energyHistory.add(energy)
        if (energyHistory.size > historySize) {
            energyHistory.removeAt(0)
        }

        if (energy < noiseFloor * 2) {
            noiseFloor = noiseFloor * (1 - adaptationRate) + energy * adaptationRate
        }

        val adaptiveThreshold = noiseFloor * 3 + energyThreshold

        val isVoice = energy > adaptiveThreshold && zeroCrossings < zeroCrossingThreshold

        return isVoice || volume > 0.1f
    }

    fun reset() {
        energyHistory.clear()
        noiseFloor = 100.0
    }
}

class GainController(private var gainLevel: Float = 1.0f) {
    private var maxAmplitude = 32767.0f
    private var targetRms = 15000.0f
    private var currentGain = 1.0f
    private val adaptationRate = 0.01f

    fun process(buffer: ByteArray): ByteArray {
        if (gainLevel == 1.0f) return buffer

        val result = ByteArray(buffer.size)
        val samples = buffer.size / 2

        var sumSquares = 0.0
        for (i in 0 until samples) {
            val sample = (buffer[i * 2].toInt() and 0xFF) or (buffer[i * 2 + 1].toInt() shl 8)
            sumSquares += sample.toDouble() * sample.toDouble()
        }
        val currentRms = sqrt(sumSquares / samples)

        if (currentRms > 100) {
            val targetGain = targetRms / currentRms.toFloat()
            currentGain = currentGain * (1 - adaptationRate) + targetGain * adaptationRate
            currentGain = currentGain.coerceIn(0.5f, 4.0f)
        }

        val effectiveGain = currentGain * gainLevel

        for (i in 0 until samples) {
            val sample = (buffer[i * 2].toInt() and 0xFF) or (buffer[i * 2 + 1].toInt() shl 8)
            var processedSample = (sample * effectiveGain).toInt()
            processedSample = processedSample.coerceIn(-32768, 32767)

            result[i * 2] = (processedSample and 0xFF).toByte()
            result[i * 2 + 1] = (processedSample shr 8).toByte()
        }

        return result
    }

    fun setGainLevel(level: Float) {
        gainLevel = level.coerceIn(0.1f, 10.0f)
    }

    fun reset() {
        currentGain = 1.0f
    }
}

class NoiseSuppressor(private var threshold: Float = 0.02f) {
    private val smoothingFactor = 0.95f
    private var noiseProfile: FloatArray? = null
    private var isNoiseProfileReady = false
    private val noiseEstimationFrames = 10
    private var frameCount = 0

    fun process(buffer: ByteArray): ByteArray {
        val samples = buffer.size / 2
        val result = ByteArray(buffer.size)

        for (i in 0 until samples) {
            val sample = (buffer[i * 2].toInt() and 0xFF) or (buffer[i * 2 + 1].toInt() shl 8)
            val absSample = abs(sample)

            var processedSample = sample

            if (absSample < threshold * 32767) {
                val attenuation = absSample.toFloat() / (threshold * 32767)
                processedSample = (sample * attenuation * smoothingFactor).toInt()
            }

            processedSample = processedSample.coerceIn(-32768, 32767)

            result[i * 2] = (processedSample and 0xFF).toByte()
            result[i * 2 + 1] = (processedSample shr 8).toByte()
        }

        return result
    }

    fun setThreshold(newThreshold: Float) {
        threshold = newThreshold.coerceIn(0.001f, 0.5f)
    }

    fun reset() {
        noiseProfile = null
        isNoiseProfileReady = false
        frameCount = 0
    }
}
