package com.example.ai_agent.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.ai_agent.data.AppDatabase
import com.example.ai_agent.data.entity.CommandHistoryEntity
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun CommandHistoryDialog(
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var historyList by remember { mutableStateOf<List<CommandHistoryEntity>>(emptyList()) }
    var totalCount by remember { mutableIntStateOf(0) }
    var successCount by remember { mutableIntStateOf(0) }

    LaunchedEffect(Unit) {
        scope.launch {
            runCatching {
                val dao = AppDatabase.getInstance(context).commandHistoryDao()
                dao.getRecentHistory(50).collect { list ->
                    historyList = list
                }
            }.onFailure {
                android.util.Log.e("CommandHistory", "Error loading history: ${it.message}")
            }
        }
    }

    LaunchedEffect(Unit) {
        scope.launch {
            runCatching {
                val dao = AppDatabase.getInstance(context).commandHistoryDao()
                totalCount = dao.getHistoryCount()
                successCount = dao.getSuccessCount()
            }.onFailure {
                android.util.Log.e("CommandHistory", "Error loading stats: ${it.message}")
            }
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.8f)
        ) {
            Column(
                modifier = Modifier.padding(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "指令操作历史",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold
                    )
                    TextButton(onClick = onDismiss) {
                        Text("关闭")
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    StatBadge("总指令", totalCount, Color(0xFF2196F3))
                    StatBadge("成功", successCount, Color(0xFF4CAF50))
                    StatBadge("失败", totalCount - successCount, Color(0xFFF44336))
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

                if (historyList.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "暂无指令记录",
                            color = Color.Gray,
                            fontSize = 16.sp
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(items = historyList, key = { it.id }) { item ->
                            CommandHistoryItem(item)
                        }
                    }
                }

                if (historyList.isNotEmpty()) {
                    TextButton(
                        onClick = {
                            scope.launch {
                                runCatching {
                                    val dao = AppDatabase.getInstance(context).commandHistoryDao()
                                    dao.clearAllHistory()
                                    historyList = emptyList()
                                    totalCount = 0
                                    successCount = 0
                                }.onFailure {
                                    android.util.Log.e("CommandHistory", "Error clearing: ${it.message}")
                                }
                            }
                        },
                        colors = ButtonDefaults.textButtonColors(contentColor = Color(0xFFF44336))
                    ) {
                        Text("清空所有记录")
                    }
                }
            }
        }
    }
}

@Composable
private fun StatBadge(label: String, count: Int, color: Color) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = color.copy(alpha = 0.15f)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(text = label, fontSize = 12.sp, color = color)
            Text(
                text = count.toString(),
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = color
            )
        }
    }
}

@Composable
private fun CommandHistoryItem(item: CommandHistoryEntity) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (item.executionResult) Color(0xFFF1F8F1) else Color(0xFFFFF1F0),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = item.intentName,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (item.executionResult) Color(0xFF4CAF50) else Color(0xFFF44336)
                )
                Text(
                    text = formatTimestamp(item.timestamp),
                    fontSize = 11.sp,
                    color = Color.Gray
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = "输入: ${item.userInput}",
                fontSize = 13.sp,
                color = Color.DarkGray
            )

            if (item.slots.isNotEmpty()) {
                Text(
                    text = "参数: ${item.slots}",
                    fontSize = 11.sp,
                    color = Color.Gray
                )
            }

            Text(
                text = "回复: ${item.responseMessage}",
                fontSize = 13.sp,
                color = if (item.executionResult) Color(0xFF2E7D32) else Color(0xFFC62828)
            )
        }
    }
}

private fun formatTimestamp(timestamp: Long): String {
    val sdf = SimpleDateFormat("MM/dd HH:mm", Locale.getDefault())
    return sdf.format(Date(timestamp))
}
