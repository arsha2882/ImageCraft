package com.example.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.res.ResourcesCompat
import com.example.model.DocumentState
import com.example.model.EditorFont
import com.example.model.LayerBlendMode
import com.example.model.LayerItem
import com.example.model.LayerType
import com.example.model.SelectionRegion
import com.example.model.SelectionShape
import com.example.model.ShapeType
import com.example.model.TextAlignMode
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

object CanvasCompositor {

    private val typefaceCache = ConcurrentHashMap<EditorFont, Typeface>()

    fun initFonts(context: Context) {
        val appCtx = context.applicationContext
        EditorFont.entries.forEach { font ->
            if (!typefaceCache.containsKey(font)) {
                runCatching { ResourcesCompat.getFont(appCtx, font.fontRes) }
                    .getOrNull()
                    ?.let { typefaceCache[font] = it }
            }
        }
    }

    private fun resolveTypeface(font: EditorFont, customFontPath: String?, style: Int): Typeface {
        val base = DeviceFontManager.loadTypeface(customFontPath)
            ?: typefaceCache[font]
            ?: Typeface.SANS_SERIF
        return Typeface.create(base, style)
    }

    fun getPreviewTypeface(font: EditorFont, customFontPath: String?): Typeface {
        return DeviceFontManager.loadTypeface(customFontPath)
            ?: typefaceCache[font]
            ?: Typeface.SANS_SERIF
    }

    /**
     * Renders the full document layer stack onto the target canvas in document coordinates.
     * Note: layers[0] is drawn at the bottom, layers.last() on top.
     */
    fun renderDocument(
        canvas: Canvas,
        document: DocumentState,
        backgroundColor: Int? = null,
        extraOverlayLayerId: String? = null,
        extraStrokeDraw: ((Canvas) -> Unit)? = null
    ) {
        val docW = document.width.toFloat()
        val docH = document.height.toFloat()

        val saveRoot = canvas.saveLayer(0f, 0f, docW, docH, null)
        canvas.clipRect(0f, 0f, docW, docH)

        if (backgroundColor != null) {
            canvas.drawColor(backgroundColor)
        }

        for (layer in document.layers) {
            if (!layer.visible || layer.opacity <= 0f) continue
            renderLayer(
                canvas = canvas,
                layer = layer,
                docWidth = document.width,
                docHeight = document.height,
                liveOverlay = if (layer.id == extraOverlayLayerId) extraStrokeDraw else null
            )
        }

        canvas.restoreToCount(saveRoot)
    }

    fun renderLayer(
        canvas: Canvas,
        layer: LayerItem,
        docWidth: Int,
        docHeight: Int,
        liveOverlay: ((Canvas) -> Unit)? = null
    ) {
        val docW = docWidth.toFloat()
        val docH = docHeight.toFloat()
        val compositePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            alpha = (layer.opacity.coerceIn(0f, 1f) * 255f).toInt()
            colorFilter = ColorMatrixEngine.buildColorFilter(layer.adjustments)
            if (layer.blendMode != LayerBlendMode.NORMAL) {
                ColorMatrixEngine.applyBlendMode(this, layer.blendMode)
            }
        }

        val needsOffscreen =
            layer.opacity < 1f ||
                layer.blendMode != LayerBlendMode.NORMAL ||
                !layer.adjustments.isDefault ||
                liveOverlay != null

        val layerSave = if (needsOffscreen) {
            canvas.saveLayer(0f, 0f, docW, docH, compositePaint)
        } else {
            canvas.save()
        }

        val cx = docW / 2f + layer.offsetX
        val cy = docH / 2f + layer.offsetY

        canvas.translate(cx, cy)
        canvas.rotate(layer.rotationDeg)
        canvas.scale(
            if (layer.flipX) -layer.scale else layer.scale,
            if (layer.flipY) -layer.scale else layer.scale
        )

        when (layer.type) {
            LayerType.RASTER -> {
                val bmp = layer.bitmap
                if (bmp != null && !bmp.isRecycled) {
                    val left = -bmp.width / 2f
                    val top = -bmp.height / 2f
                    drawRasterWithEffects(canvas, bmp, left, top, layer)
                    if (liveOverlay != null) {
                        canvas.save()
                        canvas.translate(left, top)
                        liveOverlay(canvas)
                        canvas.restore()
                    }
                }
            }

            LayerType.TEXT -> {
                drawTextLayer(canvas, layer, docW)
            }

            LayerType.SHAPE -> {
                drawShapeLayer(canvas, layer)
            }
        }

        canvas.restoreToCount(layerSave)
    }

    private fun colorWithAlpha(color: Int, opacity: Float): Int {
        val a = (opacity.coerceIn(0f, 1f) * 255f).toInt().coerceIn(0, 255)
        return Color.argb(a, Color.red(color), Color.green(color), Color.blue(color))
    }

    private fun drawRasterWithEffects(
        canvas: Canvas,
        bmp: Bitmap,
        left: Float,
        top: Float,
        layer: LayerItem
    ) {
        val fx = layer.effects
        val drawPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        if (!fx.hasAnyEffect) {
            canvas.drawBitmap(bmp, left, top, drawPaint)
            return
        }

        val alphaBmp = runCatching { bmp.extractAlpha() }.getOrNull()

        // 1. Drop Shadow
        if (fx.shadowEnabled && alphaBmp != null) {
            val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                colorFilter = PorterDuffColorFilter(colorWithAlpha(fx.shadowColor, fx.shadowOpacity), PorterDuff.Mode.SRC_IN)
                if (fx.shadowBlur > 0.5f) {
                    maskFilter = BlurMaskFilter(fx.shadowBlur.coerceAtLeast(0.5f), BlurMaskFilter.Blur.NORMAL)
                }
            }
            canvas.drawBitmap(alphaBmp, left + fx.shadowOffsetX, top + fx.shadowOffsetY, shadowPaint)
        }

        // 2. Outer Border / Sticker Outline
        if (fx.borderEnabled && alphaBmp != null && fx.borderWidth > 0.2f) {
            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                colorFilter = PorterDuffColorFilter(colorWithAlpha(fx.borderColor, fx.borderOpacity), PorterDuff.Mode.SRC_IN)
            }
            val r = fx.borderWidth.coerceIn(1f, 40f)
            val steps = 12
            for (i in 0 until steps) {
                val angle = (2.0 * PI * i) / steps
                val ox = (cos(angle) * r).toFloat()
                val oy = (sin(angle) * r).toFloat()
                canvas.drawBitmap(alphaBmp, left + ox, top + oy, borderPaint)
            }
        }

        // 3. Main Bitmap (+ optional Inner Bevel)
        if (fx.bevelEnabled && alphaBmp != null) {
            val save = canvas.saveLayer(left, top, left + bmp.width, top + bmp.height, null)
            canvas.drawBitmap(bmp, left, top, drawPaint)
            val depth = fx.bevelDepth.coerceIn(1f, 28f)
            val hiAlpha = (fx.bevelStrength * 0.65f).coerceIn(0.05f, 0.9f)
            val shAlpha = (fx.bevelStrength * 0.58f).coerceIn(0.05f, 0.9f)
            val hiPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                colorFilter = PorterDuffColorFilter(colorWithAlpha(Color.WHITE, hiAlpha), PorterDuff.Mode.SRC_IN)
                xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP)
            }
            val shPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                colorFilter = PorterDuffColorFilter(colorWithAlpha(Color.BLACK, shAlpha), PorterDuff.Mode.SRC_IN)
                xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP)
            }
            // Subtle inner highlight/shade edge using shifted silhouette
            canvas.drawBitmap(alphaBmp, left - depth * 0.35f, top - depth * 0.35f, hiPaint)
            canvas.drawBitmap(alphaBmp, left + depth * 0.35f, top + depth * 0.35f, shPaint)
            canvas.restoreToCount(save)
        } else {
            canvas.drawBitmap(bmp, left, top, drawPaint)
        }

        if (alphaBmp != null && !alphaBmp.isRecycled) {
            alphaBmp.recycle()
        }
    }

    fun getLayerUnscaledHalfSize(layer: LayerItem, docWidth: Int, docHeight: Int): Pair<Float, Float> {
        return when (layer.type) {
            LayerType.RASTER -> {
                (layer.bitmap?.width ?: docWidth) / 2f to (layer.bitmap?.height ?: docHeight) / 2f
            }
            LayerType.SHAPE -> {
                layer.shapeWidth / 2f to layer.shapeHeight / 2f
            }
            LayerType.TEXT -> {
                val layout = buildTextLayout(layer, docWidth.toFloat())
                (layout.width / 2f + 16f) to (layout.height / 2f + 16f)
            }
        }
    }

    fun getLayerBoundsInDoc(layer: LayerItem, docWidth: Int, docHeight: Int): RectF {
        val cx = docWidth / 2f + layer.offsetX
        val cy = docHeight / 2f + layer.offsetY
        val (unscaledHalfW, unscaledHalfH) = getLayerUnscaledHalfSize(layer, docWidth, docHeight)
        val halfW = unscaledHalfW * layer.scale
        val halfH = unscaledHalfH * layer.scale
        return RectF(cx - halfW, cy - halfH, cx + halfW, cy + halfH)
    }

    private fun buildTextLayout(layer: LayerItem, maxWidthDoc: Float, overridePaint: TextPaint? = null): StaticLayout {
        val style = when {
            layer.textBold && layer.textItalic -> Typeface.BOLD_ITALIC
            layer.textBold -> Typeface.BOLD
            layer.textItalic -> Typeface.ITALIC
            else -> Typeface.NORMAL
        }
        val paint = overridePaint ?: TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
            color = layer.textColor
            textSize = layer.textSize.coerceIn(12f, 420f)
            typeface = resolveTypeface(layer.textFont, layer.customFontPath, style)
            if (layer.textShadow && !layer.effects.shadowEnabled) {
                setShadowLayer(
                    (layer.textSize * 0.14f).coerceIn(4f, 24f),
                    0f,
                    (layer.textSize * 0.06f).coerceIn(2f, 12f),
                    0x99000000.toInt()
                )
            }
        }
        val text = layer.text.ifBlank { "Text" }
        val lines = text.split("\n")
        val maxLineW = lines.maxOfOrNull { paint.measureText(it) } ?: 100f
        val extraPad = if (layer.effects.borderEnabled) (layer.effects.borderWidth * 2f).toInt() else 0
        val layoutWidth = (maxLineW.coerceIn(80f, maxWidthDoc * 0.94f).toInt() + 28 + extraPad)
        val align = when (layer.textAlign) {
            TextAlignMode.LEFT -> Layout.Alignment.ALIGN_NORMAL
            TextAlignMode.CENTER -> Layout.Alignment.ALIGN_CENTER
            TextAlignMode.RIGHT -> Layout.Alignment.ALIGN_OPPOSITE
        }
        return StaticLayout.Builder.obtain(text, 0, text.length, paint, layoutWidth)
            .setAlignment(align)
            .setLineSpacing(4f, 1.08f)
            .setIncludePad(true)
            .build()
    }

    private fun makeTextPaint(layer: LayerItem): TextPaint {
        val style = when {
            layer.textBold && layer.textItalic -> Typeface.BOLD_ITALIC
            layer.textBold -> Typeface.BOLD
            layer.textItalic -> Typeface.ITALIC
            else -> Typeface.NORMAL
        }
        return TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
            textSize = layer.textSize.coerceIn(12f, 420f)
            typeface = resolveTypeface(layer.textFont, layer.customFontPath, style)
            color = layer.textColor
        }
    }

    private fun drawTextLayer(canvas: Canvas, layer: LayerItem, docWidth: Float) {
        val fx = layer.effects
        val fillPaint = makeTextPaint(layer)
        if (layer.textShadow && !fx.shadowEnabled) {
            fillPaint.setShadowLayer(
                (layer.textSize * 0.14f).coerceIn(4f, 24f),
                0f,
                (layer.textSize * 0.06f).coerceIn(2f, 12f),
                0x99000000.toInt()
            )
        }
        val mainLayout = buildTextLayout(layer, docWidth, fillPaint)
        val originX = -mainLayout.width / 2f
        val originY = -mainLayout.height / 2f

        // 1. Adjustable Drop Shadow pass (behind border & fill)
        if (fx.shadowEnabled) {
            val shadowPaint = makeTextPaint(layer).apply {
                color = colorWithAlpha(fx.shadowColor, fx.shadowOpacity)
                if (fx.shadowBlur > 0.5f) {
                    maskFilter = BlurMaskFilter(fx.shadowBlur.coerceAtLeast(0.5f), BlurMaskFilter.Blur.NORMAL)
                }
                if (fx.borderEnabled) {
                    style = Paint.Style.FILL_AND_STROKE
                    strokeWidth = fx.borderWidth.coerceIn(1f, 40f) * 2f
                    strokeJoin = Paint.Join.ROUND
                    strokeCap = Paint.Cap.ROUND
                }
            }
            val shadowLayout = buildTextLayout(layer, docWidth, shadowPaint)
            canvas.save()
            canvas.translate(originX + fx.shadowOffsetX, originY + fx.shadowOffsetY)
            shadowLayout.draw(canvas)
            canvas.restore()
        }

        // 2. Adjustable Border / Outline pass (outer stroke so glyphs stay sharp)
        if (fx.borderEnabled && fx.borderWidth > 0.2f) {
            val borderPaint = makeTextPaint(layer).apply {
                style = Paint.Style.STROKE
                strokeWidth = fx.borderWidth.coerceIn(1f, 40f) * 2f
                strokeJoin = Paint.Join.ROUND
                strokeCap = Paint.Cap.ROUND
                color = colorWithAlpha(fx.borderColor, fx.borderOpacity)
            }
            val borderLayout = buildTextLayout(layer, docWidth, borderPaint)
            canvas.save()
            canvas.translate(originX, originY)
            borderLayout.draw(canvas)
            canvas.restore()
        }

        // 3. Bevel / Emboss pass (raised 3D highlight & dark bottom-right edge)
        if (fx.bevelEnabled) {
            val depth = fx.bevelDepth.coerceIn(1f, 28f) * 0.42f
            val blur = (fx.bevelDepth * 0.35f).coerceAtLeast(0.8f)

            val hiPaint = makeTextPaint(layer).apply {
                color = colorWithAlpha(Color.WHITE, (fx.bevelStrength * 0.85f).coerceIn(0.1f, 1f))
                maskFilter = BlurMaskFilter(blur, BlurMaskFilter.Blur.NORMAL)
            }
            val shPaint = makeTextPaint(layer).apply {
                color = colorWithAlpha(Color.BLACK, (fx.bevelStrength * 0.78f).coerceIn(0.1f, 1f))
                maskFilter = BlurMaskFilter(blur, BlurMaskFilter.Blur.NORMAL)
            }
            val hiLayout = buildTextLayout(layer, docWidth, hiPaint)
            val shLayout = buildTextLayout(layer, docWidth, shPaint)

            canvas.save()
            canvas.translate(originX - depth, originY - depth)
            hiLayout.draw(canvas)
            canvas.restore()

            canvas.save()
            canvas.translate(originX + depth, originY + depth)
            shLayout.draw(canvas)
            canvas.restore()
        }

        // 4. Main Crisp Text Fill
        canvas.save()
        canvas.translate(originX, originY)
        mainLayout.draw(canvas)
        canvas.restore()
    }

    private fun drawShapeLayer(canvas: Canvas, layer: LayerItem) {
        val hw = layer.shapeWidth / 2f
        val hh = layer.shapeHeight / 2f
        val rect = RectF(-hw, -hh, hw, hh)
        val fx = layer.effects

        fun drawCurrentShape(paint: Paint, offsetX: Float = 0f, offsetY: Float = 0f) {
            canvas.save()
            if (offsetX != 0f || offsetY != 0f) canvas.translate(offsetX, offsetY)
            when (layer.shapeType) {
                ShapeType.RECT -> canvas.drawRect(rect, paint)
                ShapeType.ROUNDED_RECT -> {
                    val radius = min(layer.shapeWidth, layer.shapeHeight) * 0.16f
                    canvas.drawRoundRect(rect, radius, radius, paint)
                }
                ShapeType.CIRCLE -> canvas.drawOval(rect, paint)
                ShapeType.STAR -> {
                    val path = buildStarPath(0f, 0f, min(hw, hh), min(hw, hh) * 0.45f, 5)
                    canvas.drawPath(path, paint)
                }
                ShapeType.LINE -> {
                    val p = Paint(paint).apply {
                        style = Paint.Style.STROKE
                        strokeWidth = max(paint.strokeWidth, layer.shapeStrokeWidth.coerceAtLeast(4f))
                    }
                    canvas.drawLine(-hw, 0f, hw, 0f, p)
                }
                ShapeType.ARROW -> {
                    val p = Paint(paint).apply {
                        style = Paint.Style.STROKE
                        strokeWidth = max(paint.strokeWidth, layer.shapeStrokeWidth.coerceAtLeast(6f))
                    }
                    canvas.drawLine(-hw, 0f, hw - 18f, 0f, p)
                    val head = Path().apply {
                        val headSize = min(hw * 0.45f, hh * 0.7f).coerceAtLeast(24f)
                        moveTo(hw, 0f)
                        lineTo(hw - headSize, -headSize * 0.65f)
                        moveTo(hw, 0f)
                        lineTo(hw - headSize, headSize * 0.65f)
                    }
                    canvas.drawPath(head, p)
                }
            }
            canvas.restore()
        }

        // 1. Drop Shadow
        if (fx.shadowEnabled) {
            val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = colorWithAlpha(fx.shadowColor, fx.shadowOpacity)
                if (fx.shadowBlur > 0.5f) {
                    maskFilter = BlurMaskFilter(fx.shadowBlur.coerceAtLeast(0.5f), BlurMaskFilter.Blur.NORMAL)
                }
            }
            drawCurrentShape(shadowPaint, fx.shadowOffsetX, fx.shadowOffsetY)
        }

        // 2. FX Outer Border
        if (fx.borderEnabled && fx.borderWidth > 0.2f) {
            val fxBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                color = colorWithAlpha(fx.borderColor, fx.borderOpacity)
                strokeWidth = fx.borderWidth.coerceIn(1f, 40f) * 2f
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
            }
            drawCurrentShape(fxBorderPaint)
        }

        // 3. Base Fill & Stroke
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = layer.shapeFillColor
        }
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = layer.shapeStrokeColor
            strokeWidth = layer.shapeStrokeWidth.coerceAtLeast(1f)
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }

        if (layer.shapeType == ShapeType.LINE || layer.shapeType == ShapeType.ARROW) {
            strokePaint.color = if (layer.shapeStroked) layer.shapeStrokeColor else layer.shapeFillColor
            drawCurrentShape(strokePaint)
        } else {
            if (layer.shapeFilled) drawCurrentShape(fillPaint)
            if (layer.shapeStroked) drawCurrentShape(strokePaint)
        }

        // 4. Bevel Highlight & Shade
        if (fx.bevelEnabled) {
            val depth = fx.bevelDepth.coerceIn(1f, 28f)
            val hiPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = depth
                color = colorWithAlpha(Color.WHITE, (fx.bevelStrength * 0.65f).coerceIn(0.08f, 0.95f))
                maskFilter = BlurMaskFilter((depth * 0.45f).coerceAtLeast(0.8f), BlurMaskFilter.Blur.NORMAL)
            }
            val shPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = depth
                color = colorWithAlpha(Color.BLACK, (fx.bevelStrength * 0.58f).coerceIn(0.08f, 0.95f))
                maskFilter = BlurMaskFilter((depth * 0.45f).coerceAtLeast(0.8f), BlurMaskFilter.Blur.NORMAL)
            }
            drawCurrentShape(hiPaint, -depth * 0.25f, -depth * 0.25f)
            drawCurrentShape(shPaint, depth * 0.25f, depth * 0.25f)
        }
    }

    private fun buildStarPath(cx: Float, cy: Float, outerR: Float, innerR: Float, points: Int): Path {
        val path = Path()
        val angleStep = PI / points
        val startAngle = -PI / 2.0
        for (i in 0 until points * 2) {
            val r = if (i % 2 == 0) outerR else innerR
            val angle = startAngle + i * angleStep
            val x = cx + (cos(angle) * r).toFloat()
            val y = cy + (sin(angle) * r).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        return path
    }

    fun flattenDocument(
        document: DocumentState,
        scale: Float = 1f,
        backgroundColor: Int? = null
    ): Bitmap {
        val outW = (document.width * scale).toInt().coerceIn(16, 4096)
        val outH = (document.height * scale).toInt().coerceIn(16, 4096)
        val out = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        if (scale != 1f) {
            canvas.scale(scale, scale)
        }
        renderDocument(canvas, document, backgroundColor = backgroundColor)
        return out
    }

    fun rasterizeLayer(layer: LayerItem, docWidth: Int, docHeight: Int): LayerItem {
        val bmp = Bitmap.createBitmap(docWidth, docHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        renderLayer(canvas, layer, docWidth, docHeight)
        return layer.copy(
            type = LayerType.RASTER,
            bitmap = bmp,
            offsetX = 0f,
            offsetY = 0f,
            scale = 1f,
            rotationDeg = 0f,
            flipX = false,
            flipY = false,
            opacity = 1f,
            blendMode = LayerBlendMode.NORMAL,
            adjustments = com.example.model.LayerAdjustments()
        )
    }

    fun renderLayerThumbnail(layer: LayerItem, docWidth: Int, docHeight: Int, maxDim: Int = 96): Bitmap {
        val ratio = docWidth.toFloat() / max(1, docHeight).toFloat()
        val thumbW = if (ratio >= 1f) maxDim else (maxDim * ratio).toInt().coerceAtLeast(24)
        val thumbH = if (ratio >= 1f) (maxDim / ratio).toInt().coerceAtLeast(24) else maxDim
        val bmp = Bitmap.createBitmap(thumbW, thumbH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val sx = thumbW.toFloat() / docWidth.toFloat()
        val sy = thumbH.toFloat() / docHeight.toFloat()
        canvas.scale(sx, sy)
        renderLayer(canvas, layer.copy(visible = true, opacity = 1f, blendMode = LayerBlendMode.NORMAL), docWidth, docHeight)
        return bmp
    }

    fun buildStrokePaint(
        color: Int,
        size: Float,
        hardness: Float,
        opacity: Float,
        isEraser: Boolean
    ): Paint {
        return Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG).apply {
            style = Paint.Style.STROKE
            strokeJoin = Paint.Join.ROUND
            strokeCap = Paint.Cap.ROUND
            strokeWidth = size.coerceAtLeast(1f)
            if (isEraser) {
                xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
                this.color = Color.BLACK
                alpha = (opacity.coerceIn(0.05f, 1f) * 255f).toInt()
            } else {
                this.color = color
                alpha = (opacity.coerceIn(0.05f, 1f) * 255f).toInt()
            }
            if (hardness < 0.95f && size > 2f) {
                val blurRadius = ((1f - hardness.coerceIn(0.05f, 0.95f)) * size * 0.45f).coerceAtLeast(0.5f)
                maskFilter = BlurMaskFilter(blurRadius, BlurMaskFilter.Blur.NORMAL)
            }
        }
    }

    fun clipCanvasToSelection(canvas: Canvas, selection: SelectionRegion?) {
        if (selection == null || !selection.isValid) return
        val path = Path()
        val rect = RectF(selection.left, selection.top, selection.right, selection.bottom)
        if (selection.shape == SelectionShape.ELLIPSE) {
            path.addOval(rect, Path.Direction.CW)
        } else {
            path.addRect(rect, Path.Direction.CW)
        }
        if (selection.inverted) {
            val full = Path().apply {
                addRect(0f, 0f, canvas.width.toFloat(), canvas.height.toFloat(), Path.Direction.CW)
                op(path, Path.Op.DIFFERENCE)
            }
            canvas.clipPath(full)
        } else {
            canvas.clipPath(path)
        }
    }

    /**
     * Memory-safe mutable bitmap flood fill using a BFS queue with tolerance.
     */
    fun floodFillBitmap(
        source: Bitmap,
        startX: Int,
        startY: Int,
        fillColor: Int,
        tolerance: Int
    ): Bitmap {
        val w = source.width
        val h = source.height
        val result = source.copy(Bitmap.Config.ARGB_8888, true)
        if (startX !in 0 until w || startY !in 0 until h) return result

        val pixels = IntArray(w * h)
        result.getPixels(pixels, 0, w, 0, 0, w, h)

        val targetColor = pixels[startY * w + startX]
        if (targetColor == fillColor) return result

        val tA = Color.alpha(targetColor)
        val tR = Color.red(targetColor)
        val tG = Color.green(targetColor)
        val tB = Color.blue(targetColor)
        val tolSq = tolerance.coerceIn(0, 180) * tolerance.coerceIn(0, 180) * 3

        val visited = BooleanArray(w * h)
        val queue = IntArray(w * h)
        var head = 0
        var tail = 0

        val startIdx = startY * w + startX
        queue[tail++] = startIdx
        visited[startIdx] = true

        while (head < tail) {
            val idx = queue[head++]
            pixels[idx] = fillColor
            val x = idx % w
            val y = idx / w

            // 4-neighbor expansion
            if (x > 0) {
                val n = idx - 1
                if (!visited[n] && colorsMatch(pixels[n], tA, tR, tG, tB, tolSq)) {
                    visited[n] = true
                    queue[tail++] = n
                }
            }
            if (x < w - 1) {
                val n = idx + 1
                if (!visited[n] && colorsMatch(pixels[n], tA, tR, tG, tB, tolSq)) {
                    visited[n] = true
                    queue[tail++] = n
                }
            }
            if (y > 0) {
                val n = idx - w
                if (!visited[n] && colorsMatch(pixels[n], tA, tR, tG, tB, tolSq)) {
                    visited[n] = true
                    queue[tail++] = n
                }
            }
            if (y < h - 1) {
                val n = idx + w
                if (!visited[n] && colorsMatch(pixels[n], tA, tR, tG, tB, tolSq)) {
                    visited[n] = true
                    queue[tail++] = n
                }
            }
        }

        result.setPixels(pixels, 0, w, 0, 0, w, h)
        return result
    }

    private fun colorsMatch(c: Int, tA: Int, tR: Int, tG: Int, tB: Int, tolSq: Int): Boolean {
        val cA = Color.alpha(c)
        if (tA == 0 && cA <= 12) return true
        if (abs(cA - tA) > max(40, sqrt(tolSq.toDouble()).toInt())) return false
        val dR = Color.red(c) - tR
        val dG = Color.green(c) - tG
        val dB = Color.blue(c) - tB
        return (dR * dR + dG * dG + dB * dB) <= tolSq
    }

    fun decodeScaledBitmapFromUri(context: Context, uri: Uri, maxDimension: Int = 1600): Bitmap? {
        return try {
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, boundsOpts)
            }
            val srcW = boundsOpts.outWidth
            val srcH = boundsOpts.outHeight
            if (srcW <= 0 || srcH <= 0) return null

            var sampleSize = 1
            while (max(srcW, srcH) / sampleSize > maxDimension) {
                sampleSize *= 2
            }

            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: return null

            val maxSide = max(decoded.width, decoded.height)
            if (maxSide > maxDimension) {
                val factor = maxDimension.toFloat() / maxSide.toFloat()
                val nw = (decoded.width * factor).toInt().coerceAtLeast(1)
                val nh = (decoded.height * factor).toInt().coerceAtLeast(1)
                Bitmap.createScaledBitmap(decoded, nw, nh, true).copy(Bitmap.Config.ARGB_8888, true)
            } else {
                decoded.copy(Bitmap.Config.ARGB_8888, true)
            }
        } catch (_: Exception) {
            null
        }
    }

    fun decodeDrawableFitted(
        context: Context,
        resId: Int,
        targetW: Int,
        targetH: Int
    ): Bitmap {
        val raw = BitmapFactory.decodeResource(context.resources, resId)
        val out = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val srcRatio = raw.width.toFloat() / raw.height.toFloat()
        val dstRatio = targetW.toFloat() / targetH.toFloat()
        val drawRect = if (srcRatio > dstRatio) {
            val scaledW = targetH * srcRatio
            val dx = (targetW - scaledW) / 2f
            RectF(dx, 0f, dx + scaledW, targetH.toFloat())
        } else {
            val scaledH = targetW / srcRatio
            val dy = (targetH - scaledH) / 2f
            RectF(0f, dy, targetW.toFloat(), dy + scaledH)
        }
        canvas.drawBitmap(raw, null, drawRect, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        if (!raw.isRecycled) raw.recycle()
        return out
    }

    fun solidBitmap(width: Int, height: Int, color: Int): Bitmap {
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        if (Color.alpha(color) > 0) {
            Canvas(bmp).drawColor(color)
        }
        return bmp
    }

    fun pickColorFromDocument(document: DocumentState, docX: Float, docY: Float): Int {
        val flattened = flattenDocument(document, scale = 0.5f, backgroundColor = Color.TRANSPARENT)
        val px = (docX * 0.5f).toInt().coerceIn(0, flattened.width - 1)
        val py = (docY * 0.5f).toInt().coerceIn(0, flattened.height - 1)
        val color = flattened.getPixel(px, py)
        flattened.recycle()
        return if (Color.alpha(color) == 0) Color.WHITE else (color or 0xFF000000.toInt())
    }
}
