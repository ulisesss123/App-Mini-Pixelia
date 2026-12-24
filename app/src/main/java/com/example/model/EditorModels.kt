package com.example.model

import android.net.Uri
import androidx.annotation.StringRes
import androidx.compose.ui.graphics.Color
import com.example.R
import java.util.UUID

enum class EditorTool(@StringRes val labelResId: Int) {
    CROP(R.string.tool_crop),
    CANVAS(R.string.tool_canvas),
    FILTERS(R.string.tool_filters),
    ADJUST(R.string.tool_adjust),
    CUTOUT(R.string.tool_cutout),
    TEXT(R.string.tool_text),
    DRAW(R.string.tool_draw),
    VECTOR(R.string.tool_vector),
    EXPORT(R.string.tool_export)
}

enum class OutputFormat(
    val displayName: String,
    val extension: String,
    val mimeType: String,
    val supportsQuality: Boolean,
    val supportsTransparency: Boolean,
    @StringRes val descriptionResId: Int
) {
    JPEG("JPEG", "jpg", "image/jpeg", true, false, R.string.format_jpeg_desc),
    PNG("PNG", "png", "image/png", false, true, R.string.format_png_desc),
    WEBP_LOSSY("WEBP", "webp", "image/webp", true, true, R.string.format_webp_lossy_desc),
    WEBP_LOSSLESS("WEBP HD", "webp", "image/webp", false, true, R.string.format_webp_lossless_desc),
    BMP("BMP", "bmp", "image/bmp", false, true, R.string.format_bmp_desc),
    TIFF("TIFF", "tiff", "image/tiff", false, true, R.string.format_tiff_desc),
    ICO("ICO", "ico", "image/x-icon", false, true, R.string.format_ico_desc),
    PDF("PDF", "pdf", "application/pdf", true, false, R.string.format_pdf_desc)
}

enum class PdfPageSize(@StringRes val labelResId: Int) {
    FIT(R.string.pdf_page_fit),
    A4(R.string.pdf_page_a4),
    LETTER(R.string.pdf_page_letter)
}

enum class ResizePreset(
    val label: String?,
    @StringRes val labelResId: Int?,
    val maxDimension: Int?,
    val scaleFactor: Float?
) {
    ORIGINAL(null, R.string.filter_original, null, 1f),
    P75("75%", null, null, 0.75f),
    P50("50%", null, null, 0.50f),
    P25("25%", null, null, 0.25f),
    HD_1920("1920px", null, 1920, null),
    WEB_1080("1080px", null, 1080, null),
    MINI_720("720px", null, 720, null)
}

enum class FilterPreset(@StringRes val labelResId: Int) {
    ORIGINAL(R.string.filter_original),
    DOCUMENT(R.string.filter_document),
    DOC_COLOR(R.string.filter_doc_color),
    CLEAR_HD(R.string.filter_clear_hd),
    VIVID(R.string.filter_vivid),
    CINEMA(R.string.filter_cinema),
    SOFT(R.string.filter_soft),
    MATTE(R.string.filter_matte),
    NOIR(R.string.filter_noir),
    SEPIA(R.string.filter_sepia),
    COOL(R.string.filter_cool),
    WARM(R.string.filter_warm),
    VINTAGE(R.string.filter_vintage),
    DRAMA(R.string.filter_drama),
    FADE(R.string.filter_fade),
    CYBER(R.string.filter_cyber)
}

enum class AspectRatioPreset(
    val label: String?,
    @StringRes val labelResId: Int?,
    val ratio: Float?
) {
    FREE(null, R.string.aspect_free, null),
    SQUARE("1:1", null, 1f),
    PORTRAIT_4_5("4:5", null, 4f / 5f),
    CLASSIC_4_3("4:3", null, 4f / 3f),
    WIDE_16_9("16:9", null, 16f / 9f),
    STORY_9_16("9:16", null, 9f / 16f),
    PHOTO_3_2("3:2", null, 3f / 2f)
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

enum class TextFontOption(@StringRes val labelResId: Int) {
    SPACE_GROTESK(R.string.text_font_grotesk),
    INTER(R.string.text_font_clean),
    PLAYFAIR(R.string.text_font_editorial),
    JETBRAINS(R.string.text_font_mono),
    PACIFICO(R.string.text_font_script)
}

enum class TextBgStyle(@StringRes val labelResId: Int) {
    NONE(R.string.text_bg_none),
    SOLID(R.string.text_bg_solid),
    TRANSLUCENT(R.string.text_bg_glass)
}

enum class TextAlignOption(@StringRes val labelResId: Int) {
    LEFT(R.string.text_align_left),
    CENTER(R.string.text_align_center),
    RIGHT(R.string.text_align_right)
}

data class TextLayer(
    val id: String = UUID.randomUUID().toString(),
    val text: String = "",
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

enum class BrushType(@StringRes val labelResId: Int) {
    PEN(R.string.brush_pen),
    HIGHLIGHTER(R.string.brush_highlighter),
    NEON(R.string.brush_neon),
    ERASER(R.string.brush_eraser)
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

enum class CutoutToolMode(@StringRes val labelResId: Int) {
    WAND(R.string.cutout_magic_wand),
    ERASE(R.string.cutout_erase),
    RESTORE(R.string.cutout_restore)
}

enum class CutoutBackdrop(@StringRes val labelResId: Int, val colorArgb: Long?) {
    TRANSPARENT(R.string.backdrop_transparent, null),
    WHITE(R.string.backdrop_white, 0xFFFFFFFFL),
    BLACK(R.string.backdrop_black, 0xFF0A0B0EL),
    CYAN(R.string.backdrop_cyan, 0xFF0E7490L),
    CORAL(R.string.backdrop_coral, 0xFFEA580CL),
    GRADIENT_STUDIO(R.string.backdrop_studio, -1L)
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

enum class SocialRatioPreset(
    val label: String?,
    @StringRes val labelResId: Int?,
    val ratio: Float?,
    val platformHint: String?,
    @StringRes val platformHintResId: Int?
) {
    ORIGINAL(null, R.string.canvas_ratio_original, null, null, R.string.canvas_hint_current),
    IG_SQUARE("1:1", null, 1f, "IG Post", null),
    IG_PORTRAIT("4:5", null, 4f / 5f, "IG Feed", null),
    STORY_TIKTOK("9:16", null, 9f / 16f, "TikTok/Reels", null),
    FB_YOUTUBE("16:9", null, 16f / 9f, "YouTube/FB", null),
    FB_COVER(null, R.string.canvas_ratio_cover, 820f / 312f, "FB Cover", null),
    PINTEREST("2:3", null, 2f / 3f, "Pinterest", null),
    PHOTO_3_4("3:4", null, 3f / 4f, null, R.string.canvas_hint_portrait),
    CLASSIC_4_3("4:3", null, 4f / 3f, null, R.string.canvas_hint_classic)
}

enum class CanvasFillMode(@StringRes val labelResId: Int) {
    BLUR(R.string.canvas_fill_blur),
    COLOR(R.string.canvas_fill_color),
    GRADIENT(R.string.canvas_fill_gradient),
    TRANSPARENT(R.string.canvas_fill_transparent)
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

    val canvasGradients: List<Pair<Int, IntArray>> = listOf(
        R.string.gradient_sunset to intArrayOf(0xFFF97316.toInt(), 0xFFEC4899.toInt(), 0xFF6366F1.toInt()),
        R.string.gradient_ocean to intArrayOf(0xFF0F172A.toInt(), 0xFF0284C7.toInt(), 0xFF2DD4BF.toInt()),
        R.string.gradient_aurora to intArrayOf(0xFF1E1B4B.toInt(), 0xFF7C3AED.toInt(), 0xFF14B8A6.toInt()),
        R.string.gradient_studio to intArrayOf(0xFF0E1015.toInt(), 0xFF1E293B.toInt(), 0xFF334155.toInt()),
        R.string.gradient_peach to intArrayOf(0xFFFDE68A.toInt(), 0xFFFDBA74.toInt(), 0xFFFDA4AFL.toInt()),
        R.string.gradient_mint to intArrayOf(0xFFD1FAE5.toInt(), 0xFFA5F3FC.toInt(), 0xFFC7D2FE.toInt())
    )
}
