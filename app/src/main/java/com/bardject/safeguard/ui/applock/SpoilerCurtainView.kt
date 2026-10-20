package com.bardject.safeguard.ui.applock

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.os.SystemClock
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import androidx.core.animation.doOnEnd
import androidx.core.content.ContextCompat
import com.bardject.safeguard.R
import kotlin.math.hypot
import kotlin.math.max
import kotlin.random.Random

class SpoilerCurtainView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    companion object {
        private const val MAX_GRAINS = 700
        private const val MAX_FRAME_SECONDS = 0.05f
        private const val REVEAL_MILLIS = 450L
        private const val COVER_MILLIS = 300L
    }

    private val density = resources.displayMetrics.density
    private var grains = FloatArray(0)
    private var speeds = FloatArray(0)
    private var lastFrame = 0L
    private val hole = Path()
    private var holeX = 0f
    private var holeY = 0f
    private var holeRadius = 0f
    private var touchX = 0f
    private var touchY = 0f
    private var animator: ValueAnimator? = null

    private val backgroundPaint = Paint().apply {
        color = ContextCompat.getColor(context, R.color.surface_light)
    }
    private val dustPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.text_secondary)
        strokeWidth = 1.5f * density
        strokeCap = Paint.Cap.ROUND
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        val count = (w * h / (density * density * 30)).toInt().coerceIn(0, MAX_GRAINS)
        grains = FloatArray(count * 2) { if (it % 2 == 0) Random.nextFloat() * w else Random.nextFloat() * h }
        speeds = FloatArray(count * 2) { (Random.nextFloat() - 0.5f) * 24 * density }
    }

    override fun onDraw(canvas: Canvas) {
        if (holeRadius > 0f) {
            hole.reset()
            hole.addCircle(holeX, holeY, holeRadius, Path.Direction.CW)
            canvas.clipOutPath(hole)
        }

        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), backgroundPaint)

        val now = SystemClock.uptimeMillis()
        val seconds = ((now - lastFrame) / 1000f).coerceAtMost(MAX_FRAME_SECONDS)
        lastFrame = now

        for (i in grains.indices step 2) {
            grains[i] = ((grains[i] + speeds[i] * seconds) % width + width) % width
            grains[i + 1] = ((grains[i + 1] + speeds[i + 1] * seconds) % height + height) % height
        }
        canvas.drawPoints(grains, dustPaint)
        postInvalidateOnAnimation()
    }

    fun reveal() {
        holeX = touchX
        holeY = touchY
        val maxRadius = hypot(max(holeX, width - holeX), max(holeY, height - holeY))
        animateHole(maxRadius, REVEAL_MILLIS) {
            if (holeRadius >= maxRadius)
                visibility = GONE
        }
    }

    fun cover(animated: Boolean = true) {
        visibility = VISIBLE
        if (animated) {
            animateHole(0f, COVER_MILLIS)
        }
        else {
            animator?.cancel()
            holeRadius = 0f
            invalidate()
        }
    }

    private fun animateHole(target: Float, millis: Long, onEnd: () -> Unit = {}) {
        animator?.cancel()
        animator = ValueAnimator.ofFloat(holeRadius, target).apply {
            duration = millis
            addUpdateListener {
                holeRadius = it.animatedValue as Float
                invalidate()
            }
            doOnEnd { onEnd() }
            start()
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            touchX = event.x
            touchY = event.y
        }
        return super.onTouchEvent(event)
    }

    override fun performClick(): Boolean = super.performClick()

    override fun onDetachedFromWindow() {
        animator?.cancel()
        super.onDetachedFromWindow()
    }
}