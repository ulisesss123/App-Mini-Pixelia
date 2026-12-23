package com.example.ui

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.PdfPageSize
import com.example.ui.theme.ElevatedCard
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.SlateSurface
import com.example.ui.theme.StudioCyan
import com.example.ui.theme.StudioRose
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.EditorUiState
import com.example.viewmodel.MultiPdfPageItem
import kotlin.math.roundToInt

@Composable
fun MultiPdfScreen(
    state: EditorUiState,
    onBack: () -> Unit,
    onAddFromGallery: () -> Unit,
    onAddFromFiles: () -> Unit,
    onMovePage: (Int, Int) -> Unit,
    onRemovePage: (String) -> Unit,
    onClearAll: () -> Unit,
    onOpenPageInEditor: (MultiPdfPageItem) -> Unit,
    onPageSizeChange: (PdfPageSize) -> Unit,
    onQualityChange: (Int) -> Unit,
    onFlattenColorChange: (Long) -> Unit,
    onFileNameChange: (String) -> Unit,
    onSavePdf: () -> Unit,
    onSavePdfAs: () -> Unit,
    onSharePdf: () -> Unit
) {
    BackHandler(onBack = onBack)

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .windowInsetsPadding(WindowInsets.statusBars)
            .navigationBarsPadding()
    ) {
        val isWide = maxWidth >= 720.dp
        val columns = when {
            maxWidth >= 1080.dp -> 4
            maxWidth >= 720.dp -> 3
            maxWidth >= 480.dp -> 3
            else -> 2
        }

        Column(modifier = Modifier.fillMaxSize()) {
            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(58.dp)
                    .background(SlateSurface)
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("multi_pdf_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Volver",
                        tint = TextPrimary
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Imágenes a PDF",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (state.multiPdfPages.isEmpty()) {
                            "Selecciona varias imágenes"
                        } else {
                            "${state.multiPdfPages.size} ${if (state.multiPdfPages.size == 1) "página" else "páginas"} · Ordena y exporta"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary,
                        maxLines = 1
                    )
                }
                if (state.multiPdfPages.isNotEmpty()) {
                    IconButton(
                        onClick = onClearAll,
                        modifier = Modifier.testTag("multi_pdf_clear_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteSweep,
                            contentDescription = "Limpiar lista",
                            tint = StudioRose
                        )
                    }
                }
                IconButton(
                    onClick = onAddFromFiles,
                    modifier = Modifier.testTag("multi_pdf_add_files_top")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.FolderOpen,
                        contentDescription = "Añadir desde archivos",
                        tint = TextPrimary
                    )
                }
                IconButton(
                    onClick = onAddFromGallery,
                    modifier = Modifier.testTag("multi_pdf_add_gallery_top")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AddPhotoAlternate,
                        contentDescription = "Añadir desde galería",
                        tint = StudioCyan
                    )
                }
            }
            HorizontalDivider(color = HairlineBorder, thickness = 1.dp)

            if (isWide) {
                Row(modifier = Modifier.weight(1f)) {
                    MultiPdfGridArea(
                        pages = state.multiPdfPages,
                        columns = columns,
                        onAddFromGallery = onAddFromGallery,
                        onAddFromFiles = onAddFromFiles,
                        onMovePage = onMovePage,
                        onRemovePage = onRemovePage,
                        onOpenPageInEditor = onOpenPageInEditor,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )
                    VerticalDivider(color = HairlineBorder, thickness = 1.dp)
                    MultiPdfOptionsPanel(
                        state = state,
                        onPageSizeChange = onPageSizeChange,
                        onQualityChange = onQualityChange,
                        onFlattenColorChange = onFlattenColorChange,
                        onFileNameChange = onFileNameChange,
                        onSavePdf = onSavePdf,
                        onSavePdfAs = onSavePdfAs,
                        onSharePdf = onSharePdf,
                        modifier = Modifier
                            .width(340.dp)
                            .fillMaxHeight()
                            .background(SlateSurface)
                    )
                }
            } else {
                MultiPdfGridArea(
                    pages = state.multiPdfPages,
                    columns = columns,
                    onAddFromGallery = onAddFromGallery,
                    onAddFromFiles = onAddFromFiles,
                    onMovePage = onMovePage,
                    onRemovePage = onRemovePage,
                    onOpenPageInEditor = onOpenPageInEditor,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                )
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = SlateSurface,
                    border = BorderStroke(1.dp, HairlineBorder)
                ) {
                    MultiPdfOptionsPanel(
                        state = state,
                        onPageSizeChange = onPageSizeChange,
                        onQualityChange = onQualityChange,
                        onFlattenColorChange = onFlattenColorChange,
                        onFileNameChange = onFileNameChange,
                        onSavePdf = onSavePdf,
                        onSavePdfAs = onSavePdfAs,
                        onSharePdf = onSharePdf,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

@Composable
private fun MultiPdfGridArea(
    pages: List<MultiPdfPageItem>,
    columns: Int,
    onAddFromGallery: () -> Unit,
    onAddFromFiles: () -> Unit,
    onMovePage: (Int, Int) -> Unit,
    onRemovePage: (String) -> Unit,
    onOpenPageInEditor: (MultiPdfPageItem) -> Unit,
    modifier: Modifier = Modifier
) {
    if (pages.isEmpty()) {
        Box(
            modifier = modifier.padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = ElevatedCard,
                border = BorderStroke(1.dp, HairlineBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = StudioCyan.copy(alpha = 0.14f),
                        modifier = Modifier.size(64.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.PictureAsPdf,
                                contentDescription = null,
                                tint = StudioCyan,
                                modifier = Modifier.size(32.dp)
                            )
                        }
                    }
                    Text(
                        text = "Crea un PDF con varias imágenes",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                    Text(
                        text = "Elige todas las fotos que quieras, ordénalas y exporta un solo documento PDF.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = onAddFromGallery,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("multi_pdf_empty_gallery_btn"),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = StudioCyan,
                                contentColor = ObsidianBg
                            )
                        ) {
                            Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Galería", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = onAddFromFiles,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("multi_pdf_empty_files_btn"),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, HairlineBorder)
                        ) {
                            Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Archivos", color = TextPrimary, maxLines = 1)
                        }
                    }
                }
            }
        }
        return
    }

    LazyVerticalGrid(
        columns = GridCells.Fixed(columns),
        modifier = modifier,
        contentPadding = PaddingValues(14.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        itemsIndexed(pages, key = { _, item -> item.id }) { index, item ->
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = ElevatedCard,
                border = BorderStroke(1.dp, HairlineBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { onOpenPageInEditor(item) }
            ) {
                Column {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(0.85f)
                            .background(Color(0xFF141821)),
                        contentAlignment = Alignment.Center
                    ) {
                        if (item.thumbnail != null) {
                            Image(
                                bitmap = item.thumbnail.asImageBitmap(),
                                contentDescription = item.displayName,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            CircularProgressIndicator(
                                color = StudioCyan,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(22.dp)
                            )
                        }

                        // Page badge
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Color(0xCC0E1015),
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(6.dp)
                        ) {
                            Text(
                                text = "${index + 1}",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = StudioCyan,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }

                        // Remove button (48dp touch target)
                        IconButton(
                            onClick = { onRemovePage(item.id) },
                            modifier = Modifier.align(Alignment.TopEnd)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(26.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xCC0E1015)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Quitar página ${index + 1}",
                                    tint = StudioRose,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        IconButton(
                            onClick = { onMovePage(index, index - 1) },
                            enabled = index > 0
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Mover página atrás",
                                tint = if (index > 0) TextPrimary else TextSecondary.copy(alpha = 0.3f),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Text(
                            text = item.displayName,
                            fontSize = 11.sp,
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = { onMovePage(index, index + 1) },
                            enabled = index < pages.lastIndex
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                contentDescription = "Mover página adelante",
                                tint = if (index < pages.lastIndex) TextPrimary else TextSecondary.copy(alpha = 0.3f),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MultiPdfOptionsPanel(
    state: EditorUiState,
    onPageSizeChange: (PdfPageSize) -> Unit,
    onQualityChange: (Int) -> Unit,
    onFlattenColorChange: (Long) -> Unit,
    onFileNameChange: (String) -> Unit,
    onSavePdf: () -> Unit,
    onSavePdfAs: () -> Unit,
    onSharePdf: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bgOptions = listOf(
        0xFFFFFFFFL to "Blanco",
        0xFF000000L to "Negro",
        0xFFF1F5F9L to "Gris"
    )
    val hasPages = state.multiPdfPages.isNotEmpty()

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        OutlinedTextField(
            value = state.multiPdfFileName,
            onValueChange = onFileNameChange,
            label = { Text("Nombre del PDF") },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("multi_pdf_filename_input"),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = StudioCyan,
                unfocusedBorderColor = HairlineBorder,
                focusedLabelColor = StudioCyan,
                unfocusedLabelColor = TextSecondary,
                focusedTextColor = TextPrimary,
                unfocusedTextColor = TextPrimary
            )
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Página:",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
            PdfPageSize.entries.forEach { sizeOption ->
                val selected = state.multiPdfPageSize == sizeOption
                FilterChip(
                    selected = selected,
                    onClick = { onPageSizeChange(sizeOption) },
                    label = { Text(sizeOption.label, style = MaterialTheme.typography.labelMedium) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = StudioCyan.copy(alpha = 0.22f),
                        selectedLabelColor = StudioCyan,
                        containerColor = ElevatedCard,
                        labelColor = TextSecondary
                    )
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Calidad",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
            Slider(
                value = state.multiPdfQuality.toFloat(),
                onValueChange = { onQualityChange(it.roundToInt()) },
                valueRange = 20f..100f,
                modifier = Modifier.weight(1f),
                colors = SliderDefaults.colors(
                    thumbColor = StudioCyan,
                    activeTrackColor = StudioCyan,
                    inactiveTrackColor = HairlineBorder
                )
            )
            Text(
                text = "${state.multiPdfQuality}%",
                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                color = StudioCyan,
                modifier = Modifier.width(38.dp)
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Fondo PNG:",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
            bgOptions.forEach { (argb, label) ->
                val selected = state.multiPdfFlattenColorArgb == argb
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(Color(argb.toInt()))
                        .clickable { onFlattenColorChange(argb) }
                        .border(
                            width = if (selected) 2.5.dp else 1.dp,
                            color = if (selected) StudioCyan else HairlineBorder,
                            shape = CircleShape
                        )
                )
                Text(
                    text = label,
                    fontSize = 11.sp,
                    color = if (selected) StudioCyan else TextSecondary
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = onSavePdf,
                enabled = hasPages && !state.isExporting,
                modifier = Modifier
                    .weight(1.25f)
                    .height(48.dp)
                    .testTag("multi_pdf_save_button"),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = StudioCyan,
                    contentColor = ObsidianBg
                )
            ) {
                Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(if (state.isExporting) "Creando…" else "Guardar PDF", maxLines = 1)
            }
            OutlinedButton(
                onClick = onSavePdfAs,
                enabled = hasPages && !state.isExporting,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("multi_pdf_save_as_button"),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, HairlineBorder),
                contentPadding = PaddingValues(horizontal = 8.dp)
            ) {
                Icon(Icons.Rounded.SaveAlt, contentDescription = null, modifier = Modifier.size(17.dp), tint = TextPrimary)
                Spacer(modifier = Modifier.width(4.dp))
                Text("Guardar…", color = TextPrimary, style = MaterialTheme.typography.labelMedium, maxLines = 1)
            }
            OutlinedButton(
                onClick = onSharePdf,
                enabled = hasPages && !state.isExporting,
                modifier = Modifier
                    .height(48.dp)
                    .testTag("multi_pdf_share_button"),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, HairlineBorder),
                contentPadding = PaddingValues(horizontal = 12.dp)
            ) {
                Icon(Icons.Rounded.Share, contentDescription = "Compartir PDF", modifier = Modifier.size(18.dp), tint = StudioCyan)
            }
        }
    }
}
