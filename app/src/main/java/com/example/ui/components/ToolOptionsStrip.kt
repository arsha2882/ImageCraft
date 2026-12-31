package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CenterFocusStrong
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCut
import androidx.compose.material.icons.outlined.Crop
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FitScreen
import androidx.compose.material.icons.outlined.Flip
import androidx.compose.material.icons.outlined.FormatBold
import androidx.compose.material.icons.outlined.FormatColorFill
import androidx.compose.material.icons.outlined.FormatItalic
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.InvertColors
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Rotate90DegreesCw
import androidx.compose.material.icons.outlined.RotateLeft
import androidx.compose.material.icons.outlined.RotateRight
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.platform.testTag
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.engine.CanvasCompositor
import com.example.engine.CutoutMode
import com.example.engine.FontChoice
import com.example.model.CropAspect
import com.example.model.EditorTool
import com.example.model.FilterPreset
import com.example.model.LayerAdjustments
import com.example.model.LayerItem
import com.example.model.LayerType
import com.example.model.SelectionRegion
import com.example.model.SelectionShape
import com.example.model.ShapeType
import com.example.model.ToolConfigState
import com.example.viewmodel.ColorTarget

@Composable
fun ToolOptionsStrip(
    activeTool: EditorTool,
    activeLayer: LayerItem?,
    toolConfig: ToolConfigState,
    selection: SelectionRegion?,
    onOpenColorPicker: (ColorTarget) -> Unit,
    onBrushSizeChange: (Float) -> Unit,
    onBrushHardnessChange: (Float) -> Unit,
    onBrushOpacityChange: (Float) -> Unit,
    onEraserSizeChange: (Float) -> Unit,
    onEraserHardnessChange: (Float) -> Unit,
    onEraserOpacityChange: (Float) -> Unit,
    onFillToleranceChange: (Int) -> Unit,
    onSelectionShapeChange: (SelectionShape) -> Unit,
    onFillSelection: () -> Unit,
    onClearSelectionArea: () -> Unit,
    onInvertSelection: () -> Unit,
    onCropToSelection: () -> Unit,
    onDeselect: () -> Unit,
    onAddTextLayer: () -> Unit,
    onEditActiveText: () -> Unit,
    onToggleTextBold: () -> Unit,
    onToggleTextItalic: () -> Unit,
    onSelectTextFont: (FontChoice) -> Unit,
    onSelectShapeType: (ShapeType) -> Unit,
    onAddShapeLayer: (ShapeType) -> Unit,
    onToggleShapeFilled: () -> Unit,
    onToggleShapeStroked: () -> Unit,
    onCenterLayer: () -> Unit,
    onFlipH: () -> Unit,
    onFlipV: () -> Unit,
    onRotate90: () -> Unit,
    onScaleChange: (Float) -> Unit,
    onResetScale: () -> Unit,
    onFitLayerToCanvas: () -> Unit,
    onFillLayerToCanvas: () -> Unit,
    onRotateChange: (Float) -> Unit,
    onResetRotation: () -> Unit,
    onCropAspectChange: (CropAspect) -> Unit,
    onApplyCrop: () -> Unit,
    onCancelCrop: () -> Unit,
    onCutoutModeChange: (CutoutMode) -> Unit,
    onBgSensitivityChange: (Int) -> Unit,
    onBgFeatherChange: (Int) -> Unit,
    onBgEdgeShiftChange: (Int) -> Unit,
    onRemoveBackground: () -> Unit,
    onRestoreCutout: () -> Unit,
    hasCutoutBackup: Boolean,
    onFitToScreen: () -> Unit,
    onApplyAdjustments: (LayerAdjustments, Boolean) -> Unit,
    onResetAdjustments: () -> Unit,
    onCaptureUndo: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .border(width = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        when (activeTool) {
            EditorTool.MOVE -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StudioToolChip("Center", false, onCenterLayer, icon = Icons.Outlined.CenterFocusStrong)
                    StudioToolChip("Flip H", activeLayer?.flipX == true, onFlipH, icon = Icons.Outlined.Flip)
                    StudioToolChip("Flip V", activeLayer?.flipY == true, onFlipV, icon = Icons.Outlined.SwapVert)
                    StudioToolChip("90°", false, onRotate90, icon = Icons.Outlined.Rotate90DegreesCw)
                }
                if (activeLayer != null) {
                    Spacer(Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        InlineSlider(
                            label = "Scale",
                            valueText = "${(activeLayer.scale * 100).toInt()}%",
                            value = activeLayer.scale,
                            range = 0.2f..3f,
                            onChange = onScaleChange,
                            modifier = Modifier.weight(1f)
                        )
                        InlineSlider(
                            label = "Angle",
                            valueText = "${activeLayer.rotationDeg.toInt()}°",
                            value = activeLayer.rotationDeg,
                            range = -180f..180f,
                            onChange = onRotateChange,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            EditorTool.SCALE -> {
                if (activeLayer == null) {
                    Text(
                        text = "Select a layer to scale",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StudioToolChip("Fit", false, onFitLayerToCanvas, icon = Icons.Outlined.FitScreen)
                        StudioToolChip("Fill", false, onFillLayerToCanvas, icon = Icons.Outlined.Fullscreen)
                        listOf(0.5f to "50%", 1f to "100%", 1.5f to "150%", 2f to "200%").forEach { (factor, label) ->
                            StudioToolChip(
                                label = label,
                                selected = kotlin.math.abs(activeLayer.scale - factor) < 0.02f,
                                onClick = {
                                    onCaptureUndo()
                                    onScaleChange(factor)
                                }
                            )
                        }
                        StudioToolChip("Reset", false, onResetScale, icon = Icons.Outlined.Refresh)
                    }
                    Spacer(Modifier.height(4.dp))
                    InlineSlider(
                        label = if (activeLayer.locked) "${activeLayer.type.label} (Locked)" else "Scale ${activeLayer.type.label}",
                        valueText = "${(activeLayer.scale * 100).toInt()}%",
                        value = activeLayer.scale,
                        range = 0.1f..5f,
                        onChange = onScaleChange,
                        onFinished = onCaptureUndo,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            EditorTool.ROTATE -> {
                if (activeLayer == null) {
                    Text(
                        text = "Select a layer to rotate",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StudioToolChip(
                            label = "-90°",
                            selected = false,
                            onClick = {
                                onCaptureUndo()
                                onRotateChange(activeLayer.rotationDeg - 90f)
                            },
                            icon = Icons.Outlined.RotateLeft
                        )
                        StudioToolChip(
                            label = "-45°",
                            selected = false,
                            onClick = {
                                onCaptureUndo()
                                onRotateChange(activeLayer.rotationDeg - 45f)
                            }
                        )
                        StudioToolChip(
                            label = "0°",
                            selected = kotlin.math.abs(activeLayer.rotationDeg) < 0.5f,
                            onClick = { onResetRotation() }
                        )
                        StudioToolChip(
                            label = "+45°",
                            selected = false,
                            onClick = {
                                onCaptureUndo()
                                onRotateChange(activeLayer.rotationDeg + 45f)
                            }
                        )
                        StudioToolChip(
                            label = "+90°",
                            selected = false,
                            onClick = {
                                onCaptureUndo()
                                onRotateChange(activeLayer.rotationDeg + 90f)
                            },
                            icon = Icons.Outlined.RotateRight
                        )
                        StudioToolChip("Flip H", activeLayer.flipX, onFlipH, icon = Icons.Outlined.Flip)
                        StudioToolChip("Flip V", activeLayer.flipY, onFlipV, icon = Icons.Outlined.SwapVert)
                        StudioToolChip("Reset", false, onResetRotation, icon = Icons.Outlined.Refresh)
                    }
                    Spacer(Modifier.height(4.dp))
                    InlineSlider(
                        label = if (activeLayer.locked) "Angle (Locked)" else "Angle ${activeLayer.type.label}",
                        valueText = "${activeLayer.rotationDeg.toInt()}°",
                        value = activeLayer.rotationDeg,
                        range = -180f..180f,
                        onChange = onRotateChange,
                        onFinished = onCaptureUndo,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            EditorTool.HAND -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Viewport Navigation",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    StudioToolChip("Fit to Screen", false, onFitToScreen, icon = Icons.Outlined.CenterFocusStrong)
                }
            }

            EditorTool.BRUSH -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ColorSwatchButton(
                        colorInt = toolConfig.foregroundColor,
                        contentDescription = "Brush color",
                        onClick = { onOpenColorPicker(ColorTarget.FOREGROUND) }
                    )
                    InlineSlider(
                        label = "Size",
                        valueText = "${toolConfig.brush.size.toInt()}px",
                        value = toolConfig.brush.size,
                        range = 2f..140f,
                        onChange = onBrushSizeChange,
                        modifier = Modifier.weight(1f)
                    )
                    InlineSlider(
                        label = "Hard",
                        valueText = "${(toolConfig.brush.hardness * 100).toInt()}%",
                        value = toolConfig.brush.hardness,
                        range = 0.1f..1f,
                        onChange = onBrushHardnessChange,
                        modifier = Modifier.weight(0.9f)
                    )
                    InlineSlider(
                        label = "Alpha",
                        valueText = "${(toolConfig.brush.opacity * 100).toInt()}%",
                        value = toolConfig.brush.opacity,
                        range = 0.1f..1f,
                        onChange = onBrushOpacityChange,
                        modifier = Modifier.weight(0.9f)
                    )
                }
            }

            EditorTool.ERASER -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    InlineSlider(
                        label = "Eraser",
                        valueText = "${toolConfig.eraser.size.toInt()}px",
                        value = toolConfig.eraser.size,
                        range = 4f..180f,
                        onChange = onEraserSizeChange,
                        modifier = Modifier.weight(1f)
                    )
                    InlineSlider(
                        label = "Soft",
                        valueText = "${(toolConfig.eraser.hardness * 100).toInt()}%",
                        value = toolConfig.eraser.hardness,
                        range = 0.1f..1f,
                        onChange = onEraserHardnessChange,
                        modifier = Modifier.weight(0.9f)
                    )
                    InlineSlider(
                        label = "Flow",
                        valueText = "${(toolConfig.eraser.opacity * 100).toInt()}%",
                        value = toolConfig.eraser.opacity,
                        range = 0.1f..1f,
                        onChange = onEraserOpacityChange,
                        modifier = Modifier.weight(0.9f)
                    )
                }
            }

            EditorTool.FILL -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    ColorSwatchButton(
                        colorInt = toolConfig.foregroundColor,
                        contentDescription = "Fill color",
                        onClick = { onOpenColorPicker(ColorTarget.FOREGROUND) }
                    )
                    InlineSlider(
                        label = "Tolerance",
                        valueText = "${toolConfig.fillTolerance}",
                        value = toolConfig.fillTolerance.toFloat(),
                        range = 0f..140f,
                        onChange = { onFillToleranceChange(it.toInt()) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            EditorTool.SELECT -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StudioToolChip("Rect", toolConfig.selectionShape == SelectionShape.RECT, { onSelectionShapeChange(SelectionShape.RECT) })
                    StudioToolChip("Ellipse", toolConfig.selectionShape == SelectionShape.ELLIPSE, { onSelectionShapeChange(SelectionShape.ELLIPSE) })
                    if (selection != null && selection.isValid) {
                        StudioToolChip("Fill", false, onFillSelection, icon = Icons.Outlined.FormatColorFill)
                        StudioToolChip("Clear", false, onClearSelectionArea, icon = Icons.Outlined.DeleteOutline)
                        StudioToolChip("Invert", selection.inverted, onInvertSelection, icon = Icons.Outlined.InvertColors)
                        StudioToolChip("Crop", false, onCropToSelection, icon = Icons.Outlined.Crop)
                        StudioToolChip("Done", false, onDeselect, icon = Icons.Outlined.Close)
                    }
                }
            }

            EditorTool.TEXT -> {
                var showFontPicker by remember { mutableStateOf(false) }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StudioToolChip("+ Add Text", false, onAddTextLayer)
                    if (activeLayer?.type == LayerType.TEXT) {
                        val activeFontFamily = remember(activeLayer.textFont, activeLayer.customFontPath) {
                            FontFamily(CanvasCompositor.getPreviewTypeface(activeLayer.textFont, activeLayer.customFontPath))
                        }
                        Surface(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .height(36.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { showFontPicker = true }
                                .testTag("toolbar_font_picker_btn"),
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 12.dp, end = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = activeLayer.activeFontLabel,
                                    fontFamily = activeFontFamily,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1
                                )
                                Icon(
                                    imageVector = Icons.Outlined.ArrowDropDown,
                                    contentDescription = "Choose font",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        ColorSwatchButton(
                            colorInt = activeLayer.textColor,
                            contentDescription = "Text color",
                            onClick = { onOpenColorPicker(ColorTarget.TEXT_LAYER) }
                        )
                        StudioToolChip("Edit", false, onEditActiveText, icon = Icons.Outlined.Edit)
                        StudioToolChip("Bold", activeLayer.textBold, onToggleTextBold, icon = Icons.Outlined.FormatBold)
                        StudioToolChip("Italic", activeLayer.textItalic, onToggleTextItalic, icon = Icons.Outlined.FormatItalic)
                    }
                }
                if (showFontPicker && activeLayer?.type == LayerType.TEXT) {
                    FontPickerDialog(
                        selectedBundledFont = activeLayer.textFont,
                        selectedDeviceFontPath = activeLayer.customFontPath,
                        previewText = activeLayer.text.ifBlank { "ImageCraft Aa" },
                        onDismiss = { showFontPicker = false },
                        onSelectFont = { choice ->
                            onSelectTextFont(choice)
                            showFontPicker = false
                        }
                    )
                }
            }

            EditorTool.SHAPE -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ColorSwatchButton(
                        colorInt = activeLayer?.takeIf { it.type == LayerType.SHAPE }?.shapeFillColor ?: toolConfig.foregroundColor,
                        contentDescription = "Shape fill color",
                        onClick = {
                            onOpenColorPicker(
                                if (activeLayer?.type == LayerType.SHAPE) ColorTarget.SHAPE_FILL else ColorTarget.FOREGROUND
                            )
                        }
                    )
                    ShapeType.entries.forEach { st ->
                        StudioToolChip(
                            label = st.label,
                            selected = toolConfig.activeShapeType == st,
                            onClick = {
                                onSelectShapeType(st)
                                onAddShapeLayer(st)
                            }
                        )
                    }
                    StudioToolChip(
                        label = "Fill",
                        selected = activeLayer?.takeIf { it.type == LayerType.SHAPE }?.shapeFilled ?: toolConfig.shapeFilled,
                        onClick = onToggleShapeFilled
                    )
                    StudioToolChip(
                        label = "Stroke",
                        selected = activeLayer?.takeIf { it.type == LayerType.SHAPE }?.shapeStroked ?: toolConfig.shapeStroked,
                        onClick = onToggleShapeStroked
                    )
                }
            }

            EditorTool.EYEDROPPER -> {
                val hex = String.format("#%06X", 0xFFFFFF and toolConfig.foregroundColor)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ColorSwatchButton(
                            colorInt = toolConfig.foregroundColor,
                            contentDescription = "Active foreground color",
                            onClick = { onOpenColorPicker(ColorTarget.FOREGROUND) },
                            swatchSize = 32.dp
                        )
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text("Foreground Color", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface)
                            Text(hex, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                    StudioToolChip("Edit Hex", false, { onOpenColorPicker(ColorTarget.FOREGROUND) })
                }
            }

            EditorTool.CROP -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CropAspect.entries.forEach { aspect ->
                        StudioToolChip(
                            label = aspect.label,
                            selected = toolConfig.cropAspect == aspect,
                            onClick = { onCropAspectChange(aspect) }
                        )
                    }
                    Spacer(Modifier.width(4.dp))
                    Button(
                        onClick = onApplyCrop,
                        modifier = Modifier.height(38.dp),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                    ) {
                        Icon(Icons.Outlined.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Apply", style = MaterialTheme.typography.labelMedium)
                    }
                    StudioToolChip("Cancel", false, onCancelCrop, icon = Icons.Outlined.Close)
                }
            }

            EditorTool.CUTOUT -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onRemoveBackground,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .height(40.dp)
                            .testTag("cutout_remove_bg_btn"),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                    ) {
                        Icon(Icons.Outlined.ContentCut, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Remove BG", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                    }
                    if (hasCutoutBackup) {
                        StudioToolChip(
                            label = "Restore",
                            selected = false,
                            onClick = onRestoreCutout,
                            icon = Icons.Outlined.Restore
                        )
                    }
                    CutoutMode.entries.forEach { mode ->
                        StudioToolChip(
                            label = mode.label,
                            selected = toolConfig.bgMode == mode,
                            onClick = { onCutoutModeChange(mode) }
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    InlineSlider(
                        label = "Tolerance",
                        valueText = "${toolConfig.bgSensitivity}",
                        value = toolConfig.bgSensitivity.toFloat(),
                        range = 5f..140f,
                        onChange = { onBgSensitivityChange(it.toInt()) },
                        modifier = Modifier.weight(1.1f)
                    )
                    InlineSlider(
                        label = "Feather",
                        valueText = "${toolConfig.bgFeather}px",
                        value = toolConfig.bgFeather.toFloat(),
                        range = 0f..8f,
                        onChange = { onBgFeatherChange(it.toInt()) },
                        modifier = Modifier.weight(0.9f)
                    )
                    InlineSlider(
                        label = "Edge",
                        valueText = if (toolConfig.bgEdgeShift > 0) "+${toolConfig.bgEdgeShift}" else "${toolConfig.bgEdgeShift}",
                        value = toolConfig.bgEdgeShift.toFloat(),
                        range = -4f..4f,
                        onChange = { onBgEdgeShiftChange(it.toInt()) },
                        modifier = Modifier.weight(0.85f)
                    )
                }
            }

            EditorTool.ADJUST -> {
                val adj = activeLayer?.adjustments ?: LayerAdjustments()
                var selectedParam by remember { mutableStateOf(AdjParam.BRIGHTNESS) }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    StudioToolChip("Reset", false, onResetAdjustments, icon = Icons.Outlined.Refresh)
                    FilterPreset.entries.forEach { preset ->
                        StudioToolChip(
                            label = preset.label,
                            selected = adj == preset.adjustments,
                            onClick = { onApplyAdjustments(preset.adjustments, true) }
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AdjParam.entries.forEach { param ->
                        StudioToolChip(
                            label = param.label,
                            selected = selectedParam == param,
                            onClick = { selectedParam = param }
                        )
                    }
                    StudioToolChip(
                        label = "Invert",
                        selected = adj.invert,
                        onClick = { onApplyAdjustments(adj.copy(invert = !adj.invert), true) }
                    )
                    StudioToolChip(
                        label = "B&W",
                        selected = adj.grayscale,
                        onClick = { onApplyAdjustments(adj.copy(grayscale = !adj.grayscale), true) }
                    )
                    StudioToolChip(
                        label = "Sepia",
                        selected = adj.sepia,
                        onClick = { onApplyAdjustments(adj.copy(sepia = !adj.sepia), true) }
                    )
                }
                Spacer(Modifier.height(4.dp))
                val (valFloat, range, txt) = when (selectedParam) {
                    AdjParam.BRIGHTNESS -> Triple(adj.brightness, -100f..100f, "${adj.brightness.toInt()}")
                    AdjParam.CONTRAST -> Triple(adj.contrast, 0.2f..2.2f, "${(adj.contrast * 100).toInt()}%")
                    AdjParam.SATURATION -> Triple(adj.saturation, 0f..2.2f, "${(adj.saturation * 100).toInt()}%")
                    AdjParam.EXPOSURE -> Triple(adj.exposure, -1.5f..1.5f, String.format("%.1f EV", adj.exposure))
                    AdjParam.WARMTH -> Triple(adj.warmth, -60f..60f, "${adj.warmth.toInt()}")
                    AdjParam.HUE -> Triple(adj.hue, -180f..180f, "${adj.hue.toInt()}°")
                }
                InlineSlider(
                    label = selectedParam.label,
                    valueText = txt,
                    value = valFloat,
                    range = range,
                    onChange = { next ->
                        val updated = when (selectedParam) {
                            AdjParam.BRIGHTNESS -> adj.copy(brightness = next)
                            AdjParam.CONTRAST -> adj.copy(contrast = next)
                            AdjParam.SATURATION -> adj.copy(saturation = next)
                            AdjParam.EXPOSURE -> adj.copy(exposure = next)
                            AdjParam.WARMTH -> adj.copy(warmth = next)
                            AdjParam.HUE -> adj.copy(hue = next)
                        }
                        onApplyAdjustments(updated, false)
                    },
                    onFinished = onCaptureUndo,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

private enum class AdjParam(val label: String) {
    BRIGHTNESS("Bright"),
    CONTRAST("Contrast"),
    SATURATION("Saturate"),
    EXPOSURE("Exposure"),
    WARMTH("Warmth"),
    HUE("Hue")
}

@Composable
private fun InlineSlider(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
    onFinished: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            Text(valueText, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, maxLines = 1)
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            onValueChangeFinished = onFinished,
            valueRange = range,
            modifier = Modifier
                .fillMaxWidth()
                .height(28.dp),
            colors = SliderDefaults.colors(
                thumbColor = MaterialTheme.colorScheme.primary,
                activeTrackColor = MaterialTheme.colorScheme.primary,
                inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHigh
            )
        )
    }
}
