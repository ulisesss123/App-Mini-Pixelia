package com.example.ui

import android.graphics.Bitmap
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.RectF
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.ui.res.stringResource
import com.example.R
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.engine.ImageRenderEngine
import com.example.engine.VectorMode
import com.example.engine.VectorizeEngine
import com.example.model.BrushType
import com.example.model.CutoutBackdrop
import com.example.model.CutoutToolMode
import com.example.model.EditorTool
import com.example.model.NormPoint
import com.example.model.NormalizedCropRect
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.StudioCyan
import com.example.ui.theme.StudioEmerald
import com.example.ui.theme.StudioRose
import com.example.ui.theme.StudioTeal
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.EditorUiState
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private enum class CropHandle { NONE, TOP_LEFT, TOP_RIGHT, BOTTOM_LEFT, BOTTOM_RIGHT, MOVE }

enum class CanvasPreviewKind {
    NONE,
    CUTOUT_BRUSH,
    DRAW_BRUSH,
    CUTOUT_TOLERANCE,
    STRAIGHTEN
}

@Composable
fun EditorCanvas(
    state: EditorUiState,
    previewKind: CanvasPreviewKind = CanvasPreviewKind.NONE,
    modifier: Modifier = Modifier,
    onCropChange: (NormalizedCropRect) -> Unit,
    onCutoutWandTap: (Float, Float) -> Unit,
    onCutoutBrushStart: () -> Unit,
    onCutoutBrushPoint: (Float, Float, Boolean, Float) -> Unit,
    onDrawStart: (NormPoint) -> Unit,
    onDrawMove: (NormPoint) -> Unit,
    onDrawEnd: () -> Unit,
    onSelectText: (String?) -> Unit,
    onMoveText: (String, Float, Float) -> Unit
) {
    val context = LocalContext.current
    val baseBitmap = if (state.isComparingOriginal) state.originalBitmap else state.workingBitmap
    if (baseBitmap == null) return

    // Rotated/flipped/straightened base image cached efficiently
    val rotatedBitmap = remember(
        baseBitmap,
        state.transform.rotationDegrees,
        state.transform.straightenDegrees,
        state.transform.flipHorizontal,
        state.transform.flipVertical,
        state.isComparingOriginal
    ) {
        if (state.isComparingOriginal) baseBitmap
        else ImageRenderEngine.applyRotationAndFlip(baseBitmap, state.transform)
    }

    val isCropMode = state.activeTool == EditorTool.CROP && !state.isComparingOriginal
    val isVectorPreview = state.activeTool == EditorTool.VECTOR && !state.isComparingOriginal && state.vectorResult != null
    val cropRect = state.transform.cropRect
    val canvasFit = state.canvasFit
    val useCanvasFit = !isCropMode && !state.isComparingOriginal && canvasFit.isActive

    val croppedAspect = remember(rotatedBitmap, cropRect, isCropMode) {
        val w = rotatedBitmap.width.toFloat()
        val h = rotatedBitmap.height.toFloat()
        if (isCropMode || cropRect.isFull) w / h
        else (w * cropRect.width) / (h * cropRect.height)
    }

    // Visual preview aspect matches outer social ratio when active (unless in Crop/Compare mode)
    val previewAspect = remember(croppedAspect, canvasFit, useCanvasFit) {
        if (useCanvasFit && canvasFit.ratioPreset.ratio != null) {
            canvasFit.ratioPreset.ratio
        } else {
            croppedAspect
        }
    }

    val colorMatrix = remember(state.filter, state.adjustments, state.isComparingOriginal) {
        if (state.isComparingOriginal) null
        else ImageRenderEngine.buildColorMatrix(state.filter, state.adjustments)
    }

    val blurredBackdrop = remember(
        rotatedBitmap,
        cropRect,
        canvasFit.fillMode,
        canvasFit.blurStrength,
        useCanvasFit
    ) {
        if (useCanvasFit && canvasFit.fillMode == com.example.model.CanvasFillMode.BLUR) {
            val blurSource = if (!cropRect.isFull) {
                val cx = (cropRect.left * rotatedBitmap.width).toInt().coerceIn(0, rotatedBitmap.width - 1)
                val cy = (cropRect.top * rotatedBitmap.height).toInt().coerceIn(0, rotatedBitmap.height - 1)
                val cw = (cropRect.width * rotatedBitmap.width).toInt().coerceIn(1, rotatedBitmap.width - cx)
                val ch = (cropRect.height * rotatedBitmap.height).toInt().coerceIn(1, rotatedBitmap.height - cy)
                Bitmap.createBitmap(rotatedBitmap, cx, cy, cw, ch)
            } else rotatedBitmap
            val blurred = ImageRenderEngine.createBlurredBackdrop(blurSource, canvasFit.blurStrength)
            if (blurSource !== rotatedBitmap && !blurSource.isRecycled) blurSource.recycle()
            blurred
        } else null
    }

    var activeBrushCursor by remember { mutableStateOf<Offset?>(null) }
    var activeDrawCursor by remember { mutableStateOf<Offset?>(null) }
    var wandTapOrigin by remember { mutableStateOf<Offset?>(null) }
    var wandTapToken by remember { mutableStateOf(0) }
    val wandRippleProgress = remember { Animatable(1f) }
    var zoomScale by remember { mutableFloatStateOf(1f) }
    var panOffset by remember { mutableStateOf(Offset.Zero) }

    LaunchedEffect(wandTapToken) {
        if (wandTapToken > 0) {
            wandRippleProgress.snapTo(0f)
            wandRippleProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing)
            )
        }
    }

    // Reset zoom and transient cursors cleanly when switching images or tools
    LaunchedEffect(state.originalBitmap) {
        zoomScale = 1f
        panOffset = Offset.Zero
        activeBrushCursor = null
        activeDrawCursor = null
        wandTapOrigin = null
    }
    LaunchedEffect(state.activeTool) {
        activeBrushCursor = null
        activeDrawCursor = null
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .clipToBounds()
            .padding(12.dp),
        contentAlignment = Alignment.Center
    ) {
        val maxW = constraints.maxWidth.toFloat()
        val maxH = constraints.maxHeight.toFloat()
        val containerCenter = remember(maxW, maxH) { Offset(maxW / 2f, maxH / 2f) }

        fun clampPan(raw: Offset, scale: Float): Offset {
            if (scale <= 1.01f) return Offset.Zero
            val maxPanX = (maxW * (scale - 1f)) / 2f + maxW * 0.15f
            val maxPanY = (maxH * (scale - 1f)) / 2f + maxH * 0.15f
            return Offset(raw.x.coerceIn(-maxPanX, maxPanX), raw.y.coerceIn(-maxPanY, maxPanY))
        }

        fun toUnzoomed(screenPos: Offset): Offset = Offset(
            x = (screenPos.x - containerCenter.x - panOffset.x) / zoomScale + containerCenter.x,
            y = (screenPos.y - containerCenter.y - panOffset.y) / zoomScale + containerCenter.y
        )

        // Compute centered display rect matching exact aspect ratio
        val displaySize = remember(maxW, maxH, previewAspect) {
            if (maxW / maxH > previewAspect) {
                Size(maxH * previewAspect, maxH)
            } else {
                Size(maxW, maxW / previewAspect)
            }
        }
        val imageOrigin = remember(maxW, maxH, displaySize) {
            Offset((maxW - displaySize.width) / 2f, (maxH - displaySize.height) / 2f)
        }

        val allStrokes = remember(state.strokes, state.activeStroke) {
            if (state.activeStroke != null) state.strokes + state.activeStroke else state.strokes
        }

        var dragHandle by remember { mutableStateOf(CropHandle.NONE) }
        var draggingTextId by remember { mutableStateOf<String?>(null) }

        // Helper to convert a touch point to normalized coordinates on the cropped image (accounts for zoom, pan, AND social canvas padding!)
        fun screenToPhotoNorm(screenPos: Offset): Pair<Float, Float> {
            val local = toUnzoomed(screenPos)
            return if (useCanvasFit) {
                val pRect = ImageRenderEngine.computeFittedPhotoRect(
                    displaySize.width,
                    displaySize.height,
                    croppedAspect,
                    canvasFit.paddingNorm
                )
                val nx = ((local.x - imageOrigin.x - pRect.left) / pRect.width()).coerceIn(0f, 1f)
                val ny = ((local.y - imageOrigin.y - pRect.top) / pRect.height()).coerceIn(0f, 1f)
                nx to ny
            } else {
                val nx = ((local.x - imageOrigin.x) / displaySize.width).coerceIn(0f, 1f)
                val ny = ((local.y - imageOrigin.y) / displaySize.height).coerceIn(0f, 1f)
                nx to ny
            }
        }

        // Two-finger pinch-to-zoom & pan detector (runs on Initial pass so it intercepts ONLY when 2+ pointers are down)
        val pinchPanModifier = Modifier.pointerInput(maxW, maxH) {
            awaitEachGesture {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val pressedCount = event.changes.count { it.pressed }
                    if (pressedCount == 0) break
                    if (pressedCount >= 2) {
                        val zoomChange = event.calculateZoom()
                        val panChange = event.calculatePan()
                        val newScale = (zoomScale * zoomChange).coerceIn(1f, 5f)
                        val adjustedPan = if (newScale <= 1.01f) {
                            Offset.Zero
                        } else {
                            clampPan(panOffset + panChange, newScale)
                        }
                        zoomScale = newScale
                        panOffset = adjustedPan
                        activeBrushCursor = null
                        activeDrawCursor = null
                        event.changes.forEach { it.consume() }
                    }
                }
            }
        }

        val isViewOnlyTool = state.activeTool in setOf(
            EditorTool.FILTERS,
            EditorTool.ADJUST,
            EditorTool.CANVAS,
            EditorTool.VECTOR,
            EditorTool.EXPORT
        )

        val pointerModifier = when {
            state.isComparingOriginal -> Modifier
            isViewOnlyTool && zoomScale > 1.01f -> Modifier.pointerInput(maxW, maxH, zoomScale) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    panOffset = clampPan(panOffset + dragAmount, zoomScale)
                }
            }
            isCropMode -> Modifier.pointerInput(cropRect, imageOrigin, displaySize, zoomScale, panOffset) {
                detectDragGestures(
                    onDragStart = { start ->
                        val local = toUnzoomed(start)
                        val nx = ((local.x - imageOrigin.x) / displaySize.width).coerceIn(0f, 1f)
                        val ny = ((local.y - imageOrigin.y) / displaySize.height).coerceIn(0f, 1f)
                        val thresh = 0.09f / zoomScale.coerceAtLeast(1f)
                        dragHandle = when {
                            hypot(nx - cropRect.left, ny - cropRect.top) < thresh -> CropHandle.TOP_LEFT
                            hypot(nx - cropRect.right, ny - cropRect.top) < thresh -> CropHandle.TOP_RIGHT
                            hypot(nx - cropRect.left, ny - cropRect.bottom) < thresh -> CropHandle.BOTTOM_LEFT
                            hypot(nx - cropRect.right, ny - cropRect.bottom) < thresh -> CropHandle.BOTTOM_RIGHT
                            nx in cropRect.left..cropRect.right && ny in cropRect.top..cropRect.bottom -> CropHandle.MOVE
                            else -> CropHandle.NONE
                        }
                    },
                    onDragEnd = { dragHandle = CropHandle.NONE },
                    onDragCancel = { dragHandle = CropHandle.NONE },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        val dx = (dragAmount.x / zoomScale) / displaySize.width
                        val dy = (dragAmount.y / zoomScale) / displaySize.height
                        val cur = state.transform.cropRect
                        val updated = when (dragHandle) {
                            CropHandle.TOP_LEFT -> cur.copy(
                                left = (cur.left + dx).coerceIn(0f, cur.right - 0.1f),
                                top = (cur.top + dy).coerceIn(0f, cur.bottom - 0.1f)
                            )
                            CropHandle.TOP_RIGHT -> cur.copy(
                                right = (cur.right + dx).coerceIn(cur.left + 0.1f, 1f),
                                top = (cur.top + dy).coerceIn(0f, cur.bottom - 0.1f)
                            )
                            CropHandle.BOTTOM_LEFT -> cur.copy(
                                left = (cur.left + dx).coerceIn(0f, cur.right - 0.1f),
                                bottom = (cur.bottom + dy).coerceIn(cur.top + 0.1f, 1f)
                            )
                            CropHandle.BOTTOM_RIGHT -> cur.copy(
                                right = (cur.right + dx).coerceIn(cur.left + 0.1f, 1f),
                                bottom = (cur.bottom + dy).coerceIn(cur.top + 0.1f, 1f)
                            )
                            CropHandle.MOVE -> {
                                val w = cur.width
                                val h = cur.height
                                val nl = (cur.left + dx).coerceIn(0f, 1f - w)
                                val nt = (cur.top + dy).coerceIn(0f, 1f - h)
                                NormalizedCropRect(nl, nt, nl + w, nt + h)
                            }
                            CropHandle.NONE -> cur
                        }
                        onCropChange(updated)
                    }
                )
            }
            state.activeTool == EditorTool.DRAW -> Modifier.pointerInput(imageOrigin, displaySize, zoomScale, panOffset, state.brushType, state.brushColorArgb, state.brushWidthNorm, state.brushAlpha) {
                awaitPointerEventScope {
                    while (true) {
                        val downEvent = awaitPointerEvent(PointerEventPass.Main)
                        val down = downEvent.changes.firstOrNull { !it.previousPressed && it.pressed } ?: continue
                        if (downEvent.changes.count { it.pressed } > 1) continue
                        val pointerId = down.id
                        val isStylus = down.type == PointerType.Stylus || down.type == PointerType.Eraser
                        val startPressure = if (isStylus) (0.38f + down.pressure.coerceIn(0f, 1f) * 1.1f).coerceIn(0.38f, 1.48f) else 1f
                        val startLocal = toUnzoomed(down.position)
                        activeDrawCursor = startLocal
                        val sx = ((startLocal.x - imageOrigin.x) / displaySize.width).coerceIn(0f, 1f)
                        val sy = ((startLocal.y - imageOrigin.y) / displaySize.height).coerceIn(0f, 1f)
                        onDrawStart(NormPoint(sx, sy, startPressure))
                        down.consume()

                        var finished = false
                        while (!finished) {
                            val event = awaitPointerEvent(PointerEventPass.Main)
                            if (event.changes.count { it.pressed } > 1) {
                                finished = true
                                continue
                            }
                            val change = event.changes.firstOrNull { it.id == pointerId }
                            if (change == null || !change.pressed) {
                                finished = true
                            } else {
                                val pIsStylus = change.type == PointerType.Stylus || change.type == PointerType.Eraser
                                val pScale = if (pIsStylus) (0.38f + change.pressure.coerceIn(0f, 1f) * 1.1f).coerceIn(0.38f, 1.48f) else 1f
                                val local = toUnzoomed(change.position)
                                activeDrawCursor = local
                                val nx = ((local.x - imageOrigin.x) / displaySize.width).coerceIn(0f, 1f)
                                val ny = ((local.y - imageOrigin.y) / displaySize.height).coerceIn(0f, 1f)
                                onDrawMove(NormPoint(nx, ny, pScale))
                                change.consume()
                            }
                        }
                        activeDrawCursor = null
                        onDrawEnd()
                    }
                }
            }
            state.activeTool == EditorTool.CUTOUT -> {
                if (state.cutoutToolMode == CutoutToolMode.WAND) {
                    Modifier.pointerInput(imageOrigin, displaySize, zoomScale, panOffset, useCanvasFit, canvasFit.paddingNorm, state.cutoutTolerance, state.cutoutFeather, state.cutoutConnectedOnly) {
                        detectTapGestures { tap ->
                            val local = toUnzoomed(tap)
                            wandTapOrigin = local
                            wandTapToken++
                            val (nx, ny) = screenToPhotoNorm(tap)
                            val rx = if (cropRect.isFull) nx else cropRect.left + nx * cropRect.width
                            val ry = if (cropRect.isFull) ny else cropRect.top + ny * cropRect.height
                            onCutoutWandTap(rx, ry)
                        }
                    }
                } else {
                    val isErase = state.cutoutToolMode == CutoutToolMode.ERASE
                    Modifier.pointerInput(imageOrigin, displaySize, zoomScale, panOffset, useCanvasFit, canvasFit.paddingNorm, isErase, state.cutoutBrushRadiusNorm) {
                        awaitPointerEventScope {
                            while (true) {
                                val downEvent = awaitPointerEvent(PointerEventPass.Main)
                                val down = downEvent.changes.firstOrNull { !it.previousPressed && it.pressed } ?: continue
                                if (downEvent.changes.count { it.pressed } > 1) continue
                                val pointerId = down.id
                                val startIsStylus = down.type == PointerType.Stylus || down.type == PointerType.Eraser
                                val startPressure = if (startIsStylus) (0.55f + down.pressure.coerceIn(0f, 1f) * 0.8f).coerceIn(0.55f, 1.35f) else 1f
                                val startLocal = toUnzoomed(down.position)
                                activeBrushCursor = startLocal
                                onCutoutBrushStart()
                                val (snx, sny) = screenToPhotoNorm(down.position)
                                val srx = if (cropRect.isFull) snx else cropRect.left + snx * cropRect.width
                                val sry = if (cropRect.isFull) sny else cropRect.top + sny * cropRect.height
                                onCutoutBrushPoint(srx, sry, isErase, startPressure)
                                down.consume()

                                var finished = false
                                while (!finished) {
                                    val event = awaitPointerEvent(PointerEventPass.Main)
                                    if (event.changes.count { it.pressed } > 1) {
                                        finished = true
                                        continue
                                    }
                                    val change = event.changes.firstOrNull { it.id == pointerId }
                                    if (change == null || !change.pressed) {
                                        finished = true
                                    } else {
                                        val pIsStylus = change.type == PointerType.Stylus || change.type == PointerType.Eraser
                                        val pScale = if (pIsStylus) (0.55f + change.pressure.coerceIn(0f, 1f) * 0.8f).coerceIn(0.55f, 1.35f) else 1f
                                        val local = toUnzoomed(change.position)
                                        activeBrushCursor = local
                                        val (nx, ny) = screenToPhotoNorm(change.position)
                                        val rx = if (cropRect.isFull) nx else cropRect.left + nx * cropRect.width
                                        val ry = if (cropRect.isFull) ny else cropRect.top + ny * cropRect.height
                                        onCutoutBrushPoint(rx, ry, isErase, pScale)
                                        change.consume()
                                    }
                                }
                                activeBrushCursor = null
                            }
                        }
                    }
                }
            }
            state.activeTool == EditorTool.TEXT -> Modifier
                .pointerInput(state.textLayers, imageOrigin, displaySize, zoomScale, panOffset) {
                    detectTapGestures { tap ->
                        val local = toUnzoomed(tap)
                        val nx = (local.x - imageOrigin.x) / displaySize.width
                        val ny = (local.y - imageOrigin.y) / displaySize.height
                        val hit = state.textLayers.lastOrNull { layer ->
                            abs(layer.normX - nx) < 0.22f && abs(layer.normY - ny) < 0.09f
                        }
                        onSelectText(hit?.id)
                    }
                }
                .pointerInput(state.textLayers, state.selectedTextId, imageOrigin, displaySize, zoomScale, panOffset) {
                    detectDragGestures(
                        onDragStart = { start ->
                            val local = toUnzoomed(start)
                            val nx = (local.x - imageOrigin.x) / displaySize.width
                            val ny = (local.y - imageOrigin.y) / displaySize.height
                            val hit = state.textLayers.lastOrNull { layer ->
                                abs(layer.normX - nx) < 0.25f && abs(layer.normY - ny) < 0.11f
                            }
                            if (hit != null) {
                                draggingTextId = hit.id
                                onSelectText(hit.id)
                            } else {
                                draggingTextId = state.selectedTextId
                            }
                        },
                        onDragEnd = { draggingTextId = null },
                        onDragCancel = { draggingTextId = null },
                        onDrag = { change, dragAmount ->
                            val id = draggingTextId ?: return@detectDragGestures
                            change.consume()
                            val dx = (dragAmount.x / zoomScale) / displaySize.width
                            val dy = (dragAmount.y / zoomScale) / displaySize.height
                            onMoveText(id, dx, dy)
                        }
                    )
                }
            else -> Modifier
        }

        // Track mouse/trackpad/stylus hover position so brush & eraser rings appear before clicking
        val hoverModifier = if (
            state.activeTool == EditorTool.DRAW ||
            (state.activeTool == EditorTool.CUTOUT && state.cutoutToolMode != CutoutToolMode.WAND)
        ) {
            Modifier.pointerInput(state.activeTool, state.cutoutToolMode, zoomScale, panOffset) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val first = event.changes.firstOrNull() ?: continue
                        if (first.pressed) continue
                        when (event.type) {
                            PointerEventType.Enter, PointerEventType.Move -> {
                                val local = toUnzoomed(first.position)
                                if (state.activeTool == EditorTool.DRAW) {
                                    activeDrawCursor = local
                                } else {
                                    activeBrushCursor = local
                                }
                            }
                            PointerEventType.Exit -> {
                                activeDrawCursor = null
                                activeBrushCursor = null
                            }
                            else -> Unit
                        }
                    }
                }
            }
        } else Modifier

        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(hoverModifier)
                .then(pinchPanModifier)
                .then(pointerModifier)
        ) {
            // Zoomed & panned image canvas layer
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer(
                        scaleX = zoomScale,
                        scaleY = zoomScale,
                        translationX = panOffset.x,
                        translationY = panOffset.y
                    )
            ) {
                val cellPx = 10.dp.toPx()
                val left = imageOrigin.x
                val top = imageOrigin.y
                val w = displaySize.width
                val h = displaySize.height

                val showChecker = !state.isComparingOriginal && (
                    (isVectorPreview && state.vectorConfig.removeBackground) ||
                        (!isVectorPreview && (state.cutoutApplied || state.activeTool == EditorTool.CUTOUT || state.cutoutBackdrop == CutoutBackdrop.TRANSPARENT))
                    )
                if (showChecker) {
                    val useLightChecker = isVectorPreview && state.vectorConfig.removeBackground && state.vectorConfig.mode != VectorMode.COLOR
                    val checkerBg = if (useLightChecker) Color(0xFFE2E8F0) else Color(0xFF1C202B)
                    val checkerAlt = if (useLightChecker) Color(0xFFCBD5E1) else Color(0xFF2B3140)
                    val cols = (w / cellPx).toInt() + 1
                    val rows = (h / cellPx).toInt() + 1
                    drawRect(checkerBg, topLeft = imageOrigin, size = displaySize)
                    for (r in 0 until rows) {
                        for (c in 0 until cols) {
                            if ((r + c) % 2 == 0) {
                                val rx = left + c * cellPx
                                val ry = top + r * cellPx
                                val rw = min(cellPx, left + w - rx)
                                val rh = min(cellPx, top + h - ry)
                                if (rw > 0f && rh > 0f) {
                                    drawRect(
                                        color = checkerAlt,
                                        topLeft = Offset(rx, ry),
                                        size = Size(rw, rh)
                                    )
                                }
                            }
                        }
                    }
                }

                drawIntoCanvas { composeCanvas ->
                    val nc = composeCanvas.nativeCanvas
                    nc.save()
                    nc.translate(left, top)
                    nc.clipRect(0f, 0f, w, h)

                    if (isVectorPreview) {
                        val vectorResult = state.vectorResult
                        if (vectorResult != null) {
                            VectorizeEngine.drawVectorToCanvas(
                                canvas = nc,
                                result = vectorResult,
                                destRect = RectF(0f, 0f, w, h),
                                smoothness = state.vectorConfig.smoothness
                            )
                        }
                        nc.restore()
                        return@drawIntoCanvas
                    }

                    val nativeColorFilter = colorMatrix?.let { ColorMatrixColorFilter(it) }

                    // 1. Social canvas outer background (when active)
                    val photoRect = if (useCanvasFit) {
                        ImageRenderEngine.drawCanvasBackground(
                            canvas = nc,
                            width = w,
                            height = h,
                            canvasFit = canvasFit,
                            blurredBg = blurredBackdrop,
                            colorFilter = nativeColorFilter
                        )
                        ImageRenderEngine.computeFittedPhotoRect(w, h, croppedAspect, canvasFit.paddingNorm)
                    } else {
                        RectF(0f, 0f, w, h)
                    }

                    // Optional rounded corner clip on the fitted photo
                    val cornerPx = if (useCanvasFit && canvasFit.cornerRadiusNorm > 0.002f) {
                        canvasFit.cornerRadiusNorm * min(photoRect.width(), photoRect.height())
                    } else 0f

                    val photoSave = nc.save()
                    if (cornerPx > 0.5f) {
                        val path = android.graphics.Path().apply {
                            addRoundRect(photoRect, cornerPx, cornerPx, android.graphics.Path.Direction.CW)
                        }
                        nc.clipPath(path)
                    } else {
                        nc.clipRect(photoRect)
                    }

                    // 2. Cutout replacement backdrop inside photo bounds
                    if (!state.isComparingOriginal) {
                        nc.save()
                        nc.translate(photoRect.left, photoRect.top)
                        ImageRenderEngine.drawCutoutBackdrop(nc, photoRect.width(), photoRect.height(), state.cutoutBackdrop)
                        nc.restore()
                    }

                    // 3. Draw bitmap (with optional crop source rect when not in Crop mode)
                    val srcRect = if (!isCropMode && !cropRect.isFull) {
                        android.graphics.Rect(
                            (cropRect.left * rotatedBitmap.width).toInt(),
                            (cropRect.top * rotatedBitmap.height).toInt(),
                            (cropRect.right * rotatedBitmap.width).toInt(),
                            (cropRect.bottom * rotatedBitmap.height).toInt()
                        )
                    } else null

                    val imgPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                        colorFilter = nativeColorFilter
                    }
                    nc.drawBitmap(rotatedBitmap, srcRect, photoRect, imgPaint)
                    nc.restoreToCount(photoSave)

                    // 3. Vignette preview
                    if (!state.isComparingOriginal && state.adjustments.vignette > 0f) {
                        val rad = max(w, h) * 0.72f
                        val alpha = (state.adjustments.vignette / 100f * 200f).toInt().coerceIn(0, 220)
                        val vPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            shader = android.graphics.RadialGradient(
                                w / 2f, h / 2f, rad,
                                intArrayOf(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT, android.graphics.Color.argb(alpha, 0, 0, 0)),
                                floatArrayOf(0f, 0.48f, 1f),
                                android.graphics.Shader.TileMode.CLAMP
                            )
                        }
                        nc.drawRect(0f, 0f, w, h, vPaint)
                    }

                    // 4. Drawing strokes layer
                    if (!state.isComparingOriginal && allStrokes.isNotEmpty() && !isCropMode) {
                        val layerSave = nc.saveLayer(RectF(0f, 0f, w, h), null)
                        ImageRenderEngine.drawStrokes(nc, w, h, allStrokes)
                        nc.restoreToCount(layerSave)
                    }

                    // 5. Text layers
                    if (!state.isComparingOriginal && state.textLayers.isNotEmpty() && !isCropMode) {
                        val densityScale = min(w, h) / 360f
                        for (layer in state.textLayers) {
                            val typeface = ImageRenderEngine.resolveTypeface(context, layer.fontOption, layer.isBold)
                            val textSizePx = layer.fontSizeSp * densityScale * layer.scale
                            val textPaint = android.text.TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                                color = layer.colorArgb.toInt()
                                textSize = textSizePx
                                this.typeface = typeface
                                letterSpacing = layer.letterSpacing / 20f
                                if (layer.bgStyle == com.example.model.TextBgStyle.NONE) {
                                    setShadowLayer(textSizePx * 0.14f, 0f, textSizePx * 0.05f, android.graphics.Color.argb(175, 0, 0, 0))
                                }
                            }
                            val maxTextW = (w * 0.86f).toInt().coerceAtLeast(40)
                            val align = when (layer.align) {
                                com.example.model.TextAlignOption.LEFT -> android.text.Layout.Alignment.ALIGN_NORMAL
                                com.example.model.TextAlignOption.CENTER -> android.text.Layout.Alignment.ALIGN_CENTER
                                com.example.model.TextAlignOption.RIGHT -> android.text.Layout.Alignment.ALIGN_OPPOSITE
                            }
                            val layout = android.text.StaticLayout.Builder
                                .obtain(layer.text, 0, layer.text.length, textPaint, maxTextW)
                                .setAlignment(align)
                                .setIncludePad(false)
                                .build()
                            var maxLineW = 0f
                            for (i in 0 until layout.lineCount) {
                                maxLineW = max(maxLineW, layout.getLineWidth(i))
                            }
                            val boxH = layout.height.toFloat()

                            nc.save()
                            nc.translate(layer.normX * w, layer.normY * h)
                            nc.rotate(layer.rotationDegrees)

                            val padX = textSizePx * 0.45f
                            val padY = textSizePx * 0.25f
                            val bgRect = RectF(-maxLineW / 2f - padX, -boxH / 2f - padY, maxLineW / 2f + padX, boxH / 2f + padY)

                            if (layer.bgStyle != com.example.model.TextBgStyle.NONE) {
                                val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                                    color = layer.bgColorArgb.toInt()
                                    alpha = if (layer.bgStyle == com.example.model.TextBgStyle.SOLID) 240 else 150
                                }
                                nc.drawRoundRect(bgRect, textSizePx * 0.3f, textSizePx * 0.3f, bgPaint)
                            }

                            val layoutOffsetX = when (layer.align) {
                                com.example.model.TextAlignOption.LEFT -> -maxLineW / 2f
                                com.example.model.TextAlignOption.CENTER -> -maxTextW / 2f
                                com.example.model.TextAlignOption.RIGHT -> maxLineW / 2f - maxTextW
                            }
                            nc.save()
                            nc.translate(layoutOffsetX, -boxH / 2f)
                            layout.draw(nc)
                            nc.restore()

                            // Selection frame when in TEXT tool
                            if (state.activeTool == EditorTool.TEXT && layer.id == state.selectedTextId) {
                                val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                                    style = Paint.Style.STROKE
                                    strokeWidth = 2.dp.toPx()
                                    color = StudioCyan.toArgb()
                                }
                                val selRect = RectF(bgRect.left - 8f, bgRect.top - 8f, bgRect.right + 8f, bgRect.bottom + 8f)
                                nc.drawRoundRect(selRect, 12f, 12f, borderPaint)
                            }

                            nc.restore()
                        }
                    }

                    nc.restore()
                }

                // 6. Crop Overlay with dim mask, rule-of-thirds grid, and draggable corner handles
                if (isCropMode) {
                    val cl = left + cropRect.left * w
                    val ct = top + cropRect.top * h
                    val cr = left + cropRect.right * w
                    val cb = top + cropRect.bottom * h
                    val dim = Color(0xAA0A0B0E)

                    // Dim outer regions
                    drawRect(dim, topLeft = Offset(left, top), size = Size(w, ct - top))
                    drawRect(dim, topLeft = Offset(left, cb), size = Size(w, top + h - cb))
                    drawRect(dim, topLeft = Offset(left, ct), size = Size(cl - left, cb - ct))
                    drawRect(dim, topLeft = Offset(cr, ct), size = Size(left + w - cr, cb - ct))

                    // Crop frame border
                    drawRect(
                        color = Color.White,
                        topLeft = Offset(cl, ct),
                        size = Size(cr - cl, cb - ct),
                        style = Stroke(width = 1.8.dp.toPx())
                    )

                    // Rule-of-thirds grid lines (denser alignment grid while straightening)
                    val gridSteps = if (previewKind == CanvasPreviewKind.STRAIGHTEN) 6 else 3
                    val gridAlpha = if (previewKind == CanvasPreviewKind.STRAIGHTEN) 0.55f else 0.42f
                    val gridColor = Color.White.copy(alpha = gridAlpha)
                    val stepW = (cr - cl) / gridSteps
                    val stepH = (cb - ct) / gridSteps
                    val gridStroke = (1.dp.toPx() / zoomScale).coerceAtLeast(0.6f)
                    for (i in 1 until gridSteps) {
                        drawLine(gridColor, Offset(cl + stepW * i, ct), Offset(cl + stepW * i, cb), strokeWidth = gridStroke)
                        drawLine(gridColor, Offset(cl, ct + stepH * i), Offset(cr, ct + stepH * i), strokeWidth = gridStroke)
                    }

                    // Bold corner brackets (scale-compensated so they stay crisp when zoomed)
                    val cornerLen = (22.dp.toPx() / zoomScale).coerceAtMost(min(cr - cl, cb - ct) * 0.4f)
                    val strokeW = (3.5.dp.toPx() / zoomScale).coerceAtLeast(1.5f)
                    val accent = StudioCyan
                    // Top-left
                    drawLine(accent, Offset(cl, ct), Offset(cl + cornerLen, ct), strokeW)
                    drawLine(accent, Offset(cl, ct), Offset(cl, ct + cornerLen), strokeW)
                    // Top-right
                    drawLine(accent, Offset(cr, ct), Offset(cr - cornerLen, ct), strokeW)
                    drawLine(accent, Offset(cr, ct), Offset(cr, ct + cornerLen), strokeW)
                    // Bottom-left
                    drawLine(accent, Offset(cl, cb), Offset(cl + cornerLen, cb), strokeW)
                    drawLine(accent, Offset(cl, cb), Offset(cl, cb - cornerLen), strokeW)
                    // Bottom-right
                    drawLine(accent, Offset(cr, cb), Offset(cr - cornerLen, cb), strokeW)
                    drawLine(accent, Offset(cr, cb), Offset(cr, cb - cornerLen), strokeW)
                }

                // 7. Live Magic Wand tap target ripple
                val ripplePos = wandTapOrigin
                if (ripplePos != null && wandRippleProgress.value < 1f && state.activeTool == EditorTool.CUTOUT) {
                    val p = wandRippleProgress.value
                    val maxR = 42.dp.toPx() / zoomScale
                    val r = (6.dp.toPx() / zoomScale) + maxR * p
                    val alpha = (1f - p).coerceIn(0f, 1f)
                    drawCircle(
                        color = Color(0xAA000000).copy(alpha = alpha * 0.7f),
                        radius = r,
                        center = ripplePos,
                        style = Stroke(width = 3.5.dp.toPx() / zoomScale)
                    )
                    drawCircle(
                        color = StudioTeal.copy(alpha = alpha),
                        radius = r,
                        center = ripplePos,
                        style = Stroke(width = 2.dp.toPx() / zoomScale)
                    )
                    drawCircle(
                        color = StudioTeal.copy(alpha = alpha * 0.85f),
                        radius = 3.dp.toPx() / zoomScale,
                        center = ripplePos
                    )
                }

                // 8. Live Cutout Erase/Restore brush cursor ring (while dragging OR previewing size slider/mode)
                val showCutoutCursor = !state.isComparingOriginal &&
                    state.activeTool == EditorTool.CUTOUT &&
                    state.cutoutToolMode != CutoutToolMode.WAND &&
                    (activeBrushCursor != null || previewKind == CanvasPreviewKind.CUTOUT_BRUSH)
                if (showCutoutCursor) {
                    val center = activeBrushCursor ?: Offset(left + w / 2f, top + h / 2f)
                    val fittedPhoto = if (useCanvasFit) {
                        ImageRenderEngine.computeFittedPhotoRect(w, h, croppedAspect, canvasFit.paddingNorm)
                    } else RectF(0f, 0f, w, h)
                    val effFullW = fittedPhoto.width() / cropRect.width.coerceAtLeast(0.01f)
                    val effFullH = fittedPhoto.height() / cropRect.height.coerceAtLeast(0.01f)
                    val rPx = (state.cutoutBrushRadiusNorm * min(effFullW, effFullH)).coerceAtLeast(4.dp.toPx() / zoomScale)
                    val isErase = state.cutoutToolMode == CutoutToolMode.ERASE
                    val ringColor = if (isErase) StudioRose else StudioEmerald
                    drawHighContrastBrushCursor(
                        center = center,
                        radius = rPx,
                        ringColor = ringColor,
                        fillColor = ringColor.copy(alpha = 0.16f),
                        zoomScale = zoomScale,
                        showCrosshair = true
                    )
                }

                // 9. Live Draw brush / eraser cursor ring (while dragging OR previewing size/opacity slider)
                val showDrawCursor = !state.isComparingOriginal &&
                    state.activeTool == EditorTool.DRAW &&
                    (activeDrawCursor != null || previewKind == CanvasPreviewKind.DRAW_BRUSH)
                if (showDrawCursor) {
                    val center = activeDrawCursor ?: Offset(left + w / 2f, top + h / 2f)
                    val baseStrokePx = (state.brushWidthNorm * min(w, h)).coerceAtLeast(2f)
                    val rPx = when (state.brushType) {
                        BrushType.PEN -> baseStrokePx * 0.5f
                        BrushType.HIGHLIGHTER -> baseStrokePx * 1.1f
                        BrushType.NEON -> baseStrokePx * 0.5f
                        BrushType.ERASER -> baseStrokePx * 0.9f
                    }.coerceAtLeast(3.dp.toPx() / zoomScale)
                    val isEraser = state.brushType == BrushType.ERASER
                    val brushColor = Color(state.brushColorArgb.toInt())
                    val ringColor = if (isEraser) StudioRose else Color.White
                    val fillColor = when (state.brushType) {
                        BrushType.ERASER -> StudioRose.copy(alpha = 0.18f)
                        BrushType.HIGHLIGHTER -> brushColor.copy(alpha = (state.brushAlpha * 0.43f).coerceIn(0.12f, 0.7f))
                        BrushType.NEON -> brushColor.copy(alpha = (state.brushAlpha * 0.65f).coerceIn(0.2f, 0.85f))
                        BrushType.PEN -> brushColor.copy(alpha = (state.brushAlpha * 0.55f).coerceIn(0.18f, 0.85f))
                    }
                    if (state.brushType == BrushType.NEON) {
                        drawCircle(
                            color = brushColor.copy(alpha = 0.35f),
                            radius = rPx * 1.55f,
                            center = center
                        )
                    }
                    drawHighContrastBrushCursor(
                        center = center,
                        radius = rPx,
                        ringColor = ringColor,
                        fillColor = fillColor,
                        zoomScale = zoomScale,
                        showCrosshair = isEraser
                    )
                }
            }

            // Live Tool / Size / Crop Feedback Pill (top-left, opposite zoom controls so it never overlaps)
            val feedbackInfo: Pair<Color, String>? = when {
                state.isComparingOriginal -> null
                state.activeTool == EditorTool.CUTOUT && state.cutoutToolMode != CutoutToolMode.WAND &&
                    (activeBrushCursor != null || previewKind == CanvasPreviewKind.CUTOUT_BRUSH) -> {
                    val isErase = state.cutoutToolMode == CutoutToolMode.ERASE
                    val pct = (state.cutoutBrushRadiusNorm * 100f).roundToInt()
                    val label = stringResource(if (isErase) R.string.cutout_eraser else R.string.cutout_restore)
                    (if (isErase) StudioRose else StudioEmerald) to "$label · $pct%"
                }
                state.activeTool == EditorTool.DRAW &&
                    (activeDrawCursor != null || previewKind == CanvasPreviewKind.DRAW_BRUSH) -> {
                    val wPct = ((state.brushWidthNorm - 0.005f) / (0.055f - 0.005f) * 100f).roundToInt().coerceIn(1, 100)
                    val aPct = (state.brushAlpha * 100f).roundToInt()
                    if (state.brushType == BrushType.ERASER) {
                        StudioRose to "${stringResource(R.string.cutout_eraser)} · $wPct%"
                    } else {
                        Color(state.brushColorArgb.toInt()) to "${stringResource(state.brushType.labelResId)} · $wPct% · $aPct%"
                    }
                }
                state.activeTool == EditorTool.CUTOUT && previewKind == CanvasPreviewKind.CUTOUT_TOLERANCE -> {
                    StudioTeal to "${stringResource(R.string.cutout_tolerance)} · ${state.cutoutTolerance.roundToInt()}"
                }
                state.activeTool == EditorTool.CROP && previewKind == CanvasPreviewKind.STRAIGHTEN -> {
                    val deg = state.transform.straightenDegrees.roundToInt()
                    StudioCyan to "${stringResource(R.string.crop_straighten)} · ${if (deg > 0) "+" else ""}$deg°"
                }
                isCropMode && dragHandle != CropHandle.NONE -> {
                    val cw = (rotatedBitmap.width * cropRect.width).roundToInt().coerceAtLeast(1)
                    val ch = (rotatedBitmap.height * cropRect.height).roundToInt().coerceAtLeast(1)
                    StudioCyan to "${cw} × ${ch} px"
                }
                else -> null
            }
            if (feedbackInfo != null) {
                Surface(
                    color = Color(0xCC0E1015),
                    shape = RoundedCornerShape(50),
                    border = BorderStroke(1.dp, feedbackInfo.first.copy(alpha = 0.6f)),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(top = 4.dp, start = 4.dp)
                        .testTag("canvas_tool_indicator")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(feedbackInfo.first)
                        )
                        Text(
                            text = feedbackInfo.second,
                            color = TextPrimary,
                            fontSize = 11.sp,
                            maxLines = 1
                        )
                    }
                }
            }

            // Floating Zoom Controls Pill (top-right corner, handy for cutout precision & one-handed zoom)
            Surface(
                color = Color(0xCC0E1015),
                shape = RoundedCornerShape(50),
                border = BorderStroke(1.dp, HairlineBorder.copy(alpha = 0.85f)),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 4.dp, end = 4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(50))
                            .clickable(enabled = zoomScale > 1.01f) {
                                val next = (zoomScale - 0.5f).coerceIn(1f, 5f)
                                zoomScale = next
                                panOffset = clampPan(panOffset, next)
                            }
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                            .testTag("zoom_out_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Remove,
                            contentDescription = stringResource(R.string.cd_zoom_out),
                            tint = if (zoomScale > 1.01f) TextPrimary else TextSecondary.copy(alpha = 0.35f),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Text(
                        text = "${(zoomScale * 100f).roundToInt()}%",
                        color = if (zoomScale > 1.01f) StudioCyan else TextPrimary,
                        fontSize = 11.sp,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .clickable {
                                zoomScale = 1f
                                panOffset = Offset.Zero
                            }
                            .padding(horizontal = 4.dp, vertical = 6.dp)
                            .testTag("zoom_reset_button")
                    )
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(50))
                            .clickable(enabled = zoomScale < 4.99f) {
                                val next = (zoomScale + 0.5f).coerceIn(1f, 5f)
                                zoomScale = next
                                panOffset = clampPan(panOffset, next)
                            }
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                            .testTag("zoom_in_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = stringResource(R.string.cd_zoom_in),
                            tint = if (zoomScale < 4.99f) TextPrimary else TextSecondary.copy(alpha = 0.35f),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            // Original Comparison Badge
            if (state.isComparingOriginal) {
                Surface(
                    color = Color(0xCC0E1015),
                    shape = RoundedCornerShape(50),
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 8.dp)
                ) {
                    Text(
                        text = stringResource(R.string.badge_original),
                        color = TextPrimary,
                        fontSize = 11.sp,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                    )
                }
            }

            // Cutout / Vector processing spinner overlay
            val busyLabel = when {
                state.isProcessingCutout -> stringResource(R.string.cutout_processing)
                state.isVectorizing && state.activeTool == EditorTool.VECTOR -> stringResource(R.string.vector_tracing)
                else -> null
            }
            if (busyLabel != null) {
                Surface(
                    color = Color(0xCC0E1015),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.align(Alignment.Center)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(
                            color = StudioCyan,
                            strokeWidth = 2.5.dp,
                            modifier = Modifier
                                .size(22.dp)
                                .padding(1.dp)
                        )
                        Text(text = busyLabel, color = TextPrimary, fontSize = 13.sp)
                    }
                }
            }
        }
    }
}

/**
 * Draws a crisp double-ring cursor visible on both dark and light photos, with zoom-compensated
 * stroke widths and an optional center precision crosshair.
 */
private fun DrawScope.drawHighContrastBrushCursor(
    center: Offset,
    radius: Float,
    ringColor: Color,
    fillColor: Color,
    zoomScale: Float,
    showCrosshair: Boolean
) {
    val safeZoom = zoomScale.coerceAtLeast(1f)
    val outerStroke = (3.4.dp.toPx() / safeZoom).coerceAtLeast(1.2f)
    val innerStroke = (1.75.dp.toPx() / safeZoom).coerceAtLeast(0.8f)

    // Translucent area preview fill
    drawCircle(color = fillColor, radius = radius, center = center)

    // Dark outer contrast ring
    drawCircle(
        color = Color(0xB8000000),
        radius = radius,
        center = center,
        style = Stroke(width = outerStroke)
    )

    // Bright inner ring
    drawCircle(
        color = ringColor,
        radius = radius,
        center = center,
        style = Stroke(width = innerStroke)
    )

    // Center dot + subtle crosshair ticks when large enough
    val dotR = (2.dp.toPx() / safeZoom).coerceAtLeast(0.9f)
    drawCircle(color = Color(0xCC000000), radius = dotR + (0.9.dp.toPx() / safeZoom), center = center)
    drawCircle(color = ringColor, radius = dotR, center = center)

    if (showCrosshair && radius > (16.dp.toPx() / safeZoom)) {
        val tickInner = (5.dp.toPx() / safeZoom)
        val tickOuter = (10.dp.toPx() / safeZoom).coerceAtMost(radius * 0.7f)
        val tickW = (1.2.dp.toPx() / safeZoom).coerceAtLeast(0.6f)
        drawLine(ringColor.copy(alpha = 0.85f), Offset(center.x - tickOuter, center.y), Offset(center.x - tickInner, center.y), tickW)
        drawLine(ringColor.copy(alpha = 0.85f), Offset(center.x + tickInner, center.y), Offset(center.x + tickOuter, center.y), tickW)
        drawLine(ringColor.copy(alpha = 0.85f), Offset(center.x, center.y - tickOuter), Offset(center.x, center.y - tickInner), tickW)
        drawLine(ringColor.copy(alpha = 0.85f), Offset(center.x, center.y + tickInner), Offset(center.x, center.y + tickOuter), tickW)
    }
}
