package com.example.model

import android.net.Uri
import androidx.compose.ui.graphics.Color
import java.util.UUID

enum class EditorTool(val labelRes: String) {
    CROP("Recortar"),
    CANVAS("Lienzo"),
    FILTERS("Filtros"),
    ADJUST("Ajustes"),
    CUTOUT("Fondo"),
    TEXT("Texto"),
    DRAW("Dibujar"),
    VECTOR("Vector"),
    EXPORT("Exportar")
}

enum class OutputFormat(
    val displayName: String,
    val extension: String,
    val mimeType: String,
    val supportsQuality: Boolean,
    val supportsTransparency: Boolean,
    val description: String
) {
    JPEG("JPEG", "jpg", "image/jpeg", true, false, "Ligero y universal para fotos"),
    PNG("PNG", "png", "image/png", false, true, "Sin pérdida, conserva transparencias"),
    WEBP_LOSSY("WEBP", "webp", "image/webp", true, true, "Alta compresión moderna web"),
    WEBP_LOSSLESS("WEBP HD", "webp", "image/webp", false, true, "WebP sin pérdida y alfa"),
    BMP("BMP", "bmp", "image/bmp", false, true, "Mapa de bits sin compresión"),
    TIFF("TIFF", "tiff", "image/tiff", false, true, "Estándar de impresión y archivo"),
    ICO("ICO", "ico", "image/x-icon", false, true, "Icono compatible Windows (≤256px)"),
    PDF("PDF", "pdf", "application/pdf", true, false, "Documento PDF listo para imprimir o compartir")
}

enum class PdfPageSize(val label: String) {
    FIT("Ajustar"),
    A4("A4"),
    LETTER("Carta")
}

enum class ResizePreset(val label: String, val maxDimension: Int?, val scaleFactor: Float?) {
    ORIGINAL("Original", null, 1f),
    P75("75%", null, 0.75f),
    P50("50%", null, 0.50f),
    P25("25%", null, 0.25f),
    HD_1920("1920px", 1920, null),
    WEB_1080("1080px", 1080, null),
    MINI_720("720px", 720, null)
}

enum class FilterPreset(val label: String) {
    ORIGINAL("Original"),
    DOCUMENT("Documento"),
    DOC_COLOR("Doc Color"),
    CLEAR_HD("Nítido"),
    VIVID("Vívido"),
    CINEMA("Cine"),
    SOFT("Suave"),
    MATTE("Mate"),
    NOIR("Noir"),
    SEPIA("Sepia"),
    COOL("Frío"),
    WARM("Cálido"),
    VINTAGE("Vintage"),
    DRAMA("Drama"),
    FADE("Fade"),
    CYBER("Cyber")
}

enum class AspectRatioPreset(val label: String, val ratio: Float?) {
    FREE("Libre", null),
    SQUARE("1:1", 1f),
    PORTRAIT_4_5("4:5", 4f / 5f),
    CLASSIC_4_3("4:3", 4f / 3f),
    WIDE_16_9("16:9", 16f / 9f),
    STORY_9_16("9:16", 9f / 16f),
    PHOTO_3_2("3:2", 3f / 2f)
}

data class ColorAdjustments(
    val brightness: Float = 0f,   // -100..100
    val contrast: Float = 0f,     // -100..100
    val saturation: Float = 0f,   // -100..100
    val warmth: Float = 0f,       // -100..100
    val tint: Float = 0f,         // -100..100
    val exposure: Float = 0f,     // -100..100
    val vignette: Float = 0f,     // 0..100
    val sharpness: Float = 0f     // 0..100
) {
    val isDefault: Boolean
        get() = brightness == 0f && contrast == 0f && saturation == 0f &&
            warmth == 0f && tint == 0f && exposure == 0f &&
            vignette == 0f && sharpness == 0f
}

/** Normalized crop rect (0..1) relative to the rotated/flipped base image. */
data class NormalizedCropRect(
    val left: Float = 0f,
    val top: Float = 0f,
    val right: Float = 1f,
    val bottom: Float = 1f
) {
    val isFull: Boolean
        get() = left <= 0.002f && top <= 0.002f && right >= 0.998f && bottom >= 0.998f

    val width: Float get() = (right - left).coerceAtLeast(0.05f)
    val height: Float get() = (bottom - top).coerceAtLeast(0.05f)
}

data class TransformState(
    val rotationDegrees: Int = 0, // multiples of 90
    val straightenDegrees: Float = 0f, // -45..45
    val flipHorizontal: Boolean = false,
    val flipVertical: Boolean = false,
    val cropRect: NormalizedCropRect = NormalizedCropRect(),
    val aspectPreset: AspectRatioPreset = AspectRatioPreset.FREE
)

enum class TextFontOption(val label: String) {
    SPACE_GROTESK("Grotesk"),
    INTER("Clean"),
    PLAYFAIR("Editorial"),
    JETBRAINS("Mono"),
    PACIFICO("Script")
}

enum class TextBgStyle(val label: String) {
    NONE("Sin fondo"),
    SOLID("Sólido"),
    TRANSLUCENT("Cristal")
}

enum class TextAlignOption(val label: String) {
    LEFT("Izq"),
    CENTER("Centro"),
    RIGHT("Der")
}

data class TextLayer(
    val id: String = UUID.randomUUID().toString(),
    val text: String = "Nuevo texto",
    val normX: Float = 0.5f, // 0..1 relative to canvas
    val normY: Float = 0.5f, // 0..1 relative to canvas
    val scale: Float = 1f,
    val rotationDegrees: Float = 0f,
    val colorArgb: Long = 0xFFFFFFFFL,
    val bgColorArgb: Long = 0xFF0E1015L,
    val bgStyle: TextBgStyle = TextBgStyle.NONE,
    val fontOption: TextFontOption = TextFontOption.SPACE_GROTESK,
    val align: TextAlignOption = TextAlignOption.CENTER,
    val isBold: Boolean = true,
    val letterSpacing: Float = 0f,
    val fontSizeSp: Float = 26f
)

enum class BrushType(val label: String) {
    PEN("Pluma"),
    HIGHLIGHTER("Resaltador"),
    NEON("Neón"),
    ERASER("Borrador")
}

data class NormPoint(val x: Float, val y: Float, val pressure: Float = 1f)

data class DrawStroke(
    val id: String = UUID.randomUUID().toString(),
    val points: List<NormPoint>,
    val colorArgb: Long,
    val strokeWidthNorm: Float, // relative to min(width, height)
    val alpha: Float = 1f,
    val brushType: BrushType = BrushType.PEN
)

enum class CutoutToolMode(val label: String) {
    WAND("Varita"),
    ERASE("Borrar"),
    RESTORE("Restaurar")
}

enum class CutoutBackdrop(val label: String, val colorArgb: Long?) {
    TRANSPARENT("Transparente", null),
    WHITE("Blanco", 0xFFFFFFFFL),
    BLACK("Negro", 0xFF0A0B0EL),
    CYAN("Cian", 0xFF0E7490L),
    CORAL("Coral", 0xFFEA580CL),
    GRADIENT_STUDIO("Estudio", -1L)
}

data class ExtensionMismatch(
    val declaredExtension: String,
    val declaredFormat: String,
    val actualFormat: String,
    val actualExtension: String,
    val actualMimeType: String
)

data class ImageMetadata(
    val displayName: String,
    val mimeType: String,
    val formatLabel: String,
    val width: Int,
    val height: Int,
    val fileSizeBytes: Long,
    val sourceUri: Uri? = null,
    val hasAlpha: Boolean = false,
    val extensionMismatch: ExtensionMismatch? = null
)

data class ExportConfig(
    val format: OutputFormat = OutputFormat.JPEG,
    val quality: Int = 88,
    val resizePreset: ResizePreset = ResizePreset.ORIGINAL,
    val pdfPageSize: PdfPageSize = PdfPageSize.FIT,
    val flattenColorArgb: Long = 0xFFFFFFFFL,
    val fileNamePrefix: String = "pixelia"
)

data class ExportedItem(
    val id: String = UUID.randomUUID().toString(),
    val uri: Uri,
    val displayName: String,
    val formatLabel: String,
    val width: Int,
    val height: Int,
    val fileSizeBytes: Long,
    val timestampMillis: Long = System.currentTimeMillis()
)

enum class SocialRatioPreset(val label: String, val ratio: Float?, val platformHint: String) {
    ORIGINAL("Original", null, "Actual"),
    IG_SQUARE("1:1", 1f, "IG Post"),
    IG_PORTRAIT("4:5", 4f / 5f, "IG Feed"),
    STORY_TIKTOK("9:16", 9f / 16f, "TikTok/Reels"),
    FB_YOUTUBE("16:9", 16f / 9f, "YouTube/FB"),
    FB_COVER("Portada", 820f / 312f, "FB Cover"),
    PINTEREST("2:3", 2f / 3f, "Pinterest"),
    PHOTO_3_4("3:4", 3f / 4f, "Retrato"),
    CLASSIC_4_3("4:3", 4f / 3f, "Clásico")
}

enum class CanvasFillMode(val label: String) {
    BLUR("Difuminado"),
    COLOR("Color"),
    GRADIENT("Degradado"),
    TRANSPARENT("Transp.")
}

data class CanvasFitState(
    val ratioPreset: SocialRatioPreset = SocialRatioPreset.ORIGINAL,
    val fillMode: CanvasFillMode = CanvasFillMode.BLUR,
    val fillColorArgb: Long = 0xFFFFFFFFL,
    val gradientIndex: Int = 0,
    val blurStrength: Float = 0.55f,     // 0.1..1.0
    val paddingNorm: Float = 0f,         // 0.0..0.28
    val cornerRadiusNorm: Float = 0f     // 0.0..0.12
) {
    val isActive: Boolean
        get() = ratioPreset != SocialRatioPreset.ORIGINAL || paddingNorm > 0.005f || cornerRadiusNorm > 0.005f
}

data class EditorStateSnapshot(
    val filter: FilterPreset = FilterPreset.ORIGINAL,
    val adjustments: ColorAdjustments = ColorAdjustments(),
    val transform: TransformState = TransformState(),
    val canvasFit: CanvasFitState = CanvasFitState(),
    val textLayers: List<TextLayer> = emptyList(),
    val strokes: List<DrawStroke> = emptyList(),
    val cutoutBackdrop: CutoutBackdrop = CutoutBackdrop.TRANSPARENT,
    val hasCustomMask: Boolean = false
)

object StudioSwatches {
    val drawingColors = listOf(
        Color(0xFFFFFFFF),
        Color(0xFF0E1015),
        Color(0xFF38BDF8),
        Color(0xFF2DD4BF),
        Color(0xFF34D399),
        Color(0xFFFACC15),
        Color(0xFFFB923C),
        Color(0xFFFB7185),
        Color(0xFFA78BFA),
        Color(0xFFEC4899)
    )

    val flattenColors = listOf(
        0xFFFFFFFFL,
        0xFF0E1015L,
        0xFFE2E8F0L,
        0xFF38BDF8L,
        0xFFFB923CL,
        0xFF10B981L
    )

    val canvasColors = listOf(
        0xFFFFFFFFL,
        0xFF0E1015L,
        0xFF1E293BL,
        0xFFF8FAFCL,
        0xFFFEE2E2L,
        0xFFFEF3C7L,
        0xFFCCFBF1L,
        0xFFDBEAFEL,
        0xFFEDE9FEL,
        0xFF0F766EL,
        0xFFBE185DL,
        0xFFEA580CL
    )

    val canvasGradients: List<Pair<String, IntArray>> = listOf(
        "Atardecer" to intArrayOf(0xFFF97316.toInt(), 0xFFEC4899.toInt(), 0xFF6366F1.toInt()),
        "Océano" to intArrayOf(0xFF0F172A.toInt(), 0xFF0284C7.toInt(), 0xFF2DD4BF.toInt()),
        "Aurora" to intArrayOf(0xFF1E1B4B.toInt(), 0xFF7C3AED.toInt(), 0xFF14B8A6.toInt()),
        "Studio" to intArrayOf(0xFF0E1015.toInt(), 0xFF1E293B.toInt(), 0xFF334155.toInt()),
        "Durazno" to intArrayOf(0xFFFDE68A.toInt(), 0xFFFDBA74.toInt(), 0xFFFDA4AFL.toInt()),
        "Menta" to intArrayOf(0xFFD1FAE5.toInt(), 0xFFA5F3FC.toInt(), 0xFFC7D2FE.toInt())
    )
}
