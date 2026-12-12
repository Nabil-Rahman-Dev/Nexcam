package com.example.feature.studio

import com.example.core.imaging.BgMode
import com.example.core.imaging.ExportFormat
import com.example.core.imaging.FaceInfo
import com.example.core.imaging.NexMlKit
import com.example.core.imaging.NexPortrait
import com.example.core.imaging.PersonMask
import com.example.core.imaging.PortraitEdit
import com.example.core.imaging.CollageLayout
import com.example.core.imaging.FrameStyle
import com.example.core.imaging.LocalAdjust
import com.example.core.imaging.MaskKind
import com.example.core.imaging.NexCollage
import com.example.core.imaging.NexLocalEdit
import com.example.core.imaging.NexOverlays
import com.example.core.imaging.NexRetouch
import com.example.core.imaging.OverlayItem
import com.example.core.imaging.OverlayKind
import com.example.core.imaging.RetouchKind
import com.example.core.imaging.RetouchOp
import com.example.core.imaging.DetailEdit
import com.example.core.imaging.NexDetailEdit
import com.example.core.imaging.ExportOptions
import android.app.Application
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import com.example.core.tools.NexSocial
import com.example.core.tools.SocialPreset
import com.example.core.video.NexCubeLut
import com.example.core.video.NexVideoProject
import com.example.core.video.Subtitle
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.ai.CloudAiEditTool
import com.example.core.ai.CloudVisionCritique
import com.example.core.ai.NexAiEngine
import com.example.core.ai.OfflineAiTool
import com.example.core.ai.OfflineVisionAudit
import com.example.core.camera.CaptureTab
import com.example.core.camera.HorizonSensorManager
import com.example.core.camera.HorizonState
import com.example.core.camera.NexCameraController
import com.example.core.camera.toSavedSettings
import com.example.core.capabilities.DeviceCapabilityManager
import com.example.core.data.AiJobHistoryEntity
import com.example.core.data.CustomPresetEntity
import com.example.core.data.EditProjectEntity
import com.example.core.data.FavoriteItemEntity
import com.example.core.data.GalleryMediaItem
import com.example.core.data.ImportedMediaEntity
import com.example.core.data.MediaExifDetails
import com.example.core.data.MediaGalleryRepository
import com.example.core.data.NexCamDatabase
import com.example.core.data.NexUserPreferences
import com.example.core.data.PreferencesRepository
import com.example.core.data.VaultMediaEntry
import com.example.core.imaging.ColorGradeParams
import com.example.core.imaging.CustomCubeLut
import com.example.core.imaging.GradeParamsJson
import com.example.core.imaging.LmcProfile
import com.example.core.imaging.LmcConfigImporter
import com.example.core.data.LookPrefs
import com.example.core.data.LmcProfileStore
import com.example.core.camera.CameraStyle
import com.example.core.camera.NexCameraFilters
import com.example.core.camera.CameraLooks
import com.example.core.imaging.NexComputationalPipeline
import com.example.core.imaging.NexPresetDefinition
import com.example.core.imaging.NexStyleCatalog
import com.example.core.imaging.NexTemplateCatalog
import com.example.core.imaging.NexTemplateDefinition
import com.example.core.imaging.TemplateEditState
import com.example.core.registry.NexFeatureRegistry
import com.example.core.registry.NexModeCatalog
import com.example.core.registry.ShootingModeDefinition
import com.example.core.security.NexKeystoreSecurity
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.content
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import android.os.SystemClock

data class ChatMessage(
    val id: Long = System.nanoTime(),
    val isUser: Boolean,
    val text: String,
    val suggestedModeId: String? = null
)

/** What a tap or drag on the Studio preview does. */
enum class StudioTool { NONE, CLONE_SOURCE, CLONE, HEAL, ERASE, MASK_BRUSH, MOVE_OVERLAY }

data class CollageState(
    val uris: List<String> = emptyList(),
    val layout: CollageLayout = CollageLayout.GRID_4,
    val gapFrac: Float = 0.02f,
    val background: Int = 0xFFFFFFFF.toInt(),
    val preview: Bitmap? = null,
    val busy: Boolean = false,
    val message: String? = null
)

data class StudioPhotoState(
    val portrait: PortraitEdit = PortraitEdit(),
    val faces: List<FaceInfo> = emptyList(),
    val personMask: PersonMask? = null,
    val portraitBusy: Boolean = false,
    val analysed: Boolean = false,
    val locals: List<LocalAdjust> = emptyList(),
    val selectedLocal: Int = -1,
    val retouchOps: List<RetouchOp> = emptyList(),
    val retouchRadius: Float = 0.03f,
    val cloneSource: Pair<Float, Float>? = null,
    val tool: StudioTool = StudioTool.NONE,
    val overlays: List<OverlayItem> = emptyList(),
    val selectedOverlayId: Long? = null,
    val frame: FrameStyle = FrameStyle.NONE,
    val sourceUri: String? = null,
    val originalBitmap: Bitmap? = null,
    val previewBitmap: Bitmap? = null,
    val gradeParams: ColorGradeParams = ColorGradeParams(),
    val selectedPreset: NexPresetDefinition? = null,
    val presetIntensity: Float = 1.0f,
    val customLut: CustomCubeLut? = null,
    val rotationDeg: Float = 0f,
    val cropFraction: Float = 1.0f,
    /** HSL, curves, dehaze, texture and geometry. Not part of undo/redo; use Reset detail. */
    val detail: DetailEdit = DetailEdit(),
    val selectedTemplate: NexTemplateDefinition = NexTemplateCatalog.allTemplates.first(),
    val templateEdit: TemplateEditState = NexTemplateCatalog.allTemplates.first().defaultEdit,
    val undoStack: List<ColorGradeParams> = emptyList(),
    val redoStack: List<ColorGradeParams> = emptyList(),
    val isRendering: Boolean = false,
    val statusMessage: String? = null
)

data class AiStudioState(
    val selectedUri: String? = null,
    val sourceBitmap: Bitmap? = null,
    val processedBitmap: Bitmap? = null,
    val processedLabel: String? = null,
    val isAiReconstructed: Boolean = false,
    val offlineAudit: OfflineVisionAudit? = null,
    val cloudCritique: CloudVisionCritique? = null,
    val isProcessing: Boolean = false,
    val errorMessage: String? = null,
    val chatMessages: List<ChatMessage> = listOf(
        ChatMessage(
            isUser = false,
            text = "Hello! I am NexBrain. Ask me about ISO, shutter speed, lighting, or attach a photo for cloud scene feedback (always opt-in)."
        )
    ),
    val pendingCloudAction: PendingCloudAction? = null
)

sealed interface PendingCloudAction {
    data class Chat(val prompt: String, val includeImage: Boolean) : PendingCloudAction
    data object VisionCritique : PendingCloudAction
    data class ImageEdit(val tool: CloudAiEditTool, val prompt: String) : PendingCloudAction
}

private const val MAX_BATCH = 100

class NexCamViewModel(application: Application) : AndroidViewModel(application) {

    val capabilityManager = DeviceCapabilityManager(application)
    val cameraController = NexCameraController(application, capabilityManager, viewModelScope)
    val horizonSensor = HorizonSensorManager(application)
    private val db = NexCamDatabase.getInstance(application)
    private val dao = db.dao()
    val prefsRepo = PreferencesRepository(application)
    val galleryRepo = MediaGalleryRepository(application, dao)
    private val aiEngine = NexAiEngine()
    val videoTransformer = VideoTransformerHelper(application)

    val featureEntries = NexFeatureRegistry.buildEntries()

    val userPreferences: StateFlow<NexUserPreferences> = prefsRepo.preferences
        .stateIn(viewModelScope, SharingStarted.Eagerly, NexUserPreferences())

    val horizonState: StateFlow<HorizonState> = horizonSensor.observeHorizon()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), HorizonState())

    val favorites: StateFlow<Set<String>> = dao.observeFavorites()
        .combine(MutableStateFlow(Unit)) { list, _ -> list.map { it.key }.toSet() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

    val customPresets: StateFlow<List<CustomPresetEntity>> = dao.observeCustomPresets()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val editProjects: StateFlow<List<EditProjectEntity>> = dao.observeEditProjects()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val aiHistory: StateFlow<List<AiJobHistoryEntity>> = dao.observeAiHistory()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val importedMedia = dao.observeImportedMedia()

    private val _galleryItems = MutableStateFlow<List<GalleryMediaItem>>(emptyList())
    val galleryItems: StateFlow<List<GalleryMediaItem>> = _galleryItems.asStateFlow()

    private val _similarGroups = MutableStateFlow<List<List<GalleryMediaItem>>>(emptyList())
    val similarGroups: StateFlow<List<List<GalleryMediaItem>>> = _similarGroups.asStateFlow()

    private val _vaultEntries = MutableStateFlow<List<VaultMediaEntry>>(emptyList())
    val vaultEntries: StateFlow<List<VaultMediaEntry>> = _vaultEntries.asStateFlow()

    private val _isVaultUnlocked = MutableStateFlow(false)
    val isVaultUnlocked: StateFlow<Boolean> = _isVaultUnlocked.asStateFlow()

    private val _studioPhoto = MutableStateFlow(StudioPhotoState())
    val studioPhoto: StateFlow<StudioPhotoState> = _studioPhoto.asStateFlow()

    private val _videoEditConfig = MutableStateFlow<VideoEditConfig?>(null)
    val videoEditConfig: StateFlow<VideoEditConfig?> = _videoEditConfig.asStateFlow()

    private val _videoExportState = MutableStateFlow<VideoExportState>(VideoExportState.Idle)
    val videoExportState: StateFlow<VideoExportState> = _videoExportState.asStateFlow()

    private val _aiState = MutableStateFlow(AiStudioState())
    val aiState: StateFlow<AiStudioState> = _aiState.asStateFlow()

    private val _recentModeIds = MutableStateFlow(listOf("mode_auto", "mode_pro", "mode_night", "mode_portrait"))
    val recentModeIds: StateFlow<List<String>> = _recentModeIds.asStateFlow()

    private var studioRenderJob: Job? = null
    private val chatHistory = mutableListOf<Content>()

    /** Latest rows of the imported/trashed table, so every reload keeps imports and trash state. */
    private var lastImported: List<ImportedMediaEntity> = emptyList()
    private var lastGradeChangeMs = 0L

    private val _vaultLockedUntilMs = MutableStateFlow(0L)
    val vaultLockedUntilMs: StateFlow<Long> = _vaultLockedUntilMs.asStateFlow()
    private var vaultFailedAttempts = 0

    // ---------------- Looks: DSLR picture styles, iCam photographic styles, LMC profiles ----------------

    val lmcStore = LmcProfileStore(application)
    private val _lmcProfiles = MutableStateFlow<List<LmcProfile>>(emptyList())
    val lmcProfiles: StateFlow<List<LmcProfile>> = _lmcProfiles.asStateFlow()
    private val _lookPrefs = MutableStateFlow(LookPrefs())
    val lookPrefs: StateFlow<LookPrefs> = _lookPrefs.asStateFlow()
    private val _lmcMessage = MutableStateFlow<String?>(null)
    val lmcMessage: StateFlow<String?> = _lmcMessage.asStateFlow()

    init {
        viewModelScope.launch {
            try {
                importedMedia.collect { imp ->
                    lastImported = imp
                    _galleryItems.value = galleryRepo.loadNexCamMedia(imp)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
            }
        }
        viewModelScope.launch {
            try {
                prefsRepo.preferences.collect { p ->
                    cameraController.setGeotagEnabled(p.allowLocationExif)
                    cameraController.setSelfieMirror(p.selfieMirror)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
            }
        }
        // "Remember last camera settings": restore once, then persist changes (debounced).
        viewModelScope.launch {
            try {
                val first = prefsRepo.preferences.first()
                if (first.rememberCameraSettings) {
                    cameraController.restoreSettings(prefsRepo.loadCameraSettings())
                }
                cameraController.hudState
                    .map { it.toSavedSettings() }
                    .distinctUntilChanged()
                    .collectLatest { saved ->
                        delay(600)
                        if (userPreferences.value.rememberCameraSettings) prefsRepo.saveCameraSettings(saved)
                    }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
            }
        }
        viewModelScope.launch {
            runCatching {
                val (attempts, until) = prefsRepo.loadVaultLockState()
                vaultFailedAttempts = attempts
                _vaultLockedUntilMs.value = until
            }
        }
        refreshVault()
    }

    fun refreshGallery() = reloadAllMedia()

    fun reloadAllMedia() {
        viewModelScope.launch {
            _galleryItems.value = galleryRepo.loadNexCamMedia(lastImported)
        }
    }

    fun onMediaCaptured(uri: Uri) {
        viewModelScope.launch {
            galleryRepo.importFromPhotoPicker(uri)
            _galleryItems.value = galleryRepo.loadNexCamMedia(lastImported)
        }
    }

    fun importMediaViaPicker(uri: Uri) {
        viewModelScope.launch {
            galleryRepo.importFromPhotoPicker(uri)
        }
    }

    fun toggleFavorite(key: String, itemType: String) {
        viewModelScope.launch {
            if (key in favorites.value) {
                dao.removeFavorite(key)
            } else {
                dao.addFavorite(FavoriteItemEntity(key, itemType, System.currentTimeMillis()))
            }
        }
    }

    private suspend fun trashInternal(uri: String) {
        val item = _galleryItems.value.firstOrNull { it.uri == uri }
        // Insert only if absent: REPLACE would overwrite the real mime type / name of imports.
        dao.insertImportedIfAbsent(
            ImportedMediaEntity(
                uriString = uri,
                displayName = item?.displayName ?: uri.substringAfterLast('/'),
                mimeType = item?.mimeType ?: "image/jpeg",
                isTrashed = true,
                addedAtMs = System.currentTimeMillis()
            )
        )
        dao.setMediaTrashed(uri, true)
    }

    fun moveToTrash(uri: String) {
        viewModelScope.launch { trashInternal(uri) }
    }

    fun deletePermanently(uri: String) {
        viewModelScope.launch {
            galleryRepo.deleteMediaPermanently(uri)
            reloadAllMedia()
        }
    }

    fun emptyTrash() {
        viewModelScope.launch {
            _galleryItems.value.filter { it.isTrashed }.forEach { galleryRepo.deleteMediaPermanently(it.uri) }
            reloadAllMedia()
        }
    }

    fun restoreFromTrash(uri: String) {
        viewModelScope.launch {
            dao.setMediaTrashed(uri, false)
        }
    }

    fun scanForSimilarImages() {
        viewModelScope.launch {
            _similarGroups.value = galleryRepo.findSimilarImageGroups(_galleryItems.value)
        }
    }

    suspend fun loadExif(uri: String): MediaExifDetails = galleryRepo.readExifDetails(uri)

    // ==================== VAULT ====================

    fun setVaultPin(pin: String) {
        viewModelScope.launch {
            prefsRepo.setVaultPinHash(NexKeystoreSecurity.createPinRecord(pin))
            _isVaultUnlocked.value = true
            refreshVault()
        }
    }

    /** Returns true when unlocked. While locked out after repeated failures it always returns false. */
    fun unlockVault(pin: String): Boolean {
        val now = System.currentTimeMillis()
        if (now < _vaultLockedUntilMs.value) return false
        val stored = userPreferences.value.vaultPinHash ?: return false
        val ok = NexKeystoreSecurity.verifyPin(pin, stored)
        if (ok) {
            vaultFailedAttempts = 0
            _vaultLockedUntilMs.value = 0L
            viewModelScope.launch {
                prefsRepo.saveVaultLockState(0, 0L)
                // Transparently upgrade old unsalted SHA-256 records to salted PBKDF2.
                if (NexKeystoreSecurity.isLegacyPinRecord(stored)) {
                    prefsRepo.setVaultPinHash(NexKeystoreSecurity.createPinRecord(pin))
                }
            }
            _isVaultUnlocked.value = true
            refreshVault()
        } else {
            vaultFailedAttempts++
            if (vaultFailedAttempts >= 5) {
                val seconds = (30L shl (vaultFailedAttempts - 5).coerceAtMost(5)).coerceAtMost(900L)
                _vaultLockedUntilMs.value = now + seconds * 1000L
            }
            val attempts = vaultFailedAttempts
            val until = _vaultLockedUntilMs.value
            viewModelScope.launch { prefsRepo.saveVaultLockState(attempts, until) }
        }
        return ok
    }

    fun lockVault() {
        _isVaultUnlocked.value = false
    }

    fun refreshVault() {
        viewModelScope.launch {
            _vaultEntries.value = galleryRepo.listVaultEntries()
        }
    }

    /** Encrypts the original into the vault and hides the plain copy by moving it to Trash. */
    fun movePhotoToVault(uri: String, onResult: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            val ok = galleryRepo.lockIntoPrivateVault(uri)
            if (ok) {
                trashInternal(uri)
                refreshVault()
            }
            onResult(ok)
        }
    }

    fun restoreVaultEntry(fileName: String, onResult: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            val uri = galleryRepo.exportVaultEntry(fileName)
            refreshVault()
            if (uri != null) reloadAllMedia()
            onResult(uri != null)
        }
    }

    suspend fun decryptVaultBitmap(fileName: String): Bitmap? = galleryRepo.decryptVaultBitmap(fileName)

    fun deleteVaultEntry(fileName: String) {
        viewModelScope.launch {
            galleryRepo.deleteVaultEntry(fileName)
            refreshVault()
        }
    }

    // ==================== MODES ====================

    fun activateShootingMode(mode: ShootingModeDefinition) {
        _recentModeIds.update { cur -> (listOf(mode.id) + cur).distinct().take(8) }
        cameraController.setCaptureTab(mode.captureTab)
        cameraController.setActiveMode(mode.id, mode.name, mode.recommendedPro)
    }

    // ==================== STUDIO PHOTO EDITOR ====================

    fun openPhotoInStudio(uri: String) {
        viewModelScope.launch {
            _studioPhoto.update { it.copy(isRendering = true, statusMessage = "Loading photo…") }
            val bmp = galleryRepo.loadBitmapFromUri(uri, maxDimension = 1400)
            if (bmp != null) {
                retouchBatches.clear(); cloneOffset = null; retouchCache = null; retouchCacheBase = null; retouchCacheOps = emptyList()
                _studioPhoto.value = StudioPhotoState(
                    sourceUri = uri,
                    originalBitmap = bmp,
                    previewBitmap = bmp
                )
            } else {
                _studioPhoto.update { it.copy(isRendering = false, statusMessage = "Could not decode image") }
            }
        }
    }

    fun updateGradeParams(transform: (ColorGradeParams) -> ColorGradeParams) {
        val current = _studioPhoto.value
        val nextParams = transform(current.gradeParams)
        // A slider drag fires dozens of updates; only the first of a gesture is an undo step.
        val now = SystemClock.elapsedRealtime()
        val newGesture = now - lastGradeChangeMs > 450L
        lastGradeChangeMs = now
        _studioPhoto.update {
            it.copy(
                undoStack = if (newGesture) (it.undoStack + current.gradeParams).takeLast(30) else it.undoStack,
                redoStack = if (newGesture) emptyList() else it.redoStack,
                gradeParams = nextParams
            )
        }
        scheduleStudioRender()
    }

    fun selectPreset(preset: NexPresetDefinition) {
        val current = _studioPhoto.value
        _studioPhoto.update {
            it.copy(
                undoStack = (it.undoStack + current.gradeParams).takeLast(30),
                redoStack = emptyList(),
                selectedPreset = preset,
                gradeParams = preset.params
            )
        }
        scheduleStudioRender()
    }

    fun setPresetIntensity(intensity: Float) {
        _studioPhoto.update { it.copy(presetIntensity = intensity.coerceIn(0f, 1f)) }
        scheduleStudioRender()
    }

    fun applyCubeLut(name: String, cubeContent: String): Boolean {
        val parsed = NexComputationalPipeline.parseCubeLut(name, cubeContent) ?: return false
        _studioPhoto.update { it.copy(customLut = parsed, statusMessage = "LUT loaded: $name (${parsed.size}³)") }
        scheduleStudioRender()
        return true
    }

    // ---- retouch, local masks, overlays ----

    private val retouchBatches = ArrayList<Int>()
    private var cloneOffset: Pair<Float, Float>? = null
    private val pendingErase = ArrayList<RetouchOp>()
    private val pendingStroke = ArrayList<Pair<Float, Float>>()
    private var retouchCache: Bitmap? = null
    private var retouchCacheOps: List<RetouchOp> = emptyList()
    private var retouchCacheBase: Bitmap? = null

    private fun retouchAllowed(s: StudioPhotoState) =
        s.rotationDeg == 0f && s.cropFraction >= 0.99f && !s.detail.hasGeometry

    private fun say(msg: String) { _studioPhoto.update { it.copy(statusMessage = msg) } }

    fun setStudioTool(tool: StudioTool) {
        val s = _studioPhoto.value
        if (tool in setOf(StudioTool.CLONE_SOURCE, StudioTool.CLONE, StudioTool.HEAL, StudioTool.ERASE) && !retouchAllowed(s)) {
            say("Retouch works on the uncropped photo. Reset rotation, crop and geometry first.")
            return
        }
        if (tool == StudioTool.CLONE_SOURCE) cloneOffset = null
        _studioPhoto.update { it.copy(tool = tool, statusMessage = null) }
    }

    fun setRetouchRadius(r: Float) { _studioPhoto.update { it.copy(retouchRadius = r.coerceIn(0.01f, 0.12f)) } }

    private fun addRetouch(ops: List<RetouchOp>) {
        if (ops.isEmpty()) return
        retouchBatches.add(ops.size)
        _studioPhoto.update { it.copy(retouchOps = it.retouchOps + ops) }
        scheduleStudioRender()
    }

    fun undoRetouch() {
        val n = retouchBatches.removeLastOrNull() ?: return
        _studioPhoto.update { it.copy(retouchOps = it.retouchOps.dropLast(n)) }
        scheduleStudioRender()
    }

    fun clearRetouch() {
        retouchBatches.clear()
        _studioPhoto.update { it.copy(retouchOps = emptyList()) }
        scheduleStudioRender()
    }

    /** [nx], [ny] are 0..1 positions on the photo. */
    fun studioTap(nx: Float, ny: Float) {
        val s = _studioPhoto.value
        when (s.tool) {
            StudioTool.CLONE_SOURCE -> {
                cloneOffset = null
                _studioPhoto.update { it.copy(cloneSource = nx to ny, tool = StudioTool.CLONE, statusMessage = "Source set. Now tap where to paint.") }
            }
            StudioTool.CLONE -> {
                val src = s.cloneSource ?: return
                val off = cloneOffset ?: ((src.first - nx) to (src.second - ny)).also { cloneOffset = it }
                addRetouch(listOf(RetouchOp(RetouchKind.CLONE, nx, ny, s.retouchRadius, nx + off.first, ny + off.second)))
            }
            StudioTool.HEAL -> addRetouch(listOf(RetouchOp(RetouchKind.HEAL, nx, ny, s.retouchRadius)))
            StudioTool.MOVE_OVERLAY -> {
                val id = s.selectedOverlayId ?: return
                updateOverlay(id) { it.copy(x = nx.coerceIn(0f, 1f), y = ny.coerceIn(0f, 1f)) }
            }
            else -> Unit
        }
    }

    fun studioDragStart(nx: Float, ny: Float) {
        pendingErase.clear(); pendingStroke.clear()
        studioDragMove(nx, ny)
    }

    fun studioDragMove(nx: Float, ny: Float) {
        val s = _studioPhoto.value
        when (s.tool) {
            StudioTool.ERASE -> {
                val last = pendingErase.lastOrNull()
                if (last == null || kotlin.math.hypot(last.x - nx, last.y - ny) >= s.retouchRadius * 0.8f) {
                    pendingErase.add(RetouchOp(RetouchKind.HEAL, nx, ny, s.retouchRadius))
                }
            }
            StudioTool.MASK_BRUSH -> pendingStroke.add(nx.coerceIn(0f, 1f) to ny.coerceIn(0f, 1f))
            StudioTool.MOVE_OVERLAY -> studioTap(nx, ny)
            else -> Unit
        }
    }

    fun studioDragEnd() {
        val s = _studioPhoto.value
        when (s.tool) {
            StudioTool.ERASE -> { addRetouch(pendingErase.toList()); pendingErase.clear() }
            StudioTool.MASK_BRUSH -> {
                val idx = s.selectedLocal
                if (pendingStroke.isNotEmpty() && idx in s.locals.indices && s.locals[idx].kind == MaskKind.BRUSH) {
                    val stroke = pendingStroke.toList()
                    updateLocal(idx) { it.copy(strokes = it.strokes + listOf(stroke)) }
                }
                pendingStroke.clear()
            }
            else -> Unit
        }
    }

    // ---- on-device AI: faces, skin, background ----

    /** Detects faces and the person matte on the preview-size photo. Runs fully on the phone. */
    fun analysePortrait() {
        val bmp = _studioPhoto.value.originalBitmap ?: return
        viewModelScope.launch {
            _studioPhoto.update { it.copy(portraitBusy = true, statusMessage = "Analysing people…") }
            val faces = try { NexMlKit.detectFaces(bmp) } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
            val mask = try { NexMlKit.segmentPerson(bmp) } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
            _studioPhoto.update {
                it.copy(
                    faces = faces ?: emptyList(),
                    personMask = mask,
                    portraitBusy = false,
                    analysed = faces != null || mask != null,
                    statusMessage = when {
                        faces == null && mask == null -> "On-device AI is not available on this phone right now"
                        faces?.isEmpty() == true -> "No faces found" + if (mask != null) ". Background tools may still work." else ""
                        else -> "${faces?.size ?: 0} face(s) found" + if (mask == null) " (background tools unavailable)" else ""
                    }
                )
            }
            scheduleStudioRender()
        }
    }

    fun updatePortrait(transform: (PortraitEdit) -> PortraitEdit) {
        _studioPhoto.update { it.copy(portrait = transform(it.portrait)) }
        scheduleStudioRender()
    }

    /** Saves a transparent PNG of the person. Needs the uncropped photo. */
    fun saveCutOut() {
        val s = _studioPhoto.value
        val uri = s.sourceUri ?: return
        val mask = s.personMask
        if (mask == null) { say("Tap Analyse people first"); return }
        if (!retouchAllowed(s)) { say("Cut-out works on the uncropped photo. Reset rotation, crop and geometry first."); return }
        viewModelScope.launch {
            _studioPhoto.update { it.copy(portraitBusy = true, statusMessage = "Cutting out…") }
            val clean = s.copy(portrait = s.portrait.copy(bgMode = BgMode.NONE), overlays = emptyList(), frame = FrameStyle.NONE)
            val rendered = renderFullResolution(clean, uri)
            val result = rendered?.let { NexPortrait.cutOutBitmap(it, mask) }
            val saved = result?.let { galleryRepo.saveEditedBitmap(it, prefix = "CUTOUT", opts = ExportOptions(format = ExportFormat.PNG)) }
            result?.recycle()
            _studioPhoto.update {
                it.copy(portraitBusy = false, statusMessage = if (saved != null) "Cut-out PNG saved to DCIM/NexCam" else "Could not save the cut-out")
            }
            if (saved != null) reloadAllMedia()
        }
    }

    // ---- gallery: photos that contain faces ----

    private val _faceCounts = MutableStateFlow<Map<String, Int>>(emptyMap())
    val faceCounts: StateFlow<Map<String, Int>> = _faceCounts.asStateFlow()
    private val _faceScanStatus = MutableStateFlow<String?>(null)
    val faceScanStatus: StateFlow<String?> = _faceScanStatus.asStateFlow()

    /** Scans the newest photos on the phone for faces. It finds photos with people; it does not recognise who they are. */
    fun scanForFaces() {
        viewModelScope.launch {
            val photos = _galleryItems.value.filter { !it.isVideo && !it.isTrashed }.take(150)
            val found = HashMap<String, Int>()
            photos.forEachIndexed { i, item ->
                _faceScanStatus.value = "Scanning ${i + 1}/${photos.size}…"
                val bmp = galleryRepo.loadBitmapFromUri(item.uri, maxDimension = 640)
                if (bmp != null) {
                    val n = try { NexMlKit.detectFaces(bmp).size } catch (e: CancellationException) { throw e } catch (_: Exception) { 0 }
                    if (n > 0) found[item.uri] = n
                    bmp.recycle()
                }
            }
            _faceCounts.value = found
            _faceScanStatus.value = "Found people in ${found.size} of ${photos.size} photos"
        }
    }

    fun addLocal(kind: MaskKind) {
        val l = when (kind) {
            MaskKind.LINEAR -> LocalAdjust(kind = kind, size = 0.2f, exposure = 0.3f)
            MaskKind.RADIAL -> LocalAdjust(kind = kind, size = 0.3f, exposure = 0.3f)
            MaskKind.BRUSH -> LocalAdjust(kind = kind, exposure = 0.3f)
        }
        _studioPhoto.update {
            it.copy(
                locals = it.locals + l,
                selectedLocal = it.locals.size,
                tool = if (kind == MaskKind.BRUSH) StudioTool.MASK_BRUSH else StudioTool.NONE,
                statusMessage = if (kind == MaskKind.BRUSH) "Paint on the preview with your finger." else null
            )
        }
        scheduleStudioRender()
    }

    fun selectLocal(i: Int) {
        _studioPhoto.update {
            val sel = if (i in it.locals.indices) i else -1
            it.copy(selectedLocal = sel, tool = if (sel >= 0 && it.locals[sel].kind == MaskKind.BRUSH) StudioTool.MASK_BRUSH else StudioTool.NONE)
        }
    }

    fun updateLocal(i: Int, transform: (LocalAdjust) -> LocalAdjust) {
        _studioPhoto.update {
            if (i !in it.locals.indices) it
            else it.copy(locals = it.locals.toMutableList().also { l -> l[i] = transform(l[i]) })
        }
        scheduleStudioRender()
    }

    fun removeLocal(i: Int) {
        _studioPhoto.update {
            if (i !in it.locals.indices) it
            else it.copy(locals = it.locals.filterIndexed { k, _ -> k != i }, selectedLocal = -1, tool = StudioTool.NONE)
        }
        scheduleStudioRender()
    }

    fun addOverlay(kind: OverlayKind, text: String) {
        val item = OverlayItem(id = System.nanoTime(), kind = kind, text = text, sizeFrac = if (kind == OverlayKind.STICKER) 0.16f else 0.1f)
        _studioPhoto.update { it.copy(overlays = it.overlays + item, selectedOverlayId = item.id) }
        scheduleStudioRender()
    }

    fun selectOverlay(id: Long?) { _studioPhoto.update { it.copy(selectedOverlayId = id) } }

    fun updateOverlay(id: Long, transform: (OverlayItem) -> OverlayItem) {
        _studioPhoto.update { s -> s.copy(overlays = s.overlays.map { if (it.id == id) transform(it) else it }) }
        scheduleStudioRender()
    }

    fun removeOverlay(id: Long) {
        _studioPhoto.update { s ->
            s.copy(overlays = s.overlays.filter { it.id != id }, selectedOverlayId = if (s.selectedOverlayId == id) null else s.selectedOverlayId)
        }
        scheduleStudioRender()
    }

    /** Moves a layer one step; +1 brings it forward (drawn later, on top). */
    fun moveOverlayLayer(id: Long, delta: Int) {
        _studioPhoto.update { s ->
            val i = s.overlays.indexOfFirst { it.id == id }
            val j = i + delta
            if (i < 0 || j !in s.overlays.indices) s
            else s.copy(overlays = s.overlays.toMutableList().also { l -> val t = l[i]; l[i] = l[j]; l[j] = t })
        }
        scheduleStudioRender()
    }

    fun setFrame(frame: FrameStyle) {
        _studioPhoto.update { it.copy(frame = frame) }
        scheduleStudioRender()
    }

    // ---- collage ----

    private val _collage = MutableStateFlow(CollageState())
    val collage: StateFlow<CollageState> = _collage.asStateFlow()
    private var collageBitmaps: List<Bitmap> = emptyList()

    fun setCollageImages(uris: List<String>) {
        viewModelScope.launch {
            val picked = uris.take(6)
            _collage.update { it.copy(uris = picked, busy = true, message = null) }
            collageBitmaps = picked.mapNotNull { galleryRepo.loadBitmapFromUri(it, maxDimension = 1000) }
            renderCollagePreview()
        }
    }

    fun updateCollage(transform: (CollageState) -> CollageState) {
        _collage.update(transform)
        viewModelScope.launch { renderCollagePreview() }
    }

    private suspend fun renderCollagePreview() {
        val c = _collage.value
        val bmp = if (collageBitmaps.isEmpty()) null else NexCollage.render(collageBitmaps, c.layout, 900, c.gapFrac, c.background)
        _collage.update { it.copy(preview = bmp, busy = false) }
    }

    fun exportCollage() {
        val c = _collage.value
        if (c.uris.isEmpty()) return
        viewModelScope.launch {
            _collage.update { it.copy(busy = true, message = "Rendering collage…") }
            val full = c.uris.mapNotNull { galleryRepo.loadBitmapFromUri(it, maxDimension = 2000) }
            val rendered = try {
                NexCollage.render(full, c.layout, 2400, c.gapFrac, c.background)
            } catch (_: OutOfMemoryError) { null }
            full.forEach { if (!it.isRecycled) it.recycle() }
            val uri = rendered?.let { galleryRepo.saveEditedBitmap(it, prefix = "COLLAGE", opts = _exportOptions.value) }
            rendered?.recycle()
            _collage.update { it.copy(busy = false, message = if (uri != null) "Collage saved to DCIM/NexCam" else "Could not save the collage") }
            if (uri != null) reloadAllMedia()
        }
    }

    fun updateDetail(transform: (DetailEdit) -> DetailEdit) {
        _studioPhoto.update { it.copy(detail = transform(it.detail)) }
        scheduleStudioRender()
    }

    fun resetDetail() {
        _studioPhoto.update { it.copy(detail = DetailEdit()) }
        scheduleStudioRender()
    }

    fun setRotationAndCrop(rotationDeg: Float, cropFraction: Float) {
        _studioPhoto.update { it.copy(rotationDeg = rotationDeg, cropFraction = cropFraction) }
        scheduleStudioRender()
    }

    fun undoStudioEdit() {
        val s = _studioPhoto.value
        val prev = s.undoStack.lastOrNull() ?: return
        _studioPhoto.update {
            it.copy(
                gradeParams = prev,
                undoStack = it.undoStack.dropLast(1),
                redoStack = it.redoStack + s.gradeParams
            )
        }
        scheduleStudioRender()
    }

    fun redoStudioEdit() {
        val s = _studioPhoto.value
        val next = s.redoStack.lastOrNull() ?: return
        _studioPhoto.update {
            it.copy(
                gradeParams = next,
                redoStack = it.redoStack.dropLast(1),
                undoStack = it.undoStack + s.gradeParams
            )
        }
        scheduleStudioRender()
    }

    fun resetStudioEdits() {
        _studioPhoto.update {
            it.copy(
                gradeParams = ColorGradeParams(),
                selectedPreset = null,
                presetIntensity = 1f,
                customLut = null,
                rotationDeg = 0f,
                cropFraction = 1f,
                detail = DetailEdit(),
                portrait = PortraitEdit(),
                locals = emptyList(),
                selectedLocal = -1,
                retouchOps = emptyList(),
                cloneSource = null,
                tool = StudioTool.NONE,
                overlays = emptyList(),
                selectedOverlayId = null,
                frame = FrameStyle.NONE,
                previewBitmap = it.originalBitmap
            )
        }
    }

    private fun paramsToJson(params: ColorGradeParams): String = GradeParamsJson.toJson(params)

    private fun jsonToParams(json: String): ColorGradeParams = GradeParamsJson.fromJson(json)

    fun saveCustomPreset(name: String) {
        if (name.isBlank()) return
        val json = paramsToJson(_studioPhoto.value.gradeParams)
        viewModelScope.launch {
            dao.upsertCustomPreset(
                CustomPresetEntity(
                    id = "custom_${System.currentTimeMillis()}",
                    name = name.trim(),
                    category = "Custom",
                    paramsJson = json,
                    createdAtMs = System.currentTimeMillis()
                )
            )
            _studioPhoto.update { it.copy(statusMessage = "Saved custom preset '${name.trim()}'") }
        }
    }

    fun deleteCustomPreset(id: String) {
        viewModelScope.launch { dao.deleteCustomPreset(id) }
    }

    fun applyCustomPreset(entity: CustomPresetEntity) {
        try {
            val params = jsonToParams(entity.paramsJson)
            updateGradeParams { params }
        } catch (_: Exception) {
        }
    }

    fun selectTemplate(template: NexTemplateDefinition) {
        _studioPhoto.update { it.copy(selectedTemplate = template, templateEdit = template.defaultEdit) }
    }

    fun updateTemplateEdit(transform: (TemplateEditState) -> TemplateEditState) {
        _studioPhoto.update { it.copy(templateEdit = transform(it.templateEdit)) }
    }

    fun renderAndExportTemplate() {
        val state = _studioPhoto.value
        val base = state.previewBitmap ?: state.originalBitmap ?: return
        viewModelScope.launch {
            _studioPhoto.update { it.copy(isRendering = true, statusMessage = "Rendering template…") }
            val out = NexComputationalPipeline.renderTemplate(getApplication(), base, state.selectedTemplate, state.templateEdit)
            val uri = galleryRepo.saveEditedBitmap(out, prefix = "TPL")
            _studioPhoto.update {
                it.copy(
                    isRendering = false,
                    previewBitmap = out,
                    statusMessage = if (uri != null) "Template exported to DCIM/NexCam" else "Template export failed"
                )
            }
            if (uri != null) reloadAllMedia()
        }
    }

    fun exportEditedPhoto() {
        val state = _studioPhoto.value
        val fallback = state.previewBitmap ?: state.originalBitmap ?: return
        viewModelScope.launch {
            _studioPhoto.update { it.copy(isRendering = true, statusMessage = "Rendering full-resolution copy…") }
            // The editor works on a ~1400px proxy for speed; re-run the edit on the real file so the
            // exported copy keeps its full resolution.
            val rendered = state.sourceUri?.let { renderFullResolution(state, it) }
            val out = rendered ?: fallback
            val uri = galleryRepo.saveEditedBitmap(out, prefix = "EDIT", opts = _exportOptions.value, copyExifFrom = state.sourceUri)
            if (rendered != null && rendered !== fallback) rendered.recycle()
            if (uri != null && state.sourceUri != null) {
                dao.upsertEditProject(
                    EditProjectEntity(
                        id = "proj_${System.currentTimeMillis()}",
                        sourceUri = state.sourceUri,
                        title = state.selectedPreset?.name ?: "Custom Grade",
                        presetId = state.selectedPreset?.id,
                        paramsJson = paramsToJson(state.gradeParams),
                        rotationDeg = state.rotationDeg,
                        updatedAtMs = System.currentTimeMillis()
                    )
                )
            }
            _studioPhoto.update {
                it.copy(
                    isRendering = false,
                    statusMessage = when {
                        uri == null -> "Export failed"
                        rendered != null -> "Saved full-resolution copy to DCIM/NexCam"
                        else -> "Saved preview-resolution copy to DCIM/NexCam"
                    }
                )
            }
            if (uri != null) reloadAllMedia()
        }
    }

    private suspend fun renderFullResolution(state: StudioPhotoState, uri: String): Bitmap? {
        return try {
            val full = galleryRepo.loadBitmapFromUri(uri, maxDimension = 4096) ?: return null
            val retouched = NexRetouch.apply(full, state.retouchOps)
            val portraited = NexPortrait.apply(retouched, state.portrait, state.faces, state.personMask)
            val geo = NexDetailEdit.transform(portraited, state.detail)
            val cropped = if (state.rotationDeg != 0f || state.cropFraction < 0.99f) {
                NexComputationalPipeline.cropAndRotate(geo, state.rotationDeg, state.cropFraction)
            } else geo
            val graded = NexComputationalPipeline.applyColorGrade(
                source = cropped,
                params = state.gradeParams,
                intensity = state.presetIntensity,
                customLut = state.customLut
            )
            val detailed = NexDetailEdit.apply(graded, state.detail)
            val localed = NexLocalEdit.apply(detailed, state.locals)
            NexOverlays.draw(localed, state.overlays, state.frame)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        } catch (_: OutOfMemoryError) {
            null
        }
    }

    private fun scheduleStudioRender() {
        val base = _studioPhoto.value.originalBitmap ?: return
        studioRenderJob?.cancel()
        studioRenderJob = viewModelScope.launch {
            _studioPhoto.update { it.copy(isRendering = true) }
            val state = _studioPhoto.value
            val retouched = if (state.retouchOps.isEmpty()) base else {
                if (retouchCacheBase !== base || retouchCacheOps != state.retouchOps) {
                    retouchCache = NexRetouch.apply(base, state.retouchOps)
                    retouchCacheOps = state.retouchOps
                    retouchCacheBase = base
                }
                retouchCache ?: base
            }
            val portraited = NexPortrait.apply(retouched, state.portrait, state.faces, state.personMask)
            val geo = NexDetailEdit.transform(portraited, state.detail)
            val cropped = if (state.rotationDeg != 0f || state.cropFraction < 0.99f) {
                NexComputationalPipeline.cropAndRotate(geo, state.rotationDeg, state.cropFraction)
            } else geo
            val graded = NexComputationalPipeline.applyColorGrade(
                source = cropped,
                params = state.gradeParams,
                intensity = state.presetIntensity,
                customLut = state.customLut
            )
            val detailed = NexDetailEdit.apply(graded, state.detail)
            val localed = NexLocalEdit.apply(detailed, state.locals)
            val finished = NexOverlays.draw(localed, state.overlays, state.frame)
            _studioPhoto.update { it.copy(previewBitmap = finished, isRendering = false) }
        }
    }

    // ==================== EXPORT ====================

    private val _exportOptions = MutableStateFlow(ExportOptions())
    val exportOptions: StateFlow<ExportOptions> = _exportOptions.asStateFlow()

    private val _exportStatus = MutableStateFlow<String?>(null)
    val exportStatus: StateFlow<String?> = _exportStatus.asStateFlow()

    init {
        viewModelScope.launch { _exportOptions.value = prefsRepo.loadExportOptions() }
    }

    fun updateExportOptions(transform: (ExportOptions) -> ExportOptions) {
        val next = transform(_exportOptions.value)
        _exportOptions.value = next
        viewModelScope.launch { prefsRepo.saveExportOptions(next) }
    }

    /** Re-exports photos with the saved export options. Videos are skipped. At most [MAX_BATCH] per run. */
    fun exportPhotos(uris: List<String>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val batch = uris.take(MAX_BATCH)
            val opts = _exportOptions.value
            var ok = 0
            batch.forEachIndexed { i, u ->
                _exportStatus.value = "Exporting ${i + 1}/${batch.size}…"
                if (galleryRepo.exportMediaItem(u, opts) != null) ok++
            }
            _exportStatus.value = "Exported $ok of ${batch.size} to DCIM/NexCam" +
                if (uris.size > batch.size) " (limit ${MAX_BATCH} per run)" else ""
            if (ok > 0) reloadAllMedia()
        }
    }

    fun clearExportStatus() { _exportStatus.value = null }

    // ==================== LOOKS & LMC ====================

    init { startLookEngine() }

    private fun startLookEngine() {
        viewModelScope.launch {
            try {
                _lookPrefs.value = prefsRepo.loadLookPrefs()
                _lmcProfiles.value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { lmcStore.list() }
                recomputeLook()
                cameraController.hudState
                    .map { it.cameraStyle }
                    .distinctUntilChanged()
                    .collect { recomputeLook() }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
            }
        }
    }

    /** Combines the style of the active viewfinder with the optional LMC profile into one capture look. */
    private fun recomputeLook() {
        val prefs = _lookPrefs.value
        val style = cameraController.hudState.value.cameraStyle
        var base = ColorGradeParams()
        val labels = ArrayList<String>()
        when (style) {
            CameraStyle.DSLR -> CameraLooks.findDslr(prefs.dslrStyleId)?.let {
                base = it.params
                labels += it.name
            }
            CameraStyle.ICAM -> {
                val st = CameraLooks.findIphone(prefs.iphoneStyleId)
                val tone = prefs.tonePct / 100f
                val warm = prefs.warmthPct / 100f
                val adjust = ColorGradeParams(exposureEv = tone * 0.3f, shadows = tone * 0.25f, warmth = warm * 0.4f)
                base = CameraLooks.combine(st?.params ?: ColorGradeParams(), adjust)
                st?.let { labels += it.name }
            }
            CameraStyle.NEX -> Unit
        }
        // Extra DSLR sharpening on top of the picture style.
        if (style == CameraStyle.DSLR && prefs.sharpnessPct > 0) {
            base = CameraLooks.combine(base, ColorGradeParams(sharpness = prefs.sharpnessPct / 100f * 0.6f))
            labels += "Sharp ${prefs.sharpnessPct}%"
        }
        // One-tap colour filter (75 available), scaled by its intensity.
        NexCameraFilters.find(prefs.filterId)?.let { filter ->
            base = CameraLooks.combine(base, CameraLooks.scale(filter.params, prefs.filterIntensityPct / 100f))
            labels += filter.name
        }
        val lmc = prefs.lmcName?.let { n -> _lmcProfiles.value.firstOrNull { it.name == n } }
        if (lmc != null) {
            base = CameraLooks.combine(base, CameraLooks.scale(lmc.params, prefs.lmcStrengthPct / 100f))
            labels += "LMC ${lmc.name}"
        }
        if (CameraLooks.isNeutral(base)) {
            cameraController.setCaptureLook(null, null)
        } else {
            cameraController.setCaptureLook(base, labels.joinToString(" + "))
        }
    }

    private fun updateLookPrefs(transform: (LookPrefs) -> LookPrefs) {
        val next = transform(_lookPrefs.value)
        _lookPrefs.value = next
        recomputeLook()
        viewModelScope.launch { runCatching { prefsRepo.saveLookPrefs(next) } }
    }

    fun setDslrStyle(id: String) = updateLookPrefs { it.copy(dslrStyleId = id) }
    fun setIphoneStyle(id: String) = updateLookPrefs { it.copy(iphoneStyleId = id) }
    fun setIcamTone(pct: Int) = updateLookPrefs { it.copy(tonePct = pct.coerceIn(-100, 100)) }
    fun setIcamWarmth(pct: Int) = updateLookPrefs { it.copy(warmthPct = pct.coerceIn(-100, 100)) }
    fun selectLmcProfile(name: String?) = updateLookPrefs { it.copy(lmcName = name) }
    fun selectFilter(id: String?) = updateLookPrefs { it.copy(filterId = id) }
    fun setFilterIntensity(pct: Int) = updateLookPrefs { it.copy(filterIntensityPct = pct.coerceIn(0, 100)) }
    fun setDslrSharpness(pct: Int) = updateLookPrefs { it.copy(sharpnessPct = pct.coerceIn(0, 100)) }
    fun setLmcStrength(pct: Int) = updateLookPrefs { it.copy(lmcStrengthPct = pct.coerceIn(0, 100)) }

    fun clearLmcMessage() { _lmcMessage.value = null }

    fun importLmcConfig(uri: android.net.Uri) {
        viewModelScope.launch {
            val app = getApplication<Application>()
            val result = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                try {
                    val displayName = runCatching {
                        app.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                            if (c.moveToFirst()) c.getString(0) else null
                        }
                    }.getOrNull() ?: "LMC profile"
                    val name = displayName.substringBeforeLast('.').ifBlank { "LMC profile" }
                    val stream = app.contentResolver.openInputStream(uri)
                        ?: return@withContext Result.failure<LmcProfile>(IllegalStateException("Cannot open the file"))
                    val parsed = LmcConfigImporter.parse(stream, name)
                    Result.success(lmcStore.save(parsed))
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Result.failure<LmcProfile>(e)
                }
            }
            result.onSuccess { saved ->
                _lmcProfiles.value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { lmcStore.list() }
                _lmcMessage.value = if (saved.recognizedCount == 0) {
                    "Imported \"${saved.name}\", but none of its ${saved.totalSettings} settings describe the colour look, so it has no visible effect."
                } else {
                    "Imported \"${saved.name}\": ${saved.recognizedCount} of ${saved.totalSettings} settings applied as a look."
                }
                if (saved.recognizedCount > 0) selectLmcProfile(saved.name)
            }.onFailure { e ->
                _lmcMessage.value = "Import failed: ${e.message ?: "unknown error"}"
            }
        }
    }

    fun deleteLmcProfile(name: String) {
        viewModelScope.launch {
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { lmcStore.delete(name) }
            _lmcProfiles.value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { lmcStore.list() }
            if (_lookPrefs.value.lmcName == name) selectLmcProfile(null)
        }
    }

    // ==================== STUDIO VIDEO EDITOR ====================

    fun openVideoInStudio(uri: String) {
        _videoEditConfig.value = VideoEditConfig(sourceUri = uri)
        _videoExportState.value = VideoExportState.Idle
    }

    fun updateVideoEditConfig(transform: (VideoEditConfig) -> VideoEditConfig) {
        _videoEditConfig.update { current -> current?.let(transform) }
    }

    fun exportEditedVideo() {
        val cfg = _videoEditConfig.value ?: return
        videoTransformer.startExport(cfg) { state ->
            _videoExportState.value = state
            if (state is VideoExportState.Success) {
                com.example.core.tools.NexExportLog.record(getApplication(), "VIDEO_EDIT", "MP4", state.outputUri)
                reloadAllMedia()
            }
        }
    }

    fun cancelVideoExport() {
        videoTransformer.cancelExport()
        _videoExportState.value = VideoExportState.Idle
    }

    // ==================== MOVIE MAKER (merge / reverse / fades / text / music / voice / LUT) ====================

    val movieExporter = MovieExporter(application)
    private val voiceRecorder = VoiceRecorder(application)

    private val _movie = MutableStateFlow(MovieProject())
    val movie: StateFlow<MovieProject> = _movie.asStateFlow()

    private val _movieExport = MutableStateFlow<VideoExportState>(VideoExportState.Idle)
    val movieExport: StateFlow<VideoExportState> = _movieExport.asStateFlow()

    private val _voiceRecording = MutableStateFlow(false)
    val voiceRecording: StateFlow<Boolean> = _voiceRecording.asStateFlow()

    private val _movieNotice = MutableStateFlow<String?>(null)
    val movieNotice: StateFlow<String?> = _movieNotice.asStateFlow()

    fun updateMovie(transform: (MovieProject) -> MovieProject) { _movie.update(transform) }

    fun addMovieClips(uris: List<String>) {
        viewModelScope.launch {
            val added = withContext(Dispatchers.IO) {
                uris.map { MovieClip(it, movieExporter.clipDurationMs(it)) }.filter { it.durationMs > 0L }
            }
            _movie.update { cur ->
                cur.copy(clips = (cur.clips + added).take(NexVideoProject.MAX_CLIPS))
            }
            if (added.size < uris.size) _movieNotice.value = "Some clips could not be read and were skipped."
        }
    }

    fun removeMovieClip(index: Int) {
        _movie.update { cur -> cur.copy(clips = cur.clips.filterIndexed { i, _ -> i != index }) }
    }

    fun moveMovieClip(index: Int, delta: Int) {
        _movie.update { cur ->
            val to = index + delta
            if (index !in cur.clips.indices || to !in cur.clips.indices) cur
            else cur.copy(clips = cur.clips.toMutableList().also { val c = it.removeAt(index); it.add(to, c) })
        }
    }

    fun setMovieLut(name: String, text: String) {
        val cube = NexCubeLut.parse(text)
        if (cube == null) {
            _movieNotice.value = "This .cube file is not a supported 3D LUT (1D LUTs and sizes above ${NexCubeLut.MAX_SIZE} are not supported)."
        } else {
            _movie.update { it.copy(cubeLut = cube, cubeLutName = name) }
        }
    }

    fun addMovieSubtitle(text: String, startMs: Long, endMs: Long) {
        if (text.isBlank() || endMs <= startMs) return
        _movie.update { it.copy(subtitles = (it.subtitles + Subtitle(startMs, endMs, text.trim())).sortedBy { s -> s.startMs }) }
    }

    fun removeMovieSubtitle(index: Int) {
        _movie.update { cur -> cur.copy(subtitles = cur.subtitles.filterIndexed { i, _ -> i != index }) }
    }

    fun toggleVoiceRecording() {
        if (voiceRecorder.isRecording) {
            val f = voiceRecorder.stop()
            _voiceRecording.value = false
            if (f != null) _movie.update { it.copy(voicePath = f.absolutePath) }
            else _movieNotice.value = "Voice-over was too short or could not be saved."
        } else if (voiceRecorder.start()) {
            _voiceRecording.value = true
        } else {
            _movieNotice.value = "Could not start the microphone."
        }
    }

    fun clearMovieNotice() { _movieNotice.value = null }

    fun exportMovie() {
        if (voiceRecorder.isRecording) toggleVoiceRecording()
        movieExporter.export(_movie.value) { st ->
            _movieExport.value = st
            if (st is VideoExportState.Success) {
                com.example.core.tools.NexExportLog.record(getApplication(), "MOVIE", "MP4", st.outputUri)
                reloadAllMedia()
            }
        }
    }

    fun cancelMovieExport() {
        movieExporter.cancel()
        _movieExport.value = VideoExportState.Idle
    }

    // ==================== SOCIAL SIZES ====================

    private val _socialStatus = MutableStateFlow<String?>(null)
    val socialStatus: StateFlow<String?> = _socialStatus.asStateFlow()

    /** Exports [uri] at the preset size. [crop] fills the frame; otherwise the whole photo is fitted on black bars. */
    fun exportSocial(uri: String, preset: SocialPreset, crop: Boolean) {
        viewModelScope.launch {
            _socialStatus.value = "Exporting…"
            val saved = withContext(Dispatchers.Default) {
                val src = galleryRepo.loadBitmapFromUri(uri, maxDimension = 4096) ?: return@withContext null
                val out = Bitmap.createBitmap(preset.width, preset.height, Bitmap.Config.ARGB_8888)
                val canvas = android.graphics.Canvas(out)
                val paint = android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG or android.graphics.Paint.ANTI_ALIAS_FLAG)
                if (crop) {
                    val r = NexSocial.cropRect(src.width, src.height, preset)
                    canvas.drawBitmap(src, android.graphics.Rect(r[0], r[1], r[2], r[3]), android.graphics.Rect(0, 0, preset.width, preset.height), paint)
                } else {
                    canvas.drawColor(android.graphics.Color.BLACK)
                    val r = NexSocial.fitRect(src.width, src.height, preset)
                    canvas.drawBitmap(src, null, android.graphics.Rect(r[0], r[1], r[2], r[3]), paint)
                }
                src.recycle()
                out
            }
            val result = saved?.let { galleryRepo.saveEditedBitmap(it, prefix = "SOCIAL", opts = _exportOptions.value, copyExifFrom = uri) }
            saved?.recycle()
            _socialStatus.value = if (result != null) "Saved ${preset.width}x${preset.height} to DCIM/NexCam" else "Could not export this photo"
            if (result != null) reloadAllMedia()
        }
    }

    fun clearSocialStatus() { _socialStatus.value = null }

    // ==================== HYBRID AI ====================

    fun selectPhotoForAi(uri: String) {
        viewModelScope.launch {
            _aiState.update { it.copy(isProcessing = true, errorMessage = null) }
            val bmp = galleryRepo.loadBitmapFromUri(uri, maxDimension = 2048)
            if (bmp != null) {
                val audit = aiEngine.analyzeOffline(bmp)
                _aiState.update {
                    it.copy(
                        selectedUri = uri,
                        sourceBitmap = bmp,
                        processedBitmap = null,
                        processedLabel = null,
                        offlineAudit = audit,
                        cloudCritique = null,
                        isProcessing = false
                    )
                }
            } else {
                _aiState.update { it.copy(isProcessing = false, errorMessage = "Unable to decode photo") }
            }
        }
    }

    fun runOfflineAiTool(tool: OfflineAiTool) {
        val src = _aiState.value.sourceBitmap ?: return
        viewModelScope.launch {
            _aiState.update { it.copy(isProcessing = true, errorMessage = null) }
            try {
                val out = aiEngine.runOfflineTool(src, tool)
                _aiState.update {
                    it.copy(
                        processedBitmap = out,
                        processedLabel = "${tool.title} (On-Device)",
                        isAiReconstructed = false,
                        isProcessing = false
                    )
                }
                dao.insertAiJob(
                    AiJobHistoryEntity(
                        engineName = tool.title,
                        modeLabel = "Offline On-Device",
                        isCloud = false,
                        status = "Completed",
                        summary = tool.subtitle,
                        createdAtMs = System.currentTimeMillis()
                    )
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _aiState.update { it.copy(isProcessing = false, errorMessage = e.localizedMessage ?: "Offline AI failed") }
            }
        }
    }

    fun requestCloudAction(action: PendingCloudAction) {
        _aiState.update { it.copy(pendingCloudAction = action, errorMessage = null) }
    }

    fun dismissCloudConsent() {
        _aiState.update { it.copy(pendingCloudAction = null) }
    }

    fun confirmAndExecuteCloudAction() {
        val action = _aiState.value.pendingCloudAction ?: return
        _aiState.update { it.copy(pendingCloudAction = null) }

        when (action) {
            is PendingCloudAction.Chat -> executeCloudChat(action.prompt, action.includeImage)
            PendingCloudAction.VisionCritique -> executeCloudVisionCritique()
            is PendingCloudAction.ImageEdit -> executeCloudImageEdit(action.tool, action.prompt)
        }
    }

    private fun executeCloudChat(prompt: String, includeImage: Boolean) {
        val attached = if (includeImage) _aiState.value.sourceBitmap else null
        _aiState.update {
            it.copy(
                chatMessages = it.chatMessages + ChatMessage(isUser = true, text = prompt),
                isProcessing = true,
                errorMessage = null
            )
        }
        viewModelScope.launch {
            try {
                val responseBuilder = StringBuilder()
                aiEngine.streamNexBrainReply(chatHistory.toList(), prompt, attached).collect { full ->
                    responseBuilder.clear()
                    responseBuilder.append(full)
                }
                val reply = responseBuilder.toString().ifBlank { "No response received." }
                chatHistory.add(content("user") { text(prompt) })
                chatHistory.add(content("model") { text(reply) })

                val suggestedMode = NexModeCatalog.allModes.firstOrNull { mode ->
                    reply.contains(mode.name, ignoreCase = true)
                }?.id

                _aiState.update {
                    it.copy(
                        chatMessages = it.chatMessages + ChatMessage(isUser = false, text = reply, suggestedModeId = suggestedMode),
                        isProcessing = false
                    )
                }
                dao.insertAiJob(
                    AiJobHistoryEntity(
                        engineName = "NexBrain (Gemini)",
                        modeLabel = "Cloud Assistant",
                        isCloud = true,
                        status = "Completed",
                        summary = prompt.take(60),
                        createdAtMs = System.currentTimeMillis()
                    )
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _aiState.update {
                    it.copy(
                        isProcessing = false,
                        errorMessage = e.localizedMessage ?: "NexBrain Cloud request failed."
                    )
                }
            }
        }
    }

    private fun executeCloudVisionCritique() {
        val bmp = _aiState.value.sourceBitmap ?: return
        _aiState.update { it.copy(isProcessing = true, errorMessage = null) }
        viewModelScope.launch {
            try {
                val critique = aiEngine.runCloudVisionCritique(bmp)
                _aiState.update { it.copy(cloudCritique = critique, isProcessing = false) }
                dao.insertAiJob(
                    AiJobHistoryEntity(
                        engineName = "NexVision Cloud",
                        modeLabel = critique.sceneType,
                        isCloud = true,
                        status = "Completed",
                        summary = critique.quickTip,
                        createdAtMs = System.currentTimeMillis()
                    )
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _aiState.update {
                    it.copy(isProcessing = false, errorMessage = e.localizedMessage ?: "Cloud Vision failed")
                }
            }
        }
    }

    private fun executeCloudImageEdit(tool: CloudAiEditTool, prompt: String) {
        val bmp = _aiState.value.sourceBitmap ?: return
        _aiState.update { it.copy(isProcessing = true, errorMessage = null) }
        viewModelScope.launch {
            try {
                val out = aiEngine.runCloudImageEdit(bmp, prompt)
                _aiState.update {
                    it.copy(
                        processedBitmap = out,
                        processedLabel = "${tool.title} · AI Reconstructed",
                        isAiReconstructed = true,
                        isProcessing = false
                    )
                }
                dao.insertAiJob(
                    AiJobHistoryEntity(
                        engineName = tool.title,
                        modeLabel = "Cloud Generative (Gemini Image)",
                        isCloud = true,
                        status = "Completed",
                        summary = "AI Reconstructed: ${prompt.take(50)}",
                        createdAtMs = System.currentTimeMillis()
                    )
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _aiState.update {
                    it.copy(isProcessing = false, errorMessage = e.localizedMessage ?: "Cloud AI Image Edit failed")
                }
            }
        }
    }

    fun saveAiProcessedResult() {
        val out = _aiState.value.processedBitmap ?: return
        viewModelScope.launch {
            val prefix = if (_aiState.value.isAiReconstructed) "AI_GEN" else "AI_LOCAL"
            val uri = galleryRepo.saveEditedBitmap(out, prefix = prefix)
            _aiState.update {
                it.copy(
                    processedLabel = if (uri != null) "Saved to DCIM/NexCam" else "Save failed"
                )
            }
            if (uri != null) reloadAllMedia()
        }
    }

    fun deleteAiHistoryItem(id: Long) {
        viewModelScope.launch { dao.deleteAiJob(id) }
    }

    fun clearAllAiHistory() {
        viewModelScope.launch { dao.clearAiHistory() }
    }

    suspend fun createShareIntent(bitmap: Bitmap): Intent? = galleryRepo.createShareIntent(bitmap)

    override fun onCleared() {
        super.onCleared()
        cameraController.release()
        videoTransformer.cancelExport()
        movieExporter.cancel()
        runCatching { voiceRecorder.stop() }
    }
}
