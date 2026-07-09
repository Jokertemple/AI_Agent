package com.example.ai_agent.core.llm

import android.content.Context
import android.os.Environment
import android.util.Log
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException

object ModelManager {
    
    private const val TAG = "ModelManager"
    private const val MODEL_NAME = "local-llm-model"
    
    private val REQUIRED_FILES = listOf(
        "config.json",
        "llm.mnn",
        "llm.mnn.weight",
        "llm.mnn.json",
        "tokenizer.txt"
    )
    
    fun getDefaultModelPath(context: Context): String {
        val externalDir = context.getExternalFilesDir(null)
        return if (externalDir != null) {
            File(externalDir, MODEL_NAME).absolutePath
        } else {
            File(context.filesDir, MODEL_NAME).absolutePath
        }
    }
    
    fun isModelExists(context: Context): Boolean {
        val modelPath = getDefaultModelPath(context)
        
        for (fileName in REQUIRED_FILES) {
            val file = File(modelPath, fileName)
            if (!file.exists()) {
                Log.d(TAG, "Missing file: $fileName, trying to copy from assets...")
                return copyModelFromAssets(context)
            }
        }
        
        Log.d(TAG, "All model files exist at: $modelPath")
        return true
    }
    
    fun getModelSize(context: Context): Long {
        val modelPath = getDefaultModelPath(context)
        val modelDir = File(modelPath)
        if (!modelDir.exists()) return 0L
        
        var totalSize = 0L
        modelDir.listFiles()?.forEach { file ->
            if (file.isFile) {
                totalSize += file.length()
            }
        }
        return totalSize
    }
    
    fun getModelInfo(context: Context): ModelInfo? {
        val modelPath = getDefaultModelPath(context)
        val configFile = File(modelPath, "config.json")
        
        if (!configFile.exists()) {
            return null
        }
        
        return try {
            val json = org.json.JSONObject(configFile.readText())
            ModelInfo(
                path = modelPath,
                modelName = MODEL_NAME,
                backendType = json.optString("backend_type", "cpu"),
                threadNum = json.optInt("thread_num", 4),
                precision = json.optString("precision", "low"),
                modelSize = getModelSize(context)
            )
        } catch (e: Exception) {
            Log.e(TAG, "Failed to read model config: ${e.message}")
            null
        }
    }
    
    fun findExternalModelSource(): File? {
        val possiblePaths = listOf(
            File(Environment.getExternalStorageDirectory(), "AI_agent/models/$MODEL_NAME"),
            File(Environment.getExternalStorageDirectory(), "Download/$MODEL_NAME"),
            File(Environment.getExternalStorageDirectory(), "Downloads/$MODEL_NAME"),
            File(Environment.getExternalStorageDirectory(), "models/$MODEL_NAME")
        )
        
        for (path in possiblePaths) {
            if (path.exists() && verifyModelFiles(path)) {
                Log.d(TAG, "Found model at: ${path.absolutePath}")
                return path
            }
        }
        
        return null
    }
    
    private fun verifyModelFiles(modelDir: File): Boolean {
        for (fileName in REQUIRED_FILES) {
            val file = File(modelDir, fileName)
            if (!file.exists()) {
                Log.d(TAG, "Missing file in ${modelDir.absolutePath}: $fileName")
                return false
            }
        }
        return true
    }
    
    fun copyModelFromExternal(context: Context, sourceDir: File, progressCallback: ((Int, Int, String) -> Unit)? = null): Boolean {
        try {
            val modelPath = getDefaultModelPath(context)
            val modelDir = File(modelPath)
            if (!modelDir.exists()) {
                modelDir.mkdirs()
            }
            
            val totalFiles = REQUIRED_FILES.size
            var copiedFiles = 0
            
            for (fileName in REQUIRED_FILES) {
                val sourceFile = File(sourceDir, fileName)
                val destFile = File(modelDir, fileName)
                
                if (!sourceFile.exists()) {
                    Log.e(TAG, "Source file not found: $fileName")
                    return false
                }
                
                progressCallback?.invoke(copiedFiles, totalFiles, fileName)
                
                if (!destFile.exists() || destFile.length() != sourceFile.length()) {
                    Log.d(TAG, "Copying $fileName (${sourceFile.length() / 1024 / 1024}MB)...")
                    copyFile(sourceFile, destFile)
                } else {
                    Log.d(TAG, "File already exists and matches: $fileName")
                }
                
                copiedFiles++
                progressCallback?.invoke(copiedFiles, totalFiles, fileName)
            }
            
            Log.d(TAG, "Model copied successfully to: $modelPath")
            return true
        } catch (e: IOException) {
            Log.e(TAG, "Failed to copy model: ${e.message}")
            return false
        }
    }
    
    private fun copyFile(source: File, dest: File) {
        val buffer = ByteArray(8 * 1024 * 1024)
        FileInputStream(source).use { input ->
            FileOutputStream(dest).use { output ->
                var bytesRead: Int
                while (input.read(buffer).also { bytesRead = it } != -1) {
                    output.write(buffer, 0, bytesRead)
                }
            }
        }
    }
    
    fun copyModelFromAssets(context: Context, assetPath: String = "models/$MODEL_NAME"): Boolean {
        try {
            val modelPath = getDefaultModelPath(context)
            val modelDir = File(modelPath)
            if (!modelDir.exists()) {
                modelDir.mkdirs()
            }
            
            val assetManager = context.assets
            val files = assetManager.list(assetPath) ?: return false
            
            for (fileName in files) {
                if (fileName.startsWith(".")) continue
                
                val inputFile = File(modelDir, fileName)
                if (!inputFile.exists()) {
                    Log.d(TAG, "Copying $fileName from assets...")
                    assetManager.open("$assetPath/$fileName").use { input ->
                        FileOutputStream(inputFile).use { output ->
                            input.copyTo(output)
                        }
                    }
                } else {
                    Log.d(TAG, "File already exists: $fileName")
                }
            }
            
            if (isModelFilesComplete(modelDir)) {
                Log.d(TAG, "Model copied successfully from assets")
                return true
            } else {
                Log.e(TAG, "Some model files are missing after copy")
                return false
            }
        } catch (e: IOException) {
            Log.e(TAG, "Failed to copy model from assets: ${e.message}")
            return false
        }
    }
    
    private fun isModelFilesComplete(modelDir: File): Boolean {
        for (fileName in REQUIRED_FILES) {
            val file = File(modelDir, fileName)
            if (!file.exists() || file.length() == 0L) {
                Log.e(TAG, "Missing or empty file: $fileName")
                return false
            }
        }
        return true
    }
    
    fun deleteModel(context: Context): Boolean {
        val modelPath = getDefaultModelPath(context)
        val modelDir = File(modelPath)
        
        if (!modelDir.exists()) return true
        
        var success = true
        modelDir.listFiles()?.forEach { file ->
            if (!file.delete()) {
                Log.e(TAG, "Failed to delete: ${file.name}")
                success = false
            }
        }
        
        if (success && !modelDir.delete()) {
            Log.e(TAG, "Failed to delete model directory")
            success = false
        }
        
        return success
    }
    
    data class ModelInfo(
        val path: String,
        val modelName: String,
        val backendType: String,
        val threadNum: Int,
        val precision: String,
        val modelSize: Long = 0L
    )
    
    private fun File.readText(): String {
        return this.bufferedReader().use { it.readText() }
    }
}
