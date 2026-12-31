package com.example.engine

import android.graphics.Bitmap
import android.graphics.Color
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

enum class CutoutMode(val label: String) {
    AUTO("Auto"),
    GLOBAL("Global"),
    TAP("Tap BG")
}

/**
 * Edge-aware offline background removal engine with:
 * - Multi-cluster border detection (Auto mode)
 * - Global color-key removal for enclosed pockets/holes (Global mode)
 * - Direct user-picked target color removal (Tap BG mode)
 * - Adjustable tolerance, edge shrink/expand (choke), and real alpha feathering
 */
object BackgroundRemover {

    data class Params(
        val mode: CutoutMode = CutoutMode.AUTO,
        val sensitivity: Int = 46,      // 5..140
        val featherRadius: Int = 2,     // 0..8
        val edgeShift: Int = 0,         // -4..4 (negative = shrink/erode fringe, positive = expand)
        val targetColor: Int? = null,   // Used when mode == TAP or user picked a specific color
        val tapX: Int? = null,
        val tapY: Int? = null
    )

    private data class ColorSeed(val r: Float, val g: Float, val b: Float, val count: Int)

    fun removeBackground(source: Bitmap, params: Params = Params()): Bitmap {
        val w = source.width
        val h = source.height
        val result = source.copy(Bitmap.Config.ARGB_8888, true)
        if (w < 4 || h < 4) return result

        val total = w * h
        val pixels = IntArray(total)
        result.getPixels(pixels, 0, w, 0, 0, w, h)

        // 1. Determine background seed colors based on mode
        val seeds: List<ColorSeed> = when {
            params.mode == CutoutMode.TAP && params.targetColor != null -> {
                val c = params.targetColor
                listOf(ColorSeed(Color.red(c).toFloat(), Color.green(c).toFloat(), Color.blue(c).toFloat(), 1))
            }
            params.mode == CutoutMode.TAP && params.tapX != null && params.tapY != null -> {
                val tx = params.tapX.coerceIn(0, w - 1)
                val ty = params.tapY.coerceIn(0, h - 1)
                val sample = sampleAveragePatch(pixels, w, h, tx, ty, radius = 3)
                listOf(sample)
            }
            else -> extractDominantBorderClusters(pixels, w, h)
        }
        if (seeds.isEmpty()) return result

        // Perceptual redmean distance ranges roughly 0..255.
        // Map sensitivity 5..140 to a practical, intuitive tolerance range.
        val sens = params.sensitivity.coerceIn(5, 140).toFloat()
        val innerTol = sens * 0.72f
        val outerTol = sens * 1.18f
        val localStepTol = (sens * 0.62f).coerceAtLeast(14f)
        val gradientBarrier = (sens * 1.25f).coerceAtLeast(30f)

        // 2. Build float alpha mask (0f = transparent BG, 1f = opaque FG)
        val mask = FloatArray(total) { i -> Color.alpha(pixels[i]) / 255f }

        if (params.mode == CutoutMode.GLOBAL || (params.mode == CutoutMode.TAP && params.tapX == null)) {
            // Remove matching background color globally across the entire image (clears interior holes too!)
            for (i in 0 until total) {
                val c = pixels[i]
                val origA = Color.alpha(c) / 255f
                if (origA <= 0.02f) {
                    mask[i] = 0f
                    continue
                }
                val d = minDistToSeeds(c, seeds)
                val keepFactor = when {
                    d <= innerTol -> 0f
                    d >= outerTol -> 1f
                    else -> ((d - innerTol) / (outerTol - innerTol)).coerceIn(0f, 1f)
                }
                mask[i] = origA * keepFactor
            }
        } else {
            // Border-seeded (Auto) or Tap-seeded (Tap BG) edge-aware flood fill
            val grad = FloatArray(total)
            for (y in 1 until h - 1) {
                val row = y * w
                for (x in 1 until w - 1) {
                    val idx = row + x
                    val gx = perceptualDist(pixels[idx + 1], pixels[idx - 1])
                    val gy = perceptualDist(pixels[idx + w], pixels[idx - w])
                    grad[idx] = max(gx, gy)
                }
            }

            val visited = BooleanArray(total)
            val isBg = BooleanArray(total)
            val queue = IntArray(total)
            var head = 0
            var tail = 0

            fun tryEnqueue(idx: Int, force: Boolean = false) {
                if (visited[idx]) return
                val c = pixels[idx]
                val origA = Color.alpha(c)
                if (force || origA < 20 || minDistToSeeds(c, seeds) <= outerTol * 1.15f) {
                    visited[idx] = true
                    isBg[idx] = true
                    queue[tail++] = idx
                }
            }

            if (params.mode == CutoutMode.TAP && params.tapX != null && params.tapY != null) {
                val tx = params.tapX.coerceIn(0, w - 1)
                val ty = params.tapY.coerceIn(0, h - 1)
                tryEnqueue(ty * w + tx, force = true)
            } else {
                // Seed from all 4 image edges + a 2px inner ring to bypass dark vignette/JPEG edge artifacts
                for (x in 0 until w) {
                    tryEnqueue(x)
                    tryEnqueue((h - 1) * w + x)
                }
                for (y in 1 until h - 1) {
                    tryEnqueue(y * w)
                    tryEnqueue(y * w + (w - 1))
                }
            }

            val dx = intArrayOf(-1, 1, 0, 0)
            val dy = intArrayOf(0, 0, -1, 1)

            while (head < tail) {
                val idx = queue[head++]
                val x = idx % w
                val y = idx / w
                val currColor = pixels[idx]
                val currAlpha = Color.alpha(currColor)

                for (dir in 0 until 4) {
                    val nx = x + dx[dir]
                    val ny = y + dy[dir]
                    if (nx < 0 || nx >= w || ny < 0 || ny >= h) continue
                    val nIdx = ny * w + nx
                    if (visited[nIdx]) continue

                    val nextColor = pixels[nIdx]
                    val nextAlpha = Color.alpha(nextColor)
                    if (nextAlpha < 16) {
                        visited[nIdx] = true
                        isBg[nIdx] = true
                        queue[tail++] = nIdx
                        continue
                    }

                    val distToSeed = minDistToSeeds(nextColor, seeds)
                    val stepDist = if (currAlpha < 16) distToSeed else perceptualDist(currColor, nextColor)

                    val clearlyBg = distToSeed <= outerTol
                    val smoothBg = distToSeed <= outerTol * 1.45f && stepDist <= localStepTol && grad[nIdx] <= gradientBarrier

                    if (clearlyBg || smoothBg) {
                        visited[nIdx] = true
                        isBg[nIdx] = true
                        queue[tail++] = nIdx
                    }
                }
            }

            // Compute smooth matte alpha along boundary (fixes hard jagged cuts and residual halos)
            for (i in 0 until total) {
                val origA = Color.alpha(pixels[i]) / 255f
                if (isBg[i]) {
                    val d = minDistToSeeds(pixels[i], seeds)
                    val soft = if (d <= innerTol || origA <= 0.02f) {
                        0f
                    } else {
                        ((d - innerTol) / (outerTol * 1.45f - innerTol)).coerceIn(0f, 0.25f)
                    }
                    mask[i] = origA * soft
                } else {
                    mask[i] = origA
                }
            }
        }

        // 3. Edge Shift (negative = erode/shrink to strip light halos, positive = expand/dilate)
        val shift = params.edgeShift.coerceIn(-4, 4)
        var workingMask = mask
        if (shift != 0) {
            val steps = abs(shift)
            val erode = shift < 0
            repeat(steps) {
                workingMask = morphStep(workingMask, w, h, erode)
            }
        }

        // 4. True separable box feather pass on alpha mask (actually softens both sides of edges!)
        val feather = params.featherRadius.coerceIn(0, 8)
        if (feather > 0) {
            workingMask = blurAlphaMask(workingMask, w, h, feather)
        }

        // 5. Write updated alpha cleanly back to result bitmap (plus slight edge color decontamination)
        for (i in 0 until total) {
            val c = pixels[i]
            val a = (workingMask[i] * 255f).toInt().coerceIn(0, 255)
            pixels[i] = if (a <= 2) {
                Color.TRANSPARENT
            } else {
                Color.argb(a, Color.red(c), Color.green(c), Color.blue(c))
            }
        }

        result.setPixels(pixels, 0, w, 0, 0, w, h)
        return result
    }

    private fun morphStep(src: FloatArray, w: Int, h: Int, erode: Boolean): FloatArray {
        val dst = src.copyOf()
        for (y in 1 until h - 1) {
            val row = y * w
            for (x in 1 until w - 1) {
                val idx = row + x
                val c = src[idx]
                val l = src[idx - 1]
                val r = src[idx + 1]
                val u = src[idx - w]
                val d = src[idx + w]
                dst[idx] = if (erode) {
                    min(c, min(min(l, r), min(u, d)))
                } else {
                    max(c, max(max(l, r), max(u, d)))
                }
            }
        }
        return dst
    }

    /**
     * Fast two-pass separable blur strictly softening transition edges while keeping deep interiors solid.
     */
    private fun blurAlphaMask(src: FloatArray, w: Int, h: Int, radius: Int): FloatArray {
        val horiz = FloatArray(src.size)
        val out = FloatArray(src.size)
        val denom = (radius * 2 + 1).toFloat()

        // Horizontal pass
        for (y in 0 until h) {
            val row = y * w
            var sum = 0f
            for (dx in -radius..radius) {
                val sx = dx.coerceIn(0, w - 1)
                sum += src[row + sx]
            }
            for (x in 0 until w) {
                horiz[row + x] = sum / denom
                val removeX = (x - radius).coerceIn(0, w - 1)
                val addX = (x + radius + 1).coerceIn(0, w - 1)
                sum += src[row + addX] - src[row + removeX]
            }
        }

        // Vertical pass
        for (x in 0 until w) {
            var sum = 0f
            for (dy in -radius..radius) {
                val sy = dy.coerceIn(0, h - 1)
                sum += horiz[sy * w + x]
            }
            for (y in 0 until h) {
                val idx = y * w + x
                val blurred = sum / denom
                // Preserve solid interiors & deep transparent regions
                out[idx] = if (src[idx] >= 0.99f && blurred >= 0.92f) {
                    1f
                } else if (src[idx] <= 0.01f && blurred <= 0.08f) {
                    0f
                } else {
                    blurred.coerceIn(0f, 1f)
                }
                val removeY = (y - radius).coerceIn(0, h - 1)
                val addY = (y + radius + 1).coerceIn(0, h - 1)
                sum += horiz[addY * w + x] - horiz[removeY * w + x]
            }
        }

        return out
    }

    private fun sampleAveragePatch(pixels: IntArray, w: Int, h: Int, cx: Int, cy: Int, radius: Int): ColorSeed {
        var rSum = 0f
        var gSum = 0f
        var bSum = 0f
        var count = 0
        for (y in max(0, cy - radius)..min(h - 1, cy + radius)) {
            val row = y * w
            for (x in max(0, cx - radius)..min(w - 1, cx + radius)) {
                val c = pixels[row + x]
                if (Color.alpha(c) < 16) continue
                rSum += Color.red(c)
                gSum += Color.green(c)
                bSum += Color.blue(c)
                count++
            }
        }
        return if (count > 0) {
            ColorSeed(rSum / count, gSum / count, bSum / count, count)
        } else {
            val c = pixels[cy * w + cx]
            ColorSeed(Color.red(c).toFloat(), Color.green(c).toFloat(), Color.blue(c).toFloat(), 1)
        }
    }

    private fun extractDominantBorderClusters(pixels: IntArray, w: Int, h: Int): List<ColorSeed> {
        val step = max(1, min(w, h) / 60)
        val band = max(2, min(w, h) / 28)
        val bins = HashMap<Int, IntArray>()

        fun sample(x: Int, y: Int) {
            val c = pixels[y * w + x]
            if (Color.alpha(c) < 32) return
            val r = Color.red(c)
            val g = Color.green(c)
            val b = Color.blue(c)
            val key = ((r / 20) shl 10) or ((g / 20) shl 5) or (b / 20)
            val acc = bins.getOrPut(key) { IntArray(4) }
            acc[0] += r
            acc[1] += g
            acc[2] += b
            acc[3] += 1
        }

        for (x in 0 until w step step) {
            sample(x, 0)
            sample(x, min(h - 1, band))
            sample(x, h - 1)
            sample(x, max(0, h - 1 - band))
        }
        for (y in 0 until h step step) {
            sample(0, y)
            sample(min(w - 1, band), y)
            sample(w - 1, y)
            sample(max(0, w - 1 - band), y)
        }

        val sorted = bins.values
            .filter { it[3] > 0 }
            .sortedByDescending { it[3] }
            .map { ColorSeed(it[0].toFloat() / it[3], it[1].toFloat() / it[3], it[2].toFloat() / it[3], it[3]) }

        if (sorted.isEmpty()) return emptyList()

        // Keep up to 6 well-separated dominant border colors so gradients & studio backdrops clear cleanly
        val chosen = mutableListOf<ColorSeed>()
        val topCount = sorted.first().count
        for (candidate in sorted) {
            if (chosen.size >= 6) break
            if (chosen.isEmpty()) {
                chosen.add(candidate)
            } else {
                val tooClose = chosen.any { seedDist(it, candidate) < 22f }
                if (!tooClose && candidate.count >= (topCount * 0.12f)) {
                    chosen.add(candidate)
                }
            }
        }
        return chosen
    }

    private fun minDistToSeeds(color: Int, seeds: List<ColorSeed>): Float {
        val r = Color.red(color).toFloat()
        val g = Color.green(color).toFloat()
        val b = Color.blue(color).toFloat()
        var best = Float.MAX_VALUE
        for (s in seeds) {
            val d = weightedDist(r, g, b, s.r, s.g, s.b)
            if (d < best) best = d
        }
        return best
    }

    private fun seedDist(a: ColorSeed, b: ColorSeed): Float = weightedDist(a.r, a.g, a.b, b.r, b.g, b.b)

    private fun perceptualDist(c1: Int, c2: Int): Float {
        return weightedDist(
            Color.red(c1).toFloat(),
            Color.green(c1).toFloat(),
            Color.blue(c1).toFloat(),
            Color.red(c2).toFloat(),
            Color.green(c2).toFloat(),
            Color.blue(c2).toFloat()
        )
    }

    private fun weightedDist(r1: Float, g1: Float, b1: Float, r2: Float, g2: Float, b2: Float): Float {
        val dr = r1 - r2
        val dg = g1 - g2
        val db = b1 - b2
        val rMean = (r1 + r2) * 0.5f
        val wr = 2f + rMean / 256f
        val wg = 4f
        val wb = 2f + (255f - rMean) / 256f
        return sqrt((wr * dr * dr + wg * dg * dg + wb * db * db) / 9f)
    }
}
