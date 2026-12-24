package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.engine.ImageDecoderUtil
import com.example.engine.VectorMode
import com.example.ui.theme.ElevatedCard
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.StudioCyan
import com.example.ui.theme.StudioEmerald
import com.example.ui.theme.StudioTeal
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.EditorUiState
import kotlin.math.roundToInt

@Composable
fun VectorPanel(
    state: EditorUiState,
    onModeChange: (VectorMode) -> Unit,
    onColorCountChange: (Int) -> Unit,
    onThresholdChange: (Int) -> Unit,
    onDetailChange: (Float) -> Unit,
    onSmoothnessChange: (Float) -> Unit,
    onRemoveBgToggle: (Boolean) -> Unit,
    onRefresh: () -> Unit,
    onSaveSvg: () -> Unit,
    onSaveSvgAs: () -> Unit,
    onShareSvg: () -> Unit
) {
    val cfg = state.vectorConfig
    val result = state.vectorResult

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Live SVG Stats Summary Banner
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            color = ElevatedCard,
            border = BorderStroke(1.dp, HairlineBorder)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Column {
                        Text(stringResource(R.string.vector_banner_title), style = MaterialTheme.typography.labelSmall, color = StudioCyan)
                        Text(
                            text = if (state.isVectorizing) stringResource(R.string.vector_tracing)
                            else stringResource(R.string.vector_stats, result?.totalPaths ?: 0, result?.layers?.size ?: 0),
                            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                            color = TextPrimary
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (result != null && !state.isVectorizing) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = StudioEmerald.copy(alpha = 0.16f)
                        ) {
                            Text(
                                text = ImageDecoderUtil.formatByteSize(result.sizeBytes),
                                style = MaterialTheme.typography.labelSmall,
                                color = StudioEmerald,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                            )
                        }
                    }
                    IconButton(
                        onClick = onRefresh,
                        enabled = !state.isVectorizing
                    ) {
                        if (state.isVectorizing) {
                            CircularProgressIndicator(
                                color = StudioCyan,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(16.dp)
                            )
                        } else {
                            Icon(Icons.Rounded.Refresh, contentDescription = stringResource(R.string.vector_refresh_cd), tint = StudioCyan, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }

        // Mode Chips + Remove BG Toggle
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            VectorMode.entries.forEach { mode ->
                val selected = cfg.mode == mode
                FilterChip(
                    selected = selected,
                    onClick = { onModeChange(mode) },
                    label = { Text(stringResource(mode.labelResId), fontSize = 11.sp, maxLines = 1) },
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
            FilterChip(
                selected = cfg.removeBackground,
                onClick = { onRemoveBgToggle(!cfg.removeBackground) },
                label = { Text(stringResource(R.string.vector_remove_bg), fontSize = 11.sp, maxLines = 1) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = StudioTeal.copy(alpha = 0.22f),
                    selectedLabelColor = StudioTeal
                )
            )
        }

        // Mode-specific slider (Colors or Threshold)
        if (cfg.mode == VectorMode.COLOR) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(stringResource(R.string.vector_colors), style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                Slider(
                    value = cfg.colorCount.toFloat(),
                    onValueChange = { onColorCountChange(it.roundToInt()) },
                    valueRange = 2f..12f,
                    steps = 9,
                    modifier = Modifier.weight(1f),
                    colors = SliderDefaults.colors(thumbColor = StudioCyan, activeTrackColor = StudioCyan)
                )
                Text(
                    text = "${cfg.colorCount}",
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    color = StudioCyan,
                    modifier = Modifier.width(28.dp)
                )
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(stringResource(R.string.vector_threshold), style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                Slider(
                    value = cfg.threshold.toFloat(),
                    onValueChange = { onThresholdChange(it.roundToInt()) },
                    valueRange = 20f..235f,
                    modifier = Modifier.weight(1f),
                    colors = SliderDefaults.colors(thumbColor = StudioCyan, activeTrackColor = StudioCyan)
                )
                Text(
                    text = "${cfg.threshold}",
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    color = StudioCyan,
                    modifier = Modifier.width(30.dp)
                )
            }
        }

        // Detail & Smoothness Sliders
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(stringResource(R.string.vector_detail), style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            Slider(
                value = cfg.detail,
                onValueChange = onDetailChange,
                valueRange = 0.15f..1f,
                modifier = Modifier.weight(1f),
                colors = SliderDefaults.colors(thumbColor = StudioTeal, activeTrackColor = StudioTeal)
            )
            Text(stringResource(R.string.vector_smooth), style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            Slider(
                value = cfg.smoothness,
                onValueChange = onSmoothnessChange,
                valueRange = 0f..1f,
                modifier = Modifier.weight(1f),
                colors = SliderDefaults.colors(thumbColor = StudioCyan, activeTrackColor = StudioCyan)
            )
        }

        // Export SVG Actions
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = onSaveSvg,
                enabled = result != null && !state.isVectorizing && !state.isExporting,
                modifier = Modifier
                    .weight(1.3f)
                    .height(48.dp)
                    .testTag("vector_save_svg_button"),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = StudioCyan, contentColor = ObsidianBg),
                contentPadding = PaddingValues(horizontal = 12.dp)
            ) {
                Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.vector_save_svg), style = MaterialTheme.typography.labelLarge, maxLines = 1)
            }

            OutlinedButton(
                onClick = onSaveSvgAs,
                enabled = result != null && !state.isVectorizing && !state.isExporting,
                modifier = Modifier
                    .weight(0.7f)
                    .height(48.dp)
                    .testTag("vector_save_as_button"),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, HairlineBorder),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = TextPrimary),
                contentPadding = PaddingValues(horizontal = 8.dp)
            ) {
                Icon(Icons.Rounded.FolderOpen, contentDescription = stringResource(R.string.vector_save_svg_as), modifier = Modifier.size(18.dp))
            }

            OutlinedButton(
                onClick = onShareSvg,
                enabled = result != null && !state.isVectorizing && !state.isExporting,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("vector_share_svg_button"),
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
