package com.example.ai_agent.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.ai_agent.core.MemoryMonitor
import com.example.ai_agent.core.MemoryPressure
import com.example.ai_agent.core.MemorySnapshot
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun MemoryMonitorDialog(
    onDismiss: () -> Unit
) {
    val memoryInfo by MemoryMonitor.currentMemoryInfo.collectAsStateWithLifecycle()
    val memoryHistory by MemoryMonitor.memoryHistory.collectAsStateWithLifecycle()
    
    var autoRefresh by remember { mutableStateOf(true) }
    
    LaunchedEffect(autoRefresh) {
        if (autoRefresh) {
            MemoryMonitor.startMonitoring()
        } else {
            MemoryMonitor.stopMonitoring()
        }
    }
    
    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.85f),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "内存监控",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold
                    )
                    
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("自动刷新", fontSize = 12.sp)
                        Spacer(modifier = Modifier.width(4.dp))
                        Switch(
                            checked = autoRefresh,
                            onCheckedChange = { autoRefresh = it },
                            modifier = Modifier.height(24.dp)
                        )
                    }
                }
                
                Spacer(modifier = Modifier.height(12.dp))
                
                MemoryStatusCard(memoryInfo.usedMemory, memoryInfo.maxMemory, memoryInfo.memoryPressure)
                
                Spacer(modifier = Modifier.height(12.dp))
                
                MemoryDetailCard(
                    totalMemory = memoryInfo.totalMemory,
                    freeMemory = memoryInfo.freeMemory,
                    usedMemory = memoryInfo.usedMemory,
                    maxMemory = memoryInfo.maxMemory,
                    peakMemory = memoryInfo.peakMemory,
                    nativeUsedMemory = memoryInfo.nativeUsedMemory,
                    dalvikUsedMemory = memoryInfo.dalvikUsedMemory,
                    availableDeviceMemory = memoryInfo.availableDeviceMemory,
                    totalDeviceMemory = memoryInfo.totalDeviceMemory,
                    lowMemory = memoryInfo.lowMemory
                )
                
                Spacer(modifier = Modifier.height(12.dp))
                
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { MemoryMonitor.triggerGC() },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.secondary
                        )
                    ) {
                        Text("执行GC", fontSize = 12.sp)
                    }
                    
                    Button(
                        onClick = { MemoryMonitor.takeSnapshot("手动快照") },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.tertiary
                        )
                    ) {
                        Text("快照", fontSize = 12.sp)
                    }
                    
                    Button(
                        onClick = { MemoryMonitor.clearHistory() },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error
                        )
                    ) {
                        Text("清空历史", fontSize = 12.sp)
                    }
                }
                
                Spacer(modifier = Modifier.height(12.dp))
                
                Text(
                    text = "快照历史 (${memoryHistory.size})",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
                
                Spacer(modifier = Modifier.height(8.dp))
                
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(memoryHistory.reversed()) { snapshot ->
                        SnapshotItem(snapshot)
                    }
                }
                
                Spacer(modifier = Modifier.height(8.dp))
                
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.align(Alignment.End)
                ) {
                    Text("关闭")
                }
            }
        }
    }
}

@Composable
fun MemoryStatusCard(
    usedMemory: Long,
    maxMemory: Long,
    pressure: MemoryPressure
) {
    val usedMB = MemoryMonitor.bytesToMB(usedMemory)
    val maxMB = MemoryMonitor.bytesToMB(maxMemory)
    val progress = (usedMemory.toFloat() / maxMemory.toFloat()).coerceIn(0f, 1f)
    
    val pressureColor = Color(MemoryMonitor.getPressureColor(pressure))
    
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Column(
            modifier = Modifier.padding(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "内存使用",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
                
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .background(pressureColor, RoundedCornerShape(4.dp))
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = MemoryMonitor.getPressureText(pressure),
                        fontSize = 12.sp,
                        color = pressureColor
                    )
                }
            }
            
            Spacer(modifier = Modifier.height(8.dp))
            
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp),
                color = pressureColor,
                trackColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.2f)
            )
            
            Spacer(modifier = Modifier.height(4.dp))
            
            Text(
                text = "${String.format("%.1f", usedMB)} MB / ${String.format("%.1f", maxMB)} MB (${String.format("%.1f", progress * 100)}%)",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun MemoryDetailCard(
    totalMemory: Long,
    freeMemory: Long,
    usedMemory: Long,
    maxMemory: Long,
    peakMemory: Long,
    nativeUsedMemory: Long,
    dalvikUsedMemory: Long,
    availableDeviceMemory: Long,
    totalDeviceMemory: Long,
    lowMemory: Boolean
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        )
    ) {
        Column(
            modifier = Modifier.padding(12.dp)
        ) {
            Text(
                text = "详细数据",
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold
            )
            
            Spacer(modifier = Modifier.height(8.dp))
            
            val dateFormat = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
            
            MemoryDetailRow("应用已用", MemoryMonitor.formatBytes(usedMemory))
            MemoryDetailRow("应用空闲", MemoryMonitor.formatBytes(freeMemory))
            MemoryDetailRow("应用总计", MemoryMonitor.formatBytes(totalMemory))
            MemoryDetailRow("最大可用", MemoryMonitor.formatBytes(maxMemory))
            MemoryDetailRow("历史峰值", MemoryMonitor.formatBytes(peakMemory), highlight = true)
            
            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
            
            MemoryDetailRow("Native已用", MemoryMonitor.formatBytes(nativeUsedMemory))
            MemoryDetailRow("Dalvik已用", MemoryMonitor.formatBytes(dalvikUsedMemory))
            
            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
            
            MemoryDetailRow("设备可用", MemoryMonitor.formatBytes(availableDeviceMemory))
            MemoryDetailRow("设备总计", MemoryMonitor.formatBytes(totalDeviceMemory))
            
            if (lowMemory) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "⚠️ 设备内存不足",
                    fontSize = 12.sp,
                    color = Color.Red,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
fun MemoryDetailRow(
    label: String,
    value: String,
    highlight: Boolean = false
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            fontSize = 12.sp,
            fontWeight = if (highlight) FontWeight.Bold else FontWeight.Normal,
            color = if (highlight) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
fun SnapshotItem(
    snapshot: MemorySnapshot
) {
    val dateFormat = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
    val pressureColor = Color(MemoryMonitor.getPressureColor(snapshot.memoryPressure))
    
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = dateFormat.format(Date(snapshot.timestamp)),
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "${String.format("%.1f", snapshot.usedMemoryMB)} MB",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            
            Column(horizontalAlignment = Alignment.End) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .background(pressureColor, RoundedCornerShape(3.dp))
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = MemoryMonitor.getPressureText(snapshot.memoryPressure),
                        fontSize = 11.sp,
                        color = pressureColor
                    )
                }
                Text(
                    text = "Native: ${String.format("%.1f", snapshot.nativeUsedMB)} MB",
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
