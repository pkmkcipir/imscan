package com.imanmn.imscan.engine

import android.graphics.Bitmap
import com.imanmn.imscan.data.EnhancementParams
import com.imanmn.imscan.data.EnhancementPreset
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * High-speed on-device document clarity & flatbed-scanner engine.
 *
 * Uses downscaled per-channel RGB Morphological Closing (dilation -> smoothing)
 * to estimate pure paper illumination & color cast with ZERO text halos.
 * Dividing each pixel by its local RGB paper illumination turns shadowed,
 * warm-lit camera photos into crisp flatbed-scanner-grade white sheets while
 * preserving colored stamps, signatures, logos, and razor-sharp black text.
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
                // True Flatbed Scanner emulation:
                // 1) Per-channel RGB paper white-balance & shadow elimination (zero halos)
                // 2) Clean white-floor snap for paper grain (#FFFFFF)
                // 3) Deep ink anchoring for crisp dark text while preserving colored stamps & logos
                val map = bgMap!!
                val whiteClip = (224f - shadowStrength * 26f - params.brightness * 0.45f).coerceIn(175f, 240f)
                val blackFloor = (34f + (contrastFactor - 1f) * 28f).coerceIn(10f, 88f)
                val span = (whiteClip - blackFloor).coerceAtLeast(50f)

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
                        val br = sampleBilinear(map.bgR, map.bw, map.bh, bxF, byF).coerceAtLeast(32f)
                        val bg = sampleBilinear(map.bgG, map.bw, map.bh, bxF, byF).coerceAtLeast(32f)
                        val bb = sampleBilinear(map.bgB, map.bw, map.bh, bxF, byF).coerceAtLeast(32f)

                        // Per-channel illumination & color-cast removal
                        val gainR = 1f + ((255f / br).coerceIn(0.85f, 4.0f) - 1f) * shadowStrength
                        val gainG = 1f + ((255f / bg).coerceIn(0.85f, 4.0f) - 1f) * shadowStrength
                        val gainB = 1f + ((255f / bb).coerceIn(0.85f, 4.0f) - 1f) * shadowStrength

                        var r = (r0 * gainR).coerceIn(0f, 255f)
                        var g = (g0 * gainG).coerceIn(0f, 255f)
                        var b = (b0 * gainB).coerceIn(0f, 255f)

                        val maxC = max(r, max(g, b))
                        val minC = min(r, min(g, b))
                        val chroma = maxC - minC

                        // Remap dynamic range to flatbed white paper & crisp dark ink
                        r = (((r - blackFloor) / span) * 255f + brightnessShift * 0.4f).coerceIn(0f, 255f)
                        g = (((g - blackFloor) / span) * 255f + brightnessShift * 0.4f).coerceIn(0f, 255f)
                        b = (((b - blackFloor) / span) * 255f + brightnessShift * 0.4f).coerceIn(0f, 255f)

                        // Deepen neutral ink text strokes while keeping colored stamps/signatures vivid
                        val luma = 0.299f * r + 0.587f * g + 0.114f * b
                        if (chroma < 26f) {
                            // Neutral paper or black/gray ink: apply crisp S-curve
                            val norm = luma / 255f
                            val shaped = when {
                                norm >= 0.90f -> 1f // Pure flatbed snow-white paper
                                norm <= 0.42f -> (norm * 0.72f).coerceIn(0f, 1f) // Jet-black crisp text
                                else -> {
                                    // Smooth steep ramp in midtones for anti-aliased letter edges
                                    val t = (norm - 0.42f) / 0.48f
                                    0.302f + (t * t * (3f - 2f * t)) * 0.698f
                                }
                            }
                            val v = (shaped * 255f).toInt().coerceIn(0, 255)
                            out[idx] = (0xFF shl 24) or (v shl 16) or (v shl 8) or v
                        } else {
                            // Colored stamp, signature, logo, or photo: clean white highlights + subtle saturation lift
                            val satBoost = 1.15f
                            r = (luma + (r - luma) * satBoost).coerceIn(0f, 255f)
                            g = (luma + (g - luma) * satBoost).coerceIn(0f, 255f)
                            b = (luma + (b - luma) * satBoost).coerceIn(0f, 255f)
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

                        val gainR = 1f + ((250f / br).coerceIn(0.85f, 3.4f) - 1f) * shadowStrength
                        val gainG = 1f + ((250f / bg).coerceIn(0.85f, 3.4f) - 1f) * shadowStrength
                        val gainB = 1f + ((250f / bb).coerceIn(0.85f, 3.4f) - 1f) * shadowStrength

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
                val slope = (7.2f * contrastFactor).coerceIn(3.5f, 15f)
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

                        val gain = 1f + ((248f / bgLuma).coerceIn(0.85f, 3.2f) - 1f) * shadowStrength
                        val v = stretchDocumentChannel(luma * gain, contrastFactor * 1.12f, brightnessShift).toInt()
                        out[idx] = (0xFF shl 24) or (v shl 16) or (v shl 8) or v
                    }
                }
            }

            EnhancementPreset.VIVID_COLOR -> {
                val map = bgMap!!
                val vividShadow = shadowStrength * 0.6f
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

                        var r = r0 * (1f + ((246f / br).coerceIn(0.9f, 2.4f) - 1f) * vividShadow)
                        var g = g0 * (1f + ((246f / bg).coerceIn(0.9f, 2.4f) - 1f) * vividShadow)
                        var b = b0 * (1f + ((246f / bb).coerceIn(0.9f, 2.4f) - 1f) * vividShadow)

                        val luma = 0.299f * r + 0.587f * g + 0.114f * b
                        val satBoost = 1.24f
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

        // Apply crisp 3x3 Unsharp Mask for razor-sharp scanned lettering
        val sharpAmount = (params.sharpness / 100f).coerceIn(0f, 1f)
        val finalPixels = if (sharpAmount > 0.04f && params.preset != EnhancementPreset.CRISP_BW) {
            applyUnsharpMask(out, w, h, sharpAmount * 1.15f)
        } else {
            out
        }

        return Bitmap.createBitmap(finalPixels, w, h, Bitmap.Config.ARGB_8888)
    }

    /**
     * Estimates the smooth per-channel RGB paper background map via:
     * 1) Downsampling to ~160px max side using local-brightest sampling (suppresses dark ink immediately)
     * 2) Separable morphological max-dilation (eliminates text, headers, and stamps from background)
     * 3) Two-pass separable box blur (produces a silky-smooth illumination field)
     */
    private fun estimatePaperBackground(src: IntArray, w: Int, h: Int): PaperBackgroundMap {
        val targetMax = 140
        val scale = targetMax.toFloat() / max(w, h).coerceAtLeast(1)
        val bw = max(16, (w * scale).toInt())
        val bh = max(16, (h * scale).toInt())

        val rArr = FloatArray(bw * bh)
        val gArr = FloatArray(bw * bh)
        val bArr = FloatArray(bw * bh)

        // Step 1: Downsample by taking the brightest pixel in each cell (instant ink rejection)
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

        // Step 2: Separable morphological dilation (radius ~5% of width) to erase large bold headers/stamps
        val dilateR = (min(bw, bh) / 18).coerceIn(3, 9)
        val dr = dilateSeparable(rArr, bw, bh, dilateR)
        val dg = dilateSeparable(gArr, bw, bh, dilateR)
        val db = dilateSeparable(bArr, bw, bh, dilateR)

        // Step 3: Two-pass separable box blur for smooth lighting surface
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
        if (v > 236f) v = 255f
        return v.coerceIn(0f, 255f)
    }

    private fun applyUnsharpMask(pixels: IntArray, w: Int, h: Int, amount: Float): IntArray {
        val result = pixels.copyOf()
        for (y in 1 until h - 1) {
            val row = y * w
            val rowUp = (y - 1) * w
            val rowDn = (y + 1) * w
            for (x in 1 until w - 1) {
                val c = pixels[row + x]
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
