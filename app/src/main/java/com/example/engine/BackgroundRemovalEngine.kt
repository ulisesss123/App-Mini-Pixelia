package com.example.engine

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.subject.SubjectSegmentation
import com.google.mlkit.vision.segmentation.subject.SubjectSegmenterOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.ArrayDeque
import kotlin.coroutines.resume
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Dual-mode background removal engine:
 * 1) On-device ML Kit Subject Segmentation (when available via Play Services).
 * 2) Instant offline smart border-seeded flood-fill with perceptual RGB distance & alpha feathering.
 * 3) Interactive Magic Wand (connected or global color knockout).
 * 4) Smooth circular Erase / Restore mask brush refinement.
 */
object BackgroundRemovalEngine {

    data class AutoCutoutResult(
        val bitmap: Bitmap,
        val usedMlKit: Boolean
    )

    suspend fun removeBackgroundAuto(source: Bitmap, tolerance: Float = 34f, feather: Float = 3f): AutoCutoutResult {
        val mlKitResult = tryMlKitSubjectCutout(source)
        if (mlKitResult != null) {
            return AutoCutoutResult(mlKitResult, usedMlKit = true)
        }
        val fallback = removeBorderBackgroundSmart(source, tolerance, feather)
        return AutoCutoutResult(fallback, usedMlKit = false)
    }

    private suspend fun tryMlKitSubjectCutout(source: Bitmap): Bitmap? =
        suspendCancellableCoroutine { cont ->
            try {
                val options = SubjectSegmenterOptions.Builder()
                    .enableForegroundBitmap()
                    .build()
                val segmenter = SubjectSegmentation.getClient(options)
                val inputImage = InputImage.fromBitmap(source, 0)
                segmenter.process(inputImage)
                    .addOnSuccessListener { result ->
                        val fg = result.foregroundBitmap
                        segmenter.close()
                        if (fg != null) {
                            val mutable = fg.copy(Bitmap.Config.ARGB_8888, true)
                            if (cont.isActive) cont.resume(mutable)
                        } else {
                            if (cont.isActive) cont.resume(null)
                        }
                    }
                    .addOnFailureListener {
                        segmenter.close()
                        if (cont.isActive) cont.resume(null)
                    }
            } catch (_: Throwable) {
                if (cont.isActive) cont.resume(null)
            }
        }

    /**
     * Multi-seed border BFS flood-fill using redmean perceptual color distance.
     * Works brilliantly on studio, product, portrait, and flat backdrops offline.
     */
    fun removeBorderBackgroundSmart(
        source: Bitmap,
        tolerance: Float = 34f,
        feather: Float = 3f
    ): Bitmap {
        val w = source.width
        val h = source.height
        val pixels = IntArray(w * h)
        source.getPixels(pixels, 0, w, 0, 0, w, h)

        val visited = BooleanArray(w * h)
        val queue = ArrayDeque<Int>(w * 2 + h * 2)

        // Seed border samples around perimeter
        val sampleStep = max(1, min(w, h) / 40)
        val borderColors = mutableListOf<Int>()
        for (x in 0 until w step sampleStep) {
            borderColors.add(pixels[x])
            borderColors.add(pixels[(h - 1) * w + x])
        }
        for (y in 0 until h step sampleStep) {
            borderColors.add(pixels[y * w])
            borderColors.add(pixels[y * w + (w - 1)])
        }

        // Seed all perimeter pixels
        for (x in 0 until w) {
            val top = x
            val bottom = (h - 1) * w + x
            if (!visited[top]) { visited[top] = true; queue.add(top) }
            if (!visited[bottom]) { visited[bottom] = true; queue.add(bottom) }
        }
        for (y in 0 until h) {
            val left = y * w
            val right = y * w + (w - 1)
            if (!visited[left]) { visited[left] = true; queue.add(left) }
            if (!visited[right]) { visited[right] = true; queue.add(right) }
        }

        val maxDist = tolerance * 2.55f * 1.45f
        val localStepDist = max(24f, maxDist * 0.42f)

        val toRemove = BooleanArray(w * h)
        while (queue.isNotEmpty()) {
            val idx = queue.removeFirst()
            val c = pixels[idx]
            toRemove[idx] = true

            val x = idx % w
            val y = idx / w

            val neighbors = intArrayOf(
                if (x > 0) idx - 1 else -1,
                if (x < w - 1) idx + 1 else -1,
                if (y > 0) idx - w else -1,
                if (y < h - 1) idx + w else -1
            )

            for (n in neighbors) {
                if (n < 0 || visited[n]) continue
                val nc = pixels[n]
                // Check against neighbor (handles smooth gradients) AND nearest border seed
                if (perceptualDistance(c, nc) <= localStepDist && matchesAnyBorderColor(nc, borderColors, maxDist)) {
                    visited[n] = true
                    queue.add(n)
                }
            }
        }

        return applyRemovalMaskWithFeather(pixels, toRemove, w, h, feather.roundToInt())
    }

    /**
     * Removes pixels matching the color at normalized coordinates ([normX], [normY]).
     */
    fun magicWandRemove(
        source: Bitmap,
        normX: Float,
        normY: Float,
        tolerance: Float = 32f,
        feather: Float = 2f,
        connectedOnly: Boolean = true
    ): Bitmap {
        val w = source.width
        val h = source.height
        val startX = (normX * w).roundToInt().coerceIn(0, w - 1)
        val startY = (normY * h).roundToInt().coerceIn(0, h - 1)
        val pixels = IntArray(w * h)
        source.getPixels(pixels, 0, w, 0, 0, w, h)

        val targetColor = pixels[startY * w + startX]
        val threshold = tolerance * 2.55f * 1.45f
        val toRemove = BooleanArray(w * h)

        if (!connectedOnly) {
            for (i in pixels.indices) {
                if (perceptualDistance(pixels[i], targetColor) <= threshold) {
                    toRemove[i] = true
                }
            }
        } else {
            val visited = BooleanArray(w * h)
            val queue = ArrayDeque<Int>()
            val startIdx = startY * w + startX
            visited[startIdx] = true
            queue.add(startIdx)
            while (queue.isNotEmpty()) {
                val idx = queue.removeFirst()
                toRemove[idx] = true
                val x = idx % w
                val y = idx / w
                if (x > 0 && !visited[idx - 1] && perceptualDistance(pixels[idx - 1], targetColor) <= threshold) {
                    visited[idx - 1] = true; queue.add(idx - 1)
                }
                if (x < w - 1 && !visited[idx + 1] && perceptualDistance(pixels[idx + 1], targetColor) <= threshold) {
                    visited[idx + 1] = true; queue.add(idx + 1)
                }
                if (y > 0 && !visited[idx - w] && perceptualDistance(pixels[idx - w], targetColor) <= threshold) {
                    visited[idx - w] = true; queue.add(idx - w)
                }
                if (y < h - 1 && !visited[idx + w] && perceptualDistance(pixels[idx + w], targetColor) <= threshold) {
                    visited[idx + w] = true; queue.add(idx + w)
                }
            }
        }

        return applyRemovalMaskWithFeather(pixels, toRemove, w, h, feather.roundToInt())
    }

    /**
     * Erases or restores circular regions onto [working] bitmap using pixels from [original].
     */
    fun applyBrushCutout(
        working: Bitmap,
        original: Bitmap,
        normX: Float,
        normY: Float,
        radiusNorm: Float,
        isErase: Boolean
    ): Bitmap {
        val w = working.width
        val h = working.height
        val cx = normX * w
        val cy = normY * h
        val r = (radiusNorm * min(w, h)).coerceAtLeast(6f)

        val canvas = Canvas(working)
        if (isErase) {
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
                color = Color.TRANSPARENT
            }
            canvas.drawCircle(cx, cy, r, paint)
        } else {
            // Restore original RGB+A pixels inside circular clip
            val scaledOrig = if (original.width == w && original.height == h) original
            else Bitmap.createScaledBitmap(original, w, h, true)
            val save = canvas.save()
            val path = android.graphics.Path().apply {
                addCircle(cx, cy, r, android.graphics.Path.Direction.CW)
            }
            canvas.clipPath(path)
            canvas.drawBitmap(scaledOrig, 0f, 0f, null)
            canvas.restoreToCount(save)
            if (scaledOrig !== original && !scaledOrig.isRecycled) scaledOrig.recycle()
        }
        return working
    }

    private fun applyRemovalMaskWithFeather(
        pixels: IntArray,
        toRemove: BooleanArray,
        w: Int,
        h: Int,
        featherRadius: Int
    ): Bitmap {
        val out = pixels.copyOf()
        for (i in out.indices) {
            if (toRemove[i]) {
                out[i] = out[i] and 0x00FFFFFF
            }
        }

        if (featherRadius > 0) {
            val r = featherRadius.coerceIn(1, 5)
            // Soften alpha only along boundary pixels for natural hair/object edges
            for (y in 0 until h) {
                for (x in 0 until w) {
                    val idx = y * w + x
                    if (toRemove[idx]) continue
                    var nearRemoved = false
                    var removedCount = 0
                    var totalCount = 0
                    for (dy in -r..r) {
                        val ny = y + dy
                        if (ny < 0 || ny >= h) continue
                        for (dx in -r..r) {
                            val nx = x + dx
                            if (nx < 0 || nx >= w) continue
                            totalCount++
                            if (toRemove[ny * w + nx]) {
                                nearRemoved = true
                                removedCount++
                            }
                        }
                    }
                    if (nearRemoved && totalCount > 0) {
                        val origAlpha = (out[idx] ushr 24) and 0xFF
                        val keepRatio = (1f - (removedCount.toFloat() / totalCount) * 0.9f).coerceIn(0.15f, 1f)
                        val newAlpha = (origAlpha * keepRatio).roundToInt()
                        out[idx] = (newAlpha shl 24) or (out[idx] and 0x00FFFFFF)
                    }
                }
            }
        }

        return Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888).apply {
            setHasAlpha(true)
        }
    }

    private fun matchesAnyBorderColor(color: Int, borderColors: List<Int>, maxDist: Float): Boolean {
        val stride = max(1, borderColors.size / 24)
        for (i in borderColors.indices step stride) {
            if (perceptualDistance(color, borderColors[i]) <= maxDist) return true
        }
        return false
    }

    /** Redmean perceptual RGB color distance (range ~0..765). */
    private fun perceptualDistance(c1: Int, c2: Int): Float {
        val r1 = (c1 ushr 16) and 0xFF
        val g1 = (c1 ushr 8) and 0xFF
        val b1 = c1 and 0xFF
        val r2 = (c2 ushr 16) and 0xFF
        val g2 = (c2 ushr 8) and 0xFF
        val b2 = c2 and 0xFF

        val rMean = (r1 + r2) * 0.5f
        val dr = (r1 - r2).toFloat()
        val dg = (g1 - g2).toFloat()
        val db = (b1 - b2).toFloat()
        val weightR = 2f + rMean / 256f
        val weightG = 4f
        val weightB = 2f + (255f - rMean) / 256f
        return sqrt(weightR * dr * dr + weightG * dg * dg + weightB * db * db)
    }

    /** Fast check for whether a bitmap has any transparent pixels. */
    fun hasTransparency(bitmap: Bitmap): Boolean {
        if (!bitmap.hasAlpha()) return false
        val step = max(1, min(bitmap.width, bitmap.height) / 32)
        for (y in 0 until bitmap.height step step) {
            for (x in 0 until bitmap.width step step) {
                if (Color.alpha(bitmap.getPixel(x, y)) < 250) return true
            }
        }
        return false
    }
}
