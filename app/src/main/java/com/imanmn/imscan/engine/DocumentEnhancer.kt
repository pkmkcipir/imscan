package com.imanmn.imscan.engine

import android.graphics.Bitmap
import com.imanmn.imscan.data.EnhancementParams
import com.imanmn.imscan.data.EnhancementPreset
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * High-speed on-device document scanner engine calibrated for crisp, pure-white
 * Notebloc / flatbed-scanner output.
 *
 * Pipeline for FLATBED_SCAN ("Mesin Scan"):
 * 1) Dual-scale per-channel RGB Morphological Closing (brightest-cell downsample ->
 *    separable max-dilation -> 2-pass smooth blur) to isolate exact paper lighting &
 *    color cast (yellow bulbs, hand shadows, folds) with ZERO text halos.
 * 2) Per-channel white-normalized division (255 * src / localPaperRGB) so paper
 *    becomes uniformly neutral white while colored ink/stamps retain true chroma.
 * 3) Clean paper-floor snap (eliminates gray paper grain & creases to pure #FFFFFF),
 *    steep anti-aliased midtone ramp, and deep ink anchoring for bold legible text.
 * 4) Vivid chroma preservation for blue/red pen ink, rubber stamps, and highlighters.
 * 5) Background-masked 3x3 Unsharp Mask: sharpens text edges without adding noise to
 *    pure-white paper areas.
 */
object DocumentEnhancer {

    private class PaperBackgroundMap(
        val bw: Int,
        val bh: Int,
        val bgR: FloatArray,
        val bgG: FloatArray,
        val bgB: FloatArray
    )

    fun enhance(source: Bitmap, params: EnhancementParams): Bitmap {
        val w = source.width
        val h = source.height
        val count = w * h
        val src = IntArray(count)
        source.getPixels(src, 0, w, 0, 0, w, h)

        val out = IntArray(count)

        val needsBgMap = params.preset != EnhancementPreset.ORIGINAL || params.shadowRemoval > 5f
        val bgMap = if (needsBgMap) estimatePaperBackground(src, w, h) else null

        val brightnessShift = params.brightness * 1.4f
        val contrastFactor = ((100f + params.contrast * 1.6f) / 100f).coerceIn(0.35f, 2.5f)
        val shadowStrength = (params.shadowRemoval / 100f).coerceIn(0f, 1f)

        val scaleX = if (bgMap != null) (bgMap.bw - 1).toFloat() / max(1, w - 1) else 0f
        val scaleY = if (bgMap != null) (bgMap.bh - 1).toFloat() / max(1, h - 1) else 0f

        when (params.preset) {
            EnhancementPreset.ORIGINAL -> {
                for (i in 0 until count) {
                    val c = src[i]
                    val r = ((((c shr 16) and 0xFF) - 128f) * contrastFactor + 128f + brightnessShift).coerceIn(0f, 255f)
                    val g = ((((c shr 8) and 0xFF) - 128f) * contrastFactor + 128f + brightnessShift).coerceIn(0f, 255f)
                    val b = (((c and 0xFF) - 128f) * contrastFactor + 128f + brightnessShift).coerceIn(0f, 255f)
                    out[i] = (0xFF shl 24) or (r.toInt() shl 16) or (g.toInt() shl 8) or b.toInt()
                }
            }

            EnhancementPreset.FLATBED_SCAN -> {
                // Notebloc-grade clean white-paper scanner transfer:
                // - Eliminates shadows, paper grain, and warm/cool lighting cast to pure #FFFFFF
                // - Bold, crisp dark text with smooth anti-aliased edges
                // - Preserves blue/red pen ink, rubber stamps, logos, and highlighters vividly
                val map = bgMap!!
                // Higher shadowRemoval lowers paperFloor so even shadowed/textured paper snaps cleanly to #FFFFFF
                val paperFloor = (232f - shadowStrength * 34f - params.brightness * 0.55f).coerceIn(172f, 238f)
                val inkAnchor = (52f + (contrastFactor - 1f) * 38f).coerceIn(18f, 110f)
                val dynamicSpan = (paperFloor - inkAnchor).coerceAtLeast(52f)

                for (y in 0 until h) {
                    val row = y * w
                    val byF = y * scaleY
                    for (x in 0 until w) {
                        val idx = row + x
                        val c = src[idx]
                        val r0 = ((c shr 16) and 0xFF).toFloat()
                        val g0 = ((c shr 8) and 0xFF).toFloat()
                        val b0 = (c and 0xFF).toFloat()

                        val bxF = x * scaleX
                        val br = sampleBilinear(map.bgR, map.bw, map.bh, bxF, byF).coerceAtLeast(28f)
                        val bg = sampleBilinear(map.bgG, map.bw, map.bh, bxF, byF).coerceAtLeast(28f)
                        val bb = sampleBilinear(map.bgB, map.bw, map.bh, bxF, byF).coerceAtLeast(28f)

                        // Full per-channel white-balance & shadow normalization
                        val normR = (r0 * (255f / br).coerceIn(0.85f, 4.5f)).coerceIn(0f, 255f)
                        val normG = (g0 * (255f / bg).coerceIn(0.85f, 4.5f)).coerceIn(0f, 255f)
                        val normB = (b0 * (255f / bb).coerceIn(0.85f, 4.5f)).coerceIn(0f, 255f)

                        val rN = r0 + (normR - r0) * shadowStrength
                        val gN = g0 + (normG - g0) * shadowStrength
                        val bN = b0 + (normB - b0) * shadowStrength

                        val maxC = max(rN, max(gN, bN))
                        val minC = min(rN, min(gN, bN))
                        val chroma = maxC - minC
                        val luma = 0.299f * rN + 0.587f * gN + 0.114f * bN

                        // 1) Pure Paper Gate: neutral bright pixels snap cleanly to snow-white #FFFFFF
                        if (luma >= paperFloor && chroma < 28f) {
                            out[idx] = 0xFFFFFFFF.toInt()
                            continue
                        }

                        // 2) Neutral ink / black text / pencil / gray lines: Notebloc crisp dark-ink S-curve
                        if (chroma < 26f) {
                            val t = ((luma - inkAnchor) / dynamicSpan).coerceIn(0f, 1f)
                            // Steep S-curve: deepens text strokes cleanly while whitening light paper grain
                            val shaped = if (t < 0.55f) {
                                (t / 0.55f).pow(1.55f) * 0.42f
                            } else {
                                val u = (t - 0.55f) / 0.45f
                                0.42f + (u * u * (3f - 2f * u)) * 0.58f
                            }
                            val v = (shaped * 255f).toInt().coerceIn(0, 255)
                            out[idx] = (0xFF shl 24) or (v shl 16) or (v shl 8) or v
                        } else {
                            // 3) Colored ink (blue/red pen, stamps, highlighters, logos):
                            // Stretch each channel cleanly against paperFloor & inkAnchor, then boost clarity/saturation
                            var r = (((rN - inkAnchor * 0.65f) / (paperFloor - inkAnchor * 0.65f).coerceAtLeast(60f)) * 255f).coerceIn(0f, 255f)
                            var g = (((gN - inkAnchor * 0.65f) / (paperFloor - inkAnchor * 0.65f).coerceAtLeast(60f)) * 255f).coerceIn(0f, 255f)
                            var b = (((bN - inkAnchor * 0.65f) / (paperFloor - inkAnchor * 0.65f).coerceAtLeast(60f)) * 255f).coerceIn(0f, 255f)

                            val cl = 0.299f * r + 0.587f * g + 0.114f * b
                            val satBoost = 1.32f
                            r = (cl + (r - cl) * satBoost).coerceIn(0f, 255f)
                            g = (cl + (g - cl) * satBoost).coerceIn(0f, 255f)
                            b = (cl + (b - cl) * satBoost).coerceIn(0f, 255f)

                            out[idx] = (0xFF shl 24) or (r.toInt() shl 16) or (g.toInt() shl 8) or b.toInt()
                        }
                    }
                }
            }

            EnhancementPreset.AUTO_CLEAR -> {
                val map = bgMap!!
                for (y in 0 until h) {
                    val row = y * w
                    val byF = y * scaleY
                    for (x in 0 until w) {
                        val idx = row + x
                        val c = src[idx]
                        val r0 = ((c shr 16) and 0xFF).toFloat()
                        val g0 = ((c shr 8) and 0xFF).toFloat()
                        val b0 = (c and 0xFF).toFloat()

                        val bxF = x * scaleX
                        val br = sampleBilinear(map.bgR, map.bw, map.bh, bxF, byF).coerceAtLeast(36f)
                        val bg = sampleBilinear(map.bgG, map.bw, map.bh, bxF, byF).coerceAtLeast(36f)
                        val bb = sampleBilinear(map.bgB, map.bw, map.bh, bxF, byF).coerceAtLeast(36f)

                        val gainR = 1f + ((252f / br).coerceIn(0.85f, 3.6f) - 1f) * shadowStrength
                        val gainG = 1f + ((252f / bg).coerceIn(0.85f, 3.6f) - 1f) * shadowStrength
                        val gainB = 1f + ((252f / bb).coerceIn(0.85f, 3.6f) - 1f) * shadowStrength

                        val r = stretchDocumentChannel(r0 * gainR, contrastFactor, brightnessShift)
                        val g = stretchDocumentChannel(g0 * gainG, contrastFactor, brightnessShift)
                        val b = stretchDocumentChannel(b0 * gainB, contrastFactor, brightnessShift)

                        out[idx] = (0xFF shl 24) or (r.toInt() shl 16) or (g.toInt() shl 8) or b.toInt()
                    }
                }
            }

            EnhancementPreset.CRISP_BW -> {
                val map = bgMap!!
                val thresholdBias = (212f - shadowStrength * 22f - params.brightness * 0.5f).coerceIn(155f, 232f)
                val slope = (7.8f * contrastFactor).coerceIn(3.5f, 16f)
                for (y in 0 until h) {
                    val row = y * w
                    val byF = y * scaleY
                    for (x in 0 until w) {
                        val idx = row + x
                        val c = src[idx]
                        val r0 = ((c shr 16) and 0xFF).toFloat()
                        val g0 = ((c shr 8) and 0xFF).toFloat()
                        val b0 = (c and 0xFF).toFloat()
                        val luma = 0.299f * r0 + 0.587f * g0 + 0.114f * b0

                        val bxF = x * scaleX
                        val br = sampleBilinear(map.bgR, map.bw, map.bh, bxF, byF)
                        val bg = sampleBilinear(map.bgG, map.bw, map.bh, bxF, byF)
                        val bb = sampleBilinear(map.bgB, map.bw, map.bh, bxF, byF)
                        val bgLuma = (0.299f * br + 0.587f * bg + 0.114f * bb).coerceAtLeast(32f)

                        val normLuma = (luma * (255f / bgLuma)).coerceIn(0f, 255f)
                        val v = (128f + (normLuma - thresholdBias) * slope).coerceIn(0f, 255f).toInt()
                        out[idx] = (0xFF shl 24) or (v shl 16) or (v shl 8) or v
                    }
                }
            }

            EnhancementPreset.GRAYSCALE_PRINT -> {
                val map = bgMap!!
                for (y in 0 until h) {
                    val row = y * w
                    val byF = y * scaleY
                    for (x in 0 until w) {
                        val idx = row + x
                        val c = src[idx]
                        val r0 = ((c shr 16) and 0xFF).toFloat()
                        val g0 = ((c shr 8) and 0xFF).toFloat()
                        val b0 = (c and 0xFF).toFloat()
                        val luma = 0.299f * r0 + 0.587f * g0 + 0.114f * b0

                        val bxF = x * scaleX
                        val br = sampleBilinear(map.bgR, map.bw, map.bh, bxF, byF)
                        val bg = sampleBilinear(map.bgG, map.bw, map.bh, bxF, byF)
                        val bb = sampleBilinear(map.bgB, map.bw, map.bh, bxF, byF)
                        val bgLuma = (0.299f * br + 0.587f * bg + 0.114f * bb).coerceAtLeast(36f)

                        val gain = 1f + ((250f / bgLuma).coerceIn(0.85f, 3.4f) - 1f) * shadowStrength
                        val v = stretchDocumentChannel(luma * gain, contrastFactor * 1.15f, brightnessShift).toInt()
                        out[idx] = (0xFF shl 24) or (v shl 16) or (v shl 8) or v
                    }
                }
            }

            EnhancementPreset.VIVID_COLOR -> {
                val map = bgMap!!
                val vividShadow = shadowStrength * 0.62f
                for (y in 0 until h) {
                    val row = y * w
                    val byF = y * scaleY
                    for (x in 0 until w) {
                        val idx = row + x
                        val c = src[idx]
                        val r0 = ((c shr 16) and 0xFF).toFloat()
                        val g0 = ((c shr 8) and 0xFF).toFloat()
                        val b0 = (c and 0xFF).toFloat()

                        val bxF = x * scaleX
                        val br = sampleBilinear(map.bgR, map.bw, map.bh, bxF, byF).coerceAtLeast(42f)
                        val bg = sampleBilinear(map.bgG, map.bw, map.bh, bxF, byF).coerceAtLeast(42f)
                        val bb = sampleBilinear(map.bgB, map.bw, map.bh, bxF, byF).coerceAtLeast(42f)

                        var r = r0 * (1f + ((248f / br).coerceIn(0.9f, 2.5f) - 1f) * vividShadow)
                        var g = g0 * (1f + ((248f / bg).coerceIn(0.9f, 2.5f) - 1f) * vividShadow)
                        var b = b0 * (1f + ((248f / bb).coerceIn(0.9f, 2.5f) - 1f) * vividShadow)

                        val luma = 0.299f * r + 0.587f * g + 0.114f * b
                        val satBoost = 1.26f
                        r = luma + (r - luma) * satBoost
                        g = luma + (g - luma) * satBoost
                        b = luma + (b - luma) * satBoost

                        r = ((r - 128f) * contrastFactor + 128f + brightnessShift).coerceIn(0f, 255f)
                        g = ((g - 128f) * contrastFactor + 128f + brightnessShift).coerceIn(0f, 255f)
                        b = ((b - 128f) * contrastFactor + 128f + brightnessShift).coerceIn(0f, 255f)

                        out[idx] = (0xFF shl 24) or (r.toInt() shl 16) or (g.toInt() shl 8) or b.toInt()
                    }
                }
            }
        }

        // Background-masked Unsharp Mask: sharpens lettering & lines while keeping pure white paper spotless
        val sharpAmount = (params.sharpness / 100f).coerceIn(0f, 1f)
        val finalPixels = if (sharpAmount > 0.04f && params.preset != EnhancementPreset.CRISP_BW) {
            applyEdgeAwareUnsharpMask(out, w, h, sharpAmount * 1.25f)
        } else {
            out
        }

        return Bitmap.createBitmap(finalPixels, w, h, Bitmap.Config.ARGB_8888)
    }

    /**
     * Estimates the per-channel RGB paper illumination field via brightest-cell downsampling,
     * separable morphological dilation (removes bold text & stamps), and 2-pass smooth blur.
     */
    private fun estimatePaperBackground(src: IntArray, w: Int, h: Int): PaperBackgroundMap {
        val targetMax = 160
        val scale = targetMax.toFloat() / max(w, h).coerceAtLeast(1)
        val bw = max(18, (w * scale).toInt())
        val bh = max(18, (h * scale).toInt())

        val rArr = FloatArray(bw * bh)
        val gArr = FloatArray(bw * bh)
        val bArr = FloatArray(bw * bh)

        for (by in 0 until bh) {
            val sy0 = (by * h) / bh
            val sy1 = max(sy0 + 1, ((by + 1) * h) / bh)
            for (bx in 0 until bw) {
                val sx0 = (bx * w) / bw
                val sx1 = max(sx0 + 1, ((bx + 1) * w) / bw)

                var bestLuma = -1
                var bestC = src[sy0 * w + sx0]
                val stepY = max(1, (sy1 - sy0) / 3)
                val stepX = max(1, (sx1 - sx0) / 3)
                var sy = sy0
                while (sy < sy1) {
                    val row = sy * w
                    var sx = sx0
                    while (sx < sx1) {
                        val c = src[row + sx]
                        val l = (((c shr 16) and 0xFF) * 77 + ((c shr 8) and 0xFF) * 150 + (c and 0xFF) * 29) shr 8
                        if (l > bestLuma) {
                            bestLuma = l
                            bestC = c
                        }
                        sx += stepX
                    }
                    sy += stepY
                }
                val idx = by * bw + bx
                rArr[idx] = ((bestC shr 16) and 0xFF).toFloat()
                gArr[idx] = ((bestC shr 8) and 0xFF).toFloat()
                bArr[idx] = (bestC and 0xFF).toFloat()
            }
        }

        val dilateR = (min(bw, bh) / 16).coerceIn(3, 10)
        val dr = dilateSeparable(rArr, bw, bh, dilateR)
        val dg = dilateSeparable(gArr, bw, bh, dilateR)
        val db = dilateSeparable(bArr, bw, bh, dilateR)

        val blurR = (min(bw, bh) / 14).coerceIn(4, 11)
        val sr = boxBlurSeparable(boxBlurSeparable(dr, bw, bh, blurR), bw, bh, blurR)
        val sg = boxBlurSeparable(boxBlurSeparable(dg, bw, bh, blurR), bw, bh, blurR)
        val sb = boxBlurSeparable(boxBlurSeparable(db, bw, bh, blurR), bw, bh, blurR)

        return PaperBackgroundMap(bw, bh, sr, sg, sb)
    }

    private fun dilateSeparable(input: FloatArray, w: Int, h: Int, radius: Int): FloatArray {
        val tmp = FloatArray(w * h)
        for (y in 0 until h) {
            val row = y * w
            for (x in 0 until w) {
                var m = 0f
                val x0 = max(0, x - radius)
                val x1 = min(w - 1, x + radius)
                for (k in x0..x1) {
                    val v = input[row + k]
                    if (v > m) m = v
                }
                tmp[row + x] = m
            }
        }
        val out = FloatArray(w * h)
        for (y in 0 until h) {
            val y0 = max(0, y - radius)
            val y1 = min(h - 1, y + radius)
            for (x in 0 until w) {
                var m = 0f
                for (k in y0..y1) {
                    val v = tmp[k * w + x]
                    if (v > m) m = v
                }
                out[y * w + x] = m
            }
        }
        return out
    }

    private fun boxBlurSeparable(input: FloatArray, w: Int, h: Int, radius: Int): FloatArray {
        val tmp = FloatArray(w * h)
        for (y in 0 until h) {
            val row = y * w
            for (x in 0 until w) {
                val x0 = max(0, x - radius)
                val x1 = min(w - 1, x + radius)
                var sum = 0f
                for (k in x0..x1) sum += input[row + k]
                tmp[row + x] = sum / (x1 - x0 + 1)
            }
        }
        val out = FloatArray(w * h)
        for (y in 0 until h) {
            val y0 = max(0, y - radius)
            val y1 = min(h - 1, y + radius)
            val denom = (y1 - y0 + 1).toFloat()
            for (x in 0 until w) {
                var sum = 0f
                for (k in y0..y1) sum += tmp[k * w + x]
                out[y * w + x] = sum / denom
            }
        }
        return out
    }

    private fun sampleBilinear(arr: FloatArray, w: Int, h: Int, fx: Float, fy: Float): Float {
        val x0 = fx.toInt().coerceIn(0, w - 1)
        val y0 = fy.toInt().coerceIn(0, h - 1)
        val x1 = min(w - 1, x0 + 1)
        val y1 = min(h - 1, y0 + 1)
        val dx = (fx - x0).coerceIn(0f, 1f)
        val dy = (fy - y0).coerceIn(0f, 1f)

        val v00 = arr[y0 * w + x0]
        val v10 = arr[y0 * w + x1]
        val v01 = arr[y1 * w + x0]
        val v11 = arr[y1 * w + x1]

        val top = v00 + (v10 - v00) * dx
        val bot = v01 + (v11 - v01) * dx
        return top + (bot - top) * dy
    }

    private fun stretchDocumentChannel(value: Float, contrast: Float, brightness: Float): Float {
        val normalized = (value / 255f).coerceIn(0f, 1f)
        val gamma = if (normalized < 0.85f) normalized.pow(1.08f) else normalized
        var v = gamma * 255f
        v = (v - 132f) * (contrast * 1.18f) + 138f + brightness
        if (v > 234f) v = 255f
        return v.coerceIn(0f, 255f)
    }

    /**
     * Unsharp mask that skips spotless pure-white background pixels so paper stays 100% clean #FFFFFF.
     */
    private fun applyEdgeAwareUnsharpMask(pixels: IntArray, w: Int, h: Int, amount: Float): IntArray {
        val result = pixels.copyOf()
        for (y in 1 until h - 1) {
            val row = y * w
            val rowUp = (y - 1) * w
            val rowDn = (y + 1) * w
            for (x in 1 until w - 1) {
                val c = pixels[row + x]
                // Skip pure-white paper background
                if (c == 0xFFFFFFFF.toInt()) continue

                val up = pixels[rowUp + x]
                val dn = pixels[rowDn + x]
                val lf = pixels[row + x - 1]
                val rt = pixels[row + x + 1]

                val r = ((c shr 16) and 0xFF)
                val g = ((c shr 8) and 0xFF)
                val b = (c and 0xFF)

                val blurR = (((up shr 16) and 0xFF) + ((dn shr 16) and 0xFF) + ((lf shr 16) and 0xFF) + ((rt shr 16) and 0xFF)) shr 2
                val blurG = (((up shr 8) and 0xFF) + ((dn shr 8) and 0xFF) + ((lf shr 8) and 0xFF) + ((rt shr 8) and 0xFF)) shr 2
                val blurB = ((up and 0xFF) + (dn and 0xFF) + (lf and 0xFF) + (rt and 0xFF)) shr 2

                val nr = (r + ((r - blurR) * amount).toInt()).coerceIn(0, 255)
                val ng = (g + ((g - blurG) * amount).toInt()).coerceIn(0, 255)
                val nb = (b + ((b - blurB) * amount).toInt()).coerceIn(0, 255)

                result[row + x] = (0xFF shl 24) or (nr shl 16) or (ng shl 8) or nb
            }
        }
        return result
    }
}
