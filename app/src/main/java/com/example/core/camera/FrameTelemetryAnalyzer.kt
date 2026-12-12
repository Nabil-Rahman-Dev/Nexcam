package com.example.core.camera

import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import kotlin.math.abs

data class FrameTelemetry(
    val histogramBins: List<Float> = List(32) { 0f },
    val averageLuma: Float = 0.5f,
    val highlightClippingPercent: Float = 0f,
    val shadowClippingPercent: Float = 0f,
    val sharpnessScore: Float = 0f,
    val motionDelta: Float = 0f,
    val detectedSceneLabel: String = "Balanced Scene",
    val sceneRecommendation: String = "Auto exposure balanced",
    val isLowLight: Boolean = false,
    val isHighContrast: Boolean = false,
    /** Per-channel histograms (32 bins, each normalised to its own peak). Empty when the frame had no chroma planes. */
    val redBins: List<Float> = emptyList(),
    val greenBins: List<Float> = emptyList(),
    val blueBins: List<Float> = emptyList(),
    /** Luma 0..255 on a [LUMA_GRID_COLS] x [LUMA_GRID_ROWS] grid covering the whole frame, row-major. Used for false colour. */
    val lumaGrid: IntArray = IntArray(0)
) {
    companion object {
        const val LUMA_GRID_COLS = 48
        const val LUMA_GRID_ROWS = 36
    }
}

class FrameTelemetryAnalyzer(
    private val onTelemetry: (FrameTelemetry) -> Unit
) : ImageAnalysis.Analyzer {

    private var prevSampleLuma: IntArray? = null
    private var lastProcessedMs = 0L

    override fun analyze(image: ImageProxy) {
        try {
            val now = System.currentTimeMillis()
            if (now - lastProcessedMs < 140L) {
                return
            }
            lastProcessedMs = now

            val yPlane = image.planes.firstOrNull() ?: return
            val buffer = yPlane.buffer
            val rowStride = yPlane.rowStride
            val pixelStride = yPlane.pixelStride
            val width = image.width
            val height = image.height
            if (width <= 0 || height <= 0) return

            val stepX = (width / 48).coerceAtLeast(4)
            val stepY = (height / 36).coerceAtLeast(4)

            val bins = IntArray(32)
            var totalSamples = 0
            var lumaSum = 0L
            var clippedHigh = 0
            var clippedLow = 0
            var edgeEnergy = 0L
            val currentGrid = IntArray(48 * 36)
            var gridIdx = 0

            var y = 0
            while (y < height) {
                var prevYVal = -1
                var x = 0
                while (x < width) {
                    val idx = y * rowStride + x * pixelStride
                    if (idx >= 0 && idx < buffer.limit()) {
                        val luma = buffer.get(idx).toInt() and 0xFF
                        bins[(luma shr 3).coerceIn(0, 31)]++
                        lumaSum += luma
                        totalSamples++
                        if (luma >= 248) clippedHigh++
                        if (luma <= 8) clippedLow++
                        if (prevYVal >= 0) {
                            edgeEnergy += abs(luma - prevYVal)
                        }
                        prevYVal = luma
                        if (gridIdx < currentGrid.size) {
                            currentGrid[gridIdx++] = luma
                        }
                    }
                    x += stepX
                }
                y += stepY
            }

            if (totalSamples == 0) return

            // Dense, evenly spaced sample for the RGB histogram and the false-colour grid.
            val gridCols = FrameTelemetry.LUMA_GRID_COLS
            val gridRows = FrameTelemetry.LUMA_GRID_ROWS
            val sx = 2
            val sy = 2
            val rBins = IntArray(32)
            val gBins = IntArray(32)
            val bBins = IntArray(32)
            val lumaGrid = IntArray(gridCols * gridRows)
            val uPlane = image.planes.getOrNull(1)
            val vPlane = image.planes.getOrNull(2)
            val hasChroma = uPlane != null && vPlane != null
            for (gy in 0 until gridRows * sy) {
                val py = (((gy + 0.5f) / (gridRows * sy)) * height).toInt().coerceIn(0, height - 1)
                for (gx in 0 until gridCols * sx) {
                    val px = (((gx + 0.5f) / (gridCols * sx)) * width).toInt().coerceIn(0, width - 1)
                    val yIdx = py * rowStride + px * pixelStride
                    if (yIdx < 0 || yIdx >= buffer.limit()) continue
                    val yv = buffer.get(yIdx).toInt() and 0xFF
                    if (gx % sx == 0 && gy % sy == 0) lumaGrid[(gy / sy) * gridCols + gx / sx] = yv
                    if (hasChroma) {
                        val uIdx = (py / 2) * uPlane!!.rowStride + (px / 2) * uPlane.pixelStride
                        val vIdx = (py / 2) * vPlane!!.rowStride + (px / 2) * vPlane.pixelStride
                        if (uIdx in 0 until uPlane.buffer.limit() && vIdx in 0 until vPlane.buffer.limit()) {
                            val u = (uPlane.buffer.get(uIdx).toInt() and 0xFF) - 128
                            val v = (vPlane.buffer.get(vIdx).toInt() and 0xFF) - 128
                            val r = (yv + 1.402f * v).toInt().coerceIn(0, 255)
                            val g = (yv - 0.344f * u - 0.714f * v).toInt().coerceIn(0, 255)
                            val b = (yv + 1.772f * u).toInt().coerceIn(0, 255)
                            rBins[r shr 3]++
                            gBins[g shr 3]++
                            bBins[b shr 3]++
                        }
                    }
                }
            }
            fun norm(a: IntArray): List<Float> {
                val m = (a.maxOrNull() ?: 0)
                return if (m <= 0) emptyList() else a.map { it.toFloat() / m }
            }

            val maxBin = bins.maxOrNull()?.coerceAtLeast(1) ?: 1
            val normalizedBins = bins.map { it.toFloat() / maxBin.toFloat() }
            val avgLuma = (lumaSum.toFloat() / totalSamples) / 255f
            val highPct = (clippedHigh.toFloat() / totalSamples) * 100f
            val lowPct = (clippedLow.toFloat() / totalSamples) * 100f
            val sharpness = ((edgeEnergy.toFloat() / totalSamples) / 36f).coerceIn(0f, 1f)

            var motion = 0f
            val prev = prevSampleLuma
            if (prev != null && prev.size == currentGrid.size) {
                var diffSum = 0L
                for (i in 0 until gridIdx) {
                    diffSum += abs(currentGrid[i] - prev[i])
                }
                motion = ((diffSum.toFloat() / gridIdx.coerceAtLeast(1)) / 40f).coerceIn(0f, 1f)
            }
            prevSampleLuma = currentGrid

            val isLowLight = avgLuma < 0.24f
            val isHighContrast = highPct > 6f && lowPct > 8f
            val (sceneLabel, advice) = when {
                isLowLight -> "Low Light" to "Try Night mode or stabilize for multi-frame fusion"
                isHighContrast -> "High Dynamic Range" to "Enable HDR or dial EV -0.3 to protect highlights"
                motion > 0.35f -> "Active Motion" to "Use Freeze Motion or faster shutter speed"
                sharpness > 0.42f && avgLuma > 0.45f -> "Crisp Detail" to "Strong micro-contrast detected"
                avgLuma > 0.72f -> "Bright Scene" to "Watch highlight clipping on bright sky"
                else -> "Balanced Scene" to "Exposure and contrast are balanced"
            }

            onTelemetry(
                FrameTelemetry(
                    histogramBins = normalizedBins,
                    averageLuma = avgLuma,
                    highlightClippingPercent = highPct,
                    shadowClippingPercent = lowPct,
                    sharpnessScore = sharpness,
                    motionDelta = motion,
                    detectedSceneLabel = sceneLabel,
                    sceneRecommendation = advice,
                    isLowLight = isLowLight,
                    isHighContrast = isHighContrast,
                    redBins = norm(rBins),
                    greenBins = norm(gBins),
                    blueBins = norm(bBins),
                    lumaGrid = lumaGrid
                )
            )
        } catch (_: Exception) {
        } finally {
            runCatching { image.close() }
        }
    }
}
