package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Redo
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.Brush
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.Colorize
import androidx.compose.material.icons.outlined.ContentCut
import androidx.compose.material.icons.outlined.Crop
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.FormatColorFill
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.OpenInFull
import androidx.compose.material.icons.outlined.OpenWith
import androidx.compose.material.icons.outlined.PanTool
import androidx.compose.material.icons.outlined.RotateRight
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.SelectAll
import androidx.compose.material.icons.outlined.Title
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.EditorTool
import com.example.ui.components.EditorCanvas
import com.example.ui.components.LayersPanel
import com.example.ui.components.ToolOptionsStrip
import com.example.ui.components.WordCraftDialogLayout
import com.example.ui.components.WordCraftModalDialog
import com.example.ui.components.WordCraftOutlinedTextField
import com.example.viewmodel.ColorTarget
import com.example.viewmodel.EditorUiState
import com.example.viewmodel.EditorViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorScreen(
    state: EditorUiState,
    viewModel: EditorViewModel,
    onPickPhotoLayer: () -> Unit,
    modifier: Modifier = Modifier
) {
    val doc = state.document ?: return
    var zoomRatio by remember { mutableFloatStateOf(1f) }
    var fitTrigger by remember { mutableIntStateOf(0) }
    var showRenameDialog by remember { mutableStateOf(false) }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        val isExpanded = maxWidth >= 800.dp

        Column(modifier = Modifier.fillMaxSize()) {
            // Top Studio Bar
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 2.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .height(56.dp)
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { viewModel.navigateHome() },
                        modifier = Modifier.testTag("editor_back_btn")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back)
                        )
                    }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { showRenameDialog = true }
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = if (state.isDirty) "${doc.title} •" else doc.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${doc.width}×${doc.height} • ${(zoomRatio * 100).toInt()}%",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    IconButton(
                        onClick = { viewModel.undo() },
                        enabled = state.canUndo,
                        modifier = Modifier.testTag("editor_undo_btn")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.Undo,
                            contentDescription = stringResource(R.string.cd_undo)
                        )
                    }
                    IconButton(
                        onClick = { viewModel.redo() },
                        enabled = state.canRedo,
                        modifier = Modifier.testTag("editor_redo_btn")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.Redo,
                            contentDescription = stringResource(R.string.cd_redo)
                        )
                    }
                    IconButton(
                        onClick = { viewModel.saveCurrentProject() },
                        modifier = Modifier.testTag("editor_save_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Save,
                            contentDescription = stringResource(R.string.cd_save)
                        )
                    }
                    IconButton(
                        onClick = { viewModel.setShowExportDialog(true) },
                        modifier = Modifier.testTag("editor_export_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Download,
                            contentDescription = stringResource(R.string.cd_export),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Main Adaptive Workspace
            if (isExpanded) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .navigationBarsPadding()
                ) {
                    // Left Vertical Tool Rail
                    VerticalToolRail(
                        activeTool = state.activeTool,
                        onSelectTool = { viewModel.selectTool(it) }
                    )
                    VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    // Center Canvas + Contextual Strip
                    Column(modifier = Modifier.weight(1f)) {
                        EditorCanvas(
                            document = doc,
                            renderRevision = state.renderRevision,
                            activeTool = state.activeTool,
                            toolConfig = state.toolConfig,
                            selection = state.selection,
                            cropRect = state.cropRect,
                            fitTrigger = fitTrigger,
                            onZoomChanged = { zoomRatio = it },
                            onMoveLayerDelta = { dx, dy -> viewModel.moveActiveLayer(dx, dy, recordUndo = false) },
                            onMoveGestureStart = { viewModel.captureUndoCheckpoint() },
                            onScaleLayer = { scale -> viewModel.scaleActiveLayer(scale, recordUndo = false) },
                            onScaleGestureStart = { viewModel.captureUndoCheckpoint() },
                            onRotateLayer = { deg -> viewModel.rotateActiveLayer(deg, recordUndo = false) },
                            onRotateGestureStart = { viewModel.captureUndoCheckpoint() },
                            onCommitStroke = { pts, isEraser -> viewModel.commitStroke(pts, isEraser) },
                            onFloodFill = { x, y -> viewModel.applyFloodFill(x, y) },
                            onTapCutout = { x, y -> viewModel.removeBackgroundAtTap(x, y) },
                            onSampleColor = { x, y -> viewModel.sampleColorAt(x, y) },
                            onSelectionChanged = { viewModel.setSelection(it) },
                            onCropRectChanged = { viewModel.updateCropRect(it) },
                            onDoubleTapTextLayer = { id -> viewModel.setEditingTextLayer(id) },
                            modifier = Modifier.weight(1f)
                        )
                        ToolOptionsStrip(
                            activeTool = state.activeTool,
                            activeLayer = doc.activeLayer,
                            toolConfig = state.toolConfig,
                            selection = state.selection,
                            onOpenColorPicker = { viewModel.openColorPicker(it) },
                            onBrushSizeChange = { v -> viewModel.updateBrushSettings { it.copy(size = v) } },
                            onBrushHardnessChange = { v -> viewModel.updateBrushSettings { it.copy(hardness = v) } },
                            onBrushOpacityChange = { v -> viewModel.updateBrushSettings { it.copy(opacity = v) } },
                            onEraserSizeChange = { v -> viewModel.updateEraserSettings { it.copy(size = v) } },
                            onEraserHardnessChange = { v -> viewModel.updateEraserSettings { it.copy(hardness = v) } },
                            onEraserOpacityChange = { v -> viewModel.updateEraserSettings { it.copy(opacity = v) } },
                            onFillToleranceChange = { viewModel.updateFillTolerance(it) },
                            onSelectionShapeChange = { viewModel.setSelectionShape(it) },
                            onFillSelection = { viewModel.fillSelectionWithColor() },
                            onClearSelectionArea = { viewModel.deleteInsideSelection() },
                            onInvertSelection = { viewModel.invertSelection() },
                            onCropToSelection = { viewModel.cropToSelection() },
                            onDeselect = { viewModel.clearSelection() },
                            onAddTextLayer = { viewModel.addTextLayer() },
                            onEditActiveText = { doc.activeLayerId?.let { viewModel.setEditingTextLayer(it) } },
                            onToggleTextBold = { viewModel.updateActiveLayer { it.copy(textBold = !it.textBold) } },
                            onToggleTextItalic = { viewModel.updateActiveLayer { it.copy(textItalic = !it.textItalic) } },
                            onSelectTextFont = { font -> viewModel.setActiveTextFont(font) },
                            onSelectShapeType = { viewModel.setShapeType(it) },
                            onAddShapeLayer = { viewModel.addShapeLayer(it) },
                            onToggleShapeFilled = {
                                val cur = doc.activeLayer?.shapeFilled ?: state.toolConfig.shapeFilled
                                viewModel.setShapeFilled(!cur)
                            },
                            onToggleShapeStroked = {
                                val cur = doc.activeLayer?.shapeStroked ?: state.toolConfig.shapeStroked
                                viewModel.setShapeStroked(!cur)
                            },
                            onCenterLayer = { viewModel.centerActiveLayer() },
                            onFlipH = { viewModel.flipActiveLayerHorizontal() },
                            onFlipV = { viewModel.flipActiveLayerVertical() },
                            onRotate90 = { viewModel.rotateActiveLayer90() },
                            onScaleChange = { viewModel.scaleActiveLayer(it) },
                            onResetScale = { viewModel.resetActiveLayerScale() },
                            onFitLayerToCanvas = { viewModel.fitActiveLayerToCanvas(fill = false) },
                            onFillLayerToCanvas = { viewModel.fitActiveLayerToCanvas(fill = true) },
                            onRotateChange = { viewModel.rotateActiveLayer(it) },
                            onResetRotation = { viewModel.resetActiveLayerRotation() },
                            onCropAspectChange = { viewModel.setCropAspect(it) },
                            onApplyCrop = { viewModel.applyCrop() },
                            onCancelCrop = { viewModel.cancelCrop() },
                            onCutoutModeChange = { viewModel.setCutoutMode(it) },
                            onBgSensitivityChange = { viewModel.updateBgSensitivity(it) },
                            onBgFeatherChange = { viewModel.updateBgFeather(it) },
                            onBgEdgeShiftChange = { viewModel.updateBgEdgeShift(it) },
                            onRemoveBackground = { viewModel.removeBackgroundFromActiveLayer() },
                            onRestoreCutout = { viewModel.restoreBackgroundOriginal() },
                            hasCutoutBackup = doc.activeLayerId != null && state.cutoutBackupLayerIds.contains(doc.activeLayerId),
                            onFitToScreen = { fitTrigger++ },
                            onApplyAdjustments = { adj, rec -> viewModel.updateActiveAdjustments(adj, rec) },
                            onResetAdjustments = { viewModel.resetActiveAdjustments() },
                            onCaptureUndo = { viewModel.captureUndoCheckpoint() }
                        )
                    }

                    VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    // Right Docked Layers Panel
                    LayersPanel(
                        document = doc,
                        renderRevision = state.renderRevision,
                        onSelectLayer = { viewModel.selectLayer(it) },
                        onToggleVisibility = { viewModel.toggleLayerVisibility(it) },
                        onToggleLock = { viewModel.toggleLayerLock(it) },
                        onMoveUp = { viewModel.moveLayerUp(it) },
                        onMoveDown = { viewModel.moveLayerDown(it) },
                        onDuplicate = { viewModel.duplicateLayer(it) },
                        onDelete = { viewModel.deleteLayer(it) },
                        onOpacityChange = { id, op -> viewModel.updateLayerOpacity(id, op) },
                        onOpacityFinish = { viewModel.captureUndoCheckpoint() },
                        onBlendModeChange = { id, bm -> viewModel.updateLayerBlendMode(id, bm) },
                        onAddBlankLayer = { viewModel.addBlankRasterLayer() },
                        onAddPhotoLayer = onPickPhotoLayer,
                        onAddTextLayer = { viewModel.addTextLayer() },
                        onAddShapeLayer = { viewModel.addShapeLayer() },
                        onMergeDown = { viewModel.mergeActiveDown() },
                        onFlatten = { viewModel.flattenAllLayers() },
                        onRasterize = { viewModel.rasterizeActiveLayer() },
                        onRemoveBackground = { viewModel.removeBackgroundFromActiveLayer() },
                        onUpdateEffects = { rec, fn -> viewModel.updateActiveEffects(rec, fn) },
                        onResetEffects = { viewModel.resetActiveEffects() },
                        onOpenColorPicker = { viewModel.openColorPicker(it) },
                        onCaptureUndo = { viewModel.captureUndoCheckpoint() },
                        modifier = Modifier
                            .width(300.dp)
                            .fillMaxHeight()
                    )
                }
            } else {
                // Compact Handheld Layout
                EditorCanvas(
                    document = doc,
                    renderRevision = state.renderRevision,
                    activeTool = state.activeTool,
                    toolConfig = state.toolConfig,
                    selection = state.selection,
                    cropRect = state.cropRect,
                    fitTrigger = fitTrigger,
                    onZoomChanged = { zoomRatio = it },
                    onMoveLayerDelta = { dx, dy -> viewModel.moveActiveLayer(dx, dy, recordUndo = false) },
                    onMoveGestureStart = { viewModel.captureUndoCheckpoint() },
                    onScaleLayer = { scale -> viewModel.scaleActiveLayer(scale, recordUndo = false) },
                    onScaleGestureStart = { viewModel.captureUndoCheckpoint() },
                    onRotateLayer = { deg -> viewModel.rotateActiveLayer(deg, recordUndo = false) },
                    onRotateGestureStart = { viewModel.captureUndoCheckpoint() },
                    onCommitStroke = { pts, isEraser -> viewModel.commitStroke(pts, isEraser) },
                    onFloodFill = { x, y -> viewModel.applyFloodFill(x, y) },
                    onTapCutout = { x, y -> viewModel.removeBackgroundAtTap(x, y) },
                    onSampleColor = { x, y -> viewModel.sampleColorAt(x, y) },
                    onSelectionChanged = { viewModel.setSelection(it) },
                    onCropRectChanged = { viewModel.updateCropRect(it) },
                    onDoubleTapTextLayer = { id -> viewModel.setEditingTextLayer(id) },
                    modifier = Modifier.weight(1f)
                )

                ToolOptionsStrip(
                    activeTool = state.activeTool,
                    activeLayer = doc.activeLayer,
                    toolConfig = state.toolConfig,
                    selection = state.selection,
                    onOpenColorPicker = { viewModel.openColorPicker(it) },
                    onBrushSizeChange = { v -> viewModel.updateBrushSettings { it.copy(size = v) } },
                    onBrushHardnessChange = { v -> viewModel.updateBrushSettings { it.copy(hardness = v) } },
                    onBrushOpacityChange = { v -> viewModel.updateBrushSettings { it.copy(opacity = v) } },
                    onEraserSizeChange = { v -> viewModel.updateEraserSettings { it.copy(size = v) } },
                    onEraserHardnessChange = { v -> viewModel.updateEraserSettings { it.copy(hardness = v) } },
                    onEraserOpacityChange = { v -> viewModel.updateEraserSettings { it.copy(opacity = v) } },
                    onFillToleranceChange = { viewModel.updateFillTolerance(it) },
                    onSelectionShapeChange = { viewModel.setSelectionShape(it) },
                    onFillSelection = { viewModel.fillSelectionWithColor() },
                    onClearSelectionArea = { viewModel.deleteInsideSelection() },
                    onInvertSelection = { viewModel.invertSelection() },
                    onCropToSelection = { viewModel.cropToSelection() },
                    onDeselect = { viewModel.clearSelection() },
                    onAddTextLayer = { viewModel.addTextLayer() },
                    onEditActiveText = { doc.activeLayerId?.let { viewModel.setEditingTextLayer(it) } },
                    onToggleTextBold = { viewModel.updateActiveLayer { it.copy(textBold = !it.textBold) } },
                    onToggleTextItalic = { viewModel.updateActiveLayer { it.copy(textItalic = !it.textItalic) } },
                    onSelectTextFont = { font -> viewModel.setActiveTextFont(font) },
                    onSelectShapeType = { viewModel.setShapeType(it) },
                    onAddShapeLayer = { viewModel.addShapeLayer(it) },
                    onToggleShapeFilled = {
                        val cur = doc.activeLayer?.shapeFilled ?: state.toolConfig.shapeFilled
                        viewModel.setShapeFilled(!cur)
                    },
                    onToggleShapeStroked = {
                        val cur = doc.activeLayer?.shapeStroked ?: state.toolConfig.shapeStroked
                        viewModel.setShapeStroked(!cur)
                    },
                    onCenterLayer = { viewModel.centerActiveLayer() },
                    onFlipH = { viewModel.flipActiveLayerHorizontal() },
                    onFlipV = { viewModel.flipActiveLayerVertical() },
                    onRotate90 = { viewModel.rotateActiveLayer90() },
                    onScaleChange = { viewModel.scaleActiveLayer(it) },
                    onResetScale = { viewModel.resetActiveLayerScale() },
                    onFitLayerToCanvas = { viewModel.fitActiveLayerToCanvas(fill = false) },
                    onFillLayerToCanvas = { viewModel.fitActiveLayerToCanvas(fill = true) },
                    onRotateChange = { viewModel.rotateActiveLayer(it) },
                    onResetRotation = { viewModel.resetActiveLayerRotation() },
                    onCropAspectChange = { viewModel.setCropAspect(it) },
                    onApplyCrop = { viewModel.applyCrop() },
                    onCancelCrop = { viewModel.cancelCrop() },
                    onCutoutModeChange = { viewModel.setCutoutMode(it) },
                    onBgSensitivityChange = { viewModel.updateBgSensitivity(it) },
                    onBgFeatherChange = { viewModel.updateBgFeather(it) },
                    onBgEdgeShiftChange = { viewModel.updateBgEdgeShift(it) },
                    onRemoveBackground = { viewModel.removeBackgroundFromActiveLayer() },
                    onRestoreCutout = { viewModel.restoreBackgroundOriginal() },
                    hasCutoutBackup = doc.activeLayerId != null && state.cutoutBackupLayerIds.contains(doc.activeLayerId),
                    onFitToScreen = { fitTrigger++ },
                    onApplyAdjustments = { adj, rec -> viewModel.updateActiveAdjustments(adj, rec) },
                    onResetAdjustments = { viewModel.resetActiveAdjustments() },
                    onCaptureUndo = { viewModel.captureUndoCheckpoint() }
                )

                // Bottom Tool Bar with Layers Button
                HorizontalToolBar(
                    activeTool = state.activeTool,
                    layerCount = doc.layers.size,
                    onSelectTool = { viewModel.selectTool(it) },
                    onOpenLayers = { viewModel.setShowLayersSheet(true) }
                )
            }
        }

        // Loading overlay
        if (state.isBusy) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0x66000000)),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            strokeWidth = 2.5.dp,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.width(12.dp))
                        Text("Processing…", style = MaterialTheme.typography.titleSmall)
                    }
                }
            }
        }

        // Compact Layers Modal Bottom Sheet
        if (!isExpanded && state.showLayersSheet) {
            val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            ModalBottomSheet(
                onDismissRequest = { viewModel.setShowLayersSheet(false) },
                sheetState = sheetState,
                containerColor = MaterialTheme.colorScheme.surface
            ) {
                LayersPanel(
                    document = doc,
                    renderRevision = state.renderRevision,
                    onSelectLayer = { viewModel.selectLayer(it) },
                    onToggleVisibility = { viewModel.toggleLayerVisibility(it) },
                    onToggleLock = { viewModel.toggleLayerLock(it) },
                    onMoveUp = { viewModel.moveLayerUp(it) },
                    onMoveDown = { viewModel.moveLayerDown(it) },
                    onDuplicate = { viewModel.duplicateLayer(it) },
                    onDelete = { viewModel.deleteLayer(it) },
                    onOpacityChange = { id, op -> viewModel.updateLayerOpacity(id, op) },
                    onOpacityFinish = { viewModel.captureUndoCheckpoint() },
                    onBlendModeChange = { id, bm -> viewModel.updateLayerBlendMode(id, bm) },
                    onAddBlankLayer = { viewModel.addBlankRasterLayer() },
                    onAddPhotoLayer = {
                        viewModel.setShowLayersSheet(false)
                        onPickPhotoLayer()
                    },
                    onAddTextLayer = {
                        viewModel.setShowLayersSheet(false)
                        viewModel.addTextLayer()
                    },
                    onAddShapeLayer = {
                        viewModel.setShowLayersSheet(false)
                        viewModel.addShapeLayer()
                    },
                    onMergeDown = { viewModel.mergeActiveDown() },
                    onFlatten = { viewModel.flattenAllLayers() },
                    onRasterize = { viewModel.rasterizeActiveLayer() },
                    onRemoveBackground = {
                        viewModel.setShowLayersSheet(false)
                        viewModel.removeBackgroundFromActiveLayer()
                    },
                    onUpdateEffects = { rec, fn -> viewModel.updateActiveEffects(rec, fn) },
                    onResetEffects = { viewModel.resetActiveEffects() },
                    onOpenColorPicker = { viewModel.openColorPicker(it) },
                    onCaptureUndo = { viewModel.captureUndoCheckpoint() },
                    modifier = Modifier
                        .height(480.dp)
                        .navigationBarsPadding()
                )
            }
        }

        if (showRenameDialog) {
            var nameDraft by remember(doc.title) { mutableStateOf(doc.title) }
            WordCraftModalDialog(
                onDismissRequest = { showRenameDialog = false }
            ) {
                WordCraftDialogLayout(
                    title = { Text("Rename Project", style = MaterialTheme.typography.headlineSmall) },
                    text = {
                        WordCraftOutlinedTextField(
                            value = nameDraft,
                            onValueChange = { nameDraft = it },
                            fieldId = "rename_project_input",
                            label = { Text("Project Name") },
                            singleLine = true,
                            autoFocusKeyboard = true,
                            onEnter = {
                                viewModel.renameDocument(nameDraft)
                                showRenameDialog = false
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                    },
                    confirmButton = {
                        Button(onClick = {
                            viewModel.renameDocument(nameDraft)
                            showRenameDialog = false
                        }) {
                            Text("Rename")
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { showRenameDialog = false }) {
                            Text("Cancel")
                        }
                    }
                )
            }
        }
    }
}

private fun EditorTool.icon(): ImageVector = when (this) {
    EditorTool.MOVE -> Icons.Outlined.OpenWith
    EditorTool.SCALE -> Icons.Outlined.OpenInFull
    EditorTool.ROTATE -> Icons.Outlined.RotateRight
    EditorTool.HAND -> Icons.Outlined.PanTool
    EditorTool.SELECT -> Icons.Outlined.SelectAll
    EditorTool.BRUSH -> Icons.Outlined.Brush
    EditorTool.ERASER -> Icons.Outlined.CleaningServices
    EditorTool.FILL -> Icons.Outlined.FormatColorFill
    EditorTool.TEXT -> Icons.Outlined.Title
    EditorTool.SHAPE -> Icons.Outlined.Category
    EditorTool.EYEDROPPER -> Icons.Outlined.Colorize
    EditorTool.CROP -> Icons.Outlined.Crop
    EditorTool.CUTOUT -> Icons.Outlined.ContentCut
    EditorTool.ADJUST -> Icons.Outlined.AutoFixHigh
}

@Composable
private fun HorizontalToolBar(
    activeTool: EditorTool,
    layerCount: Int,
    onSelectTool: (EditorTool) -> Unit,
    onOpenLayers: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 4.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .height(68.dp)
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Scrollable tools
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                EditorTool.entries.forEach { tool ->
                    val selected = tool == activeTool
                    ToolButtonItem(
                        tool = tool,
                        selected = selected,
                        onClick = { onSelectTool(tool) }
                    )
                }
            }

            // Pinned Layers button with badge
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f))
                    .clickable(onClick = onOpenLayers)
                    .padding(horizontal = 10.dp, vertical = 8.dp)
                    .testTag("editor_layers_btn"),
                contentAlignment = Alignment.Center
            ) {
                BadgedBox(
                    badge = {
                        Badge(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ) {
                            Text("$layerCount")
                        }
                    }
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Layers,
                        contentDescription = stringResource(R.string.cd_layers),
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun VerticalToolRail(
    activeTool: EditorTool,
    onSelectTool: (EditorTool) -> Unit
) {
    Column(
        modifier = Modifier
            .width(68.dp)
            .fillMaxHeight()
            .background(MaterialTheme.colorScheme.surface)
            .verticalScroll(rememberScrollState())
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        EditorTool.entries.forEach { tool ->
            ToolButtonItem(
                tool = tool,
                selected = tool == activeTool,
                onClick = { onSelectTool(tool) }
            )
        }
    }
}

@Composable
private fun ToolButtonItem(
    tool: EditorTool,
    selected: Boolean,
    onClick: () -> Unit
) {
    val bg = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent
    val fg = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant

    Column(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .testTag("tool_btn_${tool.name.lowercase()}"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = tool.icon(),
            contentDescription = tool.label,
            tint = fg,
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = tool.label,
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            maxLines = 1
        )
    }
}
