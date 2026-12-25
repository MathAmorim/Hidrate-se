package com.mathamorim.hidratese.view

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import android.view.animation.LinearInterpolator
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Lightweight confetti/droplet particle burst view triggered when the user
 * crosses 100% of their daily hydration goal. Draws nothing when idle.
 */
class GoalCelebrationView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private data class Particle(
        val angleRad: Float,
        val speed: Float,
        val sizePx: Float,
        val color: Int,
        val isCircle: Boolean,
        val spinSpeed: Float,
        val initialRotation: Float
    )

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private var particles: List<Particle> = emptyList()
    private var progress: Float = 0f
    private var isAnimating: Boolean = false
    private var animator: ValueAnimator? = null

    private val palette = intArrayOf(
        0xFF06B6D4.toInt(), // Cyan
        0xFF22D3EE.toInt(), // Light cyan
        0xFF10B981.toInt(), // Emerald
        0xFFFACC15.toInt(), // Gold
        0xFFF97316.toInt(), // Orange
        0xFF8B5CF6.toInt()  // Violet
    )

    fun celebrate() {
        val density = resources.displayMetrics.density
        val random = Random(System.currentTimeMillis())
        particles = List(28) { i ->
            val baseAngle = (2.0 * PI * i / 28.0).toFloat()
            val jitter = (random.nextFloat() - 0.5f) * 0.28f
            Particle(
                angleRad = baseAngle + jitter,
                speed = (90f + random.nextFloat() * 110f) * density,
                sizePx = (4f + random.nextFloat() * 4.5f) * density,
                color = palette[i % palette.size],
                isCircle = i % 2 == 0,
                spinSpeed = (random.nextFloat() - 0.5f) * 420f,
                initialRotation = random.nextFloat() * 360f
            )
        }

        animator?.cancel()
        isAnimating = true
        progress = 0f
        animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 1400L
            interpolator = LinearInterpolator()
            addUpdateListener { anim ->
                progress = anim.animatedValue as Float
                invalidate()
            }
            addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: android.animation.Animator) {
                    isAnimating = false
                    particles = emptyList()
                    invalidate()
                }
            })
            start()
        }
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        animator?.cancel()
        animator = null
        isAnimating = false
    }

    override fun onDraw(canvas: Canvas) {
        if (!isAnimating || particles.isEmpty()) return

        val cx = width * 0.5f
        val cy = height * 0.5f
        val gravity = 150f * resources.displayMetrics.density
        val alpha = ((1f - progress * progress).coerceIn(0f, 1f) * 255).toInt()
        val easeOut = 1f - (1f - progress) * (1f - progress)

        particles.forEach { p ->
            val x = cx + cos(p.angleRad) * p.speed * easeOut
            val y = cy + sin(p.angleRad) * p.speed * easeOut + 0.5f * gravity * progress * progress

            paint.color = p.color
            paint.alpha = alpha

            if (p.isCircle) {
                canvas.drawCircle(x, y, p.sizePx * 0.5f, paint)
            } else {
                canvas.save()
                canvas.translate(x, y)
                canvas.rotate(p.initialRotation + p.spinSpeed * progress)
                val halfW = p.sizePx * 0.6f
                val halfH = p.sizePx * 0.32f
                canvas.drawRoundRect(-halfW, -halfH, halfW, halfH, halfH, halfH, paint)
                canvas.restore()
            }
        }
    }
}
