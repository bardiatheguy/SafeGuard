package com.bardject.safeguard.ui.applock

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import androidx.core.content.ContextCompat
import com.bardject.safeguard.R
import kotlin.math.hypot

class PatternLockView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    companion object {
        private const val GRID_SIZE = 3
        private const val MAX_SIZE_DP = 280
        private const val ERROR_DURATION_MS = 600L
    }

    var onPatternComplete: ((List<Int>) -> Unit)? = null

    private val density = resources.displayMetrics.density
    private val selectedDots = mutableListOf<Int>()
    private val clearRunnable = Runnable { clear() }
    private var touchX = 0f
    private var touchY = 0f
    private var isTouching = false
    private var isError = false
    private val idleColor = ContextCompat.getColor(context, R.color.text_secondary)
    private val activeColor = ContextCompat.getColor(context, R.color.royal_purple)
    private val errorColor = ContextCompat.getColor(context, R.color.error_red)
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 4 * density
        strokeCap = Paint.Cap.ROUND
    }

    fun clear() {
        removeCallbacks(clearRunnable)
        selectedDots.clear()
        isTouching = false
        isError = false
        invalidate()
    }

    fun showError() {
        isError = true
        invalidate()
        postDelayed(clearRunnable, ERROR_DURATION_MS)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val size = minOf(MeasureSpec.getSize(widthMeasureSpec), (MAX_SIZE_DP * density).toInt())
        setMeasuredDimension(size, size)
    }

    override fun onDraw(canvas: Canvas) {
        val color = if (isError) errorColor else activeColor
        linePaint.color = color

        for (i in 1 until selectedDots.size) {
            val from = selectedDots[i - 1]
            val to = selectedDots[i]
            canvas.drawLine(centerX(from), centerY(from), centerX(to), centerY(to), linePaint)
        }
        if (isTouching && selectedDots.isNotEmpty()) {
            val last = selectedDots.last()
            canvas.drawLine(centerX(last), centerY(last), touchX, touchY, linePaint)
        }

        for (dot in 0 until GRID_SIZE * GRID_SIZE) {
            dotPaint.color = if (!isEnabled) errorColor else if (dot in selectedDots) color else idleColor
            canvas.drawCircle(centerX(dot), centerY(dot), 8 * density, dotPaint)
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!isEnabled)
            return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                clear()
                isTouching = true
                trackTouch(event)
            }
            MotionEvent.ACTION_MOVE -> trackTouch(event)
            MotionEvent.ACTION_UP -> {
                isTouching = false
                invalidate()
                performClick()
                if (selectedDots.isNotEmpty())
                    onPatternComplete?.invoke(selectedDots.toList())
            }
            MotionEvent.ACTION_CANCEL -> clear()
            else -> return false
        }
        return true
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(clearRunnable)
        super.onDetachedFromWindow()
    }

    private fun trackTouch(event: MotionEvent) {
        touchX = event.x
        touchY = event.y

        val hitRadius = width / GRID_SIZE * 0.3f
        val hit = (0 until GRID_SIZE * GRID_SIZE).firstOrNull { dot ->
            dot !in selectedDots && hypot(touchX - centerX(dot), touchY - centerY(dot)) < hitRadius
        }

        if (hit != null) {
            selectedDots.lastOrNull()?.let { last ->
                val skipped = skippedDot(last, hit)
                if (skipped != null && skipped !in selectedDots)
                    selectedDots.add(skipped)
            }
            selectedDots.add(hit)
        }
        invalidate()
    }


    private fun skippedDot(from: Int, to: Int): Int? {
        val rowSum = from / GRID_SIZE + to / GRID_SIZE
        val colSum = from % GRID_SIZE + to % GRID_SIZE
        return if (rowSum % 2 == 0 && colSum % 2 == 0) rowSum / 2 * GRID_SIZE + colSum / 2 else null
    }

    private fun centerX(dot: Int) = width * (dot % GRID_SIZE + 0.5f) / GRID_SIZE

    private fun centerY(dot: Int) = height * (dot / GRID_SIZE + 0.5f) / GRID_SIZE
}