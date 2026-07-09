package com.example.ai_agent.ui

import android.content.Context
import android.util.AttributeSet
import android.util.TypedValue
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.graphics.drawable.GradientDrawable
import com.example.ai_agent.core.ChatMessageManager

class MiniChatView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : FrameLayout(context, attrs, defStyleAttr) {

    private val scrollView: ScrollView
    private val messageContainer: LinearLayout

    private val userBubbleColor = 0xFF95EC69.toInt()
    private val assistantBubbleColor = 0xFFFFFFFF.toInt()
    private val userTextColor = 0xFF000000.toInt()
    private val assistantTextColor = 0xFF000000.toInt()

    private val bubblePaddingH = dpToPx(4)
    private val bubblePaddingV = dpToPx(2)
    private val bubbleMargin = dpToPx(1)
    private val bubbleRadius = dpToPx(6)
    private val bubbleMaxWidth = dpToPx(200)
    private val textSize = 3f

    init {
        scrollView = ScrollView(context).apply {
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
            isVerticalScrollBarEnabled = false
        }

        messageContainer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
            setPadding(dpToPx(6), dpToPx(6), dpToPx(6), dpToPx(6))
        }

        scrollView.addView(messageContainer)
        addView(scrollView)
    }

    fun setMessages(messages: List<ChatMessageManager.ChatMessage>) {
        messageContainer.removeAllViews()

        val recentMessages = if (messages.size > 10) messages.takeLast(10) else messages

        for (message in recentMessages) {
            addMessageBubble(message)
        }

        post {
            scrollView.fullScroll(ScrollView.FOCUS_DOWN)
        }
    }

    fun addMessage(message: ChatMessageManager.ChatMessage) {
        addMessageBubble(message)
        post {
            scrollView.fullScroll(ScrollView.FOCUS_DOWN)
        }
    }

    fun addMessage(content: String, isFromUser: Boolean) {
        val message = ChatMessageManager.ChatMessage(
            id = java.util.UUID.randomUUID().toString(),
            content = content,
            isFromUser = isFromUser
        )
        addMessage(message)
    }

    fun updateLastMessage(content: String) {
        if (messageContainer.childCount > 0) {
            val lastChild = messageContainer.getChildAt(messageContainer.childCount - 1) as? LinearLayout
            val textView = lastChild?.getChildAt(0) as? TextView
            textView?.text = content
        }
    }

    private fun addMessageBubble(message: ChatMessageManager.ChatMessage) {
        val bubbleLayout = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = bubbleMargin
                bottomMargin = bubbleMargin
            }
            gravity = if (message.isFromUser) Gravity.END else Gravity.START
        }

        val bubble = TextView(context).apply {
            text = message.content
            setTextColor(if (message.isFromUser) userTextColor else assistantTextColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, textSize)
            setPadding(bubblePaddingH, bubblePaddingV, bubblePaddingH, bubblePaddingV)
            background = createRoundRectDrawable(
                if (message.isFromUser) userBubbleColor else assistantBubbleColor,
                bubbleRadius
            )
            maxWidth = bubbleMaxWidth
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        bubbleLayout.addView(bubble)
        messageContainer.addView(bubbleLayout)
    }

    private fun createRoundRectDrawable(color: Int, radius: Int): GradientDrawable {
        return GradientDrawable().apply {
            setColor(color)
            cornerRadius = radius.toFloat()
        }
    }

    private fun dpToPx(dp: Int): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            dp.toFloat(),
            context.resources.displayMetrics
        ).toInt()
    }
}
