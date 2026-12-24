package com.example.engine

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Path
import android.graphics.RectF
import androidx.annotation.StringRes
import com.example.R
import java.util.Locale
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

enum class VectorMode(@StringRes val labelResId: Int) {
    COLOR(R.string.vector_mode_color),
    BLACK_WHITE(R.string.vector_mode_bw),
    LINE_ART(R.string.vector_mode_line_art)
}

data class VectorConfig(
    val mode: VectorMode = VectorMode.COLOR,
    val colorCount: Int = 6,           // 2..12
    val threshold: Int = 128,          // 20..235 (for B/N & Line Art)
    val detail: Float = 0.55f,         // 0.15..1.0 (resolution & simplification)
    val smoothness: Float = 0.65f,     // 0.0..1.0 (RDP & curve smoothing)
    val removeBackground: Boolean = false
)

data class VectorPoint(val x: Float, val y: Float)

data class VectorShapeLayer(
    val colorArgb: Int,
    val hexColor: String,
    val loops: List<List<VectorPoint>>
)

data class VectorResult(
    val width: Int,
    val height: Int,
    val layers: List<VectorShapeLayer>,
    val svgContent: String,
    val totalPaths: Int,
    val sizeBytes: Long
)

/**
 * Pure-Kotlin raster-to-SVG vectorizer using:
 * - Fast K-Means++ color quantization (Color mode)
 * - Luminance thresholding (B/N logo/stencil mode)
 * - Sobel edge gradient magnitude (Line Art mode)
 * - Marching Squares directed contour extraction & loop chaining
 * - Ramer-Douglas-Peucker simplification + Quadratic Bezier curve smoothing
 */
object VectorizeEngine {

    fun vectorize(source: Bitmap, config: VectorConfig): VectorResult {
        val maxSide = (110 + (config.detail.coerceIn(0f, 1f) * 180f)).roundToInt().coerceIn(96, 300)
        val scale = maxSide.toFloat() / max(source.width, source.height).coerceAtLeast(1)
        val gw = max(12, (source.width * scale).roundToInt())
        val gh = max(12, (source.height * scale).roundToInt())

        val small = Bitmap.createScaledBitmap(source, gw, gh, true)
        val pixels = IntArray(gw * gh)
        small.getPixels(pixels, 0, gw, 0, 0, gw, gh)
        if (small !== source && !small.isRecycled) small.recycle()

        val eps = (0.45f + (1f - config.detail.coerceIn(0f, 1f)) * 1.6f + config.smoothness * 0.9f)
        val minLoopPoints = if (config.detail > 0.7f) 3 else 4
        val layers = mutableListOf<VectorShapeLayer>()

        when (config.mode) {
            VectorMode.BLACK_WHITE -> {
                val mask = BooleanArray(gw * gh)
                for (i in pixels.indices) {
                    val c = pixels[i]
                    val a = (c ushr 24) and 0xFF
                    if (a < 64) {
                        mask[i] = false
                    } else {
                        val lum = luminance(c)
                        mask[i] = lum < config.threshold
                    }
                }
                if (!config.removeBackground) {
                    // Add crisp solid white backdrop rect loop
                    val bgLoop = listOf(
                        VectorPoint(0f, 0f),
                        VectorPoint(gw.toFloat(), 0f),
                        VectorPoint(gw.toFloat(), gh.toFloat()),
                        VectorPoint(0f, gh.toFloat())
                    )
                    layers.add(VectorShapeLayer(Color.WHITE, "#FFFFFF", listOf(bgLoop)))
                }
                val loops = traceMaskToLoops(mask, gw, gh, eps, minLoopPoints)
                if (loops.isNotEmpty()) {
                    layers.add(VectorShapeLayer(Color.parseColor("#111318"), "#111318", loops))
                }
            }

            VectorMode.LINE_ART -> {
                val lumGrid = IntArray(gw * gh) { idx ->
                    val c = pixels[idx]
                    if (((c ushr 24) and 0xFF) < 64) 255 else luminance(c)
                }
                val mask = BooleanArray(gw * gh)
                val edgeThreshold = (260 - config.threshold).coerceIn(25, 220)
                for (y in 1 until gh - 1) {
                    for (x in 1 until gw - 1) {
                        val tl = lumGrid[(y - 1) * gw + (x - 1)]
                        val tc = lumGrid[(y - 1) * gw + x]
                        val tr = lumGrid[(y - 1) * gw + (x + 1)]
                        val ml = lumGrid[y * gw + (x - 1)]
                        val mr = lumGrid[y * gw + (x + 1)]
                        val bl = lumGrid[(y + 1) * gw + (x - 1)]
                        val bc = lumGrid[(y + 1) * gw + x]
                        val br = lumGrid[(y + 1) * gw + (x + 1)]
                        val gx = -tl + tr - 2 * ml + 2 * mr - bl + br
                        val gy = -tl - 2 * tc - tr + bl + 2 * bc + br
                        val mag = sqrt((gx * gx + gy * gy).toFloat())
                        mask[y * gw + x] = mag >= edgeThreshold
                    }
                }
                if (!config.removeBackground) {
                    val bgLoop = listOf(
                        VectorPoint(0f, 0f),
                        VectorPoint(gw.toFloat(), 0f),
                        VectorPoint(gw.toFloat(), gh.toFloat()),
                        VectorPoint(0f, gh.toFloat())
                    )
                    layers.add(VectorShapeLayer(Color.WHITE, "#FFFFFF", listOf(bgLoop)))
                }
                val loops = traceMaskToLoops(mask, gw, gh, eps * 0.85f, 3)
                if (loops.isNotEmpty()) {
                    layers.add(VectorShapeLayer(Color.parseColor("#0E1015"), "#0E1015", loops))
                }
            }

            VectorMode.COLOR -> {
                val k = config.colorCount.coerceIn(2, 12)
                val (palette, assignments) = quantizeKMeans(pixels, k)

                // Find background cluster from perimeter pixels if removeBackground is enabled
                val bgCluster = if (config.removeBackground) {
                    findBorderDominantCluster(assignments, gw, gh)
                } else -1

                // Order clusters from largest pixel count (back) to smallest (front)
                val counts = IntArray(palette.size)
                for (a in assignments) {
                    if (a in counts.indices) counts[a]++
                }
                val sortedClusters = palette.indices
                    .filter { it != bgCluster && counts[it] > 0 }
                    .sortedByDescending { counts[it] }

                // If keeping background and there are opaque pixels, fill canvas base with dominant color to eliminate seam gaps
                if (!config.removeBackground && sortedClusters.isNotEmpty()) {
                    val baseIdx = sortedClusters.first()
                    val baseColor = palette[baseIdx]
                    val bgLoop = listOf(
                        VectorPoint(0f, 0f),
                        VectorPoint(gw.toFloat(), 0f),
                        VectorPoint(gw.toFloat(), gh.toFloat()),
                        VectorPoint(0f, gh.toFloat())
                    )
                    layers.add(VectorShapeLayer(baseColor, colorToHex(baseColor), listOf(bgLoop)))
                }

                for (clusterIdx in sortedClusters) {
                    // Skip drawing the base color twice if we already filled the canvas rect with it
                    if (!config.removeBackground && clusterIdx == sortedClusters.first()) continue
                    val mask = BooleanArray(gw * gh) { i -> assignments[i] == clusterIdx }
                    val loops = traceMaskToLoops(mask, gw, gh, eps, minLoopPoints)
                    if (loops.isNotEmpty()) {
                        val color = palette[clusterIdx]
                        layers.add(VectorShapeLayer(color, colorToHex(color), loops))
                    }
                }
            }
        }

        // Normalize coordinates to original source aspect ratio (using max dimension up to 1024px for clean SVG viewBox)
        val svgMax = 1024f
        val vbScale = svgMax / max(gw, gh).coerceAtLeast(1)
        val vbW = max(1, (gw * vbScale).roundToInt())
        val vbH = max(1, (gh * vbScale).roundToInt())

        val scaledLayers = layers.map { layer ->
            layer.copy(
                loops = layer.loops.map { loop ->
                    loop.map { pt -> VectorPoint(pt.x * vbScale, pt.y * vbScale) }
                }
            )
        }

        val svg = buildSvgDocument(vbW, vbH, scaledLayers, config.smoothness)
        val totalPaths = scaledLayers.sumOf { it.loops.size }
        val sizeBytes = svg.toByteArray(Charsets.UTF_8).size.toLong()

        return VectorResult(
            width = vbW,
            height = vbH,
            layers = scaledLayers,
            svgContent = svg,
            totalPaths = totalPaths,
            sizeBytes = sizeBytes
        )
    }

    /** Renders a [VectorResult] into an Android [Canvas] matching the SVG output crisply. */
    fun drawVectorToCanvas(
        canvas: android.graphics.Canvas,
        result: VectorResult,
        destRect: RectF,
        smoothness: Float
    ) {
        val sx = destRect.width() / result.width.coerceAtLeast(1)
        val sy = destRect.height() / result.height.coerceAtLeast(1)
        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            style = android.graphics.Paint.Style.FILL
        }

        canvas.save()
        canvas.translate(destRect.left, destRect.top)
        canvas.scale(sx, sy)

        for (layer in result.layers) {
            paint.color = layer.colorArgb
            val path = Path().apply { fillType = Path.FillType.EVEN_ODD }
            for (loop in layer.loops) {
                if (loop.size < 3) continue
                val effSmooth = if (isAxisRectLoop(loop)) 0f else smoothness
                appendLoopToAndroidPath(path, loop, effSmooth)
            }
            canvas.drawPath(path, paint)
        }
        canvas.restore()
    }

    private fun isAxisRectLoop(loop: List<VectorPoint>): Boolean {
        if (loop.size != 4) return false
        val xs = loop.map { it.x }
        val ys = loop.map { it.y }
        return xs.distinct().size == 2 && ys.distinct().size == 2
    }

    private fun appendLoopToAndroidPath(path: Path, loop: List<VectorPoint>, smoothness: Float) {
        val n = loop.size
        if (smoothness < 0.12f || n < 4) {
            path.moveTo(loop[0].x, loop[0].y)
            for (i in 1 until n) path.lineTo(loop[i].x, loop[i].y)
            path.close()
        } else {
            // Smooth closed quadratic Bezier loop through edge midpoints
            val startMidX = (loop[n - 1].x + loop[0].x) * 0.5f
            val startMidY = (loop[n - 1].y + loop[0].y) * 0.5f
            path.moveTo(startMidX, startMidY)
            for (i in 0 until n) {
                val curr = loop[i]
                val next = loop[(i + 1) % n]
                val midX = (curr.x + next.x) * 0.5f
                val midY = (curr.y + next.y) * 0.5f
                path.quadTo(curr.x, curr.y, midX, midY)
            }
            path.close()
        }
    }

    private fun buildSvgDocument(
        width: Int,
        height: Int,
        layers: List<VectorShapeLayer>,
        smoothness: Float
    ): String {
        val sb = StringBuilder(layers.size * 512)
        sb.append("""<?xml version="1.0" encoding="UTF-8"?>""").append('\n')
        sb.append("""<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 $width $height" width="$width" height="$height">""").append('\n')

        for (layer in layers) {
            if (layer.loops.isEmpty()) continue
            val d = StringBuilder()
            for (loop in layer.loops) {
                if (loop.size < 3) continue
                val effSmooth = if (isAxisRectLoop(loop)) 0f else smoothness
                appendLoopToSvgPath(d, loop, effSmooth)
            }
            if (d.isNotEmpty()) {
                sb.append("""  <path fill="${layer.hexColor}" fill-rule="evenodd" d="$d"/>""").append('\n')
            }
        }
        sb.append("</svg>\n")
        return sb.toString()
    }

    private fun appendLoopToSvgPath(sb: StringBuilder, loop: List<VectorPoint>, smoothness: Float) {
        val n = loop.size
        if (smoothness < 0.12f || n < 4) {
            sb.append("M").append(fmt(loop[0].x)).append(',').append(fmt(loop[0].y))
            for (i in 1 until n) {
                sb.append('L').append(fmt(loop[i].x)).append(',').append(fmt(loop[i].y))
            }
            sb.append('Z')
        } else {
            val sx = (loop[n - 1].x + loop[0].x) * 0.5f
            val sy = (loop[n - 1].y + loop[0].y) * 0.5f
            sb.append('M').append(fmt(sx)).append(',').append(fmt(sy))
            for (i in 0 until n) {
                val curr = loop[i]
                val next = loop[(i + 1) % n]
                val mx = (curr.x + next.x) * 0.5f
                val my = (curr.y + next.y) * 0.5f
                sb.append('Q').append(fmt(curr.x)).append(',').append(fmt(curr.y))
                    .append(' ').append(fmt(mx)).append(',').append(fmt(my))
            }
            sb.append('Z')
        }
    }

    private fun fmt(v: Float): String {
        val r = (v * 10f).roundToInt() / 10f
        return if (r == r.toInt().toFloat()) r.toInt().toString()
        else String.format(Locale.US, "%.1f", r)
    }

    // --- K-Means Color Quantization ---

    private fun quantizeKMeans(pixels: IntArray, k: Int): Pair<IntArray, IntArray> {
        val validIndices = ArrayList<Int>(pixels.size)
        for (i in pixels.indices) {
            if (((pixels[i] ushr 24) and 0xFF) >= 64) validIndices.add(i)
        }
        val assignments = IntArray(pixels.size) { -1 }
        if (validIndices.isEmpty()) return IntArray(0) to assignments

        // Sample up to 2000 pixels evenly for fast clustering
        val sampleStep = max(1, validIndices.size / 1800)
        val samples = ArrayList<Int>(1900)
        var sIdx = 0
        while (sIdx < validIndices.size) {
            samples.add(pixels[validIndices[sIdx]])
            sIdx += sampleStep
        }

        val actualK = min(k, samples.size).coerceAtLeast(1)
        // Deterministic farthest-first seed initialization (clean spread without Random flakiness)
        val cr = DoubleArray(actualK)
        val cg = DoubleArray(actualK)
        val cb = DoubleArray(actualK)
        val first = samples[samples.size / 2]
        cr[0] = ((first ushr 16) and 0xFF).toDouble()
        cg[0] = ((first ushr 8) and 0xFF).toDouble()
        cb[0] = (first and 0xFF).toDouble()

        for (c in 1 until actualK) {
            var bestColor = samples[0]
            var bestDist = -1.0
            for (sc in samples) {
                val r = ((sc ushr 16) and 0xFF).toDouble()
                val g = ((sc ushr 8) and 0xFF).toDouble()
                val b = (sc and 0xFF).toDouble()
                var minD = Double.MAX_VALUE
                for (j in 0 until c) {
                    val dr = r - cr[j]; val dg = g - cg[j]; val db = b - cb[j]
                    val d = dr * dr + dg * dg + db * db
                    if (d < minD) minD = d
                }
                if (minD > bestDist) {
                    bestDist = minD
                    bestColor = sc
                }
            }
            cr[c] = ((bestColor ushr 16) and 0xFF).toDouble()
            cg[c] = ((bestColor ushr 8) and 0xFF).toDouble()
            cb[c] = (bestColor and 0xFF).toDouble()
        }

        // Run 6 K-Means iterations on sampled pixels
        val sumR = DoubleArray(actualK)
        val sumG = DoubleArray(actualK)
        val sumB = DoubleArray(actualK)
        val count = IntArray(actualK)

        repeat(6) {
            sumR.fill(0.0); sumG.fill(0.0); sumB.fill(0.0); count.fill(0)
            for (sc in samples) {
                val r = (sc ushr 16) and 0xFF
                val g = (sc ushr 8) and 0xFF
                val b = sc and 0xFF
                var bestIdx = 0
                var bestD = Double.MAX_VALUE
                for (j in 0 until actualK) {
                    val dr = r - cr[j]; val dg = g - cg[j]; val db = b - cb[j]
                    val d = dr * dr + dg * dg + db * db
                    if (d < bestD) { bestD = d; bestIdx = j }
                }
                sumR[bestIdx] += r; sumG[bestIdx] += g; sumB[bestIdx] += b; count[bestIdx]++
            }
            for (j in 0 until actualK) {
                if (count[j] > 0) {
                    cr[j] = sumR[j] / count[j]
                    cg[j] = sumG[j] / count[j]
                    cb[j] = sumB[j] / count[j]
                }
            }
        }

        // Assign all opaque pixels to nearest cluster
        for (i in validIndices) {
            val c = pixels[i]
            val r = (c ushr 16) and 0xFF
            val g = (c ushr 8) and 0xFF
            val b = c and 0xFF
            var bestIdx = 0
            var bestD = Double.MAX_VALUE
            for (j in 0 until actualK) {
                val dr = r - cr[j]; val dg = g - cg[j]; val db = b - cb[j]
                val d = dr * dr + dg * dg + db * db
                if (d < bestD) { bestD = d; bestIdx = j }
            }
            assignments[i] = bestIdx
        }

        val palette = IntArray(actualK) { j ->
            Color.rgb(
                cr[j].roundToInt().coerceIn(0, 255),
                cg[j].roundToInt().coerceIn(0, 255),
                cb[j].roundToInt().coerceIn(0, 255)
            )
        }
        return palette to assignments
    }

    private fun findBorderDominantCluster(assignments: IntArray, w: Int, h: Int): Int {
        val counts = HashMap<Int, Int>()
        for (x in 0 until w) {
            val t = assignments[x]
            val b = assignments[(h - 1) * w + x]
            if (t >= 0) counts[t] = (counts[t] ?: 0) + 1
            if (b >= 0) counts[b] = (counts[b] ?: 0) + 1
        }
        for (y in 0 until h) {
            val l = assignments[y * w]
            val r = assignments[y * w + (w - 1)]
            if (l >= 0) counts[l] = (counts[l] ?: 0) + 1
            if (r >= 0) counts[r] = (counts[r] ?: 0) + 1
        }
        return counts.maxByOrNull { it.value }?.key ?: -1
    }

    // --- Marching Squares Contour Extraction & Loop Chaining ---

    private data class EdgeKey(val x: Int, val y: Int) // quantized half-pixel grid coords (x*2, y*2)

    private fun traceMaskToLoops(
        mask: BooleanArray,
        w: Int,
        h: Int,
        rdpEpsilon: Float,
        minPoints: Int
    ): List<List<VectorPoint>> {
        // Add 1-pixel zero border so contours along image edges close cleanly
        fun sample(x: Int, y: Int): Int {
            if (x < 0 || y < 0 || x >= w || y >= h) return 0
            return if (mask[y * w + x]) 1 else 0
        }

        val adjacency = HashMap<EdgeKey, MutableList<EdgeKey>>()

        fun addSeg(x1: Int, y1: Int, x2: Int, y2: Int) {
            val from = EdgeKey(x1, y1)
            val to = EdgeKey(x2, y2)
            adjacency.getOrPut(from) { ArrayList(2) }.add(to)
        }

        // Grid cells from -1..w-1, -1..h-1 using 2x integer coordinates for midpoints
        for (y in -1 until h) {
            for (x in -1 until w) {
                val tl = sample(x, y)
                val tr = sample(x + 1, y)
                val br = sample(x + 1, y + 1)
                val bl = sample(x, y + 1)
                val code = (tl shl 3) or (tr shl 2) or (br shl 1) or bl
                if (code == 0 || code == 15) continue

                // Edge midpoints in half-pixel coordinates (shift +1 so image fits 0..2*w)
                val tx = x * 2 + 2; val ty = y * 2 + 1
                val rx = x * 2 + 3; val ry = y * 2 + 2
                val bx = x * 2 + 2; val by = y * 2 + 3
                val lx = x * 2 + 1; val ly = y * 2 + 2

                when (code) {
                    1 -> addSeg(lx, ly, bx, by)
                    2 -> addSeg(bx, by, rx, ry)
                    3 -> addSeg(lx, ly, rx, ry)
                    4 -> addSeg(rx, ry, tx, ty)
                    5 -> { addSeg(lx, ly, tx, ty); addSeg(rx, ry, bx, by) }
                    6 -> addSeg(bx, by, tx, ty)
                    7 -> addSeg(lx, ly, tx, ty)
                    8 -> addSeg(tx, ty, lx, ly)
                    9 -> addSeg(tx, ty, bx, by)
                    10 -> { addSeg(tx, ty, rx, ry); addSeg(bx, by, lx, ly) }
                    11 -> addSeg(tx, ty, rx, ry)
                    12 -> addSeg(rx, ry, lx, ly)
                    13 -> addSeg(rx, ry, bx, by)
                    14 -> addSeg(bx, by, lx, ly)
                }
            }
        }

        val loops = ArrayList<List<VectorPoint>>()
        while (adjacency.isNotEmpty()) {
            val startEntry = adjacency.entries.first()
            val startKey = startEntry.key
            val startTargets = startEntry.value
            val next = startTargets.removeAt(startTargets.lastIndex)
            if (startTargets.isEmpty()) adjacency.remove(startKey)

            val raw = ArrayList<VectorPoint>(32)
            raw.add(VectorPoint(startKey.x * 0.5f, startKey.y * 0.5f))
            var current = next
            var guard = 0
            while (current != startKey && guard < 12000) {
                guard++
                raw.add(VectorPoint(current.x * 0.5f, current.y * 0.5f))
                val targets = adjacency[current] ?: break
                val nxt = targets.removeAt(targets.lastIndex)
                if (targets.isEmpty()) adjacency.remove(current)
                current = nxt
            }

            if (raw.size >= 4) {
                val simplified = simplifyClosedRdp(raw, rdpEpsilon)
                if (simplified.size >= minPoints && polygonAreaAbs(simplified) >= 1.2f) {
                    // Clamp smoothly inside 0..w / 0..h
                    val clamped = simplified.map {
                        VectorPoint(it.x.coerceIn(0f, w.toFloat()), it.y.coerceIn(0f, h.toFloat()))
                    }
                    loops.add(clamped)
                }
            }
        }
        return loops
    }

    private fun simplifyClosedRdp(points: List<VectorPoint>, epsilon: Float): List<VectorPoint> {
        if (points.size <= 4) return points
        // Split closed ring into two halves between index 0 and farthest point
        var farIdx = 1
        var maxDist = -1f
        for (i in 1 until points.size) {
            val d = hypot(points[i].x - points[0].x, points[i].y - points[0].y)
            if (d > maxDist) { maxDist = d; farIdx = i }
        }
        val firstHalf = rdpOpen(points.subList(0, farIdx + 1), epsilon)
        val secondHalfRaw = ArrayList<VectorPoint>(points.size - farIdx + 1)
        for (i in farIdx until points.size) secondHalfRaw.add(points[i])
        secondHalfRaw.add(points[0])
        val secondHalf = rdpOpen(secondHalfRaw, epsilon)

        val merged = ArrayList<VectorPoint>(firstHalf.size + secondHalf.size)
        merged.addAll(firstHalf.dropLast(1))
        merged.addAll(secondHalf.dropLast(1))
        return merged
    }

    private fun rdpOpen(points: List<VectorPoint>, epsilon: Float): List<VectorPoint> {
        if (points.size < 3) return points
        var maxDist = 0f
        var index = 0
        val start = points.first()
        val end = points.last()
        for (i in 1 until points.lastIndex) {
            val d = perpendicularDistance(points[i], start, end)
            if (d > maxDist) { maxDist = d; index = i }
        }
        return if (maxDist > epsilon) {
            val left = rdpOpen(points.subList(0, index + 1), epsilon)
            val right = rdpOpen(points.subList(index, points.size), epsilon)
            left.dropLast(1) + right
        } else {
            listOf(start, end)
        }
    }

    private fun perpendicularDistance(p: VectorPoint, a: VectorPoint, b: VectorPoint): Float {
        val dx = b.x - a.x
        val dy = b.y - a.y
        val len = hypot(dx, dy)
        if (len < 0.0001f) return hypot(p.x - a.x, p.y - a.y)
        return abs(dy * p.x - dx * p.y + b.x * a.y - b.y * a.x) / len
    }

    private fun polygonAreaAbs(loop: List<VectorPoint>): Float {
        var area = 0f
        val n = loop.size
        for (i in 0 until n) {
            val a = loop[i]
            val b = loop[(i + 1) % n]
            area += (a.x * b.y - b.x * a.y)
        }
        return abs(area) * 0.5f
    }

    private fun luminance(color: Int): Int {
        val r = (color ushr 16) and 0xFF
        val g = (color ushr 8) and 0xFF
        val b = color and 0xFF
        return (0.299f * r + 0.587f * g + 0.114f * b).roundToInt()
    }

    private fun colorToHex(color: Int): String {
        return String.format(Locale.US, "#%06X", color and 0xFFFFFF)
    }
}
