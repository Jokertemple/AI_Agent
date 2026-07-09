package com.example.ai_agent.core

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

class PermissionHelper(private val context: Context) {
    
    companion object {
        private const val TAG = "PermissionHelper"
        
        const val REQUEST_CODE_SMS = 1001
        const val REQUEST_CODE_CALL = 1002
        const val REQUEST_CODE_CAMERA = 1003
        const val REQUEST_CODE_WRITE_SETTINGS = 1004
        const val REQUEST_CODE_OVERLAY = 1005
        const val REQUEST_CODE_READ_CONTACTS = 1006
        const val REQUEST_CODE_STORAGE = 1007
    }
    
    fun hasStoragePermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            context.getExternalFilesDir(null)?.let { dir ->
                dir.exists()
            } ?: false
        } else {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.WRITE_EXTERNAL_STORAGE
            ) == PackageManager.PERMISSION_GRANTED
        }
    }
    
    fun hasAllFilesAccess(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            android.os.Environment.isExternalStorageManager()
        } else {
            true
        }
    }
    
    fun requestAllFilesAccessPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try {
                val intent = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION)
                intent.data = Uri.parse("package:${context.packageName}")
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
            } catch (e: Exception) {
                val intent = Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
            }
        }
    }
    
    fun hasContactsPermission(): Boolean {
        return ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED
    }
    
    fun hasSmsPermission(): Boolean {
        return ContextCompat.checkSelfPermission(context, Manifest.permission.SEND_SMS) == PackageManager.PERMISSION_GRANTED
    }
    
    fun hasCallPermission(): Boolean {
        return ContextCompat.checkSelfPermission(context, Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED
    }
    
    fun hasCameraPermission(): Boolean {
        return ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
    }
    
    fun hasWriteSettingsPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Settings.System.canWrite(context)
        } else {
            true
        }
    }
    
    fun hasOverlayPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Settings.canDrawOverlays(context)
        } else {
            true
        }
    }
    
    fun requestContactsPermission(activity: Activity) {
        ActivityCompat.requestPermissions(
            activity,
            arrayOf(Manifest.permission.READ_CONTACTS),
            REQUEST_CODE_READ_CONTACTS
        )
    }
    
    fun requestSmsPermission(activity: Activity) {
        ActivityCompat.requestPermissions(
            activity,
            arrayOf(Manifest.permission.SEND_SMS),
            REQUEST_CODE_SMS
        )
    }
    
    fun requestCallPermission(activity: Activity) {
        ActivityCompat.requestPermissions(
            activity,
            arrayOf(Manifest.permission.CALL_PHONE),
            REQUEST_CODE_CALL
        )
    }
    
    fun requestCameraPermission(activity: Activity) {
        ActivityCompat.requestPermissions(
            activity,
            arrayOf(Manifest.permission.CAMERA),
            REQUEST_CODE_CAMERA
        )
    }
    
    fun requestWriteSettingsPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val intent = Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS)
            intent.data = Uri.parse("package:${context.packageName}")
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }
    }
    
    fun requestOverlayPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:${context.packageName}")
            )
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }
    }
    
    fun getPermissionStatus(): Map<String, Boolean> {
        return mapOf(
            "录音" to hasRecordAudioPermission(),
            "短信" to hasSmsPermission(),
            "电话" to hasCallPermission(),
            "相机" to hasCameraPermission(),
            "设置" to hasWriteSettingsPermission(),
            "悬浮窗" to hasOverlayPermission(),
            "通讯录" to hasContactsPermission()
        )
    }
    
    fun hasRecordAudioPermission(): Boolean {
        return ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    }
    
    fun getPermissionDescription(permission: String): String {
        return when (permission) {
            "录音" -> "语音识别需要录音权限"
            "短信" -> "发送短信需要短信权限"
            "电话" -> "拨打电话需要电话权限"
            "相机" -> "拍照需要相机权限"
            "设置" -> "调节亮度需要设置权限"
            "悬浮窗" -> "悬浮窗显示需要悬浮窗权限"
            "通讯录" -> "搜索联系人需要通讯录权限"
            else -> "需要相关权限"
        }
    }
    
    fun requestPermissionByType(permissionType: String, activity: Activity? = null) {
        when (permissionType) {
            "录音" -> {
                if (activity != null) {
                    ActivityCompat.requestPermissions(
                        activity,
                        arrayOf(Manifest.permission.RECORD_AUDIO),
                        200
                    )
                }
            }
            "短信" -> {
                if (activity != null) {
                    requestSmsPermission(activity)
                }
            }
            "电话" -> {
                if (activity != null) {
                    requestCallPermission(activity)
                }
            }
            "相机" -> {
                if (activity != null) {
                    requestCameraPermission(activity)
                }
            }
            "设置" -> requestWriteSettingsPermission()
            "悬浮窗" -> requestOverlayPermission()
            "通讯录" -> {
                if (activity != null) {
                    requestContactsPermission(activity)
                }
            }
        }
    }
}
