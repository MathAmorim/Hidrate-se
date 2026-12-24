package com.mathamorim.hidratese.view

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.view.animation.LinearInterpolator
import kotlin.math.PI
import kotlin.math.sin

/**
 * Custom animated streak flame view whose height, color palette, glow, and embers
 * evolve dynamically with the user's consecutive hydration streak:
 * - 0 days: Dormant grey-blue ember
 * - 1..2 days: Initial warm spark
 * - 3..6 days: Lively orange/yellow flame
 * - 7..29 days: Intense white-hot flame
 * - 30+ days: Legendary blue-cyan flame
 */
class StreakFireView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    enum class FireTier(
        val outerBottomColor: Int,
        val outerTopColor: Int,
        val innerBottomColor: Int,
        val innerTopColor: Int,
        val glowColor: Int,
        val emberColor: Int,
        val baseHeightRatio: Float,
        val speedMultiplier: Float,
        val activeEmbers: Int
    ) {
        DORMANT(
            outerBottomColor = 0xFF4B5563.toInt(),
            outerTopColor = 0xFF6B7280.toInt(),
            innerBottomColor = 0xFF9CA3AF.toInt(),
            innerTopColor = 0xFFD1D5DB.toInt(),
            glowColor = 0x1E94A3B8,
            emberColor = 0xFF9CA3AF.toInt(),
            baseHeightRatio = 0.56f,
            speedMultiplier = 0.45f,
            activeEmbers = 0
        ),
        SPARK(
            outerBottomColor = 0xFFDC2626.toInt(),
            outerTopColor = 0xFFF97316.toInt(),
            innerBottomColor = 0xFFFB923C.toInt(),
            innerTopColor = 0xFFFDE047.toInt(),
            glowColor = 0x46F97316,
            emberColor = 0xFFFDBA74.toInt(),
            baseHeightRatio = 0.66f,
            speedMultiplier = 0.85f,
            activeEmbers = 2
        ),
        LIVELY(
            outerBottomColor = 0xFFEF4444.toInt(),
            outerTopColor = 0xFFF97316.toInt(),
            innerBottomColor = 0xFFFACC15.toInt(),
            innerTopColor = 0xFFFEF9C3.toInt(),
            glowColor = 0x69F97316,
            emberColor = 0xFFFDE047.toInt(),
            baseHeightRatio = 0.76f,
            speedMultiplier = 1.1f,
            activeEmbers = 4
        ),
        INTENSE(
            outerBottomColor = 0xFFDC2626.toInt(),
            outerTopColor = 0xFFFB923C.toInt(),
            innerBottomColor = 0xFFFEF08A.toInt(),
            innerTopColor = 0xFFFFFFFF.toInt(),
            glowColor = 0x82FB923C.toInt(),
            emberColor = 0xFFFEF08A.toInt(),
            baseHeightRatio = 0.84f,
            speedMultiplier = 1.35f,
            activeEmbers = 5
        ),
        LEGENDARY(
            outerBottomColor = 0xFF0E7490.toInt(),
            outerTopColor = 0xFF06B6D4.toInt(),
            innerBottomColor = 0xFF67E8F9.toInt(),
            innerTopColor = 0xFFF0FDFF.toInt(),
            glowColor = 0x8722D3EE.toInt(),
            emberColor = 0xFFA5F3FC.toInt(),
            baseHeightRatio = 0.88f,
            speedMultiplier = 1.45f,
            activeEmbers = 5
        )
    }

    private data class Ember(
        val baseXOffset: Float,
        var progress: Float,
        val speed: Float,
        val radiusDp: Float,
        val swayPhase: Float
    )

    private val outerFlamePath = Path()
    private val innerFlamePath = Path()

    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val outerFlamePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val innerFlamePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val emberPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }

    private val embers = listOf(
        Ember(-0.16f, 0.15f, 0.011f, 1.8f, 0.0f),
        Ember(0.14f, 0.52f, 0.0095f, 1.5f, 1.7f),
        Ember(-0.05f, 0.80f, 0.0125f, 1.3f, 3.1f),
        Ember(0.20f, 0.33f, 0.010f, 1.6f, 4.4f),
        Ember(-0.22f, 0.68f, 0.0115f, 1.2f, 5.5f)
    )

    private var currentTier: FireTier = FireTier.DORMANT
    private var phase: Float = 0f
    private var igniteBoost: Float = 0f
    private var lastFrameTimeMs: Long = 0L

    private var flickerAnimator: ValueAnimator? = null
    private var igniteAnimator: ValueAnimator? = null

    fun setStreak(days: Int) {
        val newTier = resolveTier(days)
        if (newTier != currentTier) {
            currentTier = newTier
            rebuildShaders(width, height)
            invalidate()
        }
    }

    /**
     * Plays a brief energetic ignition flare (e.g., when streak increments).
     */
    fun triggerIgnite() {
        igniteAnimator?.cancel()
        igniteAnimator = ValueAnimator.ofFloat(1f, 0f).apply {
            duration = 950L
            interpolator = DecelerateInterpolator()
            addUpdateListener { anim ->
                igniteBoost = anim.animatedValue as Float
            }
            start()
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        rebuildShaders(w, h)
    }

    private fun rebuildShaders(w: Int, h: Int) {
        if (w <= 0 || h <= 0) return

        val cx = w / 2f
        val cy = h * 0.62f
        val glowRadius = minOf(w, h) * 0.5f

        glowPaint.shader = RadialGradient(
            cx,
            cy,
            glowRadius.coerceAtLeast(1f),
            currentTier.glowColor,
            Color.TRANSPARENT,
            Shader.TileMode.CLAMP
        )

        outerFlamePaint.shader = LinearGradient(
            0f,
            h.toFloat(),
            0f,
            h * 0.12f,
            currentTier.outerBottomColor,
            currentTier.outerTopColor,
            Shader.TileMode.CLAMP
        )

        innerFlamePaint.shader = LinearGradient(
            0f,
            h * 0.92f,
            0f,
            h * 0.35f,
            currentTier.innerBottomColor,
            currentTier.innerTopColor,
            Shader.TileMode.CLAMP
        )
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        startFlickerLoop()
    }

    override fun onDetachedFromWindow() {
        stopAllAnimators()
        super.onDetachedFromWindow()
    }

    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView, visibility)
        if (visibility == VISIBLE && isAttachedToWindow) {
            startFlickerLoop()
        } else {
            flickerAnimator?.cancel()
            flickerAnimator = null
        }
    }

    private fun startFlickerLoop() {
        if (flickerAnimator?.isRunning == true) return
        lastFrameTimeMs = System.nanoTime() / 1_000_000L

        flickerAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 1600L
            repeatCount = ValueAnimator.INFINITE
            interpolator = LinearInterpolator()
            addUpdateListener {
                val nowMs = System.nanoTime() / 1_000_000L
                val dtSec = ((nowMs - lastFrameTimeMs).coerceIn(0L, 64L)) / 1000f
                lastFrameTimeMs = nowMs

                val speed = (3.4f * currentTier.speedMultiplier) * (1f + igniteBoost * 0.9f)
                phase = (phase + dtSec * speed) % TWO_PI

                advanceEmbers(dtSec)
                invalidate()
            }
            start()
        }
    }

    private fun advanceEmbers(dtSec: Float) {
        val activeCount = currentTier.activeEmbers
        if (activeCount <= 0 && igniteBoost <= 0.05f) return

        val stepScale = dtSec * 60f * (1f + igniteBoost * 0.8f)
        for (i in embers.indices) {
            val ember = embers[i]
            ember.progress += ember.speed * stepScale
            if (ember.progress >= 1f) {
                ember.progress -= 1f
            }
        }
    }

    private fun stopAllAnimators() {
        flickerAnimator?.cancel()
        flickerAnimator = null
        igniteAnimator?.cancel()
        igniteAnimator = null
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val cx = w / 2f
        val baseY = h * 0.90f

        // Organic dual-harmonic sway
        val sway = (sin(phase) * 0.65f + sin(phase * 1.9f + 0.8f) * 0.35f)
        val pulse = 0.5f + 0.5f * sin(phase * 1.5f)
        val heightScale = computeFlameHeightRatio(currentTier, igniteBoost, pulse)

        // 1. Breathing radial glow halo
        val glowScale = 0.88f + (pulse * 0.14f) + (igniteBoost * 0.18f)
        canvas.save()
        canvas.scale(glowScale, glowScale, cx, h * 0.62f)
        canvas.drawCircle(cx, h * 0.62f, minOf(w, h) * 0.48f, glowPaint)
        canvas.restore()

        // 2. Outer organic flame
        val outerHeight = h * heightScale
        val outerHalfWidth = w * (0.31f + pulse * 0.025f + igniteBoost * 0.03f)
        val outerTipX = cx + (sway * w * 0.075f)
        val outerTipY = (baseY - outerHeight).coerceAtLeast(h * 0.06f)

        buildFlamePath(
            path = outerFlamePath,
            cx = cx,
            baseY = baseY,
            halfWidth = outerHalfWidth,
            tipX = outerTipX,
            tipY = outerTipY
        )
        canvas.drawPath(outerFlamePath, outerFlamePaint)

        // 3. Inner bright core flame (slightly out-of-phase sway)
        val innerSway = sin(phase * 1.25f + 1.1f)
        val innerHeight = outerHeight * 0.58f
        val innerHalfWidth = outerHalfWidth * 0.54f
        val innerTipX = cx + (innerSway * w * 0.045f)
        val innerTipY = baseY - innerHeight

        buildFlamePath(
            path = innerFlamePath,
            cx = cx,
            baseY = baseY - (h * 0.03f),
            halfWidth = innerHalfWidth,
            tipX = innerTipX,
            tipY = innerTipY
        )
        canvas.drawPath(innerFlamePath, innerFlamePaint)

        // 4. Rising embers / sparks
        drawEmbers(canvas, w, h, cx, outerTipY)
    }

    private fun buildFlamePath(
        path: Path,
        cx: Float,
        baseY: Float,
        halfWidth: Float,
        tipX: Float,
        tipY: Float
    ) {
        path.reset()
        val height = baseY - tipY

        // Start at bottom center
        path.moveTo(cx, baseY)

        // Right teardrop contour curving up to tip
        path.cubicTo(
            cx + halfWidth * 1.18f, baseY - height * 0.04f,
            cx + halfWidth * 1.05f, baseY - height * 0.55f,
            tipX, tipY
        )

        // Left teardrop contour curving back down to bottom center
        path.cubicTo(
            cx - halfWidth * 1.05f, baseY - height * 0.55f,
            cx - halfWidth * 1.18f, baseY - height * 0.04f,
            cx, baseY
        )
        path.close()
    }

    private fun drawEmbers(canvas: Canvas, width: Float, height: Float, cx: Float, tipY: Float) {
        val count = if (igniteBoost > 0.1f) embers.size else currentTier.activeEmbers
        if (count <= 0) return

        val density = resources.displayMetrics.density
        val baseColor = currentTier.emberColor
        val r = Color.red(baseColor)
        val g = Color.green(baseColor)
        val b = Color.blue(baseColor)

        for (i in 0 until count.coerceAtMost(embers.size)) {
            val ember = embers[i]
            val p = ember.progress
            val y = (tipY + height * 0.14f) - (p * height * 0.42f)
            if (y < height * 0.03f) continue

            val drift = sin(phase + ember.swayPhase) * (width * 0.06f)
            val x = cx + (ember.baseXOffset * width) + drift
            // Fade in briefly, then fade out toward top
            val alphaFactor = if (p < 0.2f) p / 0.2f else (1f - p) / 0.8f
            val alpha = (alphaFactor.coerceIn(0f, 1f) * 210f).toInt()
            if (alpha <= 5) continue

            emberPaint.color = Color.argb(alpha, r, g, b)
            val radius = ember.radiusDp * density * (1f - p * 0.45f)
            canvas.drawCircle(x, y, radius, emberPaint)
        }
    }

    companion object {
        private const val TWO_PI = (2.0 * PI).toFloat()

        fun resolveTier(streakDays: Int): FireTier = when {
            streakDays <= 0 -> FireTier.DORMANT
            streakDays <= 2 -> FireTier.SPARK
            streakDays <= 6 -> FireTier.LIVELY
            streakDays <= 29 -> FireTier.INTENSE
            else -> FireTier.LEGENDARY
        }

        internal fun computeFlameHeightRatio(
            tier: FireTier,
            igniteBoost: Float,
            pulse: Float
        ): Float {
            val clampedPulse = pulse.coerceIn(0f, 1f)
            val clampedIgnite = igniteBoost.coerceIn(0f, 1f)
            return (tier.baseHeightRatio + (clampedPulse * 0.05f) + (clampedIgnite * 0.10f))
                .coerceIn(0.45f, 0.94f)
        }
    }
}
