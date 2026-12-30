package com.bardject.safeguard.ui.websites

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.util.TypedValue
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import com.bardject.safeguard.R

class AlphabetIndexView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    companion object {
        private const val TRACK_WIDTH_DP = 24
        private const val ROW_HEIGHT_DP = 22
        private const val BUBBLE_RADIUS_DP = 32
        private const val HIGHLIGHT_ALPHA = 90

        fun letterFor(text: String): Char {
            val first = text.firstOrNull()?.uppercaseChar() ?: '#'
            return if (first.isLetter()) first else '#'
        }
    }

    var letters: Set<Char> = emptySet()
        set(value) {
            field = value
            selected = -1
            invalidate()
        }
    var onLetterSelected: ((Char) -> Unit)? = null
    private val alphabet = listOf('#') + ('A'..'Z').toList()
    private val density = resources.displayMetrics.density
    private val radius = TRACK_WIDTH_DP * density / 2
    private var selected = -1
    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.surface_light)
    }
    private val highlightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ColorUtils.setAlphaComponent(ContextCompat.getColor(context, R.color.royal_purple), HIGHLIGHT_ALPHA)
    }
    private val bubblePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.royal_purple)
    }
    private val letterPaint = textPaint(R.color.text_secondary, 12f)
    private val bubbleTextPaint = textPaint(R.color.text_on_accent, 32f)
    private val rowHeight get() = ((height - paddingBottom - radius * 2) / alphabet.size).coerceIn(0f, ROW_HEIGHT_DP * density)
    private val trackHeight get() = rowHeight * alphabet.size + radius * 2
    private val trackTop get() = (height - paddingBottom - trackHeight) / 2

    private fun textPaint(colorRes: Int, sizeSp: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, colorRes)
        textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sizeSp, resources.displayMetrics)
        textAlign = Paint.Align.CENTER
    }

    private fun letterY(index: Int) = trackTop + radius + rowHeight * (index + 0.5f)

    private fun drawLetter(canvas: Canvas, letter: Char, x: Float, y: Float, paint: Paint) =
        canvas.drawText(letter.toString(), x, y - (paint.ascent() + paint.descent()) / 2, paint)

    private fun letterReveal(index: Int): Float {
        val rowDp = rowHeight / density
        return when {
            index == alphabet.lastIndex || index % 4 == 0 && index < alphabet.lastIndex - 2 -> 1f
            index % 2 == 0 -> fadeIn(rowDp, 5f, 7f)
            else -> fadeIn(rowDp, 10f, 13f)
        }
    }

    private fun fadeIn(value: Float, from: Float, to: Float) =
        ((value - from) / (to - from)).coerceIn(0f, 1f)

    override fun onDraw(canvas: Canvas) {
        if (letters.isEmpty() || rowHeight < 3 * density)
            return

        val left = width - radius * 2
        canvas.drawRoundRect(left, trackTop, width.toFloat(), trackTop + trackHeight, radius, radius, trackPaint)

        if (selected >= 0) {
            val top = (letterY(selected) - rowHeight * 1.5f).coerceAtLeast(trackTop)
            val bottom = (letterY(selected) + rowHeight * 1.5f).coerceAtMost(trackTop + trackHeight)
            canvas.drawRoundRect(left, top, width.toFloat(), bottom, radius, radius, highlightPaint)
        }

        for (i in alphabet.indices) {
            val alpha = if (alphabet[i] in letters) 255 else 90
            letterPaint.alpha = (alpha * letterReveal(i)).toInt()
            drawLetter(canvas, alphabet[i], width - radius, letterY(i), letterPaint)
        }

        if (selected >= 0) {
            val bubble = BUBBLE_RADIUS_DP * density
            val y = letterY(selected).coerceAtMost(height - paddingBottom - bubble).coerceAtLeast(bubble)
            canvas.drawCircle(bubble, y, bubble, bubblePaint)
            drawLetter(canvas, alphabet[selected], bubble, y, bubbleTextPaint)
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (letters.isEmpty())
            return false

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (event.x < width - radius * 3 || event.y < trackTop || event.y > trackTop + trackHeight)
                    return false
                parent.requestDisallowInterceptTouchEvent(true)
                select(event.y)
            }
            MotionEvent.ACTION_MOVE -> select(event.y)
            MotionEvent.ACTION_UP -> {
                performClick()
                release()
            }
            MotionEvent.ACTION_CANCEL -> release()
            else -> return false
        }
        return true
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    private fun select(y: Float) {
        val index = ((y - trackTop - radius) / rowHeight).toInt().coerceIn(0, alphabet.lastIndex)
        if (index == selected)
            return

        selected = index
        performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        onLetterSelected?.invoke(alphabet[index])
        invalidate()
    }

    private fun release() {
        selected = -1
        invalidate()
    }
}