package com.example.ui.components

import android.graphics.Paint
import android.graphics.Path
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FitScreen
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path as ComposePath
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.engine.CanvasCompositor
import com.example.model.CropRect
import com.example.model.DocumentState
import com.example.model.EditorTool
import com.example.model.LayerItem
import com.example.model.SelectionRegion
import com.example.model.SelectionShape
import com.example.model.ToolConfigState
import com.example.ui.theme.CheckerDark
import com.example.ui.theme.CheckerLight
import com.example.ui.theme.PeaEmerald
import com.example.ui.theme.StudioAmber
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

@Composable
fun EditorCanvas(
    document: DocumentState,
    renderRevision: Int,
    activeTool: EditorTool,
    toolConfig: ToolConfigState,
    selection: SelectionRegion?,
    cropRect: CropRect?,
    fitTrigger: Int,
    onZoomChanged: (Float) -> Unit,
    onMoveLayerDelta: (Float, Float) -> Unit,
    onMoveGestureStart: () -> Unit,
    onScaleLayer: (Float) -> Unit,
    onScaleGestureStart: () -> Unit,
    onRotateLayer: (Float) -> Unit,
    onRotateGestureStart: () -> Unit,
    onCommitStroke: (List<Pair<Float, Float>>, Boolean) -> Unit,
    onFloodFill: (Float, Float) -> Unit,
    onTapCutout: (Float, Float) -> Unit,
    onSampleColor: (Float, Float) -> Unit,
    onSelectionChanged: (SelectionRegion?) -> Unit,
    onCropRectChanged: (CropRect) -> Unit,
    onDoubleTapTextLayer: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val currentDoc by rememberUpdatedState(document)
    val currentTool by rememberUpdatedState(activeTool)
    val currentConfig by rememberUpdatedState(toolConfig)
    val currentCrop by rememberUpdatedState(cropRect)

    // Viewport transform: screenPos = viewportCenter + (docPos - docCenter) * zoom + pan
    var zoom by remember { mutableFloatStateOf(1f) }
    var panOffset by remember { mutableStateOf(Offset.Zero) }
    var baseFitZoom by remember { mutableFloatStateOf(1f) }

    // Live stroke points while painting/erasing
    val livePoints = remember { mutableStateListOf<Pair<Float, Float>>() }
    var isDrawingLive by remember { mutableStateOf(false) }

    // Live marquee drag
    var selStartDoc by remember { mutableStateOf<Offset?>(null) }
    var selCurrentDoc by remember { mutableStateOf<Offset?>(null) }

    // Crop drag handle tracking
    var activeCropHandle by remember { mutableStateOf(CropHandle.NONE) }

    // Scale / Rotate handle tracking & live readout badges
    var activeScaleCornerIndex by remember { mutableStateOf<Int?>(null) }
    var liveScaleBadgePct by remember { mutableStateOf<Int?>(null) }
    var liveAngleBadgeDeg by remember { mutableStateOf<Int?>(null) }

    // Marching ants animation
    val infiniteTransition = rememberInfiniteTransition(label = "marching_ants")
    val dashPhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 28f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 700, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "dash_phase"
    )

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .clipToBounds()
    ) {
        val viewW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val viewH = constraints.maxHeight.toFloat().coerceAtLeast(1f)
        val padPx = with(density) { 28.dp.toPx() }

        val fitZoom = remember(document.width, document.height, viewW, viewH) {
            val zx = (viewW - padPx * 2f) / document.width.toFloat().coerceAtLeast(1f)
            val zy = (viewH - padPx * 2f) / document.height.toFloat().coerceAtLeast(1f)
            min(zx, zy).coerceIn(0.08f, 4f)
        }

        LaunchedEffect(document.id, fitTrigger, document.width, document.height) {
            baseFitZoom = fitZoom
            zoom = fitZoom
            panOffset = Offset.Zero
            onZoomChanged(1f)
        }

        fun screenToDoc(pos: Offset): Offset {
            val docCx = currentDoc.width / 2f
            val docCy = currentDoc.height / 2f
            val dx = (pos.x - viewW / 2f - panOffset.x) / zoom + docCx
            val dy = (pos.y - viewH / 2f - panOffset.y) / zoom + docCy
            return Offset(dx, dy)
        }

        val handleTapModifier = Modifier.pointerInput(activeTool, document.id) {
            detectTapGestures(
                onTap = { pos ->
                    val docPt = screenToDoc(pos)
                    when (currentTool) {
                        EditorTool.FILL -> onFloodFill(docPt.x, docPt.y)
                        EditorTool.CUTOUT -> onTapCutout(docPt.x, docPt.y)
                        EditorTool.EYEDROPPER -> onSampleColor(docPt.x, docPt.y)
                        EditorTool.BRUSH, EditorTool.ERASER -> {
                            onCommitStroke(listOf(docPt.x to docPt.y), currentTool == EditorTool.ERASER)
                        }
                        else -> Unit
                    }
                },
                onDoubleTap = { pos ->
                    val active = currentDoc.activeLayer
                    if (currentTool == EditorTool.TEXT && active != null && active.type == com.example.model.LayerType.TEXT) {
                        onDoubleTapTextLayer(active.id)
                    } else if ((currentTool == EditorTool.MOVE || currentTool == EditorTool.SCALE || currentTool == EditorTool.ROTATE) && active != null && active.type == com.example.model.LayerType.TEXT) {
                        onDoubleTapTextLayer(active.id)
                    } else {
                        // Fit back to screen on double tap
                        zoom = baseFitZoom
                        panOffset = Offset.Zero
                        onZoomChanged(1f)
                    }
                }
            )
        }

        val gestureModifier = when (activeTool) {
            EditorTool.HAND -> {
                Modifier.pointerInput(Unit) {
                    detectTransformGestures { _, pan, gestureZoom, _ ->
                        val nextZoom = (zoom * gestureZoom).coerceIn(baseFitZoom * 0.25f, baseFitZoom * 10f)
                        zoom = nextZoom
                        panOffset += pan
                        onZoomChanged(nextZoom / baseFitZoom.coerceAtLeast(0.01f))
                    }
                }
            }

            EditorTool.MOVE, EditorTool.TEXT, EditorTool.SHAPE -> {
                Modifier.pointerInput(activeTool, document.id) {
                    detectDragGestures(
                        onDragStart = {
                            onMoveGestureStart()
                        },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            onMoveLayerDelta(dragAmount.x / zoom, dragAmount.y / zoom)
                        }
                    )
                }
            }

            EditorTool.SCALE -> {
                Modifier.pointerInput(activeTool, document.id) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val active = currentDoc.activeLayer
                        if (active == null || active.locked) return@awaitEachGesture

                        val centerDoc = Offset(
                            currentDoc.width / 2f + active.offsetX,
                            currentDoc.height / 2f + active.offsetY
                        )
                        val cornersDoc = computeLayerCornersInDoc(active, currentDoc.width, currentDoc.height)
                        val downDoc = screenToDoc(down.position)
                        val hitTol = (with(density) { 30.dp.toPx() }) / zoom

                        val hitIdx = hitTestScaleCorner(cornersDoc, downDoc, hitTol)
                        var activeCorner = hitIdx
                        var startDist = if (hitIdx != null) {
                            hypot(downDoc.x - centerDoc.x, downDoc.y - centerDoc.y).coerceAtLeast(16f)
                        } else 1f
                        var startScale = active.scale
                        var recordedUndo = false
                        var enteredMultiTouch = false

                        activeScaleCornerIndex = hitIdx
                        if (hitIdx != null) {
                            liveScaleBadgePct = (active.scale * 100f).toInt()
                        }

                        var prevSinglePos = down.position
                        while (true) {
                            val event = awaitPointerEvent()
                            val pressed = event.changes.filter { it.pressed }
                            if (pressed.isEmpty()) break

                            if (pressed.size >= 2) {
                                if (!enteredMultiTouch) {
                                    enteredMultiTouch = true
                                    activeCorner = null
                                    activeScaleCornerIndex = null
                                }
                                if (!recordedUndo) {
                                    onScaleGestureStart()
                                    recordedUndo = true
                                }
                                val zoomFactor = event.calculateZoom()
                                val panDelta = event.calculatePan()
                                val latest = currentDoc.activeLayer
                                if (latest != null && !latest.locked) {
                                    if (zoomFactor != 1f) {
                                        val nextScale = (latest.scale * zoomFactor).coerceIn(0.1f, 5f)
                                        onScaleLayer(nextScale)
                                        liveScaleBadgePct = (nextScale * 100f).toInt()
                                    }
                                    if (panDelta != Offset.Zero) {
                                        onMoveLayerDelta(panDelta.x / zoom, panDelta.y / zoom)
                                    }
                                }
                                event.changes.forEach { it.consume() }
                            } else if (!enteredMultiTouch) {
                                val change = pressed.first()
                                val dragDelta = change.position - prevSinglePos
                                prevSinglePos = change.position

                                if (activeCorner != null) {
                                    if (dragDelta != Offset.Zero) {
                                        if (!recordedUndo) {
                                            onScaleGestureStart()
                                            recordedUndo = true
                                        }
                                        val curDoc = screenToDoc(change.position)
                                        val curDist = hypot(curDoc.x - centerDoc.x, curDoc.y - centerDoc.y).coerceAtLeast(8f)
                                        val nextScale = (startScale * (curDist / startDist)).coerceIn(0.1f, 5f)
                                        onScaleLayer(nextScale)
                                        liveScaleBadgePct = (nextScale * 100f).toInt()
                                        change.consume()
                                    }
                                } else {
                                    val move = change.positionChange()
                                    if (move != Offset.Zero) {
                                        if (!recordedUndo) {
                                            onMoveGestureStart()
                                            recordedUndo = true
                                        }
                                        onMoveLayerDelta(move.x / zoom, move.y / zoom)
                                        change.consume()
                                    }
                                }
                            }
                        }
                        activeScaleCornerIndex = null
                        liveScaleBadgePct = null
                    }
                }
            }

            EditorTool.ROTATE -> {
                Modifier.pointerInput(activeTool, document.id) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val active = currentDoc.activeLayer
                        if (active == null || active.locked) return@awaitEachGesture

                        val centerDoc = Offset(
                            currentDoc.width / 2f + active.offsetX,
                            currentDoc.height / 2f + active.offsetY
                        )
                        val downDoc = screenToDoc(down.position)
                        var startPointerAngleDeg = Math.toDegrees(
                            atan2((downDoc.y - centerDoc.y).toDouble(), (downDoc.x - centerDoc.x).toDouble())
                        ).toFloat()
                        var startRotation = active.rotationDeg
                        var recordedUndo = false
                        var enteredMultiTouch = false
                        liveAngleBadgeDeg = active.rotationDeg.toInt()

                        while (true) {
                            val event = awaitPointerEvent()
                            val pressed = event.changes.filter { it.pressed }
                            if (pressed.isEmpty()) break

                            if (pressed.size >= 2) {
                                if (!enteredMultiTouch) {
                                    enteredMultiTouch = true
                                }
                                if (!recordedUndo) {
                                    onRotateGestureStart()
                                    recordedUndo = true
                                }
                                val rotDelta = event.calculateRotation()
                                val latest = currentDoc.activeLayer
                                if (latest != null && !latest.locked && rotDelta != 0f) {
                                    val next = latest.rotationDeg + rotDelta
                                    onRotateLayer(next)
                                    val norm = (((next + 180f) % 360f + 360f) % 360f - 180f).toInt()
                                    liveAngleBadgeDeg = norm
                                }
                                event.changes.forEach { it.consume() }
                            } else if (!enteredMultiTouch) {
                                val change = pressed.first()
                                val curDoc = screenToDoc(change.position)
                                val dist = hypot(curDoc.x - centerDoc.x, curDoc.y - centerDoc.y)
                                if (dist >= 12f) {
                                    if (!recordedUndo) {
                                        onRotateGestureStart()
                                        recordedUndo = true
                                    }
                                    val curAngle = Math.toDegrees(
                                        atan2((curDoc.y - centerDoc.y).toDouble(), (curDoc.x - centerDoc.x).toDouble())
                                    ).toFloat()
                                    val rawNext = startRotation + (curAngle - startPointerAngleDeg)
                                    onRotateLayer(rawNext)
                                    val norm = (((rawNext + 180f) % 360f + 360f) % 360f - 180f).toInt()
                                    liveAngleBadgeDeg = norm
                                    change.consume()
                                }
                            }
                        }
                        liveAngleBadgeDeg = null
                    }
                }
            }

            EditorTool.BRUSH, EditorTool.ERASER -> {
                Modifier.pointerInput(activeTool, document.id) {
                    detectDragGestures(
                        onDragStart = { offset ->
                            val pt = screenToDoc(offset)
                            livePoints.clear()
                            livePoints.add(pt.x to pt.y)
                            isDrawingLive = true
                        },
                        onDrag = { change, _ ->
                            change.consume()
                            val pt = screenToDoc(change.position)
                            livePoints.add(pt.x to pt.y)
                        },
                        onDragEnd = {
                            val pts = livePoints.toList()
                            isDrawingLive = false
                            livePoints.clear()
                            if (pts.isNotEmpty()) {
                                onCommitStroke(pts, currentTool == EditorTool.ERASER)
                            }
                        },
                        onDragCancel = {
                            isDrawingLive = false
                            livePoints.clear()
                        }
                    )
                }
            }

            EditorTool.SELECT -> {
                Modifier.pointerInput(document.id, toolConfig.selectionShape) {
                    detectDragGestures(
                        onDragStart = { offset ->
                            val pt = screenToDoc(offset)
                            selStartDoc = Offset(
                                pt.x.coerceIn(0f, currentDoc.width.toFloat()),
                                pt.y.coerceIn(0f, currentDoc.height.toFloat())
                            )
                            selCurrentDoc = selStartDoc
                        },
                        onDrag = { change, _ ->
                            change.consume()
                            val pt = screenToDoc(change.position)
                            val clamped = Offset(
                                pt.x.coerceIn(0f, currentDoc.width.toFloat()),
                                pt.y.coerceIn(0f, currentDoc.height.toFloat())
                            )
                            selCurrentDoc = clamped
                            val s = selStartDoc ?: return@detectDragGestures
                            val region = SelectionRegion(
                                left = min(s.x, clamped.x),
                                top = min(s.y, clamped.y),
                                right = max(s.x, clamped.x),
                                bottom = max(s.y, clamped.y),
                                shape = currentConfig.selectionShape
                            )
                            onSelectionChanged(region)
                        },
                        onDragEnd = {
                            val s = selStartDoc
                            val c = selCurrentDoc
                            selStartDoc = null
                            selCurrentDoc = null
                            if (s != null && c != null) {
                                val r = SelectionRegion(
                                    left = min(s.x, c.x),
                                    top = min(s.y, c.y),
                                    right = max(s.x, c.x),
                                    bottom = max(s.y, c.y),
                                    shape = currentConfig.selectionShape
                                )
                                onSelectionChanged(if (r.isValid) r else null)
                            }
                        }
                    )
                }
            }

            EditorTool.CROP -> {
                Modifier.pointerInput(document.id) {
                    detectDragGestures(
                        onDragStart = { offset ->
                            val crop = currentCrop ?: return@detectDragGestures
                            val pt = screenToDoc(offset)
                            val hitTol = 44f / zoom
                            activeCropHandle = hitTestCropHandle(crop, pt, hitTol)
                        },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            val crop = currentCrop ?: return@detectDragGestures
                            val dx = dragAmount.x / zoom
                            val dy = dragAmount.y / zoom
                            val maxW = currentDoc.width.toFloat()
                            val maxH = currentDoc.height.toFloat()
                            val updated = when (activeCropHandle) {
                                CropHandle.TOP_LEFT -> crop.copy(
                                    left = (crop.left + dx).coerceIn(0f, crop.right - 64f),
                                    top = (crop.top + dy).coerceIn(0f, crop.bottom - 64f)
                                )
                                CropHandle.TOP_RIGHT -> crop.copy(
                                    right = (crop.right + dx).coerceIn(crop.left + 64f, maxW),
                                    top = (crop.top + dy).coerceIn(0f, crop.bottom - 64f)
                                )
                                CropHandle.BOTTOM_LEFT -> crop.copy(
                                    left = (crop.left + dx).coerceIn(0f, crop.right - 64f),
                                    bottom = (crop.bottom + dy).coerceIn(crop.top + 64f, maxH)
                                )
                                CropHandle.BOTTOM_RIGHT -> crop.copy(
                                    right = (crop.right + dx).coerceIn(crop.left + 64f, maxW),
                                    bottom = (crop.bottom + dy).coerceIn(crop.top + 64f, maxH)
                                )
                                CropHandle.MOVE -> {
                                    val cw = crop.width
                                    val ch = crop.height
                                    val nl = (crop.left + dx).coerceIn(0f, maxW - cw)
                                    val nt = (crop.top + dy).coerceIn(0f, maxH - ch)
                                    CropRect(nl, nt, nl + cw, nt + ch)
                                }
                                CropHandle.NONE -> crop
                            }
                            onCropRectChanged(updated)
                        },
                        onDragEnd = { activeCropHandle = CropHandle.NONE },
                        onDragCancel = { activeCropHandle = CropHandle.NONE }
                    )
                }
            }

            else -> Modifier
        }

        // Universal two-finger pinch-to-zoom & pan on the work area (skipped in Scale & Rotate tools)
        val viewportPinchModifier = if (activeTool != EditorTool.SCALE && activeTool != EditorTool.ROTATE && activeTool != EditorTool.HAND) {
            Modifier.pointerInput(activeTool, document.id) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    var pinchActive = false
                    while (true) {
                        val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                        val pressed = event.changes.filter { it.pressed }
                        if (pressed.isEmpty()) break
                        if (pressed.size >= 2) {
                            pinchActive = true
                            val zoomFactor = event.calculateZoom()
                            val panDelta = event.calculatePan()
                            if (zoomFactor != 1f || panDelta != Offset.Zero) {
                                val nextZoom = (zoom * zoomFactor).coerceIn(baseFitZoom * 0.25f, baseFitZoom * 10f)
                                zoom = nextZoom
                                panOffset += panDelta
                                onZoomChanged(nextZoom / baseFitZoom.coerceAtLeast(0.01f))
                            }
                            event.changes.forEach { it.consume() }
                        } else if (pinchActive) {
                            // Consume remaining lifted finger so tools don't draw/drag stray dots after pinching
                            event.changes.forEach { it.consume() }
                        }
                    }
                }
            }
        } else Modifier

        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .then(viewportPinchModifier)
                .then(handleTapModifier)
                .then(gestureModifier)
        ) {
            // Read renderRevision so Compose reliably invalidates on mutations
            @Suppress("UNUSED_EXPRESSION")
            renderRevision

            val docW = document.width.toFloat()
            val docH = document.height.toFloat()
            val leftScreen = size.width / 2f + panOffset.x - (docW * zoom) / 2f
            val topScreen = size.height / 2f + panOffset.y - (docH * zoom) / 2f
            val docScreenW = docW * zoom
            val docScreenH = docH * zoom

            // 1. Subtle document drop shadow
            drawRect(
                color = Color(0x66000000),
                topLeft = Offset(leftScreen + 6f, topScreen + 10f),
                size = Size(docScreenW, docScreenH)
            )

            // 2. Transparency checkerboard inside document bounds
            val cellPx = 18f.coerceAtLeast(10f)
            val cols = (docScreenW / cellPx).toInt() + 1
            val rows = (docScreenH / cellPx).toInt() + 1
            drawRect(
                color = CheckerDark,
                topLeft = Offset(leftScreen, topScreen),
                size = Size(docScreenW, docScreenH)
            )
            drawIntoCanvas { composeCanvas ->
                val nc = composeCanvas.nativeCanvas
                val saveCheck = nc.save()
                nc.clipRect(leftScreen, topScreen, leftScreen + docScreenW, topScreen + docScreenH)
                val checkPaint = Paint().apply {
                    color = android.graphics.Color.rgb(
                        (CheckerLight.red * 255).toInt(),
                        (CheckerLight.green * 255).toInt(),
                        (CheckerLight.blue * 255).toInt()
                    )
                }
                for (r in 0 until rows) {
                    for (c in 0 until cols) {
                        if ((r + c) % 2 == 0) {
                            val cx = leftScreen + c * cellPx
                            val cy = topScreen + r * cellPx
                            nc.drawRect(cx, cy, cx + cellPx, cy + cellPx, checkPaint)
                        }
                    }
                }
                nc.restoreToCount(saveCheck)

                // 3. Render document layers in exact document coordinate space
                val saveDoc = nc.save()
                nc.translate(leftScreen, topScreen)
                nc.scale(zoom, zoom)

                val livePts = if (isDrawingLive && livePoints.isNotEmpty()) livePoints.toList() else null
                val activeLayer = document.activeLayer
                val drawLiveOverlay: ((android.graphics.Canvas) -> Unit)? = if (livePts != null) {
                    val isEraser = activeTool == EditorTool.ERASER
                    val settings = if (isEraser) toolConfig.eraser else toolConfig.brush
                    val strokePaint = CanvasCompositor.buildStrokePaint(
                        color = toolConfig.foregroundColor,
                        size = settings.size,
                        hardness = settings.hardness,
                        opacity = settings.opacity,
                        isEraser = isEraser
                    )
                    val overlayFn: (android.graphics.Canvas) -> Unit = { layerCanvas ->
                        if (livePts.size == 1) {
                            strokePaint.style = Paint.Style.FILL
                            layerCanvas.drawCircle(livePts[0].first, livePts[0].second, settings.size / 2f, strokePaint)
                        } else {
                            val path = Path()
                            path.moveTo(livePts[0].first, livePts[0].second)
                            for (i in 1 until livePts.size) {
                                val prev = livePts[i - 1]
                                val curr = livePts[i]
                                path.quadTo(prev.first, prev.second, (prev.first + curr.first) / 2f, (prev.second + curr.second) / 2f)
                            }
                            path.lineTo(livePts.last().first, livePts.last().second)
                            layerCanvas.drawPath(path, strokePaint)
                        }
                    }
                    overlayFn
                } else null

                CanvasCompositor.renderDocument(
                    canvas = nc,
                    document = document,
                    backgroundColor = null,
                    extraOverlayLayerId = null,
                    extraStrokeDraw = null
                )

                // Draw live stroke preview cleanly over the document canvas
                if (drawLiveOverlay != null) {
                    if (activeTool == EditorTool.ERASER && activeLayer != null && activeLayer.type == com.example.model.LayerType.RASTER && !activeLayer.locked) {
                        // Subtle preview indicator for live erasing before commit
                        val eraserPreviewPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            style = Paint.Style.STROKE
                            strokeCap = Paint.Cap.ROUND
                            strokeJoin = Paint.Join.ROUND
                            strokeWidth = toolConfig.eraser.size
                            color = android.graphics.Color.argb(140, 255, 255, 255)
                        }
                        if (livePts != null) {
                            if (livePts.size == 1) {
                                eraserPreviewPaint.style = Paint.Style.FILL
                                nc.drawCircle(livePts[0].first, livePts[0].second, toolConfig.eraser.size / 2f, eraserPreviewPaint)
                            } else {
                                val path = Path()
                                path.moveTo(livePts[0].first, livePts[0].second)
                                for (i in 1 until livePts.size) {
                                    val prev = livePts[i - 1]
                                    val curr = livePts[i]
                                    path.quadTo(prev.first, prev.second, (prev.first + curr.first) / 2f, (prev.second + curr.second) / 2f)
                                }
                                path.lineTo(livePts.last().first, livePts.last().second)
                                nc.drawPath(path, eraserPreviewPaint)
                            }
                        }
                    } else {
                        drawLiveOverlay(nc)
                    }
                }

                nc.restoreToCount(saveDoc)
            }

            // 4. Document crisp hairline border
            drawRect(
                color = Color(0x55FFFFFF),
                topLeft = Offset(leftScreen, topScreen),
                size = Size(docScreenW, docScreenH),
                style = Stroke(width = 1.5f)
            )

            // 5. Active Layer bounding box (for Move / Scale / Rotate / Text / Shape tools)
            val activeLayer = document.activeLayer
            if (activeLayer != null && (activeTool == EditorTool.MOVE || activeTool == EditorTool.SCALE || activeTool == EditorTool.ROTATE || activeTool == EditorTool.TEXT || activeTool == EditorTool.SHAPE)) {
                val cornersDoc = computeLayerCornersInDoc(activeLayer, document.width, document.height)
                val cornersScreen = cornersDoc.map { pt ->
                    Offset(leftScreen + pt.x * zoom, topScreen + pt.y * zoom)
                }
                val boxPath = ComposePath().apply {
                    moveTo(cornersScreen[0].x, cornersScreen[0].y)
                    lineTo(cornersScreen[1].x, cornersScreen[1].y)
                    lineTo(cornersScreen[2].x, cornersScreen[2].y)
                    lineTo(cornersScreen[3].x, cornersScreen[3].y)
                    close()
                }
                val isScaleTool = activeTool == EditorTool.SCALE
                val isRotateTool = activeTool == EditorTool.ROTATE
                val strokeColor = if ((isScaleTool || isRotateTool) && activeLayer.locked) StudioAmber else PeaEmerald

                drawPath(
                    path = boxPath,
                    color = strokeColor,
                    style = Stroke(
                        width = if (isScaleTool || isRotateTool) 3f else 2.5f,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f)
                    )
                )

                if (isScaleTool || isRotateTool) {
                    val cxScreen = leftScreen + (document.width / 2f + activeLayer.offsetX) * zoom
                    val cyScreen = topScreen + (document.height / 2f + activeLayer.offsetY) * zoom
                    drawCircle(color = strokeColor.copy(alpha = 0.85f), radius = 5f, center = Offset(cxScreen, cyScreen))
                    drawCircle(color = Color.White, radius = 5f, center = Offset(cxScreen, cyScreen), style = Stroke(width = 1.5f))
                }

                if (isScaleTool) {
                    for (i in 0..3) {
                        val a = cornersScreen[i]
                        val b = cornersScreen[(i + 1) % 4]
                        val mid = Offset((a.x + b.x) / 2f, (a.y + b.y) / 2f)
                        drawCircle(color = Color.White, radius = 5.5f, center = mid)
                        drawCircle(color = strokeColor, radius = 5.5f, center = mid, style = Stroke(width = 2.2f))
                    }
                }

                if (isRotateTool) {
                    // Draw rotation handle stem sticking out from top-center edge
                    val topMid = Offset(
                        (cornersScreen[0].x + cornersScreen[1].x) / 2f,
                        (cornersScreen[0].y + cornersScreen[1].y) / 2f
                    )
                    val cxScreen = leftScreen + (document.width / 2f + activeLayer.offsetX) * zoom
                    val cyScreen = topScreen + (document.height / 2f + activeLayer.offsetY) * zoom
                    val vx = topMid.x - cxScreen
                    val vy = topMid.y - cyScreen
                    val vLen = hypot(vx, vy).coerceAtLeast(1f)
                    val handlePos = Offset(topMid.x + (vx / vLen) * 44f, topMid.y + (vy / vLen) * 44f)
                    drawLine(strokeColor, topMid, handlePos, strokeWidth = 3f)
                    drawCircle(color = Color.White, radius = 14f, center = handlePos)
                    drawCircle(color = if (liveAngleBadgeDeg != null) StudioAmber else strokeColor, radius = 14f, center = handlePos, style = Stroke(width = 3.5f))
                    drawCircle(color = strokeColor, radius = 4f, center = handlePos)
                }

                // Corner handles (larger & highlighted when active in Scale mode)
                cornersScreen.forEachIndexed { idx, pt ->
                    val isDraggingThis = isScaleTool && activeScaleCornerIndex == idx
                    val radius = if (isDraggingThis) 16f else if (isScaleTool) 13f else 9f
                    val ringColor = if (isDraggingThis) StudioAmber else strokeColor
                    drawCircle(color = Color.White, radius = radius, center = pt)
                    drawCircle(color = ringColor, radius = radius, center = pt, style = Stroke(width = if (isScaleTool) 3.5f else 3f))
                }
            }

            // 6. Active Selection marching ants overlay
            if (selection != null && selection.isValid) {
                val sx = leftScreen + selection.left * zoom
                val sy = topScreen + selection.top * zoom
                val sw = selection.width * zoom
                val sh = selection.height * zoom
                val whiteStroke = Stroke(width = 2.5f)
                val dashStroke = Stroke(
                    width = 2.5f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 14f), dashPhase)
                )
                if (selection.shape == SelectionShape.ELLIPSE) {
                    drawOval(Color.White, Offset(sx, sy), Size(sw, sh), style = whiteStroke)
                    drawOval(Color.Black, Offset(sx, sy), Size(sw, sh), style = dashStroke)
                } else {
                    drawRect(Color.White, Offset(sx, sy), Size(sw, sh), style = whiteStroke)
                    drawRect(Color.Black, Offset(sx, sy), Size(sw, sh), style = dashStroke)
                }
            }

            // 7. Interactive Crop overlay
            if (activeTool == EditorTool.CROP && cropRect != null) {
                val cx1 = leftScreen + cropRect.left * zoom
                val cy1 = topScreen + cropRect.top * zoom
                val cx2 = leftScreen + cropRect.right * zoom
                val cy2 = topScreen + cropRect.bottom * zoom
                val scrim = Color(0xAA000000)

                // Darken outside crop region
                drawRect(scrim, Offset(leftScreen, topScreen), Size(docScreenW, (cy1 - topScreen).coerceAtLeast(0f)))
                drawRect(scrim, Offset(leftScreen, cy2), Size(docScreenW, (topScreen + docScreenH - cy2).coerceAtLeast(0f)))
                drawRect(scrim, Offset(leftScreen, cy1), Size((cx1 - leftScreen).coerceAtLeast(0f), (cy2 - cy1).coerceAtLeast(0f)))
                drawRect(scrim, Offset(cx2, cy1), Size((leftScreen + docScreenW - cx2).coerceAtLeast(0f), (cy2 - cy1).coerceAtLeast(0f)))

                val cw = (cx2 - cx1).coerceAtLeast(1f)
                val ch = (cy2 - cy1).coerceAtLeast(1f)
                // Rule of thirds grid
                for (i in 1..2) {
                    drawLine(
                        Color(0x66FFFFFF),
                        Offset(cx1 + cw * i / 3f, cy1),
                        Offset(cx1 + cw * i / 3f, cy2),
                        strokeWidth = 1.5f
                    )
                    drawLine(
                        Color(0x66FFFFFF),
                        Offset(cx1, cy1 + ch * i / 3f),
                        Offset(cx2, cy1 + ch * i / 3f),
                        strokeWidth = 1.5f
                    )
                }
                // Crop border & corner brackets
                drawRect(StudioAmber, Offset(cx1, cy1), Size(cw, ch), style = Stroke(width = 3f))
                listOf(
                    Offset(cx1, cy1),
                    Offset(cx2, cy1),
                    Offset(cx1, cy2),
                    Offset(cx2, cy2)
                ).forEach { corner ->
                    drawCircle(StudioAmber, radius = 14f, center = corner)
                    drawCircle(Color.Black, radius = 14f, center = corner, style = Stroke(width = 3f))
                }
            }
        }

        // Compact tool mode hint pill in top-left of canvas
        val hintText = when (activeTool) {
            EditorTool.HAND -> "Pinch to zoom • Drag to pan"
            EditorTool.MOVE -> "Drag to move • Pinch to zoom canvas"
            EditorTool.SCALE -> "Drag corners or pinch to scale • Drag inside to move"
            EditorTool.ROTATE -> "Drag or twist with 2 fingers to rotate"
            EditorTool.SELECT -> "Drag to select • Pinch to zoom"
            EditorTool.BRUSH -> "Paint on layer • Pinch to zoom"
            EditorTool.ERASER -> "Erase pixels • Pinch to zoom"
            EditorTool.FILL -> "Tap to flood fill • Pinch to zoom"
            EditorTool.EYEDROPPER -> "Tap to sample color"
            EditorTool.CROP -> "Drag corners to frame crop"
            EditorTool.CUTOUT -> if (toolConfig.bgMode == com.example.engine.CutoutMode.TAP) {
                "Tap the background color to remove"
            } else {
                "Tap Remove BG or adjust sliders"
            }
            EditorTool.TEXT -> "Drag text • 2× tap to edit"
            EditorTool.SHAPE -> "Drag shape • Pinch to zoom"
            EditorTool.ADJUST -> "Live color & filter adjustments"
        }

        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(10.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Color(0xAA101216))
                .padding(horizontal = 10.dp, vertical = 5.dp)
        ) {
            Text(
                text = hintText,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // Live layer scale / rotation badge
        val badgeText = when {
            liveScaleBadgePct != null -> "Scale ${liveScaleBadgePct}%"
            liveAngleBadgeDeg != null -> "Angle ${liveAngleBadgeDeg}°"
            else -> null
        }
        if (badgeText != null) {
            Surface(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(10.dp),
                shape = RoundedCornerShape(10.dp),
                color = Color(0xE6101216),
                border = androidx.compose.foundation.BorderStroke(1.dp, PeaEmerald)
            ) {
                Text(
                    text = badgeText,
                    style = MaterialTheme.typography.labelMedium,
                    color = PeaEmerald,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }

        // Single floating Fit-to-Screen icon button (pinch zoom only for work area)
        Surface(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(10.dp),
            shape = RoundedCornerShape(14.dp),
            color = Color(0xD9181B21),
            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        ) {
            IconButton(
                onClick = {
                    zoom = baseFitZoom
                    panOffset = Offset.Zero
                    onZoomChanged(1f)
                },
                modifier = Modifier.testTag("canvas_fit_screen_btn")
            ) {
                Icon(
                    imageVector = Icons.Outlined.FitScreen,
                    contentDescription = "Fit canvas to screen",
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

private enum class CropHandle { NONE, TOP_LEFT, TOP_RIGHT, BOTTOM_LEFT, BOTTOM_RIGHT, MOVE }

private fun hitTestCropHandle(crop: CropRect, pt: Offset, tol: Float): CropHandle {
    if (abs(pt.x - crop.left) <= tol && abs(pt.y - crop.top) <= tol) return CropHandle.TOP_LEFT
    if (abs(pt.x - crop.right) <= tol && abs(pt.y - crop.top) <= tol) return CropHandle.TOP_RIGHT
    if (abs(pt.x - crop.left) <= tol && abs(pt.y - crop.bottom) <= tol) return CropHandle.BOTTOM_LEFT
    if (abs(pt.x - crop.right) <= tol && abs(pt.y - crop.bottom) <= tol) return CropHandle.BOTTOM_RIGHT
    if (Rect(crop.left, crop.top, crop.right, crop.bottom).contains(pt)) return CropHandle.MOVE
    return CropHandle.NONE
}

/**
 * Computes the 4 rotated corner points (TL, TR, BR, BL) of [layer] in document pixel space.
 */
private fun computeLayerCornersInDoc(layer: LayerItem, docWidth: Int, docHeight: Int): List<Offset> {
    val cx = docWidth / 2f + layer.offsetX
    val cy = docHeight / 2f + layer.offsetY
    val (unscaledHalfW, unscaledHalfH) = CanvasCompositor.getLayerUnscaledHalfSize(layer, docWidth, docHeight)
    val hw = unscaledHalfW * layer.scale
    val hh = unscaledHalfH * layer.scale
    val rad = Math.toRadians(layer.rotationDeg.toDouble())
    val cosA = cos(rad).toFloat()
    val sinA = sin(rad).toFloat()

    fun rot(lx: Float, ly: Float): Offset {
        return Offset(
            x = cx + lx * cosA - ly * sinA,
            y = cy + lx * sinA + ly * cosA
        )
    }

    return listOf(
        rot(-hw, -hh), // TL
        rot(hw, -hh),  // TR
        rot(hw, hh),   // BR
        rot(-hw, hh)   // BL
    )
}

private fun hitTestScaleCorner(corners: List<Offset>, pt: Offset, tol: Float): Int? {
    var bestIdx: Int? = null
    var bestDist = tol
    corners.forEachIndexed { idx, corner ->
        val d = hypot(pt.x - corner.x, pt.y - corner.y)
        if (d <= bestDist) {
            bestDist = d
            bestIdx = idx
        }
    }
    return bestIdx
}
