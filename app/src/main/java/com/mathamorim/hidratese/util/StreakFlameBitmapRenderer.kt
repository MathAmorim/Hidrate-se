package com.mathamorim.hidratese.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import com.mathamorim.hidratese.view.StreakFireView

/**
 * Renders a crisp 2-layer gradient flame Bitmap matching [StreakFireView.FireTier]
 * for RemoteViews surfaces (home screen widgets & permanent notification).
 */
object StreakFlameBitmapRenderer {

    private const val TEXT_COLOR_SPARK = 0xFFF97316.toInt()
    private const val TEXT_COLOR_LIVELY = 0xFFEA580C.toInt()
    private const val TEXT_COLOR_INTENSE = 0xFFF59E0B.toInt()
    private const val TEXT_COLOR_LEGENDARY = 0xFF06B6D4.toInt()

    fun resolveTier(streakDays: Int): StreakFireView.FireTier =
        StreakFireView.resolveTier(streakDays)

    fun resolveBadgeTextColor(streakDays: Int, dormantColor: Int): Int =
        when (resolveTier(streakDays)) {
            StreakFireView.FireTier.DORMANT -> dormantColor
            StreakFireView.FireTier.SPARK -> TEXT_COLOR_SPARK
            StreakFireView.FireTier.LIVELY -> TEXT_COLOR_LIVELY
            StreakFireView.FireTier.INTENSE -> TEXT_COLOR_INTENSE
            StreakFireView.FireTier.LEGENDARY -> TEXT_COLOR_LEGENDARY
        }

    fun renderFlameBitmap(context: Context, streakDays: Int, sizeDp: Int = 18): Bitmap {
        val tier = resolveTier(streakDays)
        val density = context.resources.displayMetrics.density
        val sizePx = (sizeDp * density).toInt().coerceAtLeast(16)
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val w = sizePx.toFloat()
        val h = sizePx.toFloat()
        val cx = w * 0.5f
        val baseY = h * 0.90f
        val flameHeight = h * (0.64f + tier.baseHeightRatio * 0.16f)
        val topY = (baseY - flameHeight).coerceAtLeast(h * 0.08f)
        val halfWidth = w * 0.34f

        // Soft ambient glow behind the flame
        if (tier != StreakFireView.FireTier.DORMANT) {
            val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                shader = RadialGradient(
                    cx,
                    baseY - flameHeight * 0.38f,
                    w * 0.46f,
                    tier.glowColor,
                    0x00000000,
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawCircle(cx, baseY - flameHeight * 0.38f, w * 0.46f, glowPaint)
        }

        // Outer flame silhouette
        val outerPath = Path().apply {
            moveTo(cx, baseY)
            cubicTo(
                cx - halfWidth * 1.15f, baseY,
                cx - halfWidth * 1.05f, baseY - flameHeight * 0.48f,
                cx - halfWidth * 0.25f, baseY - flameHeight * 0.72f
            )
            cubicTo(
                cx - halfWidth * 0.12f, baseY - flameHeight * 0.86f,
                cx - halfWidth * 0.05f, topY + flameHeight * 0.08f,
                cx, topY
            )
            cubicTo(
                cx + halfWidth * 0.15f, topY + flameHeight * 0.18f,
                cx + halfWidth * 0.48f, baseY - flameHeight * 0.64f,
                cx + halfWidth * 0.62f, baseY - flameHeight * 0.44f
            )
            cubicTo(
                cx + halfWidth * 1.12f, baseY - flameHeight * 0.36f,
                cx + halfWidth * 1.15f, baseY,
                cx, baseY
            )
            close()
        }

        val outerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            shader = LinearGradient(
                cx, baseY, cx, topY,
                tier.outerBottomColor,
                tier.outerTopColor,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawPath(outerPath, outerPaint)

        // Inner bright core
        val innerHeight = flameHeight * 0.56f
        val innerHalfWidth = halfWidth * 0.50f
        val innerBaseY = baseY - h * 0.05f
        val innerTopY = innerBaseY - innerHeight

        val innerPath = Path().apply {
            moveTo(cx, innerBaseY)
            cubicTo(
                cx - innerHalfWidth * 1.1f, innerBaseY,
                cx - innerHalfWidth * 0.9f, innerBaseY - innerHeight * 0.55f,
                cx, innerTopY
            )
            cubicTo(
                cx + innerHalfWidth * 0.9f, innerBaseY - innerHeight * 0.55f,
                cx + innerHalfWidth * 1.1f, innerBaseY,
                cx, innerBaseY
            )
            close()
        }

        val innerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            shader = LinearGradient(
                cx, innerBaseY, cx, innerTopY,
                tier.innerBottomColor,
                tier.innerTopColor,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawPath(innerPath, innerPaint)

        // Subtle ember spark for higher tiers
        if (tier.activeEmbers >= 4) {
            val emberPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = tier.emberColor
            }
            canvas.drawCircle(cx + halfWidth * 0.65f, topY + flameHeight * 0.14f, w * 0.055f, emberPaint)
        }

        return bitmap
    }
}
