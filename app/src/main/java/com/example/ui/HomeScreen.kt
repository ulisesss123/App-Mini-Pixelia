package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.Compress
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.EditorTool
import com.example.ui.theme.ElevatedCard
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.StudioAmber
import com.example.ui.theme.StudioCyan
import com.example.ui.theme.StudioEmerald
import com.example.ui.theme.StudioRose
import com.example.ui.theme.StudioTeal
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

private data class QuickToolItem(
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val accent: Color,
    val tool: EditorTool,
    val testTag: String? = null
)

@Composable
fun HomeScreen(
    onPickPhoto: (EditorTool?) -> Unit,
    onBrowseFiles: (EditorTool?) -> Unit,
    onOpenSample: (EditorTool) -> Unit,
    onOpenMultiPdf: () -> Unit = {}
) {
    var visible by remember { mutableStateOf(false) }
    var showConvertDialog by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { visible = true }

    if (showConvertDialog) {
        ConvertModeDialog(
            onDismiss = { showConvertDialog = false },
            onSingleImage = {
                showConvertDialog = false
                onPickPhoto(EditorTool.EXPORT)
            },
            onMultipleToPdf = {
                showConvertDialog = false
                onOpenMultiPdf()
            }
        )
    }

    val quickTools = listOf(
        QuickToolItem(
            stringResource(R.string.quick_convert_title),
            stringResource(R.string.quick_convert_subtitle),
            Icons.Rounded.SwapHoriz,
            StudioCyan,
            EditorTool.EXPORT,
            "quick_convert_card"
        ),
        QuickToolItem(
            stringResource(R.string.quick_cutout_title),
            stringResource(R.string.quick_cutout_subtitle),
            Icons.Rounded.AutoFixHigh,
            StudioTeal,
            EditorTool.CUTOUT,
            "quick_cutout_card"
        ),
        QuickToolItem(
            stringResource(R.string.quick_compress_title),
            stringResource(R.string.quick_compress_subtitle),
            Icons.Rounded.Compress,
            StudioAmber,
            EditorTool.EXPORT,
            "quick_compress_card"
        ),
        QuickToolItem(
            stringResource(R.string.quick_crop_title),
            stringResource(R.string.quick_crop_subtitle),
            Icons.Rounded.Crop,
            StudioRose,
            EditorTool.CROP,
            "quick_crop_card"
        ),
        QuickToolItem(
            stringResource(R.string.quick_filters_title),
            stringResource(R.string.quick_filters_subtitle),
            Icons.Rounded.Tune,
            StudioEmerald,
            EditorTool.FILTERS
        ),
        QuickToolItem(
            stringResource(R.string.quick_draw_title),
            stringResource(R.string.quick_draw_subtitle),
            Icons.Rounded.Brush,
            Color(0xFFA78BFA),
            EditorTool.DRAW
        )
    )

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
    ) {
        val isExpanded = maxWidth >= 840.dp
        val isMedium = maxWidth in 600.dp..839.dp
        val horizontalPad = when {
            isExpanded -> 32.dp
            isMedium -> 28.dp
            else -> 20.dp
        }
        val contentMaxWidth = when {
            isExpanded -> 1160.dp
            isMedium -> 780.dp
            else -> 680.dp
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .widthIn(max = contentMaxWidth)
                .align(Alignment.TopCenter)
                .padding(horizontal = horizontalPad),
            verticalArrangement = Arrangement.spacedBy(if (isExpanded) 24.dp else 20.dp)
        ) {
            Spacer(modifier = Modifier.height(if (isExpanded) 12.dp else 6.dp))

            HomeBrandBar()

            if (isExpanded) {
                // Canonical Expanded Tablet / Desktop Dashboard: Hero + Sample on left, 2×3 Bento on right
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(24.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Column(
                        modifier = Modifier.weight(1.08f),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        HomeHeroCard(
                            visible = visible,
                            heroHeight = 320.dp,
                            onPickPhoto = { onPickPhoto(null) },
                            onBrowseFiles = { onBrowseFiles(null) }
                        )
                        HomeSampleCard(onOpenSample = { onOpenSample(EditorTool.FILTERS) })
                    }
                    QuickToolsGrid(
                        tools = quickTools,
                        columns = 2,
                        onToolClick = { item ->
                            if (item.testTag == "quick_convert_card") {
                                showConvertDialog = true
                            } else {
                                onPickPhoto(item.tool)
                            }
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            } else {
                HomeHeroCard(
                    visible = visible,
                    heroHeight = if (isMedium) 270.dp else 238.dp,
                    onPickPhoto = { onPickPhoto(null) },
                    onBrowseFiles = { onBrowseFiles(null) }
                )
                QuickToolsGrid(
                    tools = quickTools,
                    columns = if (isMedium) 3 else 2,
                    onToolClick = { item ->
                        if (item.testTag == "quick_convert_card") {
                            showConvertDialog = true
                        } else {
                            onPickPhoto(item.tool)
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                HomeSampleCard(onOpenSample = { onOpenSample(EditorTool.FILTERS) })
            }

            Spacer(modifier = Modifier.height(20.dp))
        }
    }
}

@Composable
private fun HomeBrandBar() {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.ic_pixelia_foreground),
                contentDescription = stringResource(R.string.cd_app_logo),
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .border(1.dp, HairlineBorder, RoundedCornerShape(12.dp)),
                contentScale = ContentScale.Crop
            )
            Column {
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.headlineSmall,
                    color = TextPrimary
                )
                Text(
                    text = stringResource(R.string.hero_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }
        }

        Surface(
            shape = RoundedCornerShape(50),
            color = StudioCyan.copy(alpha = 0.14f),
            border = BorderStroke(1.dp, StudioCyan.copy(alpha = 0.35f))
        ) {
            Text(
                text = stringResource(R.string.badge_pro),
                style = MaterialTheme.typography.labelSmall,
                color = StudioCyan,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
            )
        }
    }
}

@Composable
private fun HomeHeroCard(
    visible: Boolean,
    heroHeight: Dp,
    onPickPhoto: () -> Unit,
    onBrowseFiles: () -> Unit
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn() + slideInVertically { it / 8 }
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(heroHeight)
                .clip(RoundedCornerShape(24.dp))
                .border(1.dp, HairlineBorder, RoundedCornerShape(24.dp))
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_hero_studio),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color(0x330E1015),
                                Color(0xB80E1015),
                                Color(0xF50E1015)
                            )
                        )
                    )
            )
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(20.dp),
                verticalArrangement = Arrangement.Bottom
            ) {
                Text(
                    text = stringResource(R.string.hero_title),
                    style = MaterialTheme.typography.displayMedium.copy(
                        fontSize = if (heroHeight >= 270.dp) 28.sp else 26.sp,
                        lineHeight = if (heroHeight >= 270.dp) 34.sp else 31.sp
                    ),
                    color = TextPrimary
                )
                Spacer(modifier = Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onPickPhoto,
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("open_image_button"),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = StudioCyan,
                            contentColor = ObsidianBg
                        ),
                        contentPadding = PaddingValues(horizontal = 14.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PhotoLibrary,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.action_open_photo),
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1
                        )
                    }
                    OutlinedButton(
                        onClick = onBrowseFiles,
                        modifier = Modifier
                            .height(50.dp)
                            .testTag("browse_files_button"),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, TextPrimary.copy(alpha = 0.28f)),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = Color(0x55161922),
                            contentColor = TextPrimary
                        ),
                        contentPadding = PaddingValues(horizontal = 14.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FolderOpen,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.action_browse_files),
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickToolsGrid(
    tools: List<QuickToolItem>,
    columns: Int,
    onToolClick: (QuickToolItem) -> Unit,
    modifier: Modifier = Modifier
) {
    val rows = remember(tools, columns) { tools.chunked(columns) }
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = stringResource(R.string.section_quick_tools),
            style = MaterialTheme.typography.titleMedium,
            color = TextPrimary
        )
        rows.forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                rowItems.forEach { item ->
                    QuickToolCard(
                        title = item.title,
                        subtitle = item.subtitle,
                        icon = item.icon,
                        accent = item.accent,
                        modifier = Modifier
                            .weight(1f)
                            .let { m -> if (item.testTag != null) m.testTag(item.testTag) else m },
                        onClick = { onToolClick(item) }
                    )
                }
                repeat((columns - rowItems.size).coerceAtLeast(0)) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun ConvertModeDialog(
    onDismiss: () -> Unit,
    onSingleImage: () -> Unit,
    onMultipleToPdf: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ElevatedCard,
        title = {
            Text(
                text = stringResource(R.string.convert_dialog_title),
                color = TextPrimary
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ConvertOptionRow(
                    title = stringResource(R.string.convert_single_title),
                    subtitle = stringResource(R.string.convert_single_subtitle),
                    icon = Icons.Rounded.SwapHoriz,
                    accent = StudioCyan,
                    testTag = "convert_single_option",
                    onClick = onSingleImage
                )
                ConvertOptionRow(
                    title = stringResource(R.string.convert_multi_title),
                    subtitle = stringResource(R.string.convert_multi_subtitle),
                    icon = Icons.Rounded.PictureAsPdf,
                    accent = StudioAmber,
                    testTag = "convert_multi_pdf_option",
                    onClick = onMultipleToPdf
                )
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel), color = TextSecondary)
            }
        }
    )
}

@Composable
private fun ConvertOptionRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag(testTag),
        shape = RoundedCornerShape(14.dp),
        color = ObsidianBg,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = accent.copy(alpha = 0.16f),
                modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = TextPrimary
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }
        }
    }
}

@Composable
private fun HomeSampleCard(onOpenSample: () -> Unit) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onOpenSample)
            .testTag("try_sample_card"),
        shape = RoundedCornerShape(18.dp),
        color = ElevatedCard,
        border = BorderStroke(1.dp, StudioCyan.copy(alpha = 0.28f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_sample_studio),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(58.dp)
                    .clip(RoundedCornerShape(12.dp))
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.action_try_sample),
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary
                )
                Text(
                    text = stringResource(R.string.sample_card_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    maxLines = 2
                )
            }
            Surface(
                shape = CircleShape,
                color = StudioCyan.copy(alpha = 0.16f),
                modifier = Modifier.size(38.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = StudioCyan,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun QuickToolCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        color = ElevatedCard,
        border = BorderStroke(1.dp, HairlineBorder)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = accent.copy(alpha = 0.16f),
                modifier = Modifier.size(36.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
