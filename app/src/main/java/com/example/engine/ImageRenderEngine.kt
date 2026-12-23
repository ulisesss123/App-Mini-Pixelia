package com.example.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.model.BrushType
import com.example.model.CanvasFillMode
import com.example.model.CanvasFitState
import com.example.model.ColorAdjustments
import com.example.model.CutoutBackdrop
import com.example.model.DrawStroke
import com.example.model.FilterPreset
import com.example.model.StudioSwatches
import com.example.model.TextAlignOption
import com.example.model.TextBgStyle
import com.example.model.TextFontOption
import com.example.model.TextLayer
import com.example.model.TransformState
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

object ImageRenderEngine {

    /**
     * Generates a combined Android [ColorMatrix] from a [FilterPreset] and manual [ColorAdjustments].
     */
    fun buildColorMatrix(filter: FilterPreset, adj: ColorAdjustments): ColorMatrix {
        val result = ColorMatrix()

        // 1. Filter preset matrix
        result.postConcat(filterMatrix(filter))

        // 2. Exposure (-100..100 mapped to multiplicative gain)
        if (adj.exposure != 0f) {
            val gain = 2f.pow(adj.exposure / 65f)
            result.postConcat(ColorMatrix(floatArrayOf(
                gain, 0f, 0f, 0f, 0f,
                0f, gain, 0f, 0f, 0f,
                0f, 0f, gain, 0f, 0f,
                0f, 0f, 0f, 1f, 0f
            )))
        }

        // 3. Brightness (-100..100)
        if (adj.brightness != 0f) {
            val b = adj.brightness * 1.4f
            result.postConcat(ColorMatrix(floatArrayOf(
                1f, 0f, 0f, 0f, b,
                0f, 1f, 0f, 0f, b,
                0f, 0f, 1f, 0f, b,
                0f, 0f, 0f, 1f, 0f
            )))
        }

        // 4. Contrast (-100..100)
        if (adj.contrast != 0f) {
            val c = (1f + adj.contrast / 100f).coerceIn(0.2f, 2.5f)
            val t = (-0.5f * c + 0.5f) * 255f
            result.postConcat(ColorMatrix(floatArrayOf(
                c, 0f, 0f, 0f, t,
                0f, c, 0f, 0f, t,
                0f, 0f, c, 0f, t,
                0f, 0f, 0f, 1f, 0f
            )))
        }

        // 5. Saturation (-100..100)
        if (adj.saturation != 0f) {
            val sat = (1f + adj.saturation / 100f).coerceIn(0f, 2.4f)
            val satMatrix = ColorMatrix().apply { setSaturation(sat) }
            result.postConcat(satMatrix)
        }

        // 6. Warmth / Temperature (-100..100)
        if (adj.warmth != 0f) {
            val w = adj.warmth * 0.42f
            result.postConcat(ColorMatrix(floatArrayOf(
                1f, 0f, 0f, 0f, w,
                0f, 1f, 0f, 0f, w * 0.2f,
                0f, 0f, 1f, 0f, -w,
                0f, 0f, 0f, 1f, 0f
            )))
        }

        // 7. Tint (-100..100 green <-> magenta)
        if (adj.tint != 0f) {
            val ti = adj.tint * 0.35f
            result.postConcat(ColorMatrix(floatArrayOf(
                1f, 0f, 0f, 0f, ti * 0.6f,
                0f, 1f, 0f, 0f, -ti,
                0f, 0f, 1f, 0f, ti * 0.6f,
                0f, 0f, 0f, 1f, 0f
            )))
        }

        return result
    }

    fun filterMatrix(preset: FilterPreset): ColorMatrix {
        return when (preset) {
            FilterPreset.ORIGINAL -> ColorMatrix()
            FilterPreset.DOCUMENT -> ColorMatrix().apply {
                // High-contrast scanner look: gray/shadowed paper becomes crisp white, ink stays dark
                setSaturation(0f)
                postConcat(contrastScaleMatrix(2.15f, 32f))
            }
            FilterPreset.DOC_COLOR -> ColorMatrix().apply {
                // Color document / whiteboard scan: brightens paper while keeping stamps & signatures vivid
                setSaturation(1.28f)
                postConcat(contrastScaleMatrix(1.48f, 28f))
            }
            FilterPreset.CLEAR_HD -> ColorMatrix().apply {
                setSaturation(1.16f)
                postConcat(contrastScaleMatrix(1.18f, 2f))
            }
            FilterPreset.VIVID -> ColorMatrix().apply {
                setSaturation(1.42f)
                postConcat(contrastScaleMatrix(1.12f, 4f))
            }
            FilterPreset.CINEMA -> ColorMatrix(floatArrayOf(
                1.08f, -0.04f, -0.06f, 0f, -8f,
                -0.02f, 1.02f, 0.04f, 0f, -2f,
                0.02f, 0.06f, 1.18f, 0f, 10f,
                0f, 0f, 0f, 1f, 0f
            ))
            FilterPreset.SOFT -> ColorMatrix().apply {
                setSaturation(0.94f)
                postConcat(contrastScaleMatrix(0.90f, 12f))
                postConcat(ColorMatrix(floatArrayOf(
                    1.03f, 0f, 0f, 0f, 6f,
                    0f, 1.01f, 0f, 0f, 2f,
                    0f, 0f, 0.96f, 0f, -4f,
                    0f, 0f, 0f, 1f, 0f
                )))
            }
            FilterPreset.MATTE -> ColorMatrix(floatArrayOf(
                0.88f, 0f, 0f, 0f, 22f,
                0f, 0.88f, 0f, 0f, 20f,
                0f, 0f, 0.90f, 0f, 24f,
                0f, 0f, 0f, 1f, 0f
            ))
            FilterPreset.NOIR -> ColorMatrix().apply {
                setSaturation(0f)
                postConcat(contrastScaleMatrix(1.32f, -6f))
            }
            FilterPreset.SEPIA -> ColorMatrix(floatArrayOf(
                0.393f, 0.769f, 0.189f, 0f, 0f,
                0.349f, 0.686f, 0.168f, 0f, 0f,
                0.272f, 0.534f, 0.131f, 0f, 0f,
                0f, 0f, 0f, 1f, 0f
            ))
            FilterPreset.COOL -> ColorMatrix(floatArrayOf(
                0.92f, 0f, 0f, 0f, -6f,
                0f, 0.98f, 0f, 0f, 2f,
                0f, 0f, 1.16f, 0f, 16f,
                0f, 0f, 0f, 1f, 0f
            ))
            FilterPreset.WARM -> ColorMatrix(floatArrayOf(
                1.14f, 0f, 0f, 0f, 16f,
                0f, 1.04f, 0f, 0f, 4f,
                0f, 0f, 0.88f, 0f, -10f,
                0f, 0f, 0f, 1f, 0f
            ))
            FilterPreset.VINTAGE -> ColorMatrix(floatArrayOf(
                0.96f, 0.14f, 0.04f, 0f, 10f,
                0.06f, 0.90f, 0.06f, 0f, 8f,
                0.02f, 0.08f, 0.76f, 0f, 12f,
                0f, 0f, 0f, 1f, 0f
            ))
            FilterPreset.DRAMA -> ColorMatrix().apply {
                setSaturation(0.75f)
                postConcat(contrastScaleMatrix(1.42f, -14f))
            }
            FilterPreset.FADE -> ColorMatrix(floatArrayOf(
                0.82f, 0.06f, 0.04f, 0f, 28f,
                0.04f, 0.84f, 0.04f, 0f, 26f,
                0.04f, 0.06f, 0.82f, 0f, 30f,
                0f, 0f, 0f, 1f, 0f
            ))
            FilterPreset.CYBER -> ColorMatrix(floatArrayOf(
                1.25f, 0f, 0.18f, 0f, -6f,
                -0.08f, 1.08f, 0.10f, 0f, 4f,
                0.14f, 0.08f, 1.32f, 0f, 14f,
                0f, 0f, 0f, 1f, 0f
            ))
        }
    }

    private fun contrastScaleMatrix(contrast: Float, translate: Float): ColorMatrix {
        val t = (-0.5f * contrast + 0.5f) * 255f + translate
        return ColorMatrix(floatArrayOf(
            contrast, 0f, 0f, 0f, t,
            0f, contrast, 0f, 0f, t,
            0f, 0f, contrast, 0f, t,
            0f, 0f, 0f, 1f, 0f
        ))
    }

    /**
     * Generates rotated/flipped (and optionally straightened) bitmap BEFORE cropping.
     */
    fun applyRotationAndFlip(source: Bitmap, transform: TransformState): Bitmap {
        val totalAngle = (transform.rotationDegrees % 360 + 360) % 360
        val straighten = transform.straightenDegrees
        if (totalAngle == 0 && abs(straighten) < 0.05f && !transform.flipHorizontal && !transform.flipVertical) {
            return source
        }

        val matrix = Matrix().apply {
            if (transform.flipHorizontal || transform.flipVertical) {
                postScale(
                    if (transform.flipHorizontal) -1f else 1f,
                    if (transform.flipVertical) -1f else 1f,
                    source.width / 2f,
                    source.height / 2f
                )
            }
            if (totalAngle != 0) {
                postRotate(totalAngle.toFloat(), source.width / 2f, source.height / 2f)
            }
            if (abs(straighten) >= 0.05f) {
                postRotate(straighten, source.width / 2f, source.height / 2f)
            }
        }

        val rotated = Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
        if (abs(straighten) >= 0.05f) {
            // Auto-zoom in slightly to avoid blank triangular corners from straightening
            val rad = Math.toRadians(abs(straighten).toDouble())
            val origW = if (totalAngle % 180 == 90) source.height.toFloat() else source.width.toFloat()
            val origH = if (totalAngle % 180 == 90) source.width.toFloat() else source.height.toFloat()
            val bbW = rotated.width.toFloat()
            val bbH = rotated.height.toFloat()
            val scale = max(
                (origW * cos(rad) + origH * sin(rad)) / origW,
                (origW * sin(rad) + origH * cos(rad)) / origH
            ).toFloat()
            val cropW = (origW / scale).roundToInt().coerceIn(1, rotated.width)
            val cropH = (origH / scale).roundToInt().coerceIn(1, rotated.height)
            val left = ((bbW - cropW) / 2f).roundToInt().coerceIn(0, rotated.width - cropW)
            val top = ((bbH - cropH) / 2f).roundToInt().coerceIn(0, rotated.height - cropH)
            val inner = Bitmap.createBitmap(rotated, left, top, cropW, cropH)
            if (inner !== rotated && !rotated.isRecycled) rotated.recycle()
            return inner
        }
        return rotated
    }

    /**
     * Computes the outer canvas pixel dimensions that fit a [contentW]x[contentH] image inside
     * [canvasFit]'s target social aspect ratio without cropping the original photo.
     */
    fun computeCanvasDimensions(
        contentW: Int,
        contentH: Int,
        canvasFit: CanvasFitState
    ): Pair<Int, Int> {
        val targetRatio = canvasFit.ratioPreset.ratio ?: return contentW to contentH
        val currentRatio = contentW.toFloat() / contentH.coerceAtLeast(1)
        return if (targetRatio > currentRatio) {
            // Need wider canvas (pillarbox left/right)
            val newW = (contentH * targetRatio).roundToInt().coerceAtLeast(contentW)
            newW to contentH
        } else {
            // Need taller canvas (letterbox top/bottom)
            val newH = (contentW / targetRatio).roundToInt().coerceAtLeast(contentH)
            contentW to newH
        }
    }

    /**
     * Computes the fitted photo [RectF] inside a canvas of size ([canvasW], [canvasH]),
     * applying normalized inner margin padding.
     */
    fun computeFittedPhotoRect(
        canvasW: Float,
        canvasH: Float,
        photoAspect: Float,
        paddingNorm: Float
    ): RectF {
        val pad = paddingNorm.coerceIn(0f, 0.35f)
        val availW = (canvasW * (1f - pad * 2f)).coerceAtLeast(16f)
        val availH = (canvasH * (1f - pad * 2f)).coerceAtLeast(16f)
        val availAspect = availW / availH
        val drawW: Float
        val drawH: Float
        if (photoAspect > availAspect) {
            drawW = availW
            drawH = availW / photoAspect
        } else {
            drawH = availH
            drawW = availH * photoAspect
        }
        val left = (canvasW - drawW) / 2f
        val top = (canvasH - drawH) / 2f
        return RectF(left, top, left + drawW, top + drawH)
    }

    /**
     * Fast downsampled multi-pass box blur (Gaussian approximation) working on API 24+.
     */
    fun createBlurredBackdrop(source: Bitmap, blurStrength: Float): Bitmap {
        val targetSide = (128f - blurStrength.coerceIn(0f, 1f) * 86f).roundToInt().coerceIn(32, 128)
        val scale = targetSide.toFloat() / max(source.width, source.height).coerceAtLeast(1)
        val sw = max(8, (source.width * scale).roundToInt())
        val sh = max(8, (source.height * scale).roundToInt())
        val small = Bitmap.createScaledBitmap(source, sw, sh, true)
        val pixels = IntArray(sw * sh)
        val temp = IntArray(sw * sh)
        small.getPixels(pixels, 0, sw, 0, 0, sw, sh)
        val radius = (1 + (blurStrength.coerceIn(0.1f, 1f) * 4f).roundToInt()).coerceIn(1, 5)
        repeat(2) {
            boxBlurHorizontal(pixels, temp, sw, sh, radius)
            boxBlurVertical(temp, pixels, sw, sh, radius)
        }
        val blurred = Bitmap.createBitmap(pixels, sw, sh, Bitmap.Config.ARGB_8888)
        if (small !== source && !small.isRecycled) small.recycle()
        return blurred
    }

    private fun boxBlurHorizontal(src: IntArray, dst: IntArray, w: Int, h: Int, r: Int) {
        val diam = r * 2 + 1
        for (y in 0 until h) {
            val row = y * w
            var sr = 0; var sg = 0; var sb = 0
            for (i in -r..r) {
                val c = src[row + i.coerceIn(0, w - 1)]
                sr += (c ushr 16) and 0xFF
                sg += (c ushr 8) and 0xFF
                sb += c and 0xFF
            }
            for (x in 0 until w) {
                dst[row + x] = (0xFF shl 24) or ((sr / diam) shl 16) or ((sg / diam) shl 8) or (sb / diam)
                val add = src[row + (x + r + 1).coerceAtMost(w - 1)]
                val rem = src[row + (x - r).coerceAtLeast(0)]
                sr += ((add ushr 16) and 0xFF) - ((rem ushr 16) and 0xFF)
                sg += ((add ushr 8) and 0xFF) - ((rem ushr 8) and 0xFF)
                sb += (add and 0xFF) - (rem and 0xFF)
            }
        }
    }

    private fun boxBlurVertical(src: IntArray, dst: IntArray, w: Int, h: Int, r: Int) {
        val diam = r * 2 + 1
        for (x in 0 until w) {
            var sr = 0; var sg = 0; var sb = 0
            for (i in -r..r) {
                val c = src[i.coerceIn(0, h - 1) * w + x]
                sr += (c ushr 16) and 0xFF
                sg += (c ushr 8) and 0xFF
                sb += c and 0xFF
            }
            for (y in 0 until h) {
                dst[y * w + x] = (0xFF shl 24) or ((sr / diam) shl 16) or ((sg / diam) shl 8) or (sb / diam)
                val add = src[(y + r + 1).coerceAtMost(h - 1) * w + x]
                val rem = src[(y - r).coerceAtLeast(0) * w + x]
                sr += ((add ushr 16) and 0xFF) - ((rem ushr 16) and 0xFF)
                sg += ((add ushr 8) and 0xFF) - ((rem ushr 8) and 0xFF)
                sb += (add and 0xFF) - (rem and 0xFF)
            }
        }
    }

    fun drawCanvasBackground(
        canvas: Canvas,
        width: Float,
        height: Float,
        canvasFit: CanvasFitState,
        blurredBg: Bitmap?,
        colorFilter: ColorMatrixColorFilter? = null
    ) {
        when (canvasFit.fillMode) {
            CanvasFillMode.TRANSPARENT -> Unit
            CanvasFillMode.COLOR -> {
                canvas.drawColor(canvasFit.fillColorArgb.toInt())
            }
            CanvasFillMode.GRADIENT -> {
                val colors = StudioSwatches.canvasGradients.getOrElse(canvasFit.gradientIndex) {
                    StudioSwatches.canvasGradients.first()
                }.second
                val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(0f, 0f, width, height, colors, null, Shader.TileMode.CLAMP)
                }
                canvas.drawRect(0f, 0f, width, height, paint)
            }
            CanvasFillMode.BLUR -> {
                if (blurredBg != null && !blurredBg.isRecycled) {
                    val bmpAspect = blurredBg.width.toFloat() / blurredBg.height.coerceAtLeast(1)
                    val canvasAspect = width / height.coerceAtLeast(1f)
                    val dst = if (bmpAspect > canvasAspect) {
                        val drawW = height * bmpAspect
                        val left = (width - drawW) / 2f
                        RectF(left, 0f, left + drawW, height)
                    } else {
                        val drawH = width / bmpAspect
                        val top = (height - drawH) / 2f
                        RectF(0f, top, width, top + drawH)
                    }
                    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                        if (colorFilter != null) this.colorFilter = colorFilter
                    }
                    canvas.drawBitmap(blurredBg, null, dst, paint)
                    // Subtle scrim so the foreground photo pops cleanly
                    canvas.drawColor(Color.argb(45, 0, 0, 0))
                } else {
                    canvas.drawColor(Color.parseColor("#0E1015"))
                }
            }
        }
    }

    /**
     * Full composition pipeline for exporting or final rendering.
     */
    fun renderFinalBitmap(
        context: Context,
        source: Bitmap,
        transform: TransformState,
        canvasFit: CanvasFitState = CanvasFitState(),
        filter: FilterPreset,
        adjustments: ColorAdjustments,
        cutoutBackdrop: CutoutBackdrop,
        strokes: List<DrawStroke>,
        textLayers: List<TextLayer>,
        targetWidth: Int? = null,
        targetHeight: Int? = null
    ): Bitmap {
        val transformed = applyRotationAndFlip(source, transform)

        // Apply normalized crop rect
        val crop = transform.cropRect
        val cx = (crop.left * transformed.width).roundToInt().coerceIn(0, transformed.width - 1)
        val cy = (crop.top * transformed.height).roundToInt().coerceIn(0, transformed.height - 1)
        val cw = (crop.width * transformed.width).roundToInt().coerceIn(1, transformed.width - cx)
        val ch = (crop.height * transformed.height).roundToInt().coerceIn(1, transformed.height - cy)

        val cropped = if (!crop.isFull) {
            Bitmap.createBitmap(transformed, cx, cy, cw, ch)
        } else {
            transformed
        }

        val (naturalW, naturalH) = computeCanvasDimensions(cropped.width, cropped.height, canvasFit)
        val outW = targetWidth ?: naturalW
        val outH = targetHeight ?: naturalH

        val output = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val colorFilter = ColorMatrixColorFilter(buildColorMatrix(filter, adjustments))

        // 1. Apply sharpness kernel on cropped photo if requested
        val photoSource = if (adjustments.sharpness > 1f) {
            applySharpness(cropped, adjustments.sharpness / 100f)
        } else cropped

        val photoRect = if (canvasFit.isActive) {
            // Draw outer social ratio background
            val blurBmp = if (canvasFit.fillMode == CanvasFillMode.BLUR) {
                createBlurredBackdrop(photoSource, canvasFit.blurStrength)
            } else null
            drawCanvasBackground(canvas, outW.toFloat(), outH.toFloat(), canvasFit, blurBmp, colorFilter)
            if (blurBmp != null && !blurBmp.isRecycled) blurBmp.recycle()

            val aspect = photoSource.width.toFloat() / photoSource.height.coerceAtLeast(1)
            computeFittedPhotoRect(outW.toFloat(), outH.toFloat(), aspect, canvasFit.paddingNorm)
        } else {
            RectF(0f, 0f, outW.toFloat(), outH.toFloat())
        }

        // Clip rounded corners for fitted photo if requested
        val cornerPx = if (canvasFit.isActive && canvasFit.cornerRadiusNorm > 0.002f) {
            canvasFit.cornerRadiusNorm * min(photoRect.width(), photoRect.height())
        } else 0f

        val photoSave = canvas.save()
        if (cornerPx > 0.5f) {
            val clipPath = Path().apply {
                addRoundRect(photoRect, cornerPx, cornerPx, Path.Direction.CW)
            }
            canvas.clipPath(clipPath)
        } else {
            canvas.clipRect(photoRect)
        }

        // 2. Optional cutout backdrop inside photo bounds
        canvas.save()
        canvas.translate(photoRect.left, photoRect.top)
        drawCutoutBackdrop(canvas, photoRect.width(), photoRect.height(), cutoutBackdrop)
        canvas.restore()

        // 3. Draw base photo with filter + color matrix
        val colorPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            this.colorFilter = colorFilter
        }
        canvas.drawBitmap(photoSource, null, photoRect, colorPaint)
        canvas.restoreToCount(photoSave)

        // Recycle intermediate bitmaps if newly allocated
        if (photoSource !== cropped && photoSource !== source && !photoSource.isRecycled) photoSource.recycle()
        if (cropped !== transformed && cropped !== source && !cropped.isRecycled) cropped.recycle()
        if (transformed !== source && !transformed.isRecycled) transformed.recycle()

        val finalTarget = output
        val finalCanvas = Canvas(finalTarget)

        // 4. Vignette
        if (adjustments.vignette > 0f) {
            drawVignette(finalCanvas, outW.toFloat(), outH.toFloat(), adjustments.vignette / 100f)
        }

        // 5. Drawing strokes rendered onto a dedicated layer so ERASER erases only drawing strokes
        if (strokes.isNotEmpty()) {
            val layerBounds = RectF(0f, 0f, outW.toFloat(), outH.toFloat())
            val saveCount = finalCanvas.saveLayer(layerBounds, null)
            drawStrokes(finalCanvas, outW.toFloat(), outH.toFloat(), strokes)
            finalCanvas.restoreToCount(saveCount)
        }

        // 6. Text layers
        if (textLayers.isNotEmpty()) {
            drawTextLayers(context, finalCanvas, outW.toFloat(), outH.toFloat(), textLayers)
        }

        return finalTarget
    }

    fun drawCutoutBackdrop(canvas: Canvas, width: Float, height: Float, backdrop: CutoutBackdrop) {
        when (backdrop) {
            CutoutBackdrop.TRANSPARENT -> Unit
            CutoutBackdrop.GRADIENT_STUDIO -> {
                val paint = Paint().apply {
                    shader = LinearGradient(
                        0f, 0f, width, height,
                        intArrayOf(
                            Color.parseColor("#0F172A"),
                            Color.parseColor("#164E63"),
                            Color.parseColor("#1E1B4B")
                        ),
                        null,
                        Shader.TileMode.CLAMP
                    )
                }
                canvas.drawRect(0f, 0f, width, height, paint)
            }
            else -> backdrop.colorArgb?.let {
                canvas.drawColor(it.toInt())
            }
        }
    }

    private fun drawVignette(canvas: Canvas, width: Float, height: Float, strength: Float) {
        val radius = max(width, height) * 0.72f
        val alpha = (strength * 200f).roundToInt().coerceIn(0, 220)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                width / 2f,
                height / 2f,
                radius,
                intArrayOf(Color.TRANSPARENT, Color.TRANSPARENT, Color.argb(alpha, 0, 0, 0)),
                floatArrayOf(0f, 0.48f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, width, height, paint)
    }

    fun drawStrokes(canvas: Canvas, width: Float, height: Float, strokes: List<DrawStroke>) {
        val baseDim = min(width, height)
        for (stroke in strokes) {
            if (stroke.points.isEmpty()) continue
            val pts = stroke.points
            val strokePx = (stroke.strokeWidthNorm * baseDim).coerceAtLeast(2f)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
                strokeWidth = strokePx
                when (stroke.brushType) {
                    BrushType.PEN -> {
                        color = stroke.colorArgb.toInt()
                        alpha = (stroke.alpha * 255).roundToInt().coerceIn(0, 255)
                    }
                    BrushType.HIGHLIGHTER -> {
                        color = stroke.colorArgb.toInt()
                        alpha = (stroke.alpha * 110).roundToInt().coerceIn(10, 180)
                        strokeWidth = strokePx * 2.2f
                        strokeCap = Paint.Cap.SQUARE
                    }
                    BrushType.NEON -> {
                        // Draw outer glow first
                        color = stroke.colorArgb.toInt()
                        alpha = (stroke.alpha * 220).roundToInt().coerceIn(20, 255)
                        maskFilter = BlurMaskFilter(strokePx * 1.4f, BlurMaskFilter.Blur.NORMAL)
                    }
                    BrushType.ERASER -> {
                        xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
                        strokeWidth = strokePx * 1.8f
                    }
                }
            }

            val hasVariablePressure = pts.size > 1 && pts.any { kotlin.math.abs(it.pressure - 1f) > 0.04f }
            if (hasVariablePressure) {
                val baseWidth = paint.strokeWidth
                for (i in 1 until pts.size) {
                    val prev = pts[i - 1]
                    val curr = pts[i]
                    val pScale = ((prev.pressure + curr.pressure) * 0.5f).coerceIn(0.35f, 1.55f)
                    paint.strokeWidth = (baseWidth * pScale).coerceAtLeast(1.5f)
                    canvas.drawLine(prev.x * width, prev.y * height, curr.x * width, curr.y * height, paint)
                }
                if (stroke.brushType == BrushType.NEON) {
                    val corePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        style = Paint.Style.STROKE
                        strokeCap = Paint.Cap.ROUND
                        strokeJoin = Paint.Join.ROUND
                        color = Color.WHITE
                        alpha = (stroke.alpha * 245).roundToInt().coerceIn(20, 255)
                    }
                    for (i in 1 until pts.size) {
                        val prev = pts[i - 1]
                        val curr = pts[i]
                        val pScale = ((prev.pressure + curr.pressure) * 0.5f).coerceIn(0.35f, 1.55f)
                        corePaint.strokeWidth = (strokePx * pScale * 0.42f).coerceAtLeast(1.2f)
                        canvas.drawLine(prev.x * width, prev.y * height, curr.x * width, curr.y * height, corePaint)
                    }
                }
                continue
            }

            val path = Path()
            path.moveTo(pts[0].x * width, pts[0].y * height)
            if (pts.size == 1) {
                path.lineTo(pts[0].x * width + 0.5f, pts[0].y * height + 0.5f)
            } else {
                for (i in 1 until pts.size) {
                    val prev = pts[i - 1]
                    val curr = pts[i]
                    val midX = (prev.x + curr.x) * 0.5f * width
                    val midY = (prev.y + curr.y) * 0.5f * height
                    path.quadTo(prev.x * width, prev.y * height, midX, midY)
                }
                val last = pts.last()
                path.lineTo(last.x * width, last.y * height)
            }

            canvas.drawPath(path, paint)

            if (stroke.brushType == BrushType.NEON) {
                // Bright core inside the neon glow
                val corePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeCap = Paint.Cap.ROUND
                    strokeJoin = Paint.Join.ROUND
                    strokeWidth = (strokePx * 0.42f).coerceAtLeast(1.5f)
                    color = Color.WHITE
                    alpha = (stroke.alpha * 245).roundToInt().coerceIn(20, 255)
                }
                canvas.drawPath(path, corePaint)
            }
        }
    }

    private fun drawTextLayers(
        context: Context,
        canvas: Canvas,
        width: Float,
        height: Float,
        layers: List<TextLayer>
    ) {
        val densityScale = min(width, height) / 360f
        for (layer in layers) {
            val typeface = resolveTypeface(context, layer.fontOption, layer.isBold)
            val textSizePx = layer.fontSizeSp * densityScale * layer.scale
            val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = layer.colorArgb.toInt()
                textSize = textSizePx
                this.typeface = typeface
                letterSpacing = layer.letterSpacing / 20f
                if (layer.bgStyle == TextBgStyle.NONE) {
                    setShadowLayer(textSizePx * 0.14f, 0f, textSizePx * 0.05f, Color.argb(175, 0, 0, 0))
                }
            }

            val maxTextWidth = (width * 0.86f).roundToInt().coerceAtLeast(40)
            val alignment = when (layer.align) {
                TextAlignOption.LEFT -> Layout.Alignment.ALIGN_NORMAL
                TextAlignOption.CENTER -> Layout.Alignment.ALIGN_CENTER
                TextAlignOption.RIGHT -> Layout.Alignment.ALIGN_OPPOSITE
            }
            val layout = StaticLayout.Builder
                .obtain(layer.text, 0, layer.text.length, textPaint, maxTextWidth)
                .setAlignment(alignment)
                .setIncludePad(false)
                .build()

            var maxLineW = 0f
            for (i in 0 until layout.lineCount) {
                maxLineW = max(maxLineW, layout.getLineWidth(i))
            }
            val boxW = maxLineW
            val boxH = layout.height.toFloat()

            canvas.save()
            val cx = layer.normX * width
            val cy = layer.normY * height
            canvas.translate(cx, cy)
            canvas.rotate(layer.rotationDegrees)

            if (layer.bgStyle != TextBgStyle.NONE) {
                val padX = textSizePx * 0.45f
                val padY = textSizePx * 0.25f
                val bgRect = RectF(-boxW / 2f - padX, -boxH / 2f - padY, boxW / 2f + padX, boxH / 2f + padY)
                val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = layer.bgColorArgb.toInt()
                    alpha = if (layer.bgStyle == TextBgStyle.SOLID) 240 else 150
                }
                canvas.drawRoundRect(bgRect, textSizePx * 0.3f, textSizePx * 0.3f, bgPaint)
            }

            val layoutXOffset = when (layer.align) {
                TextAlignOption.LEFT -> -boxW / 2f
                TextAlignOption.CENTER -> -maxTextWidth / 2f
                TextAlignOption.RIGHT -> boxW / 2f - maxTextWidth
            }
            canvas.translate(layoutXOffset, -boxH / 2f)
            layout.draw(canvas)
            canvas.restore()
        }
    }

    fun resolveTypeface(context: Context, option: TextFontOption, isBold: Boolean): Typeface {
        val resId = when (option) {
            TextFontOption.SPACE_GROTESK -> R.font.space_grotesk
            TextFontOption.INTER -> R.font.inter
            TextFontOption.PLAYFAIR -> R.font.playfair_display
            TextFontOption.JETBRAINS -> R.font.jetbrains_mono
            TextFontOption.PACIFICO -> R.font.pacifico
        }
        val base = try {
            ResourcesCompat.getFont(context, resId) ?: Typeface.SANS_SERIF
        } catch (_: Throwable) {
            Typeface.SANS_SERIF
        }
        return if (isBold && option != TextFontOption.PACIFICO) {
            Typeface.create(base, Typeface.BOLD)
        } else {
            base
        }
    }

    /** Fast 3x3 unsharp-style sharpening convolution kernel. */
    private fun applySharpness(src: Bitmap, amount: Float): Bitmap {
        val k = amount.coerceIn(0f, 1f) * 0.85f
        if (k <= 0.01f) return src
        val w = src.width
        val h = src.height
        val pixels = IntArray(w * h)
        src.getPixels(pixels, 0, w, 0, 0, w, h)
        val out = IntArray(w * h)

        val center = 1f + 4f * k
        val edge = -k

        for (y in 0 until h) {
            val yUp = if (y > 0) y - 1 else y
            val yDn = if (y < h - 1) y + 1 else y
            for (x in 0 until w) {
                val xLt = if (x > 0) x - 1 else x
                val xRt = if (x < w - 1) x + 1 else x
                val c = pixels[y * w + x]
                val up = pixels[yUp * w + x]
                val dn = pixels[yDn * w + x]
                val lt = pixels[y * w + xLt]
                val rt = pixels[y * w + xRt]

                val a = (c ushr 24) and 0xFF
                val r = (((c ushr 16) and 0xFF) * center +
                    (((up ushr 16) and 0xFF) + ((dn ushr 16) and 0xFF) + ((lt ushr 16) and 0xFF) + ((rt ushr 16) and 0xFF)) * edge)
                    .roundToInt().coerceIn(0, 255)
                val g = (((c ushr 8) and 0xFF) * center +
                    (((up ushr 8) and 0xFF) + ((dn ushr 8) and 0xFF) + ((lt ushr 8) and 0xFF) + ((rt ushr 8) and 0xFF)) * edge)
                    .roundToInt().coerceIn(0, 255)
                val b = ((c and 0xFF) * center +
                    ((up and 0xFF) + (dn and 0xFF) + (lt and 0xFF) + (rt and 0xFF)) * edge)
                    .roundToInt().coerceIn(0, 255)

                out[y * w + x] = (a shl 24) or (r shl 16) or (g shl 8) or b
            }
        }
        return Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888)
    }

    /** Generates a compact thumbnail preview for filter strip cards. */
    fun createFilterThumbnail(source: Bitmap, filter: FilterPreset, targetSize: Int = 148): Bitmap {
        val scale = targetSize.toFloat() / max(source.width, source.height)
        val tw = max(1, (source.width * scale).roundToInt())
        val th = max(1, (source.height * scale).roundToInt())
        val scaled = Bitmap.createScaledBitmap(source, tw, th, true)
        val result = Bitmap.createBitmap(tw, th, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(filterMatrix(filter))
        }
        canvas.drawBitmap(scaled, 0f, 0f, paint)
        if (scaled !== source && !scaled.isRecycled) scaled.recycle()
        return result
    }
}
