package com.example.viewmodel

import android.app.Application
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AppDatabase
import com.example.data.ProjectEntity
import com.example.data.ProjectRepository
import com.example.engine.BackgroundRemover
import com.example.engine.CanvasCompositor
import com.example.engine.CutoutMode
import com.example.engine.FontChoice
import com.example.engine.TemplateFactory
import com.example.model.BrushSettings
import com.example.model.CropAspect
import com.example.model.CropRect
import com.example.model.DocumentState
import com.example.model.EditorFont
import com.example.model.EditorTool
import com.example.model.ExportFormat
import com.example.model.ExportScale
import com.example.model.LayerAdjustments
import com.example.model.LayerBlendMode
import com.example.model.LayerEffects
import com.example.model.LayerItem
import com.example.model.LayerType
import com.example.model.SelectionRegion
import com.example.model.SelectionShape
import com.example.model.ShapeType
import com.example.model.TextAlignMode
import com.example.model.ToolConfigState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

enum class ActiveScreen { HOME, EDITOR }

data class EditorUiState(
    val activeScreen: ActiveScreen = ActiveScreen.HOME,
    val document: DocumentState? = null,
    val activeTool: EditorTool = EditorTool.MOVE,
    val toolConfig: ToolConfigState = ToolConfigState(),
    val selection: SelectionRegion? = null,
    val cropRect: CropRect? = null,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val showLayersSheet: Boolean = false,
    val showExportDialog: Boolean = false,
    val showNewProjectDialog: Boolean = false,
    val showColorPickerFor: ColorTarget? = null,
    val editingTextLayerId: String? = null,
    val isBusy: Boolean = false,
    val isDirty: Boolean = false,
    val renderRevision: Int = 0,
    val snackbarMessage: String? = null,
    val lastSampledColor: Int? = null,
    val shareIntentEvent: Intent? = null,
    val cutoutBackupLayerIds: Set<String> = emptySet()
)

enum class ColorTarget {
    FOREGROUND,
    TEXT_LAYER,
    SHAPE_FILL,
    SHAPE_STROKE,
    FX_SHADOW,
    FX_BORDER
}

class EditorViewModel(application: Application) : AndroidViewModel(application) {

    private val database = AppDatabase.getInstance(application)
    private val repository = ProjectRepository(application, database.projectDao())

    val recentProjects: StateFlow<List<ProjectEntity>> = repository.recentProjects
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _uiState = MutableStateFlow(EditorUiState())
    val uiState: StateFlow<EditorUiState> = _uiState.asStateFlow()

    private val undoStack = ArrayDeque<DocumentState>()
    private val redoStack = ArrayDeque<DocumentState>()
    private val maxHistorySteps = 18

    // Non-destructive original bitmap cache for adjustable background removal per layer
    private val originalCutoutSources = mutableMapOf<String, Bitmap>()
    private val lastCutoutTapPoint = mutableMapOf<String, Pair<Int, Int>>()
    private var cutoutReapplyJob: Job? = null

    private fun cloneForHistory(doc: DocumentState): DocumentState {
        // Clone layer metadata and keep immutable snapshot of bitmaps only when copied before mutation
        return doc.copy(layers = doc.layers.toList())
    }

    private fun pushUndoSnapshot(doc: DocumentState) {
        if (undoStack.size >= maxHistorySteps) {
            undoStack.removeFirst()
        }
        undoStack.addLast(cloneForHistory(doc))
        redoStack.clear()
    }

    private fun commitDocumentChange(
        newDoc: DocumentState,
        recordUndo: Boolean = true,
        previousForUndo: DocumentState? = null
    ) {
        val prev = previousForUndo ?: _uiState.value.document
        if (recordUndo && prev != null) {
            pushUndoSnapshot(prev)
        }
        _uiState.update { state ->
            state.copy(
                document = newDoc,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty(),
                isDirty = true,
                renderRevision = state.renderRevision + 1
            )
        }
    }

    fun undo() {
        val current = _uiState.value.document ?: return
        if (undoStack.isEmpty()) return
        val previous = undoStack.removeLast()
        redoStack.addLast(cloneForHistory(current))
        _uiState.update {
            it.copy(
                document = previous,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty(),
                isDirty = true,
                renderRevision = it.renderRevision + 1,
                snackbarMessage = "Undid last action"
            )
        }
    }

    fun redo() {
        val current = _uiState.value.document ?: return
        if (redoStack.isEmpty()) return
        val next = redoStack.removeLast()
        undoStack.addLast(cloneForHistory(current))
        _uiState.update {
            it.copy(
                document = next,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty(),
                isDirty = true,
                renderRevision = it.renderRevision + 1,
                snackbarMessage = "Redid action"
            )
        }
    }

    private fun clearHistory() {
        undoStack.clear()
        redoStack.clear()
        originalCutoutSources.clear()
        lastCutoutTapPoint.clear()
        cutoutReapplyJob?.cancel()
        _uiState.update { it.copy(cutoutBackupLayerIds = emptySet()) }
    }

    // --- Navigation & Dialogs ---

    fun navigateHome() {
        _uiState.update {
            it.copy(
                activeScreen = ActiveScreen.HOME,
                showLayersSheet = false,
                selection = null,
                cropRect = null
            )
        }
    }

    fun setShowNewProjectDialog(show: Boolean) {
        _uiState.update { it.copy(showNewProjectDialog = show) }
    }

    fun setShowLayersSheet(show: Boolean) {
        _uiState.update { it.copy(showLayersSheet = show) }
    }

    fun setShowExportDialog(show: Boolean) {
        _uiState.update { it.copy(showExportDialog = show) }
    }

    fun openColorPicker(target: ColorTarget?) {
        _uiState.update { it.copy(showColorPickerFor = target) }
    }

    fun setEditingTextLayer(layerId: String?) {
        _uiState.update { it.copy(editingTextLayerId = layerId) }
    }

    fun consumeSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    fun consumeShareIntent() {
        _uiState.update { it.copy(shareIntentEvent = null) }
    }

    fun showMessage(msg: String) {
        _uiState.update { it.copy(snackbarMessage = msg) }
    }

    // --- Document Creation / Loading / Saving ---

    fun createNewProject(title: String, width: Int, height: Int, backgroundColor: Int) {
        val safeW = width.coerceIn(128, 2400)
        val safeH = height.coerceIn(128, 2400)
        val bmp = CanvasCompositor.solidBitmap(safeW, safeH, backgroundColor)
        val bgLayer = LayerItem(
            name = if (Color.alpha(backgroundColor) == 0) "Layer 1" else "Background",
            type = LayerType.RASTER,
            bitmap = bmp
        )
        val doc = DocumentState(
            title = title.ifBlank { "Untitled" },
            width = safeW,
            height = safeH,
            layers = listOf(bgLayer),
            activeLayerId = bgLayer.id
        )
        clearHistory()
        _uiState.update {
            it.copy(
                activeScreen = ActiveScreen.EDITOR,
                document = doc,
                activeTool = EditorTool.MOVE,
                selection = null,
                cropRect = null,
                showNewProjectDialog = false,
                canUndo = false,
                canRedo = false,
                isDirty = false,
                renderRevision = it.renderRevision + 1
            )
        }
    }

    fun openTemplate(templateId: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val doc = withContext(Dispatchers.IO) {
                TemplateFactory.createFromTemplate(getApplication(), templateId)
            }
            clearHistory()
            _uiState.update {
                it.copy(
                    isBusy = false,
                    activeScreen = ActiveScreen.EDITOR,
                    document = doc,
                    activeTool = EditorTool.MOVE,
                    selection = null,
                    cropRect = null,
                    canUndo = false,
                    canRedo = false,
                    isDirty = false,
                    renderRevision = it.renderRevision + 1
                )
            }
        }
    }

    fun openPhotoAsProject(uri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val bmp = withContext(Dispatchers.IO) {
                CanvasCompositor.decodeScaledBitmapFromUri(getApplication(), uri, maxDimension = 1600)
            }
            if (bmp == null) {
                _uiState.update { it.copy(isBusy = false, snackbarMessage = "Could not load selected image") }
                return@launch
            }
            val bgLayer = LayerItem(
                name = "Photo Layer",
                type = LayerType.RASTER,
                bitmap = bmp
            )
            val doc = DocumentState(
                title = "Photo Edit",
                width = bmp.width,
                height = bmp.height,
                layers = listOf(bgLayer),
                activeLayerId = bgLayer.id
            )
            clearHistory()
            _uiState.update {
                it.copy(
                    isBusy = false,
                    activeScreen = ActiveScreen.EDITOR,
                    document = doc,
                    activeTool = EditorTool.ADJUST,
                    selection = null,
                    cropRect = null,
                    canUndo = false,
                    canRedo = false,
                    isDirty = false,
                    renderRevision = it.renderRevision + 1
                )
            }
        }
    }

    fun importPhotoAsLayer(uri: Uri) {
        val doc = _uiState.value.document ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val bmp = withContext(Dispatchers.IO) {
                CanvasCompositor.decodeScaledBitmapFromUri(getApplication(), uri, maxDimension = maxOf(doc.width, doc.height))
            }
            if (bmp == null) {
                _uiState.update { it.copy(isBusy = false, snackbarMessage = "Could not import photo layer") }
                return@launch
            }
            // Scale bitmap to fit nicely inside doc if larger
            val fitScale = minOf(
                doc.width.toFloat() / bmp.width.toFloat(),
                doc.height.toFloat() / bmp.height.toFloat(),
                1f
            )
            val newLayer = LayerItem(
                name = "Image ${doc.layers.size + 1}",
                type = LayerType.RASTER,
                bitmap = bmp,
                scale = fitScale
            )
            val updatedDoc = doc.copy(
                layers = doc.layers + newLayer,
                activeLayerId = newLayer.id
            )
            _uiState.update { it.copy(isBusy = false) }
            commitDocumentChange(updatedDoc, previousForUndo = doc)
            showMessage("Imported photo as new layer")
        }
    }

    fun openSavedProject(projectId: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val doc = repository.loadProject(projectId)
            if (doc == null) {
                _uiState.update { it.copy(isBusy = false, snackbarMessage = "Could not open saved project") }
                return@launch
            }
            clearHistory()
            _uiState.update {
                it.copy(
                    isBusy = false,
                    activeScreen = ActiveScreen.EDITOR,
                    document = doc,
                    activeTool = EditorTool.MOVE,
                    selection = null,
                    cropRect = null,
                    canUndo = false,
                    canRedo = false,
                    isDirty = false,
                    renderRevision = it.renderRevision + 1
                )
            }
        }
    }

    fun saveCurrentProject() {
        val doc = _uiState.value.document ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            repository.saveProject(doc)
            _uiState.update {
                it.copy(
                    isBusy = false,
                    isDirty = false,
                    snackbarMessage = "Saved \"${doc.title}\""
                )
            }
        }
    }

    fun deleteSavedProject(projectId: String) {
        viewModelScope.launch {
            repository.deleteProject(projectId)
            showMessage("Project deleted")
        }
    }

    fun renameDocument(newTitle: String) {
        val doc = _uiState.value.document ?: return
        val cleaned = newTitle.trim().ifBlank { return }
        if (cleaned == doc.title) return
        commitDocumentChange(doc.copy(title = cleaned))
    }

    // --- Tool Selection & Config ---

    fun selectTool(tool: EditorTool) {
        val doc = _uiState.value.document
        val cropRect = if (tool == EditorTool.CROP && doc != null) {
            CropRect(0f, 0f, doc.width.toFloat(), doc.height.toFloat())
        } else {
            null
        }
        _uiState.update {
            it.copy(
                activeTool = tool,
                cropRect = cropRect
            )
        }
    }

    fun updateBrushSettings(transform: (BrushSettings) -> BrushSettings) {
        _uiState.update { state ->
            state.copy(toolConfig = state.toolConfig.copy(brush = transform(state.toolConfig.brush)))
        }
    }

    fun updateEraserSettings(transform: (BrushSettings) -> BrushSettings) {
        _uiState.update { state ->
            state.copy(toolConfig = state.toolConfig.copy(eraser = transform(state.toolConfig.eraser)))
        }
    }

    fun updateFillTolerance(tolerance: Int) {
        _uiState.update { state ->
            state.copy(toolConfig = state.toolConfig.copy(fillTolerance = tolerance.coerceIn(0, 150)))
        }
    }

    fun setSelectionShape(shape: SelectionShape) {
        _uiState.update { state ->
            state.copy(toolConfig = state.toolConfig.copy(selectionShape = shape))
        }
    }

    fun setShapeType(shapeType: ShapeType) {
        _uiState.update { state ->
            state.copy(toolConfig = state.toolConfig.copy(activeShapeType = shapeType))
        }
        val doc = _uiState.value.document ?: return
        val active = doc.activeLayer ?: return
        if (active.type == LayerType.SHAPE && !active.locked) {
            updateActiveLayer { it.copy(shapeType = shapeType) }
        }
    }

    fun setShapeFilled(filled: Boolean) {
        _uiState.update { state ->
            state.copy(toolConfig = state.toolConfig.copy(shapeFilled = filled))
        }
        val doc = _uiState.value.document ?: return
        val active = doc.activeLayer ?: return
        if (active.type == LayerType.SHAPE && !active.locked) {
            updateActiveLayer { it.copy(shapeFilled = filled) }
        }
    }

    fun setShapeStroked(stroked: Boolean) {
        _uiState.update { state ->
            state.copy(toolConfig = state.toolConfig.copy(shapeStroked = stroked))
        }
        val doc = _uiState.value.document ?: return
        val active = doc.activeLayer ?: return
        if (active.type == LayerType.SHAPE && !active.locked) {
            updateActiveLayer { it.copy(shapeStroked = stroked) }
        }
    }

    fun setShapeStrokeWidth(width: Float) {
        _uiState.update { state ->
            state.copy(toolConfig = state.toolConfig.copy(shapeStrokeWidth = width.coerceIn(1f, 48f)))
        }
        val doc = _uiState.value.document ?: return
        val active = doc.activeLayer ?: return
        if (active.type == LayerType.SHAPE && !active.locked) {
            updateActiveLayer(recordUndo = false) { it.copy(shapeStrokeWidth = width.coerceIn(1f, 48f)) }
        }
    }

    fun applyPickedColor(target: ColorTarget, color: Int) {
        _uiState.update { state ->
            val recents = (listOf(color) + state.toolConfig.recentColors.filter { it != color }).take(10)
            state.copy(
                toolConfig = state.toolConfig.copy(
                    foregroundColor = if (target == ColorTarget.FOREGROUND) color else state.toolConfig.foregroundColor,
                    recentColors = recents
                ),
                showColorPickerFor = null
            )
        }
        when (target) {
            ColorTarget.FOREGROUND -> Unit
            ColorTarget.TEXT_LAYER -> updateActiveLayer { it.copy(textColor = color) }
            ColorTarget.SHAPE_FILL -> updateActiveLayer { it.copy(shapeFillColor = color, shapeFilled = true) }
            ColorTarget.SHAPE_STROKE -> updateActiveLayer { it.copy(shapeStrokeColor = color, shapeStroked = true) }
            ColorTarget.FX_SHADOW -> updateActiveEffects(recordUndo = true) { it.copy(shadowColor = color, shadowEnabled = true) }
            ColorTarget.FX_BORDER -> updateActiveEffects(recordUndo = true) { it.copy(borderColor = color, borderEnabled = true) }
        }
    }

    fun sampleColorAt(docX: Float, docY: Float) {
        val doc = _uiState.value.document ?: return
        val sampled = CanvasCompositor.pickColorFromDocument(doc, docX, docY)
        _uiState.update { state ->
            val recents = (listOf(sampled) + state.toolConfig.recentColors.filter { it != sampled }).take(10)
            state.copy(
                lastSampledColor = sampled,
                toolConfig = state.toolConfig.copy(foregroundColor = sampled, recentColors = recents),
                snackbarMessage = "Sampled ${String.format("#%06X", 0xFFFFFF and sampled)}"
            )
        }
    }

    // --- Layer Operations ---

    fun selectLayer(layerId: String) {
        val doc = _uiState.value.document ?: return
        if (doc.activeLayerId == layerId) return
        _uiState.update { it.copy(document = doc.copy(activeLayerId = layerId)) }
    }

    fun addBlankRasterLayer() {
        val doc = _uiState.value.document ?: return
        val bmp = Bitmap.createBitmap(doc.width, doc.height, Bitmap.Config.ARGB_8888)
        val layer = LayerItem(
            name = "Layer ${doc.layers.size + 1}",
            type = LayerType.RASTER,
            bitmap = bmp
        )
        commitDocumentChange(doc.copy(layers = doc.layers + layer, activeLayerId = layer.id))
        showMessage("Added raster layer")
    }

    fun addTextLayer(initialText: String = "New Text") {
        val doc = _uiState.value.document ?: return
        val color = _uiState.value.toolConfig.foregroundColor
        val layer = LayerItem(
            name = initialText.take(18).ifBlank { "Text" },
            type = LayerType.TEXT,
            text = initialText,
            textSize = (minOf(doc.width, doc.height) * 0.085f).coerceIn(36f, 128f),
            textColor = color
        )
        commitDocumentChange(doc.copy(layers = doc.layers + layer, activeLayerId = layer.id))
        _uiState.update {
            it.copy(activeTool = EditorTool.TEXT, editingTextLayerId = layer.id)
        }
    }

    fun addShapeLayer(shapeType: ShapeType = _uiState.value.toolConfig.activeShapeType) {
        val doc = _uiState.value.document ?: return
        val cfg = _uiState.value.toolConfig
        val baseSize = (minOf(doc.width, doc.height) * 0.34f).coerceIn(140f, 520f)
        val layer = LayerItem(
            name = "${shapeType.label} Layer",
            type = LayerType.SHAPE,
            shapeType = shapeType,
            shapeWidth = baseSize,
            shapeHeight = if (shapeType == ShapeType.CIRCLE || shapeType == ShapeType.STAR) baseSize else baseSize * 0.68f,
            shapeFillColor = cfg.foregroundColor,
            shapeStrokeColor = Color.WHITE,
            shapeStrokeWidth = cfg.shapeStrokeWidth,
            shapeFilled = cfg.shapeFilled,
            shapeStroked = cfg.shapeStroked || shapeType == ShapeType.LINE || shapeType == ShapeType.ARROW
        )
        commitDocumentChange(doc.copy(layers = doc.layers + layer, activeLayerId = layer.id))
        _uiState.update { it.copy(activeTool = EditorTool.MOVE) }
    }

    fun duplicateLayer(layerId: String) {
        val doc = _uiState.value.document ?: return
        val idx = doc.layers.indexOfFirst { it.id == layerId }
        if (idx == -1) return
        val src = doc.layers[idx]
        val dupBitmap = src.bitmap?.takeIf { !it.isRecycled }?.copy(Bitmap.Config.ARGB_8888, true)
        val dup = src.copy(
            id = java.util.UUID.randomUUID().toString(),
            name = "${src.name} copy",
            bitmap = dupBitmap,
            offsetX = src.offsetX + 24f,
            offsetY = src.offsetY + 24f
        )
        val newList = doc.layers.toMutableList().apply { add(idx + 1, dup) }
        commitDocumentChange(doc.copy(layers = newList, activeLayerId = dup.id))
    }

    fun deleteLayer(layerId: String) {
        val doc = _uiState.value.document ?: return
        if (doc.layers.size <= 1) {
            showMessage("Cannot delete the last layer")
            return
        }
        val idx = doc.layers.indexOfFirst { it.id == layerId }
        if (idx == -1) return
        val newList = doc.layers.toMutableList().apply { removeAt(idx) }
        val newActive = if (doc.activeLayerId == layerId) {
            newList.getOrNull((idx - 1).coerceAtLeast(0))?.id
        } else doc.activeLayerId
        commitDocumentChange(doc.copy(layers = newList, activeLayerId = newActive))
    }

    fun moveLayerUp(layerId: String) {
        val doc = _uiState.value.document ?: return
        val idx = doc.layers.indexOfFirst { it.id == layerId }
        if (idx == -1 || idx >= doc.layers.lastIndex) return
        val list = doc.layers.toMutableList()
        val item = list.removeAt(idx)
        list.add(idx + 1, item)
        commitDocumentChange(doc.copy(layers = list))
    }

    fun moveLayerDown(layerId: String) {
        val doc = _uiState.value.document ?: return
        val idx = doc.layers.indexOfFirst { it.id == layerId }
        if (idx <= 0) return
        val list = doc.layers.toMutableList()
        val item = list.removeAt(idx)
        list.add(idx - 1, item)
        commitDocumentChange(doc.copy(layers = list))
    }

    fun toggleLayerVisibility(layerId: String) {
        val doc = _uiState.value.document ?: return
        val newList = doc.layers.map {
            if (it.id == layerId) it.copy(visible = !it.visible) else it
        }
        commitDocumentChange(doc.copy(layers = newList))
    }

    fun toggleLayerLock(layerId: String) {
        val doc = _uiState.value.document ?: return
        val newList = doc.layers.map {
            if (it.id == layerId) it.copy(locked = !it.locked) else it
        }
        commitDocumentChange(doc.copy(layers = newList), recordUndo = false)
    }

    fun updateLayerOpacity(layerId: String, opacity: Float, recordUndo: Boolean = false) {
        val doc = _uiState.value.document ?: return
        val newList = doc.layers.map {
            if (it.id == layerId) it.copy(opacity = opacity.coerceIn(0f, 1f)) else it
        }
        commitDocumentChange(doc.copy(layers = newList), recordUndo = recordUndo)
    }

    fun captureUndoCheckpoint() {
        val doc = _uiState.value.document ?: return
        pushUndoSnapshot(doc)
        _uiState.update { it.copy(canUndo = undoStack.isNotEmpty(), canRedo = redoStack.isNotEmpty()) }
    }

    fun updateLayerBlendMode(layerId: String, mode: LayerBlendMode) {
        val doc = _uiState.value.document ?: return
        val newList = doc.layers.map {
            if (it.id == layerId) it.copy(blendMode = mode) else it
        }
        commitDocumentChange(doc.copy(layers = newList))
    }

    fun rasterizeActiveLayer() {
        val doc = _uiState.value.document ?: return
        val active = doc.activeLayer ?: return
        if (active.type == LayerType.RASTER) return
        val rasterized = CanvasCompositor.rasterizeLayer(active, doc.width, doc.height)
        val newList = doc.layers.map { if (it.id == active.id) rasterized else it }
        commitDocumentChange(doc.copy(layers = newList))
        showMessage("Rasterized \"${active.name}\"")
    }

    fun mergeActiveDown() {
        val doc = _uiState.value.document ?: return
        val idx = doc.layers.indexOfFirst { it.id == doc.activeLayerId }
        if (idx <= 0) {
            showMessage("No layer below to merge with")
            return
        }
        val lower = doc.layers[idx - 1]
        val upper = doc.layers[idx]
        val mergedBmp = Bitmap.createBitmap(doc.width, doc.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(mergedBmp)
        CanvasCompositor.renderLayer(canvas, lower, doc.width, doc.height)
        CanvasCompositor.renderLayer(canvas, upper, doc.width, doc.height)
        val mergedLayer = LayerItem(
            name = lower.name,
            type = LayerType.RASTER,
            bitmap = mergedBmp
        )
        val list = doc.layers.toMutableList()
        list[idx - 1] = mergedLayer
        list.removeAt(idx)
        commitDocumentChange(doc.copy(layers = list, activeLayerId = mergedLayer.id))
        showMessage("Merged layers")
    }

    fun flattenAllLayers() {
        val doc = _uiState.value.document ?: return
        if (doc.layers.size <= 1) return
        val flatBmp = CanvasCompositor.flattenDocument(doc, scale = 1f, backgroundColor = Color.TRANSPARENT)
        val flatLayer = LayerItem(
            name = "Flattened",
            type = LayerType.RASTER,
            bitmap = flatBmp
        )
        commitDocumentChange(doc.copy(layers = listOf(flatLayer), activeLayerId = flatLayer.id))
        showMessage("Image flattened")
    }

    fun updateActiveLayer(recordUndo: Boolean = true, transform: (LayerItem) -> LayerItem) {
        val doc = _uiState.value.document ?: return
        val activeId = doc.activeLayerId ?: return
        val newList = doc.layers.map {
            if (it.id == activeId) transform(it) else it
        }
        commitDocumentChange(doc.copy(layers = newList), recordUndo = recordUndo)
    }

    fun updateTextLayer(
        layerId: String,
        text: String,
        textSize: Float,
        color: Int,
        bold: Boolean,
        italic: Boolean,
        align: TextAlignMode,
        shadow: Boolean,
        font: EditorFont,
        customFontPath: String? = null,
        customFontLabel: String? = null
    ) {
        val doc = _uiState.value.document ?: return
        val newList = doc.layers.map {
            if (it.id == layerId) {
                it.copy(
                    name = text.lines().firstOrNull()?.take(18)?.ifBlank { "Text" } ?: "Text",
                    text = text,
                    textSize = textSize.coerceIn(16f, 320f),
                    textColor = color,
                    textBold = bold,
                    textItalic = italic,
                    textAlign = align,
                    textShadow = shadow,
                    textFont = font,
                    customFontPath = customFontPath,
                    customFontLabel = customFontLabel
                )
            } else it
        }
        commitDocumentChange(doc.copy(layers = newList))
        _uiState.update { it.copy(editingTextLayerId = null) }
    }

    fun setActiveTextFont(choice: FontChoice) {
        val active = _uiState.value.document?.activeLayer ?: return
        if (active.type != LayerType.TEXT || active.locked) return
        updateActiveLayer(recordUndo = true) {
            it.copy(
                textFont = choice.bundledFont ?: it.textFont,
                customFontPath = choice.deviceFontPath,
                customFontLabel = if (choice.isDeviceFont) choice.label else null
            )
        }
    }

    fun updateActiveAdjustments(adjustments: LayerAdjustments, recordUndo: Boolean = false) {
        updateActiveLayer(recordUndo = recordUndo) { it.copy(adjustments = adjustments) }
    }

    fun resetActiveAdjustments() {
        updateActiveLayer(recordUndo = true) { it.copy(adjustments = LayerAdjustments()) }
    }

    fun updateActiveEffects(recordUndo: Boolean = false, transform: (LayerEffects) -> LayerEffects) {
        updateActiveLayer(recordUndo = recordUndo) { it.copy(effects = transform(it.effects)) }
    }

    fun resetActiveEffects() {
        updateActiveLayer(recordUndo = true) { it.copy(effects = LayerEffects()) }
    }

    // --- Transform Helpers ---

    fun moveActiveLayer(dx: Float, dy: Float, recordUndo: Boolean = false) {
        val doc = _uiState.value.document ?: return
        val active = doc.activeLayer ?: return
        if (active.locked) return
        updateActiveLayer(recordUndo = recordUndo) {
            it.copy(offsetX = it.offsetX + dx, offsetY = it.offsetY + dy)
        }
    }

    fun centerActiveLayer() {
        val active = _uiState.value.document?.activeLayer ?: return
        if (active.locked) return
        updateActiveLayer(recordUndo = true) { it.copy(offsetX = 0f, offsetY = 0f) }
    }

    fun flipActiveLayerHorizontal() {
        val active = _uiState.value.document?.activeLayer ?: return
        if (active.locked) return
        updateActiveLayer(recordUndo = true) { it.copy(flipX = !it.flipX) }
    }

    fun flipActiveLayerVertical() {
        val active = _uiState.value.document?.activeLayer ?: return
        if (active.locked) return
        updateActiveLayer(recordUndo = true) { it.copy(flipY = !it.flipY) }
    }

    fun rotateActiveLayer90() {
        val active = _uiState.value.document?.activeLayer ?: return
        if (active.locked) return
        updateActiveLayer(recordUndo = true) { it.copy(rotationDeg = (it.rotationDeg + 90f) % 360f) }
    }

    fun scaleActiveLayer(scale: Float, recordUndo: Boolean = false) {
        val active = _uiState.value.document?.activeLayer ?: return
        if (active.locked) return
        updateActiveLayer(recordUndo = recordUndo) { it.copy(scale = scale.coerceIn(0.1f, 5f)) }
    }

    fun resetActiveLayerScale() {
        val active = _uiState.value.document?.activeLayer ?: return
        if (active.locked) return
        updateActiveLayer(recordUndo = true) { it.copy(scale = 1f) }
    }

    fun fitActiveLayerToCanvas(fill: Boolean) {
        val doc = _uiState.value.document ?: return
        val active = doc.activeLayer ?: return
        if (active.locked) return
        val (halfW, halfH) = CanvasCompositor.getLayerUnscaledHalfSize(active, doc.width, doc.height)
        val layerW = (halfW * 2f).coerceAtLeast(1f)
        val layerH = (halfH * 2f).coerceAtLeast(1f)
        val sx = doc.width.toFloat() / layerW
        val sy = doc.height.toFloat() / layerH
        val targetScale = (if (fill) max(sx, sy) else min(sx, sy)).coerceIn(0.1f, 5f)
        updateActiveLayer(recordUndo = true) {
            it.copy(scale = targetScale, offsetX = 0f, offsetY = 0f)
        }
    }

    fun rotateActiveLayer(deg: Float, recordUndo: Boolean = false) {
        val active = _uiState.value.document?.activeLayer ?: return
        if (active.locked) return
        val normalized = ((deg + 180f) % 360f + 360f) % 360f - 180f
        updateActiveLayer(recordUndo = recordUndo) { it.copy(rotationDeg = normalized) }
    }

    fun resetActiveLayerRotation() {
        val active = _uiState.value.document?.activeLayer ?: return
        if (active.locked) return
        updateActiveLayer(recordUndo = true) { it.copy(rotationDeg = 0f) }
    }

    // --- Drawing (Brush / Eraser / Flood Fill) ---

    private fun ensureEditableRasterLayer(doc: DocumentState): Pair<DocumentState, LayerItem> {
        val active = doc.activeLayer
        if (active != null && active.type == LayerType.RASTER && !active.locked && active.bitmap != null) {
            return doc to active
        }
        // Automatically create a fresh raster paint layer above active layer so users can paint immediately
        val bmp = Bitmap.createBitmap(doc.width, doc.height, Bitmap.Config.ARGB_8888)
        val paintLayer = LayerItem(
            name = "Paint ${doc.layers.size + 1}",
            type = LayerType.RASTER,
            bitmap = bmp
        )
        val newDoc = doc.copy(layers = doc.layers + paintLayer, activeLayerId = paintLayer.id)
        return newDoc to paintLayer
    }

    fun commitStroke(docPoints: List<Pair<Float, Float>>, isEraser: Boolean) {
        if (docPoints.isEmpty()) return
        val originalDoc = _uiState.value.document ?: return
        val (workingDoc, targetLayer) = ensureEditableRasterLayer(originalDoc)
        val srcBmp = targetLayer.bitmap ?: return

        val nextBmp = srcBmp.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(nextBmp)
        CanvasCompositor.clipCanvasToSelection(canvas, _uiState.value.selection)

        // Transform doc points into layer's local bitmap space
        val cx = workingDoc.width / 2f + targetLayer.offsetX
        val cy = workingDoc.height / 2f + targetLayer.offsetY
        val invScale = 1f / targetLayer.scale.coerceAtLeast(0.05f)
        val rad = Math.toRadians(-targetLayer.rotationDeg.toDouble())
        val cosA = kotlin.math.cos(rad).toFloat()
        val sinA = kotlin.math.sin(rad).toFloat()

        fun toLocal(px: Float, py: Float): Pair<Float, Float> {
            val dx = px - cx
            val dy = py - cy
            val rx = dx * cosA - dy * sinA
            val ry = dx * sinA + dy * cosA
            val fx = if (targetLayer.flipX) -rx else rx
            val fy = if (targetLayer.flipY) -ry else ry
            return (fx * invScale + nextBmp.width / 2f) to (fy * invScale + nextBmp.height / 2f)
        }

        val cfg = _uiState.value.toolConfig
        val settings = if (isEraser) cfg.eraser else cfg.brush
        val paint = CanvasCompositor.buildStrokePaint(
            color = cfg.foregroundColor,
            size = settings.size * invScale,
            hardness = settings.hardness,
            opacity = settings.opacity,
            isEraser = isEraser
        )

        val localPts = docPoints.map { toLocal(it.first, it.second) }
        if (localPts.size == 1) {
            paint.style = Paint.Style.FILL
            canvas.drawCircle(localPts[0].first, localPts[0].second, (settings.size * invScale) / 2f, paint)
        } else {
            val path = Path()
            path.moveTo(localPts[0].first, localPts[0].second)
            for (i in 1 until localPts.size) {
                val prev = localPts[i - 1]
                val curr = localPts[i]
                val midX = (prev.first + curr.first) / 2f
                val midY = (prev.second + curr.second) / 2f
                path.quadTo(prev.first, prev.second, midX, midY)
            }
            path.lineTo(localPts.last().first, localPts.last().second)
            canvas.drawPath(path, paint)
        }

        val updatedLayers = workingDoc.layers.map {
            if (it.id == targetLayer.id) it.cloneWithBitmap(nextBmp) else it
        }
        val finalDoc = workingDoc.copy(layers = updatedLayers, activeLayerId = targetLayer.id)
        commitDocumentChange(finalDoc, recordUndo = true, previousForUndo = originalDoc)
    }

    fun applyFloodFill(docX: Float, docY: Float) {
        val originalDoc = _uiState.value.document ?: return
        val active = originalDoc.activeLayer
        if (active != null && active.locked) {
            showMessage("Unlock the layer before filling")
            return
        }
        val sel = _uiState.value.selection
        val fillColor = _uiState.value.toolConfig.foregroundColor
        val tolerance = _uiState.value.toolConfig.fillTolerance

        if (sel != null && sel.isValid) {
            fillSelectionWithColor(fillColor)
            return
        }

        val (workingDoc, targetLayer) = ensureEditableRasterLayer(originalDoc)
        val srcBmp = targetLayer.bitmap ?: return
        val lx = (docX - (workingDoc.width / 2f + targetLayer.offsetX) + srcBmp.width / 2f).toInt()
        val ly = (docY - (workingDoc.height / 2f + targetLayer.offsetY) + srcBmp.height / 2f).toInt()

        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val filled = withContext(Dispatchers.Default) {
                CanvasCompositor.floodFillBitmap(srcBmp, lx, ly, fillColor, tolerance)
            }
            val updatedLayers = workingDoc.layers.map {
                if (it.id == targetLayer.id) it.cloneWithBitmap(filled) else it
            }
            _uiState.update { it.copy(isBusy = false) }
            commitDocumentChange(
                workingDoc.copy(layers = updatedLayers, activeLayerId = targetLayer.id),
                recordUndo = true,
                previousForUndo = originalDoc
            )
        }
    }

    // --- Selection Actions ---

    fun setSelection(region: SelectionRegion?) {
        _uiState.update { it.copy(selection = region) }
    }

    fun clearSelection() {
        _uiState.update { it.copy(selection = null) }
    }

    fun invertSelection() {
        val sel = _uiState.value.selection ?: return
        _uiState.update { it.copy(selection = sel.copy(inverted = !sel.inverted)) }
    }

    fun fillSelectionWithColor(color: Int = _uiState.value.toolConfig.foregroundColor) {
        val doc = _uiState.value.document ?: return
        val sel = _uiState.value.selection ?: return
        val (workingDoc, targetLayer) = ensureEditableRasterLayer(doc)
        val srcBmp = targetLayer.bitmap ?: return
        val nextBmp = srcBmp.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(nextBmp)
        canvas.save()
        CanvasCompositor.clipCanvasToSelection(canvas, sel)
        canvas.drawColor(color)
        canvas.restore()
        val updatedLayers = workingDoc.layers.map {
            if (it.id == targetLayer.id) it.cloneWithBitmap(nextBmp) else it
        }
        commitDocumentChange(
            workingDoc.copy(layers = updatedLayers, activeLayerId = targetLayer.id),
            recordUndo = true,
            previousForUndo = doc
        )
        showMessage("Filled selection")
    }

    fun deleteInsideSelection() {
        val doc = _uiState.value.document ?: return
        val sel = _uiState.value.selection ?: return
        val active = doc.activeLayer ?: return
        if (active.locked) {
            showMessage("Unlock the layer first")
            return
        }
        val target = if (active.type == LayerType.RASTER) active else CanvasCompositor.rasterizeLayer(active, doc.width, doc.height)
        val srcBmp = target.bitmap ?: return
        val nextBmp = srcBmp.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(nextBmp)
        canvas.save()
        CanvasCompositor.clipCanvasToSelection(canvas, sel)
        val clearPaint = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR) }
        canvas.drawRect(0f, 0f, nextBmp.width.toFloat(), nextBmp.height.toFloat(), clearPaint)
        canvas.restore()
        val updatedLayers = doc.layers.map {
            if (it.id == active.id) target.cloneWithBitmap(nextBmp) else it
        }
        commitDocumentChange(doc.copy(layers = updatedLayers))
        showMessage("Cleared selection area")
    }

    fun cropToSelection() {
        val sel = _uiState.value.selection ?: return
        if (!sel.isValid || sel.inverted) {
            showMessage("Use a non-inverted selection to crop")
            return
        }
        applyCrop(CropRect(sel.left, sel.top, sel.right, sel.bottom))
        clearSelection()
    }

    // --- Crop Actions ---

    fun updateCropRect(rect: CropRect) {
        _uiState.update { it.copy(cropRect = rect) }
    }

    fun setCropAspect(aspect: CropAspect) {
        val doc = _uiState.value.document ?: return
        val docW = doc.width.toFloat()
        val docH = doc.height.toFloat()
        val rect = if (aspect.ratio == null) {
            CropRect(0f, 0f, docW, docH)
        } else {
            val targetRatio = aspect.ratio
            val docRatio = docW / docH
            if (docRatio > targetRatio) {
                val cw = docH * targetRatio
                val left = (docW - cw) / 2f
                CropRect(left, 0f, left + cw, docH)
            } else {
                val ch = docW / targetRatio
                val top = (docH - ch) / 2f
                CropRect(0f, top, docW, top + ch)
            }
        }
        _uiState.update {
            it.copy(
                cropRect = rect,
                toolConfig = it.toolConfig.copy(cropAspect = aspect)
            )
        }
    }

    fun applyCrop(overrideRect: CropRect? = null) {
        val doc = _uiState.value.document ?: return
        val crop = overrideRect ?: _uiState.value.cropRect ?: return
        val left = crop.left.coerceIn(0f, doc.width - 16f)
        val top = crop.top.coerceIn(0f, doc.height - 16f)
        val right = crop.right.coerceIn(left + 16f, doc.width.toFloat())
        val bottom = crop.bottom.coerceIn(top + 16f, doc.height.toFloat())
        val newW = (right - left).toInt().coerceAtLeast(32)
        val newH = (bottom - top).toInt().coerceAtLeast(32)

        if (abs(newW - doc.width) < 2 && abs(newH - doc.height) < 2 && left < 2f && top < 2f) {
            selectTool(EditorTool.MOVE)
            return
        }

        val shiftX = (doc.width / 2f) - (left + newW / 2f)
        val shiftY = (doc.height / 2f) - (top + newH / 2f)

        val newLayers = doc.layers.map { layer ->
            layer.copy(
                offsetX = layer.offsetX + shiftX,
                offsetY = layer.offsetY + shiftY
            )
        }
        commitDocumentChange(
            doc.copy(width = newW, height = newH, layers = newLayers)
        )
        _uiState.update {
            it.copy(
                cropRect = null,
                activeTool = EditorTool.MOVE,
                snackbarMessage = "Cropped to ${newW} × ${newH}"
            )
        }
    }

    fun cancelCrop() {
        _uiState.update { it.copy(cropRect = null, activeTool = EditorTool.MOVE) }
    }

    // --- Automatic Background Removal (Non-Destructive & Adjustable) ---

    fun setCutoutMode(mode: CutoutMode) {
        _uiState.update { state ->
            state.copy(toolConfig = state.toolConfig.copy(bgMode = mode))
        }
        val activeId = _uiState.value.document?.activeLayerId ?: return
        if (mode != CutoutMode.TAP && originalCutoutSources.containsKey(activeId)) {
            scheduleCutoutReapply(immediate = true)
        }
    }

    fun updateBgSensitivity(sensitivity: Int) {
        _uiState.update { state ->
            state.copy(toolConfig = state.toolConfig.copy(bgSensitivity = sensitivity.coerceIn(5, 140)))
        }
        val activeId = _uiState.value.document?.activeLayerId ?: return
        if (originalCutoutSources.containsKey(activeId)) {
            scheduleCutoutReapply()
        }
    }

    fun updateBgFeather(feather: Int) {
        _uiState.update { state ->
            state.copy(toolConfig = state.toolConfig.copy(bgFeather = feather.coerceIn(0, 8)))
        }
        val activeId = _uiState.value.document?.activeLayerId ?: return
        if (originalCutoutSources.containsKey(activeId)) {
            scheduleCutoutReapply()
        }
    }

    fun updateBgEdgeShift(shift: Int) {
        _uiState.update { state ->
            state.copy(toolConfig = state.toolConfig.copy(bgEdgeShift = shift.coerceIn(-4, 4)))
        }
        val activeId = _uiState.value.document?.activeLayerId ?: return
        if (originalCutoutSources.containsKey(activeId)) {
            scheduleCutoutReapply()
        }
    }

    private fun scheduleCutoutReapply(immediate: Boolean = false) {
        cutoutReapplyJob?.cancel()
        cutoutReapplyJob = viewModelScope.launch {
            if (!immediate) delay(120)
            runCutoutOnActiveLayer(recordUndo = false, showToast = false)
        }
    }

    fun removeBackgroundAtTap(docX: Float, docY: Float) {
        val doc = _uiState.value.document ?: return
        val active = doc.activeLayer ?: return
        if (active.locked) {
            showMessage("Unlock the layer before removing background")
            return
        }
        val targetLayer = if (active.type == LayerType.RASTER && active.bitmap != null) {
            active
        } else {
            CanvasCompositor.rasterizeLayer(active, doc.width, doc.height)
        }
        val srcBmp = originalCutoutSources[active.id] ?: targetLayer.bitmap ?: return
        val lx = (docX - (doc.width / 2f + targetLayer.offsetX) + srcBmp.width / 2f).toInt().coerceIn(0, srcBmp.width - 1)
        val ly = (docY - (doc.height / 2f + targetLayer.offsetY) + srcBmp.height / 2f).toInt().coerceIn(0, srcBmp.height - 1)
        lastCutoutTapPoint[active.id] = lx to ly
        _uiState.update { it.copy(toolConfig = it.toolConfig.copy(bgMode = CutoutMode.TAP)) }
        runCutoutOnActiveLayer(recordUndo = true, showToast = true)
    }

    fun removeBackgroundFromActiveLayer() {
        runCutoutOnActiveLayer(recordUndo = true, showToast = true)
    }

    private fun runCutoutOnActiveLayer(recordUndo: Boolean, showToast: Boolean) {
        val doc = _uiState.value.document ?: return
        val active = doc.activeLayer ?: return
        if (active.locked) {
            if (showToast) showMessage("Unlock the layer before removing background")
            return
        }
        val isFirstRun = !originalCutoutSources.containsKey(active.id)
        val baseLayer = if (active.type == LayerType.RASTER && active.bitmap != null) {
            active
        } else {
            CanvasCompositor.rasterizeLayer(active, doc.width, doc.height)
        }
        val baseBmp = originalCutoutSources[active.id] ?: run {
            val copy = baseLayer.bitmap?.copy(Bitmap.Config.ARGB_8888, true) ?: return
            originalCutoutSources[active.id] = copy
            _uiState.update { it.copy(cutoutBackupLayerIds = originalCutoutSources.keys.toSet()) }
            copy
        }
        val cfg = _uiState.value.toolConfig
        val tapPt = lastCutoutTapPoint[active.id]
        val effectiveMode = if (cfg.bgMode == CutoutMode.TAP && tapPt == null) CutoutMode.AUTO else cfg.bgMode
        val params = BackgroundRemover.Params(
            mode = effectiveMode,
            sensitivity = cfg.bgSensitivity,
            featherRadius = cfg.bgFeather,
            edgeShift = cfg.bgEdgeShift,
            tapX = tapPt?.first,
            tapY = tapPt?.second
        )

        viewModelScope.launch {
            if (showToast) _uiState.update { it.copy(isBusy = true) }
            val cutout = withContext(Dispatchers.Default) {
                BackgroundRemover.removeBackground(baseBmp, params)
            }
            val latestDoc = _uiState.value.document ?: return@launch
            val updatedLayers = latestDoc.layers.map {
                if (it.id == active.id) baseLayer.cloneWithBitmap(cutout) else it
            }
            if (showToast) _uiState.update { it.copy(isBusy = false) }
            commitDocumentChange(
                latestDoc.copy(layers = updatedLayers, activeLayerId = active.id),
                recordUndo = recordUndo || isFirstRun,
                previousForUndo = if (recordUndo || isFirstRun) latestDoc else null
            )
            if (showToast) {
                showMessage("Background removed — adjust sliders or tap Restore")
            }
        }
    }

    fun restoreBackgroundOriginal() {
        val doc = _uiState.value.document ?: return
        val active = doc.activeLayer ?: return
        val original = originalCutoutSources.remove(active.id) ?: return
        lastCutoutTapPoint.remove(active.id)
        cutoutReapplyJob?.cancel()
        val updatedLayers = doc.layers.map {
            if (it.id == active.id) it.cloneWithBitmap(original.copy(Bitmap.Config.ARGB_8888, true)) else it
        }
        _uiState.update { it.copy(cutoutBackupLayerIds = originalCutoutSources.keys.toSet()) }
        commitDocumentChange(doc.copy(layers = updatedLayers))
        showMessage("Original image restored")
    }

    // --- Export / Share ---

    fun exportToGallery(format: ExportFormat, scale: ExportScale, quality: Int) {
        val doc = _uiState.value.document ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, showExportDialog = false) }
            val result = repository.exportToGallery(doc, format, scale, quality)
            _uiState.update {
                it.copy(
                    isBusy = false,
                    snackbarMessage = result.fold(
                        onSuccess = { "Saved to Pictures/ImageCraft (${format.label})" },
                        onFailure = { e -> "Export failed: ${e.localizedMessage ?: "error"}" }
                    )
                )
            }
        }
    }

    fun shareExport(format: ExportFormat, scale: ExportScale, quality: Int) {
        val doc = _uiState.value.document ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, showExportDialog = false) }
            val result = repository.createShareIntent(doc, format, scale, quality)
            _uiState.update {
                result.fold(
                    onSuccess = { intent -> it.copy(isBusy = false, shareIntentEvent = intent) },
                    onFailure = { e -> it.copy(isBusy = false, snackbarMessage = "Share failed: ${e.localizedMessage}") }
                )
            }
        }
    }
}
