package com.example.ai_agent.core

data class PendingConfirmation(
    val originalCommand: String,
    val intentName: String,
    val slots: Map<String, String>,
    val timestamp: Long = System.currentTimeMillis()
)

data class ConfirmationResult(
    val success: Boolean,
    val executed: Boolean,
    val message: String?
)

interface ConfirmationCallback {
    fun onConfirmationNeeded(
        intentName: String,
        confirmationMessage: String,
        slots: Map<String, String>,
        originalCommand: String
    )
    
    fun onConfirmed(pending: PendingConfirmation): ConfirmationResult?
    fun onDenied(): String
}

sealed class ConfirmationAction {
    object Execute : ConfirmationAction()
    object NoPending : ConfirmationAction()
    object InvalidResponse : ConfirmationAction()
    
    data class NeedsConfirmation(
        val intentName: String,
        val message: String,
        val slots: Map<String, String>
    ) : ConfirmationAction()
    
    data class PendingResponse(val pending: PendingConfirmation) : ConfirmationAction()
    
    data class Executed(val success: Boolean, val message: String?) : ConfirmationAction()
    
    data class Denied(val message: String) : ConfirmationAction()
}

object ConfidenceEvaluator {

    private const val HIGH_CONFIDENCE = 0.8f
    private const val LOW_CONFIDENCE = 0.4f
    private const val CONFIRMATION_THRESHOLD = 0.6f

    private var lastPendingConfirmation: PendingConfirmation? = null
    private var confirmationCallback: ConfirmationCallback? = null

    fun setConfirmationCallback(callback: ConfirmationCallback?) {
        confirmationCallback = callback
    }

    fun hasPendingConfirmation(): Boolean = lastPendingConfirmation != null

    fun checkAndRequestConfirmation(
        input: String,
        matchedIntent: String?,
        confidence: Float,
        slots: Map<String, String>
    ): ConfirmationAction {
        val pending = lastPendingConfirmation
        if (pending != null) {
            lastPendingConfirmation = null
            return ConfirmationAction.PendingResponse(pending)
        }

        when {
            confidence >= HIGH_CONFIDENCE -> {
                return ConfirmationAction.Execute
            }
            confidence >= CONFIRMATION_THRESHOLD && confidence < HIGH_CONFIDENCE -> {
                if (slots.isNotEmpty() && confirmationCallback != null) {
                    val confirmationMsg = buildConfirmationMessage(matchedIntent, slots)
                    val newPending = PendingConfirmation(
                        originalCommand = input,
                        intentName = matchedIntent ?: "",
                        slots = slots
                    )
                    lastPendingConfirmation = newPending
                    return ConfirmationAction.NeedsConfirmation(
                        intentName = matchedIntent ?: "",
                        message = confirmationMsg,
                        slots = slots
                    )
                }
                return ConfirmationAction.Execute
            }
            confidence >= LOW_CONFIDENCE -> {
                if (slots.isNotEmpty() && confirmationCallback != null) {
                    val fuzzyMatch = findFuzzyIntent(slots)
                    if (fuzzyMatch != null) {
                        val confirmationMsg = buildConfirmationMessage(fuzzyMatch.first, fuzzyMatch.second)
                        val newPending = PendingConfirmation(
                            originalCommand = input,
                            intentName = fuzzyMatch.first,
                            slots = fuzzyMatch.second
                        )
                        lastPendingConfirmation = newPending
                        return ConfirmationAction.NeedsConfirmation(
                            intentName = fuzzyMatch.first,
                            message = confirmationMsg,
                            slots = fuzzyMatch.second
                        )
                    }
                }
            }
        }

        return ConfirmationAction.Execute
    }

    fun handleUserResponse(response: String, executeHandler: (PendingConfirmation) -> ConfirmationResult?): ConfirmationAction {
        val pending = lastPendingConfirmation ?: return ConfirmationAction.NoPending

        val isConfirm = isAffirmativeResponse(response)
        val isDeny = isNegativeResponse(response)

        return when {
            isConfirm -> {
                lastPendingConfirmation = null
                val result = executeHandler(pending)
                if (result != null) {
                    ConfirmationAction.Executed(result.success, result.message)
                } else {
                    ConfirmationAction.Executed(false, "Execution failed")
                }
            }
            isDeny -> {
                lastPendingConfirmation = null
                ConfirmationAction.Denied("OK, cancelled")
            }
            else -> {
                ConfirmationAction.InvalidResponse
            }
        }
    }

    private fun buildConfirmationMessage(intentName: String?, slots: Map<String, String>): String {
        return when (intentName) {
            "OPEN_APP", "da kai ying yong" -> {
                val appName = slots["app"] ?: slots["param"] ?: ""
                if (appName.isNotEmpty()) "Do you want to open $appName?" else "Do you want to open an app?"
            }
            "CLOSE_APP", "guan bi ying yong" -> {
                val appName = slots["app"] ?: slots["param"] ?: ""
                if (appName.isNotEmpty()) "Do you want to close $appName?" else "Do you want to close an app?"
            }
            "ADJUST_VOLUME", "tiao jie yin liang" -> {
                val direction = slots["direction"] ?: slots["param"] ?: ""
                val action = when (direction) {
                    "up" -> "increase"
                    "down" -> "decrease"
                    "mute" -> "mute"
                    else -> "adjust"
                }
                "Do you want to $action the volume?"
            }
            "ADJUST_BRIGHTNESS", "tiao jie liang du" -> {
                val direction = slots["direction"] ?: slots["param"] ?: ""
                val action = when (direction) {
                    "up" -> "increase"
                    "down" -> "decrease"
                    else -> "adjust"
                }
                "Do you want to $action the brightness?"
            }
            "SEND_SMS", "fa song duan xin" -> {
                val contact = slots["contact"] ?: slots["param"] ?: ""
                if (contact.isNotEmpty()) "Do you want to send SMS to $contact?" else "Do you want to send an SMS?"
            }
            "MAKE_CALL", "bo da dian hua" -> {
                val number = slots["number"] ?: slots["param"] ?: ""
                if (number.isNotEmpty()) "Do you want to call $number?" else "Do you want to make a call?"
            }
            "SEARCH", "sou suo" -> {
                val query = slots["query"] ?: slots["param"] ?: ""
                if (query.isNotEmpty()) "Do you want to search for $query?" else "Do you want to search?"
            }
            "SET_ALARM", "she zhi nao zhong" -> {
                val time = slots["time"] ?: slots["param"] ?: ""
                if (time.isNotEmpty()) "Do you want to set alarm at $time?" else "Do you want to set an alarm?"
            }
            else -> "Do you want to perform this action?"
        }
    }

    private fun findFuzzyIntent(slots: Map<String, String>): Pair<String, Map<String, String>>? {
        val appName = slots["app"] ?: slots["param"] ?: ""
        if (appName.isNotEmpty()) {
            return Pair("CLOSE_APP", mapOf("app" to appName))
        }
        return null
    }

    fun clearPendingConfirmation() {
        lastPendingConfirmation = null
    }

    fun getPendingConfirmation(): PendingConfirmation? = lastPendingConfirmation

    private fun isAffirmativeResponse(response: String): Boolean {
        val affirmativePatterns = listOf(
            "yes", "yeah", "yep", "sure", "ok", "okay", "do it", "execute",
            "confirm", "correct", "right", "that is", "exactly", "please do",
            "shi", "de", "dui", "hao", "que ren"
        )
        val lowerResponse = response.lowercase()
        return affirmativePatterns.any { lowerResponse.contains(it) }
    }

    private fun isNegativeResponse(response: String): Boolean {
        val negativePatterns = listOf(
            "no", "nope", "not", "cancel", "stop", "don't", "do not",
            "wrong", "incorrect", "never mind", "forget it",
            "bu", "shi", "fou", "bu yao", "suan le", "qu xiao"
        )
        val lowerResponse = response.lowercase()
        return negativePatterns.any { lowerResponse.contains(it) }
    }
}
