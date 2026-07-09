package com.example.ai_agent.core

import android.app.ActivityManager
import android.content.Context
import android.os.Debug
import android.os.Process
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class MemoryInfo(
    val timestamp: Long = System.currentTimeMillis(),
    val totalMemory: Long = 0,
    val freeMemory: Long = 0,
    val usedMemory: Long = 0,
    val maxMemory: Long = 0,
    val nativeTotalMemory: Long = 0,
    val nativeFreeMemory: Long = 0,
    val nativeUsedMemory: Long = 0,
    val dalvikTotalMemory: Long = 0,
    val dalvikFreeMemory: Long = 0,
    val dalvikUsedMemory: Long = 0,
    val memoryPressure: MemoryPressure = MemoryPressure.NORMAL,
    val peakMemory: Long = 0,
    val availableDeviceMemory: Long = 0,
    val totalDeviceMemory: Long = 0,
    val lowMemory: Boolean = false
)

enum class MemoryPressure {
    LOW,
    NORMAL,
    HIGH,
    CRITICAL
}

data class MemorySnapshot(
    val id: Long,
    val timestamp: Long,
    val usedMemoryMB: Double,
    val nativeUsedMB: Double,
    val dalvikUsedMB: Double,
    val memoryPressure: MemoryPressure,
    val note: String = ""
)

object MemoryMonitor {
    
    private const val TAG = "MemoryMonitor"
    private const val MONITOR_INTERVAL_MS = 1000L
    
    private var context: Context? = null
    private var activityManager: ActivityManager? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    
    private val _currentMemoryInfo = MutableStateFlow<MemoryInfo>(MemoryInfo())
    val currentMemoryInfo: StateFlow<MemoryInfo> = _currentMemoryInfo.asStateFlow()
    
    private val _memoryHistory = MutableStateFlow<List<MemorySnapshot>>(emptyList())
    val memoryHistory: StateFlow<List<MemorySnapshot>> = _memoryHistory.asStateFlow()
    
    private val _peakMemory = MutableStateFlow(0L)
    val peakMemory: StateFlow<Long> = _peakMemory.asStateFlow()
    
    private var isMonitoring = false
    private var snapshotId = 0L
    
    private val dateFormat = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
    
    fun init(ctx: Context) {
        context = ctx.applicationContext
        activityManager = ctx.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        Log.d(TAG, "MemoryMonitor initialized")
    }
    
    fun startMonitoring() {
        if (isMonitoring) {
            Log.d(TAG, "Already monitoring")
            return
        }
        
        isMonitoring = true
        Log.d(TAG, "Starting memory monitoring")
        
        scope.launch {
            while (isActive && isMonitoring) {
                updateMemoryInfo()
                delay(MONITOR_INTERVAL_MS)
            }
        }
    }
    
    fun stopMonitoring() {
        isMonitoring = false
        Log.d(TAG, "Stopped memory monitoring")
    }
    
    private fun updateMemoryInfo() {
        val ctx = context ?: return
        val am = activityManager ?: return
        
        try {
            val runtime = Runtime.getRuntime()
            val memoryInfo = ActivityManager.MemoryInfo()
            am.getMemoryInfo(memoryInfo)
            
            val debugMemoryInfo = Debug.MemoryInfo()
            Debug.getMemoryInfo(debugMemoryInfo)
            
            val totalMemory = runtime.totalMemory()
            val freeMemory = runtime.freeMemory()
            val usedMemory = totalMemory - freeMemory
            val maxMemory = runtime.maxMemory()
            
            val nativeTotal = debugMemoryInfo.nativePss * 1024L
            val nativeFree = debugMemoryInfo.nativePrivateDirty * 1024L
            val nativeUsed = nativeTotal - nativeFree
            
            val dalvikTotal = debugMemoryInfo.dalvikPss * 1024L
            val dalvikFree = debugMemoryInfo.dalvikPrivateDirty * 1024L
            val dalvikUsed = dalvikTotal - dalvikFree
            
            val pressure = calculateMemoryPressure(usedMemory, maxMemory, memoryInfo.availMem, memoryInfo.totalMem)
            
            val currentPeak = _peakMemory.value
            if (usedMemory > currentPeak) {
                _peakMemory.value = usedMemory
            }
            
            val info = MemoryInfo(
                timestamp = System.currentTimeMillis(),
                totalMemory = totalMemory,
                freeMemory = freeMemory,
                usedMemory = usedMemory,
                maxMemory = maxMemory,
                nativeTotalMemory = nativeTotal,
                nativeFreeMemory = nativeFree,
                nativeUsedMemory = nativeUsed,
                dalvikTotalMemory = dalvikTotal,
                dalvikFreeMemory = dalvikFree,
                dalvikUsedMemory = dalvikUsed,
                memoryPressure = pressure,
                peakMemory = _peakMemory.value,
                availableDeviceMemory = memoryInfo.availMem,
                totalDeviceMemory = memoryInfo.totalMem,
                lowMemory = memoryInfo.lowMemory
            )
            
            _currentMemoryInfo.value = info
            
        } catch (e: Exception) {
            Log.e(TAG, "Error updating memory info: ${e.message}", e)
        }
    }
    
    private fun calculateMemoryPressure(
        usedMemory: Long,
        maxMemory: Long,
        availableDeviceMemory: Long,
        totalDeviceMemory: Long
    ): MemoryPressure {
        val usedRatio = usedMemory.toDouble() / maxMemory.toDouble()
        val deviceUsedRatio = 1.0 - (availableDeviceMemory.toDouble() / totalDeviceMemory.toDouble())
        
        return when {
            usedRatio > 0.9 || deviceUsedRatio > 0.95 -> MemoryPressure.CRITICAL
            usedRatio > 0.75 || deviceUsedRatio > 0.85 -> MemoryPressure.HIGH
            usedRatio > 0.5 || deviceUsedRatio > 0.7 -> MemoryPressure.NORMAL
            else -> MemoryPressure.LOW
        }
    }
    
    fun takeSnapshot(note: String = ""): MemorySnapshot {
        val info = _currentMemoryInfo.value
        val snapshot = MemorySnapshot(
            id = ++snapshotId,
            timestamp = info.timestamp,
            usedMemoryMB = bytesToMB(info.usedMemory),
            nativeUsedMB = bytesToMB(info.nativeUsedMemory),
            dalvikUsedMB = bytesToMB(info.dalvikUsedMemory),
            memoryPressure = info.memoryPressure,
            note = note
        )
        
        val history = _memoryHistory.value.toMutableList()
        history.add(snapshot)
        if (history.size > 100) {
            history.removeAt(0)
        }
        _memoryHistory.value = history
        
        Log.d(TAG, "Snapshot taken: ${snapshot.usedMemoryMB}MB, pressure: ${snapshot.memoryPressure}")
        return snapshot
    }
    
    fun clearHistory() {
        _memoryHistory.value = emptyList()
        snapshotId = 0
        Log.d(TAG, "Memory history cleared")
    }
    
    fun triggerGC() {
        Log.d(TAG, "Triggering GC")
        System.gc()
        Runtime.getRuntime().gc()
        updateMemoryInfo()
    }
    
    fun getMemoryReport(): String {
        val info = _currentMemoryInfo.value
        val sb = StringBuilder()
        
        sb.appendLine("=== 内存监控报告 ===")
        sb.appendLine("时间: ${dateFormat.format(Date(info.timestamp))}")
        sb.appendLine()
        sb.appendLine("【应用内存】")
        sb.appendLine("  已用: ${formatBytes(info.usedMemory)}")
        sb.appendLine("  空闲: ${formatBytes(info.freeMemory)}")
        sb.appendLine("  总计: ${formatBytes(info.totalMemory)}")
        sb.appendLine("  最大: ${formatBytes(info.maxMemory)}")
        sb.appendLine("  峰值: ${formatBytes(info.peakMemory)}")
        sb.appendLine()
        sb.appendLine("【Native内存】")
        sb.appendLine("  已用: ${formatBytes(info.nativeUsedMemory)}")
        sb.appendLine("  总计: ${formatBytes(info.nativeTotalMemory)}")
        sb.appendLine()
        sb.appendLine("【Dalvik内存】")
        sb.appendLine("  已用: ${formatBytes(info.dalvikUsedMemory)}")
        sb.appendLine("  总计: ${formatBytes(info.dalvikTotalMemory)}")
        sb.appendLine()
        sb.appendLine("【设备内存】")
        sb.appendLine("  可用: ${formatBytes(info.availableDeviceMemory)}")
        sb.appendLine("  总计: ${formatBytes(info.totalDeviceMemory)}")
        sb.appendLine("  低内存: ${if (info.lowMemory) "是" else "否"}")
        sb.appendLine()
        sb.appendLine("【内存压力】")
        sb.appendLine("  状态: ${getPressureText(info.memoryPressure)}")
        
        return sb.toString()
    }
    
    fun bytesToMB(bytes: Long): Double {
        return bytes.toDouble() / (1024 * 1024)
    }
    
    fun formatBytes(bytes: Long): String {
        return when {
            bytes < 1024 -> "$bytes B"
            bytes < 1024 * 1024 -> String.format("%.2f KB", bytes / 1024.0)
            bytes < 1024 * 1024 * 1024 -> String.format("%.2f MB", bytes / (1024.0 * 1024))
            else -> String.format("%.2f GB", bytes / (1024.0 * 1024 * 1024))
        }
    }
    
    fun getPressureText(pressure: MemoryPressure): String {
        return when (pressure) {
            MemoryPressure.LOW -> "低"
            MemoryPressure.NORMAL -> "正常"
            MemoryPressure.HIGH -> "高"
            MemoryPressure.CRITICAL -> "危险"
        }
    }
    
    fun getPressureColor(pressure: MemoryPressure): Long {
        return when (pressure) {
            MemoryPressure.LOW -> 0xFF4CAF50
            MemoryPressure.NORMAL -> 0xFF2196F3
            MemoryPressure.HIGH -> 0xFFFF9800
            MemoryPressure.CRITICAL -> 0xFFF44336
        }
    }
    
    fun release() {
        stopMonitoring()
        context = null
        activityManager = null
    }
}
