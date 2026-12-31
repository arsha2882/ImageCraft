package com.example.engine

import android.content.Context
import android.graphics.Color
import com.example.R
import com.example.model.DocumentState
import com.example.model.EditorFont
import com.example.model.LayerAdjustments
import com.example.model.LayerBlendMode
import com.example.model.LayerItem
import com.example.model.LayerType
import com.example.model.ShapeType
import com.example.model.TemplateItem
import com.example.model.TextAlignMode

object TemplateFactory {

    val templates: List<TemplateItem> = listOf(
        TemplateItem(
            id = "alpine_poster",
            title = "Alpine Escape",
            subtitle = "Photo + Title + Accent",
            dimensionsLabel = "1280 × 960",
            layerCountLabel = "4 layers",
            previewRes = R.drawable.img_template_sunset_1798635467062
        ),
        TemplateItem(
            id = "editorial_cover",
            title = "Studio Cover",
            subtitle = "Portrait + Masthead",
            dimensionsLabel = "960 × 1280",
            layerCountLabel = "4 layers",
            previewRes = R.drawable.img_template_portrait_1798635468647
        ),
        TemplateItem(
            id = "bauhaus_square",
            title = "Bauhaus Print",
            subtitle = "Poster + Shapes + Type",
            dimensionsLabel = "1080 × 1080",
            layerCountLabel = "3 layers",
            previewRes = R.drawable.img_template_abstract_1798635468187
        )
    )

    fun createFromTemplate(context: Context, templateId: String): DocumentState {
        return when (templateId) {
            "alpine_poster" -> createAlpinePoster(context)
            "editorial_cover" -> createEditorialCover(context)
            "bauhaus_square" -> createBauhausSquare(context)
            else -> createAlpinePoster(context)
        }
    }

    private fun createAlpinePoster(context: Context): DocumentState {
        val w = 1280
        val h = 960
        val photo = CanvasCompositor.decodeDrawableFitted(
            context,
            R.drawable.img_template_sunset_1798635467062,
            w,
            h
        )
        val bgLayer = LayerItem(
            name = "Alpine Lake",
            type = LayerType.RASTER,
            bitmap = photo,
            adjustments = LayerAdjustments(contrast = 1.12f, saturation = 1.15f)
        )
        val badgeShape = LayerItem(
            name = "Frame Accent",
            type = LayerType.SHAPE,
            shapeType = ShapeType.ROUNDED_RECT,
            shapeWidth = 960f,
            shapeHeight = 320f,
            shapeFilled = false,
            shapeStroked = true,
            shapeStrokeColor = 0xAAFFFFFF.toInt(),
            shapeStrokeWidth = 6f,
            offsetY = -20f,
            opacity = 0.85f
        )
        val headline = LayerItem(
            name = "Headline",
            type = LayerType.TEXT,
            text = "GOLDEN HOUR",
            textSize = 148f,
            textColor = Color.WHITE,
            textBold = false,
            textAlign = TextAlignMode.CENTER,
            textFont = EditorFont.BEBAS_NEUE,
            offsetY = -44f
        )
        val subtitle = LayerItem(
            name = "Subtitle",
            type = LayerType.TEXT,
            text = "SWISS ALPS • 2026",
            textSize = 36f,
            textColor = 0xFF5EEAD4.toInt(),
            textBold = true,
            textAlign = TextAlignMode.CENTER,
            textFont = EditorFont.JETBRAINS_MONO,
            offsetY = 58f
        )
        val layers = listOf(bgLayer, badgeShape, headline, subtitle)
        return DocumentState(
            title = "Alpine Escape",
            width = w,
            height = h,
            layers = layers,
            activeLayerId = headline.id
        )
    }

    private fun createEditorialCover(context: Context): DocumentState {
        val w = 960
        val h = 1280
        val photo = CanvasCompositor.decodeDrawableFitted(
            context,
            R.drawable.img_template_portrait_1798635468647,
            w,
            h
        )
        val bgLayer = LayerItem(
            name = "Portrait Photo",
            type = LayerType.RASTER,
            bitmap = photo,
            adjustments = LayerAdjustments(contrast = 1.1f, saturation = 1.05f)
        )
        val accentBar = LayerItem(
            name = "Color Pill",
            type = LayerType.SHAPE,
            shapeType = ShapeType.ROUNDED_RECT,
            shapeWidth = 420f,
            shapeHeight = 76f,
            shapeFillColor = 0xFF14B88A.toInt(),
            shapeFilled = true,
            shapeStroked = false,
            blendMode = LayerBlendMode.OVERLAY,
            offsetY = 425f
        )
        val masthead = LayerItem(
            name = "Masthead",
            type = LayerType.TEXT,
            text = "ATELIER",
            textSize = 148f,
            textColor = 0xFFF2F4F8.toInt(),
            textBold = true,
            textFont = EditorFont.PLAYFAIR_DISPLAY,
            offsetY = -460f,
            opacity = 0.94f
        )
        val issueText = LayerItem(
            name = "Issue Label",
            type = LayerType.TEXT,
            text = "ISSUE 09 • LIGHT & FORM",
            textSize = 36f,
            textColor = 0xFFF5A623.toInt(),
            textBold = true,
            textFont = EditorFont.OSWALD,
            offsetY = 510f
        )
        val layers = listOf(bgLayer, accentBar, masthead, issueText)
        return DocumentState(
            title = "Studio Cover",
            width = w,
            height = h,
            layers = layers,
            activeLayerId = masthead.id
        )
    }

    private fun createBauhausSquare(context: Context): DocumentState {
        val w = 1080
        val h = 1080
        val art = CanvasCompositor.decodeDrawableFitted(
            context,
            R.drawable.img_template_abstract_1798635468187,
            w,
            h
        )
        val bgLayer = LayerItem(
            name = "Bauhaus Artwork",
            type = LayerType.RASTER,
            bitmap = art
        )
        val ringShape = LayerItem(
            name = "Accent Ring",
            type = LayerType.SHAPE,
            shapeType = ShapeType.CIRCLE,
            shapeWidth = 220f,
            shapeHeight = 220f,
            shapeFilled = false,
            shapeStroked = true,
            shapeStrokeColor = 0xFF14B88A.toInt(),
            shapeStrokeWidth = 14f,
            offsetX = 330f,
            offsetY = -330f,
            opacity = 0.9f
        )
        val title = LayerItem(
            name = "Exhibition Title",
            type = LayerType.TEXT,
            text = "FORM\n& COLOR",
            textSize = 96f,
            textColor = 0xFF121316.toInt(),
            textBold = true,
            textShadow = false,
            textAlign = TextAlignMode.LEFT,
            textFont = EditorFont.SPACE_GROTESK,
            offsetX = -240f,
            offsetY = 340f
        )
        val layers = listOf(bgLayer, ringShape, title)
        return DocumentState(
            title = "Bauhaus Print",
            width = w,
            height = h,
            layers = layers,
            activeLayerId = title.id
        )
    }
}
