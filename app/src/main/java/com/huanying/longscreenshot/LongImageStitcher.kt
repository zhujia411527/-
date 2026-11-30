package com.huanying.longscreenshot

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Lightweight vertical frame aligner for pages that scroll mostly vertically.
 * It searches the overlap between the bottom of the previous frame and top of
 * the next frame, then composes a single bitmap. It is intentionally conservative:
 * if matching confidence is poor, it uses a 35% overlap fallback.
 */
object LongImageStitcher {
    data class Result(val bitmap: Bitmap, val overlaps: List<Int>, val confidence: List<Double>)

    fun stitch(frames: List<Bitmap>): Result {
        require(frames.isNotEmpty()) { "No frames to stitch" }
        if (frames.size == 1) return Result(frames[0].copy(Bitmap.Config.ARGB_8888, false), emptyList(), emptyList())

        val width = frames.minOf { it.width }
        val height = frames.minOf { it.height }
        val normalized = frames.map {
            if (it.width == width && it.height == height) it
            else Bitmap.createScaledBitmap(it, width, height, true)
        }

        val offsets = mutableListOf<Int>()
        val confidences = mutableListOf<Double>()
        var totalHeight = height
        for (i in 1 until normalized.size) {
            val match = findOverlap(normalized[i - 1], normalized[i])
            val overlap = if (match.second < 0.20) (height * 0.35).toInt() else match.first
            offsets += overlap
            confidences += match.second
            totalHeight += height - overlap
        }

        val output = Bitmap.createBitmap(width, totalHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val paint = Paint(Paint.FILTER_BITMAP_FLAG)
        var y = 0
        normalized.forEachIndexed { index, bitmap ->
            if (index == 0) {
                canvas.drawBitmap(bitmap, 0f, 0f, paint)
                y = height
            } else {
                val overlap = offsets[index - 1]
                val sourceTop = overlap
                val visibleHeight = height - sourceTop
                val src = android.graphics.Rect(0, sourceTop, width, height)
                val dst = android.graphics.Rect(0, y, width, y + visibleHeight)
                canvas.drawBitmap(bitmap, src, dst, paint)
                y += visibleHeight
            }
        }
        normalized.forEachIndexed { i, b -> if (b !== frames[i]) b.recycle() }
        return Result(output, offsets, confidences)
    }

    /**
     * Return overlap in pixels and a normalized confidence score (higher is better).
     * Samples luminance at sparse x positions to keep work bounded on large screens.
     */
    private fun findOverlap(previous: Bitmap, current: Bitmap): Pair<Int, Double> {
        val w = previous.width
        val h = previous.height
        val minOverlap = (h * 0.15f).toInt().coerceAtLeast(32)
        val maxOverlap = (h * 0.75f).toInt().coerceAtMost(h - 1)
        val xs = (1..18).map { (it * (w - 1) / 19).coerceIn(0, w - 1) }
        val stepY = max(2, h / 260)
        var bestOverlap = (h * 0.35f).toInt()
        var bestScore = Double.MAX_VALUE
        var secondBest = Double.MAX_VALUE

        for (overlap in minOverlap..maxOverlap step 2) {
            var error = 0.0
            var count = 0
            var y = 0
            while (y < overlap) {
                val py = h - overlap + y
                val cy = y
                for (x in xs) {
                    val p = previous.getPixel(x, py)
                    val c = current.getPixel(x, cy)
                    val pl = ((p shr 16 and 255) * 0.299 + (p shr 8 and 255) * 0.587 + (p and 255) * 0.114)
                    val cl = ((c shr 16 and 255) * 0.299 + (c shr 8 and 255) * 0.587 + (c and 255) * 0.114)
                    error += abs(pl - cl)
                    count++
                }
                y += stepY
            }
            val score = error / count.coerceAtLeast(1)
            if (score < bestScore) {
                secondBest = bestScore
                bestScore = score
                bestOverlap = overlap
            } else if (score < secondBest) {
                secondBest = score
            }
        }
        val confidence = if (bestScore.isFinite()) (1.0 - bestScore / 255.0).coerceIn(0.0, 1.0) else 0.0
        return bestOverlap to confidence
    }
}
