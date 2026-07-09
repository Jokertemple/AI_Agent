package com.example.ai_agent.core.speech

data class SpeechConfig(
    val language: String = "zh-CN",
    val accent: String = "mandarin",
    val domain: String = "iat",
    val sampleRate: Int = 16000,
    val enableVAD: Boolean = true,
    val vadEndpointTimeout: Int = 1500,
    val vadBeginTimeout: Int = 3000,
    val maxRecordingTime: Int = 60000,
    val enablePartialResults: Boolean = true,
    val enablePunctuation: Boolean = true,
    val enableDWA: Boolean = true,
    val enginePriority: List<EngineType> = listOf(
        EngineType.SPARKCHAIN_ONLINE,
        EngineType.SYSTEM
    ),
    val retryConfig: RetryConfig = RetryConfig(),
    val audioConfig: AudioConfig = AudioConfig()
) {
    enum class EngineType {
        SPARKCHAIN_ONLINE,
        SYSTEM
    }

    data class RetryConfig(
        val maxRetries: Int = 2,
        val initialDelayMs: Long = 300,
        val maxDelayMs: Long = 3000,
        val backoffMultiplier: Float = 1.5f,
        val retryableErrors: Set<Int> = setOf(
            ERROR_NETWORK,
            ERROR_SERVER,
            ERROR_RECOGNIZER_BUSY,
            ERROR_SPEECH_TIMEOUT
        )
    )

    data class AudioConfig(
        val noiseSuppressionEnabled: Boolean = true,
        val gainControlEnabled: Boolean = true,
        val echoCancellationEnabled: Boolean = true,
        val gainLevel: Float = 1.0f,
        val noiseThreshold: Float = 0.02f
    )

    companion object {
        const val ERROR_NETWORK = 1
        const val ERROR_SERVER = 2
        const val ERROR_RECOGNIZER_BUSY = 3
        const val ERROR_SPEECH_TIMEOUT = 4
        const val ERROR_NO_MATCH = 5
        const val ERROR_AUDIO = 6
        const val ERROR_CLIENT = 7
        const val ERROR_INSUFFICIENT_PERMISSIONS = 8

        fun createOnlineConfig(): SpeechConfig {
            return SpeechConfig(
                enginePriority = listOf(
                    EngineType.SPARKCHAIN_ONLINE,
                    EngineType.SYSTEM
                ),
                enableDWA = true
            )
        }
    }
}
