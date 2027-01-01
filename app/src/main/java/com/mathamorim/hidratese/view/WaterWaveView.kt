package com.mathamorim.hidratese.view

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.view.animation.LinearInterpolator
import kotlin.math.PI
import kotlin.math.sin

/**
 * Custom circular water-fill animation view with:
 * - Two seamless parallax sinusoidal wave layers (no reverse-jump artifacts)
 * - Smooth animated water level synced to hydration progress (0..100%)
 * - Subtle ripple/splash impulse when water is added
 * - Gentle rising micro-bubbles clipped inside the liquid
 * - Zero per-frame object allocations in [onDraw]
 */
class WaterWaveView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private data class Bubble(
        var xFraction: Float,
        var yFraction: Float,
        val radiusDp: Float,
        val speed: Float,
        val driftPhase: Float
    )

    private val clipPath = Path()
    private val backWavePath = Path()
    private val frontWavePath = Path()

    private val backWavePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val frontWavePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val crestHighlightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        color = Color.argb(95, 165, 243, 252) // Soft cyan crest sheen
    }
    private val bubblePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val bubbles = listOf(
        Bubble(0.24f, 0.85f, 2.2f, 0.0022f, 0.0f),
        Bubble(0.42f, 0.65f, 3.0f, 0.0017f, 1.4f),
        Bubble(0.58f, 0.92f, 1.8f, 0.0026f, 2.7f),
        Bubble(0.73f, 0.74f, 2.6f, 0.0019f, 4.1f),
        Bubble(0.35f, 0.45f, 1.6f, 0.0024f, 5.2f)
    )

    // Normalized progress [0f..1f]
    private var displayedProgress: Float = 0f
    private var targetProgress: Float = 0f

    // Continuous phase [0f..2*PI)
    private var frontPhase: Float = 0f
    private var backPhase: Float = 0f
    private var rippleBoost: Float = 0f

    private var waveAnimator: ValueAnimator? = null
    private var levelAnimator: ValueAnimator? = null
    private var rippleAnimator: ValueAnimator? = null

    private var lastFrameTimeMs: Long = 0L

    private val wavePrimaryColor: Int = 0xFF06B6D4.toInt()
    private val waveLightColor: Int = 0xFF22D3EE.toInt()
    private val waveDarkColor: Int = 0xFF0E7490.toInt()
    private var waveIsLightMode: Boolean = false
    private val physicsEngine = WaterPhysicsEngine()

    fun setLightMode(isLightMode: Boolean) {
        if (waveIsLightMode == isLightMode) return
        waveIsLightMode = isLightMode
        if (width > 0 && height > 0) {
            rebuildShaders(height.toFloat())
            invalidate()
        }
    }

    fun setSensorPhysicsEnabled(enabled: Boolean) {
        physicsEngine.setEnabled(enabled)
        if (!enabled && !isAttachedToWindow) {
            physicsEngine.resetImmediate()
        }
        invalidate()
    }

    fun onGravitySample(gx: Float, gy: Float, gz: Float) {
        physicsEngine.onGravitySample(gx, gy, gz)
    }

    fun onLinearAccelerationSample(ax: Float, ay: Float, az: Float) {
        physicsEngine.onLinearAcceleration(ax, ay, az)
    }

    fun onGyroscopeSample(omegaZRadPerSec: Float) {
        physicsEngine.onGyroscopeZ(omegaZRadPerSec)
    }

    private fun withAlpha(color: Int, alpha: Int): Int =
        Color.argb(alpha.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))

    private fun rebuildShaders(h: Float) {
        val backTopAlpha = if (waveIsLightMode) 55 else 95
        val backBottomAlpha = if (waveIsLightMode) 85 else 130
        val frontTopAlpha = if (waveIsLightMode) 90 else 155
        val frontBottomAlpha = if (waveIsLightMode) 125 else 200
        val verticalPad = h * 0.25f

        backWavePaint.shader = LinearGradient(
            0f, -verticalPad, 0f, h + verticalPad,
            withAlpha(waveLightColor, backTopAlpha),
            withAlpha(waveDarkColor, backBottomAlpha),
            Shader.TileMode.CLAMP
        )

        frontWavePaint.shader = LinearGradient(
            0f, -verticalPad, 0f, h + verticalPad,
            withAlpha(wavePrimaryColor, frontTopAlpha),
            withAlpha(waveDarkColor, frontBottomAlpha),
            Shader.TileMode.CLAMP
        )

        crestHighlightPaint.color = withAlpha(waveLightColor, if (waveIsLightMode) 115 else 95)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w <= 0 || h <= 0) return

        val cx = w / 2f
        val cy = h / 2f
        val radius = minOf(w, h) / 2f

        clipPath.reset()
        clipPath.addCircle(cx, cy, radius, Path.Direction.CW)

        rebuildShaders(h.toFloat())
        crestHighlightPaint.strokeWidth = resources.displayMetrics.density * 1.5f
    }

    /**
     * Smoothly animates the water fill level to [percentage] (clamped to 0..100).
     */
    fun setProgress(percentage: Int, animate: Boolean = true) {
        val clamped = clampProgress(percentage)
        if (clamped == targetProgress && levelAnimator?.isRunning == true) return
        targetProgress = clamped

        levelAnimator?.cancel()
        if (!animate || !isAttachedToWindow) {
            displayedProgress = clamped
            invalidate()
            return
        }

        levelAnimator = ValueAnimator.ofFloat(displayedProgress, clamped).apply {
            duration = 900L
            interpolator = DecelerateInterpolator()
            addUpdateListener { anim ->
                displayedProgress = anim.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    /**
     * Triggers a gentle splash/ripple impulse (e.g., right after adding water).
     */
    fun triggerRipple() {
        rippleAnimator?.cancel()
        rippleAnimator = ValueAnimator.ofFloat(1f, 0f).apply {
            duration = 1100L
            interpolator = DecelerateInterpolator()
            addUpdateListener { anim ->
                rippleBoost = anim.animatedValue as Float
            }
            start()
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        startWaveLoop()
    }

    override fun onDetachedFromWindow() {
        stopAllAnimators()
        super.onDetachedFromWindow()
    }

    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView, visibility)
        if (visibility == VISIBLE && isAttachedToWindow) {
            startWaveLoop()
        } else {
            waveAnimator?.cancel()
            waveAnimator = null
        }
    }

    private fun startWaveLoop() {
        if (waveAnimator?.isRunning == true) return
        lastFrameTimeMs = System.nanoTime() / 1_000_000L

        waveAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 2000L
            repeatCount = ValueAnimator.INFINITE
            interpolator = LinearInterpolator()
            addUpdateListener {
                val nowMs = System.nanoTime() / 1_000_000L
                val dtSec = ((nowMs - lastFrameTimeMs).coerceIn(0L, 64L)) / 1000f
                lastFrameTimeMs = nowMs

                physicsEngine.step(dtSec)

                // Seamless continuous phase advance (front & back at slightly different speeds)
                val combinedEnergy = maxOf(rippleBoost, physicsEngine.sloshEnergy * 0.9f)
                val speedMultiplier = 1f + (combinedEnergy * 0.85f)
                frontPhase = (frontPhase + dtSec * 2.1f * speedMultiplier) % TWO_PI
                backPhase = (backPhase - dtSec * 1.45f * speedMultiplier + TWO_PI) % TWO_PI

                advanceBubbles(dtSec)
                invalidate()
            }
            start()
        }
    }

    private fun advanceBubbles(dtSec: Float) {
        if (displayedProgress <= 0.04f) return
        val stepScale = dtSec * 60f
        for (bubble in bubbles) {
            bubble.yFraction -= bubble.speed * stepScale
            if (bubble.yFraction < 0.05f) {
                bubble.yFraction = 1.0f
            }
        }
    }

    private fun stopAllAnimators() {
        waveAnimator?.cancel()
        waveAnimator = null
        levelAnimator?.cancel()
        levelAnimator = null
        rippleAnimator?.cancel()
        rippleAnimator = null
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f || displayedProgress <= 0.001f) return

        val saveCount = canvas.save()
        canvas.clipPath(clipPath)

        // Attenuate tilt gently near 0% and 100% so full/empty states stay visually crisp
        val tiltEdgeFactor = when {
            displayedProgress > 0.94f -> ((1f - displayedProgress) / 0.06f).coerceIn(0f, 1f)
            displayedProgress < 0.04f -> (displayedProgress / 0.04f).coerceIn(0f, 1f)
            else -> 1f
        }
        val effectiveTiltDeg = physicsEngine.tiltAngleDegrees * tiltEdgeFactor
        if (kotlin.math.abs(effectiveTiltDeg) > 0.05f) {
            canvas.rotate(effectiveTiltDeg, w / 2f, h / 2f)
        }

        val combinedEnergy = maxOf(rippleBoost, physicsEngine.sloshEnergy * 0.9f)
        val baseWaterY = computeWaterLevelY(h, displayedProgress)
        val baseAmplitude = computeWaveAmplitude(h, displayedProgress, combinedEnergy)
        val overscan = maxOf(w, h) * 0.45f

        // Back wave (slower, slightly offset in phase and height)
        buildWavePath(
            path = backWavePath,
            width = w,
            height = h,
            overscan = overscan,
            baseY = baseWaterY - (baseAmplitude * 0.25f),
            amplitude = baseAmplitude * 0.85f,
            wavelength = w * 1.15f,
            phase = backPhase
        )
        canvas.drawPath(backWavePath, backWavePaint)

        // Front wave
        buildWavePath(
            path = frontWavePath,
            width = w,
            height = h,
            overscan = overscan,
            baseY = baseWaterY,
            amplitude = baseAmplitude,
            wavelength = w * 0.92f,
            phase = frontPhase
        )
        canvas.drawPath(frontWavePath, frontWavePaint)

        // Soft highlight along the front wave crest when water is visibly rising
        if (displayedProgress in 0.03f..0.97f) {
            canvas.drawPath(frontWavePath, crestHighlightPaint)
        }

        // Subtle rising micro-bubbles inside the water body
        drawBubbles(canvas, w, h, baseWaterY)

        canvas.restoreToCount(saveCount)
    }

    private fun buildWavePath(
        path: Path,
        width: Float,
        height: Float,
        overscan: Float,
        baseY: Float,
        amplitude: Float,
        wavelength: Float,
        phase: Float
    ) {
        path.reset()
        val startX = -overscan
        val endX = width + overscan
        val bottomY = height + overscan
        val step = (width / 40f).coerceAtLeast(4f)
        val angularFreq = TWO_PI / wavelength

        var x = startX
        val startY = baseY + amplitude * sin(startX * angularFreq + phase)
        path.moveTo(startX, startY)

        while (x <= endX) {
            val y = baseY + amplitude * sin(x * angularFreq + phase)
            path.lineTo(x, y)
            x += step
        }
        val endY = baseY + amplitude * sin(endX * angularFreq + phase)
        path.lineTo(endX, endY)
        path.lineTo(endX, bottomY)
        path.lineTo(startX, bottomY)
        path.close()
    }

    private fun drawBubbles(canvas: Canvas, width: Float, height: Float, surfaceY: Float) {
        val waterHeight = height - surfaceY
        if (waterHeight < height * 0.12f) return

        val density = resources.displayMetrics.density
        for (bubble in bubbles) {
            val y = surfaceY + (bubble.yFraction * waterHeight)
            val distFromSurface = (y - surfaceY) / waterHeight
            // Fade bubbles gently as they approach the wave surface
            val alpha = (distFromSurface.coerceIn(0f, 1f) * 85f).toInt()
            if (alpha <= 5) continue

            val driftX = sin(frontPhase + bubble.driftPhase) * (4f * density)
            val x = (bubble.xFraction * width) + driftX
            bubblePaint.color = Color.argb(alpha, 207, 250, 254)
            canvas.drawCircle(x, y, bubble.radiusDp * density, bubblePaint)
        }
    }

    companion object {
        private const val TWO_PI = (2.0 * PI).toFloat()

        internal fun clampProgress(percentage: Int): Float =
            (percentage.coerceIn(0, 100)) / 100f

        /**
         * Maps normalized progress [0..1] to vertical Y coordinate inside [height].
         * Keeps a subtle resting wave at 0% (bottom 12%) and smoothly fills to top at 100%.
         */
        internal fun computeWaterLevelY(height: Float, normalizedProgress: Float): Float {
            val clamped = normalizedProgress.coerceIn(0f, 1f)
            val minFill = 0.08f
            val maxFill = 0.96f
            val visualFill = minFill + (clamped * (maxFill - minFill))
            return height * (1f - visualFill)
        }

        /**
         * Computes wave amplitude: calm near 0% and 100%, richer in the middle,
         * with temporary boost during [rippleBoost] (0..1).
         */
        internal fun computeWaveAmplitude(
            height: Float,
            normalizedProgress: Float,
            rippleBoost: Float
        ): Float {
            val clampedProgress = normalizedProgress.coerceIn(0f, 1f)
            val clampedRipple = rippleBoost.coerceIn(0f, 1f)
            // Dampen amplitude slightly at very top so it fills cleanly
            val edgeDamping = if (clampedProgress > 0.92f) {
                ((1f - clampedProgress) / 0.08f).coerceIn(0.25f, 1f)
            } else {
                1f
            }
            val baseAmp = height * 0.028f * edgeDamping
            val boostAmp = height * 0.022f * clampedRipple
            return baseAmp + boostAmp
        }
    }
}
