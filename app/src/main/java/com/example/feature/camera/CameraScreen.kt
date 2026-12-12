package com.example.feature.camera

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Close
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.FlashAuto
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.HdrOn
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RawOn
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.view.HapticFeedbackConstantsCompat
import androidx.core.view.ViewCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.core.camera.AspectRatioOption
import com.example.core.camera.CameraStyle
import com.example.core.camera.CameraHudState
import com.example.core.camera.CaptureTab
import com.example.core.capabilities.DeviceCapabilityReport
import com.example.core.camera.LookColorMatrix
import com.example.core.camera.FlashSetting
import com.example.core.camera.FrameTelemetry
import com.example.core.camera.GridOverlayType
import com.example.core.camera.HorizonState
import com.example.core.camera.NexVideoOptions
import com.example.core.camera.PhotoFormat
import com.example.core.camera.VideoBitrate
import com.example.core.camera.VideoSpecial
import com.example.core.camera.PhotoResolution
import com.example.core.camera.WhiteBalancePreset
import com.example.core.camera.ZoomStageType
import com.example.feature.studio.NexCamViewModel
import com.example.ui.theme.BadgeTone
import com.example.ui.theme.NexAmber
import com.example.ui.theme.NexCapabilityBadge
import com.example.ui.theme.NexCrimson
import com.example.ui.theme.NexCyan
import com.example.ui.theme.NexElectricBlue
import com.example.ui.theme.NexEmerald
import com.example.ui.theme.NexGlassPill
import com.example.ui.theme.NexObsidian
import com.example.ui.theme.NexViolet
import com.example.ui.theme.nexGlass
import com.example.ui.theme.nexString
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min

@Composable
fun CameraScreen(
    viewModel: NexCamViewModel,
    onOpenModes: () -> Unit,
    onOpenGallery: () -> Unit,
    onOpenAiAssistant: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val view = LocalView.current

    val hud by viewModel.cameraController.hudState.collectAsStateWithLifecycle()
    val telemetry by viewModel.cameraController.telemetry.collectAsStateWithLifecycle()
    val horizon by viewModel.horizonState.collectAsStateWithLifecycle()
    val capReport by viewModel.capabilityManager.report.collectAsStateWithLifecycle()

    var hasCameraPerm by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    var hasMicPerm by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
    }
    var focusTapOffset by remember { mutableStateOf<Offset?>(null) }
    var cameraPermDenied by remember { mutableStateOf(false) }
    val captureTick by viewModel.cameraController.captureTick.collectAsStateWithLifecycle()
    val focusScale = remember { Animatable(1f) }
    val flashAlpha = remember { Animatable(0f) }

    // Permissions can change while the app is in the background (system settings).
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        hasCameraPerm = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        hasMicPerm = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    }

    // Focus ring: pop in, hold, then disappear (it used to stay on screen forever).
    LaunchedEffect(focusTapOffset) {
        if (focusTapOffset != null) {
            focusScale.snapTo(1.6f)
            focusScale.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium))
            delay(1100)
            focusTapOffset = null
        }
    }

    // Shutter flash feedback after each successful capture.
    LaunchedEffect(captureTick) {
        if (captureTick > 0) {
            flashAlpha.snapTo(0.55f)
            flashAlpha.animateTo(0f, tween(240))
        }
    }

    // Errors clear themselves instead of sitting on the viewfinder.
    LaunchedEffect(hud.cameraError) {
        if (hud.cameraError != null) {
            delay(4500)
            viewModel.cameraController.clearError()
        }
    }

    val cameraPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasCameraPerm = granted
        cameraPermDenied = !granted
        if (granted) viewModel.cameraController.rebindIfReady()
    }
    val micPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasMicPerm = granted
    }

    var previewViewRef by remember { mutableStateOf<PreviewView?>(null) }

    // Voice Shutter: keeps listening (it used to stop after a single utterance).
    DisposableEffect(hud.voiceShutterEnabled, hasMicPerm) {
        var recognizer: SpeechRecognizer? = null
        var active = true
        val handler = Handler(Looper.getMainLooper())
        var lastTriggerMs = 0L
        val controller = viewModel.cameraController

        if (hud.voiceShutterEnabled && hasMicPerm && runCatching { SpeechRecognizer.isRecognitionAvailable(context) }.getOrDefault(false)) {
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            }
            fun restart(delayMs: Long) {
                if (!active) return
                handler.postDelayed({
                    if (active) runCatching { recognizer?.startListening(intent) }
                }, delayMs)
            }
            val triggerWords = listOf("capture", "cheese", "shoot", "photo", "click", "snap", "ছবি", "তোল", "ক্লিক")
            runCatching {
                recognizer = SpeechRecognizer.createSpeechRecognizer(context)
                recognizer?.setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) { controller.setVoiceListening(true) }
                    override fun onBeginningOfSpeech() = Unit
                    override fun onRmsChanged(rmsdB: Float) = Unit
                    override fun onBufferReceived(buffer: ByteArray?) = Unit
                    override fun onEndOfSpeech() = Unit
                    override fun onError(error: Int) {
                        controller.setVoiceListening(false)
                        when (error) {
                            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> controller.setVoiceShutterListening(false, false)
                            SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> restart(1500)
                            else -> restart(450)
                        }
                    }
                    override fun onResults(results: Bundle?) {
                        val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                        val now = System.currentTimeMillis()
                        if (now - lastTriggerMs > 2500L && matches.any { m -> triggerWords.any { w -> m.contains(w, true) } }) {
                            lastTriggerMs = now
                            controller.triggerShutter { uri, _ -> viewModel.onMediaCaptured(uri) }
                        }
                        controller.setVoiceListening(false)
                        restart(700)
                    }
                    override fun onPartialResults(partialResults: Bundle?) = Unit
                    override fun onEvent(eventType: Int, params: Bundle?) = Unit
                })
                recognizer?.startListening(intent)
            }.onFailure {
                controller.setVoiceShutterListening(false, false)
            }
        }
        onDispose {
            active = false
            handler.removeCallbacksAndMessages(null)
            runCatching { recognizer?.destroy() }
            controller.setVoiceListening(false)
        }
    }

    LaunchedEffect(hasCameraPerm, previewViewRef, lifecycleOwner) {
        val pv = previewViewRef
        if (hasCameraPerm && pv != null) {
            viewModel.cameraController.bindCamera(lifecycleOwner, pv)
        }
    }

    val currentZoom by rememberUpdatedState(hud.zoomRatio)
    var menuOpen by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    androidx.activity.compose.BackHandler(enabled = menuOpen) { menuOpen = false }
    val previewLook by viewModel.cameraController.captureLookFlow.collectAsStateWithLifecycle()
    val currentPreview by rememberUpdatedState(previewViewRef)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clipToBounds()
            .background(NexObsidian)
    ) {
        if (!hasCameraPerm) {
            CameraPermissionGate(
                showSettingsShortcut = cameraPermDenied,
                onRequest = { cameraPermLauncher.launch(Manifest.permission.CAMERA) },
                onOpenSettings = {
                    runCatching {
                        context.startActivity(
                            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                        )
                    }
                }
            )
        } else {
            // Live Optical Preview
            AndroidView(
                factory = { ctx ->
                    PreviewView(ctx).apply {
                        scaleType = PreviewView.ScaleType.FILL_CENTER
                        implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                        previewViewRef = this
                    }
                },
                update = { pv ->
                    // Live approximation of the active look; the saved photo uses the full grading pipeline.
                    val look = previewLook
                    if (look == null) {
                        pv.setLayerType(android.view.View.LAYER_TYPE_NONE, null)
                    } else {
                        val paint = android.graphics.Paint().apply {
                            colorFilter = android.graphics.ColorMatrixColorFilter(LookColorMatrix.build(look))
                        }
                        pv.setLayerType(android.view.View.LAYER_TYPE_HARDWARE, paint)
                    }
                },
                onRelease = {
                    viewModel.cameraController.detachPreview(it)
                    if (previewViewRef === it) previewViewRef = null
                },
                modifier = Modifier
                    .fillMaxSize()
                    // Software zoom beyond the lens range: scale the preview so it matches the saved crop.
                    .graphicsLayer {
                        val s = (hud.zoomRatio / hud.hardwareMaxZoom.coerceAtLeast(1f)).coerceIn(1f, 10f)
                        scaleX = s
                        scaleY = s
                    }
                    .pointerInput(Unit) {
                        detectTransformGestures { _, _, zoomChange, _ ->
                            if (abs(zoomChange - 1f) > 0.01f && zoomChange.isFinite()) {
                                viewModel.cameraController.pinchZoom(zoomChange)
                            }
                        }
                    }
                    .pointerInput(Unit) {
                        detectTapGestures { offset ->
                            focusTapOffset = offset
                            currentPreview?.let { pv -> viewModel.cameraController.tapToFocus(offset.x, offset.y, pv) }
                        }
                    }
            )

            // Composition Grid + Horizon Level + Focus Ring Canvas
            ViewfinderOverlays(
                gridType = hud.gridOverlay,
                showHorizon = hud.showHorizonLevel && horizon.sensorAvailable,
                horizon = horizon,
                focusOffset = focusTapOffset,
                focusScale = { focusScale.value },
                showZebra = hud.showZebraClipping,
                showFalseColor = hud.showFalseColor,
                telemetry = telemetry
            )

            // Shutter flash (draw-only, never intercepts touches)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = flashAlpha.value }
                    .background(Color.White)
            )

            // Top Glass Control Bar
            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Clean viewfinder: only a menu button and quick flash stay on screen.
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { menuOpen = !menuOpen },
                        modifier = Modifier
                            .size(44.dp)
                            .nexGlass(CircleShape, baseAlpha = 0.5f)
                            .testTag("menu_button")
                    ) {
                        Icon(
                            imageVector = if (menuOpen) Icons.Default.Close else Icons.Default.Menu,
                            contentDescription = "Menu",
                            tint = Color.White
                        )
                    }
                    IconButton(
                        onClick = { viewModel.cameraController.cycleFlash() },
                        modifier = Modifier
                            .size(44.dp)
                            .nexGlass(CircleShape, baseAlpha = 0.5f)
                            .testTag("flash_button")
                    ) {
                        Icon(
                            imageVector = when (hud.flash) {
                                FlashSetting.OFF -> Icons.Default.FlashOff
                                FlashSetting.AUTO -> Icons.Default.FlashAuto
                                FlashSetting.ON -> Icons.Default.FlashOn
                                FlashSetting.TORCH -> Icons.Default.FlashlightOn
                            },
                            contentDescription = nexString(R.string.flash_toggle_desc),
                            tint = if (hud.flash == FlashSetting.TORCH) NexAmber else Color.White
                        )
                    }
                }

                // Scene / histogram readouts only appear with the menu open (or as a DSLR aid).
                if (menuOpen) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        NexGlassPill(
                            text = "${telemetry.detectedSceneLabel} · ${hud.activeModeName}",
                            icon = Icons.Default.AutoAwesome,
                            onClick = onOpenAiAssistant,
                            modifier = Modifier.testTag("ai_scene_pill")
                        )
                        if (hud.showHistogram) {
                            LiveHistogramMiniCard(telemetry = telemetry, rgb = hud.showRgbHistogram)
                        }
                    }
                } else if (hud.cameraStyle == CameraStyle.DSLR && hud.showHistogram) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        LiveHistogramMiniCard(telemetry = telemetry, rgb = hud.showRgbHistogram)
                    }
                }

                hud.engineHint?.let { hint ->
                    NexGlassPill(text = hint, selected = true, modifier = Modifier.testTag("engine_hint_pill"))
                }
                if (hud.captureEngine != com.example.core.camera.CaptureEngine.OFF && hud.engineHint == null) {
                    NexGlassPill(text = hud.captureEngine.label, selected = true, modifier = Modifier.testTag("engine_pill"))
                }

                hud.activeLookLabel?.let { label ->
                    NexGlassPill(
                        text = label,
                        icon = Icons.Default.Palette,
                        selected = true,
                        modifier = Modifier.testTag("active_look_pill")
                    )
                }

                if (hud.isRecordingVideo) {
                    val mins = hud.recordingElapsedSec / 60
                    val secs = hud.recordingElapsedSec % 60
                    Row(
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .clip(CircleShape)
                            .background(NexCrimson.copy(alpha = 0.85f))
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val recPulse by rememberInfiniteTransition(label = "rec").animateFloat(
                            initialValue = 1f,
                            targetValue = 0.25f,
                            animationSpec = infiniteRepeatable(tween(700, easing = LinearEasing), RepeatMode.Reverse),
                            label = "recAlpha"
                        )
                        Box(Modifier.size(8.dp).graphicsLayer { alpha = if (hud.isRecordingPaused) 1f else recPulse }.clip(CircleShape).background(Color.White))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = String.format(Locale.US, "%s %02d:%02d", if (hud.isRecordingPaused) "PAUSED" else "REC", mins, secs),
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White
                        )
                        Spacer(Modifier.width(8.dp))
                        IconButton(
                            onClick = { viewModel.cameraController.pauseOrResumeRecording() },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(
                                imageVector = if (hud.isRecordingPaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                                contentDescription = "Pause or resume recording",
                                tint = Color.White
                            )
                        }
                    }
                }

                if (hud.countdownRemaining > 0) {
                    Text(
                        text = "${hud.countdownRemaining}",
                        style = MaterialTheme.typography.displayLarge,
                        color = Color.White,
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    )
                }

                hud.cameraError?.let { err ->
                    Surface(
                        color = NexCrimson.copy(alpha = 0.85f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { viewModel.cameraController.clearError() }
                    ) {
                        Text(
                            text = err,
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            }

            // Bottom area: transparent over the viewfinder. Menu sheet (when open), lens chips, tabs, shutter.
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(
                        androidx.compose.ui.graphics.Brush.verticalGradient(
                            listOf(Color.Transparent, Color.Black.copy(alpha = 0.55f))
                        )
                    )
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AnimatedVisibility(visible = menuOpen) {
                    CameraMenuSheet(
                        viewModel = viewModel,
                        hud = hud,
                        capReport = capReport,
                        previewView = previewViewRef,
                        hasMicPerm = hasMicPerm,
                        onToggleVoice = {
                            if (!hasMicPerm) {
                                micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            } else {
                                viewModel.cameraController.setVoiceShutterListening(!hud.voiceShutterEnabled, false)
                            }
                        },
                        onRequestMic = { micPermLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                        onOpenModes = { menuOpen = false; onOpenModes() },
                        onOpenAi = { menuOpen = false; onOpenAiAssistant() },
                        onClose = { menuOpen = false }
                    )
                }

                // Lens stops + live zoom badge
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        hud.availableLensStops.forEach { stop ->
                            val active = abs(hud.zoomRatio - stop.zoomRatio) < 0.25f
                            NexGlassPill(
                                text = stop.label,
                                selected = active,
                                onClick = { viewModel.cameraController.animateZoomTo(stop.zoomRatio) }
                            )
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    NexCapabilityBadge(
                        label = "${String.format(Locale.US, "%.1f", hud.zoomRatio)}x · ${hud.zoomStageLabel.label}",
                        tone = when (hud.zoomStageLabel) {
                            ZoomStageType.OPTICAL -> BadgeTone.AVAILABLE
                            ZoomStageType.SENSOR_CROP, ZoomStageType.HYBRID -> BadgeTone.AI
                            ZoomStageType.DIGITAL -> BadgeTone.LIMITED
                            ZoomStageType.AI_ENHANCED -> BadgeTone.CLOUD
                        }
                    )
                }

                // Capture tabs: Photo / Video / Menu
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    NexGlassPill(
                        text = "PHOTO",
                        selected = hud.captureTab == CaptureTab.PHOTO,
                        onClick = { viewModel.cameraController.setCaptureTab(CaptureTab.PHOTO) },
                        modifier = Modifier.testTag("tab_photo")
                    )
                    NexGlassPill(
                        text = "VIDEO",
                        selected = hud.captureTab == CaptureTab.VIDEO,
                        onClick = { viewModel.cameraController.setCaptureTab(CaptureTab.VIDEO) },
                        modifier = Modifier.testTag("tab_video")
                    )
                    NexGlassPill(
                        text = "MENU",
                        icon = Icons.Default.Menu,
                        selected = menuOpen,
                        onClick = { menuOpen = !menuOpen },
                        modifier = Modifier.testTag("tab_menu")
                    )
                }

                // Shutter Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceAround,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Gallery Thumbnail
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color.White.copy(alpha = 0.12f))
                            .border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(14.dp))
                            .clickable(onClick = onOpenGallery)
                            .testTag("camera_gallery_thumb"),
                        contentAlignment = Alignment.Center
                    ) {
                        if (hud.lastCapturedUri != null) {
                            AsyncImage(
                                model = hud.lastCapturedUri,
                                contentDescription = nexString(R.string.open_gallery_desc),
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Icon(Icons.Default.PhotoLibrary, contentDescription = nexString(R.string.open_gallery_desc), tint = Color.White)
                        }
                    }

                    // Primary Shutter / Record Button
                    val shutterSource = remember { MutableInteractionSource() }
                    val shutterPressed by shutterSource.collectIsPressedAsState()
                    val shutterScale by animateFloatAsState(
                        targetValue = if (shutterPressed) 0.88f else 1f,
                        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
                        label = "shutterScale"
                    )
                    val shutterBusy = hud.isCapturing && hud.countdownRemaining == 0 && !hud.engineActive
                    Box(
                        modifier = Modifier
                            .size(76.dp)
                            .graphicsLayer {
                                scaleX = shutterScale
                                scaleY = shutterScale
                            }
                            .clip(CircleShape)
                            .border(4.dp, if (hud.captureTab == CaptureTab.VIDEO) NexCrimson else Color.White, CircleShape)
                            .padding(6.dp)
                            .clip(if (hud.isRecordingVideo) RoundedCornerShape(14.dp) else CircleShape)
                            .background(if (hud.captureTab == CaptureTab.VIDEO) NexCrimson else Color.White)
                            .clickable(
                                interactionSource = shutterSource,
                                indication = null,
                                enabled = !shutterBusy
                            ) {
                                ViewCompat.performHapticFeedback(view, HapticFeedbackConstantsCompat.CONFIRM)
                                if (hud.captureTab == CaptureTab.PHOTO) {
                                    // While a self-timer is counting down, a second tap cancels it.
                                    viewModel.cameraController.capturePhoto { uri, _ ->
                                        viewModel.onMediaCaptured(uri)
                                    }
                                } else {
                                    if (!hasMicPerm && hud.videoAudioEnabled && !hud.isRecordingVideo) {
                                        micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                    }
                                    viewModel.cameraController.toggleVideoRecording { uri, _ ->
                                        viewModel.onMediaCaptured(uri)
                                    }
                                }
                            }
                            .testTag("shutter_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        if (hud.isCapturing || hud.isComputationalProcessing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(30.dp),
                                color = NexElectricBlue,
                                strokeWidth = 3.dp
                            )
                        }
                    }

                    // Switch Front/Rear Camera
                    IconButton(
                        onClick = { viewModel.cameraController.toggleFrontBack() },
                        modifier = Modifier
                            .size(52.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.12f))
                            .testTag("switch_camera_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Cameraswitch,
                            contentDescription = nexString(R.string.switch_camera_desc),
                            tint = Color.White
                        )
                    }
                }

                hud.processingStatusMessage?.let { msg ->
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.labelMedium,
                        color = NexCyan,
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    )
                }

                if (hud.isRecordingVideo) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        NexGlassPill(
                            text = if (hud.snapshotBusy) "Saving…" else "Snapshot",
                            selected = false,
                            onClick = { viewModel.cameraController.takeVideoSnapshot { uri, _ -> viewModel.onMediaCaptured(uri) } }
                        )
                        if (hud.videoAudioEnabled) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(Color.White.copy(alpha = 0.15f))
                            ) {
                                Box(
                                    modifier = Modifier
                                        .height(8.dp)
                                        .fillMaxWidth(NexVideoOptions.meterPosition(hud.audioLevel).coerceAtLeast(0.02f))
                                        .align(Alignment.CenterStart)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(if (hud.audioLevel > 0.9f) NexCrimson else NexCyan)
                                )
                            }
                        }
                    }
                }
                hud.videoPostStatus?.let { msg ->
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.labelMedium,
                        color = NexCyan,
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    )
                }
            }
        }
    }
}

@Composable
private fun CameraPermissionGate(
    showSettingsShortcut: Boolean,
    onRequest: () -> Unit,
    onOpenSettings: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(28.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = nexString(R.string.camera_permission_title),
            style = MaterialTheme.typography.headlineMedium,
            color = Color.White
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = nexString(R.string.camera_permission_desc),
            style = MaterialTheme.typography.bodyLarge,
            color = Color.White.copy(alpha = 0.78f)
        )
        Spacer(Modifier.height(20.dp))
        Button(
            onClick = onRequest,
            modifier = Modifier.testTag("grant_camera_button")
        ) {
            Text(nexString(R.string.grant_camera_permission))
        }
        if (showSettingsShortcut) {
            Spacer(Modifier.height(10.dp))
            Text(
                text = "Camera access was denied. If the prompt no longer appears, enable it in app settings.",
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.7f)
            )
            Spacer(Modifier.height(8.dp))
            androidx.compose.material3.OutlinedButton(onClick = onOpenSettings) {
                Text("Open App Settings")
            }
        }
    }
}

@Composable
private fun ViewfinderOverlays(
    gridType: GridOverlayType,
    showHorizon: Boolean,
    horizon: HorizonState,
    focusOffset: Offset?,
    focusScale: () -> Float,
    showZebra: Boolean,
    showFalseColor: Boolean,
    telemetry: FrameTelemetry
) {
    Canvas(modifier = Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height

        // False colour: exposure zones painted over the live view (analysis frame sampled on a coarse grid).
        val grid = telemetry.lumaGrid
        val cols = FrameTelemetry.LUMA_GRID_COLS
        val rows = FrameTelemetry.LUMA_GRID_ROWS
        if (showFalseColor && grid.size == cols * rows) {
            val cw = w / cols
            val ch = h / rows
            for (r in 0 until rows) {
                for (c in 0 until cols) {
                    val color = falseColorFor(grid[r * cols + c]) ?: continue
                    drawRect(color, Offset(c * cw, r * ch), androidx.compose.ui.geometry.Size(cw + 1f, ch + 1f))
                }
            }
        }
        val lineColor = Color.White.copy(alpha = 0.28f)

        when (gridType) {
            GridOverlayType.NONE -> Unit
            GridOverlayType.THIRDS -> {
                drawLine(lineColor, Offset(w / 3f, 0f), Offset(w / 3f, h), 1.5f)
                drawLine(lineColor, Offset(2 * w / 3f, 0f), Offset(2 * w / 3f, h), 1.5f)
                drawLine(lineColor, Offset(0f, h / 3f), Offset(w, h / 3f), 1.5f)
                drawLine(lineColor, Offset(0f, 2 * h / 3f), Offset(w, 2 * h / 3f), 1.5f)
            }
            GridOverlayType.GOLDEN -> {
                val phi = 0.382f
                drawLine(lineColor, Offset(w * phi, 0f), Offset(w * phi, h), 1.5f)
                drawLine(lineColor, Offset(w * (1f - phi), 0f), Offset(w * (1f - phi), h), 1.5f)
                drawLine(lineColor, Offset(0f, h * phi), Offset(w, h * phi), 1.5f)
                drawLine(lineColor, Offset(0f, h * (1f - phi)), Offset(w, h * (1f - phi)), 1.5f)
            }
            GridOverlayType.SQUARE -> {
                val side = minOf(w, h) * 0.8f
                val left = (w - side) / 2f
                val top = (h - side) / 2f
                drawRect(lineColor, Offset(left, top), androidx.compose.ui.geometry.Size(side, side), style = Stroke(2f))
            }
            GridOverlayType.DIAGONAL -> {
                drawLine(lineColor, Offset(0f, 0f), Offset(w, h), 1.5f)
                drawLine(lineColor, Offset(w, 0f), Offset(0f, h), 1.5f)
            }
            GridOverlayType.CENTER -> {
                drawLine(lineColor, Offset(w / 2f - 32f, h / 2f), Offset(w / 2f + 32f, h / 2f), 2f)
                drawLine(lineColor, Offset(w / 2f, h / 2f - 32f), Offset(w / 2f, h / 2f + 32f), 2f)
            }
        }

        if (showHorizon) {
            val levelColor = if (horizon.isLevel) NexEmerald else Color.White.copy(alpha = 0.7f)
            val cx = w / 2f
            val cy = h / 2f
            val halfLen = 70f
            val rad = Math.toRadians((-horizon.rollDegrees).toDouble())
            val dx = (kotlin.math.cos(rad) * halfLen).toFloat()
            val dy = (kotlin.math.sin(rad) * halfLen).toFloat()
            drawLine(levelColor, Offset(cx - dx, cy - dy), Offset(cx + dx, cy + dy), strokeWidth = 3f, cap = StrokeCap.Round)
        }

        if (focusOffset != null) {
            val scale = focusScale()
            drawCircle(NexElectricBlue, radius = 48f * scale, center = focusOffset, style = Stroke(3f))
            drawCircle(NexElectricBlue.copy(alpha = 0.35f), radius = 4f, center = focusOffset)
        }

        // Highlight-clipping warning: amber frame around the viewfinder while >5% of pixels are blown.
        if (showZebra && telemetry.highlightClippingPercent > 5f) {
            val intensity = (telemetry.highlightClippingPercent / 25f).coerceIn(0.35f, 1f)
            drawRect(NexAmber.copy(alpha = 0.75f * intensity), style = Stroke(width = 10f))
            val step = 36f
            var x = -h
            while (x < w) {
                drawLine(NexAmber.copy(alpha = 0.22f * intensity), Offset(x, h), Offset(x + h, 0f), strokeWidth = 8f)
                x += step * 2f
            }
        }
    }
}

/** Exposure zones: purple = crushed, blue = shadows, green = mid grey, yellow/orange/red = highlights, red = clipped. */
private fun falseColorFor(luma: Int): Color? = when {
    luma <= 6 -> Color(0xFF6A1B9A).copy(alpha = 0.55f)
    luma <= 28 -> Color(0xFF1E40FF).copy(alpha = 0.40f)
    luma in 104..122 -> Color(0xFF22C55E).copy(alpha = 0.45f)
    luma in 190..224 -> Color(0xFFFFE600).copy(alpha = 0.42f)
    luma in 225..244 -> Color(0xFFFF8A00).copy(alpha = 0.50f)
    luma >= 245 -> Color(0xFFFF1744).copy(alpha = 0.60f)
    else -> null
}

@Composable
private fun LiveHistogramMiniCard(telemetry: FrameTelemetry, rgb: Boolean = false) {
    Column(
        modifier = Modifier
            .width(120.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(NexObsidian.copy(alpha = 0.72f))
            .border(1.dp, Color.White.copy(alpha = 0.15f), RoundedCornerShape(12.dp))
            .padding(6.dp)
    ) {
        val ev = com.example.core.tools.NexPhotoMath.meterOffsetEv(telemetry.averageLuma)
        Text(
            text = "Meter " + String.format(Locale.US, "%+.1f EV", ev),
            style = MaterialTheme.typography.labelSmall,
            color = if (kotlin.math.abs(ev) < 0.7) NexCyan else NexCrimson,
            modifier = Modifier.testTag("exposure_meter")
        )
        Canvas(modifier = Modifier.fillMaxWidth().height(34.dp)) {
            if (rgb && telemetry.redBins.isNotEmpty()) {
                fun line(bins: List<Float>, color: Color) {
                    val step = size.width / (bins.size - 1).coerceAtLeast(1)
                    var prev = Offset(0f, size.height * (1f - bins[0].coerceIn(0f, 1f)))
                    for (i in 1 until bins.size) {
                        val next = Offset(i * step, size.height * (1f - bins[i].coerceIn(0f, 1f)))
                        drawLine(color, prev, next, strokeWidth = 2.5f)
                        prev = next
                    }
                }
                line(telemetry.redBins, Color(0xFFFF4D4D).copy(alpha = 0.9f))
                line(telemetry.greenBins, Color(0xFF3DDC84).copy(alpha = 0.9f))
                line(telemetry.blueBins, Color(0xFF4D8DFF).copy(alpha = 0.9f))
                return@Canvas
            }
            val barW = size.width / telemetry.histogramBins.size.coerceAtLeast(1)
            telemetry.histogramBins.forEachIndexed { idx, v ->
                val barH = size.height * v.coerceIn(0f, 1f)
                drawRect(
                    color = if (idx > 28 && telemetry.highlightClippingPercent > 5f) NexAmber else NexCyan.copy(alpha = 0.85f),
                    topLeft = Offset(idx * barW, size.height - barH),
                    size = androidx.compose.ui.geometry.Size((barW - 1f).coerceAtLeast(1f), barH)
                )
            }
        }
        Text(
            text = "Sharp ${(telemetry.sharpnessScore * 100).toInt()}% · Hi ${telemetry.highlightClippingPercent.toInt()}%",
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.8f)
        )
    }
}

@Composable
private fun ProManualControlsPanel(viewModel: NexCamViewModel) {
    val hud by viewModel.cameraController.hudState.collectAsStateWithLifecycle()
    val capReport by viewModel.capabilityManager.report.collectAsStateWithLifecycle()
    val hw = if (hud.isFrontCamera) capReport.primaryFrontCamera else capReport.primaryBackCamera
    val supportsManual = hw?.supportsManualSensor == true

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color.Black.copy(alpha = 0.65f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.15f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (supportsManual) "Manual Exposure (Camera2)" else "Auto EV Fallback (No Manual Sensor)",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (supportsManual) NexEmerald else NexAmber
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Manual", style = MaterialTheme.typography.labelSmall, color = Color.White)
                    Spacer(Modifier.width(4.dp))
                    Switch(
                        checked = hud.proSettings.manualEnabled && supportsManual,
                        enabled = supportsManual,
                        onCheckedChange = { on -> viewModel.cameraController.updateProSettings { it.copy(manualEnabled = on) } }
                    )
                }
            }

            // EV Compensation (Always works)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("EV ${hud.proSettings.exposureCompensationIndex}", style = MaterialTheme.typography.labelSmall, color = Color.White, modifier = Modifier.width(56.dp))
                Slider(
                    value = hud.proSettings.exposureCompensationIndex.toFloat().coerceIn(-6f, 6f),
                    onValueChange = { v -> viewModel.cameraController.updateProSettings { it.copy(exposureCompensationIndex = v.toInt()) } },
                    valueRange = -6f..6f,
                    modifier = Modifier.weight(1f).height(24.dp)
                )
            }

            if (supportsManual && hud.proSettings.manualEnabled && hw != null) {
                val minIso = (hw.isoRange?.lower ?: 100).coerceAtLeast(10).toFloat()
                val rawMaxIso = (hw.isoRange?.upper ?: 3200).coerceAtMost(6400).toFloat()
                val maxIso = maxOf(rawMaxIso, minIso + 100f)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("ISO ${hud.proSettings.iso}", style = MaterialTheme.typography.labelSmall, color = Color.White, modifier = Modifier.width(64.dp))
                    Slider(
                        value = hud.proSettings.iso.toFloat().coerceIn(minIso, maxIso),
                        onValueChange = { v -> viewModel.cameraController.updateProSettings { it.copy(iso = v.toInt()) } },
                        valueRange = minIso..maxIso,
                        modifier = Modifier.weight(1f).height(24.dp)
                    )
                }
            }

            if (supportsManual && hud.proSettings.manualEnabled && hw != null) {
                val expRange = hw.exposureTimeRangeNs
                if (expRange != null) {
                    val minNs = max(expRange.lower, 125_000L)          // fastest 1/8000s
                    val maxNs = min(expRange.upper, 500_000_000L)      // slowest 1/2s (hand-held sane)
                    if (maxNs > minNs) {
                        val ns = hud.proSettings.shutterSpeedNs.coerceIn(minNs, maxNs)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(formatShutter(ns), style = MaterialTheme.typography.labelSmall, color = Color.White, modifier = Modifier.width(64.dp))
                            Slider(
                                value = ln(ns.toDouble()).toFloat(),
                                onValueChange = { v ->
                                    viewModel.cameraController.updateProSettings { it.copy(shutterSpeedNs = exp(v.toDouble()).toLong()) }
                                },
                                valueRange = ln(minNs.toDouble()).toFloat()..ln(maxNs.toDouble()).toFloat(),
                                modifier = Modifier.weight(1f).height(24.dp)
                            )
                        }
                    }
                }
                if (hw.minFocusDistanceDiopters > 0f) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        NexGlassPill(
                            text = if (hud.proSettings.manualFocusEnabled) "MF" else "AF",
                            selected = hud.proSettings.manualFocusEnabled,
                            onClick = { viewModel.cameraController.updateProSettings { it.copy(manualFocusEnabled = !it.manualFocusEnabled) } }
                        )
                        Spacer(Modifier.width(8.dp))
                        Slider(
                            value = hud.proSettings.focusDistance.coerceIn(0f, hw.minFocusDistanceDiopters),
                            enabled = hud.proSettings.manualFocusEnabled,
                            onValueChange = { v -> viewModel.cameraController.updateProSettings { it.copy(focusDistance = v) } },
                            valueRange = 0f..hw.minFocusDistanceDiopters,
                            modifier = Modifier.weight(1f).height(24.dp)
                        )
                    }
                }
            }

            // White Balance & Toggles
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                WhiteBalancePreset.entries.forEach { wb ->
                    NexGlassPill(
                        text = wb.label,
                        selected = hud.proSettings.whiteBalance == wb,
                        onClick = { viewModel.cameraController.updateProSettings { it.copy(whiteBalance = wb) } }
                    )
                }
                NexGlassPill(
                    text = if (hud.proSettings.aeLocked) "AE Locked" else "AE Lock",
                    selected = hud.proSettings.aeLocked,
                    onClick = { viewModel.cameraController.updateProSettings { it.copy(aeLocked = !it.aeLocked) } }
                )
                NexGlassPill(
                    text = "Histogram",
                    selected = hud.showHistogram,
                    onClick = { viewModel.cameraController.toggleHistogram() }
                )
                NexGlassPill(
                    text = "Level",
                    selected = hud.showHorizonLevel,
                    onClick = { viewModel.cameraController.toggleHorizonLevel() }
                )
                NexGlassPill(
                    text = "Zebra",
                    selected = hud.showZebraClipping,
                    onClick = { viewModel.cameraController.toggleZebraClipping() }
                )
            }
        }
    }
}

@Composable
private fun VideoOptionsPanel(
    viewModel: NexCamViewModel,
    hasMicPerm: Boolean,
    onRequestMic: () -> Unit
) {
    val hud by viewModel.cameraController.hudState.collectAsStateWithLifecycle()
    val capReport by viewModel.capabilityManager.report.collectAsStateWithLifecycle()

    androidx.compose.runtime.LaunchedEffect(Unit) { viewModel.cameraController.refreshMicSource() }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color.Black.copy(alpha = 0.65f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.15f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "Device-Supported Video Qualities (Free Storage: ${capReport.availableStorageMb} MB)",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.8f)
            )
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                hud.supportedVideoQualities.forEach { q ->
                    NexGlassPill(
                        text = q.label,
                        selected = hud.selectedVideoQuality == q,
                        onClick = { viewModel.cameraController.setVideoQuality(q) }
                    )
                }
                NexGlassPill(
                    text = if (hud.videoStabilizationEnabled) "Stab ON" else "Stab OFF",
                    selected = hud.videoStabilizationEnabled,
                    onClick = { viewModel.cameraController.toggleVideoStabilization() }
                )
                NexGlassPill(
                    text = if (hud.videoAudioEnabled && hasMicPerm) "Mic ON" else "Mic OFF",
                    selected = hud.videoAudioEnabled && hasMicPerm,
                    onClick = {
                        if (!hasMicPerm) onRequestMic() else viewModel.cameraController.toggleVideoAudio()
                    }
                )
                if (hud.videoHdrSupported) {
                    NexGlassPill(
                        text = if (hud.videoHdr) "HDR 10-bit ON" else "HDR 10-bit",
                        selected = hud.videoHdr,
                        onClick = { viewModel.cameraController.toggleVideoHdr() }
                    )
                }
            }
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                hud.supportedVideoFps.forEach { f ->
                    NexGlassPill(text = f.label, selected = hud.videoFps == f, onClick = { viewModel.cameraController.setVideoFps(f) })
                }
            }
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                VideoBitrate.entries.forEach { b ->
                    NexGlassPill(text = b.label, selected = hud.videoBitrate == b, onClick = { viewModel.cameraController.setVideoBitrate(b) })
                }
            }
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                VideoSpecial.entries.forEach { m ->
                    NexGlassPill(text = m.label, selected = hud.videoSpecial == m, onClick = { viewModel.cameraController.setVideoSpecial(m) })
                }
            }
            if (hud.videoSpecial != VideoSpecial.NORMAL) {
                Text(hud.videoSpecial.note, style = MaterialTheme.typography.labelSmall, color = NexCyan)
            }
            Text(
                text = "Mic source: ${hud.micSource} (chosen by Android; plug in a mic and it switches by itself). " +
                    "FPS and bitrate are targets; the device may use the nearest value it supports.",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.6f)
            )
        }
    }
}

internal fun formatShutter(ns: Long): String {
    val seconds = ns / 1_000_000_000.0
    return if (seconds >= 0.25) {
        String.format(Locale.US, "%.1fs", seconds)
    } else {
        "1/${(1.0 / seconds).toInt().coerceAtLeast(1)}"
    }
}


/** Everything that used to crowd the viewfinder lives here, one tab at a time. */
@Composable
private fun CameraMenuSheet(
    viewModel: NexCamViewModel,
    hud: CameraHudState,
    capReport: DeviceCapabilityReport,
    previewView: PreviewView?,
    hasMicPerm: Boolean,
    onToggleVoice: () -> Unit,
    onRequestMic: () -> Unit,
    onOpenModes: () -> Unit,
    onOpenAi: () -> Unit,
    onClose: () -> Unit
) {
    var tab by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(0) }
    val controller = viewModel.cameraController
    val tabs = listOf("Quick", "Controls", "Filters", "Zoom", "Creative")

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .nexGlass(RoundedCornerShape(26.dp), baseAlpha = 0.70f)
            .padding(12.dp)
            .testTag("camera_menu"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                tabs.forEachIndexed { index, label ->
                    NexGlassPill(
                        text = label,
                        selected = tab == index,
                        onClick = { tab = index },
                        modifier = Modifier.testTag("menu_tab_${label.lowercase()}")
                    )
                }
            }
            IconButton(onClick = onClose, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Default.Close, contentDescription = "Close menu", tint = Color.White)
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 300.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            when (tab) {
                0 -> {
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        NexGlassPill(
                            text = "Flash " + hud.flash.name.lowercase().replaceFirstChar { it.uppercase() },
                            icon = Icons.Default.FlashOn,
                            selected = hud.flash != FlashSetting.OFF,
                            onClick = { controller.cycleFlash() }
                        )
                        NexGlassPill(
                            text = if (hud.timerSeconds == 0) "Timer" else "${hud.timerSeconds}s",
                            icon = Icons.Default.Timer,
                            selected = hud.timerSeconds > 0,
                            onClick = {
                                val next = when (hud.timerSeconds) { 0 -> 3; 3 -> 5; 5 -> 10; else -> 0 }
                                controller.setTimer(next)
                            },
                            modifier = Modifier.testTag("timer_button")
                        )
                        NexGlassPill(
                            text = hud.aspectRatio.label,
                            selected = hud.aspectRatio != AspectRatioOption.RATIO_4_3,
                            onClick = {
                                val entries = AspectRatioOption.entries
                                controller.setAspectRatio(entries[(hud.aspectRatio.ordinal + 1) % entries.size])
                            },
                            modifier = Modifier.testTag("aspect_ratio_button")
                        )
                        NexGlassPill(
                            text = hud.gridOverlay.label,
                            icon = Icons.Default.GridOn,
                            selected = hud.gridOverlay != GridOverlayType.NONE,
                            onClick = { controller.cycleGridOverlay() },
                            modifier = Modifier.testTag("grid_button")
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        NexGlassPill(
                            text = "HDR+",
                            icon = Icons.Default.HdrOn,
                            selected = hud.hdrComputationalEnabled,
                            onClick = { controller.toggleHdrComputational() }
                        )
                        NexGlassPill(
                            text = if (capReport.anySupportsRaw) "RAW" else "RAW N/A",
                            icon = Icons.Default.RawOn,
                            selected = hud.rawPlusJpeg,
                            onClick = { controller.toggleRawPlusJpeg() }
                        )
                        NexGlassPill(
                            text = if (hud.voiceShutterEnabled) "Voice ON" else "Voice",
                            icon = if (hud.voiceShutterEnabled) Icons.Default.Mic else Icons.Default.MicOff,
                            selected = hud.voiceShutterEnabled,
                            onClick = onToggleVoice,
                            modifier = Modifier.testTag("voice_shutter_button")
                        )
                        NexGlassPill(text = "Histogram", selected = hud.showHistogram, onClick = { controller.toggleHistogram() })
                        NexGlassPill(text = "RGB", selected = hud.showRgbHistogram, onClick = { controller.toggleRgbHistogram() })
                        NexGlassPill(text = "False colour", selected = hud.showFalseColor, onClick = { controller.toggleFalseColor() })
                        NexGlassPill(text = "Level", selected = hud.showHorizonLevel, onClick = { controller.toggleHorizonLevel() })
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        NexGlassPill(
                            text = if (hud.afLocked) "AF-L ON" else "AF-L",
                            selected = hud.afLocked,
                            onClick = { controller.toggleAfLock(previewView) }
                        )
                        NexGlassPill(
                            text = if (hud.proSettings.awbLocked) "AWB-L ON" else "AWB-L",
                            selected = hud.proSettings.awbLocked,
                            onClick = { controller.toggleAwbLock() }
                        )
                        NexGlassPill(
                            text = if (hud.proSettings.aeLocked) "AE-L ON" else "AE-L",
                            selected = hud.proSettings.aeLocked,
                            onClick = { controller.updateProSettings { it.copy(aeLocked = !it.aeLocked) } }
                        )
                        PhotoFormat.entries.forEach { f ->
                            NexGlassPill(
                                text = f.label,
                                selected = hud.photoFormat == f,
                                onClick = { controller.setPhotoFormat(f) }
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PhotoResolution.entries.forEach { r ->
                            NexGlassPill(
                                text = r.label,
                                selected = hud.photoResolution == r,
                                onClick = { controller.setPhotoResolution(r) }
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        NexGlassPill(text = "Modes", onClick = onOpenModes, modifier = Modifier.testTag("open_modes_pill"))
                        NexGlassPill(text = "AI Assistant", icon = Icons.Default.AutoAwesome, onClick = onOpenAi)
                        NexGlassPill(
                            text = "Keep original",
                            selected = hud.saveOriginalToo,
                            onClick = { controller.setSaveOriginalToo(!hud.saveOriginalToo) }
                        )
                    }
                }

                1 -> {
                    if (hud.captureTab == CaptureTab.PHOTO) {
                        CameraStyleSwitcher(
                            selected = hud.cameraStyle,
                            onSelect = { controller.setCameraStyle(it) },
                            modifier = Modifier.align(Alignment.CenterHorizontally)
                        )
                        NexGlassPill(
                            text = "Manual (Pro)",
                            icon = Icons.Default.Tune,
                            selected = hud.showProDrawer,
                            onClick = { controller.toggleProDrawer() },
                            modifier = Modifier.testTag("pro_drawer_toggle")
                        )
                        AnimatedVisibility(visible = hud.showProDrawer) {
                            ProManualControlsPanel(viewModel = viewModel)
                        }
                        when (hud.cameraStyle) {
                            CameraStyle.DSLR -> DslrPanel(viewModel = viewModel, hud = hud, previewView = previewView)
                            CameraStyle.ICAM -> IcamPanel(viewModel = viewModel, hud = hud)
                            CameraStyle.NEX -> Unit
                        }
                    } else {
                        VideoOptionsPanel(
                            viewModel = viewModel,
                            hasMicPerm = hasMicPerm,
                            onRequestMic = onRequestMic
                        )
                    }
                }

                2 -> FilterPicker(viewModel = viewModel)

                4 -> CreativePanel(hud = hud, controller = controller)

                else -> {
                    val safeMinZoom = hud.hardwareMinZoom.takeIf { it.isFinite() && it > 0f && it < 99f } ?: 1f
                    val safeMaxZoom = hud.uiMaxZoom.takeIf { it.isFinite() }?.coerceAtLeast(safeMinZoom + 1f) ?: (safeMinZoom + 1f)
                    Text(
                        text = String.format(Locale.US, "%.1fx · %s", hud.zoomRatio, hud.zoomStageLabel.label),
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White
                    )
                    // Logarithmic slider: equal thumb travel = equal perceived zoom change.
                    Slider(
                        value = ln(
                            (if (hud.smoothZoomEnabled) hud.zoomTargetRatio else hud.zoomRatio)
                                .takeIf { it.isFinite() }?.coerceIn(safeMinZoom, safeMaxZoom) ?: safeMinZoom
                        ),
                        onValueChange = { controller.setZoomRatio(exp(it)) },
                        valueRange = ln(safeMinZoom)..ln(safeMaxZoom),
                        colors = SliderDefaults.colors(thumbColor = NexElectricBlue, activeTrackColor = NexViolet),
                        modifier = Modifier.height(26.dp)
                    )
                    SmoothZoomRow(hud = hud, controller = controller)
                    if (hud.zoomRatio > hud.hardwareMaxZoom) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Warning, contentDescription = null, tint = NexAmber, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = "Beyond lens range ${String.format(Locale.US, "%.1f", hud.hardwareMaxZoom)}x — software crop, quality reduced",
                                style = MaterialTheme.typography.labelSmall,
                                color = NexAmber
                            )
                        }
                    }
                }
            }
        }
    }
}
