package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.CanvasFillMode
import com.example.model.CanvasFitState
import com.example.model.SocialRatioPreset
import com.example.model.StudioSwatches
import com.example.ui.theme.ElevatedCard
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.StudioCyan
import com.example.ui.theme.StudioTeal
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlin.math.roundToInt

@Composable
fun CanvasFitPanel(
    canvasFit: CanvasFitState,
    onRatioSelect: (SocialRatioPreset) -> Unit,
    onFillModeSelect: (CanvasFillMode) -> Unit,
    onColorSelect: (Long) -> Unit,
    onGradientSelect: (Int) -> Unit,
    onBlurStrengthChange: (Float) -> Unit,
    onPaddingChange: (Float) -> Unit,
    onCornerRadiusChange: (Float) -> Unit,
    onReset: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Social Aspect Ratio Strip
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(SocialRatioPreset.entries) { preset ->
                val selected = canvasFit.ratioPreset == preset
                Surface(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onRatioSelect(preset) }
                        .testTag("canvas_ratio_${preset.name.lowercase()}"),
                    shape = RoundedCornerShape(12.dp),
                    color = if (selected) StudioCyan.copy(alpha = 0.18f) else ElevatedCard,
                    border = BorderStroke(
                        width = if (selected) 1.5.dp else 1.dp,
                        color = if (selected) StudioCyan else HairlineBorder
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        // Mini proportional frame preview
                        val r = preset.ratio ?: 1.15f
                        val boxW = if (r >= 1f) 24.dp else (20f * r).coerceAtLeast(10f).dp
                        val boxH = if (r >= 1f) (20f / r).coerceAtLeast(9f).dp else 20.dp
                        Box(
                            modifier = Modifier.size(width = 26.dp, height = 22.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(width = boxW, height = boxH)
                                    .border(
                                        width = 1.5.dp,
                                        color = if (selected) StudioCyan else TextSecondary,
                                        shape = RoundedCornerShape(3.dp)
                                    )
                            )
                        }
                        Text(
                            text = preset.label ?: stringResource(preset.labelResId!!),
                            style = MaterialTheme.typography.labelMedium,
                            color = if (selected) StudioCyan else TextPrimary,
                            maxLines = 1
                        )
                        Text(
                            text = preset.platformHint ?: stringResource(preset.platformHintResId!!),
                            fontSize = 9.sp,
                            color = TextSecondary,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        // Fill Mode Chips + Reset
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            LazyRow(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(CanvasFillMode.entries) { mode ->
                    val selected = canvasFit.fillMode == mode
                    FilterChip(
                        selected = selected,
                        onClick = { onFillModeSelect(mode) },
                        label = { Text(stringResource(mode.labelResId), fontSize = 11.sp, maxLines = 1) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = StudioTeal.copy(alpha = 0.22f),
                            selectedLabelColor = StudioTeal,
                            containerColor = ElevatedCard,
                            labelColor = TextSecondary
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selected,
                            borderColor = HairlineBorder,
                            selectedBorderColor = StudioTeal
                        )
                    )
                }
            }
            if (canvasFit.isActive) {
                TextButton(onClick = onReset) {
                    Icon(Icons.Rounded.Refresh, contentDescription = stringResource(R.string.action_reset), modifier = Modifier.size(16.dp))
                }
            }
        }

        // Fill Mode Details
        when (canvasFit.fillMode) {
            CanvasFillMode.BLUR -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(stringResource(R.string.canvas_fill_blur), style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    Slider(
                        value = canvasFit.blurStrength,
                        onValueChange = onBlurStrengthChange,
                        valueRange = 0.1f..1f,
                        modifier = Modifier.weight(1f),
                        colors = SliderDefaults.colors(
                            thumbColor = StudioTeal,
                            activeTrackColor = StudioTeal,
                            inactiveTrackColor = HairlineBorder
                        )
                    )
                    Text(
                        text = "${(canvasFit.blurStrength * 100).roundToInt()}%",
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = StudioTeal,
                        modifier = Modifier.width(34.dp)
                    )
                }
            }
            CanvasFillMode.COLOR -> {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(StudioSwatches.canvasColors) { argb ->
                        val selected = canvasFit.fillColorArgb == argb
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(Color(argb))
                                .clickable { onColorSelect(argb) }
                                .border(
                                    width = if (selected) 2.5.dp else 1.dp,
                                    color = if (selected) StudioCyan else HairlineBorder,
                                    shape = CircleShape
                                )
                        )
                    }
                }
            }
            CanvasFillMode.GRADIENT -> {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    itemsIndexed(StudioSwatches.canvasGradients) { idx, (labelResId, colors) ->
                        val selected = canvasFit.gradientIndex == idx
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(
                                        Brush.linearGradient(colors.map { Color(it) })
                                    )
                                    .clickable { onGradientSelect(idx) }
                                    .border(
                                        width = if (selected) 2.5.dp else 1.dp,
                                        color = if (selected) StudioCyan else HairlineBorder,
                                        shape = CircleShape
                                    )
                            )
                            Text(
                                text = stringResource(labelResId),
                                fontSize = 9.sp,
                                color = if (selected) StudioCyan else TextSecondary,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
            CanvasFillMode.TRANSPARENT -> {
                Text(
                    text = stringResource(R.string.canvas_transparent_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }
        }

        // Margin & Rounded Corners Sliders
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(stringResource(R.string.canvas_margin), style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            Slider(
                value = canvasFit.paddingNorm,
                onValueChange = onPaddingChange,
                valueRange = 0f..0.28f,
                modifier = Modifier.weight(1f),
                colors = SliderDefaults.colors(
                    thumbColor = StudioCyan,
                    activeTrackColor = StudioCyan,
                    inactiveTrackColor = HairlineBorder
                )
            )
            Text(stringResource(R.string.canvas_corners), style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            Slider(
                value = canvasFit.cornerRadiusNorm,
                onValueChange = onCornerRadiusChange,
                valueRange = 0f..0.12f,
                modifier = Modifier.weight(1f),
                colors = SliderDefaults.colors(
                    thumbColor = StudioTeal,
                    activeTrackColor = StudioTeal,
                    inactiveTrackColor = HairlineBorder
                )
            )
        }
    }
}
