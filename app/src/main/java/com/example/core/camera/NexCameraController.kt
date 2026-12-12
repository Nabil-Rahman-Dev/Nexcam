package com.example.core.camera

import android.Manifest
import android.annotation.SuppressLint
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.params.MeteringRectangle
import android.location.Location
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.provider.MediaStore
import android.util.Log
import androidx.annotation.OptIn
import androidx.camera.camera2.interop.Camera2CameraControl
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.CaptureRequestOptions
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.AspectRatio
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.FallbackStrategy
import androidx.camera.video.MediaStoreOutputOptions
import androidx.camera.core.DynamicRange
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.AudioStats
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.exifinterface.media.ExifInterface
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import com.example.core.capabilities.DeviceCapabilityManager
import com.example.core.imaging.ColorGradeParams
import com.example.core.imaging.NexComputationalPipeline
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

private const val TAG = "NexCameraController"
private const val ENGINE_MAX_SIDE = 2048
private const val STACK_MAX_SIDE = 1600
private const val PANO_MAX_SIDE = 1280

/** Maximum software crop applied beyond the hardware zoom range (kept honest, no fake 100x). */
private const val MAX_DIGITAL_CROP = 8f
private val LN2 = kotlin.math.ln(2f)

class NexCameraController(
    private val context: Context,
    private val capabilityManager: DeviceCapabilityManager,
    private val scope: CoroutineScope
) {
    private val _hudState = MutableStateFlow(CameraHudState())
    val hudState: StateFlow<CameraHudState> = _hudState.asStateFlow()

    private val _telemetry = MutableStateFlow(FrameTelemetry())
    val telemetry: StateFlow<FrameTelemetry> = _telemetry.asStateFlow()

    private val cameraExecutor: ExecutorService = Executors.newFixedThreadPool(2)
    private var cameraProvider: ProcessCameraProvider? = null
    private var camera: Camera? = null
    private var previewUseCase: Preview? = null
    private var imageCapture: ImageCapture? = null

    /** True while the bound ImageCapture was built for RAW (DNG) + JPEG output. */
    @Volatile
    private var rawCaptureActive = false
    private var imageAnalysis: ImageAnalysis? = null
    private var videoCapture: VideoCapture<Recorder>? = null
    private var activeRecording: Recording? = null
    private var recordingTimerJob: Job? = null
    private var lastPreviewView: PreviewView? = null
    private var lastLifecycleOwner: LifecycleOwner? = null
    private var zoomAnimJob: Job? = null
    private var zoomFollowJob: Job? = null

    /** Colour look baked into every saved photo (picture style / photographic style / LMC). */
    private val _captureLook = MutableStateFlow<ColorGradeParams?>(null)

    /** The look currently baked into photos; the viewfinder uses it for the live preview approximation. */
    val captureLookFlow: StateFlow<ColorGradeParams?> = _captureLook.asStateFlow()
    private var captureJob: Job? = null

    /** Increments after every successful photo/video so the UI can play a shutter flash. */
    private val _captureTick = MutableStateFlow(0)
    val captureTick: StateFlow<Int> = _captureTick.asStateFlow()

    /**
     * Drops references to the Activity-scoped lifecycle owner and PreviewView. The controller
     * lives in the ViewModel, so holding them would leak the Activity across rotations.
     */
    fun detachPreview(previewView: PreviewView?) {
        if (previewView == null || lastPreviewView === previewView) {
            runCatching { previewUseCase?.surfaceProvider = null }
            lastPreviewView = null
            lastLifecycleOwner = null
        }
    }

    fun bindCamera(lifecycleOwner: LifecycleOwner, previewView: PreviewView) {
        lastLifecycleOwner = lifecycleOwner
        lastPreviewView = previewView

        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            _hudState.update { it.copy(cameraError = "Camera permission not granted", isCameraBound = false) }
            return
        }

        if (lifecycleOwner.lifecycle.currentState == Lifecycle.State.DESTROYED) {
            return
        }

        val providerFuture = ProcessCameraProvider.getInstance(context)
        providerFuture.addListener({
            try {
                if (lifecycleOwner.lifecycle.currentState == Lifecycle.State.DESTROYED) {
                    return@addListener
                }
                val provider = providerFuture.get()
                cameraProvider = provider
                bindUseCases(provider, lifecycleOwner, previewView)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to obtain ProcessCameraProvider", e)
                _hudState.update { it.copy(cameraError = e.localizedMessage ?: "Camera unavailable", isCameraBound = false) }
            }
        }, ContextCompat.getMainExecutor(context))
    }

    private fun resolveAvailableSelector(provider: ProcessCameraProvider, preferFront: Boolean): CameraSelector? {
        val desired = if (preferFront) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
        if (runCatching { provider.hasCamera(desired) }.getOrDefault(false)) {
            return desired
        }
        val alternate = if (preferFront) CameraSelector.DEFAULT_BACK_CAMERA else CameraSelector.DEFAULT_FRONT_CAMERA
        if (runCatching { provider.hasCamera(alternate) }.getOrDefault(false)) {
            _hudState.update { it.copy(isFrontCamera = !preferFront) }
            return alternate
        }
        return null
    }

    private fun bindUseCases(
        provider: ProcessCameraProvider,
        lifecycleOwner: LifecycleOwner,
        previewView: PreviewView
    ) {
        if (lifecycleOwner.lifecycle.currentState == Lifecycle.State.DESTROYED) return

        try {
            val state = _hudState.value
            val selector = resolveAvailableSelector(provider, state.isFrontCamera)
            if (selector == null) {
                camera = null
                imageCapture = null
                videoCapture = null
                _hudState.update {
                    it.copy(
                        isCameraBound = false,
                        cameraError = "No camera hardware available on this device"
                    )
                }
                return
            }

            val aspectInt = when (state.aspectRatio) {
                AspectRatioOption.RATIO_16_9, AspectRatioOption.RATIO_FULL -> AspectRatio.RATIO_16_9
                else -> AspectRatio.RATIO_4_3
            }
            val resSelector = ResolutionSelector.Builder()
                .setAspectRatioStrategy(AspectRatioStrategy(aspectInt, AspectRatioStrategy.FALLBACK_RULE_AUTO))
                .build()

            val preview = Preview.Builder()
                .setResolutionSelector(resSelector)
                .build()
                .also { it.surfaceProvider = previewView.surfaceProvider }

            val imgAnalysis = if (!cameraExecutor.isShutdown) {
                ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()
                    .also { analysis ->
                        analysis.setAnalyzer(cameraExecutor, FrameTelemetryAnalyzer { frame ->
                            _telemetry.value = frame
                        })
                    }
            } else null

            provider.unbindAll()

            if (state.captureTab == CaptureTab.PHOTO) {
                val captureMode = if (state.hdrComputationalEnabled || state.cameraStyle != CameraStyle.NEX) {
                    ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY
                } else {
                    ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY
                }
                // Real RAW: only when the user asked for it AND CameraX reports RAW+JPEG support for this camera.
                val rawSupported = state.rawPlusJpeg && runCatching {
                    ImageCapture.getImageCaptureCapabilities(provider.getCameraInfo(selector))
                        .supportedOutputFormats
                        .contains(ImageCapture.OUTPUT_FORMAT_RAW_JPEG)
                }.getOrDefault(false)
                // Photo size: the user's choice only affects ImageCapture; the preview keeps its own selector.
                val captureResSelector = when (state.photoResolution) {
                    PhotoResolution.AUTO -> resSelector
                    PhotoResolution.MAX -> ResolutionSelector.Builder()
                        .setAspectRatioStrategy(AspectRatioStrategy(aspectInt, AspectRatioStrategy.FALLBACK_RULE_AUTO))
                        .setResolutionStrategy(ResolutionStrategy.HIGHEST_AVAILABLE_STRATEGY)
                        .build()
                    else -> {
                        val longSide = maxOf(state.photoResolution.width, state.photoResolution.height)
                        val shortSide = minOf(state.photoResolution.width, state.photoResolution.height)
                        val target = if (aspectInt == AspectRatio.RATIO_16_9) {
                            android.util.Size(longSide, (longSide * 9f / 16f).toInt())
                        } else {
                            android.util.Size(longSide, shortSide)
                        }
                        ResolutionSelector.Builder()
                            .setAspectRatioStrategy(AspectRatioStrategy(aspectInt, AspectRatioStrategy.FALLBACK_RULE_AUTO))
                            .setResolutionStrategy(
                                ResolutionStrategy(target, ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER)
                            )
                            .build()
                    }
                }
                val captureBuilder = ImageCapture.Builder()
                    .setCaptureMode(captureMode)
                    .setResolutionSelector(captureResSelector)
                    .setFlashMode(toCameraXFlash(state.flash))
                if (rawSupported) {
                    captureBuilder.setOutputFormat(ImageCapture.OUTPUT_FORMAT_RAW_JPEG)
                }
                val imgCapture = captureBuilder.build()
                rawCaptureActive = rawSupported

                val bound = try {
                    if (imgAnalysis != null) {
                        provider.bindToLifecycle(lifecycleOwner, selector, preview, imgCapture, imgAnalysis)
                    } else {
                        provider.bindToLifecycle(lifecycleOwner, selector, preview, imgCapture)
                    }
                } catch (surfaceEx: Exception) {
                    Log.w(TAG, "Full photo use case group failed, retrying without ImageAnalysis", surfaceEx)
                    provider.unbindAll()
                    try {
                        provider.bindToLifecycle(lifecycleOwner, selector, preview, imgCapture)
                    } catch (fallbackEx: Exception) {
                        Log.w(TAG, "Retrying default Preview + ImageCapture", fallbackEx)
                        provider.unbindAll()
                        val basicPreview = Preview.Builder().build().also { it.surfaceProvider = previewView.surfaceProvider }
                        val basicCapture = ImageCapture.Builder().setFlashMode(toCameraXFlash(state.flash)).build()
                        rawCaptureActive = false
                        previewUseCase = basicPreview
                        imageCapture = basicCapture
                        videoCapture = null
                        imageAnalysis = null
                        camera = provider.bindToLifecycle(lifecycleOwner, selector, basicPreview, basicCapture)
                        syncCapabilitiesWithBoundCamera()
                        applyCurrentProAndTorch()
                        _hudState.update { it.copy(isCameraBound = true, cameraError = null) }
                        return
                    }
                }
                camera = bound
                imageCapture = imgCapture
                videoCapture = null
                previewUseCase = preview
                imageAnalysis = imgAnalysis
            } else {
                val quality = toCameraXQuality(state.selectedVideoQuality)
                val recorderBuilder = Recorder.Builder()
                    .setQualitySelector(
                        QualitySelector.from(quality, FallbackStrategy.higherQualityOrLowerThan(Quality.SD))
                    )
                if (state.videoBitrate.bps > 0) {
                    recorderBuilder.setTargetVideoEncodingBitRate(state.videoBitrate.bps)
                }
                val recorder = recorderBuilder.build()
                val vidBuilder = VideoCapture.Builder(recorder)
                    .setVideoStabilizationEnabled(state.videoStabilizationEnabled)
                val wantedFps = NexVideoOptions.effectiveFps(state.videoFps, state.videoSpecial, state.supportedVideoFps)
                if (wantedFps > 0) {
                    // Only a target: the device picks the closest range it really supports.
                    vidBuilder.setTargetFrameRate(android.util.Range(wantedFps, wantedFps))
                }
                if (state.videoHdr && state.videoHdrSupported) {
                    vidBuilder.setDynamicRange(DynamicRange.HLG_10_BIT)
                }
                val vidCapture = vidBuilder.build()

                val bound = try {
                    if (imgAnalysis != null) {
                        provider.bindToLifecycle(lifecycleOwner, selector, preview, vidCapture, imgAnalysis)
                    } else {
                        provider.bindToLifecycle(lifecycleOwner, selector, preview, vidCapture)
                    }
                } catch (videoGroupEx: Exception) {
                    Log.w(TAG, "Video+Analysis group unsupported, falling back to Preview+VideoCapture", videoGroupEx)
                    provider.unbindAll()
                    try {
                        provider.bindToLifecycle(lifecycleOwner, selector, preview, vidCapture)
                    } catch (fallbackEx: Exception) {
                        Log.w(TAG, "Retrying basic Preview + SD VideoCapture", fallbackEx)
                        provider.unbindAll()
                        val basicPreview = Preview.Builder().build().also { it.surfaceProvider = previewView.surfaceProvider }
                        val sdRecorder = Recorder.Builder()
                            .setQualitySelector(QualitySelector.from(Quality.SD, FallbackStrategy.lowerQualityOrHigherThan(Quality.SD)))
                            .build()
                        val sdVidCapture = VideoCapture.withOutput(sdRecorder)
                        _hudState.update { it.copy(videoHdr = false) }
                        previewUseCase = basicPreview
                        videoCapture = sdVidCapture
                        imageCapture = null
                        imageAnalysis = null
                        camera = provider.bindToLifecycle(lifecycleOwner, selector, basicPreview, sdVidCapture)
                        syncCapabilitiesWithBoundCamera()
                        applyCurrentProAndTorch()
                        _hudState.update { it.copy(isCameraBound = true, cameraError = null) }
                        return
                    }
                }
                camera = bound
                videoCapture = vidCapture
                imageCapture = null
                previewUseCase = preview
                imageAnalysis = imgAnalysis
            }

            syncCapabilitiesWithBoundCamera()
            applyCurrentProAndTorch()
            _hudState.update { it.copy(isCameraBound = true, cameraError = null) }
        } catch (e: Exception) {
            Log.e(TAG, "Camera binding failed", e)
            camera = null
            imageCapture = null
            videoCapture = null
            _hudState.update {
                it.copy(
                    isCameraBound = false,
                    cameraError = e.localizedMessage ?: "Unable to initialize camera preview"
                )
            }
        }
    }

    private fun syncCapabilitiesWithBoundCamera() {
        val cam = camera ?: return
        val zoom = runCatching { cam.cameraInfo.zoomState.value }.getOrNull()
        val minZoom = (zoom?.minZoomRatio ?: 1.0f).takeIf { it.isFinite() && it > 0f } ?: 1.0f
        val maxZoom = (zoom?.maxZoomRatio ?: 8.0f).takeIf { it.isFinite() }?.coerceAtLeast(minZoom) ?: minZoom

        val camInfo = if (_hudState.value.isFrontCamera) {
            capabilityManager.report.value.primaryFrontCamera
        } else {
            capabilityManager.report.value.primaryBackCamera
        }

        val stops = buildList {
            if (minZoom < 0.85f) {
                add(LensStop("${String.format(Locale.US, "%.1f", minZoom)}x", minZoom, ZoomStageType.OPTICAL))
            }
            add(LensStop("1x", 1.0f.coerceIn(minZoom, maxZoom), ZoomStageType.OPTICAL))
            if (maxZoom >= 2.0f) {
                val twoXStage = if ((camInfo?.physicalCameraIds?.size ?: 0) > 1) ZoomStageType.OPTICAL else ZoomStageType.SENSOR_CROP
                add(LensStop("2x", 2.0f, twoXStage))
            }
            if (maxZoom >= 5.0f) {
                add(LensStop("5x", 5.0f, ZoomStageType.HYBRID))
            }
            if (maxZoom >= 10.0f) {
                add(LensStop("10x", 10.0f, ZoomStageType.DIGITAL))
            }
        }

        val supportedQualities = try {
            val rawQualities = QualitySelector.getSupportedQualities(cam.cameraInfo)
            buildList {
                if (Quality.UHD in rawQualities) add(VideoQualityOption.UHD_4K)
                if (Quality.FHD in rawQualities) add(VideoQualityOption.FHD_1080)
                if (Quality.HD in rawQualities) add(VideoQualityOption.HD_720)
                if (Quality.SD in rawQualities) add(VideoQualityOption.SD_480)
            }.ifEmpty { listOf(VideoQualityOption.HD_720) }
        } catch (_: Exception) {
            listOf(VideoQualityOption.FHD_1080, VideoQualityOption.HD_720)
        }

        val fpsRanges = runCatching {
            cam.cameraInfo.supportedFrameRateRanges.map { it.lower to it.upper }
        }.getOrDefault(emptyList())
        val supportedFps = NexVideoOptions.supportedFps(fpsRanges)
        val hdrOk = runCatching {
            Recorder.getVideoCapabilities(cam.cameraInfo).supportedDynamicRanges.any { it == DynamicRange.HLG_10_BIT }
        }.getOrDefault(false)

        val uiMax = (maxZoom * MAX_DIGITAL_CROP).coerceIn(maxZoom, 100f).coerceAtLeast(minZoom + 1f)
        _hudState.update { cur ->
            val clampedQuality = if (cur.selectedVideoQuality in supportedQualities) {
                cur.selectedVideoQuality
            } else {
                supportedQualities.first()
            }
            cur.copy(
                hardwareMinZoom = minZoom,
                hardwareMaxZoom = maxZoom,
                uiMaxZoom = uiMax,
                availableLensStops = stops,
                supportedVideoQualities = supportedQualities,
                supportedVideoFps = supportedFps,
                videoFps = if (cur.videoFps in supportedFps) cur.videoFps else VideoFps.AUTO,
                videoHdrSupported = hdrOk,
                videoHdr = cur.videoHdr && hdrOk,
                selectedVideoQuality = clampedQuality,
                zoomRatio = cur.zoomRatio.coerceIn(minZoom, uiMax),
                zoomTargetRatio = cur.zoomRatio.coerceIn(minZoom, uiMax)
            )
        }
        // A fresh bind resets the camera to 1x; restore what the HUD says the user chose.
        val restoredHw = _hudState.value.zoomRatio.coerceIn(minZoom, maxZoom)
        runCatching { cam.cameraControl.setZoomRatio(restoredHw) }
    }

    fun rebindIfReady() {
        val provider = cameraProvider ?: return
        val owner = lastLifecycleOwner ?: return
        val pv = lastPreviewView ?: return
        bindUseCases(provider, owner, pv)
    }

    fun setCaptureTab(tab: CaptureTab) {
        if (_hudState.value.isRecordingVideo) return
        _hudState.update { it.copy(captureTab = tab) }
        rebindIfReady()
    }

    fun toggleFrontBack() {
        if (_hudState.value.isRecordingVideo) return
        _hudState.update { it.copy(isFrontCamera = !it.isFrontCamera, zoomRatio = 1.0f) }
        rebindIfReady()
    }

    fun cycleFlash() {
        val next = when (_hudState.value.flash) {
            FlashSetting.OFF -> FlashSetting.AUTO
            FlashSetting.AUTO -> FlashSetting.ON
            FlashSetting.ON -> FlashSetting.TORCH
            FlashSetting.TORCH -> FlashSetting.OFF
        }
        _hudState.update { it.copy(flash = next) }
        runCatching { imageCapture?.flashMode = toCameraXFlash(next) }
        if (camera?.cameraInfo?.hasFlashUnit() == true) {
            runCatching { camera?.cameraControl?.enableTorch(next == FlashSetting.TORCH) }
        }
    }

    fun setTimer(seconds: Int) {
        _hudState.update { it.copy(timerSeconds = seconds) }
    }

    fun setAspectRatio(ratio: AspectRatioOption) {
        _hudState.update { it.copy(aspectRatio = ratio) }
        rebindIfReady()
    }

    fun cycleGridOverlay() {
        val entries = GridOverlayType.entries
        val next = entries[(_hudState.value.gridOverlay.ordinal + 1) % entries.size]
        _hudState.update { it.copy(gridOverlay = next) }
    }

    fun toggleProDrawer() {
        _hudState.update { it.copy(showProDrawer = !it.showProDrawer) }
    }

    fun toggleHistogram() {
        _hudState.update { it.copy(showHistogram = !it.showHistogram) }
    }

    fun toggleHorizonLevel() {
        _hudState.update { it.copy(showHorizonLevel = !it.showHorizonLevel) }
    }

    fun toggleZebraClipping() {
        _hudState.update { it.copy(showZebraClipping = !it.showZebraClipping) }
    }

    fun toggleFocusPeaking() {
        _hudState.update { it.copy(showFocusPeaking = !it.showFocusPeaking) }
    }

    fun toggleHdrComputational() {
        _hudState.update { it.copy(hdrComputationalEnabled = !it.hdrComputationalEnabled) }
        rebindIfReady()
    }

    // ---------------------------------------------------------------- creative capture engines

    @Volatile private var engineRunning = false
    @Volatile private var engineStop = false
    private var pendingDouble: NexCaptureEngines.Raster? = null

    fun setCaptureEngine(engine: CaptureEngine) {
        if (engineRunning) return
        pendingDouble = null
        _hudState.update { it.copy(captureEngine = engine, engineHint = null) }
    }

    fun setEngineFrames(n: Int) { _hudState.update { it.copy(engineFrames = n.coerceIn(2, 60)) } }

    fun setEngineIntervalSec(s: Int) { _hudState.update { it.copy(engineIntervalSec = s.coerceIn(0, 60)) } }

    private suspend fun performEngine(imgCap: ImageCapture, state: CameraHudState, onSaved: (Uri, String) -> Unit) {
        engineStop = false
        engineRunning = true
        _hudState.update { it.copy(engineActive = true) }
        try {
            when (state.captureEngine) {
                CaptureEngine.INTERVAL -> runInterval(imgCap, state, onSaved)
                CaptureEngine.LONG_EXPOSURE ->
                    runAccumulate(imgCap, state, onSaved, NexCaptureEngines.AccumulateMode.AVERAGE, "longexp", "Long exposure")
                CaptureEngine.LIGHT_PAINTING ->
                    runAccumulate(imgCap, state, onSaved, NexCaptureEngines.AccumulateMode.LIGHTEN, "lightpaint", "Light painting")
                CaptureEngine.STAR_TRAIL ->
                    runAccumulate(imgCap, state, onSaved, NexCaptureEngines.AccumulateMode.LIGHTEN, "startrail", "Star trails")
                CaptureEngine.DOUBLE_EXPOSURE -> runDoubleExposure(imgCap, state, onSaved)
                CaptureEngine.FOCUS_BRACKET -> runFocusSeries(imgCap, state, onSaved, stack = false)
                CaptureEngine.FOCUS_STACK -> runFocusSeries(imgCap, state, onSaved, stack = true)
                CaptureEngine.PANORAMA -> runPanorama(imgCap, state, onSaved)
                CaptureEngine.OFF -> Unit
            }
        } finally {
            engineRunning = false
            engineStop = false
            _hudState.update { it.copy(engineActive = false) }
        }
    }

    /** Waits up to [seconds], waking early when the user asks to stop. */
    private suspend fun engineWait(seconds: Int) {
        var left = seconds * 10
        while (left > 0 && !engineStop) {
            delay(100L)
            left--
        }
    }

    private suspend fun finishEngineBitmap(
        bmp: Bitmap, suffix: String, label: String, state: CameraHudState, onSaved: (Uri, String) -> Unit
    ) {
        val graded = applyCaptureLook(bmp)
        val w = graded.width
        val h = graded.height
        val uri = saveBitmapToMediaStore(graded, suffix, label, state.zoomRatio, state.geotagEnabled)
        if (!graded.isRecycled) graded.recycle()
        if (uri != null) {
            val summary = "$label · ${w}×${h}"
            _hudState.update { it.copy(lastCapturedUri = uri.toString(), lastCapturedInfo = summary) }
            _captureTick.update { it + 1 }
            onSaved(uri, summary)
        } else {
            _hudState.update { it.copy(cameraError = "Could not save photo. Check free storage.") }
        }
    }

    private suspend fun runInterval(imgCap: ImageCapture, state: CameraHudState, onSaved: (Uri, String) -> Unit) {
        val total = state.engineFrames
        val mirror = state.isFrontCamera && state.selfieMirror
        for (i in 1..total) {
            if (engineStop) break
            _hudState.update { it.copy(processingStatusMessage = "Interval $i/$total · tap shutter to stop") }
            val frame = captureBitmapFromCamera(imgCap, mirror) ?: run {
                _hudState.update { it.copy(cameraError = "Interval stopped: a frame could not be captured") }
                return
            }
            finishEngineBitmap(frame, "interval_" + i.toString().padStart(3, '0'), "Interval $i/$total", state, onSaved)
            if (i < total) engineWait(state.engineIntervalSec)
        }
    }

    private suspend fun runAccumulate(
        imgCap: ImageCapture, state: CameraHudState, onSaved: (Uri, String) -> Unit,
        mode: NexCaptureEngines.AccumulateMode, suffix: String, label: String
    ) {
        val total = state.engineFrames
        val mirror = state.isFrontCamera && state.selfieMirror
        var acc: NexCaptureEngines.Accumulator? = null
        for (i in 1..total) {
            if (engineStop) break
            _hudState.update { it.copy(processingStatusMessage = "$label $i/$total · tap shutter to finish") }
            val frame = captureBitmapFromCamera(imgCap, mirror) ?: break
            val raster = withContext(Dispatchers.Default) { NexCaptureEngines.toRaster(frame, ENGINE_MAX_SIDE) }
            frame.recycle()
            val a = acc ?: NexCaptureEngines.Accumulator(raster.width, raster.height, mode).also { acc = it }
            if (raster.width == a.width && raster.height == a.height) {
                withContext(Dispatchers.Default) { a.add(raster) }
            }
            if (i < total) engineWait(state.engineIntervalSec)
        }
        val a = acc
        if (a == null || a.count == 0) {
            _hudState.update { it.copy(cameraError = "$label needs at least one captured frame") }
            return
        }
        _hudState.update { it.copy(processingStatusMessage = "Combining ${a.count} frames…") }
        val bmp = withContext(Dispatchers.Default) { NexCaptureEngines.toBitmap(a.build()) }
        finishEngineBitmap(bmp, suffix, "$label (${a.count}F)", state, onSaved)
    }

    private suspend fun runDoubleExposure(imgCap: ImageCapture, state: CameraHudState, onSaved: (Uri, String) -> Unit) {
        val frame = captureBitmapFromCamera(imgCap, state.isFrontCamera && state.selfieMirror) ?: run {
            _hudState.update { it.copy(cameraError = "Unable to capture the frame") }
            return
        }
        val raster = withContext(Dispatchers.Default) { NexCaptureEngines.toRaster(frame, ENGINE_MAX_SIDE) }
        frame.recycle()
        val first = pendingDouble
        if (first == null) {
            pendingDouble = raster
            _hudState.update { it.copy(engineHint = "Frame 1 captured. Frame the second subject, then tap the shutter.") }
            return
        }
        pendingDouble = null
        _hudState.update { it.copy(engineHint = null) }
        if (first.width != raster.width || first.height != raster.height) {
            _hudState.update { it.copy(cameraError = "The phone orientation changed between the two shots. Start again.") }
            return
        }
        val bmp = withContext(Dispatchers.Default) { NexCaptureEngines.toBitmap(NexCaptureEngines.screenBlend(first, raster)) }
        finishEngineBitmap(bmp, "double", "Double exposure", state, onSaved)
    }

    private suspend fun runFocusSeries(
        imgCap: ImageCapture, state: CameraHudState, onSaved: (Uri, String) -> Unit, stack: Boolean
    ) {
        val camHw = if (state.isFrontCamera) capabilityManager.report.value.primaryFrontCamera
        else capabilityManager.report.value.primaryBackCamera
        val maxDiopters = camHw?.minFocusDistanceDiopters ?: 0f
        if (maxDiopters <= 0f) {
            _hudState.update { it.copy(cameraError = "This camera does not expose manual focus distance, so focus bracketing is unavailable") }
            return
        }
        val total = state.engineFrames.coerceIn(3, 8)
        val mirror = state.isFrontCamera && state.selfieMirror
        val before = state.proSettings
        val rasters = ArrayList<NexCaptureEngines.Raster>()
        try {
            for (i in 0 until total) {
                if (engineStop) break
                _hudState.update { it.copy(processingStatusMessage = "Focus ${i + 1}/$total · tap shutter to finish") }
                val d = maxDiopters * i / (total - 1).coerceAtLeast(1)
                updateProSettings { it.copy(manualFocusEnabled = true, focusDistance = d) }
                delay(600L) // let the lens reach the new distance
                val frame = captureBitmapFromCamera(imgCap, mirror) ?: break
                if (stack) {
                    rasters += withContext(Dispatchers.Default) { NexCaptureEngines.toRaster(frame, STACK_MAX_SIDE) }
                    frame.recycle()
                } else {
                    finishEngineBitmap(frame, "focus_" + (i + 1), "Focus ${i + 1}/$total", state, onSaved)
                }
            }
        } finally {
            updateProSettings { it.copy(manualFocusEnabled = before.manualFocusEnabled, focusDistance = before.focusDistance) }
        }
        if (stack) {
            if (rasters.size < 2) {
                _hudState.update { it.copy(cameraError = "Focus stacking needs at least two frames") }
                return
            }
            _hudState.update { it.copy(processingStatusMessage = "Stacking ${rasters.size} frames…") }
            val merged = withContext(Dispatchers.Default) { NexCaptureEngines.focusStack(rasters) }
            if (merged == null) {
                _hudState.update { it.copy(cameraError = "Focus stacking failed") }
                return
            }
            val bmp = withContext(Dispatchers.Default) { NexCaptureEngines.toBitmap(merged) }
            finishEngineBitmap(bmp, "focusstack", "Focus stack (${rasters.size}F)", state, onSaved)
        }
    }

    private suspend fun runPanorama(imgCap: ImageCapture, state: CameraHudState, onSaved: (Uri, String) -> Unit) {
        val total = state.engineFrames.coerceIn(4, 12)
        val mirror = state.isFrontCamera && state.selfieMirror
        val rasters = ArrayList<NexCaptureEngines.Raster>()
        for (i in 1..total) {
            if (engineStop) break
            _hudState.update { it.copy(processingStatusMessage = "Panorama $i/$total · pan slowly, tap to finish") }
            val frame = captureBitmapFromCamera(imgCap, mirror) ?: break
            val r = withContext(Dispatchers.Default) { NexCaptureEngines.toRaster(frame, PANO_MAX_SIDE) }
            frame.recycle()
            if (rasters.isEmpty() || (rasters[0].width == r.width && rasters[0].height == r.height)) rasters += r
        }
        _hudState.update { it.copy(processingStatusMessage = "Stitching ${rasters.size} frames…") }
        val stitched = withContext(Dispatchers.Default) { NexCaptureEngines.stitchStrips(rasters) }
        if (stitched == null) {
            _hudState.update { it.copy(cameraError = "Could not stitch. Pan slowly and steadily in one direction, with the frames overlapping.") }
            return
        }
        val bmp = withContext(Dispatchers.Default) { NexCaptureEngines.toBitmap(stitched) }
        finishEngineBitmap(bmp, "pano", "Panorama (${rasters.size}F)", state, onSaved)
    }

    fun toggleFalseColor() { _hudState.update { it.copy(showFalseColor = !it.showFalseColor) } }

    fun toggleRgbHistogram() { _hudState.update { it.copy(showRgbHistogram = !it.showRgbHistogram) } }

    fun setPhotoResolution(res: PhotoResolution) {
        if (_hudState.value.photoResolution == res) return
        _hudState.update { it.copy(photoResolution = res) }
        rebindIfReady()
    }

    fun setPhotoFormat(format: PhotoFormat) {
        if (format == PhotoFormat.HEIF && !NexHeifWriter.isSupported()) {
            _hudState.update { it.copy(cameraError = "HEIF needs Android 9+ and a hardware HEIC encoder; saving JPEG instead") }
            return
        }
        _hudState.update { it.copy(photoFormat = format) }
    }

    /**
     * Focus lock. Re-uses the last tapped point (or the centre) and disables CameraX's auto-cancel so
     * the lens stays where it is until the lock is released.
     */
    fun toggleAfLock(previewView: PreviewView?) {
        val cam = camera ?: return
        val locking = !_hudState.value.afLocked
        runCatching {
            if (locking) {
                val pv = previewView ?: return@runCatching
                if (pv.width <= 0 || pv.height <= 0) return@runCatching
                val s = _hudState.value
                val point = pv.meteringPointFactory.createPoint(s.focusX * pv.width, s.focusY * pv.height)
                val action = FocusMeteringAction.Builder(point, FocusMeteringAction.FLAG_AF)
                    .disableAutoCancel()
                    .build()
                cam.cameraControl.startFocusAndMetering(action)
            } else {
                cam.cameraControl.cancelFocusAndMetering()
            }
        }
        _hudState.update { it.copy(afLocked = locking) }
    }

    fun toggleAwbLock() {
        updateProSettings { it.copy(awbLocked = !it.awbLocked) }
    }

    fun toggleRawPlusJpeg() {
        val supportsRaw = capabilityManager.report.value.anySupportsRaw
        if (!supportsRaw) {
            _hudState.update { it.copy(cameraError = "RAW/DNG capture is not exposed by this device's Camera2 hardware") }
            return
        }
        _hudState.update { it.copy(rawPlusJpeg = !it.rawPlusJpeg) }
        rebindIfReady()
    }

    fun setVideoQuality(quality: VideoQualityOption) {
        if (_hudState.value.isRecordingVideo) return
        _hudState.update { it.copy(selectedVideoQuality = quality) }
        rebindIfReady()
    }

    fun toggleVideoStabilization() {
        if (_hudState.value.isRecordingVideo) return
        _hudState.update { it.copy(videoStabilizationEnabled = !it.videoStabilizationEnabled) }
        rebindIfReady()
    }

    fun toggleVideoAudio() {
        _hudState.update { it.copy(videoAudioEnabled = !it.videoAudioEnabled) }
    }

    fun setVideoFps(fps: VideoFps) {
        if (_hudState.value.isRecordingVideo) return
        _hudState.update { it.copy(videoFps = fps) }
        rebindIfReady()
    }

    fun setVideoBitrate(bitrate: VideoBitrate) {
        if (_hudState.value.isRecordingVideo) return
        _hudState.update { it.copy(videoBitrate = bitrate) }
        rebindIfReady()
    }

    fun setVideoSpecial(special: VideoSpecial) {
        if (_hudState.value.isRecordingVideo) return
        _hudState.update { it.copy(videoSpecial = special) }
        rebindIfReady()
    }

    fun toggleVideoHdr() {
        if (_hudState.value.isRecordingVideo || !_hudState.value.videoHdrSupported) return
        _hudState.update { it.copy(videoHdr = !it.videoHdr) }
        rebindIfReady()
    }

    /** Names the microphone Android will use. Routing itself is decided by the system. */
    fun refreshMicSource() {
        val label = runCatching {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as android.media.AudioManager
            val inputs = am.getDevices(android.media.AudioManager.GET_DEVICES_INPUTS)
            val external = inputs.firstOrNull {
                it.type == android.media.AudioDeviceInfo.TYPE_USB_DEVICE ||
                    it.type == android.media.AudioDeviceInfo.TYPE_USB_HEADSET ||
                    it.type == android.media.AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                    it.type == android.media.AudioDeviceInfo.TYPE_BLUETOOTH_SCO
            }
            if (external != null) "External: " + (external.productName?.toString()?.takeIf { it.isNotBlank() } ?: "mic") else "Phone microphone"
        }.getOrDefault("Phone microphone")
        _hudState.update { it.copy(micSource = label) }
    }

    /**
     * Saves the current viewfinder frame as a still while a video keeps recording. It is a
     * preview-resolution grab, not a full-sensor photo, and it does not carry the colour look.
     */
    fun takeVideoSnapshot(onSaved: (Uri, String) -> Unit = { _, _ -> }) {
        val pv = lastPreviewView ?: return
        val st = _hudState.value
        if (!st.isRecordingVideo || st.snapshotBusy) return
        val bmp = runCatching { pv.bitmap }.getOrNull() ?: run {
            _hudState.update { it.copy(cameraError = "Snapshot unavailable on this preview") }
            return
        }
        _hudState.update { it.copy(snapshotBusy = true) }
        scope.launch {
            val uri = runCatching {
                saveBitmapToMediaStore(bmp, "VSNAP", "Video snapshot", _hudState.value.zoomRatio, false)
            }.getOrNull()
            _hudState.update { it.copy(snapshotBusy = false) }
            if (uri != null) {
                _hudState.update { it.copy(lastCapturedUri = uri.toString(), lastCapturedInfo = "Video snapshot saved") }
                _captureTick.update { it + 1 }
                onSaved(uri, "Video snapshot saved")
            }
        }
    }

    fun setActiveMode(modeId: String, modeName: String, proPreset: ProCameraSettings? = null) {
        _hudState.update {
            it.copy(
                activeModeId = modeId,
                activeModeName = modeName,
                proSettings = proPreset ?: it.proSettings
            )
        }
        applyCurrentProAndTorch()
    }

    /**
     * Direct (gesture / slider) zoom. With smooth zoom on, the request becomes a *target* that the
     * zoom glides towards at a limited, eased speed (slow-motion zoom). Otherwise it is immediate.
     */
    fun setZoomRatio(requestedZoom: Float) {
        if (!requestedZoom.isFinite() || requestedZoom <= 0f) return
        if (_hudState.value.smoothZoomEnabled) {
            glideZoomTo(requestedZoom)
            return
        }
        zoomFollowJob?.cancel()
        zoomAnimJob?.cancel()
        applyZoom(requestedZoom)
    }

    /** Pinch gesture: scales the *target* zoom so a gliding zoom does not fight the fingers. */
    fun pinchZoom(scale: Float) {
        if (!scale.isFinite() || scale <= 0f) return
        val s = _hudState.value
        val base = if (s.smoothZoomEnabled) s.zoomTargetRatio else s.zoomRatio
        setZoomRatio(base * scale)
    }

    /** Smooth geometric zoom transition used by the lens-stop buttons. */
    fun animateZoomTo(target: Float, durationMs: Long = 260L) {
        if (!target.isFinite() || target <= 0f) return
        if (_hudState.value.smoothZoomEnabled) {
            glideZoomTo(target)
            return
        }
        zoomFollowJob?.cancel()
        zoomAnimJob?.cancel()
        val start = _hudState.value.zoomRatio.takeIf { it.isFinite() && it > 0f } ?: 1f
        if (kotlin.math.abs(target - start) < 0.02f) {
            applyZoom(target)
            return
        }
        zoomAnimJob = scope.launch {
            val steps = 14
            val ratio = (target / start).toDouble()
            for (i in 1..steps) {
                val t = i / steps.toFloat()
                val eased = 1f - (1f - t) * (1f - t) * (1f - t)
                applyZoom(start * Math.pow(ratio, eased.toDouble()).toFloat())
                delay(durationMs / steps)
            }
            applyZoom(target)
        }
    }

    /**
     * Cinematic zoom: velocity (octaves/second) is capped by the chosen speed and changes with a
     * limited acceleration, so the zoom eases in, cruises, and eases out without overshoot.
     */
    private fun glideZoomTo(requested: Float) {
        val state = _hudState.value
        val minZ = state.hardwareMinZoom.takeIf { it.isFinite() && it > 0f } ?: 1f
        val target = requested.coerceIn(minZ, state.uiMaxZoom.coerceAtLeast(minZ + 1f))
        zoomAnimJob?.cancel()
        _hudState.update { it.copy(zoomTargetRatio = target) }
        if (zoomFollowJob?.isActive == true) return

        zoomFollowJob = scope.launch {
            var velocity = 0f // octaves per second, signed
            var last = SystemClock.uptimeMillis()
            while (isActive) {
                delay(16L)
                val now = SystemClock.uptimeMillis()
                val dt = ((now - last) / 1000f).coerceIn(0.001f, 0.1f)
                last = now

                val s = _hudState.value
                val cur = s.zoomRatio.takeIf { it.isFinite() && it > 0f } ?: 1f
                val goal = s.zoomTargetRatio
                val diffOct = kotlin.math.ln(goal / cur) / LN2
                if (kotlin.math.abs(diffOct) < 0.004f) {
                    applyZoom(goal)
                    break
                }
                val maxSpeed = s.smoothZoomSpeed.octavesPerSec
                val desired = (diffOct * 2.2f).coerceIn(-maxSpeed, maxSpeed)
                val maxDelta = maxSpeed * 3f * dt
                velocity += (desired - velocity).coerceIn(-maxDelta, maxDelta)

                val stepOct = velocity * dt
                // Never step past the target.
                val boundedStep = if (kotlin.math.abs(stepOct) >= kotlin.math.abs(diffOct)) diffOct else stepOct
                applyZoom(cur * Math.pow(2.0, boundedStep.toDouble()).toFloat())
                if (boundedStep == diffOct) {
                    applyZoom(goal)
                    break
                }
            }
        }
    }

    fun setSmoothZoomEnabled(enabled: Boolean) {
        if (!enabled) {
            zoomFollowJob?.cancel()
            val z = _hudState.value.zoomRatio
            _hudState.update { it.copy(smoothZoomEnabled = false, zoomTargetRatio = z) }
        } else {
            _hudState.update { it.copy(smoothZoomEnabled = true) }
        }
    }

    fun setSmoothZoomSpeed(speed: SmoothZoomSpeed) {
        _hudState.update { it.copy(smoothZoomSpeed = speed) }
    }

    private fun applyZoom(requestedZoom: Float) {
        if (!requestedZoom.isFinite()) return
        val state = _hudState.value
        val minZ = state.hardwareMinZoom.takeIf { it.isFinite() && it > 0f } ?: 1.0f
        val maxZ = state.hardwareMaxZoom.takeIf { it.isFinite() }?.coerceAtLeast(minZ) ?: minZ
        val clampedTotal = requestedZoom.coerceIn(minZ, state.uiMaxZoom.coerceAtLeast(minZ + 1f))
        val hardwareZoom = clampedTotal.coerceIn(minZ, maxZ)
        runCatching { camera?.cameraControl?.setZoomRatio(hardwareZoom) }

        val stage = when {
            clampedTotal <= 1.05f -> ZoomStageType.OPTICAL
            clampedTotal <= 2.2f && maxZ >= 2.0f -> ZoomStageType.SENSOR_CROP
            clampedTotal <= maxZ * 0.65f -> ZoomStageType.HYBRID
            clampedTotal <= maxZ -> ZoomStageType.DIGITAL
            else -> ZoomStageType.AI_ENHANCED
        }

        val gliding = zoomFollowJob?.isActive == true
        _hudState.update {
            it.copy(
                zoomRatio = clampedTotal,
                zoomTargetRatio = if (gliding) it.zoomTargetRatio else clampedTotal,
                zoomStageLabel = stage
            )
        }
    }

    fun tapToFocus(x: Float, y: Float, previewView: PreviewView) {
        val cam = camera ?: return
        if (previewView.width <= 0 || previewView.height <= 0) return
        runCatching {
            _hudState.update {
                it.copy(
                    focusX = (x / previewView.width).coerceIn(0f, 1f),
                    focusY = (y / previewView.height).coerceIn(0f, 1f)
                )
            }
            val factory = previewView.meteringPointFactory
            val point = factory.createPoint(x, y)
            val action = FocusMeteringAction.Builder(point, FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE)
                .setAutoCancelDuration(4, TimeUnit.SECONDS)
                .build()
            cam.cameraControl.startFocusAndMetering(action)
        }
    }

    fun updateProSettings(transform: (ProCameraSettings) -> ProCameraSettings) {
        _hudState.update { it.copy(proSettings = transform(it.proSettings)) }
        applyCurrentProAndTorch()
    }

    @OptIn(ExperimentalCamera2Interop::class)
    private fun applyCurrentProAndTorch() {
        val cam = camera ?: return
        val state = _hudState.value
        if (cam.cameraInfo.hasFlashUnit()) {
            runCatching { cam.cameraControl.enableTorch(state.flash == FlashSetting.TORCH) }
        }

        val expState = cam.cameraInfo.exposureState
        if (expState.isExposureCompensationSupported) {
            val evRange = expState.exposureCompensationRange
            if (evRange.lower <= evRange.upper) {
                val evIndex = state.proSettings.exposureCompensationIndex.coerceIn(evRange.lower, evRange.upper)
                runCatching { cam.cameraControl.setExposureCompensationIndex(evIndex) }
            }
        }

        val camHw = if (state.isFrontCamera) {
            capabilityManager.report.value.primaryFrontCamera
        } else {
            capabilityManager.report.value.primaryBackCamera
        }

        try {
            val c2 = Camera2CameraControl.from(cam.cameraControl)
            val builder = CaptureRequestOptions.Builder()
            // Only override what the user actually changed. Forcing AE/AF modes on every request
            // fights CameraX's own flash, tap-to-focus and video AF handling.
            if (state.proSettings.whiteBalance != WhiteBalancePreset.AUTO) {
                builder.setCaptureRequestOption(CaptureRequest.CONTROL_AWB_MODE, state.proSettings.whiteBalance.awbMode)
            }
            if (state.proSettings.aeLocked) {
                builder.setCaptureRequestOption(CaptureRequest.CONTROL_AE_LOCK, true)
            }
            if (state.proSettings.awbLocked) {
                builder.setCaptureRequestOption(CaptureRequest.CONTROL_AWB_LOCK, true)
            }

            // DSLR-style metering: matrix = camera default, centre-weighted and spot restrict the AE region.
            if (state.meteringMode != MeteringMode.MATRIX) {
                val active = runCatching {
                    Camera2CameraInfo.from(cam.cameraInfo)
                        .getCameraCharacteristic(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE)
                }.getOrNull()
                if (active != null && active.width() > 0 && active.height() > 0) {
                    val fraction = if (state.meteringMode == MeteringMode.CENTER) 0.6f else 0.12f
                    val w = (active.width() * fraction).toInt().coerceAtLeast(8)
                    val h = (active.height() * fraction).toInt().coerceAtLeast(8)
                    val x = active.left + (active.width() - w) / 2
                    val y = active.top + (active.height() - h) / 2
                    builder.setCaptureRequestOption(
                        CaptureRequest.CONTROL_AE_REGIONS,
                        arrayOf(MeteringRectangle(x, y, w, h, MeteringRectangle.METERING_WEIGHT_MAX))
                    )
                }
            }

            if (state.proSettings.manualEnabled && camHw?.supportsManualSensor == true) {
                builder.setCaptureRequestOption(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_OFF)
                val isoClamped = camHw.isoRange?.let { state.proSettings.iso.coerceIn(it.lower, it.upper) } ?: state.proSettings.iso
                val expClamped = camHw.exposureTimeRangeNs?.let { state.proSettings.shutterSpeedNs.coerceIn(it.lower, it.upper) } ?: state.proSettings.shutterSpeedNs
                builder.setCaptureRequestOption(CaptureRequest.SENSOR_SENSITIVITY, isoClamped)
                builder.setCaptureRequestOption(CaptureRequest.SENSOR_EXPOSURE_TIME, expClamped)
            }

            if (state.proSettings.manualFocusEnabled && (camHw?.minFocusDistanceDiopters ?: 0f) > 0f) {
                builder.setCaptureRequestOption(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_OFF)
                val maxDiopters = camHw?.minFocusDistanceDiopters ?: 10f
                builder.setCaptureRequestOption(
                    CaptureRequest.LENS_FOCUS_DISTANCE,
                    state.proSettings.focusDistance.coerceIn(0f, maxDiopters)
                )
            }

            c2.captureRequestOptions = builder.build()
        } catch (e: Exception) {
            Log.w(TAG, "Camera2Interop options skipped on this hardware: ${e.message}")
        }
    }

    /** Cancels a running self-timer countdown (tap shutter again / press volume key). */
    fun cancelCountdown() {
        if (_hudState.value.countdownRemaining > 0) {
            captureJob?.cancel()
        }
    }

    fun capturePhoto(onSaved: (Uri, String) -> Unit = { _, _ -> }) {
        if (_hudState.value.countdownRemaining > 0) {
            cancelCountdown()
            return
        }
        // A running multi-frame engine: the shutter now means "finish with what you have".
        if (engineRunning) {
            engineStop = true
            _hudState.update { it.copy(processingStatusMessage = "Finishing…") }
            return
        }
        if (imageCapture == null) {
            _hudState.update { it.copy(cameraError = "Camera capture is not ready yet") }
            return
        }
        if (_hudState.value.isCapturing) return
        // Mark busy immediately so rapid taps / volume-key repeats can never start two captures.
        _hudState.update { it.copy(isCapturing = true, cameraError = null) }

        captureJob = scope.launch {
            try {
                val timer = _hudState.value.timerSeconds
                if (timer > 0) {
                    for (sec in timer downTo 1) {
                        _hudState.update { it.copy(countdownRemaining = sec) }
                        delay(1000L)
                    }
                    _hudState.update { it.copy(countdownRemaining = 0) }
                }

                // The use-case group may have been rebound while the countdown was running.
                val imgCap = imageCapture
                if (imgCap == null) {
                    _hudState.update { it.copy(cameraError = "Camera capture is not ready yet") }
                    return@launch
                }
                val state = _hudState.value
                val needsMultiFrame = state.hdrComputationalEnabled ||
                    state.activeModeId in setOf("mode_night", "mode_hdr", "mode_super_res", "mode_astro", "mode_exposure_stack") ||
                    (state.zoomRatio > state.hardwareMaxZoom && state.multiFrameZoomSuperRes)

                if (state.captureEngine != CaptureEngine.OFF) {
                    performEngine(imgCap, state, onSaved)
                } else if (rawCaptureActive && state.driveMode == DriveMode.SINGLE) {
                    performRawJpegCapture(imgCap, onSaved)
                } else when (state.driveMode) {
                    DriveMode.BURST -> performBurst(imgCap, state, onSaved)
                    DriveMode.BRACKET -> performBracket(imgCap, state, onSaved)
                    DriveMode.SINGLE -> if (needsMultiFrame) {
                        performComputationalCapture(imgCap, state, onSaved)
                    } else {
                        performSingleCapture(imgCap, state, onSaved)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Photo capture failed", e)
                _hudState.update { it.copy(cameraError = e.localizedMessage ?: "Capture failed") }
            } catch (oom: OutOfMemoryError) {
                Log.e(TAG, "Out of memory during capture", oom)
                _hudState.update { it.copy(cameraError = "Not enough memory for this capture. Turn off HDR+ or lower zoom.") }
            } finally {
                _hudState.update {
                    it.copy(
                        isCapturing = false,
                        countdownRemaining = 0,
                        isComputationalProcessing = false,
                        processingStatusMessage = null
                    )
                }
            }
        }
    }

    /**
     * RAW + JPEG capture: CameraX writes a DNG and the camera's own JPEG straight to DCIM/NexCam.
     * Filters, aperture blur and software zoom are NOT applied to these two files (they are untouched sensor output).
     */
    private suspend fun performRawJpegCapture(imgCap: ImageCapture, onSaved: (Uri, String) -> Unit) {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        fun options(name: String, mime: String): ImageCapture.OutputFileOptions {
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, name)
                put(MediaStore.MediaColumns.MIME_TYPE, mime)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Images.Media.RELATIVE_PATH, "DCIM/NexCam")
                }
            }
            return ImageCapture.OutputFileOptions.Builder(
                context.contentResolver,
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                values
            ).build()
        }

        val saved = java.util.Collections.synchronizedList(ArrayList<Uri>())
        val finished = kotlinx.coroutines.CompletableDeferred<Throwable?>()
        imgCap.takePicture(
            options("NEX_${stamp}_raw.dng", "image/x-adobe-dng"),
            options("NEX_${stamp}_raw.jpg", "image/jpeg"),
            cameraExecutor,
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                    outputFileResults.savedUri?.let { saved += it }
                    if (saved.size >= 2) finished.complete(null)
                }

                override fun onError(exception: androidx.camera.core.ImageCaptureException) {
                    finished.complete(exception)
                }
            }
        )
        val error = kotlinx.coroutines.withTimeoutOrNull(20_000L) { finished.await() }
        val files = synchronized(saved) { saved.toList() }
        if (files.isEmpty()) {
            _hudState.update { it.copy(cameraError = "RAW capture failed${error?.message?.let { m -> ": $m" } ?: ""}") }
            return
        }
        val jpeg = files.firstOrNull { runCatching { context.contentResolver.getType(it) }.getOrNull() == "image/jpeg" } ?: files.first()
        val summary = if (files.size >= 2) "RAW (DNG) + JPEG saved" else "Saved ${files.size} of 2 RAW files"
        _hudState.update { it.copy(lastCapturedUri = jpeg.toString(), lastCapturedInfo = summary) }
        _captureTick.update { it + 1 }
        onSaved(jpeg, summary)
    }

    /** DSLR-style continuous shooting: five quick frames, each saved on its own. */
    private suspend fun performBurst(imgCap: ImageCapture, state: CameraHudState, onSaved: (Uri, String) -> Unit) {
        val count = 5
        for (i in 1..count) {
            _hudState.update { it.copy(processingStatusMessage = "Burst $i/$count") }
            performSingleCapture(imgCap, state, onSaved)
            if (i < count) delay(80L)
        }
    }

    /** Auto exposure bracketing at -2 / 0 / +2 EV (needs auto exposure and EV support). */
    private suspend fun performBracket(imgCap: ImageCapture, state: CameraHudState, onSaved: (Uri, String) -> Unit) {
        val cam = camera
        val expState = cam?.cameraInfo?.exposureState
        if (cam == null || expState == null || !expState.isExposureCompensationSupported) {
            _hudState.update { it.copy(cameraError = "This camera does not support exposure bracketing") }
            return
        }
        if (state.proSettings.manualEnabled) {
            _hudState.update { it.copy(cameraError = "Bracketing needs auto exposure. Turn off manual mode first.") }
            return
        }
        val stepEv = expState.exposureCompensationStep.toFloat().takeIf { it > 0f } ?: 1f
        val range = expState.exposureCompensationRange
        val delta = Math.round(2f / stepEv).coerceAtLeast(1)
        val baseIndex = state.proSettings.exposureCompensationIndex.coerceIn(range.lower, range.upper)
        val indexes = listOf(baseIndex - delta, baseIndex, baseIndex + delta)
            .map { it.coerceIn(range.lower, range.upper) }
        try {
            indexes.forEachIndexed { i, idx ->
                _hudState.update { it.copy(processingStatusMessage = "Bracket ${i + 1}/${indexes.size}") }
                runCatching { cam.cameraControl.setExposureCompensationIndex(idx) }
                delay(450L) // let auto exposure settle on the new target
                performSingleCapture(imgCap, state, onSaved)
            }
        } finally {
            runCatching { cam.cameraControl.setExposureCompensationIndex(baseIndex) }
        }
    }

    fun setCameraStyle(style: CameraStyle) {
        _hudState.update {
            it.copy(
                cameraStyle = style,
                showProDrawer = if (style == CameraStyle.DSLR) true else it.showProDrawer,
                driveMode = if (style == CameraStyle.NEX) DriveMode.SINGLE else it.driveMode
            )
        }
    }

    fun setApertureBlur(amount: Float) {
        _hudState.update { it.copy(apertureBlur = amount.coerceIn(0f, 1f)) }
    }

    fun setSaveOriginalToo(enabled: Boolean) {
        _hudState.update { it.copy(saveOriginalToo = enabled) }
    }

    /** DSLR "wide aperture" effect: blurs everything away from the focus point. Returns [src] when off. */
    private suspend fun applyApertureBlur(src: Bitmap, state: CameraHudState): Bitmap {
        if (state.cameraStyle != CameraStyle.DSLR || state.apertureBlur < 0.03f) return src
        _hudState.update { it.copy(processingStatusMessage = "Aperture blur…") }
        return try {
            val out = withContext(Dispatchers.Default) {
                NexComputationalPipeline.applyApertureBlur(src, state.focusX, state.focusY, state.apertureBlur)
            }
            if (out !== src && !src.isRecycled) src.recycle()
            out
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Aperture blur skipped: ${e.message}")
            src
        } catch (oom: OutOfMemoryError) {
            Log.w(TAG, "Aperture blur skipped (OOM)")
            src
        }
    }

    /** Saves the photo without the colour look when the user asked to keep the original too. */
    private suspend fun saveOriginalCopy(base: Bitmap, state: CameraHudState) {
        if (!state.saveOriginalToo || _captureLook.value == null) return
        runCatching {
            saveBitmapToMediaStore(
                bitmap = base,
                suffix = "${state.activeModeId.removePrefix("mode_")}_original",
                modeLabel = state.activeModeName,
                zoomRatio = state.zoomRatio,
                geotag = state.geotagEnabled
            )
        }
    }

    fun setDriveMode(mode: DriveMode) {
        _hudState.update { it.copy(driveMode = mode) }
    }

    fun setMeteringMode(mode: MeteringMode) {
        _hudState.update { it.copy(meteringMode = mode) }
        applyCurrentProAndTorch()
    }

    /** Sets (or clears with null) the colour look baked into saved photos. [label] is shown in the HUD. */
    fun setCaptureLook(params: ColorGradeParams?, label: String?) {
        _captureLook.value = params
        _hudState.update { it.copy(activeLookLabel = if (params == null) null else label) }
    }

    private fun digitalCropFactor(state: CameraHudState): Float {
        val hwMax = state.hardwareMaxZoom.takeIf { it > 0f } ?: return 1f
        return if (state.zoomRatio > hwMax * 1.02f) {
            (state.zoomRatio / hwMax).coerceAtMost(MAX_DIGITAL_CROP)
        } else 1f
    }

    /** Center-crops [src] by [factor] and scales back to the original size (matches the preview). */
    private fun applyDigitalCrop(src: Bitmap, factor: Float): Bitmap {
        if (factor <= 1.02f) return src
        val cw = (src.width / factor).toInt().coerceIn(64, src.width)
        val ch = (src.height / factor).toInt().coerceIn(64, src.height)
        val x = ((src.width - cw) / 2).coerceAtLeast(0)
        val y = ((src.height - ch) / 2).coerceAtLeast(0)
        val cropped = Bitmap.createBitmap(src, x, y, cw, ch)
        val scaled = Bitmap.createScaledBitmap(cropped, src.width, src.height, true)
        if (cropped !== scaled && cropped !== src) cropped.recycle()
        if (scaled !== src) src.recycle()
        return scaled
    }

    private suspend fun performSingleCapture(
        imgCap: ImageCapture,
        state: CameraHudState,
        onSaved: (Uri, String) -> Unit
    ) {
        val raw = captureBitmapFromCamera(imgCap, mirror = state.isFrontCamera && state.selfieMirror)
        if (raw == null) {
            _hudState.update { it.copy(cameraError = "Unable to decode captured frame") }
            return
        }
        val cropped = withContext(Dispatchers.Default) { applyDigitalCrop(raw, digitalCropFactor(state)) }
        val sharpBase = applyApertureBlur(cropped, state)
        saveOriginalCopy(sharpBase, state)
        val bitmap = applyCaptureLook(sharpBase)
        val width = bitmap.width
        val height = bitmap.height
        val uri = saveBitmapToMediaStore(
            bitmap = bitmap,
            suffix = state.activeModeId.removePrefix("mode_"),
            modeLabel = state.activeModeName,
            zoomRatio = state.zoomRatio,
            geotag = state.geotagEnabled
        )
        bitmap.recycle()
        if (uri != null) {
            val summary = "${state.activeModeName} · ${width}×${height}"
            _hudState.update { it.copy(lastCapturedUri = uri.toString(), lastCapturedInfo = summary) }
            _captureTick.update { it + 1 }
            onSaved(uri, summary)
        } else {
            _hudState.update { it.copy(cameraError = "Could not save photo. Check free storage.") }
        }
    }

    private suspend fun performComputationalCapture(
        imgCap: ImageCapture,
        state: CameraHudState,
        onSaved: (Uri, String) -> Unit
    ) {
        _hudState.update { it.copy(isComputationalProcessing = true, processingStatusMessage = "Capturing burst frames…") }
        val mirror = state.isFrontCamera && state.selfieMirror
        val frames = mutableListOf<Bitmap>()
        repeat(3) { idx ->
            val bmp = captureBitmapFromCamera(imgCap, mirror = mirror)
            if (bmp != null) frames += bmp
            if (idx < 2) delay(60L)
        }

        if (frames.isEmpty()) {
            _hudState.update { it.copy(cameraError = "No frames captured for computational pipeline") }
            return
        }

        _hudState.update { it.copy(processingStatusMessage = "Aligning & fusing ${frames.size} frames…") }
        val digitalFactor = digitalCropFactor(state)

        val result = try {
            NexComputationalPipeline.fuseFrames(
                frames = frames,
                enableHdrToneMap = state.hdrComputationalEnabled,
                enableDenoise = state.activeModeId in setOf("mode_night", "mode_astro", "mode_super_res") || digitalFactor > 1.2f,
                enableSharpen = true,
                digitalZoomRatio = digitalFactor
            )
        } finally {
            frames.forEach { if (!it.isRecycled) it.recycle() }
        }

        _hudState.update { it.copy(processingStatusMessage = "Saving…") }
        val blurredBase = applyApertureBlur(result.bitmap, state)
        saveOriginalCopy(blurredBase, state)
        val finalBitmap = applyCaptureLook(blurredBase)
        val uri = saveBitmapToMediaStore(
            bitmap = finalBitmap,
            suffix = "${state.activeModeId.removePrefix("mode_")}_comp",
            modeLabel = "${state.activeModeName} (${result.framesFused}F)",
            zoomRatio = state.zoomRatio,
            geotag = state.geotagEnabled
        )
        if (uri != null) {
            val summary = "${state.activeModeName} · ${result.framesFused}F fused in ${result.processingTimeMs}ms"
            _hudState.update { it.copy(lastCapturedUri = uri.toString(), lastCapturedInfo = summary) }
            _captureTick.update { it + 1 }
            onSaved(uri, summary)
        } else {
            _hudState.update { it.copy(cameraError = "Could not save photo. Check free storage.") }
        }
        if (!finalBitmap.isRecycled) finalBitmap.recycle()
        if (!result.bitmap.isRecycled) result.bitmap.recycle()
    }

    /**
     * Bakes the active colour look into [src]. Returns [src] itself when no look is active or the
     * grade fails (e.g. out of memory), otherwise a new bitmap and recycles [src].
     */
    private suspend fun applyCaptureLook(src: Bitmap): Bitmap {
        val look = _captureLook.value ?: return src
        _hudState.update { it.copy(processingStatusMessage = "Applying look…") }
        return try {
            val graded = NexComputationalPipeline.applyColorGrade(src, look)
            if (graded !== src && !src.isRecycled) src.recycle()
            graded
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Look skipped: ${e.message}")
            src
        } catch (oom: OutOfMemoryError) {
            Log.w(TAG, "Look skipped (OOM)")
            src
        }
    }

    private suspend fun captureBitmapFromCamera(
        imgCap: ImageCapture,
        mirror: Boolean
    ): Bitmap? = suspendCancellableCoroutine { cont ->
        if (cameraExecutor.isShutdown) {
            if (cont.isActive) cont.resume(null)
            return@suspendCancellableCoroutine
        }
        try {
            imgCap.takePicture(cameraExecutor, object : ImageCapture.OnImageCapturedCallback() {
                override fun onCaptureSuccess(image: ImageProxy) {
                    try {
                        val buffer = image.planes[0].buffer
                        val bytes = ByteArray(buffer.remaining())
                        buffer.get(bytes)
                        val raw = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                        val rotated = if (raw != null && raw.width > 0 && raw.height > 0) {
                            val matrix = Matrix().apply {
                                postRotate(image.imageInfo.rotationDegrees.toFloat())
                                if (mirror) postScale(-1f, 1f)
                            }
                            Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
                        } else null
                        if (rotated != null && raw != null && rotated !== raw) raw.recycle()
                        if (cont.isActive) cont.resume(rotated)
                    } catch (e: Exception) {
                        Log.e(TAG, "Decode error", e)
                        if (cont.isActive) cont.resume(null)
                    } catch (oom: OutOfMemoryError) {
                        Log.e(TAG, "Out of memory decoding capture", oom)
                        if (cont.isActive) cont.resume(null)
                    } finally {
                        image.close()
                    }
                }

                override fun onError(exception: ImageCaptureException) {
                    Log.e(TAG, "Capture error: ${exception.message}", exception)
                    if (cont.isActive) cont.resume(null)
                }
            })
        } catch (e: Exception) {
            Log.e(TAG, "takePicture failed", e)
            if (cont.isActive) cont.resume(null)
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun saveBitmapToMediaStore(
        bitmap: Bitmap,
        suffix: String,
        modeLabel: String,
        zoomRatio: Float,
        geotag: Boolean
    ): Uri? = withContext(Dispatchers.IO) {
        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        // Encode HEIF first; if the hardware encoder refuses, the photo is saved as a normal JPEG instead.
        val heifTmp = java.io.File(context.cacheDir, "heif_$timestamp.heic")
        val wantHeif = _hudState.value.photoFormat == PhotoFormat.HEIF && NexHeifWriter.isSupported() &&
            NexHeifWriter.write(bitmap, heifTmp, 95)
        if (!wantHeif) heifTmp.delete()
        val filename = "NEX_${timestamp}_${suffix}." + if (wantHeif) "heic" else "jpg"
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, filename)
            put(MediaStore.MediaColumns.MIME_TYPE, if (wantHeif) "image/heic" else "image/jpeg")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, "DCIM/NexCam")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
        }
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return@withContext null
        try {
            val wroteHeif = wantHeif
            if (wantHeif) {
                try {
                    resolver.openOutputStream(uri)?.use { out -> heifTmp.inputStream().use { it.copyTo(out) } }
                        ?: throw IllegalStateException("No output stream")
                } finally {
                    heifTmp.delete()
                }
            } else {
                val stream = resolver.openOutputStream(uri) ?: throw IllegalStateException("No output stream")
                stream.buffered().use { out ->
                    if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 97, out)) {
                        throw IllegalStateException("JPEG compression failed")
                    }
                }
            }
            // Write honest NexCam EXIF tags (JPEG only; HEIF EXIF is not writable with ExifInterface)
            if (!wroteHeif) resolver.openFileDescriptor(uri, "rw")?.use { pfd ->
                val exif = ExifInterface(pfd.fileDescriptor)
                exif.setAttribute(ExifInterface.TAG_MAKE, Build.MANUFACTURER)
                exif.setAttribute(ExifInterface.TAG_MODEL, Build.MODEL)
                exif.setAttribute(ExifInterface.TAG_SOFTWARE, "NexCam by NexBrand")
                exif.setAttribute(
                    ExifInterface.TAG_IMAGE_DESCRIPTION,
                    "Mode: $modeLabel | Zoom: ${String.format(Locale.US, "%.1f", zoomRatio)}x (${_hudState.value.zoomStageLabel.label})"
                )
                if (geotag && ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
                    val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
                    val loc: Location? = lm?.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
                    if (loc != null) exif.setLatLong(loc.latitude, loc.longitude)
                }
                exif.saveAttributes()
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            }
            uri
        } catch (e: Exception) {
            Log.e(TAG, "Failed writing image to MediaStore", e)
            runCatching { resolver.delete(uri, null, null) }
            null
        }
    }

    @SuppressLint("MissingPermission")
    fun toggleVideoRecording(onVideoSaved: (Uri, String) -> Unit = { _, _ -> }) {
        val currentRec = activeRecording
        if (currentRec != null) {
            runCatching { currentRec.stop() }
            activeRecording = null
            recordingTimerJob?.cancel()
            _hudState.update { it.copy(isRecordingVideo = false, isRecordingPaused = false, recordingElapsedSec = 0L, audioLevel = 0f) }
            return
        }

        val vc = videoCapture ?: run {
            _hudState.update { it.copy(cameraError = "Video capture is not initialized") }
            return
        }

        try {
            val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val contentValues = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, "NEX_VID_$timestamp.mp4")
                put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Video.Media.RELATIVE_PATH, "DCIM/NexCam")
                }
            }
            val outputOptions = MediaStoreOutputOptions.Builder(
                context.contentResolver,
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI
            ).setContentValues(contentValues).build()

            var pending = vc.output.prepareRecording(context, outputOptions)
            val hasMic = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
            if (_hudState.value.videoAudioEnabled && hasMic) {
                pending = pending.withAudioEnabled()
            }

            activeRecording = pending.start(ContextCompat.getMainExecutor(context)) { event ->
                when (event) {
                    is VideoRecordEvent.Start -> {
                        _hudState.update { it.copy(isRecordingVideo = true, isRecordingPaused = false, recordingElapsedSec = 0L) }
                        recordingTimerJob?.cancel()
                        recordingTimerJob = scope.launch {
                            while (isActive) {
                                delay(1000L)
                                if (!_hudState.value.isRecordingPaused) {
                                    _hudState.update { it.copy(recordingElapsedSec = it.recordingElapsedSec + 1L) }
                                }
                            }
                        }
                    }
                    is VideoRecordEvent.Status -> {
                        val a = event.recordingStats.audioStats
                        val level = if (a.audioState == AudioStats.AUDIO_STATE_ACTIVE) {
                            NexVideoOptions.normaliseAmplitude(a.audioAmplitude.toDouble())
                        } else 0f
                        _hudState.update { it.copy(audioLevel = level) }
                    }
                    is VideoRecordEvent.Pause -> {
                        _hudState.update { it.copy(isRecordingPaused = true) }
                    }
                    is VideoRecordEvent.Resume -> {
                        _hudState.update { it.copy(isRecordingPaused = false) }
                    }
                    is VideoRecordEvent.Finalize -> {
                        recordingTimerJob?.cancel()
                        activeRecording = null
                        _hudState.update { it.copy(isRecordingVideo = false, isRecordingPaused = false, recordingElapsedSec = 0L, audioLevel = 0f) }
                        if (!event.hasError()) {
                            val uri = event.outputResults.outputUri
                            val summary = "Video ${_hudState.value.selectedVideoQuality.label} saved"
                            _hudState.update { it.copy(lastCapturedUri = uri.toString(), lastCapturedInfo = summary) }
                            _captureTick.update { it + 1 }
                            onVideoSaved(uri, summary)
                            postProcessSpeed(uri)
                        } else {
                            _hudState.update { it.copy(cameraError = "Video recording failed (code ${event.error})") }
                        }
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Unable to start video recording", e)
            activeRecording = null
            _hudState.update {
                it.copy(
                    isRecordingVideo = false,
                    cameraError = e.localizedMessage ?: "Unable to start video recording"
                )
            }
        }
    }

    private val videoHelper by lazy { com.example.feature.studio.VideoTransformerHelper(context) }

    /** Slow-motion and time-lapse are made after recording by retiming the saved clip. */
    private fun postProcessSpeed(source: Uri) {
        val special = _hudState.value.videoSpecial
        if (special == VideoSpecial.NORMAL) return
        _hudState.update { it.copy(videoPostStatus = "${special.label}: processing 0%") }
        videoHelper.startExport(
            com.example.feature.studio.VideoEditConfig(
                sourceUri = source.toString(),
                trimStartMs = 0L,
                trimEndMs = 0L,
                speedFactor = special.speed
            )
        ) { st ->
            when (st) {
                is com.example.feature.studio.VideoExportState.Exporting ->
                    _hudState.update { it.copy(videoPostStatus = "${special.label}: processing ${st.progressPercent}%") }
                is com.example.feature.studio.VideoExportState.Success -> {
                    _hudState.update { it.copy(videoPostStatus = null, lastCapturedUri = st.outputUri, lastCapturedInfo = "${special.label} clip saved") }
                    _captureTick.update { it + 1 }
                }
                is com.example.feature.studio.VideoExportState.Error ->
                    _hudState.update { it.copy(videoPostStatus = null, cameraError = "${special.label} failed: ${st.message}") }
                else -> Unit
            }
        }
    }

    fun pauseOrResumeRecording() {
        val rec = activeRecording ?: return
        runCatching {
            if (_hudState.value.isRecordingPaused) {
                rec.resume()
            } else {
                rec.pause()
            }
        }
    }

    /** One entry point for hardware keys / voice: photo capture or video start/stop. */
    fun triggerShutter(onSaved: (Uri, String) -> Unit) {
        if (_hudState.value.captureTab == CaptureTab.VIDEO) {
            toggleVideoRecording(onSaved)
        } else {
            capturePhoto(onSaved)
        }
    }

    fun setSelfieMirror(enabled: Boolean) {
        _hudState.update { it.copy(selfieMirror = enabled) }
    }

    fun restoreSettings(saved: SavedCameraSettings) {
        _hudState.update {
            it.copy(
                flash = runCatching { FlashSetting.valueOf(saved.flash) }.getOrDefault(it.flash)
                    .let { f -> if (f == FlashSetting.TORCH) FlashSetting.OFF else f },
                gridOverlay = runCatching { GridOverlayType.valueOf(saved.grid) }.getOrDefault(it.gridOverlay),
                aspectRatio = runCatching { AspectRatioOption.valueOf(saved.aspect) }.getOrDefault(it.aspectRatio),
                timerSeconds = saved.timerSeconds,
                hdrComputationalEnabled = saved.hdr,
                showHistogram = saved.histogram,
                showHorizonLevel = saved.horizon,
                showZebraClipping = saved.zebra,
                smoothZoomEnabled = saved.smoothZoom,
                smoothZoomSpeed = runCatching { SmoothZoomSpeed.valueOf(saved.smoothZoomSpeed) }.getOrDefault(it.smoothZoomSpeed),
                cameraStyle = runCatching { CameraStyle.valueOf(saved.cameraStyle) }.getOrDefault(it.cameraStyle),
                meteringMode = runCatching { MeteringMode.valueOf(saved.meteringMode) }.getOrDefault(it.meteringMode),
                showProDrawer = it.showProDrawer || saved.cameraStyle == CameraStyle.DSLR.name
            )
        }
        applyCurrentProAndTorch()
        rebindIfReady()
    }

    /** Updates only the "recognizer is actively listening" flag, keeping the feature enabled. */
    fun setVoiceListening(listening: Boolean) {
        _hudState.update { it.copy(voiceShutterListening = listening) }
    }

    fun setVoiceShutterListening(enabled: Boolean, listening: Boolean) {
        _hudState.update { it.copy(voiceShutterEnabled = enabled, voiceShutterListening = listening) }
    }

    fun setGeotagEnabled(enabled: Boolean) {
        _hudState.update { it.copy(geotagEnabled = enabled) }
    }

    fun clearError() {
        _hudState.update { it.copy(cameraError = null) }
    }

    fun release() {
        zoomAnimJob?.cancel()
        zoomFollowJob?.cancel()
        captureJob?.cancel()
        lastPreviewView = null
        lastLifecycleOwner = null
        recordingTimerJob?.cancel()
        runCatching { activeRecording?.stop() }
        runCatching { cameraProvider?.unbindAll() }
        runCatching { cameraExecutor.shutdown() }
    }

    private fun toCameraXFlash(flash: FlashSetting): Int = when (flash) {
        // Torch stays lit by itself; firing the flash on top of it only causes a double exposure.
        FlashSetting.OFF, FlashSetting.TORCH -> ImageCapture.FLASH_MODE_OFF
        FlashSetting.AUTO -> ImageCapture.FLASH_MODE_AUTO
        FlashSetting.ON -> ImageCapture.FLASH_MODE_ON
    }

    private fun toCameraXQuality(q: VideoQualityOption): Quality = when (q) {
        VideoQualityOption.UHD_4K -> Quality.UHD
        VideoQualityOption.FHD_1080 -> Quality.FHD
        VideoQualityOption.HD_720 -> Quality.HD
        VideoQualityOption.SD_480 -> Quality.SD
    }
}
