package com.example.ai_agent.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.util.Log
import com.example.ai_agent.service.FloatingWindowService

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Log.d("BootReceiver", "收到广播: ${intent.action}")
        
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            Log.d("BootReceiver", "系统启动完成，准备启动悬浮窗服务")
            
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(context)) {
                Log.w("BootReceiver", "悬浮窗权限未授予，无法自动启动悬浮窗")
                return
            }
            
            val serviceIntent = Intent(context, FloatingWindowService::class.java)
            
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                Log.d("BootReceiver", "使用startForegroundService启动悬浮窗服务")
                context.startForegroundService(serviceIntent)
            } else {
                Log.d("BootReceiver", "使用startService启动悬浮窗服务")
                context.startService(serviceIntent)
            }
        }
    }
}
