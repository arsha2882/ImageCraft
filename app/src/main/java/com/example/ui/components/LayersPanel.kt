package com.example.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ContentCut
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.LayersClear
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.Merge
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Title
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.engine.CanvasCompositor
import com.example.model.DocumentState
import com.example.model.LayerBlendMode
import com.example.model.LayerEffects
import com.example.model.LayerItem
import com.example.model.LayerType
import com.example.viewmodel.ColorTarget

private enum class FxTab(val label: String) {
    SHADOW("Shadow"),
    BEVEL("Bevel"),
    BORDER("Border")
}

@Composable
fun LayersPanel(
    document: DocumentState,
    renderRevision: Int,
    onSelectLayer: (String) -> Unit,
    onToggleVisibility: (String) -> Unit,
    onToggleLock: (String) -> Unit,
    onMoveUp: (String) -> Unit,
    onMoveDown: (String) -> Unit,
    onDuplicate: (String) -> Unit,
    onDelete: (String) -> Unit,
    onOpacityChange: (String, Float) -> Unit,
    onOpacityFinish: () -> Unit,
    onBlendModeChange: (String, LayerBlendMode) -> Unit,
    onAddBlankLayer: () -> Unit,
    onAddPhotoLayer: () -> Unit,
    onAddTextLayer: () -> Unit,
    onAddShapeLayer: () -> Unit,
    onMergeDown: () -> Unit,
    onFlatten: () -> Unit,
    onRasterize: () -> Unit,
    onRemoveBackground: () -> Unit,
    onUpdateEffects: (Boolean, (LayerEffects) -> LayerEffects) -> Unit,
    onResetEffects: () -> Unit,
    onOpenColorPicker: (ColorTarget) -> Unit,
    onCaptureUndo: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activeLayer = document.activeLayer
    var blendExpanded by remember { mutableStateOf(false) }
    var activeFxTab by remember { mutableStateOf<FxTab?>(null) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Outlined.Layers,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "${stringResource(R.string.label_layers)} (${document.layers.size})",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Text(
                text = "${document.width}×${document.height}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Spacer(Modifier.height(10.dp))

        // Active Layer Blend Mode & Opacity
        if (activeLayer != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box {
                    Surface(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { blendExpanded = true }
                            .testTag("blend_mode_dropdown"),
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)) {
                            Text(
                                text = stringResource(R.string.label_blend_mode),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = activeLayer.blendMode.label,
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                    DropdownMenu(
                        expanded = blendExpanded,
                        onDismissRequest = { blendExpanded = false }
                    ) {
                        LayerBlendMode.entries.forEach { mode ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = mode.label,
                                        color = if (mode == activeLayer.blendMode) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.onSurface
                                    )
                                },
                                onClick = {
                                    onBlendModeChange(activeLayer.id, mode)
                                    blendExpanded = false
                                }
                            )
                        }
                    }
                }

                StudioSliderRow(
                    label = stringResource(R.string.label_opacity),
                    valueText = "${(activeLayer.opacity * 100).toInt()}%",
                    value = activeLayer.opacity,
                    valueRange = 0f..1f,
                    onValueChange = { onOpacityChange(activeLayer.id, it) },
                    onValueChangeFinished = onOpacityFinish,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(Modifier.height(8.dp))
        }

        // Add & Layer Stack Utility Strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            StudioToolChip("+ Layer", false, onAddBlankLayer, icon = Icons.Outlined.Add, modifier = Modifier.testTag("add_raster_layer_btn"))
            StudioToolChip("Photo", false, onAddPhotoLayer, icon = Icons.Outlined.AddPhotoAlternate)
            StudioToolChip("Text", false, onAddTextLayer, icon = Icons.Outlined.Title)
            StudioToolChip("Shape", false, onAddShapeLayer, icon = Icons.Outlined.Category)
            StudioToolChip("Remove BG", false, onRemoveBackground, icon = Icons.Outlined.ContentCut)
            if (activeLayer != null && activeLayer.type != LayerType.RASTER) {
                StudioToolChip("Rasterize", false, onRasterize, icon = Icons.Outlined.AutoAwesome)
            }
            if (document.layers.size > 1) {
                StudioToolChip("Merge", false, onMergeDown, icon = Icons.Outlined.Merge)
                StudioToolChip("Flatten", false, onFlatten, icon = Icons.Outlined.LayersClear)
            }
        }

        // Layer Effects (Shadow, Bevel, Border / Text Outline)
        if (activeLayer != null) {
            val fx = activeLayer.effects
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "FX",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                StudioToolChip(
                    label = if (fx.shadowEnabled) "Shadow •" else "Shadow",
                    selected = activeFxTab == FxTab.SHADOW || fx.shadowEnabled,
                    onClick = {
                        activeFxTab = if (activeFxTab == FxTab.SHADOW) null else FxTab.SHADOW
                    },
                    modifier = Modifier.testTag("fx_tab_shadow")
                )
                StudioToolChip(
                    label = if (fx.bevelEnabled) "Bevel •" else "Bevel",
                    selected = activeFxTab == FxTab.BEVEL || fx.bevelEnabled,
                    onClick = {
                        activeFxTab = if (activeFxTab == FxTab.BEVEL) null else FxTab.BEVEL
                    },
                    modifier = Modifier.testTag("fx_tab_bevel")
                )
                StudioToolChip(
                    label = if (fx.borderEnabled) "Border •" else "Border",
                    selected = activeFxTab == FxTab.BORDER || fx.borderEnabled,
                    onClick = {
                        activeFxTab = if (activeFxTab == FxTab.BORDER) null else FxTab.BORDER
                    },
                    modifier = Modifier.testTag("fx_tab_border")
                )
                if (fx.hasAnyEffect) {
                    StudioToolChip(
                        label = "Clear",
                        selected = false,
                        onClick = onResetEffects,
                        icon = Icons.Outlined.Refresh
                    )
                }
            }

            if (activeFxTab != null) {
                Spacer(Modifier.height(6.dp))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        when (activeFxTab!!) {
                            FxTab.SHADOW -> {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        ColorSwatchButton(
                                            colorInt = fx.shadowColor,
                                            contentDescription = "Shadow color",
                                            onClick = { onOpenColorPicker(ColorTarget.FX_SHADOW) },
                                            swatchSize = 26.dp
                                        )
                                        Text(
                                            text = "Drop Shadow",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                    Switch(
                                        checked = fx.shadowEnabled,
                                        onCheckedChange = { enabled ->
                                            onUpdateEffects(true) { it.copy(shadowEnabled = enabled) }
                                        },
                                        modifier = Modifier.testTag("fx_shadow_switch")
                                    )
                                }
                                StudioSliderRow(
                                    label = "Blur",
                                    valueText = "${fx.shadowBlur.toInt()} px",
                                    value = fx.shadowBlur,
                                    valueRange = 0f..64f,
                                    onValueChange = { v -> onUpdateEffects(false) { it.copy(shadowBlur = v, shadowEnabled = true) } },
                                    onValueChangeFinished = onCaptureUndo
                                )
                                StudioSliderRow(
                                    label = "Opacity",
                                    valueText = "${(fx.shadowOpacity * 100).toInt()}%",
                                    value = fx.shadowOpacity,
                                    valueRange = 0.05f..1f,
                                    onValueChange = { v -> onUpdateEffects(false) { it.copy(shadowOpacity = v, shadowEnabled = true) } },
                                    onValueChangeFinished = onCaptureUndo
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    StudioSliderRow(
                                        label = "Offset X",
                                        valueText = "${fx.shadowOffsetX.toInt()}",
                                        value = fx.shadowOffsetX,
                                        valueRange = -50f..50f,
                                        onValueChange = { v -> onUpdateEffects(false) { it.copy(shadowOffsetX = v, shadowEnabled = true) } },
                                        onValueChangeFinished = onCaptureUndo,
                                        modifier = Modifier.weight(1f)
                                    )
                                    StudioSliderRow(
                                        label = "Offset Y",
                                        valueText = "${fx.shadowOffsetY.toInt()}",
                                        value = fx.shadowOffsetY,
                                        valueRange = -50f..50f,
                                        onValueChange = { v -> onUpdateEffects(false) { it.copy(shadowOffsetY = v, shadowEnabled = true) } },
                                        onValueChangeFinished = onCaptureUndo,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }

                            FxTab.BEVEL -> {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Bevel & Emboss",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Switch(
                                        checked = fx.bevelEnabled,
                                        onCheckedChange = { enabled ->
                                            onUpdateEffects(true) { it.copy(bevelEnabled = enabled) }
                                        },
                                        modifier = Modifier.testTag("fx_bevel_switch")
                                    )
                                }
                                StudioSliderRow(
                                    label = "Depth",
                                    valueText = "${fx.bevelDepth.toInt()} px",
                                    value = fx.bevelDepth,
                                    valueRange = 1f..28f,
                                    onValueChange = { v -> onUpdateEffects(false) { it.copy(bevelDepth = v, bevelEnabled = true) } },
                                    onValueChangeFinished = onCaptureUndo
                                )
                                StudioSliderRow(
                                    label = "Strength",
                                    valueText = "${(fx.bevelStrength * 100).toInt()}%",
                                    value = fx.bevelStrength,
                                    valueRange = 0.1f..1f,
                                    onValueChange = { v -> onUpdateEffects(false) { it.copy(bevelStrength = v, bevelEnabled = true) } },
                                    onValueChangeFinished = onCaptureUndo
                                )
                            }

                            FxTab.BORDER -> {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        ColorSwatchButton(
                                            colorInt = fx.borderColor,
                                            contentDescription = "Border color",
                                            onClick = { onOpenColorPicker(ColorTarget.FX_BORDER) },
                                            swatchSize = 26.dp
                                        )
                                        Text(
                                            text = if (activeLayer.type == LayerType.TEXT) "Text Border" else "Layer Border",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                    Switch(
                                        checked = fx.borderEnabled,
                                        onCheckedChange = { enabled ->
                                            onUpdateEffects(true) { it.copy(borderEnabled = enabled) }
                                        },
                                        modifier = Modifier.testTag("fx_border_switch")
                                    )
                                }
                                StudioSliderRow(
                                    label = "Width",
                                    valueText = "${fx.borderWidth.toInt()} px",
                                    value = fx.borderWidth,
                                    valueRange = 1f..40f,
                                    onValueChange = { v -> onUpdateEffects(false) { it.copy(borderWidth = v, borderEnabled = true) } },
                                    onValueChangeFinished = onCaptureUndo
                                )
                                StudioSliderRow(
                                    label = "Opacity",
                                    valueText = "${(fx.borderOpacity * 100).toInt()}%",
                                    value = fx.borderOpacity,
                                    valueRange = 0.1f..1f,
                                    onValueChange = { v -> onUpdateEffects(false) { it.copy(borderOpacity = v, borderEnabled = true) } },
                                    onValueChangeFinished = onCaptureUndo
                                )
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Spacer(Modifier.height(6.dp))

        // Layer rows displayed top-to-bottom (last index in list is visually topmost layer)
        val reversedLayers = document.layers.asReversed()
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false),
            contentPadding = PaddingValues(vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            itemsIndexed(reversedLayers, key = { _, l -> l.id }) { revIdx, layer ->
                val isSelected = layer.id == document.activeLayerId
                val canMoveUp = revIdx > 0
                val canMoveDown = revIdx < reversedLayers.lastIndex
                LayerRow(
                    layer = layer,
                    docWidth = document.width,
                    docHeight = document.height,
                    renderRevision = renderRevision,
                    isSelected = isSelected,
                    canMoveUp = canMoveUp,
                    canMoveDown = canMoveDown,
                    onSelect = { onSelectLayer(layer.id) },
                    onToggleVisibility = { onToggleVisibility(layer.id) },
                    onToggleLock = { onToggleLock(layer.id) },
                    onMoveUp = { onMoveUp(layer.id) },
                    onMoveDown = { onMoveDown(layer.id) },
                    onDuplicate = { onDuplicate(layer.id) },
                    onDelete = { onDelete(layer.id) }
                )
            }
        }
    }
}

@Composable
private fun LayerRow(
    layer: LayerItem,
    docWidth: Int,
    docHeight: Int,
    renderRevision: Int,
    isSelected: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onSelect: () -> Unit,
    onToggleVisibility: () -> Unit,
    onToggleLock: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit
) {
    val thumbBitmap = remember(
        layer.id,
        renderRevision,
        layer.opacity,
        layer.adjustments,
        layer.effects,
        layer.text,
        layer.textFont,
        layer.customFontPath,
        layer.shapeType,
        layer.shapeFillColor
    ) {
        CanvasCompositor.renderLayerThumbnail(layer, docWidth, docHeight, maxDim = 80).asImageBitmap()
    }

    val bg = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
    else MaterialTheme.colorScheme.surfaceContainer
    val border = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .border(1.dp, border, RoundedCornerShape(12.dp))
            .clickable(onClick = onSelect)
            .padding(start = 6.dp, end = 4.dp, top = 4.dp, bottom = 4.dp)
            .testTag("layer_row_${layer.id}")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onToggleVisibility) {
                Icon(
                    imageVector = if (layer.visible) Icons.Outlined.Visibility else Icons.Outlined.VisibilityOff,
                    contentDescription = stringResource(R.string.cd_visibility_toggle),
                    tint = if (layer.visible) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }

            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp))
            ) {
                CheckerboardBackground(modifier = Modifier.matchParentSize(), cellSize = 6.dp)
                Image(
                    bitmap = thumbBitmap,
                    contentDescription = layer.name,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .matchParentSize()
                        .padding(2.dp)
                )
            }

            Spacer(Modifier.width(10.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = layer.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${layer.type.label} • ${layer.blendMode.label} • ${(layer.opacity * 100).toInt()}%",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            IconButton(onClick = onToggleLock) {
                Icon(
                    imageVector = if (layer.locked) Icons.Outlined.Lock else Icons.Outlined.LockOpen,
                    contentDescription = stringResource(R.string.cd_lock_toggle),
                    tint = if (layer.locked) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        if (isSelected) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onMoveUp, enabled = canMoveUp) {
                    Icon(
                        imageVector = Icons.Outlined.ArrowUpward,
                        contentDescription = stringResource(R.string.cd_move_up),
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(onClick = onMoveDown, enabled = canMoveDown) {
                    Icon(
                        imageVector = Icons.Outlined.ArrowDownward,
                        contentDescription = stringResource(R.string.cd_move_down),
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(onClick = onDuplicate) {
                    Icon(
                        imageVector = Icons.Outlined.ContentCopy,
                        contentDescription = stringResource(R.string.cd_duplicate_layer),
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(onClick = onDelete) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = stringResource(R.string.cd_delete_layer),
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}
