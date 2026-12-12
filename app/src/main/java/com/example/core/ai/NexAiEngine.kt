package com.example.core.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.core.imaging.ColorGradeParams
import com.example.core.imaging.NexComputationalPipeline
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private const val TAG = "NexAiEngine"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val IMAGE_TIMEOUT_MS = 60_000L

private val TRANSIENT_HTTP_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_PHRASES = listOf(
    "unavailable", "overloaded", "high demand", "resource exhausted",
    "resource_exhausted", "quota", "rate limit", "too many requests", "deadline exceeded"
)

data class OfflineVisionAudit(
    val lightingLabel: String,
    val contrastLabel: String,
    val colorCastLabel: String,
    val suggestedModeId: String,
    val suggestedModeName: String,
    val suggestedEvOffset: Int,
    val recommendation: String
)

data class CloudVisionCritique(
    val sceneType: String,
    val lightingAssessment: String,
    val compositionFeedback: String,
    val recommendedMode: String,
    val suggestedIso: String,
    val suggestedShutter: String,
    val quickTip: String
)

enum class OfflineAiTool(val title: String, val subtitle: String) {
    NEX_PIXEL("NexPixel Super-Res", "Offline edge-preserving denoise + micro-contrast sharpen"),
    NEX_NIGHT("NexNight Recovery", "Offline shadow lift, chroma denoise & highlight protection"),
    NEX_PORTRAIT("NexPortrait Bokeh", "Offline radial optical depth blur + warm skin tone"),
    NEX_COLOR("NexColor Auto Tone", "Offline dynamic contrast, vibrance & natural clarity")
}

enum class CloudAiEditTool(val title: String, val subtitle: String, val defaultPrompt: String) {
    PRO_ENHANCE(
        "AI Pro Enhance",
        "Cloud denoising, natural tone & clarity restoration",
        "Enhance this photograph with balanced dynamic range, natural skin tones, crisp optical detail, and clean shadow denoising while faithfully preserving the original subject."
    ),
    NEX_ERASE(
        "NexErase Object Edit",
        "Remove distractions or edit background cleanly",
        "Cleanly remove distracting background clutter or small unwanted objects from this photograph while preserving natural lighting and textures."
    ),
    CREATIVE_REMIX(
        "AI Creative Studio",
        "Editorial lighting & color transformation",
        "Apply subtle golden-hour cinema studio lighting and balanced editorial color grading to this photograph while keeping faces and structures authentic."
    )
}

class NexAiEngine {

    private val chatSystemInstruction = content {
        text(
            "You are NexBrain, the photography assistant built into NexCam by NexBrand. " +
                "Provide practical, concise camera setting guidance (ISO, shutter speed, EV, white balance, lens choice, composition). " +
                "Never pretend software digital zoom equals optical hardware. Keep answers actionable in 3-5 sentences."
        )
    }

    private fun createTextModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = chatSystemInstruction
        )

    private val primaryChatModel by lazy {
        createTextModel("gemini-3.5-flash", ThinkingLevel.LOW)
    }

    private val fallbackChatModel by lazy {
        createTextModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL)
    }

    private val critiqueSchema = Schema.obj(
        properties = mapOf(
            "sceneType" to Schema.string("Short scene category"),
            "lightingAssessment" to Schema.string("Brief lighting and exposure evaluation"),
            "compositionFeedback" to Schema.string("Framing, horizon, and subject feedback"),
            "recommendedMode" to Schema.string("Best NexCam shooting mode name"),
            "suggestedIso" to Schema.string("Suggested ISO range or Auto"),
            "suggestedShutter" to Schema.string("Suggested shutter speed e.g. 1/125s"),
            "quickTip" to Schema.string("One actionable improvement tip")
        )
    )

    private fun critiqueConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = critiqueSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryCritiqueModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash",
            generationConfig = critiqueConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackCritiqueModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = critiqueConfig(ThinkingLevel.MINIMAL)
        )
    }

    private val imageEditModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.1-flash-image",
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.TEXT, ResponseModality.IMAGE)
            }
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_HTTP_REGEX.containsMatchIn(msg)) return false
            return TRANSIENT_HTTP_REGEX.containsMatchIn(msg) || TRANSIENT_PHRASES.any { it in msg }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out; failing over to flash-lite", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model hit transient error; failing over", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    // ==================== OFFLINE AI ====================

    suspend fun analyzeOffline(bitmap: Bitmap): OfflineVisionAudit = withContext(Dispatchers.Default) {
        val sample = Bitmap.createScaledBitmap(bitmap, 96, 96, true)
        val pixels = IntArray(96 * 96)
        sample.getPixels(pixels, 0, 96, 0, 0, 96, 96)

        var sumLuma = 0.0
        var sumR = 0.0
        var sumG = 0.0
        var sumB = 0.0
        var darkCount = 0
        var brightCount = 0

        for (px in pixels) {
            val r = (px ushr 16) and 0xFF
            val g = (px ushr 8) and 0xFF
            val b = px and 0xFF
            val lum = (0.299 * r + 0.587 * g + 0.114 * b) / 255.0
            sumLuma += lum
            sumR += r
            sumG += g
            sumB += b
            if (lum < 0.2) darkCount++
            if (lum > 0.85) brightCount++
        }

        val n = pixels.size.toDouble()
        val avgLum = sumLuma / n
        val avgR = sumR / n
        val avgB = sumB / n
        val darkRatio = darkCount / n
        val brightRatio = brightCount / n

        val lighting = when {
            avgLum < 0.25 -> "Low Light / Night"
            darkRatio > 0.25 && brightRatio > 0.15 -> "High Dynamic Contrast"
            avgLum > 0.72 -> "Bright Daylight"
            else -> "Balanced Exposure"
        }

        val colorCast = when {
            avgR - avgB > 22 -> "Warm Amber Cast"
            avgB - avgR > 22 -> "Cool Blue Cast"
            else -> "Neutral Color Balance"
        }

        val (modeId, modeName, evOffset, tip) = when {
            avgLum < 0.25 -> Quad("mode_night", "Night", 1, "Low light detected. Use Night mode or NexNight recovery.")
            darkRatio > 0.25 && brightRatio > 0.15 -> Quad("mode_hdr", "HDR", -1, "Strong highlights and shadows. Enable HDR merge.")
            avgLum > 0.72 -> Quad("mode_landscape", "Landscape", -1, "Bright scene. Reduce EV slightly to protect highlight detail.")
            else -> Quad("mode_auto", "Auto", 0, "Balanced exposure. Try NexPixel or 50mm Prime preset for crisp finish.")
        }

        val contrastLabel = if (darkRatio > 0.2 && brightRatio > 0.1) "High Contrast" else "Moderate Contrast"

        OfflineVisionAudit(
            lightingLabel = lighting,
            contrastLabel = contrastLabel,
            colorCastLabel = colorCast,
            suggestedModeId = modeId,
            suggestedModeName = modeName,
            suggestedEvOffset = evOffset,
            recommendation = tip
        )
    }

    suspend fun runOfflineTool(bitmap: Bitmap, tool: OfflineAiTool): Bitmap {
        return when (tool) {
            OfflineAiTool.NEX_PIXEL -> NexComputationalPipeline.applyColorGrade(
                bitmap,
                ColorGradeParams(clarity = 0.28f, sharpness = 0.35f, noiseReduction = 0.30f, contrast = 0.10f)
            )
            OfflineAiTool.NEX_NIGHT -> NexComputationalPipeline.applyColorGrade(
                bitmap,
                ColorGradeParams(shadows = 0.40f, highlights = -0.22f, noiseReduction = 0.48f, warmth = 0.06f, sharpness = 0.22f)
            )
            OfflineAiTool.NEX_PORTRAIT -> {
                val graded = NexComputationalPipeline.applyColorGrade(
                    bitmap,
                    ColorGradeParams(warmth = 0.08f, shadows = 0.14f, noiseReduction = 0.18f, vibrance = 0.10f)
                )
                NexComputationalPipeline.applyPortraitBlur(graded, blurStrength = 0.62f)
            }
            OfflineAiTool.NEX_COLOR -> NexComputationalPipeline.applyColorGrade(
                bitmap,
                ColorGradeParams(contrast = 0.14f, highlights = -0.18f, shadows = 0.18f, vibrance = 0.24f, sharpness = 0.18f)
            )
        }
    }

    // ==================== CLOUD AI (FIREBASE AI LOGIC) ====================

    fun streamNexBrainReply(
        history: List<Content>,
        userPrompt: String,
        attachedImage: Bitmap?
    ): Flow<String> = flow {
        val scaledImage = attachedImage?.let { downscaleForCloud(it, 1024) }
        val userContent = content("user") {
            if (scaledImage != null) image(scaledImage)
            text(userPrompt)
        }

        val result = runWithFallback(primaryChatModel, fallbackChatModel) { model ->
            val chat = model.startChat(history = history)
            val buffer = StringBuilder()
            chat.sendMessageStream(userContent).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                }
            }
            buffer.toString()
        }
        emit(result)
    }

    suspend fun runCloudVisionCritique(bitmap: Bitmap): CloudVisionCritique {
        val scaled = downscaleForCloud(bitmap, 1024)
        val prompt = content {
            image(scaled)
            text("Analyze this photo's scene, lighting, composition, and recommend camera settings.")
        }

        val jsonStr = runWithFallback(primaryCritiqueModel, fallbackCritiqueModel) { model ->
            val sb = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                sb.append(chunk.text.orEmpty())
            }
            sb.toString()
        }

        if (jsonStr.isBlank()) throw IllegalStateException("Cloud Vision returned an empty response.")
        val obj = JSONObject(jsonStr)
        return CloudVisionCritique(
            sceneType = obj.optString("sceneType", "General"),
            lightingAssessment = obj.optString("lightingAssessment", "-"),
            compositionFeedback = obj.optString("compositionFeedback", "-"),
            recommendedMode = obj.optString("recommendedMode", "Auto"),
            suggestedIso = obj.optString("suggestedIso", "Auto"),
            suggestedShutter = obj.optString("suggestedShutter", "1/125s"),
            quickTip = obj.optString("quickTip", "-")
        )
    }

    suspend fun runCloudImageEdit(bitmap: Bitmap, instruction: String): Bitmap {
        val scaled = downscaleForCloud(bitmap, 1280)
        return withTimeout(IMAGE_TIMEOUT_MS) {
            val response = imageEditModel.generateContent(
                content {
                    image(scaled)
                    text(instruction)
                }
            )
            val imagePart = response.candidates.firstOrNull()
                ?.content?.parts?.filterIsInstance<ImagePart>()
                ?.firstOrNull()
            imagePart?.image ?: throw IllegalStateException("No edited image returned by Gemini image model.")
        }
    }

    private fun downscaleForCloud(bitmap: Bitmap, maxDim: Int): Bitmap {
        val maxSide = max(bitmap.width, bitmap.height)
        if (maxSide <= maxDim) return bitmap
        val scale = maxDim.toFloat() / maxSide.toFloat()
        val w = (bitmap.width * scale).roundToInt().coerceAtLeast(1)
        val h = min(maxDim, (bitmap.height * scale).roundToInt()).coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, w, h, true)
    }

    private data class Quad<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)
}
