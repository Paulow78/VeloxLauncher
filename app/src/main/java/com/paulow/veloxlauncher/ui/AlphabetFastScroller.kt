package com.paulow.veloxlauncher.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View

/**
 * Lightweight right-edge A-Z thumb scroller designed for 120Hz app drawer navigation.
 */
class AlphabetFastScroller @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private var letters: List<String> = DEFAULT_LETTERS
    private var activeIndex: Int = -1

    var onLetterSelected: ((letter: String) -> Unit)? = null
    var onScrubFinished: (() -> Unit)? = null

    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(175, 230, 236, 248)
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }

    private val activePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif", Typeface.BOLD)
    }

    fun setAvailableLetters(available: List<String>) {
        letters = if (available.isEmpty()) DEFAULT_LETTERS else available
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (letters.isEmpty()) return

        val usableHeight = (height - paddingTop - paddingBottom).toFloat()
        if (usableHeight <= 0f) return

        val step = usableHeight / letters.size
        val baseTextSize = (step * 0.62f).coerceIn(22f, 34f)
        textPaint.textSize = baseTextSize
        activePaint.textSize = baseTextSize * 1.25f

        val cx = width / 2f
        for (i in letters.indices) {
            val paint = if (i == activeIndex) activePaint else textPaint
            val cy = paddingTop + step * i + step / 2f - (paint.descent() + paint.ascent()) / 2f
            canvas.drawText(letters[i], cx, cy, paint)
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (letters.isEmpty()) return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                val usableHeight = (height - paddingTop - paddingBottom).toFloat().coerceAtLeast(1f)
                val relY = (event.y - paddingTop).coerceIn(0f, usableHeight - 1f)
                val idx = ((relY / usableHeight) * letters.size).toInt().coerceIn(0, letters.lastIndex)
                if (idx != activeIndex) {
                    activeIndex = idx
                    performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    onLetterSelected?.invoke(letters[idx])
                    invalidate()
                }
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                activeIndex = -1
                invalidate()
                onScrubFinished?.invoke()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    companion object {
        private val DEFAULT_LETTERS = ("ABCDEFGHIJKLMNOPQRSTUVWXYZ#").map { it.toString() }
    }
}
