package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.FormatAlignLeft
import androidx.compose.material.icons.automirrored.rounded.FormatAlignRight
import androidx.compose.material.icons.automirrored.rounded.RotateLeft
import androidx.compose.material.icons.automirrored.rounded.RotateRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.FormatAlignCenter
import androidx.compose.material.icons.rounded.FormatBold
import androidx.compose.material.icons.rounded.Healing
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.annotation.StringRes
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.AspectRatioPreset
import com.example.model.BrushType
import com.example.model.ColorAdjustments
import com.example.model.CutoutBackdrop
import com.example.model.CutoutToolMode
import com.example.model.FilterPreset
import com.example.model.StudioSwatches
import com.example.model.TextAlignOption
import com.example.model.TextBgStyle
import com.example.model.TextFontOption
import com.example.model.TextLayer
import com.example.ui.theme.ElevatedCard
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.StudioCyan
import com.example.ui.theme.StudioRose
import com.example.ui.theme.StudioTeal
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.EditorUiState
import kotlin.math.roundToInt

// ---------------- CROP PANEL ----------------

@Composable
fun CropPanel(
    state: EditorUiState,
    onAspectSelect: (AspectRatioPreset) -> Unit,
    onRotate90: (Boolean) -> Unit,
    onFlipH: () -> Unit,
    onFlipV: () -> Unit,
    onStraightenChange: (Float) -> Unit,
    onStraightenPreview: (Boolean) -> Unit = {},
    onReset: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Aspect Ratio Strip
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(AspectRatioPreset.entries) { preset ->
                val selected = state.transform.aspectPreset == preset
                FilterChip(
                    selected = selected,
                    onClick = { onAspectSelect(preset) },
                    label = {
                        Text(
                            preset.label ?: stringResource(preset.labelResId!!),
                            style = MaterialTheme.typography.labelMedium
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = StudioCyan.copy(alpha = 0.22f),
                        selectedLabelColor = StudioCyan,
                        containerColor = ElevatedCard,
                        labelColor = TextSecondary
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = selected,
                        borderColor = HairlineBorder,
                        selectedBorderColor = StudioCyan
                    )
                )
            }
        }

        // Straighten Slider
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = stringResource(R.string.crop_straighten),
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
            Slider(
                value = state.transform.straightenDegrees,
                onValueChange = {
                    onStraightenPreview(true)
                    onStraightenChange(it)
                },
                onValueChangeFinished = { onStraightenPreview(false) },
                valueRange = -45f..45f,
                modifier = Modifier.weight(1f),
                colors = SliderDefaults.colors(
                    thumbColor = StudioCyan,
                    activeTrackColor = StudioCyan,
                    inactiveTrackColor = HairlineBorder
                )
            )
            Text(
                text = "${state.transform.straightenDegrees.roundToInt()}°",
                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                color = StudioCyan,
                modifier = Modifier.width(38.dp)
            )
        }

        // Rotate / Flip / Reset Action Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconActionChip(icon = Icons.AutoMirrored.Rounded.RotateLeft, label = "-90°", onClick = { onRotate90(false) })
            IconActionChip(icon = Icons.AutoMirrored.Rounded.RotateRight, label = "+90°", onClick = { onRotate90(true) })
            IconActionChip(icon = Icons.Rounded.Flip, label = stringResource(R.string.crop_flip_h), onClick = onFlipH)
            IconActionChip(
                icon = Icons.Rounded.Flip,
                label = stringResource(R.string.crop_flip_v),
                iconModifier = Modifier.rotate(90f),
                onClick = onFlipV
            )
            IconActionChip(icon = Icons.Rounded.RestartAlt, label = stringResource(R.string.action_reset), onClick = onReset)
        }
    }
}

@Composable
private fun IconActionChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    iconModifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick),
        color = ElevatedCard,
        border = BorderStroke(1.dp, HairlineBorder),
        shape = RoundedCornerShape(10.dp)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = TextPrimary,
                modifier = iconModifier.size(18.dp)
            )
            Text(text = label, fontSize = 10.sp, color = TextSecondary, maxLines = 1)
        }
    }
}

// ---------------- FILTERS PANEL ----------------

@Composable
fun FiltersPanel(
    state: EditorUiState,
    onSelectFilter: (FilterPreset) -> Unit
) {
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val useGrid = maxHeight > 260.dp && maxWidth >= 220.dp
        if (useGrid) {
            val rows = remember { FilterPreset.entries.chunked(3) }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                rows.forEach { rowPresets ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        rowPresets.forEach { preset ->
                            FilterThumbnailItem(
                                preset = preset,
                                selected = state.filter == preset,
                                thumb = state.filterThumbnails[preset],
                                modifier = Modifier.weight(1f),
                                onClick = { onSelectFilter(preset) }
                            )
                        }
                        repeat(3 - rowPresets.size) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        } else {
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 12.dp),
                contentPadding = PaddingValues(horizontal = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(FilterPreset.entries) { preset ->
                    FilterThumbnailItem(
                        preset = preset,
                        selected = state.filter == preset,
                        thumb = state.filterThumbnails[preset],
                        thumbWidth = 64.dp,
                        onClick = { onSelectFilter(preset) }
                    )
                }
            }
        }
    }
}

@Composable
private fun FilterThumbnailItem(
    preset: FilterPreset,
    selected: Boolean,
    thumb: android.graphics.Bitmap?,
    modifier: Modifier = Modifier,
    thumbWidth: androidx.compose.ui.unit.Dp? = null,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(2.dp)
    ) {
        val presetLabel = stringResource(preset.labelResId)
        Box(
            modifier = (if (thumbWidth != null) Modifier.size(width = thumbWidth, height = 72.dp)
            else Modifier
                .fillMaxWidth()
                .height(74.dp))
                .clip(RoundedCornerShape(12.dp))
                .background(ElevatedCard)
                .border(
                    width = if (selected) 2.dp else 1.dp,
                    color = if (selected) StudioCyan else HairlineBorder,
                    shape = RoundedCornerShape(12.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            if (thumb != null) {
                Image(
                    bitmap = thumb.asImageBitmap(),
                    contentDescription = presetLabel,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Text(presetLabel.take(1), color = TextSecondary)
            }
        }
        Text(
            text = presetLabel,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) StudioCyan else TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

// ---------------- COLOR ADJUSTMENTS PANEL ----------------

private enum class AdjustParam(@StringRes val labelResId: Int, val range: ClosedFloatingPointRange<Float>) {
    BRIGHTNESS(R.string.adjust_brightness, -100f..100f),
    CONTRAST(R.string.adjust_contrast, -100f..100f),
    SATURATION(R.string.adjust_saturation, -100f..100f),
    WARMTH(R.string.adjust_warmth, -100f..100f),
    TINT(R.string.adjust_tint, -100f..100f),
    EXPOSURE(R.string.adjust_exposure, -100f..100f),
    VIGNETTE(R.string.adjust_vignette, 0f..100f),
    SHARPNESS(R.string.adjust_sharpness, 0f..100f)
}

@Composable
fun AdjustmentsPanel(
    adjustments: ColorAdjustments,
    onBeginChange: () -> Unit,
    onUpdate: ((ColorAdjustments) -> ColorAdjustments) -> Unit,
    onReset: () -> Unit
) {
    var activeParam by remember { mutableStateOf(AdjustParam.BRIGHTNESS) }
    var dragSnapshotTaken by remember { mutableStateOf(false) }

    val currentValue = when (activeParam) {
        AdjustParam.BRIGHTNESS -> adjustments.brightness
        AdjustParam.CONTRAST -> adjustments.contrast
        AdjustParam.SATURATION -> adjustments.saturation
        AdjustParam.WARMTH -> adjustments.warmth
        AdjustParam.TINT -> adjustments.tint
        AdjustParam.EXPOSURE -> adjustments.exposure
        AdjustParam.VIGNETTE -> adjustments.vignette
        AdjustParam.SHARPNESS -> adjustments.sharpness
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "${stringResource(activeParam.labelResId)}: ${if (currentValue > 0f && activeParam.range.start < 0f) "+" else ""}${currentValue.roundToInt()}",
                style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                color = TextPrimary
            )
            TextButton(
                onClick = onReset,
                enabled = !adjustments.isDefault
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(stringResource(R.string.action_reset), style = MaterialTheme.typography.labelMedium)
            }
        }

        Slider(
            value = currentValue,
            onValueChange = { v ->
                if (!dragSnapshotTaken) {
                    onBeginChange()
                    dragSnapshotTaken = true
                }
                when (activeParam) {
                    AdjustParam.BRIGHTNESS -> onUpdate { it.copy(brightness = v) }
                    AdjustParam.CONTRAST -> onUpdate { it.copy(contrast = v) }
                    AdjustParam.SATURATION -> onUpdate { it.copy(saturation = v) }
                    AdjustParam.WARMTH -> onUpdate { it.copy(warmth = v) }
                    AdjustParam.TINT -> onUpdate { it.copy(tint = v) }
                    AdjustParam.EXPOSURE -> onUpdate { it.copy(exposure = v) }
                    AdjustParam.VIGNETTE -> onUpdate { it.copy(vignette = v) }
                    AdjustParam.SHARPNESS -> onUpdate { it.copy(sharpness = v) }
                }
            },
            onValueChangeFinished = { dragSnapshotTaken = false },
            valueRange = activeParam.range,
            colors = SliderDefaults.colors(
                thumbColor = StudioCyan,
                activeTrackColor = StudioCyan,
                inactiveTrackColor = HairlineBorder
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("adjustment_slider")
        )

        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(AdjustParam.entries) { param ->
                val selected = activeParam == param
                val paramVal = when (param) {
                    AdjustParam.BRIGHTNESS -> adjustments.brightness
                    AdjustParam.CONTRAST -> adjustments.contrast
                    AdjustParam.SATURATION -> adjustments.saturation
                    AdjustParam.WARMTH -> adjustments.warmth
                    AdjustParam.TINT -> adjustments.tint
                    AdjustParam.EXPOSURE -> adjustments.exposure
                    AdjustParam.VIGNETTE -> adjustments.vignette
                    AdjustParam.SHARPNESS -> adjustments.sharpness
                }
                val isModified = paramVal != 0f
                Box {
                    FilterChip(
                        selected = selected,
                        onClick = {
                            dragSnapshotTaken = false
                            activeParam = param
                        },
                        label = {
                            Text(
                                text = stringResource(param.labelResId),
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = StudioCyan.copy(alpha = 0.22f),
                            selectedLabelColor = StudioCyan,
                            containerColor = ElevatedCard,
                            labelColor = if (isModified) StudioTeal else TextSecondary
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selected,
                            borderColor = HairlineBorder,
                            selectedBorderColor = StudioCyan
                        )
                    )
                    if (isModified) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 10.dp, end = 6.dp)
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(if (selected) StudioCyan else StudioTeal)
                        )
                    }
                }
            }
        }
    }
}

// ---------------- BACKGROUND REMOVAL PANEL ----------------

@Composable
fun CutoutPanel(
    state: EditorUiState,
    onAutoRemove: (Boolean) -> Unit,
    onToolModeChange: (CutoutToolMode) -> Unit,
    onToleranceChange: (Float) -> Unit,
    onTolerancePreview: (Boolean) -> Unit = {},
    onFeatherChange: (Float) -> Unit,
    onBrushRadiusChange: (Float) -> Unit,
    onBrushRadiusPreview: (Boolean) -> Unit = {},
    onConnectedToggle: (Boolean) -> Unit,
    onBackdropChange: (CutoutBackdrop) -> Unit,
    onResetMask: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Primary Auto Buttons
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = { onAutoRemove(false) },
                enabled = !state.isProcessingCutout,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("cutout_auto_ai_button"),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = StudioCyan,
                    contentColor = ObsidianBg
                )
            ) {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(17.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.cutout_auto_ai), style = MaterialTheme.typography.labelLarge, maxLines = 1)
            }
            OutlinedButton(
                onClick = { onAutoRemove(true) },
                enabled = !state.isProcessingCutout,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("cutout_smart_border_button"),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, StudioTeal.copy(alpha = 0.6f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = StudioTeal)
            ) {
                Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, modifier = Modifier.size(17.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.cutout_by_border), style = MaterialTheme.typography.labelLarge, maxLines = 1)
            }
            IconButton(
                onClick = onResetMask,
                enabled = state.cutoutApplied && !state.isProcessingCutout
            ) {
                Icon(Icons.Rounded.RestartAlt, contentDescription = stringResource(R.string.cutout_reset_mask), tint = TextPrimary)
            }
        }

        // Manual refinement mode chips
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CutoutToolMode.entries.forEach { mode ->
                val selected = state.cutoutToolMode == mode
                FilterChip(
                    selected = selected,
                    onClick = { onToolModeChange(mode) },
                    label = { Text(stringResource(mode.labelResId), style = MaterialTheme.typography.labelMedium) },
                    leadingIcon = {
                        Icon(
                            imageVector = when (mode) {
                                CutoutToolMode.WAND -> Icons.Rounded.AutoFixHigh
                                CutoutToolMode.ERASE -> Icons.Rounded.CleaningServices
                                CutoutToolMode.RESTORE -> Icons.Rounded.Healing
                            },
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = StudioTeal.copy(alpha = 0.22f),
                        selectedLabelColor = StudioTeal,
                        selectedLeadingIconColor = StudioTeal,
                        containerColor = ElevatedCard,
                        labelColor = TextSecondary
                    ),
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Context Slider(s)
        if (state.cutoutToolMode == CutoutToolMode.WAND) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(stringResource(R.string.cutout_tolerance), style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                Slider(
                    value = state.cutoutTolerance,
                    onValueChange = {
                        onTolerancePreview(true)
                        onToleranceChange(it)
                    },
                    onValueChangeFinished = { onTolerancePreview(false) },
                    valueRange = 5f..95f,
                    modifier = Modifier.weight(1f),
                    colors = SliderDefaults.colors(thumbColor = StudioTeal, activeTrackColor = StudioTeal)
                )
                Text(
                    text = "${state.cutoutTolerance.roundToInt()}",
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    color = StudioTeal,
                    modifier = Modifier.width(32.dp)
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.cutout_tip_wand),
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    modifier = Modifier.weight(1f)
                )
                FilterChip(
                    selected = !state.cutoutConnectedOnly,
                    onClick = { onConnectedToggle(!state.cutoutConnectedOnly) },
                    label = {
                        Text(
                            stringResource(if (state.cutoutConnectedOnly) R.string.cutout_connected else R.string.cutout_all_color),
                            fontSize = 11.sp
                        )
                    }
                )
            }
        } else {
            val isErase = state.cutoutToolMode == CutoutToolMode.ERASE
            val brushAccent = if (isErase) StudioRose else Color(0xFF34D399)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = stringResource(if (isErase) R.string.cutout_eraser else R.string.cutout_brush),
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
                Slider(
                    value = state.cutoutBrushRadiusNorm,
                    onValueChange = {
                        onBrushRadiusPreview(true)
                        onBrushRadiusChange(it)
                    },
                    onValueChangeFinished = { onBrushRadiusPreview(false) },
                    valueRange = 0.015f..0.14f,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("cutout_brush_size_slider"),
                    colors = SliderDefaults.colors(thumbColor = brushAccent, activeTrackColor = brushAccent)
                )
                Text(
                    text = "${(state.cutoutBrushRadiusNorm * 100).roundToInt()}%",
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    color = brushAccent,
                    modifier = Modifier.width(34.dp)
                )
            }
        }

        // Feather + Backdrop Replacement Swatches
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(stringResource(R.string.cutout_bg_label), style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(CutoutBackdrop.entries) { bg ->
                    val selected = state.cutoutBackdrop == bg
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(34.dp)
                            .clip(CircleShape)
                            .clickable { onBackdropChange(bg) }
                            .border(
                                width = if (selected) 2.5.dp else 1.dp,
                                color = if (selected) StudioCyan else HairlineBorder,
                                shape = CircleShape
                            )
                    ) {
                        when (bg) {
                            CutoutBackdrop.TRANSPARENT -> CheckerboardBackground(cellSize = 5.dp)
                            CutoutBackdrop.GRADIENT_STUDIO -> Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.linearGradient(
                                            listOf(Color(0xFF0F172A), Color(0xFF164E63), Color(0xFF1E1B4B))
                                        )
                                    )
                            )
                            else -> Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color(bg.colorArgb ?: 0xFFFFFFFFL))
                            )
                        }
                    }
                }
            }
        }
    }
}

// ---------------- TEXT OVERLAY PANEL ----------------

@Composable
fun TextPanel(
    state: EditorUiState,
    onAddText: (String) -> Unit,
    onUpdateSelected: ((TextLayer) -> TextLayer) -> Unit,
    onSelectFont: (TextFontOption) -> Unit,
    onSelectBgStyle: (TextBgStyle) -> Unit,
    onSelectAlign: (TextAlignOption) -> Unit,
    onToggleBold: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit
) {
    var showDialog by remember { mutableStateOf(false) }
    var dialogIsEdit by remember { mutableStateOf(false) }
    var draftText by remember { mutableStateOf("") }

    val selected = state.textLayers.find { it.id == state.selectedTextId }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Button(
                onClick = {
                    draftText = ""
                    dialogIsEdit = false
                    showDialog = true
                },
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = StudioCyan, contentColor = ObsidianBg),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("add_text_button")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.action_add_text))
            }

            if (selected != null) {
                IconButton(onClick = {
                    draftText = selected.text
                    dialogIsEdit = true
                    showDialog = true
                }) {
                    Icon(Icons.Rounded.Edit, contentDescription = stringResource(R.string.action_edit_text), tint = TextPrimary)
                }
                IconButton(onClick = onDuplicate) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = stringResource(R.string.action_duplicate), tint = TextPrimary)
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Rounded.Delete, contentDescription = stringResource(R.string.action_delete), tint = StudioRose)
                }
            }
        }

        if (selected != null) {
            // Font Strip
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(TextFontOption.entries) { font ->
                    val active = selected.fontOption == font
                    FilterChip(
                        selected = active,
                        onClick = { onSelectFont(font) },
                        label = { Text(stringResource(font.labelResId), style = MaterialTheme.typography.labelMedium) }
                    )
                }
            }

            // Style & Alignment Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextBgStyle.entries.forEach { st ->
                    FilterChip(
                        selected = selected.bgStyle == st,
                        onClick = { onSelectBgStyle(st) },
                        label = { Text(stringResource(st.labelResId), fontSize = 11.sp, maxLines = 1) }
                    )
                }
                Spacer(modifier = Modifier.weight(1f))
                IconButton(onClick = onToggleBold) {
                    Icon(
                        Icons.Rounded.FormatBold,
                        contentDescription = stringResource(R.string.text_bold),
                        tint = if (selected.isBold) StudioCyan else TextSecondary
                    )
                }
                IconButton(onClick = {
                    val next = when (selected.align) {
                        TextAlignOption.LEFT -> TextAlignOption.CENTER
                        TextAlignOption.CENTER -> TextAlignOption.RIGHT
                        TextAlignOption.RIGHT -> TextAlignOption.LEFT
                    }
                    onSelectAlign(next)
                }) {
                    Icon(
                        imageVector = when (selected.align) {
                            TextAlignOption.LEFT -> Icons.AutoMirrored.Rounded.FormatAlignLeft
                            TextAlignOption.CENTER -> Icons.Rounded.FormatAlignCenter
                            TextAlignOption.RIGHT -> Icons.AutoMirrored.Rounded.FormatAlignRight
                        },
                        contentDescription = stringResource(R.string.text_alignment),
                        tint = TextPrimary
                    )
                }
            }

            // Text Color Swatches
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(StudioSwatches.drawingColors) { color ->
                    val argb = (color.value shr 32).toLong()
                    val isSelected = selected.colorArgb == argb
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(color)
                            .clickable { onUpdateSelected { it.copy(colorArgb = argb) } }
                            .border(
                                width = if (isSelected) 2.5.dp else 1.dp,
                                color = if (isSelected) StudioCyan else HairlineBorder,
                                shape = CircleShape
                            )
                    )
                }
            }

            // Size & Rotation Sliders
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.text_size_short), style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                Slider(
                    value = selected.fontSizeSp,
                    onValueChange = { sz -> onUpdateSelected { it.copy(fontSizeSp = sz) } },
                    valueRange = 14f..72f,
                    modifier = Modifier.weight(1f),
                    colors = SliderDefaults.colors(thumbColor = StudioCyan, activeTrackColor = StudioCyan)
                )
                Text(stringResource(R.string.text_rotation), style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                Slider(
                    value = selected.rotationDegrees,
                    onValueChange = { rot -> onUpdateSelected { it.copy(rotationDegrees = rot) } },
                    valueRange = -180f..180f,
                    modifier = Modifier.weight(1f),
                    colors = SliderDefaults.colors(thumbColor = StudioTeal, activeTrackColor = StudioTeal)
                )
            }
        } else {
            Text(
                text = stringResource(R.string.text_empty_hint),
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
        }
    }

    if (showDialog) {
        AlertDialog(
            onDismissRequest = { showDialog = false },
            containerColor = ElevatedCard,
            title = {
                Text(
                    stringResource(if (dialogIsEdit) R.string.action_edit_text else R.string.text_dialog_new_title),
                    color = TextPrimary
                )
            },
            text = {
                OutlinedTextField(
                    value = draftText,
                    onValueChange = { draftText = it },
                    placeholder = { Text(stringResource(R.string.text_dialog_placeholder)) },
                    singleLine = false,
                    maxLines = 4,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("text_layer_input")
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (dialogIsEdit) {
                            onUpdateSelected { it.copy(text = draftText.ifBlank { it.text }) }
                        } else {
                            onAddText(draftText.ifBlank { "Pixelia" })
                        }
                        showDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = StudioCyan, contentColor = ObsidianBg)
                ) {
                    Text(stringResource(R.string.action_done))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDialog = false }) { Text(stringResource(R.string.action_cancel)) }
            }
        )
    }
}

// ---------------- FREEHAND DRAW PANEL ----------------

@Composable
fun DrawPanel(
    state: EditorUiState,
    onBrushTypeChange: (BrushType) -> Unit,
    onColorChange: (Long) -> Unit,
    onWidthChange: (Float) -> Unit,
    onAlphaChange: (Float) -> Unit,
    onBrushPreview: (Boolean) -> Unit = {},
    onClearAll: () -> Unit
) {
    val isEraser = state.brushType == BrushType.ERASER
    val widthPercent = ((state.brushWidthNorm - 0.005f) / (0.055f - 0.005f) * 100f).roundToInt().coerceIn(1, 100)
    val alphaPercent = (state.brushAlpha * 100f).roundToInt()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LazyRow(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(BrushType.entries) { brush ->
                    val selected = state.brushType == brush
                    val accent = if (brush == BrushType.ERASER) StudioRose else StudioCyan
                    FilterChip(
                        selected = selected,
                        onClick = { onBrushTypeChange(brush) },
                        label = { Text(stringResource(brush.labelResId), fontSize = 12.sp, maxLines = 1) },
                        leadingIcon = {
                            Icon(
                                imageVector = when (brush) {
                                    BrushType.PEN -> Icons.Rounded.Edit
                                    BrushType.HIGHLIGHTER -> Icons.Rounded.Brush
                                    BrushType.NEON -> Icons.Rounded.AutoAwesome
                                    BrushType.ERASER -> Icons.Rounded.CleaningServices
                                },
                                contentDescription = null,
                                modifier = Modifier.size(15.dp)
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = accent.copy(alpha = 0.22f),
                            selectedLabelColor = accent,
                            selectedLeadingIconColor = accent
                        )
                    )
                }
            }
            IconButton(
                onClick = onClearAll,
                enabled = state.strokes.isNotEmpty()
            ) {
                Icon(
                    Icons.Rounded.Delete,
                    contentDescription = stringResource(R.string.action_clear_draw),
                    tint = if (state.strokes.isNotEmpty()) StudioRose else TextSecondary
                )
            }
        }

        // Color Palette
        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(StudioSwatches.drawingColors) { color ->
                val argb = (color.value shr 32).toLong()
                val isSelected = state.brushColorArgb == argb && !isEraser
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(color)
                        .clickable { onColorChange(argb) }
                        .border(
                            width = if (isSelected) 2.5.dp else 1.dp,
                            color = if (isSelected) StudioCyan else HairlineBorder,
                            shape = CircleShape
                        )
                )
            }
        }

        // Width & Opacity Sliders with tabular numeric values & live canvas preview
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = stringResource(R.string.draw_width),
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
            Slider(
                value = state.brushWidthNorm,
                onValueChange = {
                    onBrushPreview(true)
                    onWidthChange(it)
                },
                onValueChangeFinished = { onBrushPreview(false) },
                valueRange = 0.005f..0.055f,
                modifier = Modifier
                    .weight(1f)
                    .testTag("draw_brush_size_slider"),
                colors = SliderDefaults.colors(
                    thumbColor = if (isEraser) StudioRose else StudioCyan,
                    activeTrackColor = if (isEraser) StudioRose else StudioCyan
                )
            )
            Text(
                text = "$widthPercent%",
                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                color = if (isEraser) StudioRose else StudioCyan,
                modifier = Modifier.width(34.dp)
            )
            Text(
                text = stringResource(R.string.draw_opacity_short),
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
            Slider(
                value = state.brushAlpha,
                onValueChange = {
                    onBrushPreview(true)
                    onAlphaChange(it)
                },
                onValueChangeFinished = { onBrushPreview(false) },
                valueRange = 0.2f..1f,
                enabled = !isEraser,
                modifier = Modifier.weight(0.9f),
                colors = SliderDefaults.colors(thumbColor = StudioTeal, activeTrackColor = StudioTeal)
            )
            Text(
                text = "$alphaPercent%",
                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                color = if (isEraser) TextSecondary.copy(alpha = 0.4f) else StudioTeal,
                modifier = Modifier.width(34.dp)
            )
        }
    }
}
