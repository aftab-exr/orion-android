package com.aaftab.orion

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.widget.FrameLayout

class GlowFrame(context: Context, attrs: AttributeSet) : FrameLayout(context, attrs) {
    private val dp = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private var intensity = 1f
    private var volume = 0f
    private var phase = Phase.IDLE
    private val animator = ValueAnimator.ofFloat(0.4f, 1f).apply {
        repeatMode = ValueAnimator.REVERSE
        repeatCount = ValueAnimator.INFINITE
        addUpdateListener {
            intensity = it.animatedValue as Float
            invalidate()
        }
    }

    fun show(value: Phase, reduced: Boolean) {
        animator.cancel()
        volume = 0f
        phase = value
        intensity = 1f
        val period = when (value) {
            Phase.LISTENING -> 900L
            Phase.THINKING, Phase.CHECKING -> 600L
            Phase.SPEAKING -> 750L
            else -> 0L
        }
        if (period > 0 && !reduced && ValueAnimator.areAnimatorsEnabled() && isShown) {
            animator.duration = period
            animator.start()
        }
        invalidate()
    }

    fun level(db: Float) {
        if (phase == Phase.LISTENING && animator.isRunning) {
            volume = volume * 0.8f + (db / 12f).coerceIn(0f, 1f) * 0.2f
        }
    }

    override fun onVisibilityAggregated(isVisible: Boolean) {
        super.onVisibilityAggregated(isVisible)
        if (!isVisible) {
            animator.cancel()
            intensity = 1f
            volume = 0f
        }
    }

    override fun dispatchDraw(canvas: Canvas) {
        super.dispatchDraw(canvas)
        if (phase == Phase.IDLE) return
        paint.color = when (phase) {
            Phase.ERROR -> 0xffff8466.toInt()
            Phase.THINKING, Phase.CHECKING -> 0xffd83a49.toInt()
            Phase.HANDOFF -> 0xffb9253c.toInt()
            else -> 0xffff596b.toInt()
        }
        val inset = 4 * dp
        for (layer in 3 downTo 1) {
            paint.strokeWidth = dp * (if (layer == 1) 2f + volume else layer * 3f)
            paint.alpha = ((if (layer == 1) 245 else 28) * intensity).toInt()
            canvas.drawRoundRect(inset, paddingTop + inset, width - inset, height - paddingBottom - inset,
                18 * dp, 18 * dp, paint)
        }
    }

    override fun onDetachedFromWindow() {
        animator.cancel()
        super.onDetachedFromWindow()
    }
}
