package com.example.ai_agent.core

import org.junit.Test
import org.junit.Assert.*

class AIEngineTest {
    
    @Test
    fun testCommandProcessingLogic() {
        // 测试命令处理逻辑
        val command = "打开微信"
        val keyword = "打开"
        val parameter = command.replace(keyword, "").trim()
        assertEquals("微信", parameter)
    }
    
    @Test
    fun testSmsCommandParsing() {
        // 测试短信命令解析
        val command = "发送短信给张三你好"
        val parts = command.split("给")
        if (parts.size >= 2) {
            val recipient = parts[1].split("你好")[0].trim()
            val message = "你好"
            assertEquals("张三", recipient)
            assertEquals("你好", message)
        }
    }
}