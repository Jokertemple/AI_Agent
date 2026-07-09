package com.example.ai_agent.core

import android.content.Context
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import java.util.Locale
import java.util.UUID

object SpeechManager {

    private const val TAG = "SpeechManager"

    private var context: Context? = null
    private var tts: TextToSpeech? = null
    private var isInitialized = false
    private var isSpeaking = false

    private var stateCallback: ((Boolean, String) -> Unit)? = null
    private var currentText: String = ""

    private val mainHandler = Handler(Looper.getMainLooper())

    fun init(ctx: Context) {
        if (isInitialized) return
        context = ctx.applicationContext

        tts = TextToSpeech(ctx) { status ->
            if (status == TextToSpeech.SUCCESS) {
                tts?.language = Locale.CHINESE
                tts?.setSpeechRate(1.0f)
                tts?.setPitch(1.0f)
                setupListener()
                isInitialized = true
                Log.d(TAG, "TTS initialized successfully")
            } else {
                Log.e(TAG, "TTS initialization failed: $status")
            }
        }
    }

    private fun setupListener() {
        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                isSpeaking = true
                mainHandler.post {
                    stateCallback?.invoke(true, "播报中")
                }
            }

            override fun onDone(utteranceId: String?) {
                isSpeaking = false
                mainHandler.post {
                    stateCallback?.invoke(false, "播报完成")
                }
            }

            override fun onError(utteranceId: String?) {
                isSpeaking = false
                mainHandler.post {
                    stateCallback?.invoke(false, "播报错误")
                }
            }

            override fun onError(utteranceId: String?, errorCode: Int) {
                isSpeaking = false
                mainHandler.post {
                    stateCallback?.invoke(false, "播报错误: $errorCode")
                }
            }
        })
    }

    fun setStateCallback(callback: (Boolean, String) -> Unit) {
        stateCallback = callback
    }

    @Synchronized
    fun speak(text: String) {
        if (!isInitialized) {
            Log.w(TAG, "TTS not initialized")
            return
        }

        if (text.isBlank()) {
            Log.w(TAG, "Empty text, skip speaking")
            return
        }

        currentText = text

        if (isSpeaking) {
            stop()
        }

        val utteranceId = UUID.randomUUID().toString()
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
        Log.d(TAG, "Speaking: $text")
    }

    @Synchronized
    fun speakQueued(text: String) {
        if (!isInitialized) {
            Log.w(TAG, "TTS not initialized")
            return
        }

        if (text.isBlank()) return

        val utteranceId = UUID.randomUUID().toString()
        tts?.speak(text, TextToSpeech.QUEUE_ADD, null, utteranceId)
        Log.d(TAG, "Queued: $text")
    }

    @Synchronized
    fun stop() {
        if (tts?.isSpeaking == true) {
            tts?.stop()
            isSpeaking = false
            Log.d(TAG, "Stopped speaking")
        }
    }

    fun isSpeaking(): Boolean = isSpeaking

    fun getCurrentText(): String = currentText

    fun release() {
        stop()
        tts?.shutdown()
        tts = null
        isInitialized = false
        context = null
        Log.d(TAG, "Released")
    }
}
