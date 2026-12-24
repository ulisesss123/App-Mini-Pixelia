package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Compare
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.FilterVintage
import androidx.compose.material.icons.rounded.Output
import androidx.compose.material.icons.rounded.Polyline
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Title
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.engine.ImageDecoderUtil
import com.example.model.EditorTool
import com.example.ui.components.AdjustmentsPanel
import com.example.ui.components.CanvasFitPanel
import com.example.ui.components.CropPanel
import com.example.ui.components.CutoutPanel
import com.example.ui.components.DrawPanel
import com.example.ui.components.ExportPanel
import com.example.ui.components.FiltersPanel
import com.example.ui.components.TextPanel
import com.example.ui.components.VectorPanel
import com.example.ui.theme.ElevatedCard
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.SlateSurface
import com.example.ui.theme.StudioAmber
import com.example.ui.theme.StudioCyan
import com.example.ui.theme.StudioRose
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.EditorUiState
import com.example.viewmodel.EditorViewModel
import kotlinx.coroutines.delay

@Composable
fun EditorScreen(
    state: EditorUiState,
    viewModel: EditorViewModel,
    onBack: () -> Unit
) {
    var showExitConfirmDialog by remember { mutableStateOf(false) }
    var previewKind by remember { mutableStateOf(CanvasPreviewKind.NONE) }
    var previewDragging by remember { mutableStateOf(false) }
    var previewNonce by remember { mutableStateOf(0) }

    val triggerPreview: (CanvasPreviewKind, Boolean) -> Unit = { kind, isDragging ->
        previewKind = kind
        previewDragging = isDragging
        previewNonce++
    }

    LaunchedEffect(previewKind, previewDragging, previewNonce) {
        if (!previewDragging && previewKind != CanvasPreviewKind.NONE) {
            delay(950)
            previewKind = CanvasPreviewKind.NONE
        }
    }

    LaunchedEffect(state.activeTool) {
        previewKind = CanvasPreviewKind.NONE
        previewDragging = false
    }

    val handleBackAttempt: () -> Unit = {
        if (state.hasUnsavedChanges) {
            showExitConfirmDialog = true
        } else {
            onBack()
        }
    }

    BackHandler { handleBackAttempt() }

    if (showExitConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showExitConfirmDialog = false },
            containerColor = ElevatedCard,
            title = { Text(stringResource(R.string.exit_dialog_title), color = TextPrimary) },
            text = {
                Text(
                    text = stringResource(R.string.exit_dialog_message),
                    color = TextSecondary,
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showExitConfirmDialog = false
                        viewModel.selectTool(EditorTool.EXPORT)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = StudioCyan,
                        contentColor = ObsidianBg
                    ),
                    modifier = Modifier.testTag("exit_dialog_export_button")
                ) {
                    Text(stringResource(R.string.tool_export))
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(
                        onClick = { showExitConfirmDialog = false },
                        modifier = Modifier.testTag("exit_dialog_cancel_button")
                    ) {
                        Text(stringResource(R.string.exit_dialog_keep_editing), color = TextSecondary)
                    }
                    TextButton(
                        onClick = {
                            showExitConfirmDialog = false
                            onBack()
                        },
                        modifier = Modifier.testTag("exit_dialog_discard_button")
                    ) {
                        Text(stringResource(R.string.exit_dialog_discard), color = StudioRose)
                    }
                }
            }
        )
    }

    val compareInteraction = remember { MutableInteractionSource() }
    val isComparePressed by compareInteraction.collectIsPressedAsState()
    LaunchedEffect(isComparePressed) {
        viewModel.setComparingOriginal(isComparePressed)
    }

    val keyboardFocusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        try { keyboardFocusRequester.requestFocus() } catch (_: Throwable) {}
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .windowInsetsPadding(WindowInsets.statusBars)
            .navigationBarsPadding()
            .focusRequester(keyboardFocusRequester)
            .focusable()
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                val mod = event.isCtrlPressed || event.isMetaPressed
                when {
                    mod && event.key == Key.Z && event.isShiftPressed -> {
                        if (state.canRedo) viewModel.redo()
                        true
                    }
                    mod && event.key == Key.Y -> {
                        if (state.canRedo) viewModel.redo()
                        true
                    }
                    mod && event.key == Key.Z -> {
                        if (state.canUndo) viewModel.undo()
                        true
                    }
                    mod && event.key == Key.S -> {
                        if (state.activeTool == EditorTool.EXPORT) {
                            viewModel.exportToGallery()
                        } else {
                            viewModel.selectTool(EditorTool.EXPORT)
                        }
                        true
                    }
                    event.key == Key.Escape -> {
                        handleBackAttempt()
                        true
                    }
                    else -> false
                }
            }
    ) {
        val isThreePane = maxWidth >= 840.dp || (maxWidth >= 700.dp && maxWidth > maxHeight)
        val isSidePanel = maxWidth >= 600.dp
        val inspectorWidth = when {
            maxWidth >= 1080.dp -> 352.dp
            maxWidth >= 840.dp -> 320.dp
            maxWidth >= 700.dp -> 304.dp
            else -> 276.dp
        }

        Column(modifier = Modifier.fillMaxSize()) {
            // Top Studio Toolbar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(58.dp)
                    .background(SlateSurface)
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = handleBackAttempt,
                    modifier = Modifier.testTag("editor_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.action_back),
                        tint = TextPrimary
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = state.metadata?.displayName ?: stringResource(R.string.editor_default_title),
                        style = MaterialTheme.typography.titleSmall,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    state.metadata?.let { meta ->
                        Text(
                            text = "${meta.formatLabel} · ${meta.width}×${meta.height} · ${ImageDecoderUtil.formatByteSize(meta.fileSizeBytes)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary,
                            maxLines = 1
                        )
                    }
                }

                IconButton(
                    onClick = { viewModel.undo() },
                    enabled = state.canUndo,
                    modifier = Modifier.testTag("editor_undo_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Undo,
                        contentDescription = stringResource(R.string.action_undo),
                        tint = if (state.canUndo) TextPrimary else TextSecondary.copy(alpha = 0.35f)
                    )
                }
                IconButton(
                    onClick = { viewModel.redo() },
                    enabled = state.canRedo,
                    modifier = Modifier.testTag("editor_redo_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Redo,
                        contentDescription = stringResource(R.string.action_redo),
                        tint = if (state.canRedo) TextPrimary else TextSecondary.copy(alpha = 0.35f)
                    )
                }

                // Press-and-hold compare original button
                Surface(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(
                            interactionSource = compareInteraction,
                            indication = null
                        ) {}
                        .testTag("editor_compare_button"),
                    color = if (isComparePressed) StudioCyan.copy(alpha = 0.22f) else Color.Transparent,
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Box(modifier = Modifier.padding(10.dp), contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Compare,
                            contentDescription = stringResource(R.string.action_compare),
                            tint = if (isComparePressed) StudioCyan else TextPrimary,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                }

                IconButton(
                    onClick = { viewModel.shareCurrentImage() },
                    modifier = Modifier.testTag("editor_quick_share_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Share,
                        contentDescription = stringResource(R.string.action_share),
                        tint = StudioCyan
                    )
                }
            }

            HorizontalDivider(color = HairlineBorder, thickness = 1.dp)

            val mismatch = state.metadata?.extensionMismatch
            AnimatedVisibility(
                visible = mismatch != null && !state.isMismatchBannerDismissed,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                if (mismatch != null) {
                    Surface(
                        color = StudioAmber.copy(alpha = 0.14f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("extension_mismatch_banner")
                    ) {
                        Column {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 14.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.WarningAmber,
                                    contentDescription = stringResource(R.string.cd_extension_warning),
                                    tint = StudioAmber,
                                    modifier = Modifier.size(20.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(
                                            R.string.mismatch_banner_title,
                                            mismatch.declaredExtension,
                                            mismatch.actualFormat
                                        ),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = StudioAmber,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = stringResource(
                                            R.string.mismatch_banner_desc,
                                            mismatch.actualFormat
                                        ),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextPrimary.copy(alpha = 0.85f),
                                        maxLines = 2
                                    )
                                }
                                Button(
                                    onClick = viewModel::fixExtensionMismatch,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = StudioAmber,
                                        contentColor = ObsidianBg
                                    ),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("fix_extension_button")
                                ) {
                                    Text(stringResource(R.string.action_fix), style = MaterialTheme.typography.labelMedium)
                                }
                                IconButton(
                                    onClick = viewModel::dismissExtensionMismatchBanner,
                                    modifier = Modifier.testTag("dismiss_mismatch_banner_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = stringResource(R.string.action_dismiss_notice),
                                        tint = TextSecondary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            HorizontalDivider(color = StudioAmber.copy(alpha = 0.35f), thickness = 1.dp)
                        }
                    }
                }
            }

            if (isSidePanel) {
                // Canonical Tablet / Foldable Layout: Canvas + Side Inspector (+ Vertical Tool Rail on wide screens)
                Row(modifier = Modifier.weight(1f)) {
                    EditorCanvas(
                        state = state,
                        previewKind = previewKind,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        onCropChange = viewModel::updateCropRect,
                        onCutoutWandTap = viewModel::applyMagicWandTap,
                        onCutoutBrushStart = viewModel::startCutoutBrushStroke,
                        onCutoutBrushPoint = viewModel::applyCutoutBrushPoint,
                        onDrawStart = viewModel::startStroke,
                        onDrawMove = viewModel::appendStrokePoint,
                        onDrawEnd = viewModel::finishStroke,
                        onSelectText = viewModel::selectTextLayer,
                        onMoveText = { id, dx, dy ->
                            viewModel.selectTextLayer(id)
                            viewModel.updateSelectedText {
                                it.copy(
                                    normX = (it.normX + dx).coerceIn(0.05f, 0.95f),
                                    normY = (it.normY + dy).coerceIn(0.05f, 0.95f)
                                )
                            }
                        }
                    )
                    VerticalDivider(color = HairlineBorder, thickness = 1.dp)
                    Column(
                        modifier = Modifier
                            .width(inspectorWidth)
                            .fillMaxHeight()
                            .background(SlateSurface)
                    ) {
                        if (!isThreePane) {
                            // Medium Portrait / Square Foldable: 3×3 grid shows every tool without horizontal scrolling
                            ToolGridDock(
                                activeTool = state.activeTool,
                                onSelectTool = viewModel::selectTool
                            )
                            HorizontalDivider(color = HairlineBorder, thickness = 1.dp)
                        }
                        Box(modifier = Modifier.weight(1f)) {
                            ActiveToolPanelContent(
                                state = state,
                                viewModel = viewModel,
                                onTriggerPreview = triggerPreview
                            )
                        }
                    }
                    if (isThreePane) {
                        VerticalDivider(color = HairlineBorder, thickness = 1.dp)
                        ToolRail(
                            activeTool = state.activeTool,
                            onSelectTool = viewModel::selectTool
                        )
                    }
                }
            } else {
                // Handheld Layout: Expansive Canvas + Collapsible Panel + Bottom Tool Dock
                EditorCanvas(
                    state = state,
                    previewKind = previewKind,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    onCropChange = viewModel::updateCropRect,
                    onCutoutWandTap = viewModel::applyMagicWandTap,
                    onCutoutBrushStart = viewModel::startCutoutBrushStroke,
                    onCutoutBrushPoint = viewModel::applyCutoutBrushPoint,
                    onDrawStart = viewModel::startStroke,
                    onDrawMove = viewModel::appendStrokePoint,
                    onDrawEnd = viewModel::finishStroke,
                    onSelectText = viewModel::selectTextLayer,
                    onMoveText = { id, dx, dy ->
                        viewModel.selectTextLayer(id)
                        viewModel.updateSelectedText {
                            it.copy(
                                normX = (it.normX + dx).coerceIn(0.05f, 0.95f),
                                normY = (it.normY + dy).coerceIn(0.05f, 0.95f)
                            )
                        }
                    }
                )

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = SlateSurface,
                    border = BorderStroke(1.dp, HairlineBorder)
                ) {
                    Column {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 126.dp, max = 278.dp)
                        ) {
                            ActiveToolPanelContent(
                                state = state,
                                viewModel = viewModel,
                                onTriggerPreview = triggerPreview
                            )
                        }
                        HorizontalDivider(color = HairlineBorder.copy(alpha = 0.7f), thickness = 1.dp)
                        ToolDock(
                            activeTool = state.activeTool,
                            onSelectTool = viewModel::selectTool
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ActiveToolPanelContent(
    state: EditorUiState,
    viewModel: EditorViewModel,
    onTriggerPreview: (CanvasPreviewKind, Boolean) -> Unit
) {
    AnimatedContent(
        targetState = state.activeTool,
        transitionSpec = { fadeIn() togetherWith fadeOut() },
        label = "tool_panel_transition"
    ) { tool ->
        when (tool) {
            EditorTool.CROP -> CropPanel(
                state = state,
                onAspectSelect = viewModel::selectAspectPreset,
                onRotate90 = viewModel::rotate90,
                onFlipH = viewModel::flipHorizontal,
                onFlipV = viewModel::flipVertical,
                onStraightenChange = viewModel::updateStraighten,
                onStraightenPreview = { active -> onTriggerPreview(CanvasPreviewKind.STRAIGHTEN, active) },
                onReset = viewModel::resetTransform
            )
            EditorTool.CANVAS -> CanvasFitPanel(
                canvasFit = state.canvasFit,
                onRatioSelect = viewModel::setSocialRatio,
                onFillModeSelect = viewModel::setCanvasFillMode,
                onColorSelect = viewModel::setCanvasFillColor,
                onGradientSelect = viewModel::setCanvasGradient,
                onBlurStrengthChange = viewModel::setCanvasBlurStrength,
                onPaddingChange = viewModel::setCanvasPadding,
                onCornerRadiusChange = viewModel::setCanvasCornerRadius,
                onReset = viewModel::resetCanvasFit
            )
            EditorTool.FILTERS -> FiltersPanel(
                state = state,
                onSelectFilter = viewModel::selectFilter
            )
            EditorTool.ADJUST -> AdjustmentsPanel(
                adjustments = state.adjustments,
                onBeginChange = viewModel::beginAdjustmentChange,
                onUpdate = viewModel::updateAdjustments,
                onReset = viewModel::resetAdjustments
            )
            EditorTool.CUTOUT -> CutoutPanel(
                state = state,
                onAutoRemove = viewModel::runAutoBackgroundRemoval,
                onToolModeChange = { mode ->
                    viewModel.setCutoutToolMode(mode)
                    if (mode != com.example.model.CutoutToolMode.WAND) {
                        onTriggerPreview(CanvasPreviewKind.CUTOUT_BRUSH, false)
                    } else {
                        onTriggerPreview(CanvasPreviewKind.CUTOUT_TOLERANCE, false)
                    }
                },
                onToleranceChange = viewModel::setCutoutTolerance,
                onTolerancePreview = { active -> onTriggerPreview(CanvasPreviewKind.CUTOUT_TOLERANCE, active) },
                onFeatherChange = viewModel::setCutoutFeather,
                onBrushRadiusChange = viewModel::setCutoutBrushRadius,
                onBrushRadiusPreview = { active -> onTriggerPreview(CanvasPreviewKind.CUTOUT_BRUSH, active) },
                onConnectedToggle = viewModel::setCutoutConnectedOnly,
                onBackdropChange = viewModel::setCutoutBackdrop,
                onResetMask = viewModel::resetCutoutMask
            )
            EditorTool.TEXT -> TextPanel(
                state = state,
                onAddText = viewModel::addTextLayer,
                onUpdateSelected = viewModel::updateSelectedText,
                onSelectFont = viewModel::setTextFont,
                onSelectBgStyle = viewModel::setTextBgStyle,
                onSelectAlign = viewModel::setTextAlign,
                onToggleBold = viewModel::toggleTextBold,
                onDuplicate = viewModel::duplicateSelectedText,
                onDelete = viewModel::deleteSelectedText
            )
            EditorTool.DRAW -> DrawPanel(
                state = state,
                onBrushTypeChange = { type ->
                    viewModel.setBrushType(type)
                    onTriggerPreview(CanvasPreviewKind.DRAW_BRUSH, false)
                },
                onColorChange = { argb ->
                    viewModel.setBrushColor(argb)
                    onTriggerPreview(CanvasPreviewKind.DRAW_BRUSH, false)
                },
                onWidthChange = viewModel::setBrushWidth,
                onAlphaChange = viewModel::setBrushAlpha,
                onBrushPreview = { active -> onTriggerPreview(CanvasPreviewKind.DRAW_BRUSH, active) },
                onClearAll = viewModel::clearAllStrokes
            )
            EditorTool.VECTOR -> VectorPanel(
                state = state,
                onModeChange = viewModel::updateVectorMode,
                onColorCountChange = viewModel::updateVectorColorCount,
                onThresholdChange = viewModel::updateVectorThreshold,
                onDetailChange = viewModel::updateVectorDetail,
                onSmoothnessChange = viewModel::updateVectorSmoothness,
                onRemoveBgToggle = viewModel::updateVectorRemoveBg,
                onRefresh = viewModel::scheduleVectorize,
                onSaveSvg = viewModel::exportSvgToDownloads,
                onSaveSvgAs = viewModel::requestSaveSvgAs,
                onShareSvg = viewModel::shareSvg
            )
            EditorTool.EXPORT -> ExportPanel(
                state = state,
                onFormatChange = viewModel::updateExportFormat,
                onQualityChange = viewModel::updateExportQuality,
                onResizeChange = viewModel::updateExportResizePreset,
                onPdfPageSizeChange = viewModel::updateExportPdfPageSize,
                onFlattenColorChange = viewModel::updateExportFlattenColor,
                onFixExtension = viewModel::fixExtensionMismatch,
                onOpenMultiPdf = viewModel::openMultiPdfFromCurrentImage,
                onSaveGallery = viewModel::exportToGallery,
                onSaveAs = viewModel::requestSaveAs,
                onShare = viewModel::shareCurrentImage
            )
        }
    }
}

private fun toolIconFor(tool: EditorTool): ImageVector = when (tool) {
    EditorTool.CROP -> Icons.Rounded.Crop
    EditorTool.CANVAS -> Icons.Rounded.AspectRatio
    EditorTool.FILTERS -> Icons.Rounded.FilterVintage
    EditorTool.ADJUST -> Icons.Rounded.Tune
    EditorTool.CUTOUT -> Icons.Rounded.AutoFixHigh
    EditorTool.TEXT -> Icons.Rounded.Title
    EditorTool.DRAW -> Icons.Rounded.Brush
    EditorTool.VECTOR -> Icons.Rounded.Polyline
    EditorTool.EXPORT -> Icons.Rounded.Output
}

@Composable
private fun ToolDockItem(
    tool: EditorTool,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onSelect: () -> Unit
) {
    Surface(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onSelect)
            .testTag("tool_tab_${tool.name.lowercase()}"),
        color = if (selected) StudioCyan.copy(alpha = 0.16f) else Color.Transparent,
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            val toolLabel = stringResource(tool.labelResId)
            Icon(
                imageVector = toolIconFor(tool),
                contentDescription = toolLabel,
                tint = if (selected) StudioCyan else TextSecondary,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = toolLabel,
                fontSize = 11.sp,
                color = if (selected) StudioCyan else TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ToolDock(
    activeTool: EditorTool,
    onSelectTool: (EditorTool) -> Unit
) {
    LazyRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        items(EditorTool.entries) { tool ->
            ToolDockItem(
                tool = tool,
                selected = activeTool == tool,
                onSelect = { onSelectTool(tool) }
            )
        }
    }
}

@Composable
private fun ToolGridDock(
    activeTool: EditorTool,
    onSelectTool: (EditorTool) -> Unit
) {
    val rows = remember { EditorTool.entries.chunked(3) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        rows.forEach { rowTools ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                rowTools.forEach { tool ->
                    ToolDockItem(
                        tool = tool,
                        selected = activeTool == tool,
                        modifier = Modifier.weight(1f),
                        onSelect = { onSelectTool(tool) }
                    )
                }
                repeat(3 - rowTools.size) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun ToolRail(
    activeTool: EditorTool,
    onSelectTool: (EditorTool) -> Unit
) {
    Column(
        modifier = Modifier
            .width(76.dp)
            .fillMaxHeight()
            .background(ObsidianBg)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 6.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        EditorTool.entries.forEach { tool ->
            ToolDockItem(
                tool = tool,
                selected = activeTool == tool,
                modifier = Modifier.fillMaxWidth(),
                onSelect = { onSelectTool(tool) }
            )
        }
    }
}
