package com.example.ai_agent.core

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import com.example.ai_agent.service.FloatingWindowService

object ActionExecutor {
    
    private fun startFloatingWindowIfNeeded(context: Context) {
        Log.d("ActionExecutor", "检查并启动悬浮窗服务")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(context)) {
            Log.w("ActionExecutor", "悬浮窗权限未授予，无法启动悬浮窗")
            return
        }
        
        val intent = Intent(context, FloatingWindowService::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.startForegroundService(intent)
        } else {
            context.startService(intent)
        }
        Log.d("ActionExecutor", "悬浮窗服务已启动")
    }
    
    fun openApp(context: Context, appName: String): Boolean {
        try {
            Log.d("ActionExecutor", "========== 开始打开应用: $appName ==========")
            
            val packageManager = context.packageManager
            
            Log.d("ActionExecutor", "第一步：获取所有可启动的应用")
            val launcherIntent = Intent(Intent.ACTION_MAIN)
            launcherIntent.addCategory(Intent.CATEGORY_LAUNCHER)
            val resolveInfoList = packageManager.queryIntentActivities(launcherIntent, 0)
            
            Log.d("ActionExecutor", "找到 ${resolveInfoList.size} 个可启动的应用")
            
            Log.d("ActionExecutor", "第二步：尝试精确匹配应用名称")
            for (resolveInfo in resolveInfoList) {
                val activityLabel = resolveInfo.loadLabel(packageManager).toString()
                val packageName = resolveInfo.activityInfo.packageName
                val activityName = resolveInfo.activityInfo.name
                
                Log.d("ActionExecutor", "检查应用: $activityLabel")
                
                if (activityLabel.equals(appName, ignoreCase = true)) {
                    Log.d("ActionExecutor", "精确匹配成功: $activityLabel, 包名: $packageName")
                    try {
                        startFloatingWindowIfNeeded(context)
                        
                        val intent = Intent(Intent.ACTION_MAIN)
                        intent.addCategory(Intent.CATEGORY_LAUNCHER)
                        intent.setClassName(packageName, activityName)
                        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        context.startActivity(intent)
                        Log.d("ActionExecutor", "成功打开应用: $activityLabel")
                        return true
                    } catch (e: Exception) {
                        Log.e("ActionExecutor", "打开应用失败: ${e.message}", e)
                    }
                }
            }
            
            Log.d("ActionExecutor", "第三步：尝试模糊匹配应用名称")
            val matchedApps = mutableListOf<Triple<String, String, String>>()
            
            for (resolveInfo in resolveInfoList) {
                val activityLabel = resolveInfo.loadLabel(packageManager).toString()
                val packageName = resolveInfo.activityInfo.packageName
                val activityName = resolveInfo.activityInfo.name
                
                if (activityLabel.contains(appName, ignoreCase = true)) {
                    matchedApps.add(Triple(activityLabel, packageName, activityName))
                    Log.d("ActionExecutor", "模糊匹配成功: $activityLabel, 包名: $packageName")
                }
            }
            
            if (matchedApps.isNotEmpty()) {
                val (appLabel, packageName, activityName) = matchedApps[0]
                Log.d("ActionExecutor", "尝试打开匹配的应用: $appLabel, 包名: $packageName")
                try {
                    startFloatingWindowIfNeeded(context)
                    
                    val intent = Intent(Intent.ACTION_MAIN)
                    intent.addCategory(Intent.CATEGORY_LAUNCHER)
                    intent.setClassName(packageName, activityName)
                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(intent)
                    Log.d("ActionExecutor", "成功打开应用: $appLabel")
                    return true
                } catch (e: Exception) {
                    Log.e("ActionExecutor", "打开应用失败: ${e.message}", e)
                }
            }
            
            Log.d("ActionExecutor", "第四步：尝试通过包名打开应用")
            val launchIntent = packageManager.getLaunchIntentForPackage(appName)
            if (launchIntent != null) {
                Log.d("ActionExecutor", "找到包名对应的应用: $appName")
                try {
                    startFloatingWindowIfNeeded(context)
                    
                    launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(launchIntent)
                    Log.d("ActionExecutor", "成功打开应用: $appName")
                    return true
                } catch (e: Exception) {
                    Log.e("ActionExecutor", "打开应用失败: ${e.message}", e)
                }
            }
            
            Log.e("ActionExecutor", "========== 未找到应用: $appName ==========")
            return false
        } catch (e: Exception) {
            Log.e("ActionExecutor", "打开应用时发生异常: ${e.message}", e)
            return false
        }
    }
    
    fun sendSms(context: Context, recipient: String, message: String): Boolean {
        Log.d("ActionExecutor", "尝试发送短信给: $recipient, 内容: $message")
        val uri = Uri.parse("smsto:$recipient")
        val intent = Intent(Intent.ACTION_SENDTO, uri)
        intent.putExtra("sms_body", message)
        if (intent.resolveActivity(context.packageManager) != null) {
            startFloatingWindowIfNeeded(context)
            Log.d("ActionExecutor", "发送短信成功")
            context.startActivity(intent)
            return true
        }
        Log.e("ActionExecutor", "无法发送短信，无可用的短信应用")
        return false
    }
    
    fun makeCall(context: Context, number: String): Boolean {
        Log.d("ActionExecutor", "尝试拨打电话: $number")
        val uri = Uri.parse("tel:$number")
        val intent = Intent(Intent.ACTION_DIAL, uri)
        if (intent.resolveActivity(context.packageManager) != null) {
            startFloatingWindowIfNeeded(context)
            Log.d("ActionExecutor", "拨打电话成功")
            context.startActivity(intent)
            return true
        }
        Log.e("ActionExecutor", "无法拨打电话，无可用的拨号应用")
        return false
    }
    
    fun getInstalledApps(context: Context): List<Pair<String, String>> {
        Log.d("ActionExecutor", "获取已安装应用列表")
        val apps = mutableListOf<Pair<String, String>>()
        val packageManager = context.packageManager
        val installedApps = packageManager.getInstalledApplications(0)
        
        for (app in installedApps) {
            val appLabel = app.loadLabel(packageManager).toString()
            val packageName = app.packageName
            apps.add(Pair(appLabel, packageName))
        }
        
        Log.d("ActionExecutor", "获取到 ${apps.size} 个已安装应用")
        return apps
    }
    
    fun goHome(context: Context): Boolean {
        return try {
            Log.d("ActionExecutor", "正在返回桌面")
            val intent = Intent(Intent.ACTION_MAIN)
            intent.addCategory(Intent.CATEGORY_HOME)
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            Log.d("ActionExecutor", "返回桌面成功")
            true
        } catch (e: Exception) {
            Log.e("ActionExecutor", "返回桌面失败: ${e.message}")
            false
        }
    }
    
    fun goBack(context: Context): Boolean {
        return try {
            Log.d("ActionExecutor", "正在执行返回操作")
            
            try {
                Runtime.getRuntime().exec("input keyevent 4")
                Log.d("ActionExecutor", "通过KeyEvent返回成功")
                return true
            } catch (e: Exception) {
                Log.w("ActionExecutor", "KeyEvent返回失败，尝试备用方案: ${e.message}")
            }
            
            try {
                val accessibilityManager = context.getSystemService(Context.ACCESSIBILITY_SERVICE)
                if (accessibilityManager != null) {
                    val performGlobalAction = accessibilityManager.javaClass.getMethod(
                        "performGlobalAction",
                        Int::class.java
                    )
                    val result = performGlobalAction.invoke(accessibilityManager, 1) as Boolean
                    if (result) {
                        Log.d("ActionExecutor", "通过无障碍服务返回成功")
                        return true
                    }
                }
            } catch (e: Exception) {
                Log.w("ActionExecutor", "无障碍服务返回失败: ${e.message}")
            }
            
            Log.w("ActionExecutor", "所有返回方法都失败")
            false
        } catch (e: Exception) {
            Log.e("ActionExecutor", "返回操作失败: ${e.message}")
            false
        }
    }
}
