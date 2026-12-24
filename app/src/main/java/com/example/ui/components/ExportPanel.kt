package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.engine.ImageDecoderUtil
import com.example.model.OutputFormat
import com.example.model.PdfPageSize
import com.example.model.ResizePreset
import com.example.model.StudioSwatches
import com.example.ui.theme.ElevatedCard
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.StudioAmber
import com.example.ui.theme.StudioCyan
import com.example.ui.theme.StudioEmerald
import com.example.ui.theme.StudioTeal
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.EditorUiState
import kotlin.math.roundToInt

@Composable
fun ExportPanel(
    state: EditorUiState,
    onFormatChange: (OutputFormat) -> Unit,
    onQualityChange: (Int) -> Unit,
    onResizeChange: (ResizePreset) -> Unit,
    onPdfPageSizeChange: (PdfPageSize) -> Unit = {},
    onFlattenColorChange: (Long) -> Unit,
    onFixExtension: () -> Unit = {},
    onOpenMultiPdf: () -> Unit = {},
    onSaveGallery: () -> Unit,
    onSaveAs: () -> Unit,
    onShare: () -> Unit
) {
    val cfg = state.exportConfig
    val origBytes = state.metadata?.fileSizeBytes ?: 0L
    val estBytes = state.estimatedOutputBytes
    val deltaPercent = if (origBytes > 0L && estBytes != null && estBytes > 0L) {
        (((estBytes - origBytes).toFloat() / origBytes) * 100f).roundToInt()
    } else null

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Optional extension mismatch correction shortcut inside Export panel
        state.metadata?.extensionMismatch?.let { mismatch ->
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = StudioAmber.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, StudioAmber.copy(alpha = 0.45f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.WarningAmber,
                        contentDescription = null,
                        tint = StudioAmber,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = stringResource(
                            R.string.export_mismatch_label,
                            mismatch.declaredExtension,
                            mismatch.actualFormat
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = TextPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = onFixExtension,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = StudioAmber,
                            contentColor = ObsidianBg
                        ),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("export_fix_extension_button")
                    ) {
                        Text(stringResource(R.string.action_fix), style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }

        // Real-time Compression & Conversion Summary Banner
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            color = ElevatedCard,
            border = BorderStroke(1.dp, HairlineBorder)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Column {
                        Text(
                            text = state.metadata?.formatLabel ?: "IMG",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                        Text(
                            text = ImageDecoderUtil.formatByteSize(origBytes),
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary
                        )
                    }
                    Icon(
                        imageVector = Icons.Rounded.ArrowForward,
                        contentDescription = null,
                        tint = StudioCyan,
                        modifier = Modifier.size(16.dp)
                    )
                    Column {
                        Text(
                            text = "${cfg.format.displayName} · ${state.estimatedOutputWidth}×${state.estimatedOutputHeight}",
                            style = MaterialTheme.typography.labelSmall,
                            color = StudioCyan
                        )
                        if (state.isEstimatingSize) {
                            Text(
                                text = stringResource(R.string.export_estimating),
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        } else {
                            Text(
                                text = estBytes?.let { ImageDecoderUtil.formatByteSize(it) } ?: "—",
                                style = MaterialTheme.typography.titleSmall,
                                color = TextPrimary
                            )
                        }
                    }
                }

                if (deltaPercent != null) {
                    val saved = deltaPercent < 0
                    val badgeColor = if (saved) StudioEmerald else StudioAmber
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = badgeColor.copy(alpha = 0.16f)
                    ) {
                        Text(
                            text = if (saved) "$deltaPercent%" else "+$deltaPercent%",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = badgeColor,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }
        }

        // Format Selector Cards
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(OutputFormat.entries) { format ->
                val selected = cfg.format == format
                Surface(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onFormatChange(format) }
                        .testTag("format_chip_${format.name.lowercase()}"),
                    shape = RoundedCornerShape(12.dp),
                    color = if (selected) StudioCyan.copy(alpha = 0.16f) else ElevatedCard,
                    border = BorderStroke(
                        width = if (selected) 1.5.dp else 1.dp,
                        color = if (selected) StudioCyan else HairlineBorder
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Text(
                                text = format.displayName,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (selected) StudioCyan else TextPrimary
                            )
                            if (format.supportsTransparency) {
                                Text(
                                    text = "α",
                                    fontSize = 10.sp,
                                    color = StudioTeal
                                )
                            }
                        }
                        Text(
                            text = ".${format.extension}",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                    }
                }
            }
        }

        // Quality slider for lossy formats
        if (cfg.format.supportsQuality) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(stringResource(R.string.export_quality_short), style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                Slider(
                    value = cfg.quality.toFloat(),
                    onValueChange = { onQualityChange(it.roundToInt()) },
                    valueRange = 10f..100f,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("export_quality_slider"),
                    colors = SliderDefaults.colors(
                        thumbColor = StudioCyan,
                        activeTrackColor = StudioCyan,
                        inactiveTrackColor = HairlineBorder
                    )
                )
                Text(
                    text = "${cfg.quality}%",
                    style = MaterialTheme.typography.labelSmall,
                    color = StudioCyan,
                    modifier = Modifier.width(38.dp)
                )
            }
        }

        // Resize Preset Strip
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(ResizePreset.entries) { preset ->
                val selected = cfg.resizePreset == preset
                FilterChip(
                    selected = selected,
                    onClick = { onResizeChange(preset) },
                    label = {
                        Text(
                            preset.label ?: stringResource(preset.labelResId!!),
                            style = MaterialTheme.typography.labelMedium
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = StudioTeal.copy(alpha = 0.2f),
                        selectedLabelColor = StudioTeal
                    )
                )
            }
        }

        // PDF Page Size selector (only when PDF format is selected)
        if (cfg.format == OutputFormat.PDF) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(stringResource(R.string.export_page_label), style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                PdfPageSize.entries.forEach { sizeOption ->
                    val selected = cfg.pdfPageSize == sizeOption
                    FilterChip(
                        selected = selected,
                        onClick = { onPdfPageSizeChange(sizeOption) },
                        label = { Text(stringResource(sizeOption.labelResId), style = MaterialTheme.typography.labelMedium) },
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
                        ),
                        modifier = Modifier.testTag("pdf_page_${sizeOption.name.lowercase()}")
                    )
                }
            }
            if (state.metadata?.sourceUri != null) {
                OutlinedButton(
                    onClick = onOpenMultiPdf,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("export_add_more_pdf_btn"),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, StudioCyan.copy(alpha = 0.45f))
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AddPhotoAlternate,
                        contentDescription = null,
                        tint = StudioCyan,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.export_add_more_pdf),
                        style = MaterialTheme.typography.labelLarge,
                        color = StudioCyan
                    )
                }
            }
        }

        // Flatten background picker if exporting transparent image to JPEG or PDF
        if (!cfg.format.supportsTransparency && state.cutoutApplied) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    stringResource(R.string.export_bg_format, cfg.format.displayName),
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
                StudioSwatches.flattenColors.forEach { argb ->
                    val selected = cfg.flattenColorArgb == argb
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(Color(argb))
                            .clickable { onFlattenColorChange(argb) }
                            .border(
                                width = if (selected) 2.5.dp else 1.dp,
                                color = if (selected) StudioCyan else HairlineBorder,
                                shape = CircleShape
                            )
                    )
                }
            }
        }

        // Fast Export Action Buttons
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = onSaveGallery,
                enabled = !state.isExporting,
                modifier = Modifier
                    .weight(1.3f)
                    .height(50.dp)
                    .testTag("export_save_button"),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = StudioCyan, contentColor = ObsidianBg),
                contentPadding = PaddingValues(horizontal = 12.dp)
            ) {
                if (state.isExporting) {
                    CircularProgressIndicator(
                        color = ObsidianBg,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(18.dp)
                    )
                } else {
                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (cfg.format == OutputFormat.PDF) stringResource(R.string.export_save_pdf)
                        else stringResource(R.string.action_save),
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1
                    )
                }
            }

            OutlinedButton(
                onClick = onSaveAs,
                enabled = !state.isExporting,
                modifier = Modifier
                    .weight(0.8f)
                    .height(50.dp)
                    .testTag("export_save_as_button"),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, HairlineBorder),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = TextPrimary),
                contentPadding = PaddingValues(horizontal = 8.dp)
            ) {
                Icon(Icons.Rounded.FolderOpen, contentDescription = stringResource(R.string.action_save_as), modifier = Modifier.size(18.dp))
            }

            OutlinedButton(
                onClick = onShare,
                enabled = !state.isExporting,
                modifier = Modifier
                    .weight(1f)
                    .height(50.dp)
                    .testTag("export_share_button"),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, StudioTeal.copy(alpha = 0.6f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = StudioTeal),
                contentPadding = PaddingValues(horizontal = 10.dp)
            ) {
                Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.action_share), style = MaterialTheme.typography.labelMedium, maxLines = 1)
            }
        }
    }
}
