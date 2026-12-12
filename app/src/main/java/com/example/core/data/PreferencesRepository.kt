package com.example.core.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import com.example.core.camera.SavedCameraSettings
import com.example.core.imaging.ExportFormat
import com.example.core.imaging.ExportOptions
import com.example.core.imaging.MetadataMode
import com.example.core.imaging.WatermarkPosition
import kotlinx.coroutines.flow.first
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.nexDataStore by preferencesDataStore(name = "nexcam_preferences")

data class NexUserPreferences(
    val darkThemeForSecondaryScreens: Boolean = true,
    val reducedEffectsMode: Boolean = false,
    val appLanguageCode: String = "en", // "en" or "bn"
    val zeroCloudRetention: Boolean = true,
    val allowLocationExif: Boolean = false,
    val rememberCameraSettings: Boolean = true,
    val selfieMirror: Boolean = true,
    val highContrastHud: Boolean = false,
    val vaultPinHash: String? = null,
    val appLockEnabled: Boolean = false,
    val screenshotProtection: Boolean = false
)

/** The user's chosen colour looks. Percent values run -100..100 (tone/warmth) or 0..100 (strength). */
data class LookPrefs(
    val dslrStyleId: String = "dslr_standard",
    val iphoneStyleId: String = "ip_standard",
    val tonePct: Int = 0,
    val warmthPct: Int = 0,
    val lmcName: String? = null,
    val lmcStrengthPct: Int = 70,
    val filterId: String? = null,
    val filterIntensityPct: Int = 100,
    /** Extra DSLR sharpening, 0..100. */
    val sharpnessPct: Int = 0
)

class PreferencesRepository(private val context: Context) {

    private object Keys {
        val DARK_THEME = booleanPreferencesKey("dark_theme_secondary")
        val REDUCED_FX = booleanPreferencesKey("reduced_effects")
        val LANGUAGE = stringPreferencesKey("language_code")
        val ZERO_RETENTION = booleanPreferencesKey("zero_cloud_retention")
        val LOCATION_EXIF = booleanPreferencesKey("allow_location_exif")
        val REMEMBER_CAM = booleanPreferencesKey("remember_camera_settings")
        val SELFIE_MIRROR = booleanPreferencesKey("selfie_mirror")
        val HIGH_CONTRAST_HUD = booleanPreferencesKey("high_contrast_hud")
        val VAULT_PIN_HASH = stringPreferencesKey("vault_pin_hash")
        val CAM_FLASH = stringPreferencesKey("cam_flash")
        val CAM_GRID = stringPreferencesKey("cam_grid")
        val CAM_ASPECT = stringPreferencesKey("cam_aspect")
        val CAM_TIMER = intPreferencesKey("cam_timer")
        val CAM_HDR = booleanPreferencesKey("cam_hdr")
        val CAM_HISTOGRAM = booleanPreferencesKey("cam_histogram")
        val CAM_HORIZON = booleanPreferencesKey("cam_horizon")
        val CAM_ZEBRA = booleanPreferencesKey("cam_zebra")
        val APP_LOCK = booleanPreferencesKey("app_lock_enabled")
        val SECURE_SCREEN = booleanPreferencesKey("screenshot_protection")
        val EXPORT_FORMAT = stringPreferencesKey("export_format")
        val EXPORT_QUALITY = intPreferencesKey("export_quality")
        val EXPORT_MAX_SIDE = intPreferencesKey("export_max_side")
        val EXPORT_META = stringPreferencesKey("export_metadata")
        val EXPORT_WM_TEXT = stringPreferencesKey("export_wm_text")
        val EXPORT_WM_POS = stringPreferencesKey("export_wm_pos")
        val CAM_SMOOTH_ZOOM = booleanPreferencesKey("cam_smooth_zoom")
        val CAM_SMOOTH_SPEED = stringPreferencesKey("cam_smooth_zoom_speed")
        val CAM_STYLE = stringPreferencesKey("cam_style")
        val CAM_METERING = stringPreferencesKey("cam_metering")
        val LOOK_DSLR = stringPreferencesKey("look_dslr_style")
        val LOOK_IPHONE = stringPreferencesKey("look_iphone_style")
        val LOOK_TONE = intPreferencesKey("look_icam_tone_pct")
        val LOOK_WARMTH = intPreferencesKey("look_icam_warmth_pct")
        val LOOK_LMC = stringPreferencesKey("look_lmc_active")
        val LOOK_LMC_STRENGTH = intPreferencesKey("look_lmc_strength_pct")
        val LOOK_FILTER = stringPreferencesKey("look_filter_id")
        val LOOK_FILTER_INTENSITY = intPreferencesKey("look_filter_intensity_pct")
        val LOOK_SHARPNESS = intPreferencesKey("look_sharpness_pct")
        val VAULT_FAILED_ATTEMPTS = intPreferencesKey("vault_failed_attempts")
        val VAULT_LOCKED_UNTIL = androidx.datastore.preferences.core.longPreferencesKey("vault_locked_until_ms")
    }

    val preferences: Flow<NexUserPreferences> = context.nexDataStore.data.map { prefs ->
        NexUserPreferences(
            darkThemeForSecondaryScreens = prefs[Keys.DARK_THEME] ?: true,
            reducedEffectsMode = prefs[Keys.REDUCED_FX] ?: false,
            appLanguageCode = prefs[Keys.LANGUAGE] ?: "en",
            zeroCloudRetention = prefs[Keys.ZERO_RETENTION] ?: true,
            allowLocationExif = prefs[Keys.LOCATION_EXIF] ?: false,
            rememberCameraSettings = prefs[Keys.REMEMBER_CAM] ?: true,
            selfieMirror = prefs[Keys.SELFIE_MIRROR] ?: true,
            highContrastHud = prefs[Keys.HIGH_CONTRAST_HUD] ?: false,
            vaultPinHash = prefs[Keys.VAULT_PIN_HASH],
            appLockEnabled = prefs[Keys.APP_LOCK] ?: false,
            screenshotProtection = prefs[Keys.SECURE_SCREEN] ?: false
        )
    }

    suspend fun setDarkTheme(enabled: Boolean) {
        context.nexDataStore.edit { it[Keys.DARK_THEME] = enabled }
    }

    suspend fun setReducedEffects(enabled: Boolean) {
        context.nexDataStore.edit { it[Keys.REDUCED_FX] = enabled }
    }

    suspend fun setLanguage(code: String) {
        context.nexDataStore.edit { it[Keys.LANGUAGE] = code }
    }

    suspend fun setZeroCloudRetention(enabled: Boolean) {
        context.nexDataStore.edit { it[Keys.ZERO_RETENTION] = enabled }
    }

    suspend fun setAllowLocationExif(enabled: Boolean) {
        context.nexDataStore.edit { it[Keys.LOCATION_EXIF] = enabled }
    }

    suspend fun setRememberCameraSettings(enabled: Boolean) {
        context.nexDataStore.edit { it[Keys.REMEMBER_CAM] = enabled }
    }

    suspend fun setSelfieMirror(enabled: Boolean) {
        context.nexDataStore.edit { it[Keys.SELFIE_MIRROR] = enabled }
    }

    suspend fun setHighContrastHud(enabled: Boolean) {
        context.nexDataStore.edit { it[Keys.HIGH_CONTRAST_HUD] = enabled }
    }

    suspend fun setVaultPinHash(hash: String?) {
        context.nexDataStore.edit { prefs ->
            if (hash == null) prefs.remove(Keys.VAULT_PIN_HASH) else prefs[Keys.VAULT_PIN_HASH] = hash
        }
    }

    suspend fun loadCameraSettings(): SavedCameraSettings {
        val p = context.nexDataStore.data.first()
        val d = SavedCameraSettings()
        return SavedCameraSettings(
            flash = p[Keys.CAM_FLASH] ?: d.flash,
            grid = p[Keys.CAM_GRID] ?: d.grid,
            aspect = p[Keys.CAM_ASPECT] ?: d.aspect,
            timerSeconds = p[Keys.CAM_TIMER] ?: d.timerSeconds,
            hdr = p[Keys.CAM_HDR] ?: d.hdr,
            histogram = p[Keys.CAM_HISTOGRAM] ?: d.histogram,
            horizon = p[Keys.CAM_HORIZON] ?: d.horizon,
            zebra = p[Keys.CAM_ZEBRA] ?: d.zebra,
            smoothZoom = p[Keys.CAM_SMOOTH_ZOOM] ?: d.smoothZoom,
            smoothZoomSpeed = p[Keys.CAM_SMOOTH_SPEED] ?: d.smoothZoomSpeed,
            cameraStyle = p[Keys.CAM_STYLE] ?: d.cameraStyle,
            meteringMode = p[Keys.CAM_METERING] ?: d.meteringMode
        )
    }

    suspend fun saveCameraSettings(s: SavedCameraSettings) {
        context.nexDataStore.edit {
            it[Keys.CAM_FLASH] = s.flash
            it[Keys.CAM_GRID] = s.grid
            it[Keys.CAM_ASPECT] = s.aspect
            it[Keys.CAM_TIMER] = s.timerSeconds
            it[Keys.CAM_HDR] = s.hdr
            it[Keys.CAM_HISTOGRAM] = s.histogram
            it[Keys.CAM_HORIZON] = s.horizon
            it[Keys.CAM_ZEBRA] = s.zebra
            it[Keys.CAM_SMOOTH_ZOOM] = s.smoothZoom
            it[Keys.CAM_SMOOTH_SPEED] = s.smoothZoomSpeed
            it[Keys.CAM_STYLE] = s.cameraStyle
            it[Keys.CAM_METERING] = s.meteringMode
        }
    }

    suspend fun setAppLockEnabled(enabled: Boolean) {
        context.nexDataStore.edit { it[Keys.APP_LOCK] = enabled }
    }

    suspend fun setScreenshotProtection(enabled: Boolean) {
        context.nexDataStore.edit { it[Keys.SECURE_SCREEN] = enabled }
    }

    suspend fun loadExportOptions(): ExportOptions {
        val p = context.nexDataStore.data.first()
        val d = ExportOptions()
        return ExportOptions(
            format = ExportFormat.entries.firstOrNull { it.name == p[Keys.EXPORT_FORMAT] } ?: d.format,
            quality = (p[Keys.EXPORT_QUALITY] ?: d.quality).coerceIn(1, 100),
            maxSide = (p[Keys.EXPORT_MAX_SIDE] ?: d.maxSide).coerceAtLeast(0),
            metadata = MetadataMode.entries.firstOrNull { it.name == p[Keys.EXPORT_META] } ?: d.metadata,
            watermarkText = (p[Keys.EXPORT_WM_TEXT] ?: "").take(60),
            watermarkPosition = WatermarkPosition.entries.firstOrNull { it.name == p[Keys.EXPORT_WM_POS] } ?: d.watermarkPosition
        )
    }

    suspend fun saveExportOptions(o: ExportOptions) {
        context.nexDataStore.edit {
            it[Keys.EXPORT_FORMAT] = o.format.name
            it[Keys.EXPORT_QUALITY] = o.quality
            it[Keys.EXPORT_MAX_SIDE] = o.maxSide
            it[Keys.EXPORT_META] = o.metadata.name
            it[Keys.EXPORT_WM_TEXT] = o.watermarkText.take(60)
            it[Keys.EXPORT_WM_POS] = o.watermarkPosition.name
        }
    }

    suspend fun loadLookPrefs(): LookPrefs {
        val p = context.nexDataStore.data.first()
        val d = LookPrefs()
        return LookPrefs(
            dslrStyleId = p[Keys.LOOK_DSLR] ?: d.dslrStyleId,
            iphoneStyleId = p[Keys.LOOK_IPHONE] ?: d.iphoneStyleId,
            tonePct = p[Keys.LOOK_TONE] ?: d.tonePct,
            warmthPct = p[Keys.LOOK_WARMTH] ?: d.warmthPct,
            lmcName = p[Keys.LOOK_LMC],
            lmcStrengthPct = p[Keys.LOOK_LMC_STRENGTH] ?: d.lmcStrengthPct,
            filterId = p[Keys.LOOK_FILTER],
            filterIntensityPct = p[Keys.LOOK_FILTER_INTENSITY] ?: d.filterIntensityPct,
            sharpnessPct = p[Keys.LOOK_SHARPNESS] ?: d.sharpnessPct
        )
    }

    suspend fun saveLookPrefs(l: LookPrefs) {
        context.nexDataStore.edit {
            it[Keys.LOOK_DSLR] = l.dslrStyleId
            it[Keys.LOOK_IPHONE] = l.iphoneStyleId
            it[Keys.LOOK_TONE] = l.tonePct
            it[Keys.LOOK_WARMTH] = l.warmthPct
            if (l.lmcName == null) it.remove(Keys.LOOK_LMC) else it[Keys.LOOK_LMC] = l.lmcName
            it[Keys.LOOK_LMC_STRENGTH] = l.lmcStrengthPct
            if (l.filterId == null) it.remove(Keys.LOOK_FILTER) else it[Keys.LOOK_FILTER] = l.filterId
            it[Keys.LOOK_FILTER_INTENSITY] = l.filterIntensityPct
            it[Keys.LOOK_SHARPNESS] = l.sharpnessPct
        }
    }

    /** Returns (failedAttempts, lockedUntilEpochMs). */
    suspend fun loadVaultLockState(): Pair<Int, Long> {
        val p = context.nexDataStore.data.first()
        return (p[Keys.VAULT_FAILED_ATTEMPTS] ?: 0) to (p[Keys.VAULT_LOCKED_UNTIL] ?: 0L)
    }

    suspend fun saveVaultLockState(failedAttempts: Int, lockedUntilMs: Long) {
        context.nexDataStore.edit {
            it[Keys.VAULT_FAILED_ATTEMPTS] = failedAttempts
            it[Keys.VAULT_LOCKED_UNTIL] = lockedUntilMs
        }
    }
}
