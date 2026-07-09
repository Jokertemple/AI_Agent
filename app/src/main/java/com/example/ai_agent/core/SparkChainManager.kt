package com.example.ai_agent.core

import android.content.Context
import android.util.Log
import com.iflytek.sparkchain.core.LogLvl
import com.iflytek.sparkchain.core.SparkChain
import com.iflytek.sparkchain.core.SparkChainConfig

object SparkChainManager {
    private const val TAG = "SparkChainManager"
    private var isInitialized = false

    @Synchronized
    fun init(context: Context): Boolean {
        if (isInitialized) {
            Log.d(TAG, "SparkChain already initialized")
            return true
        }

        if (!AppConfig.isSparkChainConfigured()) {
            Log.w(TAG, "SparkChain not configured")
            return false
        }

        try {
            val sparkChain = SparkChain.getInst()
            val alreadyInit = try {
                val method = sparkChain.javaClass.getMethod("isInitialized")
                method.invoke(sparkChain) as Boolean
            } catch (e: Exception) {
                false
            }

            if (alreadyInit) {
                Log.d(TAG, "SparkChain already initialized by another component")
                isInitialized = true
                return true
            }

            val config = SparkChainConfig.builder()
                .appID(AppConfig.XUNFEI_APP_ID)
                .apiKey(AppConfig.XUNFEI_API_KEY)
                .apiSecret(AppConfig.XUNFEI_API_SECRET)
                .logPath("${context.filesDir.absolutePath}/sparkchain.log")
                .logLevel(LogLvl.VERBOSE.getValue())

            val ret = sparkChain.init(context, config)
            if (ret == 0) {
                Log.d(TAG, "SparkChain SDK initialized successfully")
                isInitialized = true
                return true
            } else {
                Log.e(TAG, "SparkChain SDK initialization failed: $ret")
                return false
            }
        } catch (e: Exception) {
            Log.e(TAG, "SparkChain SDK initialization exception: ${e.message}", e)
            return false
        }
    }

    @Synchronized
    fun unInit() {
        if (isInitialized) {
            try {
                SparkChain.getInst().unInit()
                Log.d(TAG, "SparkChain SDK uninitialized")
            } catch (e: Exception) {
                Log.e(TAG, "SparkChain SDK unInit exception: ${e.message}", e)
            }
            isInitialized = false
        }
    }

    fun isReady(): Boolean = isInitialized
}
