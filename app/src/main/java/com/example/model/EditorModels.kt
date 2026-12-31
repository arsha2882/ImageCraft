package com.example.model

import android.graphics.Bitmap
import androidx.annotation.DrawableRes
import androidx.annotation.FontRes
import com.example.R
import java.util.UUID

enum class EditorTool(val label: String) {
    MOVE("Move"),
    SCALE("Scale"),
    ROTATE("Rotate"),
    HAND("Hand"),
    SELECT("Select"),
    BRUSH("Brush"),
    ERASER("Eraser"),
    FILL("Fill"),
    TEXT("Text"),
    SHAPE("Shape"),
    EYEDROPPER("Pick"),
    CROP("Crop"),
    CUTOUT("Cutout"),
    ADJUST("Adjust")
}

enum class LayerBlendMode(val label: String) {
    NORMAL("Normal"),
    MULTIPLY("Multiply"),
    SCREEN("Screen"),
    OVERLAY("Overlay"),
    DARKEN("Darken"),
    LIGHTEN("Lighten"),
    COLOR_DODGE("Color Dodge"),
    COLOR_BURN("Color Burn"),
    SOFT_LIGHT("Soft Light"),
    DIFFERENCE("Difference"),
    EXCLUSION("Exclusion")
}

enum class LayerType(val label: String) {
    RASTER("Raster"),
    TEXT("Text"),
    SHAPE("Shape")
}

enum class ShapeType(val label: String) {
    RECT("Rect"),
    ROUNDED_RECT("Rounded"),
    CIRCLE("Ellipse"),
    STAR("Star"),
    LINE("Line"),
    ARROW("Arrow")
}

enum class SelectionShape(val label: String) {
    RECT("Rect"),
    ELLIPSE("Ellipse")
}

enum class TextAlignMode(val label: String) {
    LEFT("Left"),
    CENTER("Center"),
    RIGHT("Right")
}

enum class EditorFont(
    val label: String,
    val category: String,
    @FontRes val fontRes: Int
) {
    SPACE_GROTESK("Space Grotesk", "Display", R.font.space_grotesk),
    INTER("Inter", "Sans", R.font.inter),
    BEBAS_NEUE("Bebas Neue", "Poster", R.font.bebas_neue),
    OSWALD("Oswald", "Condensed", R.font.oswald),
    PLAYFAIR_DISPLAY("Playfair", "Serif", R.font.playfair_display),
    LORA("Lora", "Editorial", R.font.lora),
    PACIFICO("Pacifico", "Script", R.font.pacifico),
    PERMANENT_MARKER("Marker", "Brush", R.font.permanent_marker),
    JETBRAINS_MONO("JetBrains", "Mono", R.font.jetbrains_mono)
}

enum class ExportFormat(val label: String, val ext: String, val mimeType: String) {
    PNG("PNG", "png", "image/png"),
    JPEG("JPEG", "jpg", "image/jpeg"),
    WEBP("WEBP", "webp", "image/webp")
}

enum class ExportScale(val label: String, val factor: Float) {
    HALF("0.5x", 0.5f),
    ONE("1x", 1f),
    TWO("2x", 2f)
}

enum class CropAspect(val label: String, val ratio: Float?) {
    FREE("Free", null),
    SQUARE("1:1", 1f),
    FOUR_THREE("4:3", 4f / 3f),
    FOUR_FIVE("4:5", 4f / 5f),
    WIDE("16:9", 16f / 9f),
    STORY("9:16", 9f / 16f)
}

enum class FilterPreset(val label: String, val adjustments: LayerAdjustments) {
    ORIGINAL("Original", LayerAdjustments()),
    VIVID("Vivid", LayerAdjustments(contrast = 1.18f, saturation = 1.38f, brightness = 6f)),
    NOIR("Noir", LayerAdjustments(grayscale = true, contrast = 1.35f, brightness = -6f)),
    CINEMA("Cinema", LayerAdjustments(contrast = 1.22f, saturation = 0.85f, warmth = 18f, exposure = -0.1f)),
    WARM("Golden", LayerAdjustments(warmth = 34f, brightness = 10f, saturation = 1.18f)),
    COOL("Arctic", LayerAdjustments(warmth = -32f, contrast = 1.1f, saturation = 0.92f)),
    VINTAGE("Vintage", LayerAdjustments(sepia = true, contrast = 0.92f, brightness = 8f, warmth = 16f)),
    CYBER("Cyber", LayerAdjustments(hue = 24f, saturation = 1.48f, contrast = 1.28f, warmth = -18f))
}

data class LayerAdjustments(
    val brightness: Float = 0f,     // -100 to 100
    val contrast: Float = 1f,       // 0.2 to 2.2
    val saturation: Float = 1f,     // 0.0 to 2.2
    val exposure: Float = 0f,       // -1.5 to 1.5
    val hue: Float = 0f,            // -180 to 180
    val warmth: Float = 0f,         // -60 to 60
    val grayscale: Boolean = false,
    val sepia: Boolean = false,
    val invert: Boolean = false
) {
    val isDefault: Boolean
        get() = brightness == 0f &&
            contrast == 1f &&
            saturation == 1f &&
            exposure == 0f &&
            hue == 0f &&
            warmth == 0f &&
            !grayscale &&
            !sepia &&
            !invert
}

data class LayerEffects(
    // Drop Shadow
    val shadowEnabled: Boolean = false,
    val shadowColor: Int = 0xFF000000.toInt(),
    val shadowOpacity: Float = 0.65f,   // 0.05..1
    val shadowBlur: Float = 16f,        // 0..64
    val shadowOffsetX: Float = 8f,      // -60..60
    val shadowOffsetY: Float = 10f,     // -60..60
    // Border / Outline / Stroke
    val borderEnabled: Boolean = false,
    val borderColor: Int = 0xFFFFFFFF.toInt(),
    val borderWidth: Float = 6f,        // 1..40
    val borderOpacity: Float = 1f,      // 0.1..1
    // Bevel & Emboss
    val bevelEnabled: Boolean = false,
    val bevelDepth: Float = 6f,         // 1..28
    val bevelStrength: Float = 0.7f     // 0.1..1
) {
    val hasAnyEffect: Boolean
        get() = shadowEnabled || borderEnabled || bevelEnabled
}

data class LayerItem(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val type: LayerType,
    val visible: Boolean = true,
    val locked: Boolean = false,
    val opacity: Float = 1f,
    val blendMode: LayerBlendMode = LayerBlendMode.NORMAL,
    // Transform in document pixel space
    val offsetX: Float = 0f,
    val offsetY: Float = 0f,
    val scale: Float = 1f,
    val rotationDeg: Float = 0f,
    val flipX: Boolean = false,
    val flipY: Boolean = false,
    // Adjustments & Layer FX
    val adjustments: LayerAdjustments = LayerAdjustments(),
    val effects: LayerEffects = LayerEffects(),
    // Raster content (for RASTER layers; size equals document size or cropped layer size)
    val bitmap: Bitmap? = null,
    // Text properties (for TEXT layers)
    val text: String = "Double-tap to edit",
    val textSize: Float = 72f,
    val textColor: Int = 0xFFFFFFFF.toInt(),
    val textBold: Boolean = true,
    val textItalic: Boolean = false,
    val textAlign: TextAlignMode = TextAlignMode.CENTER,
    val textShadow: Boolean = true,
    val textFont: EditorFont = EditorFont.SPACE_GROTESK,
    val customFontPath: String? = null,
    val customFontLabel: String? = null,
    // Shape properties (for SHAPE layers)
    val shapeType: ShapeType = ShapeType.ROUNDED_RECT,
    val shapeWidth: Float = 320f,
    val shapeHeight: Float = 220f,
    val shapeFillColor: Int = 0xFF14B88A.toInt(),
    val shapeStrokeColor: Int = 0xFFFFFFFF.toInt(),
    val shapeStrokeWidth: Float = 8f,
    val shapeFilled: Boolean = true,
    val shapeStroked: Boolean = false
) {
    val activeFontLabel: String
        get() = customFontLabel?.takeIf { it.isNotBlank() } ?: textFont.label

    /** Copies metadata without copying the potentially large Bitmap reference unnecessarily. */
    fun cloneWithBitmap(newBitmap: Bitmap?): LayerItem = copy(bitmap = newBitmap)
}

data class DocumentState(
    val id: String = UUID.randomUUID().toString(),
    val title: String = "Untitled",
    val width: Int = 1080,
    val height: Int = 1080,
    val layers: List<LayerItem> = emptyList(),
    val activeLayerId: String? = null,
    val thumbnailPath: String? = null,
    val updatedAt: Long = System.currentTimeMillis()
) {
    val activeLayer: LayerItem?
        get() = layers.firstOrNull { it.id == activeLayerId }
}

data class SelectionRegion(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
    val shape: SelectionShape = SelectionShape.RECT,
    val inverted: Boolean = false
) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top
    val isValid: Boolean get() = width >= 4f && height >= 4f
}

data class CropRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
) {
    val width: Float get() = (right - left).coerceAtLeast(16f)
    val height: Float get() = (bottom - top).coerceAtLeast(16f)
}

data class CanvasPreset(
    val id: String,
    val name: String,
    val subtitle: String,
    val width: Int,
    val height: Int
)

val DefaultCanvasPresets = listOf(
    CanvasPreset("sq", "Square Post", "1080 × 1080", 1080, 1080),
    CanvasPreset("hd", "HD Landscape", "1280 × 720", 1280, 720),
    CanvasPreset("story", "Portrait Story", "1080 × 1920", 1080, 1920),
    CanvasPreset("ig_port", "Social Portrait", "1080 × 1350", 1080, 1350),
    CanvasPreset("a4", "Print Poster", "1024 × 1448", 1024, 1448),
    CanvasPreset("icon", "App Graphic", "512 × 512", 512, 512)
)

data class TemplateItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val dimensionsLabel: String,
    val layerCountLabel: String,
    @DrawableRes val previewRes: Int
)

data class BrushSettings(
    val size: Float = 24f,
    val hardness: Float = 0.8f,
    val opacity: Float = 1f
)

data class ToolConfigState(
    val foregroundColor: Int = 0xFF14B88A.toInt(),
    val backgroundColor: Int = 0xFFFFFFFF.toInt(),
    val brush: BrushSettings = BrushSettings(size = 24f, hardness = 0.8f, opacity = 1f),
    val eraser: BrushSettings = BrushSettings(size = 36f, hardness = 0.7f, opacity = 1f),
    val fillTolerance: Int = 36,
    val selectionShape: SelectionShape = SelectionShape.RECT,
    val activeShapeType: ShapeType = ShapeType.ROUNDED_RECT,
    val shapeFilled: Boolean = true,
    val shapeStroked: Boolean = true,
    val shapeStrokeWidth: Float = 8f,
    val cropAspect: CropAspect = CropAspect.FREE,
    val bgMode: com.example.engine.CutoutMode = com.example.engine.CutoutMode.AUTO,
    val bgSensitivity: Int = 46,
    val bgFeather: Int = 2,
    val bgEdgeShift: Int = 0,
    val recentColors: List<Int> = listOf(
        0xFF14B88A.toInt(),
        0xFFFFFFFF.toInt(),
        0xFF121316.toInt(),
        0xFFF5A623.toInt(),
        0xFFEF6461.toInt(),
        0xFF38BDF8.toInt(),
        0xFFA78BFA.toInt(),
        0xFF5EEAD4.toInt()
    )
)
