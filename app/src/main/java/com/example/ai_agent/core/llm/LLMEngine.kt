package com.example.ai_agent.core.llm

import android.content.Context
import android.util.Log
import java.io.File

class LLMEngine(private val context: Context) {
    
    companion object {
        private const val TAG = "LLMEngine"
        private var nativeLoaded = false
        
        init {
            try {
                System.loadLibrary("c++_shared")
                System.loadLibrary("llm_jni")
                nativeLoaded = true
                Log.d(TAG, "LLM JNI library loaded successfully")
            } catch (e: UnsatisfiedLinkError) {
                Log.w(TAG, "LLM JNI library not available: ${e.message}")
                nativeLoaded = false
            }
        }
    }
    
    private var isModelLoaded = false
    private var modelPath: String? = null
    private var nativePtr: Long = 0
    
    fun isAvailable(): Boolean {
        return nativeLoaded && isModelLoaded
    }
    
    fun loadModel(modelPath: String): Boolean {
        this.modelPath = modelPath
        val modelDir = File(modelPath)
        if (!modelDir.exists()) {
            Log.e(TAG, "Model directory not found: $modelPath")
            return false
        }
        
        if (!nativeLoaded) {
            Log.w(TAG, "Native libraries not loaded, model loading skipped")
            return false
        }
        
        try {
            nativePtr = nativeCreate()
            if (nativePtr == 0L) {
                Log.e(TAG, "Failed to create native instance")
                return false
            }
            isModelLoaded = nativeLoadModel(nativePtr, modelPath)
            Log.d(TAG, "Model loaded: $isModelLoaded")
            return isModelLoaded
        } catch (e: Exception) {
            Log.e(TAG, "Failed to load model: ${e.message}")
            return false
        }
    }
    
    fun chat(input: String): String {
        if (isModelLoaded && nativePtr != 0L) {
            try {
                return nativeGenerate(nativePtr, input, 256)
            } catch (e: Exception) {
                Log.e(TAG, "Error during chat: ${e.message}")
            }
        }
        
        return ""
    }
    
    fun release() {
        if (nativePtr != 0L) {
            nativeRelease(nativePtr)
            nativePtr = 0
            isModelLoaded = false
        }
    }
    
    private external fun nativeCreate(): Long
    private external fun nativeLoadModel(ptr: Long, modelPath: String): Boolean
    private external fun nativeGenerate(ptr: Long, prompt: String, maxTokens: Int): String
    private external fun nativeRelease(ptr: Long)
}
