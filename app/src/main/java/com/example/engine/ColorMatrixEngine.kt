package com.example.engine

import android.graphics.BlendMode
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.os.Build
import com.example.model.LayerAdjustments
import com.example.model.LayerBlendMode
import kotlin.math.cos
import kotlin.math.sin

object ColorMatrixEngine {

    fun buildColorFilter(adjustments: LayerAdjustments): ColorMatrixColorFilter? {
        if (adjustments.isDefault) return null
        val matrix = buildColorMatrix(adjustments)
        return ColorMatrixColorFilter(matrix)
    }

    fun buildColorMatrix(adj: LayerAdjustments): ColorMatrix {
        val result = ColorMatrix()

        // 1. Exposure (multiplicative gain)
        if (adj.exposure != 0f) {
            val gain = Math.pow(2.0, adj.exposure.toDouble()).toFloat()
            val expMat = ColorMatrix(
                floatArrayOf(
                    gain, 0f, 0f, 0f, 0f,
                    0f, gain, 0f, 0f, 0f,
                    0f, 0f, gain, 0f, 0f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            result.postConcat(expMat)
        }

        // 2. Contrast & Brightness
        if (adj.contrast != 1f || adj.brightness != 0f) {
            val c = adj.contrast
            val t = (1f - c) * 128f + adj.brightness * 1.4f
            val cbMat = ColorMatrix(
                floatArrayOf(
                    c, 0f, 0f, 0f, t,
                    0f, c, 0f, 0f, t,
                    0f, 0f, c, 0f, t,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            result.postConcat(cbMat)
        }

        // 3. Saturation / Grayscale
        if (adj.grayscale) {
            val satMat = ColorMatrix()
            satMat.setSaturation(0f)
            result.postConcat(satMat)
        } else if (adj.saturation != 1f) {
            val satMat = ColorMatrix()
            satMat.setSaturation(adj.saturation)
            result.postConcat(satMat)
        }

        // 4. Warmth / Temperature
        if (adj.warmth != 0f) {
            val w = adj.warmth / 100f
            val rScale = (1f + w * 0.45f).coerceIn(0.4f, 1.6f)
            val gScale = (1f + w * 0.08f).coerceIn(0.6f, 1.4f)
            val bScale = (1f - w * 0.45f).coerceIn(0.4f, 1.6f)
            val warmMat = ColorMatrix(
                floatArrayOf(
                    rScale, 0f, 0f, 0f, w * 18f,
                    0f, gScale, 0f, 0f, w * 4f,
                    0f, 0f, bScale, 0f, -w * 16f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            result.postConcat(warmMat)
        }

        // 5. Hue rotation
        if (adj.hue != 0f) {
            val radians = Math.toRadians(adj.hue.toDouble())
            val cosVal = cos(radians).toFloat()
            val sinVal = sin(radians).toFloat()
            val lumR = 0.213f
            val lumG = 0.715f
            val lumB = 0.072f
            val hueMat = ColorMatrix(
                floatArrayOf(
                    lumR + cosVal * (1 - lumR) + sinVal * (-lumR),
                    lumG + cosVal * (-lumG) + sinVal * (-lumG),
                    lumB + cosVal * (-lumB) + sinVal * (1 - lumB), 0f, 0f,

                    lumR + cosVal * (-lumR) + sinVal * 0.143f,
                    lumG + cosVal * (1 - lumG) + sinVal * 0.140f,
                    lumB + cosVal * (-lumB) + sinVal * (-0.283f), 0f, 0f,

                    lumR + cosVal * (-lumR) + sinVal * (-(1 - lumR)),
                    lumG + cosVal * (-lumG) + sinVal * lumG,
                    lumB + cosVal * (1 - lumB) + sinVal * lumB, 0f, 0f,

                    0f, 0f, 0f, 1f, 0f
                )
            )
            result.postConcat(hueMat)
        }

        // 6. Sepia
        if (adj.sepia) {
            val sepiaMat = ColorMatrix(
                floatArrayOf(
                    0.393f, 0.769f, 0.189f, 0f, 0f,
                    0.349f, 0.686f, 0.168f, 0f, 0f,
                    0.272f, 0.534f, 0.131f, 0f, 0f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            result.postConcat(sepiaMat)
        }

        // 7. Invert
        if (adj.invert) {
            val invMat = ColorMatrix(
                floatArrayOf(
                    -1f, 0f, 0f, 0f, 255f,
                    0f, -1f, 0f, 0f, 255f,
                    0f, 0f, -1f, 0f, 255f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            result.postConcat(invMat)
        }

        return result
    }

    fun applyBlendMode(paint: Paint, mode: LayerBlendMode) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            paint.xfermode = null
            paint.blendMode = when (mode) {
                LayerBlendMode.NORMAL -> BlendMode.SRC_OVER
                LayerBlendMode.MULTIPLY -> BlendMode.MULTIPLY
                LayerBlendMode.SCREEN -> BlendMode.SCREEN
                LayerBlendMode.OVERLAY -> BlendMode.OVERLAY
                LayerBlendMode.DARKEN -> BlendMode.DARKEN
                LayerBlendMode.LIGHTEN -> BlendMode.LIGHTEN
                LayerBlendMode.COLOR_DODGE -> BlendMode.COLOR_DODGE
                LayerBlendMode.COLOR_BURN -> BlendMode.COLOR_BURN
                LayerBlendMode.SOFT_LIGHT -> BlendMode.SOFT_LIGHT
                LayerBlendMode.DIFFERENCE -> BlendMode.DIFFERENCE
                LayerBlendMode.EXCLUSION -> BlendMode.EXCLUSION
            }
        } else {
            val pdMode = when (mode) {
                LayerBlendMode.NORMAL -> null
                LayerBlendMode.MULTIPLY -> PorterDuff.Mode.MULTIPLY
                LayerBlendMode.SCREEN -> PorterDuff.Mode.SCREEN
                LayerBlendMode.OVERLAY -> PorterDuff.Mode.OVERLAY
                LayerBlendMode.DARKEN -> PorterDuff.Mode.DARKEN
                LayerBlendMode.LIGHTEN -> PorterDuff.Mode.LIGHTEN
                LayerBlendMode.COLOR_DODGE -> PorterDuff.Mode.ADD
                LayerBlendMode.COLOR_BURN -> PorterDuff.Mode.MULTIPLY
                LayerBlendMode.SOFT_LIGHT -> PorterDuff.Mode.OVERLAY
                LayerBlendMode.DIFFERENCE -> PorterDuff.Mode.XOR
                LayerBlendMode.EXCLUSION -> PorterDuff.Mode.XOR
            }
            paint.xfermode = pdMode?.let { PorterDuffXfermode(it) }
        }
    }
}
