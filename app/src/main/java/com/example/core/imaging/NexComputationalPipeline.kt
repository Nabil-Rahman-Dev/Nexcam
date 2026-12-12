package com.example.core.imaging

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import androidx.core.content.res.ResourcesCompat
import com.example.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlin.random.Random

data class ComputationalResult(
    val bitmap: Bitmap,
    val framesFused: Int,
    val framesRejectedForMotion: Int,
    val processingTimeMs: Long,
    val operationsApplied: List<String>
)

object NexComputationalPipeline {

    /**
     * Multi-frame fusion with motion rejection, HDR shadow/highlight recovery,
     * conservative denoising, and optional zoom super-resolution.
     */
    suspend fun fuseFrames(
        frames: List<Bitmap>,
        enableHdrToneMap: Boolean,
        enableDenoise: Boolean,
        enableSharpen: Boolean,
        digitalZoomRatio: Float
    ): ComputationalResult = withContext(Dispatchers.Default) {
        val startMs = System.currentTimeMillis()
        require(frames.isNotEmpty()) { "At least one frame is required" }

        val base = frames.first()
        val w = base.width
        val h = base.height
        val ops = mutableListOf<String>()

        // 1. Cheap global motion gate on 64x64 luma thumbnails (no full-frame pixel arrays).
        val baseThumb = lumaThumbnail(base)
        val accepted = mutableListOf<Bitmap>()
        var rejectedFrames = 0
        for (fIdx in 1 until frames.size) {
            coroutineContext.ensureActive()
            val f = frames[fIdx]
            if (f.width != w || f.height != h) {
                rejectedFrames++
                continue
            }
            val thumb = lumaThumbnail(f)
            var sad = 0L
            for (k in thumb.indices) sad += abs(baseThumb[k] - thumb[k])
            val meanDiff = sad.toFloat() / thumb.size.coerceAtLeast(1)
            if (meanDiff > 38f) {
                rejectedFrames++
            } else {
                accepted += f
            }
        }
        val fusedCount = 1 + accepted.size

        // 2. Strip-based fusion. A 12-50 MP burst held as full-frame Int/Float arrays needs several
        //    hundred MB and crashes with OutOfMemoryError; ~1 MP strips keep memory flat.
        var resultBitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val stripRows = (1_000_000 / w.coerceAtLeast(1)).coerceIn(8, h.coerceAtLeast(8))
        val stripPx = w * stripRows
        val pixels = IntArray(stripPx)
        val framePx = IntArray(if (accepted.isEmpty()) 1 else stripPx)
        val accR = FloatArray(stripPx)
        val accG = FloatArray(stripPx)
        val accB = FloatArray(stripPx)
        val weightSum = FloatArray(stripPx)

        var y0 = 0
        while (y0 < h) {
            coroutineContext.ensureActive()
            val rows = min(stripRows, h - y0)
            val n = w * rows
            base.getPixels(pixels, 0, w, 0, y0, w, rows)
            for (i in 0 until n) {
                val c = pixels[i]
                accR[i] = ((c ushr 16) and 0xFF).toFloat()
                accG[i] = ((c ushr 8) and 0xFF).toFloat()
                accB[i] = (c and 0xFF).toFloat()
                weightSum[i] = 1f
            }

            for (f in accepted) {
                f.getPixels(framePx, 0, w, 0, y0, w, rows)
                for (i in 0 until n) {
                    val bC = pixels[i]
                    val fC = framePx[i]
                    val fR = (fC ushr 16) and 0xFF
                    val fG = (fC ushr 8) and 0xFF
                    val fB = fC and 0xFF
                    val diff = abs(((bC ushr 16) and 0xFF) - fR) +
                        abs(((bC ushr 8) and 0xFF) - fG) +
                        abs((bC and 0xFF) - fB)
                    // Robust pixel-level ghosting rejection weight
                    val wPx = if (diff > 90) 0.05f else exp(-diff / 45f)
                    accR[i] += fR * wPx
                    accG[i] += fG * wPx
                    accB[i] += fB * wPx
                    weightSum[i] += wPx
                }
            }

            for (i in 0 until n) {
                val inv = 1f / weightSum[i].coerceAtLeast(1f)
                var r = accR[i] * inv
                var g = accG[i] * inv
                var b = accB[i] * inv
                if (enableHdrToneMap) {
                    val lum = (0.299f * r + 0.587f * g + 0.114f * b) / 255f
                    // Lift deep shadows gently and compress highlights smoothly
                    val shadowBoost = if (lum < 0.35f) 1f + 0.28f * (1f - lum / 0.35f) else 1f
                    val highCompress = if (lum > 0.78f) 1f - 0.12f * ((lum - 0.78f) / 0.22f) else 1f
                    val gain = shadowBoost * highCompress
                    r = (r * gain).coerceIn(0f, 255f)
                    g = (g * gain).coerceIn(0f, 255f)
                    b = (b * gain).coerceIn(0f, 255f)
                }
                pixels[i] = (0xFF shl 24) or
                    (r.roundToInt().coerceIn(0, 255) shl 16) or
                    (g.roundToInt().coerceIn(0, 255) shl 8) or
                    b.roundToInt().coerceIn(0, 255)
            }
            resultBitmap.setPixels(pixels, 0, w, 0, y0, w, rows)
            y0 += rows
        }
        if (accepted.isNotEmpty()) ops += "Multi-frame temporal fusion ($fusedCount frames)"
        if (enableHdrToneMap) ops += "HDR tone curve & highlight/shadow recovery"

        if (enableDenoise) {
            coroutineContext.ensureActive()
            val denoised = applyEdgePreservingDenoise(resultBitmap, strength = 0.35f)
            resultBitmap.recycle()
            resultBitmap = denoised
            ops += "Edge-preserving chroma/luma denoise"
        }

        if (digitalZoomRatio > 1.02f) {
            coroutineContext.ensureActive()
            // Center crop + upscale back to the sensor size so the file matches the live preview.
            val factor = digitalZoomRatio.coerceAtMost(10f)
            val rw = resultBitmap.width
            val rh = resultBitmap.height
            val cropW = (rw / factor).roundToInt().coerceIn(64, rw)
            val cropH = (rh / factor).roundToInt().coerceIn(64, rh)
            val startX = ((rw - cropW) / 2).coerceAtLeast(0)
            val startY = ((rh - cropH) / 2).coerceAtLeast(0)
            val cropped = Bitmap.createBitmap(resultBitmap, startX, startY, cropW, cropH)
            val scaled = Bitmap.createScaledBitmap(cropped, rw, rh, true)
            if (cropped !== scaled) cropped.recycle()
            if (scaled !== resultBitmap) resultBitmap.recycle()
            resultBitmap = scaled
            ops += "Hybrid zoom super-res crop (${String.format(java.util.Locale.US, "%.1f", digitalZoomRatio)}x)"
        }

        if (enableSharpen) {
            coroutineContext.ensureActive()
            val sharpened = applyUnsharpMask(resultBitmap, amount = 0.32f)
            resultBitmap.recycle()
            resultBitmap = sharpened
            ops += "Natural micro-contrast sharpening"
        }

        ComputationalResult(
            bitmap = resultBitmap,
            framesFused = fusedCount,
            framesRejectedForMotion = rejectedFrames,
            processingTimeMs = System.currentTimeMillis() - startMs,
            operationsApplied = ops
        )
    }

    private fun lumaThumbnail(bitmap: Bitmap): IntArray {
        val small = Bitmap.createScaledBitmap(bitmap, 64, 64, true)
        val px = IntArray(64 * 64)
        small.getPixels(px, 0, 64, 0, 0, 64, 64)
        if (small !== bitmap) small.recycle()
        return IntArray(px.size) { luma(px[it]) }
    }

    suspend fun applyColorGrade(
        source: Bitmap,
        params: ColorGradeParams,
        intensity: Float = 1.0f,
        customLut: CustomCubeLut? = null
    ): Bitmap = withContext(Dispatchers.Default) {
        val w = source.width
        val h = source.height
        val count = w * h
        val src = IntArray(count)
        source.getPixels(src, 0, w, 0, 0, w, h)
        val dst = IntArray(count)

        val t = intensity.coerceIn(0f, 1f)
        val evMult = 2f.pow(params.exposureEv * t)
        val contrastFactor = 1f + (params.contrast * 0.65f * t)
        val satFactor = (1f + params.saturation * t).coerceAtLeast(0f)
        val vibFactor = params.vibrance * 0.7f * t
        val warmShift = params.warmth * 28f * t
        val tintShift = params.tint * 22f * t
        val fadeLift = params.fade * 26f * t
        val vigStrength = params.vignette * 0.75f * t
        val grainStrength = params.grain * 24f * t
        val rng = Random(42)
        val lutOut = FloatArray(3)

        val cx = w / 2f
        val cy = h / 2f
        val maxDistSq = (cx * cx + cy * cy).coerceAtLeast(1f)

        for (y in 0 until h) {
            if (y % 64 == 0) coroutineContext.ensureActive()
            val dy = y - cy
            val rowOffset = y * w
            for (x in 0 until w) {
                val idx = rowOffset + x
                val px = src[idx]
                var r = ((px ushr 16) and 0xFF).toFloat()
                var g = ((px ushr 8) and 0xFF).toFloat()
                var b = (px and 0xFF).toFloat()

                // 1. Exposure + Temperature/Tint
                r = r * evMult + warmShift
                g = g * evMult + tintShift * 0.5f
                b = b * evMult - warmShift

                // 2. Highlights / Shadows / Whites / Blacks
                val lum = (0.299f * r + 0.587f * g + 0.114f * b) / 255f
                if (lum < 0.45f) {
                    val shadowMask = (1f - lum / 0.45f)
                    val delta = (params.shadows * 42f + params.blacks * 28f) * shadowMask * t
                    r += delta + params.shadowTintR * 45f * shadowMask * t
                    g += delta
                    b += delta + params.shadowTintB * 45f * shadowMask * t
                }
                if (lum > 0.55f) {
                    val highMask = (lum - 0.55f) / 0.45f
                    val delta = (params.highlights * 42f + params.whites * 28f) * highMask * t
                    r += delta + params.highlightTintR * 45f * highMask * t
                    g += delta
                    b += delta + params.highlightTintB * 45f * highMask * t
                }

                // 3. Contrast + Fade
                r = (r - 128f) * contrastFactor + 128f + fadeLift
                g = (g - 128f) * contrastFactor + 128f + fadeLift
                b = (b - 128f) * contrastFactor + 128f + fadeLift

                // 4. Saturation / Vibrance / Monochrome
                val gray = 0.299f * r + 0.587f * g + 0.114f * b
                if (params.monochrome && t > 0.5f) {
                    r = gray; g = gray; b = gray
                } else {
                    val maxCh = max(r, max(g, b))
                    val minCh = min(r, min(g, b))
                    val curSat = if (maxCh > 1f) (maxCh - minCh) / maxCh else 0f
                    val localSat = satFactor + vibFactor * (1f - curSat)
                    r = gray + (r - gray) * localSat
                    g = gray + (g - gray) * localSat
                    b = gray + (b - gray) * localSat
                }

                // 5. Optional 3D LUT lookup (trilinear, allocation-free)
                if (customLut != null && customLut.size >= 2) {
                    sampleCubeLut(
                        customLut,
                        (r / 255f).coerceIn(0f, 1f),
                        (g / 255f).coerceIn(0f, 1f),
                        (b / 255f).coerceIn(0f, 1f),
                        lutOut
                    )
                    r = r * (1f - t) + lutOut[0] * 255f * t
                    g = g * (1f - t) + lutOut[1] * 255f * t
                    b = b * (1f - t) + lutOut[2] * 255f * t
                }

                // 6. Vignette
                if (vigStrength > 0.001f) {
                    val dx = x - cx
                    val distRatio = (dx * dx + dy * dy) / maxDistSq
                    val vigFactor = (1f - vigStrength * distRatio * distRatio).coerceIn(0.25f, 1f)
                    r *= vigFactor
                    g *= vigFactor
                    b *= vigFactor
                }

                // 7. Film Grain
                if (grainStrength > 0.2f) {
                    val noise = (rng.nextFloat() - 0.5f) * grainStrength
                    r += noise
                    g += noise
                    b += noise
                }

                dst[idx] = (0xFF shl 24) or
                    (r.roundToInt().coerceIn(0, 255) shl 16) or
                    (g.roundToInt().coerceIn(0, 255) shl 8) or
                    b.roundToInt().coerceIn(0, 255)
            }
        }

        var out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(dst, 0, w, 0, 0, w, h)

        if (params.noiseReduction * t > 0.05f) {
            out = applyEdgePreservingDenoise(out, strength = (params.noiseReduction * t).coerceIn(0f, 0.7f))
        }
        if ((params.sharpness + params.clarity * 0.5f) * t > 0.05f) {
            out = applyUnsharpMask(out, amount = ((params.sharpness + params.clarity * 0.5f) * t).coerceIn(0f, 0.85f))
        }
        out
    }

    suspend fun applyPortraitBlur(
        source: Bitmap,
        blurStrength: Float = 0.55f,
        focusCenterX: Float = 0.5f,
        focusCenterY: Float = 0.42f
    ): Bitmap = withContext(Dispatchers.Default) {
        val w = source.width
        val h = source.height
        val blurred = boxBlurFast(source, radius = (blurStrength * 14f).roundToInt().coerceIn(3, 18))
        val count = w * h
        val sharpPx = IntArray(count)
        val blurPx = IntArray(count)
        source.getPixels(sharpPx, 0, w, 0, 0, w, h)
        blurred.getPixels(blurPx, 0, w, 0, 0, w, h)
        val outPx = IntArray(count)

        val cx = w * focusCenterX
        val cy = h * focusCenterY
        val rx = (w * 0.28f).coerceAtLeast(1f)
        val ry = (h * 0.36f).coerceAtLeast(1f)

        for (y in 0 until h) {
            if (y % 64 == 0) coroutineContext.ensureActive()
            val ny = (y - cy) / ry
            for (x in 0 until w) {
                val nx = (x - cx) / rx
                val dist = sqrt(nx * nx + ny * ny)
                val blend = ((dist - 0.72f) / 0.65f).coerceIn(0f, 1f)
                val idx = y * w + x
                val sC = sharpPx[idx]
                val bC = blurPx[idx]
                val r = ((sC ushr 16) and 0xFF) * (1f - blend) + ((bC ushr 16) and 0xFF) * blend
                val g = ((sC ushr 8) and 0xFF) * (1f - blend) + ((bC ushr 8) and 0xFF) * blend
                val b = (sC and 0xFF) * (1f - blend) + (bC and 0xFF) * blend
                outPx[idx] = (0xFF shl 24) or
                    (r.roundToInt().coerceIn(0, 255) shl 16) or
                    (g.roundToInt().coerceIn(0, 255) shl 8) or
                    b.roundToInt().coerceIn(0, 255)
            }
        }
        Bitmap.createBitmap(outPx, w, h, Bitmap.Config.ARGB_8888)
    }

    suspend fun cropAndRotate(
        source: Bitmap,
        rotationDegrees: Float,
        cropFraction: Float = 1.0f,
        aspectRatio: Float? = null
    ): Bitmap = withContext(Dispatchers.Default) {
        var current = source
        if (abs(rotationDegrees) > 0.1f) {
            val matrix = Matrix().apply { postRotate(rotationDegrees) }
            current = Bitmap.createBitmap(current, 0, 0, current.width, current.height, matrix, true)
        }
        val f = cropFraction.coerceIn(0.3f, 1f)
        var targetW = (current.width * f).roundToInt()
        var targetH = (current.height * f).roundToInt()
        if (aspectRatio != null && aspectRatio > 0f) {
            val currentRatio = targetW.toFloat() / targetH.toFloat()
            if (currentRatio > aspectRatio) {
                targetW = (targetH * aspectRatio).roundToInt()
            } else {
                targetH = (targetW / aspectRatio).roundToInt()
            }
        }
        targetW = targetW.coerceIn(32, current.width)
        targetH = targetH.coerceIn(32, current.height)
        val x = ((current.width - targetW) / 2).coerceAtLeast(0)
        val y = ((current.height - targetH) / 2).coerceAtLeast(0)
        Bitmap.createBitmap(current, x, y, targetW, targetH)
    }

    suspend fun renderTemplate(
        context: Context,
        photo: Bitmap,
        template: NexTemplateDefinition,
        edits: TemplateEditState
    ): Bitmap = withContext(Dispatchers.Default) {
        val targetWidth = 1440
        val targetHeight = when (edits.aspectRatio) {
            "1:1" -> 1440
            "16:9" -> 810
            "9:16" -> 2560
            "3:4" -> 1920
            else -> 1800 // 4:5
        }
        val canvasBitmap = Bitmap.createBitmap(targetWidth, targetHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(canvasBitmap)

        // Background
        canvas.drawColor(edits.backgroundColorHex.toInt())

        val borderPx = edits.borderWidthDp * 3.5f
        val footerHeight = if (edits.showMetadataFooter) 240f else 110f
        val photoRect = RectF(
            borderPx,
            borderPx,
            targetWidth - borderPx,
            targetHeight - footerHeight
        )

        // Fit-crop photo into photoRect
        val srcRect = computeCenterCropRect(photo.width, photo.height, photoRect.width() / photoRect.height())
        val cornerPx = edits.cornerRadiusDp * 2.5f
        val path = android.graphics.Path().apply {
            addRoundRect(photoRect, cornerPx, cornerPx, android.graphics.Path.Direction.CW)
        }
        canvas.save()
        canvas.clipPath(path)
        canvas.drawBitmap(photo, srcRect, photoRect, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        canvas.restore()

        // Accent border stroke
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 4f
            color = edits.accentColorHex.toInt()
            alpha = 180
        }
        canvas.drawRoundRect(photoRect, cornerPx, cornerPx, borderPaint)

        // Typography
        val fontRes = when (edits.fontStyle) {
            "Playfair Display" -> R.font.playfair_display
            "JetBrains Mono" -> R.font.jetbrains_mono
            "Plus Jakarta Sans" -> R.font.plus_jakarta_sans
            else -> R.font.space_grotesk
        }
        val tf = ResourcesCompat.getFont(context, fontRes) ?: Typeface.DEFAULT_BOLD

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 54f
            typeface = tf
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(190, 210, 220, 240)
            textSize = 30f
            typeface = ResourcesCompat.getFont(context, R.font.plus_jakarta_sans) ?: Typeface.DEFAULT
        }
        val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = edits.accentColorHex.toInt()
            textSize = 24f
            typeface = ResourcesCompat.getFont(context, R.font.jetbrains_mono) ?: Typeface.MONOSPACE
        }

        val textX = borderPx + 12f
        val baseTextY = targetHeight - footerHeight + 76f
        val maxTextWidth = (targetWidth - textX - borderPx - 12f).coerceAtLeast(120f)
        fitText(titlePaint, edits.headline.take(60), maxTextWidth, minSize = 28f)
        fitText(subPaint, edits.subtitle.take(90), maxTextWidth, minSize = 18f)
        canvas.drawText(edits.headline.take(60), textX, baseTextY, titlePaint)
        canvas.drawText(edits.subtitle.take(90), textX, baseTextY + 48f, subPaint)
        if (edits.showMetadataFooter) {
            canvas.drawText("${template.frameStyle.uppercase()} · NEXCAM STUDIO", textX, baseTextY + 94f, badgePaint)
        }
        canvasBitmap
    }

    /** Shrinks the paint's text size until [text] fits [maxWidth] so long headlines never clip. */
    private fun fitText(paint: Paint, text: String, maxWidth: Float, minSize: Float) {
        while (paint.measureText(text) > maxWidth && paint.textSize > minSize) {
            paint.textSize -= 2f
        }
    }

    private fun computeCenterCropRect(srcW: Int, srcH: Int, targetRatio: Float): Rect {
        val srcRatio = srcW.toFloat() / srcH.toFloat()
        return if (srcRatio > targetRatio) {
            val newW = (srcH * targetRatio).roundToInt()
            val left = (srcW - newW) / 2
            Rect(left, 0, left + newW, srcH)
        } else {
            val newH = (srcW / targetRatio).roundToInt()
            val top = (srcH - newH) / 2
            Rect(0, top, srcW, top + newH)
        }
    }

    private fun applyEdgePreservingDenoise(source: Bitmap, strength: Float): Bitmap {
        val w = source.width
        val h = source.height
        val src = IntArray(w * h)
        source.getPixels(src, 0, w, 0, 0, w, h)
        val dst = src.copyOf()
        val threshold = 24 + (strength * 30).roundToInt()
        val offsets = intArrayOf(-1, 1, -w, w)

        for (y in 1 until h - 1) {
            val row = y * w
            for (x in 1 until w - 1) {
                val idx = row + x
                val c = src[idx]
                val cR = (c ushr 16) and 0xFF
                val cG = (c ushr 8) and 0xFF
                val cB = c and 0xFF
                var sumR = cR; var sumG = cG; var sumB = cB; var n = 1
                for (o in offsets) {
                    val nb = src[idx + o]
                    val nR = (nb ushr 16) and 0xFF
                    val nG = (nb ushr 8) and 0xFF
                    val nB = nb and 0xFF
                    if (abs(cR - nR) + abs(cG - nG) + abs(cB - nB) < threshold) {
                        sumR += nR; sumG += nG; sumB += nB; n++
                    }
                }
                val mix = strength
                val r = (cR * (1f - mix) + (sumR / n.toFloat()) * mix).roundToInt().coerceIn(0, 255)
                val g = (cG * (1f - mix) + (sumG / n.toFloat()) * mix).roundToInt().coerceIn(0, 255)
                val b = (cB * (1f - mix) + (sumB / n.toFloat()) * mix).roundToInt().coerceIn(0, 255)
                dst[idx] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
            }
        }
        return Bitmap.createBitmap(dst, w, h, Bitmap.Config.ARGB_8888)
    }

    /**
     * DSLR-style wide-aperture look: keeps an elliptical area around the focus point sharp and blends
     * in a heavily blurred copy everywhere else. It is focus-point based, not depth based, so it works
     * best for a single subject near the tapped point. [strength] 0..1 (1 = widest aperture).
     * Returns a new bitmap; the caller still owns [src].
     */
    suspend fun applyApertureBlur(src: Bitmap, focusX: Float, focusY: Float, strength: Float): Bitmap =
        withContext(Dispatchers.Default) {
            val k = strength.coerceIn(0f, 1f)
            val w = src.width
            val h = src.height
            // Shrink first so a modest box radius reaches far; boxBlurFast returns the same size it was given.
            val shrink = (max(w, h) / 900).coerceAtLeast(1)
            val small = if (shrink > 1) Bitmap.createScaledBitmap(src, max(w / shrink, 16), max(h / shrink, 16), true) else src
            val blurSmall = boxBlurFast(small, 2 + (k * 5f).toInt())
            if (small !== src) small.recycle()
            val blurFull = Bitmap.createScaledBitmap(blurSmall, w, h, true)
            if (blurSmall !== blurFull) blurSmall.recycle()
            val out = if (blurFull.isMutable) blurFull else blurFull.copy(Bitmap.Config.ARGB_8888, true).also { blurFull.recycle() }

            val cx = focusX.coerceIn(0f, 1f) * w
            val cy = focusY.coerceIn(0f, 1f) * h
            val rx = w * (0.34f - 0.14f * k)
            val ry = h * (0.34f - 0.14f * k)
            val feather = 0.9f
            val maxMix = 0.55f + 0.45f * k

            val bandRows = 128
            val a = IntArray(w * bandRows)
            val b = IntArray(w * bandRows)
            var y0 = 0
            while (y0 < h) {
                coroutineContext.ensureActive()
                val bh = min(bandRows, h - y0)
                src.getPixels(a, 0, w, 0, y0, w, bh)
                out.getPixels(b, 0, w, 0, y0, w, bh)
                for (yy in 0 until bh) {
                    val dy = ((y0 + yy) - cy) / ry
                    val dy2 = dy * dy
                    val row = yy * w
                    for (x in 0 until w) {
                        val dx = (x - cx) / rx
                        val d = sqrt(dx * dx + dy2)
                        val t = ((d - 1f) / feather).coerceIn(0f, 1f)
                        val mix = t * t * (3f - 2f * t) * maxMix
                        val i = row + x
                        if (mix <= 0.004f) {
                            b[i] = a[i]
                        } else {
                            val pa = a[i]
                            val pb = b[i]
                            val r = (((pa ushr 16) and 0xFF) * (1f - mix) + ((pb ushr 16) and 0xFF) * mix).toInt()
                            val g = (((pa ushr 8) and 0xFF) * (1f - mix) + ((pb ushr 8) and 0xFF) * mix).toInt()
                            val bl = ((pa and 0xFF) * (1f - mix) + (pb and 0xFF) * mix).toInt()
                            b[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or bl
                        }
                    }
                }
                out.setPixels(b, 0, w, 0, y0, w, bh)
                y0 += bh
            }
            out
        }

    private fun applyUnsharpMask(source: Bitmap, amount: Float): Bitmap {
        val w = source.width
        val h = source.height
        val src = IntArray(w * h)
        source.getPixels(src, 0, w, 0, 0, w, h)
        val dst = src.copyOf()

        for (y in 1 until h - 1) {
            val row = y * w
            for (x in 1 until w - 1) {
                val idx = row + x
                val c = src[idx]
                val u = src[idx - w]
                val d = src[idx + w]
                val l = src[idx - 1]
                val rPx = src[idx + 1]

                val cR = (c ushr 16) and 0xFF
                val cG = (c ushr 8) and 0xFF
                val cB = c and 0xFF

                val avgR = (((u ushr 16) and 0xFF) + ((d ushr 16) and 0xFF) + ((l ushr 16) and 0xFF) + ((rPx ushr 16) and 0xFF)) * 0.25f
                val avgG = (((u ushr 8) and 0xFF) + ((d ushr 8) and 0xFF) + ((l ushr 8) and 0xFF) + ((rPx ushr 8) and 0xFF)) * 0.25f
                val avgB = ((u and 0xFF) + (d and 0xFF) + (l and 0xFF) + (rPx and 0xFF)) * 0.25f

                val outR = (cR + (cR - avgR) * amount).roundToInt().coerceIn(0, 255)
                val outG = (cG + (cG - avgG) * amount).roundToInt().coerceIn(0, 255)
                val outB = (cB + (cB - avgB) * amount).roundToInt().coerceIn(0, 255)
                dst[idx] = (0xFF shl 24) or (outR shl 16) or (outG shl 8) or outB
            }
        }
        return Bitmap.createBitmap(dst, w, h, Bitmap.Config.ARGB_8888)
    }

    private fun boxBlurFast(source: Bitmap, radius: Int): Bitmap {
        val downW = (source.width / 3).coerceAtLeast(32)
        val downH = (source.height / 3).coerceAtLeast(32)
        val small = Bitmap.createScaledBitmap(source, downW, downH, true)
        val w = small.width
        val h = small.height
        val px = IntArray(w * h)
        small.getPixels(px, 0, w, 0, 0, w, h)
        val temp = IntArray(w * h)
        val r = radius.coerceIn(1, 10)
        val div = (2 * r + 1)

        // Horizontal pass
        for (y in 0 until h) {
            val row = y * w
            for (x in 0 until w) {
                var sr = 0; var sg = 0; var sb = 0
                for (dx in -r..r) {
                    val sx = (x + dx).coerceIn(0, w - 1)
                    val c = px[row + sx]
                    sr += (c ushr 16) and 0xFF
                    sg += (c ushr 8) and 0xFF
                    sb += c and 0xFF
                }
                temp[row + x] = (0xFF shl 24) or ((sr / div) shl 16) or ((sg / div) shl 8) or (sb / div)
            }
        }
        // Vertical pass
        val out = IntArray(w * h)
        for (y in 0 until h) {
            for (x in 0 until w) {
                var sr = 0; var sg = 0; var sb = 0
                for (dy in -r..r) {
                    val sy = (y + dy).coerceIn(0, h - 1)
                    val c = temp[sy * w + x]
                    sr += (c ushr 16) and 0xFF
                    sg += (c ushr 8) and 0xFF
                    sb += c and 0xFF
                }
                out[y * w + x] = (0xFF shl 24) or ((sr / div) shl 16) or ((sg / div) shl 8) or (sb / div)
            }
        }
        val blurredSmall = Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888)
        return Bitmap.createScaledBitmap(blurredSmall, source.width, source.height, true)
    }

    private fun sampleCubeLut(lut: CustomCubeLut, r: Float, g: Float, b: Float, out: FloatArray) {
        val n = lut.size
        val m = n - 1
        if (lut.table.size < n * n * n * 3) {
            out[0] = r; out[1] = g; out[2] = b
            return
        }
        val fr = r * m
        val fg = g * m
        val fb = b * m
        val r0 = fr.toInt().coerceIn(0, m)
        val g0 = fg.toInt().coerceIn(0, m)
        val b0 = fb.toInt().coerceIn(0, m)
        val r1 = min(r0 + 1, m)
        val g1 = min(g0 + 1, m)
        val b1 = min(b0 + 1, m)
        val tr = fr - r0
        val tg = fg - g0
        val tb = fb - b0
        val t = lut.table
        for (c in 0..2) {
            val c000 = t[((b0 * n + g0) * n + r0) * 3 + c]
            val c100 = t[((b0 * n + g0) * n + r1) * 3 + c]
            val c010 = t[((b0 * n + g1) * n + r0) * 3 + c]
            val c110 = t[((b0 * n + g1) * n + r1) * 3 + c]
            val c001 = t[((b1 * n + g0) * n + r0) * 3 + c]
            val c101 = t[((b1 * n + g0) * n + r1) * 3 + c]
            val c011 = t[((b1 * n + g1) * n + r0) * 3 + c]
            val c111 = t[((b1 * n + g1) * n + r1) * 3 + c]
            val x00 = c000 + (c100 - c000) * tr
            val x10 = c010 + (c110 - c010) * tr
            val x01 = c001 + (c101 - c001) * tr
            val x11 = c011 + (c111 - c011) * tr
            val y0 = x00 + (x10 - x00) * tg
            val y1 = x01 + (x11 - x01) * tg
            out[c] = y0 + (y1 - y0) * tb
        }
    }

    private fun luma(argb: Int): Int {
        val r = (argb ushr 16) and 0xFF
        val g = (argb ushr 8) and 0xFF
        val b = argb and 0xFF
        return (r * 77 + g * 150 + b * 29) shr 8
    }

    fun parseCubeLut(name: String, cubeText: String): CustomCubeLut? {
        var size = 0
        val values = mutableListOf<Float>()
        cubeText.lineSequence().forEach { raw ->
            val line = raw.trim()
            if (line.isEmpty() || line.startsWith("#")) return@forEach
            if (line.startsWith("LUT_3D_SIZE")) {
                size = line.substringAfter("LUT_3D_SIZE").trim().toIntOrNull() ?: 0
                return@forEach
            }
            if (line.startsWith("TITLE") || line.startsWith("DOMAIN_")) return@forEach
            val parts = line.split(Regex("\\s+"))
            if (parts.size >= 3) {
                val r = parts[0].toFloatOrNull()
                val g = parts[1].toFloatOrNull()
                val b = parts[2].toFloatOrNull()
                if (r != null && g != null && b != null) {
                    values += r.coerceIn(0f, 1f)
                    values += g.coerceIn(0f, 1f)
                    values += b.coerceIn(0f, 1f)
                }
            }
        }
        if (size < 2 || values.size < size * size * size * 3) return null
        return CustomCubeLut(name = name, size = size, table = values.toFloatArray())
    }
}
