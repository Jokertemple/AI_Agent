package com.example.ai_agent.core

import android.util.Log

data class CommandPattern(
    val keywords: List<String>,
    val synonyms: List<String>,
    val extractParam: (String) -> String
)

class NaturalLanguageMatcher {

    companion object {
        private const val TAG = "NaturalLanguageMatcher"
        private val SUFFIXES = listOf("吧", "呀", "啊", "呢", "哦", "嘛", "哈", "呗", "啦", "噢", "哒", "嘞", "哇", "咯")
        
        fun removeSuffix(input: String): String {
            var result = input.trim()
            for (suffix in SUFFIXES) {
                if (result.endsWith(suffix) && result.length > 1) {
                    result = result.dropLast(1)
                    break
                }
            }
            return result.trim()
        }
    }

    private val commandPatterns = mutableMapOf<String, CommandPattern>()

    init {
        initDefaultPatterns()
    }

    private fun initDefaultPatterns() {
        commandPatterns["打开应用"] = CommandPattern(
            keywords = listOf(
                "打开", "启动", "运行", "开启", "进入", "跑一下", "开一下",
                "帮我打开", "帮我启动", "打开一下", "启动一下", "开启一下",
                "我要打开", "想打开", "能不能打开", "帮我开一下",
                "打开应用", "启动应用", "运行应用", "打开软件",
                "开了", "打开了", "开启它", "把它打开", "打开它",
                "启动它", "运行它", "开启应用"
            ),
            synonyms = listOf("开启", "启动", "运行", "进入", "开启一下", "开了", "打开它"),
            extractParam = { input ->
                val suffixes = SUFFIXES
                
                var result = input
                val keywords = listOf(
                    "打开", "启动", "运行", "开启", "进入", "跑一下", "开一下",
                    "帮我打开", "帮我启动", "打开一下", "启动一下", "开启一下",
                    "我要打开", "想打开", "能不能打开", "帮我开一下",
                    "打开应用", "启动应用", "运行应用", "打开软件",
                    "开了", "打开了", "开启它", "把它打开", "打开它",
                    "启动它", "运行它", "开启应用"
                )
                for (keyword in keywords) {
                    result = result.replace(keyword, "", ignoreCase = true)
                }
                
                for (suffix in suffixes) {
                    if (result.endsWith(suffix) && result.length > 1) {
                        result = result.dropLast(1)
                        break
                    }
                }
                
                result.trim()
            }
        )

        commandPatterns["关闭应用"] = CommandPattern(
            keywords = listOf(
                "关闭", "关掉", "退出", "杀掉", "结束", "停止应用",
                "帮我关闭", "帮我关掉", "关闭一下", "关掉一下",
                "我要关闭", "想关闭", "关闭应用", "关掉应用",
                "把应用关掉", "把应用关闭", "把后台关掉", "关闭后台",
                "不要了", "不需要了", "停止运行",
                "关了", "关闭了", "关掉它", "把它关掉", "关掉它",
                "退出应用", "退出了", "退掉", "关闭掉"
            ),
            synonyms = listOf("关掉", "退出", "杀掉", "结束", "关闭一下", "关了", "关闭掉"),
            extractParam = { input ->
                val suffixes = SUFFIXES
                
                var result = input
                val keywords = listOf(
                    "关闭", "关掉", "退出", "杀掉", "结束", "停止应用",
                    "帮我关闭", "帮我关掉", "关闭一下", "关掉一下",
                    "我要关闭", "想关闭", "关闭应用", "关掉应用",
                    "把应用关掉", "把应用关闭", "把后台关掉", "关闭后台",
                    "不要了", "不需要了", "停止运行",
                    "关了", "关闭了", "关掉它", "把它关掉", "关掉它",
                    "退出应用", "退出了", "退掉", "关闭掉"
                )
                for (keyword in keywords) {
                    result = result.replace(keyword, "", ignoreCase = true)
                }
                
                for (suffix in suffixes) {
                    if (result.endsWith(suffix) && result.length > 1) {
                        result = result.dropLast(1)
                        break
                    }
                }
                
                result.trim()
            }
        )

        commandPatterns["发送短信"] = CommandPattern(
            keywords = listOf(
                "发送短信", "发短信", "发消息给", "发信息给", "短信给", "发个短信", "发条短信",
                "帮我发短信", "帮我发个短信", "发条短信给",
                "我要发短信", "发个短信给", "发信息",
                "给发短信", "给谁发短信", "发条消息",
                "发短信吧", "发消息吧", "发信息吧",
                "短信一下", "发个消息", "发个信息",
                "给发消息", "给发信息", "发短信给"
            ),
            synonyms = listOf("发短信", "发消息", "发信息", "发个短信"),
            extractParam = { input ->
                val suffixes = SUFFIXES
                var result = input
                    .replace("发送短信", "", ignoreCase = true)
                    .replace("发短信给", "", ignoreCase = true)
                    .replace("发短信", "", ignoreCase = true)
                    .replace("发消息给", "", ignoreCase = true)
                    .replace("发信息给", "", ignoreCase = true)
                    .replace("短信给", "", ignoreCase = true)
                    .replace("发个短信", "", ignoreCase = true)
                    .replace("发条短信", "", ignoreCase = true)
                    .replace("帮我发短信", "", ignoreCase = true)
                    .replace("帮我发个短信", "", ignoreCase = true)
                    .replace("发条短信给", "", ignoreCase = true)
                    .replace("发信息", "", ignoreCase = true)
                    .replace("发条消息", "", ignoreCase = true)
                    .replace("发消息", "", ignoreCase = true)
                    .replace("发个消息", "", ignoreCase = true)
                    .replace("发个信息", "", ignoreCase = true)
                    .replace("短信一下", "", ignoreCase = true)
                    .replace("给发短信", "", ignoreCase = true)
                    .replace("给发消息", "", ignoreCase = true)
                    .replace("给发信息", "", ignoreCase = true)
                
                for (suffix in suffixes) {
                    if (result.endsWith(suffix) && result.length > 1) {
                        result = result.dropLast(1)
                        break
                    }
                }
                
                result.trim()
            }
        )

        commandPatterns["拨打电话"] = CommandPattern(
            keywords = listOf(
                "打电话给", "打电话", "拨打", "给", "拨号", "呼叫", "打给", "电话给",
                "帮我打电话", "帮我拨打", "呼叫一下",
                "我要打电话", "打电话给", "拨打号码",
                "给谁打电话", "打个电话", "拨个号",
                "打电话吧", "拨打吧", "呼叫吧",
                "给打个电话", "给打个电话吧",
                "电话一下", "联系一下", "拨通",
                "打个电话给", "打个电话", "打电话给"
            ),
            synonyms = listOf("拨打", "呼叫", "拨号", "打给"),
            extractParam = { input ->
                val suffixes = SUFFIXES
                var result = input
                
                val phoneKeywords = listOf(
                    "打个电话给", "打电话给", "给打个电话", "帮我打电话给",
                    "打个电话", "打电话", "拨打给", "拨打", "呼叫",
                    "拨号", "打给", "电话给", "帮我打电话", "帮我拨打",
                    "呼叫一下", "拨打号码", "拨个号", "给打个电话",
                    "电话一下", "联系一下", "拨通", "我要打电话"
                )
                
                for (keyword in phoneKeywords.sortedByDescending { it.length }) {
                    result = result.replace(keyword, "", ignoreCase = true)
                }
                
                if (result.startsWith("给")) {
                    result = result.substring(1)
                }
                
                for (suffix in suffixes) {
                    if (result.endsWith(suffix) && result.length > 1) {
                        result = result.dropLast(1)
                        break
                    }
                }
                
                result.trim()
            }
        )

        commandPatterns["查看应用列表"] = CommandPattern(
            keywords = listOf(
                "应用列表", "有哪些应用", "什么应用", "已安装应用", "安装了什么", "安装了哪些", "看看应用",
                "查看应用", "查看应用列表", "看下有哪些app", "手机有哪些应用",
                "有什么应用", "有哪些app", "已装的app"
            ),
            synonyms = listOf("应用列表", "已安装应用", "查看应用"),
            extractParam = { "" }
        )

        commandPatterns["问候"] = CommandPattern(
            keywords = listOf(
                "你好", "您好", "哈喽", "hello", "hi", "嗨", "早上好", "下午好", "晚上好",
                "你好啊", "您好呀", "hi你好", "hey", "在吗", "在不在",
                "你好吧", "你好呀", "你好哦", "嗨呀", "哈喽呀",
                "早啊", "早安", "午安", "晚安", "晚上好啊",
                "你好吗", "你还好吗", "怎么样", "最近怎么样"
            ),
            synonyms = listOf("您好", "哈喽", "在吗", "hey"),
            extractParam = { "" }
        )

        commandPatterns["自我介绍"] = CommandPattern(
            keywords = listOf(
                "你是谁", "你叫什么", "介绍一下你自己", "你的名字", "你是什么", "介绍一下你",
                "你是干嘛的", "你是智能助手吗", "你来自哪里", "你是AI吗", "介绍一下",
                "你叫啥", "你叫啥名字", "你谁啊", "你是谁啊",
                "自我介绍一下", "介绍一下自己吧", "你是谁吧"
            ),
            synonyms = listOf("你叫什么", "你的名字", "你是干嘛的"),
            extractParam = { "" }
        )

        commandPatterns["帮助"] = CommandPattern(
            keywords = listOf(
                "帮助", "help", "怎么用", "怎么使用", "你能做什么", "你会什么", "功能介绍", "使用说明",
                "有什么功能", "有哪些功能", "你能帮我做什么", "帮帮我", "说明", "使用帮助",
                "commands", "指令", "操作指南",
                "帮帮我吧", "帮个忙", "帮帮忙", "求助",
                "你能干嘛", "你会干嘛", "介绍一下功能", "功能有哪些",
                "使用教程", "怎么操作", "操作方法"
            ),
            synonyms = listOf("怎么用", "你能做什么", "有什么功能"),
            extractParam = { "" }
        )

        commandPatterns["停止"] = CommandPattern(
            keywords = listOf(
                "停止", "停下", "取消", "算了", "不用了", "结束", "关闭", "退出",
                "不要", "中止", "暂停", "取消操作", "算了算了",
                "别了", "不用了吧", "算了吧", "不要了", "停一下",
                "别说了", "别讲了", "闭嘴", "安静", "别吵"
            ),
            synonyms = listOf("停下", "取消", "不要", "中止"),
            extractParam = { "" }
        )

        commandPatterns["查询时间"] = CommandPattern(
            keywords = listOf(
                "几点了", "现在几点", "什么时间", "时间", "现在时间", "告诉我时间",
                "现在几点了", "几点", "几点钟", "现在几点钟", "几点了现在",
                "几点啦", "现在几点啦", "告诉我几点了", "报时",
                "什么几点", "时间是多少", "现在时刻"
            ),
            synonyms = listOf("现在几点", "什么时间", "几点", "几点钟"),
            extractParam = { "" }
        )

        commandPatterns["查询日期"] = CommandPattern(
            keywords = listOf(
                "今天几号", "今天星期几", "日期", "今天日期", "今天是几月几号", "今天是什么日子",
                "礼拜几", "周几", "几号", "几月几号", "今天周几",
                "今天是星期几", "今天是周几", "今天礼拜几", "今天是几号",
                "今天日期是多少", "今天几月几", "几月几", "今天几号了"
            ),
            synonyms = listOf("今天星期几", "今天日期", "几号"),
            extractParam = { "" }
        )

        commandPatterns["播放音乐"] = CommandPattern(
            keywords = listOf(
                "播放音乐", "放歌", "听歌", "播放歌曲", "放首歌", "我想听歌", "来首音乐",
                "播放一下", "放首歌来", "听首歌", "来首歌", "播放个音乐",
                "放个歌", "放音乐", "打开音乐", "打开音乐播放器",
                "网易云", "网易云音乐", "qq音乐", "酷狗", "酷狗音乐", "酷我", "酷我音乐",
                "虾米音乐", "小米音乐", "apple music", "spotify",
                "网易云吧", "网易云音乐吧", "qq音乐吧", "酷狗吧", "酷狗音乐吧",
                "酷我吧", "酷我音乐吧", "虾米音乐吧", "小米音乐吧",
                "听网易云", "听qq音乐", "听酷狗", "听酷我",
                "用网易云", "用qq音乐", "用酷狗", "用酷我",
                "打开网易云", "打开qq音乐", "打开酷狗", "打开酷我",
                "来首网易云", "来首qq音乐", "来首酷狗",
                "网易云来一首", "qq音乐来一首", "酷狗来一首",
                "播放网易云", "播放qq音乐", "播放酷狗", "播放酷我",
                "播放网易云音乐", "播放酷狗音乐", "播放酷我音乐",
                "汽水音乐", "汽水", "咪咕音乐", "咪咕",
                "播放汽水音乐", "播放汽水", "打开汽水音乐", "打开汽水",
                "播放咪咕音乐", "播放咪咕", "打开咪咕音乐", "打开咪咕",
                "汽水音乐吧", "汽水吧", "咪咕音乐吧", "咪咕吧",
                "听汽水", "听咪咕", "用汽水", "用咪咕"
            ),
            synonyms = listOf("放歌", "听歌", "来首歌", "放首歌"),
            extractParam = { input ->
                val musicAppKeywords = listOf(
                    "网易云音乐", "网易云", "qq音乐", "酷狗音乐", "酷狗", 
                    "酷我音乐", "酷我", "虾米音乐", "小米音乐", "apple music", "spotify",
                    "汽水音乐", "汽水", "咪咕音乐", "咪咕"
                )
                val suffixes = SUFFIXES
                
                var result = ""
                
                for (appKeyword in musicAppKeywords) {
                    if (input.contains(appKeyword, ignoreCase = true)) {
                        result = appKeyword
                        break
                    }
                }
                
                if (result.isEmpty()) {
                    val removeKeywords = listOf(
                        "播放音乐", "放歌", "听歌", "播放歌曲", "放首歌", "我想听歌", "来首音乐",
                        "播放一下", "放首歌来", "听首歌", "来首歌", "播放个音乐",
                        "放个歌", "放音乐", "打开音乐", "打开音乐播放器"
                    )
                    result = input
                    for (keyword in removeKeywords) {
                        result = result.replace(keyword, "", ignoreCase = true)
                    }
                }
                
                for (suffix in suffixes) {
                    if (result.endsWith(suffix) && result.length > 1) {
                        result = result.dropLast(1)
                        break
                    }
                }
                
                result.trim()
            }
        )

        commandPatterns["搜索"] = CommandPattern(
            keywords = listOf(
                "搜索", "查一下", "百度一下", "搜一下", "查找", "帮我搜", "帮我查",
                "帮我搜索", "帮我查一下", "网上搜一下", "网上查一下",
                "帮我找一下", "帮我查资料", "查查",
                "搜搜", "搜", "查", "百度", "谷歌", "bing",
                "搜索吧", "查一下吧", "搜一下吧", "百度一下吧",
                "查一下呗", "搜一下呗", "帮我搜吧", "帮我查吧",
                "查个东西", "搜个东西", "查点什么", "搜点什么",
                "帮我找", "找一下", "找找", "搜索一下"
            ),
            synonyms = listOf("查一下", "搜一下", "帮我搜", "帮我查"),
            extractParam = { input ->
                val suffixes = SUFFIXES
                var result = input
                    .replace("搜索一下", "", ignoreCase = true)
                    .replace("搜索", "", ignoreCase = true)
                    .replace("查一下", "", ignoreCase = true)
                    .replace("百度一下", "", ignoreCase = true)
                    .replace("搜一下", "", ignoreCase = true)
                    .replace("查找", "", ignoreCase = true)
                    .replace("帮我搜", "", ignoreCase = true)
                    .replace("帮我查", "", ignoreCase = true)
                    .replace("帮我搜索", "", ignoreCase = true)
                    .replace("帮我查一下", "", ignoreCase = true)
                    .replace("网上搜一下", "", ignoreCase = true)
                    .replace("网上查一下", "", ignoreCase = true)
                    .replace("帮我找一下", "", ignoreCase = true)
                    .replace("帮我查资料", "", ignoreCase = true)
                    .replace("查查", "", ignoreCase = true)
                    .replace("搜搜", "", ignoreCase = true)
                    .replace("百度", "", ignoreCase = true)
                    .replace("谷歌", "", ignoreCase = true)
                    .replace("bing", "", ignoreCase = true)
                    .replace("查个东西", "", ignoreCase = true)
                    .replace("搜个东西", "", ignoreCase = true)
                    .replace("查点什么", "", ignoreCase = true)
                    .replace("搜点什么", "", ignoreCase = true)
                    .replace("帮我找", "", ignoreCase = true)
                    .replace("找一下", "", ignoreCase = true)
                    .replace("找找", "", ignoreCase = true)
                
                for (suffix in suffixes) {
                    if (result.endsWith(suffix) && result.length > 1) {
                        result = result.dropLast(1)
                        break
                    }
                }
                
                result.trim()
            }
        )

        commandPatterns["拍照"] = CommandPattern(
            keywords = listOf(
                "拍照", "照相", "拍张照", "拍个照", "打开相机", "打开摄像头", "自拍",
                "帮我拍照", "拍一下", "帮我拍一张", "打开摄像机",
                "录像", "开始录像", "录制视频", "拍视频",
                "拍照吧", "照相吧", "拍张照吧", "拍个照吧",
                "来张照片", "来个照片", "拍张照片", "拍个照片",
                "照个相", "照张相", "拍个自拍", "自拍一下",
                "打开照相", "打开拍照", "启动相机", "启动摄像头"
            ),
            synonyms = listOf("照相", "拍张照", "拍一下", "自拍"),
            extractParam = { "" }
        )

        commandPatterns["调节音量"] = CommandPattern(
            keywords = listOf(
                "调大音量", "调小音量", "声音大一点", "声音小一点", "静音", "取消静音", "音量",
                "音量太高", "音量太低", "声音太大", "声音太小", "太吵", "太安静",
                "听不见", "听不到", "震耳朵", "吵死了", "大声点", "小声点",
                "把声音调大", "把声音调小", "声音调大", "声音调小",
                "增加音量", "减小音量", "降低音量", "提高音量",
                "最大音量", "最小音量", "音量最大", "音量最小",
                "安静", "消音", "不要有声音",
                "声音太大了", "声音太小了", "太吵了", "声音太大了",
                "音量太大了", "音量太小了", "响一点", "轻一点",
                "声音响一点", "声音轻一点", "声音再大点", "声音再小点",
                "音量调大", "音量调小", "音量大点", "音量小点",
                "大声一点", "小声一点", "声音大点", "声音小点",
                "调大声", "调小声", "大点声", "小点声",
                "声音调大点吧", "声音调小点吧", "音量调大吧", "音量调小吧",
                "静音吧", "消音吧", "安静点", "别吵了"
            ),
            synonyms = listOf("声音大一点", "声音小一点", "调大音量", "调小音量", "太吵了", "太大了"),
            extractParam = { input ->
                val lowerInput = input.lowercase()
                when {
                    lowerInput.contains("调大") || lowerInput.contains("增大") ||
                    lowerInput.contains("大一点") || lowerInput.contains("大声") ||
                    lowerInput.contains("提高") || lowerInput.contains("增加") ||
                    lowerInput.contains("最大") || lowerInput.contains("太大了") ||
                    lowerInput.contains("太大了") || lowerInput.contains("响一点") ||
                    lowerInput.contains("再大点") || lowerInput.contains("大声点") ||
                    lowerInput.contains("大点声") || lowerInput.contains("大声一点") ||
                    lowerInput.contains("音量大点") || lowerInput.contains("声音大点") -> "up"
                    lowerInput.contains("调小") || lowerInput.contains("减小") ||
                    lowerInput.contains("小一点") || lowerInput.contains("小声") ||
                    lowerInput.contains("降低") || lowerInput.contains("最小") ||
                    lowerInput.contains("太小了") || lowerInput.contains("太小") ||
                    lowerInput.contains("轻一点") || lowerInput.contains("再小点") ||
                    lowerInput.contains("小点声") || lowerInput.contains("小声一点") ||
                    lowerInput.contains("音量小点") || lowerInput.contains("声音小点") -> "down"
                    lowerInput.contains("静音") || lowerInput.contains("消音") ||
                    lowerInput.contains("安静") || lowerInput.contains("不要有声音") ||
                    lowerInput.contains("别吵") -> "mute"
                    else -> ""
                }
            }
        )

        commandPatterns["调节亮度"] = CommandPattern(
            keywords = listOf(
                "调亮", "调暗", "亮度高一点", "亮度低一点", "屏幕太亮", "屏幕太暗",
                "亮度太高", "亮度太低", "刺眼", "看不清", "太黑", "太亮",
                "把屏幕调亮", "把屏幕调暗", "屏幕调亮", "屏幕调暗",
                "增加亮度", "降低亮度", "提高亮度", "减弱亮度",
                "最亮", "最暗", "最暗模式", "明亮一点", "暗一点",
                "屏幕太暗了", "屏幕太亮了", "太暗了", "太亮了",
                "看不清屏幕", "屏幕好暗", "屏幕好亮",
                "亮一点", "暗一点", "再亮一点", "再暗一点",
                "调亮一点", "调暗一点", "屏幕调亮一点", "屏幕调暗一点",
                "亮度调亮", "亮度调暗", "亮度调大", "亮度调小",
                "屏幕亮一点", "屏幕暗一点", "屏幕亮些", "屏幕暗些",
                "调亮吧", "调暗吧", "亮度调亮吧", "亮度调暗吧",
                "太刺眼了", "晃眼睛", "眼睛疼", "亮瞎了"
            ),
            synonyms = listOf("亮度高一点", "亮度低一点", "调亮", "调暗", "太暗了", "太亮了"),
            extractParam = { input ->
                val lowerInput = input.lowercase()
                when {
                    lowerInput.contains("调亮") || lowerInput.contains("变亮") ||
                    lowerInput.contains("亮一点") || lowerInput.contains("太暗") ||
                    lowerInput.contains("看不清") || lowerInput.contains("太黑") ||
                    lowerInput.contains("增加亮度") || lowerInput.contains("提高亮度") ||
                    lowerInput.contains("最亮") || lowerInput.contains("明亮") ||
                    lowerInput.contains("太暗了") || lowerInput.contains("好暗") ||
                    lowerInput.contains("再亮一点") || lowerInput.contains("亮一点") ||
                    lowerInput.contains("亮度调亮") || lowerInput.contains("亮度调大") ||
                    lowerInput.contains("屏幕亮") -> "up"
                    lowerInput.contains("调暗") || lowerInput.contains("变暗") ||
                    lowerInput.contains("暗一点") || lowerInput.contains("太亮") ||
                    lowerInput.contains("刺眼") || lowerInput.contains("晃眼") ||
                    lowerInput.contains("降低亮度") || lowerInput.contains("减弱亮度") ||
                    lowerInput.contains("最暗") || lowerInput.contains("太亮了") ||
                    lowerInput.contains("好亮") || lowerInput.contains("再暗一点") ||
                    lowerInput.contains("亮度调暗") || lowerInput.contains("亮度调小") ||
                    lowerInput.contains("屏幕暗") || lowerInput.contains("眼睛疼") ||
                    lowerInput.contains("亮瞎") -> "down"
                    else -> ""
                }
            }
        )

    }

    fun match(input: String): Pair<String, String>? {
        val normalizedInput = input.lowercase().trim()
        Log.d(TAG, "Matching input: $normalizedInput")

        val noParamCommands = listOf(
            "问候", "自我介绍", "帮助", "停止", "查询时间", "查询日期",
            "拍照", "查看应用列表"
        )
        
        val noParamCommandPatterns: Map<String, List<String>> = mapOf(
            "问候" to listOf("你好", "您好", "哈喽", "hello", "hi", "嗨", "早上好", "下午好", "晚上好", "你好啊", "您好呀", "在吗", "在不在", "早啊", "早安", "午安", "晚安"),
            "自我介绍" to listOf("你是谁", "你叫什么", "介绍一下你自己", "你的名字", "你是什么", "介绍一下你", "你是干嘛的", "你是智能助手吗", "你来自哪里", "你是AI吗", "介绍一下", "你叫啥", "你叫啥名字", "你谁啊", "你是谁啊"),
            "帮助" to listOf("帮助", "help", "怎么用", "怎么使用", "你能做什么", "你会什么", "功能介绍", "使用说明", "有什么功能", "有哪些功能", "你能帮我做什么", "帮帮我", "说明", "使用帮助", "指令", "操作指南", "帮帮我吧", "帮个忙", "帮帮忙", "求助", "你能干嘛", "你会干嘛", "介绍一下功能", "功能有哪些", "使用教程", "怎么操作", "操作方法"),
            "停止" to listOf("停止", "停下", "取消", "算了", "不用了", "结束", "关闭", "退出", "不要", "中止", "暂停", "取消操作", "算了算了", "别了", "不用了吧", "算了吧", "不要了", "停一下", "别说了", "别讲了", "闭嘴", "安静", "别吵"),
            "查询时间" to listOf("几点了", "现在几点", "什么时间", "时间", "现在时间", "告诉我时间", "现在几点了", "几点", "几点钟", "现在几点钟", "几点了现在", "几点啦", "现在几点啦", "告诉我几点了", "报时", "什么几点", "时间是多少", "现在时刻"),
            "查询日期" to listOf("今天几号", "今天星期几", "日期", "今天日期", "今天是几月几号", "今天是什么日子", "礼拜几", "周几", "几号", "几月几号", "今天周几", "今天是星期几", "今天是周几", "今天礼拜几", "今天是几号", "今天日期是多少", "今天几月几", "几月几", "今天几号了"),
            "拍照" to listOf("拍照", "照相", "拍张照", "拍个照", "打开相机", "打开摄像头", "自拍", "帮我拍照", "拍一下", "帮我拍一张", "打开摄像机", "录像", "开始录像", "录制视频", "拍视频", "拍照吧", "照相吧", "拍张照吧", "拍个照吧", "来张照片", "来个照片", "拍张照片", "拍个照片", "照个相", "照张相", "拍个自拍", "自拍一下", "打开照相", "打开拍照", "启动相机", "启动摄像头"),
            "查看应用列表" to listOf("应用列表", "有哪些应用", "什么应用", "已安装应用", "安装了什么", "安装了哪些", "看看应用", "查看应用", "查看应用列表", "看下有哪些app", "手机有哪些应用", "有什么应用", "有哪些app", "已装的app")
        )
        
        for ((commandName, keywords) in noParamCommandPatterns) {
            for (keyword in keywords) {
                if (normalizedInput == keyword.lowercase() || 
                    normalizedInput.startsWith(keyword.lowercase()) ||
                    normalizedInput.endsWith(keyword.lowercase())) {
                    Log.d(TAG, "Exact matched no-param command: $commandName, keyword: $keyword")
                    return Pair(commandName, "")
                }
            }
        }

        val paramCommands = listOf(
            "打开应用", "关闭应用", "发送短信", "拨打电话", 
            "播放音乐", "搜索", "调节音量", "调节亮度"
        )

        for ((commandName, pattern) in commandPatterns) {
            if (commandName in noParamCommands) continue
            
            for (keyword in pattern.keywords) {
                if (normalizedInput.contains(keyword.lowercase())) {
                    if (commandName == "打开应用" || commandName == "关闭应用") {
                        val commonApps = listOf(
                            "微信", "支付宝", "抖音", "淘宝", "qq", "QQ", "微博", "小红书", "哔哩哔哩", "b站",
                            "美团", "饿了么", "拼多多", "京东", "知乎", "今日头条", "百度", "高德地图",
                            "滴滴", "快手", "西瓜视频", "爱奇艺", "优酷", "腾讯视频"
                        )
                        for (app in commonApps) {
                            if (normalizedInput.contains(app.lowercase())) {
                                val param = pattern.extractParam(input)
                                Log.d(TAG, "Matched app command: $commandName, app: $app, param: $param")
                                return Pair(commandName, param)
                            }
                        }
                    } else {
                        val param = pattern.extractParam(input)
                        Log.d(TAG, "Matched command: $commandName, keyword: $keyword, param: $param")
                        return Pair(commandName, param)
                    }
                }
            }
        }

        Log.d(TAG, "No match found for: $normalizedInput")
        return null
    }

    fun matchWithFuzzy(input: String): Pair<String, String>? {
        val normalizedInput = input.lowercase().trim()
        Log.d(TAG, "Fuzzy matching input: $normalizedInput")

        val fuzzyPatterns = listOf(
            Pair("打开.*", "打开应用"),
            Pair("启动.*", "打开应用"),
            Pair("运行.*", "打开应用"),
            Pair("关掉.*", "关闭应用"),
            Pair("退出.*", "关闭应用"),
            Pair("发.*短信.*", "发送短信"),
            Pair("打.*电话.*", "拨打电话"),
            Pair("几点了", "查询时间"),
            Pair("今天.*号", "查询日期"),
            Pair("今天星期.*", "查询日期"),
            Pair("搜索.*", "搜索"),
            Pair("百度.*", "搜索"),
            Pair("查.*", "搜索"),
            Pair("拍照", "拍照"),
            Pair("照相", "拍照"),
            Pair("相机", "拍照"),
            Pair("音量.*", "调节音量"),
            Pair("声音.*", "调节音量"),
            Pair("亮度.*", "调节亮度"),
            Pair("屏幕.*亮", "调节亮度"),
            Pair("设置", "打开设置"),
            Pair("桌面", "回到桌面"),
            Pair("home", "回到桌面"),
            Pair("你好", "问候"),
            Pair("hi", "问候"),
            Pair("帮助", "帮助"),
            Pair("help", "帮助")
        )

        for ((pattern, command) in fuzzyPatterns) {
            if (Regex(pattern).matches(normalizedInput) || normalizedInput.contains(pattern.replace(".*", ""))) {
                val patternObj = commandPatterns[command]
                if (patternObj != null) {
                    val param = patternObj.extractParam(input)
                    Log.d(TAG, "Fuzzy matched command: $command, param: $param")
                    return Pair(command, param)
                }
            }
        }

        return match(input)
    }

    fun registerPattern(commandName: String, pattern: CommandPattern) {
        commandPatterns[commandName] = pattern
    }

    fun getAllCommands(): Map<String, CommandPattern> = commandPatterns.toMap()

    fun getCommandKeywords(commandName: String): List<String> {
        return commandPatterns[commandName]?.keywords ?: emptyList()
    }
}
