package com.example.ai_agent.core.speech

import android.util.Log
import java.util.regex.Pattern

data class RecognitionResult(
    val originalText: String,
    val processedText: String,
    val confidence: Float,
    val engine: SpeechConfig.EngineType,
    val isPartial: Boolean = false,
    val alternatives: List<String> = emptyList(),
    val error: String? = null
) {
    val isValid: Boolean
        get() = processedText.isNotEmpty() && error == null

    val needsConfirmation: Boolean
        get() = confidence < 0.7f && processedText.isNotEmpty()
}

class RecognitionResultProcessor {

    companion object {
        private const val TAG = "ResultProcessor"

        private val homophoneMap = mapOf(
            "在" to "再",
            "做" to "作",
            "的" to "地",
            "他" to "她",
            "那" to "哪",
            "已" to "以",
            "因" to "应",
            "有" to "又",
            "和" to "合"
        )

        private val commonCorrections = mapOf(
            "打电话给" to "打电话给",
            "打给" to "打电话给",
            "拨打" to "打电话给",
            "发信息" to "发短信",
            "发送短信" to "发短信",
            "发消息" to "发短信",
            "放音乐" to "播放音乐",
            "听歌" to "播放音乐",
            "听音乐" to "播放音乐",
            "放歌" to "播放音乐",
            "暂停" to "暂停音乐",
            "停一下" to "暂停音乐",
            "继续播放" to "播放音乐",
            "下一曲" to "下一首",
            "上一曲" to "上一首",
            "关掉音乐" to "停止播放",
            "不要放了" to "停止播放"
        )

        private val noisePatterns = listOf(
            Pattern.compile("^[啊嗯哦呃]+$"),
            Pattern.compile("^[.。,，!！?？\\s]+$"),
            Pattern.compile("^(那个|这个|就是|然后|所以)+$"),
            Pattern.compile("^\\s*$")
        )

        private val contactNamePatterns = listOf(
            Pattern.compile("打电话给(.+)"),
            Pattern.compile("给(.+)打电话"),
            Pattern.compile("拨打(.+)的电话"),
            Pattern.compile("发短信给(.+)"),
            Pattern.compile("给(.+)发短信"),
            Pattern.compile("发微信给(.+)"),
            Pattern.compile("给(.+)发微信")
        )
    }

    private var contextHistory: MutableList<String> = mutableListOf()
    private val maxHistorySize = 5

    fun process(
        text: String,
        confidence: Float = 1.0f,
        engine: SpeechConfig.EngineType,
        isPartial: Boolean = false,
        alternatives: List<String> = emptyList()
    ): RecognitionResult {
        if (text.isBlank()) {
            return RecognitionResult(
                originalText = text,
                processedText = "",
                confidence = confidence,
                engine = engine,
                isPartial = isPartial,
                error = "空文本"
            )
        }

        val trimmedText = text.trim()

        if (isNoiseText(trimmedText)) {
            return RecognitionResult(
                originalText = text,
                processedText = "",
                confidence = 0f,
                engine = engine,
                isPartial = isPartial,
                error = "噪声文本"
            )
        }

        var processedText = applyCommonCorrections(trimmedText)

        processedText = normalizePunctuation(processedText)

        processedText = removeFillerWords(processedText)

        val finalConfidence = adjustConfidence(trimmedText, processedText, confidence)

        if (!isPartial && processedText.isNotEmpty()) {
            addToHistory(processedText)
        }

        return RecognitionResult(
            originalText = text,
            processedText = processedText,
            confidence = finalConfidence,
            engine = engine,
            isPartial = isPartial,
            alternatives = alternatives
        )
    }

    private fun isNoiseText(text: String): Boolean {
        val cleanText = text.replace("\\s".toRegex(), "")
        if (cleanText.isEmpty()) return true

        for (pattern in noisePatterns) {
            if (pattern.matcher(cleanText).matches()) {
                return true
            }
        }

        val uniqueChars = cleanText.toSet()
        if (uniqueChars.size == 1 && cleanText.length > 3) {
            return true
        }

        return false
    }

    private fun applyCommonCorrections(text: String): String {
        var result = text

        for ((wrong, correct) in commonCorrections) {
            if (result.contains(wrong) && wrong != correct) {
                result = result.replace(wrong, correct)
                Log.d(TAG, "修正: '$wrong' -> '$correct'")
            }
        }

        return result
    }

    private fun normalizePunctuation(text: String): String {
        return text
            .replace("。", "")
            .replace("，", "")
            .replace("！", "")
            .replace("？", "")
            .replace("、", "")
            .replace("　", " ")
            .replace("\\s+".toRegex(), " ")
            .trim()
    }

    private fun removeFillerWords(text: String): String {
        val fillerWords = listOf("那个", "这个", "就是", "然后", "所以", "嗯", "啊", "呃", "哦")

        var result = text
        for (filler in fillerWords) {
            result = result.replaceFirst("^$filler\\s*".toRegex(), "")
            result = result.replaceFirst("\\s*$filler$".toRegex(), "")
        }

        return result.trim()
    }

    private fun adjustConfidence(original: String, processed: String, baseConfidence: Float): Float {
        var confidence = baseConfidence

        if (original != processed) {
            confidence *= 0.95f
        }

        if (processed.length < 2) {
            confidence *= 0.8f
        }

        if (processed.contains(Regex("[a-zA-Z]{3,}"))) {
            confidence *= 0.9f
        }

        if (contextHistory.isNotEmpty()) {
            val lastContext = contextHistory.last()
            if (isContextuallyRelated(lastContext, processed)) {
                confidence = (confidence * 1.05f).coerceAtMost(1.0f)
            }
        }

        return confidence.coerceIn(0f, 1f)
    }

    private fun isContextuallyRelated(previous: String, current: String): Boolean {
        val prevWords = extractKeywords(previous)
        val currWords = extractKeywords(current)

        return prevWords.any { currWords.contains(it) }
    }

    private fun extractKeywords(text: String): Set<String> {
        val keywords = mutableSetOf<String>()

        for (pattern in contactNamePatterns) {
            val matcher = pattern.matcher(text)
            if (matcher.find()) {
                keywords.add("联系人:" + matcher.group(1))
            }
        }

        val actionWords = listOf("打电话", "发短信", "播放", "暂停", "打开", "关闭", "设置")
        for (action in actionWords) {
            if (text.contains(action)) {
                keywords.add(action)
            }
        }

        return keywords
    }

    private fun addToHistory(text: String) {
        contextHistory.add(text)
        if (contextHistory.size > maxHistorySize) {
            contextHistory.removeAt(0)
        }
    }

    fun extractContactName(text: String): String? {
        for (pattern in contactNamePatterns) {
            val matcher = pattern.matcher(text)
            if (matcher.find()) {
                return matcher.group(1)?.trim()
            }
        }
        return null
    }

    fun extractAction(text: String): String? {
        val actionPatterns = mapOf(
            "打电话" to listOf("打电话", "拨打", "呼叫"),
            "发短信" to listOf("发短信", "发信息", "发消息", "发送短信"),
            "播放音乐" to listOf("播放音乐", "放音乐", "听歌", "听音乐", "放歌"),
            "暂停音乐" to listOf("暂停", "暂停音乐", "停一下"),
            "下一首" to listOf("下一首", "下一曲", "切歌"),
            "上一首" to listOf("上一首", "上一曲"),
            "打开应用" to listOf("打开", "启动", "运行"),
            "设置闹钟" to listOf("设置闹钟", "定闹钟", "设闹钟"),
            "查询天气" to listOf("天气", "天气预报"),
            "导航" to listOf("导航", "去", "到")
        )

        for ((action, patterns) in actionPatterns) {
            for (pattern in patterns) {
                if (text.contains(pattern)) {
                    return action
                }
            }
        }

        return null
    }

    fun clearHistory() {
        contextHistory.clear()
    }
}
