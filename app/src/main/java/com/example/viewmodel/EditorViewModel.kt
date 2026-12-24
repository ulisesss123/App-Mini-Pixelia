package com.example.viewmodel

import android.app.Application
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.engine.BackgroundRemovalEngine
import com.example.engine.CustomImageEncoders
import com.example.engine.ExportManager
import com.example.engine.ImageDecoderUtil
import com.example.engine.ImageRenderEngine
import com.example.engine.VectorConfig
import com.example.engine.VectorMode
import com.example.engine.VectorResult
import com.example.engine.VectorizeEngine
import com.example.model.AspectRatioPreset
import com.example.model.BrushType
import com.example.model.CanvasFillMode
import com.example.model.CanvasFitState
import com.example.model.ColorAdjustments
import com.example.model.CutoutBackdrop
import com.example.model.CutoutToolMode
import com.example.model.DrawStroke
import com.example.model.EditorStateSnapshot
import com.example.model.EditorTool
import com.example.model.ExportConfig
import com.example.model.FilterPreset
import com.example.model.ImageMetadata
import com.example.model.NormPoint
import com.example.model.NormalizedCropRect
import com.example.model.OutputFormat
import com.example.model.PdfPageSize
import com.example.model.ResizePreset
import com.example.model.SocialRatioPreset
import com.example.model.TextAlignOption
import com.example.model.TextBgStyle
import com.example.model.TextFontOption
import com.example.model.TextLayer
import com.example.model.TransformState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

enum class AppScreen {
    HOME, EDITOR, MULTI_PDF
}

data class MultiPdfPageItem(
    val id: String = java.util.UUID.randomUUID().toString(),
    val uri: Uri,
    val displayName: String,
    val thumbnail: Bitmap? = null
)

sealed interface UiEvent {
    data class ShowMessage(val text: String, val isError: Boolean = false) : UiEvent
    data class LaunchShare(val intent: Intent) : UiEvent
    data class LaunchSaveAs(val suggestedName: String, val mimeType: String) : UiEvent
    data class LaunchSaveSvgAs(val suggestedName: String) : UiEvent
    data class LaunchSavePdfAs(val suggestedName: String) : UiEvent
    data class LaunchSaveMultiPdfAs(val suggestedName: String) : UiEvent
}

data class EditorUiState(
    val screen: AppScreen = AppScreen.HOME,
    val activeTool: EditorTool = EditorTool.FILTERS,
    val isLoadingImage: Boolean = false,
    val isProcessingCutout: Boolean = false,
    val isExporting: Boolean = false,
    val isEstimatingSize: Boolean = false,
    val isComparingOriginal: Boolean = false,

    val metadata: ImageMetadata? = null,
    val originalBitmap: Bitmap? = null,
    val workingBitmap: Bitmap? = null, // holds cutout alpha modifications
    val filterThumbnails: Map<FilterPreset, Bitmap> = emptyMap(),

    val filter: FilterPreset = FilterPreset.ORIGINAL,
    val adjustments: ColorAdjustments = ColorAdjustments(),
    val transform: TransformState = TransformState(),
    val canvasFit: CanvasFitState = CanvasFitState(),
    val textLayers: List<TextLayer> = emptyList(),
    val selectedTextId: String? = null,
    val strokes: List<DrawStroke> = emptyList(),
    val activeStroke: DrawStroke? = null,

    // Cutout controls
    val cutoutToolMode: CutoutToolMode = CutoutToolMode.WAND,
    val cutoutBackdrop: CutoutBackdrop = CutoutBackdrop.TRANSPARENT,
    val cutoutTolerance: Float = 32f,
    val cutoutFeather: Float = 3f,
    val cutoutBrushRadiusNorm: Float = 0.05f,
    val cutoutConnectedOnly: Boolean = true,
    val cutoutApplied: Boolean = false,

    // Drawing controls
    val brushType: BrushType = BrushType.PEN,
    val brushColorArgb: Long = 0xFF38BDF8L,
    val brushWidthNorm: Float = 0.014f,
    val brushAlpha: Float = 1f,

    // Export controls
    val exportConfig: ExportConfig = ExportConfig(),
    val estimatedOutputBytes: Long? = null,
    val estimatedOutputWidth: Int = 0,
    val estimatedOutputHeight: Int = 0,

    // Vectorization (SVG) controls
    val vectorConfig: VectorConfig = VectorConfig(),
    val vectorResult: VectorResult? = null,
    val isVectorizing: Boolean = false,

    // Multi-image PDF builder controls
    val multiPdfPages: List<MultiPdfPageItem> = emptyList(),
    val multiPdfPageSize: PdfPageSize = PdfPageSize.A4,
    val multiPdfQuality: Int = 85,
    val multiPdfFlattenColorArgb: Long = 0xFFFFFFFFL,
    val multiPdfFileName: String = "pixelia_document",

    // History & save flags
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val hasUnsavedChanges: Boolean = false,
    val isMismatchBannerDismissed: Boolean = false,

    // Pending quick tool from home screen
    val pendingToolAfterLoad: EditorTool? = null
)

class EditorViewModel(application: Application) : AndroidViewModel(application) {

    private fun str(resId: Int, vararg formatArgs: Any): String =
        getApplication<Application>().getString(resId, *formatArgs)

    private val _uiState = MutableStateFlow(
        EditorUiState(multiPdfFileName = application.getString(R.string.default_multi_pdf_name))
    )
    val uiState: StateFlow<EditorUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<UiEvent>()
    val events: SharedFlow<UiEvent> = _events.asSharedFlow()

    private val undoStack = ArrayDeque<EditorStateSnapshot>()
    private val redoStack = ArrayDeque<EditorStateSnapshot>()

    // Cutout bitmap snapshots (capped at 4 to keep memory tight)
    private val cutoutUndoBitmaps = ArrayDeque<Bitmap>()
    private val cutoutRedoBitmaps = ArrayDeque<Bitmap>()
    private val maxCutoutUndo = 4

    private var sizeEstimateJob: Job? = null
    private var vectorizeJob: Job? = null

    fun setPendingTool(tool: EditorTool?) {
        _uiState.update { it.copy(pendingToolAfterLoad = tool) }
    }

    fun openUri(uri: Uri, targetTool: EditorTool? = null) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingImage = true) }
            try {
                val loaded = withContext(Dispatchers.IO) {
                    ImageDecoderUtil.loadFromUri(getApplication(), uri)
                }
                val startTool = targetTool ?: _uiState.value.pendingToolAfterLoad ?: EditorTool.FILTERS
                clearHistory()
                _uiState.update { prev ->
                    val prefix = loaded.metadata.displayName.substringBeforeLast('.').ifBlank { "pixelia" }
                    prev.copy(
                        screen = AppScreen.EDITOR,
                        activeTool = startTool,
                        isLoadingImage = false,
                        metadata = loaded.metadata,
                        originalBitmap = loaded.bitmap,
                        workingBitmap = loaded.bitmap.copy(Bitmap.Config.ARGB_8888, true),
                        filterThumbnails = emptyMap(),
                        filter = FilterPreset.ORIGINAL,
                        adjustments = ColorAdjustments(),
                        transform = TransformState(),
                        canvasFit = CanvasFitState(),
                        textLayers = emptyList(),
                        selectedTextId = null,
                        strokes = emptyList(),
                        activeStroke = null,
                        cutoutBackdrop = CutoutBackdrop.TRANSPARENT,
                        cutoutApplied = loaded.metadata.hasAlpha,
                        exportConfig = ExportConfig(
                            format = defaultFormatFor(loaded.metadata),
                            quality = 88,
                            resizePreset = ResizePreset.ORIGINAL,
                            fileNamePrefix = prefix
                        ),
                        estimatedOutputBytes = null,
                        estimatedOutputWidth = loaded.bitmap.width,
                        estimatedOutputHeight = loaded.bitmap.height,
                        vectorResult = null,
                        canUndo = false,
                        canRedo = false,
                        hasUnsavedChanges = false,
                        isMismatchBannerDismissed = false,
                        pendingToolAfterLoad = null
                    )
                }
                generateFilterThumbnails(loaded.bitmap)
                if (startTool == EditorTool.EXPORT) {
                    scheduleSizeEstimate()
                } else if (startTool == EditorTool.VECTOR) {
                    scheduleVectorize()
                }
            } catch (t: Throwable) {
                _uiState.update { it.copy(isLoadingImage = false, pendingToolAfterLoad = null) }
                _events.emit(
                    UiEvent.ShowMessage(
                        str(R.string.msg_open_image_error, t.localizedMessage ?: str(R.string.msg_unsupported_format)),
                        isError = true
                    )
                )
            }
        }
    }

    fun openStudioSample(targetTool: EditorTool = EditorTool.FILTERS) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingImage = true) }
            try {
                val loaded = withContext(Dispatchers.IO) {
                    ImageDecoderUtil.loadFromDrawable(
                        getApplication(),
                        R.drawable.img_sample_studio,
                        str(R.string.default_sample_display_name)
                    )
                }
                clearHistory()
                _uiState.update { prev ->
                    prev.copy(
                        screen = AppScreen.EDITOR,
                        activeTool = targetTool,
                        isLoadingImage = false,
                        metadata = loaded.metadata,
                        originalBitmap = loaded.bitmap,
                        workingBitmap = loaded.bitmap.copy(Bitmap.Config.ARGB_8888, true),
                        filterThumbnails = emptyMap(),
                        filter = FilterPreset.ORIGINAL,
                        adjustments = ColorAdjustments(),
                        transform = TransformState(),
                        canvasFit = CanvasFitState(),
                        textLayers = emptyList(),
                        selectedTextId = null,
                        strokes = emptyList(),
                        activeStroke = null,
                        cutoutBackdrop = CutoutBackdrop.TRANSPARENT,
                        cutoutApplied = false,
                        exportConfig = ExportConfig(
                            format = OutputFormat.WEBP_LOSSY,
                            quality = 85,
                            resizePreset = ResizePreset.ORIGINAL,
                            fileNamePrefix = str(R.string.default_sample_prefix)
                        ),
                        estimatedOutputBytes = null,
                        estimatedOutputWidth = loaded.bitmap.width,
                        estimatedOutputHeight = loaded.bitmap.height,
                        vectorResult = null,
                        canUndo = false,
                        canRedo = false,
                        hasUnsavedChanges = false,
                        isMismatchBannerDismissed = false,
                        pendingToolAfterLoad = null
                    )
                }
                generateFilterThumbnails(loaded.bitmap)
                if (targetTool == EditorTool.EXPORT) {
                    scheduleSizeEstimate()
                } else if (targetTool == EditorTool.VECTOR) {
                    scheduleVectorize()
                }
            } catch (t: Throwable) {
                _uiState.update { it.copy(isLoadingImage = false) }
                _events.emit(UiEvent.ShowMessage(str(R.string.msg_sample_error), isError = true))
            }
        }
    }

    fun navigateHome() {
        _uiState.update { it.copy(screen = AppScreen.HOME, isComparingOriginal = false) }
    }

    fun selectTool(tool: EditorTool) {
        _uiState.update { it.copy(activeTool = tool, isComparingOriginal = false) }
        if (tool == EditorTool.EXPORT) {
            scheduleSizeEstimate()
        } else if (tool == EditorTool.VECTOR && _uiState.value.vectorResult == null) {
            scheduleVectorize()
        }
    }

    fun setComparingOriginal(comparing: Boolean) {
        _uiState.update { it.copy(isComparingOriginal = comparing) }
    }

    private fun generateFilterThumbnails(source: Bitmap) {
        viewModelScope.launch(Dispatchers.Default) {
            val map = linkedMapOf<FilterPreset, Bitmap>()
            for (preset in FilterPreset.entries) {
                map[preset] = ImageRenderEngine.createFilterThumbnail(source, preset, 144)
            }
            _uiState.update { it.copy(filterThumbnails = map) }
        }
    }

    private fun defaultFormatFor(meta: ImageMetadata): OutputFormat {
        return when (meta.formatLabel) {
            "PNG" -> OutputFormat.PNG
            "WEBP" -> OutputFormat.WEBP_LOSSY
            "BMP" -> OutputFormat.BMP
            "TIFF" -> OutputFormat.TIFF
            "ICO" -> OutputFormat.ICO
            "GIF" -> if (meta.hasAlpha) OutputFormat.PNG else OutputFormat.WEBP_LOSSY
            "HEIC", "AVIF", "DNG" -> OutputFormat.JPEG
            else -> OutputFormat.JPEG
        }
    }

    fun dismissExtensionMismatchBanner() {
        _uiState.update { it.copy(isMismatchBannerDismissed = true) }
    }

    fun fixExtensionMismatch() {
        val s = _uiState.value
        val meta = s.metadata ?: return
        val mismatch = meta.extensionMismatch ?: return
        val fixedFormat = defaultFormatFor(meta)
        val baseName = meta.displayName.substringBeforeLast('.').ifBlank { "pixelia" }
        val correctedDisplayName = "$baseName.${fixedFormat.extension}"

        _uiState.update { prev ->
            prev.copy(
                metadata = meta.copy(
                    displayName = correctedDisplayName,
                    extensionMismatch = null
                ),
                exportConfig = prev.exportConfig.copy(
                    format = fixedFormat,
                    fileNamePrefix = baseName
                ),
                isMismatchBannerDismissed = true
            )
        }
        if (_uiState.value.activeTool == EditorTool.EXPORT) {
            scheduleSizeEstimate()
        }
        viewModelScope.launch {
            val isExactMatch = mismatch.actualExtension == fixedFormat.extension
            val msg = if (isExactMatch) {
                str(R.string.msg_ext_fixed, fixedFormat.displayName, fixedFormat.extension)
            } else {
                str(R.string.msg_ext_detected, mismatch.actualFormat, fixedFormat.displayName, fixedFormat.extension)
            }
            _events.emit(UiEvent.ShowMessage(msg))
        }
    }

    // --- History Management ---

    private fun currentSnapshot(): EditorStateSnapshot {
        val s = _uiState.value
        return EditorStateSnapshot(
            filter = s.filter,
            adjustments = s.adjustments,
            transform = s.transform,
            canvasFit = s.canvasFit,
            textLayers = s.textLayers,
            strokes = s.strokes,
            cutoutBackdrop = s.cutoutBackdrop,
            hasCustomMask = s.cutoutApplied
        )
    }

    private fun pushSnapshot() {
        undoStack.addLast(currentSnapshot())
        if (undoStack.size > 30) undoStack.removeFirst()
        redoStack.clear()
        updateHistoryFlags(markDirty = true)
    }

    private fun updateHistoryFlags(markDirty: Boolean = false) {
        _uiState.update {
            it.copy(
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty(),
                hasUnsavedChanges = if (markDirty) true else it.hasUnsavedChanges,
                vectorResult = if (markDirty && it.activeTool != EditorTool.VECTOR) null else it.vectorResult
            )
        }
    }

    private fun clearHistory() {
        undoStack.clear()
        redoStack.clear()
        cutoutUndoBitmaps.forEach { if (!it.isRecycled) it.recycle() }
        cutoutUndoBitmaps.clear()
        cutoutRedoBitmaps.forEach { if (!it.isRecycled) it.recycle() }
        cutoutRedoBitmaps.clear()
    }

    fun undo() {
        val prev = undoStack.removeLastOrNull() ?: return
        val curr = currentSnapshot()
        redoStack.addLast(curr)

        // Restore cutout bitmap if mask state changed
        val currentBmp = _uiState.value.workingBitmap
        val restoredBmp = if (curr.hasCustomMask && cutoutUndoBitmaps.isNotEmpty() && prev.hasCustomMask != curr.hasCustomMask) {
            currentBmp?.let { cutoutRedoBitmaps.addLast(it.copy(Bitmap.Config.ARGB_8888, true)) }
            cutoutUndoBitmaps.removeLastOrNull()
        } else if (curr.hasCustomMask && cutoutUndoBitmaps.isNotEmpty() && _uiState.value.activeTool == EditorTool.CUTOUT) {
            currentBmp?.let { cutoutRedoBitmaps.addLast(it.copy(Bitmap.Config.ARGB_8888, true)) }
            cutoutUndoBitmaps.removeLastOrNull()
        } else null

        _uiState.update {
            it.copy(
                filter = prev.filter,
                adjustments = prev.adjustments,
                transform = prev.transform,
                canvasFit = prev.canvasFit,
                textLayers = prev.textLayers,
                strokes = prev.strokes,
                cutoutBackdrop = prev.cutoutBackdrop,
                cutoutApplied = prev.hasCustomMask,
                workingBitmap = restoredBmp ?: it.workingBitmap,
                selectedTextId = it.selectedTextId?.takeIf { id -> prev.textLayers.any { l -> l.id == id } },
                vectorResult = if (it.activeTool == EditorTool.VECTOR) it.vectorResult else null
            )
        }
        updateHistoryFlags()
        if (_uiState.value.activeTool == EditorTool.EXPORT) {
            scheduleSizeEstimate()
        } else if (_uiState.value.activeTool == EditorTool.VECTOR) {
            scheduleVectorize()
        }
    }

    fun redo() {
        val next = redoStack.removeLastOrNull() ?: return
        val curr = currentSnapshot()
        undoStack.addLast(curr)

        val restoredBmp = if (cutoutRedoBitmaps.isNotEmpty() && (next.hasCustomMask != curr.hasCustomMask || _uiState.value.activeTool == EditorTool.CUTOUT)) {
            _uiState.value.workingBitmap?.let { cutoutUndoBitmaps.addLast(it.copy(Bitmap.Config.ARGB_8888, true)) }
            cutoutRedoBitmaps.removeLastOrNull()
        } else null

        _uiState.update {
            it.copy(
                filter = next.filter,
                adjustments = next.adjustments,
                transform = next.transform,
                canvasFit = next.canvasFit,
                textLayers = next.textLayers,
                strokes = next.strokes,
                cutoutBackdrop = next.cutoutBackdrop,
                cutoutApplied = next.hasCustomMask,
                workingBitmap = restoredBmp ?: it.workingBitmap,
                vectorResult = if (it.activeTool == EditorTool.VECTOR) it.vectorResult else null
            )
        }
        updateHistoryFlags()
        if (_uiState.value.activeTool == EditorTool.EXPORT) {
            scheduleSizeEstimate()
        } else if (_uiState.value.activeTool == EditorTool.VECTOR) {
            scheduleVectorize()
        }
    }

    // --- Social Canvas / Fit-to-Ratio ---

    fun setSocialRatio(preset: SocialRatioPreset) {
        if (_uiState.value.canvasFit.ratioPreset == preset) return
        pushSnapshot()
        _uiState.update { it.copy(canvasFit = it.canvasFit.copy(ratioPreset = preset)) }
        if (_uiState.value.activeTool == EditorTool.EXPORT) scheduleSizeEstimate()
    }

    fun setCanvasFillMode(mode: CanvasFillMode) {
        if (_uiState.value.canvasFit.fillMode == mode) return
        pushSnapshot()
        _uiState.update { s ->
            val shouldSwitchToPng = mode == CanvasFillMode.TRANSPARENT && s.exportConfig.format == OutputFormat.JPEG
            s.copy(
                canvasFit = s.canvasFit.copy(fillMode = mode),
                exportConfig = if (shouldSwitchToPng) s.exportConfig.copy(format = OutputFormat.PNG) else s.exportConfig
            )
        }
    }

    fun setCanvasFillColor(colorArgb: Long) {
        pushSnapshot()
        _uiState.update {
            it.copy(canvasFit = it.canvasFit.copy(fillColorArgb = colorArgb, fillMode = CanvasFillMode.COLOR))
        }
    }

    fun setCanvasGradient(index: Int) {
        pushSnapshot()
        _uiState.update {
            it.copy(canvasFit = it.canvasFit.copy(gradientIndex = index, fillMode = CanvasFillMode.GRADIENT))
        }
    }

    fun setCanvasBlurStrength(value: Float) {
        _uiState.update {
            it.copy(
                canvasFit = it.canvasFit.copy(blurStrength = value.coerceIn(0.1f, 1f)),
                hasUnsavedChanges = true
            )
        }
    }

    fun setCanvasPadding(value: Float) {
        _uiState.update {
            it.copy(
                canvasFit = it.canvasFit.copy(paddingNorm = value.coerceIn(0f, 0.28f)),
                hasUnsavedChanges = true
            )
        }
    }

    fun setCanvasCornerRadius(value: Float) {
        _uiState.update {
            it.copy(
                canvasFit = it.canvasFit.copy(cornerRadiusNorm = value.coerceIn(0f, 0.12f)),
                hasUnsavedChanges = true
            )
        }
    }

    fun resetCanvasFit() {
        if (!_uiState.value.canvasFit.isActive) return
        pushSnapshot()
        _uiState.update { it.copy(canvasFit = CanvasFitState()) }
    }

    // --- Filters & Adjustments ---

    fun selectFilter(preset: FilterPreset) {
        if (_uiState.value.filter == preset) return
        pushSnapshot()
        _uiState.update { it.copy(filter = preset) }
        if (_uiState.value.activeTool == EditorTool.EXPORT) scheduleSizeEstimate()
    }

    fun beginAdjustmentChange() {
        pushSnapshot()
    }

    fun updateAdjustments(transform: (ColorAdjustments) -> ColorAdjustments) {
        _uiState.update { it.copy(adjustments = transform(it.adjustments)) }
    }

    fun resetAdjustments() {
        if (_uiState.value.adjustments.isDefault) return
        pushSnapshot()
        _uiState.update { it.copy(adjustments = ColorAdjustments()) }
    }

    // --- Crop, Rotate & Flip ---

    fun rotate90(clockwise: Boolean = true) {
        pushSnapshot()
        _uiState.update { s ->
            val delta = if (clockwise) 90 else -90
            val nextRot = (s.transform.rotationDegrees + delta + 360) % 360
            s.copy(transform = s.transform.copy(rotationDegrees = nextRot, cropRect = NormalizedCropRect()))
        }
    }

    fun flipHorizontal() {
        pushSnapshot()
        _uiState.update { s ->
            s.copy(transform = s.transform.copy(flipHorizontal = !s.transform.flipHorizontal))
        }
    }

    fun flipVertical() {
        pushSnapshot()
        _uiState.update { s ->
            s.copy(transform = s.transform.copy(flipVertical = !s.transform.flipVertical))
        }
    }

    fun updateStraighten(degrees: Float) {
        _uiState.update { s ->
            s.copy(transform = s.transform.copy(straightenDegrees = degrees.coerceIn(-45f, 45f)))
        }
    }

    fun selectAspectPreset(preset: AspectRatioPreset) {
        pushSnapshot()
        val bmp = _uiState.value.workingBitmap ?: return
        val rot = _uiState.value.transform.rotationDegrees
        val imgW = if (rot % 180 == 90) bmp.height.toFloat() else bmp.width.toFloat()
        val imgH = if (rot % 180 == 90) bmp.width.toFloat() else bmp.height.toFloat()
        val imageAspect = imgW / imgH

        val newCrop = if (preset.ratio == null) {
            _uiState.value.transform.cropRect
        } else {
            val targetAspect = preset.ratio
            if (targetAspect > imageAspect) {
                // Fit width, trim top/bottom
                val normH = (imageAspect / targetAspect).coerceIn(0.1f, 1f)
                val padY = (1f - normH) / 2f
                NormalizedCropRect(0f, padY, 1f, 1f - padY)
            } else {
                // Fit height, trim left/right
                val normW = (targetAspect / imageAspect).coerceIn(0.1f, 1f)
                val padX = (1f - normW) / 2f
                NormalizedCropRect(padX, 0f, 1f - padX, 1f)
            }
        }
        _uiState.update {
            it.copy(transform = it.transform.copy(cropRect = newCrop, aspectPreset = preset))
        }
    }

    fun updateCropRect(rect: NormalizedCropRect) {
        _uiState.update { s ->
            s.copy(
                transform = s.transform.copy(
                    cropRect = NormalizedCropRect(
                        left = rect.left.coerceIn(0f, 0.9f),
                        top = rect.top.coerceIn(0f, 0.9f),
                        right = rect.right.coerceIn((rect.left + 0.08f).coerceAtMost(1f), 1f),
                        bottom = rect.bottom.coerceIn((rect.top + 0.08f).coerceAtMost(1f), 1f)
                    )
                )
            )
        }
    }

    fun resetTransform() {
        pushSnapshot()
        _uiState.update { it.copy(transform = TransformState()) }
    }

    // --- Background Removal (Cutout) ---

    fun setCutoutToolMode(mode: CutoutToolMode) {
        _uiState.update { it.copy(cutoutToolMode = mode) }
    }

    fun setCutoutBackdrop(backdrop: CutoutBackdrop) {
        pushSnapshot()
        _uiState.update { it.copy(cutoutBackdrop = backdrop) }
    }

    fun setCutoutTolerance(value: Float) {
        _uiState.update { it.copy(cutoutTolerance = value.coerceIn(5f, 95f)) }
    }

    fun setCutoutFeather(value: Float) {
        _uiState.update { it.copy(cutoutFeather = value.coerceIn(0f, 5f)) }
    }

    fun setCutoutBrushRadius(value: Float) {
        _uiState.update { it.copy(cutoutBrushRadiusNorm = value.coerceIn(0.015f, 0.14f)) }
    }

    fun setCutoutConnectedOnly(connected: Boolean) {
        _uiState.update { it.copy(cutoutConnectedOnly = connected) }
    }

    fun runAutoBackgroundRemoval(useSmartBorderOnly: Boolean = false) {
        val current = _uiState.value.workingBitmap ?: return
        val tol = _uiState.value.cutoutTolerance
        val feather = _uiState.value.cutoutFeather
        viewModelScope.launch {
            _uiState.update { it.copy(isProcessingCutout = true) }
            try {
                pushCutoutBitmapUndo(current)
                pushSnapshot()
                val (resultBmp, usedMl) = withContext(Dispatchers.Default) {
                    if (useSmartBorderOnly) {
                        BackgroundRemovalEngine.removeBorderBackgroundSmart(current, tol, feather) to false
                    } else {
                        val res = BackgroundRemovalEngine.removeBackgroundAuto(current, tol, feather)
                        res.bitmap to res.usedMlKit
                    }
                }
                _uiState.update { s ->
                    val shouldSwitchToPng = s.exportConfig.format == OutputFormat.JPEG
                    s.copy(
                        isProcessingCutout = false,
                        workingBitmap = resultBmp,
                        cutoutApplied = true,
                        exportConfig = if (shouldSwitchToPng) s.exportConfig.copy(format = OutputFormat.PNG) else s.exportConfig
                    )
                }
                generateFilterThumbnails(resultBmp)
                val msg = str(if (usedMl) R.string.msg_cutout_ai_done else R.string.msg_cutout_border_done)
                _events.emit(UiEvent.ShowMessage(msg))
            } catch (t: Throwable) {
                _uiState.update { it.copy(isProcessingCutout = false) }
                _events.emit(UiEvent.ShowMessage(str(R.string.msg_cutout_error), isError = true))
            }
        }
    }

    fun applyMagicWandTap(normX: Float, normY: Float) {
        val current = _uiState.value.workingBitmap ?: return
        val tol = _uiState.value.cutoutTolerance
        val feather = _uiState.value.cutoutFeather
        val connected = _uiState.value.cutoutConnectedOnly
        viewModelScope.launch {
            _uiState.update { it.copy(isProcessingCutout = true) }
            try {
                pushCutoutBitmapUndo(current)
                pushSnapshot()
                val result = withContext(Dispatchers.Default) {
                    BackgroundRemovalEngine.magicWandRemove(
                        source = current,
                        normX = normX,
                        normY = normY,
                        tolerance = tol,
                        feather = feather,
                        connectedOnly = connected
                    )
                }
                _uiState.update { s ->
                    val shouldSwitchToPng = s.exportConfig.format == OutputFormat.JPEG
                    s.copy(
                        isProcessingCutout = false,
                        workingBitmap = result,
                        cutoutApplied = true,
                        exportConfig = if (shouldSwitchToPng) s.exportConfig.copy(format = OutputFormat.PNG) else s.exportConfig
                    )
                }
            } catch (_: Throwable) {
                _uiState.update { it.copy(isProcessingCutout = false) }
            }
        }
    }

    fun startCutoutBrushStroke() {
        val current = _uiState.value.workingBitmap ?: return
        pushCutoutBitmapUndo(current)
        pushSnapshot()
    }

    fun applyCutoutBrushPoint(normX: Float, normY: Float, isErase: Boolean, pressureScale: Float = 1f) {
        val current = _uiState.value.workingBitmap ?: return
        val original = _uiState.value.originalBitmap ?: return
        val radius = (_uiState.value.cutoutBrushRadiusNorm * pressureScale).coerceIn(0.006f, 0.16f)
        BackgroundRemovalEngine.applyBrushCutout(current, original, normX, normY, radius, isErase)
        // Trigger clean recomposition with a shallow copy token via timestamp/clone? Using workingBitmap copy in state avoids stale Canvas draw
        _uiState.update { s ->
            s.copy(
                workingBitmap = current.copy(Bitmap.Config.ARGB_8888, true),
                cutoutApplied = true
            )
        }
    }

    fun resetCutoutMask() {
        val original = _uiState.value.originalBitmap ?: return
        val current = _uiState.value.workingBitmap ?: return
        pushCutoutBitmapUndo(current)
        pushSnapshot()
        val restored = original.copy(Bitmap.Config.ARGB_8888, true)
        _uiState.update {
            it.copy(
                workingBitmap = restored,
                cutoutApplied = false,
                cutoutBackdrop = CutoutBackdrop.TRANSPARENT
            )
        }
        generateFilterThumbnails(restored)
    }

    private fun pushCutoutBitmapUndo(current: Bitmap) {
        cutoutUndoBitmaps.addLast(current.copy(Bitmap.Config.ARGB_8888, true))
        while (cutoutUndoBitmaps.size > maxCutoutUndo) {
            val evicted = cutoutUndoBitmaps.removeFirst()
            if (!evicted.isRecycled) evicted.recycle()
        }
        cutoutRedoBitmaps.forEach { if (!it.isRecycled) it.recycle() }
        cutoutRedoBitmaps.clear()
    }

    // --- Text Layers ---

    fun addTextLayer(text: String) {
        pushSnapshot()
        val newLayer = TextLayer(
            text = text.ifBlank { "Pixelia" },
            normX = 0.5f,
            normY = 0.45f,
            colorArgb = 0xFFFFFFFFL,
            fontOption = TextFontOption.SPACE_GROTESK
        )
        _uiState.update {
            it.copy(
                textLayers = it.textLayers + newLayer,
                selectedTextId = newLayer.id
            )
        }
    }

    fun selectTextLayer(id: String?) {
        _uiState.update { it.copy(selectedTextId = id) }
    }

    fun updateSelectedText(transform: (TextLayer) -> TextLayer) {
        val id = _uiState.value.selectedTextId ?: return
        _uiState.update { s ->
            s.copy(textLayers = s.textLayers.map { if (it.id == id) transform(it) else it })
        }
    }

    fun duplicateSelectedText() {
        val id = _uiState.value.selectedTextId ?: return
        val source = _uiState.value.textLayers.find { it.id == id } ?: return
        pushSnapshot()
        val copy = source.copy(
            id = java.util.UUID.randomUUID().toString(),
            normX = (source.normX + 0.05f).coerceIn(0.1f, 0.9f),
            normY = (source.normY + 0.05f).coerceIn(0.1f, 0.9f)
        )
        _uiState.update {
            it.copy(textLayers = it.textLayers + copy, selectedTextId = copy.id)
        }
    }

    fun deleteSelectedText() {
        val id = _uiState.value.selectedTextId ?: return
        pushSnapshot()
        _uiState.update { s ->
            s.copy(
                textLayers = s.textLayers.filterNot { it.id == id },
                selectedTextId = null
            )
        }
    }

    fun setTextFont(font: TextFontOption) = updateSelectedText { it.copy(fontOption = font) }
    fun setTextBgStyle(style: TextBgStyle) = updateSelectedText { it.copy(bgStyle = style) }
    fun setTextAlign(align: TextAlignOption) = updateSelectedText { it.copy(align = align) }
    fun toggleTextBold() = updateSelectedText { it.copy(isBold = !it.isBold) }

    // --- Freehand Drawing ---

    fun setBrushType(type: BrushType) {
        _uiState.update { it.copy(brushType = type) }
    }

    fun setBrushColor(colorArgb: Long) {
        _uiState.update {
            it.copy(
                brushColorArgb = colorArgb,
                brushType = if (it.brushType == BrushType.ERASER) BrushType.PEN else it.brushType
            )
        }
    }

    fun setBrushWidth(norm: Float) {
        _uiState.update { it.copy(brushWidthNorm = norm.coerceIn(0.005f, 0.055f)) }
    }

    fun setBrushAlpha(alpha: Float) {
        _uiState.update { it.copy(brushAlpha = alpha.coerceIn(0.2f, 1f)) }
    }

    fun startStroke(point: NormPoint) {
        val s = _uiState.value
        val stroke = DrawStroke(
            points = listOf(point),
            colorArgb = s.brushColorArgb,
            strokeWidthNorm = s.brushWidthNorm,
            alpha = s.brushAlpha,
            brushType = s.brushType
        )
        _uiState.update { it.copy(activeStroke = stroke) }
    }

    fun appendStrokePoint(point: NormPoint) {
        _uiState.update { s ->
            val current = s.activeStroke ?: return@update s
            s.copy(activeStroke = current.copy(points = current.points + point))
        }
    }

    fun finishStroke() {
        val finished = _uiState.value.activeStroke ?: return
        pushSnapshot()
        _uiState.update { s ->
            s.copy(
                strokes = s.strokes + finished,
                activeStroke = null
            )
        }
    }

    fun clearAllStrokes() {
        if (_uiState.value.strokes.isEmpty()) return
        pushSnapshot()
        _uiState.update { it.copy(strokes = emptyList(), activeStroke = null) }
    }

    // --- Export, Conversion & Compression ---

    fun updateExportFormat(format: OutputFormat) {
        _uiState.update { it.copy(exportConfig = it.exportConfig.copy(format = format)) }
        scheduleSizeEstimate()
    }

    fun updateExportQuality(quality: Int) {
        _uiState.update { it.copy(exportConfig = it.exportConfig.copy(quality = quality.coerceIn(10, 100))) }
        scheduleSizeEstimate()
    }

    fun updateExportResizePreset(preset: ResizePreset) {
        _uiState.update { it.copy(exportConfig = it.exportConfig.copy(resizePreset = preset)) }
        scheduleSizeEstimate()
    }

    fun updateExportPdfPageSize(pageSize: PdfPageSize) {
        _uiState.update { it.copy(exportConfig = it.exportConfig.copy(pdfPageSize = pageSize)) }
        scheduleSizeEstimate()
    }

    fun updateExportFlattenColor(colorArgb: Long) {
        _uiState.update { it.copy(exportConfig = it.exportConfig.copy(flattenColorArgb = colorArgb)) }
        scheduleSizeEstimate()
    }

    fun updateExportPrefix(prefix: String) {
        _uiState.update { it.copy(exportConfig = it.exportConfig.copy(fileNamePrefix = prefix)) }
    }

    private fun computeOutputDimensions(state: EditorUiState): Pair<Int, Int> {
        val bmp = state.workingBitmap ?: return 0 to 0
        val rot = state.transform.rotationDegrees
        val baseW = if (rot % 180 == 90) bmp.height else bmp.width
        val baseH = if (rot % 180 == 90) bmp.width else bmp.height
        val croppedW = (baseW * state.transform.cropRect.width).roundToInt().coerceAtLeast(1)
        val croppedH = (baseH * state.transform.cropRect.height).roundToInt().coerceAtLeast(1)
        val (canvasW, canvasH) = ImageRenderEngine.computeCanvasDimensions(croppedW, croppedH, state.canvasFit)
        val (scaledW, scaledH) = CustomImageEncoders.calculateTargetSize(
            canvasW,
            canvasH,
            state.exportConfig.resizePreset.maxDimension,
            state.exportConfig.resizePreset.scaleFactor
        )
        return if (state.exportConfig.format == OutputFormat.ICO) {
            val icoMax = 256
            val (iw, ih) = CustomImageEncoders.calculateTargetSize(scaledW, scaledH, icoMax, null)
            iw to ih
        } else {
            scaledW to scaledH
        }
    }

    private fun scheduleSizeEstimate() {
        sizeEstimateJob?.cancel()
        sizeEstimateJob = viewModelScope.launch {
            val s = _uiState.value
            val source = s.workingBitmap ?: return@launch
            val (tw, th) = computeOutputDimensions(s)
            _uiState.update { it.copy(isEstimatingSize = true, estimatedOutputWidth = tw, estimatedOutputHeight = th) }
            delay(200)
            try {
                val rendered = withContext(Dispatchers.Default) {
                    ImageRenderEngine.renderFinalBitmap(
                        context = getApplication(),
                        source = source,
                        transform = s.transform,
                        canvasFit = s.canvasFit,
                        filter = s.filter,
                        adjustments = s.adjustments,
                        cutoutBackdrop = s.cutoutBackdrop,
                        strokes = s.strokes,
                        textLayers = s.textLayers,
                        targetWidth = tw,
                        targetHeight = th
                    )
                }
                val bytes = ExportManager.estimateEncodedSize(
                    bitmap = rendered,
                    format = s.exportConfig.format,
                    quality = s.exportConfig.quality,
                    flattenColorArgb = s.exportConfig.flattenColorArgb.toInt(),
                    pdfPageSize = s.exportConfig.pdfPageSize
                )
                if (!rendered.isRecycled) rendered.recycle()
                _uiState.update {
                    it.copy(
                        isEstimatingSize = false,
                        estimatedOutputBytes = bytes,
                        estimatedOutputWidth = tw,
                        estimatedOutputHeight = th
                    )
                }
            } catch (_: Throwable) {
                _uiState.update { it.copy(isEstimatingSize = false) }
            }
        }
    }

    fun exportToGallery() {
        val s = _uiState.value
        val source = s.workingBitmap ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isExporting = true) }
            try {
                val (tw, th) = computeOutputDimensions(s)
                val rendered = withContext(Dispatchers.Default) {
                    ImageRenderEngine.renderFinalBitmap(
                        context = getApplication(),
                        source = source,
                        transform = s.transform,
                        canvasFit = s.canvasFit,
                        filter = s.filter,
                        adjustments = s.adjustments,
                        cutoutBackdrop = s.cutoutBackdrop,
                        strokes = s.strokes,
                        textLayers = s.textLayers,
                        targetWidth = tw,
                        targetHeight = th
                    )
                }
                val exported = ExportManager.saveToGallery(getApplication(), rendered, s.exportConfig)
                if (!rendered.isRecycled) rendered.recycle()
                _uiState.update {
                    it.copy(
                        isExporting = false,
                        hasUnsavedChanges = false
                    )
                }
                val sizeStr = ImageDecoderUtil.formatByteSize(exported.fileSizeBytes)
                val msg = if (s.exportConfig.format == OutputFormat.PDF) {
                    str(R.string.msg_pdf_saved_downloads, sizeStr)
                } else {
                    str(R.string.msg_saved_format, exported.formatLabel, sizeStr)
                }
                _events.emit(UiEvent.ShowMessage(msg))
            } catch (t: Throwable) {
                _uiState.update { it.copy(isExporting = false) }
                _events.emit(
                    UiEvent.ShowMessage(
                        str(R.string.msg_save_error, t.localizedMessage ?: str(R.string.msg_generic_error)),
                        isError = true
                    )
                )
            }
        }
    }

    fun requestSaveAs() {
        val s = _uiState.value
        val suggested = ExportManager.suggestFileName(
            s.exportConfig.fileNamePrefix,
            s.exportConfig.format
        )
        viewModelScope.launch {
            if (s.exportConfig.format == OutputFormat.PDF) {
                _events.emit(UiEvent.LaunchSavePdfAs(suggested))
            } else {
                _events.emit(UiEvent.LaunchSaveAs(suggested, s.exportConfig.format.mimeType))
            }
        }
    }

    fun exportToUri(targetUri: Uri) {
        val s = _uiState.value
        val source = s.workingBitmap ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isExporting = true) }
            try {
                val (tw, th) = computeOutputDimensions(s)
                val rendered = withContext(Dispatchers.Default) {
                    ImageRenderEngine.renderFinalBitmap(
                        context = getApplication(),
                        source = source,
                        transform = s.transform,
                        canvasFit = s.canvasFit,
                        filter = s.filter,
                        adjustments = s.adjustments,
                        cutoutBackdrop = s.cutoutBackdrop,
                        strokes = s.strokes,
                        textLayers = s.textLayers,
                        targetWidth = tw,
                        targetHeight = th
                    )
                }
                val name = ExportManager.suggestFileName(s.exportConfig.fileNamePrefix, s.exportConfig.format)
                val exported = ExportManager.saveToDocumentUri(getApplication(), rendered, s.exportConfig, targetUri, name)
                if (!rendered.isRecycled) rendered.recycle()
                _uiState.update {
                    it.copy(
                        isExporting = false,
                        hasUnsavedChanges = false
                    )
                }
                _events.emit(
                    UiEvent.ShowMessage(
                        str(
                            R.string.msg_exported_format,
                            exported.formatLabel,
                            ImageDecoderUtil.formatByteSize(exported.fileSizeBytes)
                        )
                    )
                )
            } catch (t: Throwable) {
                _uiState.update { it.copy(isExporting = false) }
                _events.emit(UiEvent.ShowMessage(str(R.string.msg_save_file_error), isError = true))
            }
        }
    }

    fun shareCurrentImage() {
        val s = _uiState.value
        val source = s.workingBitmap ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isExporting = true) }
            try {
                val (tw, th) = computeOutputDimensions(s)
                val rendered = withContext(Dispatchers.Default) {
                    ImageRenderEngine.renderFinalBitmap(
                        context = getApplication(),
                        source = source,
                        transform = s.transform,
                        canvasFit = s.canvasFit,
                        filter = s.filter,
                        adjustments = s.adjustments,
                        cutoutBackdrop = s.cutoutBackdrop,
                        strokes = s.strokes,
                        textLayers = s.textLayers,
                        targetWidth = tw,
                        targetHeight = th
                    )
                }
                val intent = ExportManager.prepareShareIntent(getApplication(), rendered, s.exportConfig)
                if (!rendered.isRecycled) rendered.recycle()
                _uiState.update { it.copy(isExporting = false) }
                _events.emit(UiEvent.LaunchShare(intent))
            } catch (_: Throwable) {
                _uiState.update { it.copy(isExporting = false) }
                _events.emit(UiEvent.ShowMessage(str(R.string.msg_share_prep_error), isError = true))
            }
        }
    }

    // --- Vectorization (Raster to real SVG) ---

    fun updateVectorMode(mode: VectorMode) {
        _uiState.update { it.copy(vectorConfig = it.vectorConfig.copy(mode = mode)) }
        scheduleVectorize()
    }

    fun updateVectorColorCount(count: Int) {
        _uiState.update { it.copy(vectorConfig = it.vectorConfig.copy(colorCount = count.coerceIn(2, 12))) }
        scheduleVectorize()
    }

    fun updateVectorThreshold(threshold: Int) {
        _uiState.update { it.copy(vectorConfig = it.vectorConfig.copy(threshold = threshold.coerceIn(20, 235))) }
        scheduleVectorize()
    }

    fun updateVectorDetail(detail: Float) {
        _uiState.update { it.copy(vectorConfig = it.vectorConfig.copy(detail = detail.coerceIn(0.15f, 1f))) }
        scheduleVectorize()
    }

    fun updateVectorSmoothness(smoothness: Float) {
        _uiState.update { it.copy(vectorConfig = it.vectorConfig.copy(smoothness = smoothness.coerceIn(0f, 1f))) }
        scheduleVectorize()
    }

    fun updateVectorRemoveBg(remove: Boolean) {
        _uiState.update { it.copy(vectorConfig = it.vectorConfig.copy(removeBackground = remove)) }
        scheduleVectorize()
    }

    fun scheduleVectorize() {
        vectorizeJob?.cancel()
        vectorizeJob = viewModelScope.launch {
            val s = _uiState.value
            val source = s.workingBitmap ?: return@launch
            _uiState.update { it.copy(isVectorizing = true) }
            delay(180)
            try {
                val result = withContext(Dispatchers.Default) {
                    val prepared = ImageRenderEngine.renderFinalBitmap(
                        context = getApplication(),
                        source = source,
                        transform = s.transform,
                        canvasFit = s.canvasFit,
                        filter = s.filter,
                        adjustments = s.adjustments,
                        cutoutBackdrop = s.cutoutBackdrop,
                        strokes = s.strokes,
                        textLayers = s.textLayers,
                        targetWidth = null,
                        targetHeight = null
                    )
                    val vec = VectorizeEngine.vectorize(prepared, s.vectorConfig)
                    if (!prepared.isRecycled) prepared.recycle()
                    vec
                }
                _uiState.update { it.copy(isVectorizing = false, vectorResult = result) }
            } catch (_: Throwable) {
                _uiState.update { it.copy(isVectorizing = false) }
                _events.emit(UiEvent.ShowMessage(str(R.string.msg_vectorize_error), isError = true))
            }
        }
    }

    fun exportSvgToDownloads() {
        val result = _uiState.value.vectorResult ?: return
        val prefix = _uiState.value.exportConfig.fileNamePrefix
        viewModelScope.launch {
            _uiState.update { it.copy(isExporting = true) }
            try {
                val exported = ExportManager.saveSvgToDownloads(
                    context = getApplication(),
                    svgContent = result.svgContent,
                    prefix = prefix,
                    width = result.width,
                    height = result.height
                )
                _uiState.update {
                    it.copy(
                        isExporting = false,
                        hasUnsavedChanges = false
                    )
                }
                _events.emit(
                    UiEvent.ShowMessage(
                        str(R.string.msg_svg_saved_downloads, ImageDecoderUtil.formatByteSize(exported.fileSizeBytes))
                    )
                )
            } catch (t: Throwable) {
                _uiState.update { it.copy(isExporting = false) }
                _events.emit(
                    UiEvent.ShowMessage(
                        str(R.string.msg_svg_save_error, t.localizedMessage ?: str(R.string.msg_generic_error)),
                        isError = true
                    )
                )
            }
        }
    }

    fun requestSaveSvgAs() {
        val prefix = _uiState.value.exportConfig.fileNamePrefix.ifBlank { "pixelia" }
        viewModelScope.launch {
            _events.emit(UiEvent.LaunchSaveSvgAs("${prefix}_vector.svg"))
        }
    }

    fun exportSvgToUri(targetUri: Uri) {
        val result = _uiState.value.vectorResult ?: return
        val prefix = _uiState.value.exportConfig.fileNamePrefix.ifBlank { "pixelia" }
        viewModelScope.launch {
            _uiState.update { it.copy(isExporting = true) }
            try {
                val exported = ExportManager.saveSvgToUri(
                    context = getApplication(),
                    svgContent = result.svgContent,
                    targetUri = targetUri,
                    displayName = "${prefix}_vector.svg",
                    width = result.width,
                    height = result.height
                )
                _uiState.update {
                    it.copy(
                        isExporting = false,
                        hasUnsavedChanges = false
                    )
                }
                _events.emit(
                    UiEvent.ShowMessage(
                        str(R.string.msg_svg_exported, ImageDecoderUtil.formatByteSize(exported.fileSizeBytes))
                    )
                )
            } catch (_: Throwable) {
                _uiState.update { it.copy(isExporting = false) }
                _events.emit(UiEvent.ShowMessage(str(R.string.msg_svg_save_failed), isError = true))
            }
        }
    }

    fun shareSvg() {
        val result = _uiState.value.vectorResult ?: return
        val prefix = _uiState.value.exportConfig.fileNamePrefix
        viewModelScope.launch {
            _uiState.update { it.copy(isExporting = true) }
            try {
                val intent = ExportManager.prepareSvgShareIntent(getApplication(), result.svgContent, prefix)
                _uiState.update { it.copy(isExporting = false) }
                _events.emit(UiEvent.LaunchShare(intent))
            } catch (_: Throwable) {
                _uiState.update { it.copy(isExporting = false) }
                _events.emit(UiEvent.ShowMessage(str(R.string.msg_svg_share_error), isError = true))
            }
        }
    }

    // --- Multi-Image PDF Builder ---

    fun openMultiPdfScreen(initialUris: List<Uri> = emptyList()) {
        _uiState.update { it.copy(screen = AppScreen.MULTI_PDF) }
        if (initialUris.isNotEmpty()) {
            addMultiPdfUris(initialUris, replaceExisting = true)
        }
    }

    fun openMultiPdfFromCurrentImage() {
        val currentUri = _uiState.value.metadata?.sourceUri
        _uiState.update { it.copy(screen = AppScreen.MULTI_PDF) }
        if (currentUri != null) {
            addMultiPdfUris(listOf(currentUri), replaceExisting = true)
        }
    }

    fun addMultiPdfUris(uris: List<Uri>, replaceExisting: Boolean = false) {
        if (uris.isEmpty()) return
        val newItems = uris.map { uri ->
            MultiPdfPageItem(
                uri = uri,
                displayName = str(R.string.default_image_name),
                thumbnail = null
            )
        }
        _uiState.update { s ->
            val updated = if (replaceExisting) newItems else s.multiPdfPages + newItems
            s.copy(
                screen = AppScreen.MULTI_PDF,
                multiPdfPages = updated
            )
        }
        // Load display names and thumbnails asynchronously so UI stays snappy
        val app = getApplication<Application>()
        viewModelScope.launch {
            newItems.forEach { placeholder ->
                val (name, thumb) = withContext(Dispatchers.IO) {
                    val dn = ImageDecoderUtil.queryDisplayName(app, placeholder.uri)
                    val bm = ImageDecoderUtil.loadThumbnailFromUri(app, placeholder.uri, maxDim = 360)
                    dn to bm
                }
                _uiState.update { s ->
                    s.copy(
                        multiPdfPages = s.multiPdfPages.map { item ->
                            if (item.id == placeholder.id) {
                                item.copy(displayName = name, thumbnail = thumb)
                            } else item
                        }
                    )
                }
            }
        }
    }

    fun moveMultiPdfPage(fromIndex: Int, toIndex: Int) {
        _uiState.update { s ->
            val list = s.multiPdfPages.toMutableList()
            if (fromIndex !in list.indices || toIndex !in list.indices || fromIndex == toIndex) {
                return@update s
            }
            val item = list.removeAt(fromIndex)
            list.add(toIndex, item)
            s.copy(multiPdfPages = list)
        }
    }

    fun removeMultiPdfPage(id: String) {
        _uiState.update { s ->
            s.copy(multiPdfPages = s.multiPdfPages.filterNot { it.id == id })
        }
    }

    fun clearMultiPdfPages() {
        _uiState.update { it.copy(multiPdfPages = emptyList()) }
    }

    fun updateMultiPdfPageSize(size: PdfPageSize) {
        _uiState.update { it.copy(multiPdfPageSize = size) }
    }

    fun updateMultiPdfQuality(quality: Int) {
        _uiState.update { it.copy(multiPdfQuality = quality.coerceIn(20, 100)) }
    }

    fun updateMultiPdfFlattenColor(argb: Long) {
        _uiState.update { it.copy(multiPdfFlattenColorArgb = argb) }
    }

    fun updateMultiPdfFileName(name: String) {
        _uiState.update { it.copy(multiPdfFileName = name) }
    }

    fun exportMultiPdfToDownloads() {
        val s = _uiState.value
        val uris = s.multiPdfPages.map { it.uri }
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isExporting = true) }
            try {
                val defaultPdfName = str(R.string.default_multi_pdf_name)
                val exported = ExportManager.saveMultiPdfToDownloads(
                    context = getApplication(),
                    uris = uris,
                    prefix = s.multiPdfFileName.ifBlank { defaultPdfName },
                    quality = s.multiPdfQuality,
                    pageSize = s.multiPdfPageSize,
                    flattenColorArgb = s.multiPdfFlattenColorArgb.toInt()
                )
                _uiState.update { it.copy(isExporting = false) }
                _events.emit(
                    UiEvent.ShowMessage(
                        str(
                            R.string.msg_multi_pdf_saved,
                            uris.size,
                            ImageDecoderUtil.formatByteSize(exported.fileSizeBytes)
                        )
                    )
                )
            } catch (t: Throwable) {
                _uiState.update { it.copy(isExporting = false) }
                _events.emit(
                    UiEvent.ShowMessage(
                        str(R.string.msg_multi_pdf_create_error, t.localizedMessage ?: str(R.string.msg_generic_error)),
                        isError = true
                    )
                )
            }
        }
    }

    fun requestSaveMultiPdfAs() {
        val s = _uiState.value
        if (s.multiPdfPages.isEmpty()) return
        val stem = s.multiPdfFileName.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { str(R.string.default_multi_pdf_name) }
        viewModelScope.launch {
            _events.emit(UiEvent.LaunchSaveMultiPdfAs("$stem.pdf"))
        }
    }

    fun exportMultiPdfToUri(targetUri: Uri) {
        val s = _uiState.value
        val uris = s.multiPdfPages.map { it.uri }
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isExporting = true) }
            try {
                val stem = s.multiPdfFileName.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { str(R.string.default_multi_pdf_name) }
                val exported = ExportManager.saveMultiPdfToUri(
                    context = getApplication(),
                    uris = uris,
                    targetUri = targetUri,
                    displayName = "$stem.pdf",
                    quality = s.multiPdfQuality,
                    pageSize = s.multiPdfPageSize,
                    flattenColorArgb = s.multiPdfFlattenColorArgb.toInt()
                )
                _uiState.update { it.copy(isExporting = false) }
                _events.emit(
                    UiEvent.ShowMessage(
                        str(
                            R.string.msg_multi_pdf_exported,
                            uris.size,
                            ImageDecoderUtil.formatByteSize(exported.fileSizeBytes)
                        )
                    )
                )
            } catch (t: Throwable) {
                _uiState.update { it.copy(isExporting = false) }
                _events.emit(
                    UiEvent.ShowMessage(
                        str(R.string.msg_multi_pdf_save_error, t.localizedMessage ?: str(R.string.msg_generic_error)),
                        isError = true
                    )
                )
            }
        }
    }

    fun shareMultiPdf() {
        val s = _uiState.value
        val uris = s.multiPdfPages.map { it.uri }
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isExporting = true) }
            try {
                val intent = ExportManager.prepareMultiPdfShareIntent(
                    context = getApplication(),
                    uris = uris,
                    prefix = s.multiPdfFileName.ifBlank { str(R.string.default_multi_pdf_name) },
                    quality = s.multiPdfQuality,
                    pageSize = s.multiPdfPageSize,
                    flattenColorArgb = s.multiPdfFlattenColorArgb.toInt()
                )
                _uiState.update { it.copy(isExporting = false) }
                _events.emit(UiEvent.LaunchShare(intent))
            } catch (t: Throwable) {
                _uiState.update { it.copy(isExporting = false) }
                _events.emit(
                    UiEvent.ShowMessage(
                        str(R.string.msg_multi_pdf_share_error, t.localizedMessage ?: str(R.string.msg_generic_error)),
                        isError = true
                    )
                )
            }
        }
    }
}
