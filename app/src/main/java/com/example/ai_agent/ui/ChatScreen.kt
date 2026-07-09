package com.example.ai_agent.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ai_agent.core.ChatMessageManager

object ChatTheme {
    val UserBubbleColor = Color(0xFF95EC69)
    val AssistantBubbleColor = Color(0xFFFFFFFF)
    val BackgroundColor = Color(0xFFEDEDED)
    val UserTextColor = Color(0xFF000000)
    val AssistantTextColor = Color(0xFF000000)
    val TimeTextColor = Color(0xFF999999)
}

@Composable
fun ChatScreen(
    messages: List<ChatMessageManager.ChatMessage>,
    modifier: Modifier = Modifier,
    isListening: Boolean = false,
    onSendMessage: (String) -> Unit = {}
) {
    val listState = rememberLazyListState()
    val focusManager = LocalFocusManager.current
    
    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.size - 1)
        }
    }

    LazyColumn(
        state = listState,
        modifier = modifier
            .fillMaxSize()
            .background(ChatTheme.BackgroundColor)
            .pointerInput(Unit) {
                detectTapGestures(onTap = {
                    focusManager.clearFocus()
                })
            },
        verticalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 12.dp)
    ) {
        items(
            items = messages,
            key = { it.id }
        ) { message ->
            MessageBubble(message = message)
        }
        
        if (isListening) {
            item {
                AssistantTypingIndicator()
            }
        }
    }
}

@Composable
fun MessageBubble(
    message: ChatMessageManager.ChatMessage,
    modifier: Modifier = Modifier
) {
    val arrangement = if (message.isFromUser) {
        Arrangement.End
    } else {
        Arrangement.Start
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp),
        horizontalArrangement = arrangement
    ) {
        Column(
            horizontalAlignment = if (message.isFromUser) {
                Alignment.End
            } else {
                Alignment.Start
            }
        ) {
            Surface(
                shape = RoundedCornerShape(
                    topStart = 12.dp,
                    topEnd = 12.dp,
                    bottomStart = if (message.isFromUser) 12.dp else 4.dp,
                    bottomEnd = if (message.isFromUser) 4.dp else 12.dp
                ),
                color = if (message.isFromUser) {
                    ChatTheme.UserBubbleColor
                } else {
                    ChatTheme.AssistantBubbleColor
                },
                shadowElevation = 1.dp,
                modifier = Modifier.widthIn(max = 280.dp)
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = message.content,
                        color = if (message.isFromUser) {
                            ChatTheme.UserTextColor
                        } else {
                            ChatTheme.AssistantTextColor
                        },
                        fontSize = 16.sp,
                        lineHeight = 22.sp
                    )
                }
            }
            
            Text(
                text = formatTime(message.timestamp),
                color = ChatTheme.TimeTextColor,
                fontSize = 11.sp,
                modifier = Modifier.padding(top = 2.dp, start = 4.dp, end = 4.dp)
            )
        }
    }
}

@Composable
fun AssistantTypingIndicator(
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.Start
    ) {
        Surface(
            shape = RoundedCornerShape(
                topStart = 12.dp,
                topEnd = 12.dp,
                bottomStart = 4.dp,
                bottomEnd = 12.dp
            ),
            color = ChatTheme.AssistantBubbleColor,
            shadowElevation = 1.dp
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "正在输入",
                    color = ChatTheme.TimeTextColor,
                    fontSize = 14.sp
                )
                Spacer(modifier = Modifier.width(4.dp))
                TypingDots()
            }
        }
    }
}

@Composable
fun TypingDots() {
    var dotCount by remember { mutableStateOf(0) }
    
    LaunchedEffect(Unit) {
        while (true) {
            kotlinx.coroutines.delay(300)
            dotCount = (dotCount + 1) % 4
        }
    }
    
    Text(
        text = ".".repeat(dotCount),
        color = ChatTheme.TimeTextColor,
        fontSize = 14.sp,
        fontWeight = FontWeight.Bold
    )
}

private fun formatTime(timestamp: Long): String {
    val now = System.currentTimeMillis()
    val diff = now - timestamp
    
    return when {
        diff < 60000 -> "刚刚"
        diff < 3600000 -> "${diff / 60000}分钟前"
        else -> {
            val sdf = java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault())
            sdf.format(java.util.Date(timestamp))
        }
    }
}
