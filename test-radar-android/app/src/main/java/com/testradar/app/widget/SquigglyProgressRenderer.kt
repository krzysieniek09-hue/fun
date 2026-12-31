package com.testradar.app.widget

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import kotlin.math.PI
import kotlin.math.sin

/**
 * Pure-Kotlin geometry and phase calculations for the Pixel OS Media Player
 * squiggly progress bar, kept separate from Android Canvas for JVM unit testing.
 */
object SquigglyWaveMath {

    const val FRAME_COUNT = 6
    const val BITMAP_WIDTH_PX = 360
    const val BITMAP_HEIGHT_PX = 32
    const val WAVELENGTH_PX = 36f
    const val MAX_AMPLITUDE_PX = 5.5f

    /**
     * Returns phase offset in radians for animation frame [frameIndex] in `[0, frameCount)`.
     * Wraps cleanly over one full wavelength (`2π`) so the `ViewFlipper` loop is seamless.
     */
    fun phaseRadiansForFrame(frameIndex: Int, frameCount: Int = FRAME_COUNT): Float {
        val safeCount = frameCount.coerceAtLeast(1)
        val normalized = ((frameIndex % safeCount) + safeCount) % safeCount
        return (2.0 * PI * normalized.toDouble() / safeCount.toDouble()).toFloat()
    }

    /**
     * Clamps progress percentage `0..100` to `[0f, 1f]`.
     */
    fun progressFraction(progressPercent: Int): Float {
        return (progressPercent.coerceIn(0, 100)) / 100f
    }

    /**
     * Computes the horizontal X coordinate of the Pixel-style vertical pill thumb.
     */
    fun thumbCenterX(widthPx: Float, horizontalInsetPx: Float, progressPercent: Int): Float {
        val usable = (widthPx - horizontalInsetPx * 2f).coerceAtLeast(0f)
        return horizontalInsetPx + usable * progressFraction(progressPercent)
    }

    /**
     * Computes the vertical Y coordinate of the sine wave at horizontal position [xPx],
     * tapering smoothly near the start and thumb ends just like Android SystemUI's
     * `SquigglyProgress` drawable.
     */
    fun waveY(
        xPx: Float,
        startX: Float,
        endX: Float,
        centerY: Float,
        phaseRadians: Float,
        wavelengthPx: Float = WAVELENGTH_PX,
        amplitudePx: Float = MAX_AMPLITUDE_PX
    ): Float {
        val span = (endX - startX).coerceAtLeast(1f)
        val distFromStart = (xPx - startX).coerceAtLeast(0f)
        val distFromEnd = (endX - xPx).coerceAtLeast(0f)
        val taperDist = minOf(wavelengthPx * 0.45f, span * 0.35f).coerceAtLeast(1f)
        val startTaper = (distFromStart / taperDist).coerceIn(0f, 1f)
        val endTaper = (distFromEnd / taperDist).coerceIn(0f, 1f)
        val envelope = minOf(startTaper, endTaper)
        val angle = ((xPx - startX) / wavelengthPx) * (2.0 * PI).toFloat() - phaseRadians
        return centerY + sin(angle.toDouble()).toFloat() * amplitudePx * envelope
    }

    /**
     * Estimates total RGBA memory footprint of all rendered frames so we stay
     * comfortably under Android's 1 MB Binder IPC limit for RemoteViews.
     */
    fun estimatedTotalBinderBytes(
        widthPx: Int = BITMAP_WIDTH_PX,
        heightPx: Int = BITMAP_HEIGHT_PX,
        frameCount: Int = FRAME_COUNT
    ): Int = widthPx * heightPx * 4 * frameCount
}

/**
 * Renders crisp, anti-aliased frames of the Android 14–16 Pixel Media Player
 * squiggly progress line (wavy active segment + vertical pill thumb + flat tonal track)
 * for `RemoteViews` `ViewFlipper` animation.
 */
object SquigglyProgressRenderer {

    fun renderFrame(
        progressPercent: Int,
        frameIndex: Int,
        activeColor: Int,
        trackColor: Int,
        widthPx: Int = SquigglyWaveMath.BITMAP_WIDTH_PX,
        heightPx: Int = SquigglyWaveMath.BITMAP_HEIGHT_PX
    ): Bitmap {
        val bitmap = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val insetX = 12f
        val centerY = heightPx / 2f
        val strokeWidth = 5.5f
        val thumbHalfW = 3.2f
        val thumbHalfH = 11.5f
        val thumbGap = 7.5f

        val thumbX = SquigglyWaveMath.thumbCenterX(widthPx.toFloat(), insetX, progressPercent)
        val endX = widthPx.toFloat() - insetX

        // 1. Flat rounded tonal track (remaining segment)
        val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = trackColor
            style = Paint.Style.STROKE
            this.strokeWidth = strokeWidth
            strokeCap = Paint.Cap.ROUND
        }
        val trackStartX = (thumbX + thumbGap).coerceAtMost(endX)
        if (endX - trackStartX > 2f) {
            canvas.drawLine(trackStartX, centerY, endX, centerY, trackPaint)
        }

        // 2. Animated sine-wave active segment (Pixel Media Player signature squiggle)
        val waveEndX = (thumbX - thumbGap).coerceAtLeast(insetX)
        if (waveEndX - insetX > 3f) {
            val phase = SquigglyWaveMath.phaseRadiansForFrame(frameIndex)
            val path = Path()
            val stepPx = 2f
            var x = insetX
            var first = true
            while (x <= waveEndX) {
                val y = SquigglyWaveMath.waveY(
                    xPx = x,
                    startX = insetX,
                    endX = waveEndX,
                    centerY = centerY,
                    phaseRadians = phase
                )
                if (first) {
                    path.moveTo(x, y)
                    first = false
                } else {
                    path.lineTo(x, y)
                }
                x += stepPx
            }
            path.lineTo(
                waveEndX,
                SquigglyWaveMath.waveY(
                    xPx = waveEndX,
                    startX = insetX,
                    endX = waveEndX,
                    centerY = centerY,
                    phaseRadians = phase
                )
            )

            val wavePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = activeColor
                style = Paint.Style.STROKE
                this.strokeWidth = strokeWidth
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
            }
            canvas.drawPath(path, wavePaint)
        }

        // 3. Vertical rounded-pill scrubber thumb (Pixel Media Player signature thumb)
        val thumbPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = activeColor
            style = Paint.Style.FILL
        }
        val thumbRect = RectF(
            thumbX - thumbHalfW,
            centerY - thumbHalfH,
            thumbX + thumbHalfW,
            centerY + thumbHalfH
        )
        canvas.drawRoundRect(thumbRect, thumbHalfW, thumbHalfW, thumbPaint)

        return bitmap
    }
}
