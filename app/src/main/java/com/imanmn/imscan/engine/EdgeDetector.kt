package com.imanmn.imscan.engine

import android.graphics.Bitmap
import com.imanmn.imscan.data.NormalizedPoint
import com.imanmn.imscan.data.QuadCorners
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Pure-Kotlin fast document edge detector.
 * Downscales the image, computes Sobel gradient magnitudes & luminance contrast,
 * and estimates the 4 corners of the dominant bright rectangular sheet.
 */
object EdgeDetector {

    fun detectDocumentCorners(source: Bitmap): QuadCorners {
        val targetMax = 240
        val scale = targetMax.toFloat() / max(source.width, source.height).coerceAtLeast(1)
        val w = max(32, (source.width * scale).toInt())
        val h = max(32, (source.height * scale).toInt())
        val small = Bitmap.createScaledBitmap(source, w, h, true)

        val pixels = IntArray(w * h)
        small.getPixels(pixels, 0, w, 0, 0, w, h)
        if (small != source) small.recycle()

        // Convert to grayscale luminance [0..255]
        val gray = IntArray(w * h)
        var lumSum = 0L
        for (i in pixels.indices) {
            val c = pixels[i]
            val r = (c shr 16) and 0xFF
            val g = (c shr 8) and 0xFF
            val b = c and 0xFF
            val y = (r * 77 + g * 150 + b * 29) shr 8
            gray[i] = y
            lumSum += y
        }

        // Estimate border background luminance from outer 5% frame
        var borderSum = 0L
        var borderCount = 0
        val borderMarginX = max(2, w / 20)
        val borderMarginY = max(2, h / 20)
        for (y in 0 until h) {
            for (x in 0 until w) {
                if (x < borderMarginX || x >= w - borderMarginX || y < borderMarginY || y >= h - borderMarginY) {
                    borderSum += gray[y * w + x]
                    borderCount++
                }
            }
        }
        val borderMean = if (borderCount > 0) (borderSum / borderCount).toInt() else 100
        val globalMean = (lumSum / (w * h)).toInt()

        // Sobel gradient magnitude + foreground paper mask
        val edgeMap = IntArray(w * h)
        val isBrightPaper = BooleanArray(w * h)
        val lumThreshold = ((borderMean * 0.55f) + (globalMean * 0.45f) + 12f).toInt().coerceIn(70, 210)

        for (y in 1 until h - 1) {
            val row = y * w
            for (x in 1 until w - 1) {
                val tl = gray[(y - 1) * w + (x - 1)]
                val tc = gray[(y - 1) * w + x]
                val tr = gray[(y - 1) * w + (x + 1)]
                val ml = gray[row + (x - 1)]
                val mr = gray[row + (x + 1)]
                val bl = gray[(y + 1) * w + (x - 1)]
                val bc = gray[(y + 1) * w + x]
                val br = gray[(y + 1) * w + (x + 1)]

                val gx = -tl + tr - 2 * ml + 2 * mr - bl + br
                val gy = -tl - 2 * tc - tr + bl + 2 * bc + br
                val mag = abs(gx) + abs(gy)
                edgeMap[row + x] = mag
                isBrightPaper[row + x] = gray[row + x] >= lumThreshold
            }
        }

        // Find extreme corners using strong edge/paper points weighted toward each corner
        var bestTL = Pair(w * 0.07f, h * 0.07f)
        var bestTR = Pair(w * 0.93f, h * 0.07f)
        var bestBR = Pair(w * 0.93f, h * 0.93f)
        var bestBL = Pair(w * 0.07f, h * 0.93f)

        var scoreTL = Float.MAX_VALUE
        var scoreTR = Float.MAX_VALUE
        var scoreBR = Float.MAX_VALUE
        var scoreBL = Float.MAX_VALUE

        var hits = 0
        for (y in 2 until h - 2) {
            val row = y * w
            for (x in 2 until w - 2) {
                val mag = edgeMap[row + x]
                if (mag > 110 && isBrightPaper[row + x]) {
                    hits++
                    val fx = x.toFloat()
                    val fy = y.toFloat()

                    val dTL = fx + fy
                    if (dTL < scoreTL) {
                        scoreTL = dTL
                        bestTL = Pair(fx, fy)
                    }
                    val dTR = (w - 1 - fx) + fy
                    if (dTR < scoreTR) {
                        scoreTR = dTR
                        bestTR = Pair(fx, fy)
                    }
                    val dBR = (w - 1 - fx) + (h - 1 - fy)
                    if (dBR < scoreBR) {
                        scoreBR = dBR
                        bestBR = Pair(fx, fy)
                    }
                    val dBL = fx + (h - 1 - fy)
                    if (dBL < scoreBL) {
                        scoreBL = dBL
                        bestBL = Pair(fx, fy)
                    }
                }
            }
        }

        // Validate quad area & sanity; fallback to clean archival margins if uncertain
        if (hits < 40) return QuadCorners()

        val tl = NormalizedPoint((bestTL.first / w).coerceIn(0.01f, 0.45f), (bestTL.second / h).coerceIn(0.01f, 0.45f))
        val tr = NormalizedPoint((bestTR.first / w).coerceIn(0.55f, 0.99f), (bestTR.second / h).coerceIn(0.01f, 0.45f))
        val br = NormalizedPoint((bestBR.first / w).coerceIn(0.55f, 0.99f), (bestBR.second / h).coerceIn(0.55f, 0.99f))
        val bl = NormalizedPoint((bestBL.first / w).coerceIn(0.01f, 0.45f), (bestBL.second / h).coerceIn(0.55f, 0.99f))

        val quadArea = computeQuadArea(tl, tr, br, bl)
        return if (quadArea in 0.18f..0.98f) {
            QuadCorners(tl, tr, br, bl)
        } else {
            QuadCorners()
        }
    }

    private fun computeQuadArea(
        p0: NormalizedPoint,
        p1: NormalizedPoint,
        p2: NormalizedPoint,
        p3: NormalizedPoint
    ): Float {
        val sum1 = p0.x * p1.y + p1.x * p2.y + p2.x * p3.y + p3.x * p0.y
        val sum2 = p0.y * p1.x + p1.y * p2.x + p2.y * p3.x + p3.y * p0.x
        return abs(sum1 - sum2) * 0.5f
    }
}
