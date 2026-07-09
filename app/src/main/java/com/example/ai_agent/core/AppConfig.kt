package com.example.ai_agent.core

object AppConfig {
    const val XUNFEI_APP_ID = "a1d235e3"
    const val XUNFEI_API_KEY = "b9ea19a051aa34e7749579da9464ea33"
    const val XUNFEI_API_SECRET = "MTQxNjFlNjRlMDUyOTE5NDI3OWVmOTgx"
    
    // 星火大模型版本
    // Spark Ultra-32K: "max-32k"
    // Spark 4.0 Ultra: "4.0Ultra"
    // Spark Max: "generalv3.5"
    // Spark Pro: "generalv3"
    const val XUNFEI_LLM_DOMAIN = "4.0Ultra"

    var useXunfei = true
    var useXunfeiTTS = true
    
    // 启用在线聊天功能
    var enableOnlineChat = true

    fun isXunfeiConfigured(): Boolean = XUNFEI_APP_ID.isNotEmpty()

    fun isSparkChainConfigured(): Boolean = XUNFEI_APP_ID.isNotEmpty() && XUNFEI_API_KEY.isNotEmpty() && XUNFEI_API_SECRET.isNotEmpty()
}
