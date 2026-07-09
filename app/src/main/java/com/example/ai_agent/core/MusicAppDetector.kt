package com.example.ai_agent.core

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.MediaMetadataRetriever
import android.net.Uri

object MusicAppDetector {

    private val MUSIC_PACKAGE_KEYWORDS = listOf(
        "music", "player", "audio", "song", "播放", "音乐", "听歌",
        "网易云", "qq音乐", "酷狗", "酷我", "虾米", "小米音乐",
        "apple music", "spotify", "pandora", "amazon music"
    )

    data class MusicApp(
        val packageName: String,
        val appName: String,
        val isDefault: Boolean = false
    )

    fun detectMusicApps(context: Context): List<MusicApp> {
        val pm = context.packageManager
        val installedApps = pm.getInstalledApplications(PackageManager.GET_META_DATA)
        
        val musicApps = mutableListOf<MusicApp>()

        for (app in installedApps) {
            try {
                val packageName = app.packageName.lowercase()
                val appName = pm.getApplicationLabel(app).toString().lowercase()

                val isMusicApp = MUSIC_PACKAGE_KEYWORDS.any { keyword ->
                    packageName.contains(keyword) || appName.contains(keyword)
                }

                if (isMusicApp && isLaunchable(pm, app.packageName)) {
                    val musicApp = MusicApp(
                        packageName = app.packageName,
                        appName = pm.getApplicationLabel(app).toString(),
                        isDefault = packageName.contains("music") || packageName.contains("player")
                    )
                    musicApps.add(musicApp)
                }
            } catch (e: Exception) {
                // Skip problematic apps
            }
        }

        // Sort by default status
        return musicApps.sortedByDescending { it.isDefault }
    }

    private fun isLaunchable(pm: PackageManager, packageName: String): Boolean {
        return try {
            val intent = pm.getLaunchIntentForPackage(packageName)
            intent != null
        } catch (e: Exception) {
            false
        }
    }

    fun openMusicApp(context: Context, packageName: String): Boolean {
        return try {
            val intent = context.packageManager.getLaunchIntentForPackage(packageName)
            if (intent != null) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
                true
            } else {
                openAppWithMusicIntent(context, packageName)
            }
        } catch (e: Exception) {
            openAppWithMusicIntent(context, packageName)
        }
    }

    private fun openAppWithMusicIntent(context: Context, packageName: String): Boolean {
        return try {
            val intent = Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_LAUNCHER)
                setPackage(packageName)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (e: Exception) {
            try {
                val intent = Intent(Intent.ACTION_VIEW).apply {
                    data = Uri.parse("https://music.example.com")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    setPackage(packageName)
                }
                context.startActivity(intent)
                true
            } catch (e2: Exception) {
                false
            }
        }
    }

    fun autoPlayMusic(context: Context): Boolean {
        return try {
            val intent = Intent("android.media.action.MEDIA_PLAY_FROM_SEARCH").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (e: Exception) {
            try {
                val intent = Intent(Intent.ACTION_VIEW).apply {
                    type = "audio/*"
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
                true
            } catch (e2: Exception) {
                false
            }
        }
    }

    fun buildMusicAppSelectionMessage(apps: List<MusicApp>): String {
        if (apps.isEmpty()) {
            return "未找到音乐应用"
        }
        
        val appNames = apps.take(3).joinToString(", ") { it.appName }
        return "请问您想打开哪个音乐应用？$appNames"
    }

    fun findAppByName(name: String, apps: List<MusicApp>): MusicApp? {
        if (name.isEmpty() || apps.isEmpty()) return null
        
        val lowerName = name.lowercase().trim()
        
        // 精确匹配
        for (app in apps) {
            if (app.appName.lowercase() == lowerName) {
                return app
            }
        }
        
        // 模糊匹配
        for (app in apps) {
            val appNameLower = app.appName.lowercase()
            if (appNameLower.contains(lowerName) || lowerName.contains(appNameLower)) {
                return app
            }
        }
        
        // 关键词匹配 - 支持更多简写
        val keywordMap = mapOf(
            "网易云" to listOf("网易云音乐", "网易云"),
            "网易云音乐" to listOf("网易云音乐", "网易云"),
            "qq音乐" to listOf("QQ音乐", "qq音乐"),
            "qq" to listOf("QQ音乐", "qq音乐"),
            "酷狗" to listOf("酷狗音乐", "酷狗"),
            "酷狗音乐" to listOf("酷狗音乐", "酷狗"),
            "酷我" to listOf("酷我音乐", "酷我"),
            "酷我音乐" to listOf("酷我音乐", "酷我"),
            "虾米" to listOf("虾米音乐", "虾米"),
            "虾米音乐" to listOf("虾米音乐", "虾米"),
            "apple" to listOf("Apple Music", "apple music"),
            "apple music" to listOf("Apple Music", "apple music"),
            "spotify" to listOf("Spotify", "spotify"),
            "小米" to listOf("小米音乐", "小米音乐"),
            "小米音乐" to listOf("小米音乐", "小米音乐"),
            "汽水" to listOf("汽水音乐", "汽水"),
            "汽水音乐" to listOf("汽水音乐", "汽水"),
            "咪咕" to listOf("咪咕音乐", "咪咕"),
            "咪咕音乐" to listOf("咪咕音乐", "咪咕")
        )
        
        for ((keyword, fullNames) in keywordMap) {
            if (lowerName.contains(keyword) || keyword.contains(lowerName)) {
                for (app in apps) {
                    for (fullName in fullNames) {
                        if (app.appName.contains(fullName, ignoreCase = true) || 
                            app.appName.lowercase().contains(fullName.lowercase())) {
                            return app
                        }
                    }
                }
            }
        }
        
        return null
    }

    fun parseUserSelection(response: String, apps: List<MusicApp>): MusicApp? {
        val lowerResponse = response.lowercase()
        
        // Try to match by name
        for (app in apps) {
            if (lowerResponse.contains(app.appName.lowercase())) {
                return app
            }
        }

        // Keyword matching for common music apps
        val keywordMap = mapOf(
            "网易云" to listOf("网易云音乐", "网易云"),
            "qq" to listOf("QQ音乐", "qq音乐"),
            "酷狗" to listOf("酷狗音乐", "酷狗"),
            "酷我" to listOf("酷我音乐", "酷我"),
            "虾米" to listOf("虾米音乐", "虾米"),
            "apple" to listOf("Apple Music", "apple music"),
            "spotify" to listOf("Spotify", "spotify"),
            "小米" to listOf("小米音乐", "小米音乐"),
            "汽水" to listOf("汽水音乐", "汽水"),
            "咪咕" to listOf("咪咕音乐", "咪咕")
        )
        
        for ((keyword, fullNames) in keywordMap) {
            if (lowerResponse.contains(keyword)) {
                for (app in apps) {
                    for (fullName in fullNames) {
                        if (app.appName.contains(fullName, ignoreCase = true)) {
                            return app
                        }
                    }
                }
            }
        }

        // Try to match by index
        val firstKeywords = listOf("第一个", "第一个应用", "第一个吧", "1", "一")
        if (firstKeywords.any { lowerResponse.contains(it) } && apps.isNotEmpty()) {
            return apps[0]
        }

        val secondKeywords = listOf("第二个", "2", "二")
        if (secondKeywords.any { lowerResponse.contains(it) } && apps.size > 1) {
            return apps[1]
        }

        val thirdKeywords = listOf("第三个", "3", "三")
        if (thirdKeywords.any { lowerResponse.contains(it) } && apps.size > 2) {
            return apps[2]
        }

        // Default to first app if there's only one
        if (apps.size == 1) {
            return apps[0]
        }

        return null
    }
}
