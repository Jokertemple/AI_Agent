package com.example.ai_agent.core.nlu

import android.util.Log

data class Intent(
    val name: String,
    val confidence: Float,
    val slots: Map<String, String> = emptyMap()
)

data class IntentPattern(
    val intentName: String,
    val patterns: List<String>,
    val slotExtractors: Map<String, SlotExtractor> = emptyMap(),
    val requiredSlots: List<String> = emptyList()
)

interface SlotExtractor {
    fun extract(input: String): String?
}

object AppIntentHelper {
    private const val TAG = "AppIntentHelper"

    private val openKeywords = listOf(
        "打开", "启动", "运行", "开启", "进入", "使用", "用一下", "开一下",
        "打开一下", "启动一下", "运行一下", "开启一下", "用一下",
        "我要打开", "想打开", "帮我打开", "帮我启动", "帮打开", "帮启动"
    )

    private val dontOpenKeywords = listOf(
        "别打开", "不要打开", "不用打开", "不要启动", "不用启动", "不用开",
        "不要开", "别启动", "别运行", "不用运行", "别开启", "不用开启",
        "不开", "不启动", "不运行", "不开启", "不进去", "别进去",
        "不要进去", "不用进去", "不想打开", "不想启动", "不想用",
        "关掉", "关闭", "退出", "别用", "不用", "不要用"
    )

    fun detectNegativeIntent(input: String): Boolean {
        val lowerInput = input.lowercase()
        for (keyword in dontOpenKeywords) {
            if (lowerInput.contains(keyword)) {
                Log.d(TAG, "Negative keyword detected: $keyword")
                return true
            }
        }
        return false
    }

    fun extractAppName(input: String): String? {
        val lowerInput = input.lowercase()
        for (keyword in openKeywords) {
            if (lowerInput.contains(keyword)) {
                var appName = lowerInput.replace(keyword, "").trim()
                for (negKeyword in dontOpenKeywords) {
                    appName = appName.replace(negKeyword, "").trim()
                }
                val suffixes = listOf("吧", "呀", "啊", "呢", "哦", "嘛", "哈", "吗", "了", "的", "一下", "一下下")
                for (suffix in suffixes) {
                    if (appName.endsWith(suffix) && appName.length > 1) {
                        appName = appName.dropLast(1)
                        break
                    }
                }
                if (appName.isNotBlank()) {
                    Log.d(TAG, "No app name detected in: $input")
                    return appName
                }
            }
        }
        Log.d(TAG, "No app name detected in: $input")
        return null
    }

    fun detectOpenIntent(input: String): Boolean {
        val lowerInput = input.lowercase()
        for (keyword in openKeywords) {
            if (lowerInput.contains(keyword)) {
                Log.d(TAG, "Open keyword detected: $keyword")
                return true
            }
        }
        return false
    }

    // 智能理解APP操作意图
    fun understandAppIntent(input: String): Intent? {
        val appName = extractAppName(input)
        if (appName == null) {
            Log.d(TAG, "No app name detected in: $input")
            return null
        }

        val hasNegativeIntent = detectNegativeIntent(input)
        val hasOpenIntent = detectOpenIntent(input)

        return when {
            hasNegativeIntent -> {
                Log.d(TAG, "Negative intent for app: $appName, returning null")
                null
            }
            hasOpenIntent -> {
                Log.d(TAG, "Open app intent detected: $appName")
                Intent(
                    name = "OPEN_APP",
                    confidence = 0.95f,
                    slots = mapOf("app" to appName)
                )
            }
            else -> {
                Log.d(TAG, "App mentioned but no clear intent, defaulting to OPEN_APP: $appName")
                Intent(
                    name = "OPEN_APP",
                    confidence = 0.6f,
                    slots = mapOf("app" to appName)
                )
            }
        }
    }
}

class KeywordSlotExtractor(
    private val keywords: List<String>,
    private val removeKeywords: Boolean = true
) : SlotExtractor {
    override fun extract(input: String): String? {
        var result = input
        var found = false
        
        // 先处理组合关键词（如"帮我打开"）
        val combinedKeywords = keywords.filter { it.length >= 2 }.sortedByDescending { it.length }
        for (keyword in combinedKeywords) {
            if (result.contains(keyword, ignoreCase = true)) {
                found = true
                if (removeKeywords) {
                    result = result.replace(keyword, "", ignoreCase = true)
                }
            }
        }
        
        // 再处理单个关键词
        val singleKeywords = keywords.filter { it.length == 1 }
        for (keyword in singleKeywords) {
            if (result.contains(keyword, ignoreCase = true)) {
                found = true
                if (removeKeywords) {
                    result = result.replace(keyword, "", ignoreCase = true)
                }
            }
        }
        
        if (!found) return null
        
        // 移除"把"字
        result = result.replace("把", "", ignoreCase = true)
        
        result = result.trim()
        val suffixesToRemove = listOf("吧", "呀", "啊", "呢", "哦", "嘛", "哈", "呗", "啦", "噢")
        for (suffix in suffixesToRemove) {
            if (result.endsWith(suffix) && result.length > 1) {
                result = result.dropLast(1)
                break
            }
        }
        
        return result.trim().ifEmpty { null }
    }
}

class NumberSlotExtractor : SlotExtractor {
    override fun extract(input: String): String? {
        val regex = Regex("(\\d+)")
        return regex.find(input)?.groupValues?.getOrNull(1)
    }
}

class TimeSlotExtractor : SlotExtractor {
    override fun extract(input: String): String? {
        val patterns = listOf(
            Regex("(\\d{1,2})[点时:：](\\d{1,2})?分?"),
            Regex("(\\d{1,2})[点时](\\d{0,2})")
        )
        for (pattern in patterns) {
            val match = pattern.find(input)
            if (match != null) return match.value
        }
        return null
    }
}

class VolumeDirectionExtractor : SlotExtractor {
    override fun extract(input: String): String? {
        val lowerInput = input.lowercase()
        val upKeywords = listOf(
            "调大", "增大", "变大", "提高", "太低", "太小", "听不见", "听不到",
            "大声", "大声点", "大一点", "增加", "提高", "最大", "音量增加"
        )
        val downKeywords = listOf(
            "调小", "减小", "变小", "降低", "太高", "太大", "太吵", "太响", "震耳朵",
            "小声", "小声点", "小一点", "降低", "减小", "最小", "音量降低"
        )
        val muteKeywords = listOf("静音", "消音", "安静", "不要有声音")

        var upScore = 0
        var downScore = 0
        var muteScore = 0

        for (keyword in upKeywords) {
            if (lowerInput.contains(keyword)) upScore++
        }
        for (keyword in downKeywords) {
            if (lowerInput.contains(keyword)) downScore++
        }
        for (keyword in muteKeywords) {
            if (lowerInput.contains(keyword)) muteScore++
        }

        return when {
            upScore > downScore && upScore > muteScore -> "up"
            downScore > upScore && downScore > muteScore -> "down"
            muteScore > upScore && muteScore > downScore -> "mute"
            downScore > upScore -> "down"
            upScore > 0 -> "up"
            else -> null
        }
    }
}

class BrightnessDirectionExtractor : SlotExtractor {
    override fun extract(input: String): String? {
        val lowerInput = input.lowercase()
        val upKeywords = listOf(
            "调亮", "变亮", "太暗", "太黑", "看不清",
            "亮一点", "明亮", "增加亮度", "提高亮度", "最亮",
            "调大亮度", "亮度调大", "亮度大", "亮度高", "亮度调高",
            "亮度太低", "亮度太暗", "屏幕太暗", "调高亮度"
        )
        val downKeywords = listOf(
            "调暗", "变暗", "太亮", "刺眼", "晃眼",
            "暗一点", "降低亮度", "减弱亮度", "最暗",
            "调小亮度", "亮度调小", "亮度小", "亮度低", "亮度调低",
            "亮度太高", "亮度太亮", "屏幕太亮", "调低亮度"
        )

        var upScore = 0
        var downScore = 0

        for (keyword in upKeywords) {
            if (lowerInput.contains(keyword)) upScore++
        }
        for (keyword in downKeywords) {
            if (lowerInput.contains(keyword)) downScore++
        }

        return when {
            upScore > downScore -> "up"
            downScore > upScore -> "down"
            else -> null
        }
    }
}

class ContactSlotExtractor : SlotExtractor {
    override fun extract(input: String): String? {
        var result = input
        
        val phoneKeywords = listOf(
            "打个电话给", "打电话给", "给打个电话", "帮我打电话给",
            "打个电话", "打电话", "拨打给", "拨打", "呼叫",
            "拨号", "打给", "电话给", "帮我打电话", "帮我拨打",
            "呼叫一下", "拨打号码", "拨个号", "给打个电话",
            "电话一下", "联系一下", "拨通", "我要打电话",
            "给打电话", "给个电话", "给电话"
        )
        
        for (keyword in phoneKeywords.sortedByDescending { it.length }) {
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
}

class MusicAppSlotExtractor : SlotExtractor {
    override fun extract(input: String): String? {
        val lowerInput = input.lowercase()
        val musicAppKeywords = listOf(
            "网易云", "网易云音乐", "qq音乐", "酷狗", "酷狗音乐",
            "酷我", "酷我音乐", "虾米音乐", "小米音乐", "apple music", "spotify"
        )
        
        for (keyword in musicAppKeywords) {
            if (lowerInput.contains(keyword)) {
                return keyword
            }
        }
        
        val suffixes = listOf("吧", "呀", "啊", "呢", "哦", "嘛", "哈", "呗", "啦", "噢")
        var cleanedInput = lowerInput
        for (suffix in suffixes) {
            if (cleanedInput.endsWith(suffix) && cleanedInput.length > 1) {
                cleanedInput = cleanedInput.dropLast(1)
                break
            }
        }
        
        for (keyword in musicAppKeywords) {
            if (cleanedInput.contains(keyword)) {
                return keyword
            }
        }
        
        return ""
    }
}

class NLUEngine {

    companion object {
        private const val TAG = "NLUEngine"
    }

    private val intentPatterns = mutableListOf<IntentPattern>()
    private val intentKeywords = mutableMapOf<String, List<String>>()

    init {
        initDefaultIntents()
    }

    private fun initDefaultIntents() {
        registerIntent(
            IntentPattern(
                intentName = "OPEN_APP",
                patterns = listOf(
                    "打开{app}", "启动{app}", "运行{app}", "开启{app}", "进入{app}",
                    "帮我打开{app}", "帮我启动{app}", "打开一下{app}",
                    "我要打开{app}", "想打开{app}"
                ),
                slotExtractors = mapOf("app" to KeywordSlotExtractor(listOf("打开", "启动", "运行", "开启", "进入", "帮我打开", "帮我启动"))),
                requiredSlots = listOf("app")
            )
        )
        intentKeywords["OPEN_APP"] = listOf(
            "打开", "启动", "运行", "开启", "进入", "帮我打开", "启动应用", "运行应用",
            "微信", "支付宝", "抖音", "淘宝", "qq", "微博", "小红书", "哔哩哔哩",
            "美团", "饿了么", "拼多多", "京东", "知乎", "今日头条", "百度"
        )

        registerIntent(
            IntentPattern(
                intentName = "CLOSE_APP",
                patterns = listOf(
                    "关闭{app}", "关掉{app}", "退出{app}", "结束{app}",
                    "帮我关闭{app}", "帮我关掉{app}", "关闭一下{app}",
                    "我要关闭{app}", "把{app}关掉"
                ),
                slotExtractors = mapOf("app" to KeywordSlotExtractor(listOf("关闭", "关掉", "退出", "结束", "帮我关闭", "帮我关掉"))),
                requiredSlots = listOf("app")
            )
        )
        intentKeywords["CLOSE_APP"] = listOf(
            "关闭", "关掉", "退出", "结束", "帮我关闭", "关闭应用", "关掉应用",
            "关微信", "关支付宝", "关抖音", "关淘宝", "退出微信", "退出支付宝"
        )

        registerIntent(
            IntentPattern(
                intentName = "ADJUST_VOLUME",
                patterns = listOf(
                    "调大音量", "调小音量", "声音大", "声音小", "静音",
                    "声音太大", "声音太小", "太吵", "听不见",
                    "把声音调大", "把声音调小", "增加音量", "减小音量",
                    "最大音量", "最小音量", "音量太高", "音量太低"
                ),
                slotExtractors = mapOf("direction" to VolumeDirectionExtractor()),
                requiredSlots = emptyList()
            )
        )
        intentKeywords["ADJUST_VOLUME"] = listOf(
            "音量", "声音", "静音", "调大音量", "调小音量", "声音大", "声音小", "太吵", "大声", "小声",
            "大声点", "小声点", "声音太大", "声音太小", "听不见", "听不到", "吵死了"
        )

        registerIntent(
            IntentPattern(
                intentName = "ADJUST_BRIGHTNESS",
                patterns = listOf(
                    "调亮", "调暗", "亮度", "屏幕太亮", "屏幕太暗",
                    "把屏幕调亮", "把屏幕调暗", "增加亮度", "降低亮度",
                    "太刺眼", "看不清", "太黑"
                ),
                slotExtractors = mapOf("direction" to BrightnessDirectionExtractor()),
                requiredSlots = emptyList()
            )
        )
        intentKeywords["ADJUST_BRIGHTNESS"] = listOf(
            "亮度", "亮", "暗", "调亮", "调暗", "屏幕亮", "屏幕暗", "刺眼", "太亮", "太暗",
            "看不清", "太黑", "晃眼", "屏幕太亮", "屏幕太暗"
        )

        registerIntent(
            IntentPattern(
                intentName = "QUERY_TIME",
                patterns = listOf(
                    "几点了", "现在几点", "什么时间", "时间", "现在时间",
                    "告诉我时间", "几点", "几点钟", "现在几点钟"
                ),
                slotExtractors = emptyMap(),
                requiredSlots = emptyList()
            )
        )
        intentKeywords["QUERY_TIME"] = listOf("几点", "时间", "几点了", "现在几点", "几点钟", "报时", "现在时刻")

        registerIntent(
            IntentPattern(
                intentName = "QUERY_DATE",
                patterns = listOf(
                    "今天几号", "今天星期几", "日期", "今天日期",
                    "今天是几月几号", "礼拜几", "周几", "几号"
                ),
                slotExtractors = emptyMap(),
                requiredSlots = emptyList()
            )
        )
        intentKeywords["QUERY_DATE"] = listOf("几号", "星期几", "日期", "今天几号", "今天星期", "礼拜几", "周几", "今天是", "几月几号")

        registerIntent(
            IntentPattern(
                intentName = "SEARCH",
                patterns = listOf(
                    "搜索{query}", "查一下{query}", "百度一下{query}", "搜一下{query}",
                    "帮我搜索{query}", "帮我查一下{query}", "网上搜{query}"
                ),
                slotExtractors = mapOf("query" to KeywordSlotExtractor(listOf("搜索", "查一下", "百度一下", "搜一下", "帮我搜索", "帮我查", "网上搜"))),
                requiredSlots = listOf("query")
            )
        )
        intentKeywords["SEARCH"] = listOf("搜索", "查一下", "百度", "搜一下", "帮我搜", "帮我查", "谷歌", "查找", "查查", "搜搜")

        registerIntent(
            IntentPattern(
                intentName = "PLAY_MUSIC",
                patterns = listOf(
                    "播放音乐", "放歌", "听歌", "播放歌曲", "放首歌",
                    "我想听歌", "来首音乐", "放个歌", "打开音乐",
                    "网易云", "网易云音乐", "qq音乐", "酷狗", "酷狗音乐",
                    "酷我", "酷我音乐", "虾米音乐", "小米音乐",
                    "听网易云", "听qq音乐", "听酷狗", "听酷我",
                    "用网易云", "用qq音乐", "用酷狗", "用酷我",
                    "打开网易云", "打开qq音乐", "打开酷狗", "打开酷我"
                ),
                slotExtractors = mapOf("song" to MusicAppSlotExtractor()),
                requiredSlots = emptyList()
            )
        )
        intentKeywords["PLAY_MUSIC"] = listOf(
            "音乐", "放歌", "听歌", "播放音乐", "来首歌",
            "网易云", "qq音乐", "酷狗", "酷我", "虾米", "小米音乐",
            "spotify", "apple music", "汽水", "汽水音乐", "咪咕", "咪咕音乐"
        )

        registerIntent(
            IntentPattern(
                intentName = "TAKE_PHOTO",
                patterns = listOf(
                    "拍照", "照相", "拍张照", "拍个照", "打开相机",
                    "帮我拍照", "拍一下", "打开摄像头", "自拍"
                ),
                slotExtractors = emptyMap(),
                requiredSlots = emptyList()
            )
        )
        intentKeywords["TAKE_PHOTO"] = listOf("拍照", "照相", "相机", "拍照片", "自拍", "拍个照", "拍张照", "打开相机", "摄像头")

        registerIntent(
            IntentPattern(
                intentName = "OPEN_SETTINGS",
                patterns = listOf(
                    "打开设置", "设置", "系统设置", "进入设置",
                    "打开系统设置", "设置中心", "打开设置中心"
                ),
                slotExtractors = emptyMap(),
                requiredSlots = emptyList()
            )
        )
        intentKeywords["OPEN_SETTINGS"] = listOf("设置", "系统设置", "打开设置", "设置中心", "进设置", "去设置", "设置页面")

        registerIntent(
            IntentPattern(
                intentName = "GO_HOME",
                patterns = listOf(
                    "回到桌面", "返回桌面", "home", "回主页",
                    "返回主屏幕", "回到主屏幕", "去桌面"
                ),
                slotExtractors = emptyMap(),
                requiredSlots = emptyList()
            )
        )
        intentKeywords["GO_HOME"] = listOf("桌面", "home", "回桌面", "回到桌面", "主屏幕", "回主页", "返回桌面", "去桌面", "回到主页", "首页")

        registerIntent(
            IntentPattern(
                intentName = "GREETING",
                patterns = listOf(
                    "你好", "您好", "哈喽", "hello", "hi", "嗨",
                    "早上好", "下午好", "晚上好", "你好啊", "hey"
                ),
                slotExtractors = emptyMap(),
                requiredSlots = emptyList()
            )
        )
        intentKeywords["GREETING"] = listOf("你好", "hello", "hi", "您好", "哈喽", "hey", "在吗", "早安", "晚安", "早上好", "晚上好", "嗨")

        registerIntent(
            IntentPattern(
                intentName = "HELP",
                patterns = listOf(
                    "帮助", "help", "怎么用", "怎么使用", "你能做什么",
                    "你会什么", "功能介绍", "使用说明", "有什么功能"
                ),
                slotExtractors = emptyMap(),
                requiredSlots = emptyList()
            )
        )
        intentKeywords["HELP"] = listOf("帮助", "help", "怎么用", "功能", "你能做什么", "你会什么", "有什么功能", "你能干嘛", "帮帮我", "使用说明")

        registerIntent(
            IntentPattern(
                intentName = "SEND_SMS",
                patterns = listOf(
                    "发送短信{contact}", "发短信{contact}", "发消息给{contact}",
                    "发信息给{contact}", "短信给{contact}"
                ),
                slotExtractors = mapOf("contact" to KeywordSlotExtractor(listOf("发送短信", "发短信", "发消息给", "发信息给", "短信给"))),
                requiredSlots = listOf("contact")
            )
        )
        intentKeywords["SEND_SMS"] = listOf("发送短信", "发短信", "发消息", "发信息", "短信", "发个短信", "发条短信", "发个消息")

        registerIntent(
            IntentPattern(
                intentName = "MAKE_CALL",
                patterns = listOf(
                    "打电话给{number}", "拨打{number}", "呼叫{number}",
                    "拨号{number}", "打给{number}", "打个电话给{number}",
                    "给{number}打电话", "给{number}打个电话", "联系{number}"
                ),
                slotExtractors = mapOf("number" to ContactSlotExtractor()),
                requiredSlots = listOf("number")
            )
        )
        intentKeywords["MAKE_CALL"] = listOf("打电话", "拨打", "呼叫", "拨号", "打给", "打个电话", "电话", "联系", "给打电话")

        registerIntent(
            IntentPattern(
                intentName = "SET_ALARM",
                patterns = listOf(
                    "设置闹钟{time}", "定个闹钟{time}", "提醒我{time}",
                    "设闹钟{time}", "定闹钟{time}"
                ),
                slotExtractors = mapOf("time" to TimeSlotExtractor()),
                requiredSlots = listOf("time")
            )
        )
        intentKeywords["SET_ALARM"] = listOf("闹钟", "定闹钟", "设置闹钟", "提醒我", "定个闹钟", "设闹钟", "叫醒我", "起床", "提醒")

        registerIntent(
            IntentPattern(
                intentName = "RETURN",
                patterns = listOf("返回", "后退", "返回上一页", "回到上一页", "go back"),
                slotExtractors = emptyMap(),
                requiredSlots = emptyList()
            )
        )
        intentKeywords["RETURN"] = listOf("返回", "后退", "返回上一页", "回去", "上一页", "退一步", "往回退")

        registerIntent(
            IntentPattern(
                intentName = "CHECK_PERMISSIONS",
                patterns = listOf("权限状态", "查看权限", "权限情况", "检查权限"),
                slotExtractors = emptyMap(),
                requiredSlots = emptyList()
            )
        )
        intentKeywords["CHECK_PERMISSIONS"] = listOf("权限", "权限状态", "查看权限", "权限情况", "检查权限", "什么权限", "有哪些权限")
    }

    fun registerIntent(pattern: IntentPattern) {
        intentPatterns.add(pattern)
    }

    fun understand(input: String): Intent? {
        Log.d(TAG, "Understanding: $input")

        // 先尝试智能APP意图识别
        val appIntent = AppIntentHelper.understandAppIntent(input)
        if (appIntent != null) {
            Log.d(TAG, "Smart app intent matched: ${appIntent.name}, confidence: ${appIntent.confidence}")
            return appIntent
        }

        val normalizedInput = input.trim().lowercase()

        var bestIntent: Intent? = null
        var bestScore = 0f

        for ((intentName, keywords) in intentKeywords) {
            var matchCount = 0
            for (keyword in keywords) {
                if (normalizedInput.contains(keyword.lowercase())) {
                    matchCount++
                }
            }

            if (matchCount > 0) {
                val pattern = intentPatterns.find { it.intentName == intentName }
                if (pattern != null) {
                    val slots = mutableMapOf<String, String>()
                    for ((slotName, extractor) in pattern.slotExtractors) {
                        val value = extractor.extract(input)
                        if (value != null) {
                            slots[slotName] = value
                        }
                    }

                    val allRequiredSlotsPresent = pattern.requiredSlots.all { slots.containsKey(it) }
                    val confidence = if (allRequiredSlotsPresent) {
                        if (matchCount >= 2) {
                            0.9f
                        } else {
                            0.7f
                        }
                    } else {
                        0.5f
                    }

                    if (confidence > bestScore) {
                        bestScore = confidence
                        bestIntent = Intent(
                            name = intentName,
                            confidence = confidence,
                            slots = slots
                        )
                    }
                }
            }
        }

        if (bestIntent != null) {
            Log.d(TAG, "Best intent: ${bestIntent.name}, confidence: ${bestIntent.confidence}")
        }
        return bestIntent
    }

    fun getIntentKeywords(intentName: String): List<String> {
        return intentKeywords[intentName] ?: emptyList()
    }
}
