package com.imanmn.imscan.engine

import android.graphics.Bitmap
import android.graphics.Matrix
import com.imanmn.imscan.data.QuadCorners
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Pure-Kotlin perspective warp (Homography 3x3 + Bilinear Interpolation).
 * Transforms any skewed quadrilateral document region into a crisp rectangular sheet.
 */
object PerspectiveTransformer {

    fun rotateBitmap(source: Bitmap, degrees: Int): Bitmap {
        val norm = ((degrees % 360) + 360) % 360
        if (norm == 0) return source
        val matrix = Matrix().apply { postRotate(norm.toFloat()) }
        return Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
    }

    fun warpPerspective(
        source: Bitmap,
        corners: QuadCorners,
        maxOutputDimension: Int = 2200
    ): Bitmap {
        val sw = source.width
        val sh = source.height

        val x0 = corners.topLeft.x * sw
        val y0 = corners.topLeft.y * sh
        val x1 = corners.topRight.x * sw
        val y1 = corners.topRight.y * sh
        val x2 = corners.bottomRight.x * sw
        val y2 = corners.bottomRight.y * sh
        val x3 = corners.bottomLeft.x * sw
        val y3 = corners.bottomLeft.y * sh

        // Compute natural straightened width & height from the 4 edges
        val topW = hypot((x1 - x0).toDouble(), (y1 - y0).toDouble())
        val botW = hypot((x2 - x3).toDouble(), (y2 - y3).toDouble())
        val leftH = hypot((x3 - x0).toDouble(), (y3 - y0).toDouble())
        val rightH = hypot((x2 - x1).toDouble(), (y2 - y1).toDouble())

        var outW = max(topW, botW).roundToInt().coerceAtLeast(120)
        var outH = max(leftH, rightH).roundToInt().coerceAtLeast(120)

        // Cap output dimension to keep processing fast and memory-safe
        val maxSide = max(outW, outH)
        if (maxSide > maxOutputDimension) {
            val factor = maxOutputDimension.toDouble() / maxSide
            outW = (outW * factor).roundToInt().coerceAtLeast(120)
            outH = (outH * factor).roundToInt().coerceAtLeast(120)
        }

        // Solve inverse homography: maps destination rect (0,0)-(outW,outH) -> source quad
        val dstPts = doubleArrayOf(
            0.0, 0.0,
            (outW - 1).toDouble(), 0.0,
            (outW - 1).toDouble(), (outH - 1).toDouble(),
            0.0, (outH - 1).toDouble()
        )
        val srcPts = doubleArrayOf(
            x0.toDouble(), y0.toDouble(),
            x1.toDouble(), y1.toDouble(),
            x2.toDouble(), y2.toDouble(),
            x3.toDouble(), y3.toDouble()
        )

        val h = solveHomography(dstPts, srcPts) ?: return Bitmap.createScaledBitmap(source, outW, outH, true)

        val srcPixels = IntArray(sw * sh)
        source.getPixels(srcPixels, 0, sw, 0, 0, sw, sh)
        val dstPixels = IntArray(outW * outH)

        val h0 = h[0]; val h1 = h[1]; val h2 = h[2]
        val h3 = h[3]; val h4 = h[4]; val h5 = h[5]
        val h6 = h[6]; val h7 = h[7]

        val maxX = sw - 2
        val maxY = sh - 2

        for (dy in 0 until outH) {
            val rowOffset = dy * outW
            val hy1 = h1 * dy + h2
            val hy4 = h4 * dy + h5
            val hy7 = h7 * dy + 1.0

            for (dx in 0 until outW) {
                val denom = h6 * dx + hy7
                if (abs(denom) < 1e-8) continue
                val invDenom = 1.0 / denom
                val sx = (h0 * dx + hy1) * invDenom
                val sy = (h3 * dx + hy4) * invDenom

                val ix = sx.toInt()
                val iy = sy.toInt()
                if (ix < 0 || iy < 0 || ix > maxX || iy > maxY) {
                    val cx = ix.coerceIn(0, sw - 1)
                    val cy = iy.coerceIn(0, sh - 1)
                    dstPixels[rowOffset + dx] = srcPixels[cy * sw + cx]
                } else {
                    val fx = (sx - ix).toFloat()
                    val fy = (sy - iy).toFloat()
                    val ifx = 1f - fx
                    val ify = 1f - fy

                    val idx00 = iy * sw + ix
                    val c00 = srcPixels[idx00]
                    val c10 = srcPixels[idx00 + 1]
                    val c01 = srcPixels[idx00 + sw]
                    val c11 = srcPixels[idx00 + sw + 1]

                    val w00 = ifx * ify
                    val w10 = fx * ify
                    val w01 = ifx * fy
                    val w11 = fx * fy

                    val r = (((c00 shr 16) and 0xFF) * w00 +
                            ((c10 shr 16) and 0xFF) * w10 +
                            ((c01 shr 16) and 0xFF) * w01 +
                            ((c11 shr 16) and 0xFF) * w11).toInt().coerceIn(0, 255)

                    val g = (((c00 shr 8) and 0xFF) * w00 +
                            ((c10 shr 8) and 0xFF) * w10 +
                            ((c01 shr 8) and 0xFF) * w01 +
                            ((c11 shr 8) and 0xFF) * w11).toInt().coerceIn(0, 255)

                    val b = ((c00 and 0xFF) * w00 +
                            (c10 and 0xFF) * w10 +
                            (c01 and 0xFF) * w01 +
                            (c11 and 0xFF) * w11).toInt().coerceIn(0, 255)

                    dstPixels[rowOffset + dx] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
                }
            }
        }

        return Bitmap.createBitmap(dstPixels, outW, outH, Bitmap.Config.ARGB_8888)
    }

    /**
     * Solves 8x8 linear system A * h = b via Gaussian elimination with partial pivoting.
     */
    private fun solveHomography(from: DoubleArray, to: DoubleArray): DoubleArray? {
        val a = Array(8) { DoubleArray(9) }
        for (i in 0 until 4) {
            val x = from[i * 2]
            val y = from[i * 2 + 1]
            val u = to[i * 2]
            val v = to[i * 2 + 1]

            val r1 = i * 2
            a[r1][0] = x; a[r1][1] = y; a[r1][2] = 1.0
            a[r1][3] = 0.0; a[r1][4] = 0.0; a[r1][5] = 0.0
            a[r1][6] = -u * x; a[r1][7] = -u * y; a[r1][8] = u

            val r2 = r1 + 1
            a[r2][0] = 0.0; a[r2][1] = 0.0; a[r2][2] = 0.0
            a[r2][3] = x; a[r2][4] = y; a[r2][5] = 1.0
            a[r2][6] = -v * x; a[r2][7] = -v * y; a[r2][8] = v
        }

        for (col in 0 until 8) {
            var pivot = col
            for (row in col + 1 until 8) {
                if (abs(a[row][col]) > abs(a[pivot][col])) pivot = row
            }
            if (abs(a[pivot][col]) < 1e-10) return null
            if (pivot != col) {
                val tmp = a[col]
                a[col] = a[pivot]
                a[pivot] = tmp
            }
            val div = a[col][col]
            for (j in col until 9) a[col][j] /= div
            for (row in 0 until 8) {
                if (row != col) {
                    val factor = a[row][col]
                    for (j in col until 9) {
                        a[row][j] -= factor * a[col][j]
                    }
                }
            }
        }
        return DoubleArray(8) { a[it][8] }
    }
}
