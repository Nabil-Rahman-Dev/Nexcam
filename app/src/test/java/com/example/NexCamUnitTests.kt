package com.example

import com.example.core.capabilities.CameraHardwareInfo
import com.example.core.capabilities.DeviceCapabilityReport
import com.example.core.camera.CameraLooks
import com.example.core.camera.NexCameraFilters
import com.example.core.imaging.ColorGradeParams
import com.example.core.imaging.LmcConfigImporter
import com.example.core.imaging.NexComputationalPipeline
import com.example.core.imaging.NexStyleCatalog
import com.example.core.imaging.NexTemplateCatalog
import com.example.core.registry.ModeAvailability
import com.example.core.registry.NexFeatureRegistry
import com.example.core.registry.NexModeCatalog
import com.example.core.security.NexKeystoreSecurity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class NexCamUnitTests {

    @Test
    fun `catalog counts meet or exceed product targets with unique ids`() {
        val modes = NexModeCatalog.allModes
        val styles = NexStyleCatalog.allPresets
        val templates = NexTemplateCatalog.allTemplates
        val features = NexFeatureRegistry.buildEntries()

        assertTrue("Expected >= 50 shooting modes, found ${modes.size}", modes.size >= 50)
        assertTrue("Expected >= 100 styles, found ${styles.size}", styles.size >= 100)
        assertTrue("Expected >= 50 templates, found ${templates.size}", templates.size >= 50)
        assertTrue("Expected >= 300 features, found ${features.size}", features.size >= 300)

        assertEquals(modes.size, modes.map { it.id }.toSet().size)
        assertEquals(styles.size, styles.map { it.id }.toSet().size)
        assertEquals(templates.size, templates.map { it.id }.toSet().size)
        assertEquals(features.size, features.map { it.id }.toSet().size)
    }

    @Test
    fun `styles define distinct grading parameters`() {
        val uniqueParamConfigs = NexStyleCatalog.allPresets.map { it.params }.toSet()
        assertTrue("Expected at least 95 distinct parameter sets", uniqueParamConfigs.size >= 95)
    }

    @Test
    fun `capability-aware mode evaluation reports honest hardware limitations`() {
        val limitedCam = CameraHardwareInfo(
            cameraId = "0",
            facing = "Rear",
            isBack = true,
            isFront = false,
            hardwareLevel = "LIMITED",
            focalLengthsMm = listOf(4.2f),
            apertures = listOf(1.8f),
            sensorSizeMm = null,
            maxPhotoSize = null,
            maxPhotoMegapixels = 12.0,
            supportsRaw = false,
            supportsManualSensor = false,
            supportsManualPostProcessing = false,
            supportsBurst = false,
            supportsLogicalMultiCamera = false,
            physicalCameraIds = emptyList(),
            supportsOis = false,
            supportsEis = true,
            supportsFlash = true,
            supportsTenBitHdr = false,
            isoRange = null,
            exposureTimeRangeNs = null,
            minFocusDistanceDiopters = 0f,
            evRange = null,
            supportedFpsRanges = emptyList()
        )
        val report = DeviceCapabilityReport(
            manufacturer = "Test",
            model = "Device",
            androidVersion = "15",
            apiLevel = 35,
            cameras = listOf(limitedCam),
            supportsConcurrentCameras = false,
            videoEncoders = emptyList(),
            totalRamMb = 4096,
            availableRamMb = 2048,
            isLowRamDevice = false,
            availableStorageMb = 10000,
            thermalStatusLabel = "Nominal",
            isThermalThrottled = false,
            detectedLensesSummary = "Rear",
            generatedAtEpochMs = 0L
        )

        val dualMode = NexModeCatalog.allModes.first { it.id == "mode_dual_cam" }
        val proMode = NexModeCatalog.allModes.first { it.id == "mode_pro" }
        val autoMode = NexModeCatalog.allModes.first { it.id == "mode_auto" }

        assertEquals(ModeAvailability.UNSUPPORTED, dualMode.evaluateAvailability(report))
        assertEquals(ModeAvailability.LIMITED, proMode.evaluateAvailability(report))
        assertEquals(ModeAvailability.AVAILABLE, autoMode.evaluateAvailability(report))
    }

    @Test
    fun `cube 3D LUT parser parses valid 2x2x2 LUT`() {
        val cube = """
            TITLE "Test LUT"
            LUT_3D_SIZE 2
            0.0 0.0 0.0
            1.0 0.0 0.0
            0.0 1.0 0.0
            1.0 1.0 0.0
            0.0 0.0 1.0
            1.0 0.0 1.0
            0.0 1.0 1.0
            1.0 1.0 1.0
        """.trimIndent()
        val parsed = NexComputationalPipeline.parseCubeLut("Test", cube)
        assertNotNull(parsed)
        assertEquals(2, parsed!!.size)
        assertEquals(24, parsed.table.size)
    }

    @Test
    fun `pin hashing is deterministic and salted`() {
        val h1 = NexKeystoreSecurity.hashPin("1234")
        val h2 = NexKeystoreSecurity.hashPin("1234")
        val h3 = NexKeystoreSecurity.hashPin("5678")
        assertEquals(h1, h2)
        assertTrue(h1 != h3)
        assertEquals(64, h1.length)
    }

    @Test
    fun `zero-camera device report evaluates all modes and features without crashing`() {
        val emptyReport = DeviceCapabilityReport(
            manufacturer = "Emulator",
            model = "Headless",
            androidVersion = "16",
            apiLevel = 36,
            cameras = emptyList(),
            supportsConcurrentCameras = false,
            videoEncoders = emptyList(),
            totalRamMb = 2048,
            availableRamMb = 1024,
            isLowRamDevice = true,
            availableStorageMb = 0L,
            thermalStatusLabel = "Unknown",
            isThermalThrottled = false,
            detectedLensesSummary = "No hardware cameras reported",
            generatedAtEpochMs = 0L
        )
        NexModeCatalog.allModes.forEach { mode ->
            mode.evaluateAvailability(emptyReport)
            mode.availabilityReason(emptyReport)
        }
        NexFeatureRegistry.buildEntries().forEach { entry ->
            entry.availabilityEvaluator(emptyReport)
        }
        assertTrue(emptyReport.toExportableText().contains("Emulator Headless"))
    }

    @Test
    fun pinRecords_areSaltedAndVerify() {
        val a = NexKeystoreSecurity.createPinRecord("1234")
        val b = NexKeystoreSecurity.createPinRecord("1234")
        assertNotEquals(a, b)
        assertTrue(NexKeystoreSecurity.verifyPin("1234", a))
        assertFalse(NexKeystoreSecurity.verifyPin("1235", a))
        assertFalse(NexKeystoreSecurity.isLegacyPinRecord(a))
    }

    @Test
    fun legacyPinHash_stillVerifies() {
        val legacy = NexKeystoreSecurity.hashPin("4321")
        assertTrue(NexKeystoreSecurity.isLegacyPinRecord(legacy))
        assertTrue(NexKeystoreSecurity.verifyPin("4321", legacy))
        assertFalse(NexKeystoreSecurity.verifyPin("0000", legacy))
    }

    @Test
    fun lmcImporter_mapsLookSettingsAndCountsTheRest() {
        val xml = """<?xml version='1.0' encoding='utf-8' standalone='yes' ?>
<map>
  <float name="pref_saturation_key" value="1.25"/>
  <int name="pref_contrast_seek" value="60"/>
  <string name="pref_sharpness">0.2</string>
  <boolean name="pref_hdr_enabled" value="true"/>
</map>""".toByteArray()
        val profile = LmcConfigImporter.parse(xml, "demo")
        assertEquals(4, profile.totalSettings)
        assertEquals(3, profile.recognizedCount)
        assertEquals(0.2f, profile.params.saturation, 0.01f)
        assertEquals(0.1f, profile.params.contrast, 0.01f)
        assertEquals(0.2f, profile.params.sharpness, 0.01f)
    }

    @Test
    fun lmcImporter_rejectsDoctypeAndGarbage() {
        val evil = "<?xml version='1.0'?><!DOCTYPE x [<!ENTITY a 'b'>]><map><int name='k' value='1'/></map>".toByteArray()
        try {
            LmcConfigImporter.parse(evil, "evil")
            fail("DOCTYPE must be rejected")
        } catch (_: LmcConfigImporter.LmcParseException) {
        }
        try {
            LmcConfigImporter.parse("not xml at all".toByteArray(), "junk")
            fail("Garbage must be rejected")
        } catch (_: LmcConfigImporter.LmcParseException) {
        }
    }

    @Test
    fun cameraLooks_combineClampsAndScaleZeroIsNeutral() {
        val big = ColorGradeParams(saturation = 0.9f, sharpness = 0.9f)
        val sum = CameraLooks.combine(big, big)
        assertEquals(1f, sum.saturation, 0f)
        assertEquals(1f, sum.sharpness, 0f)
        assertTrue(CameraLooks.isNeutral(CameraLooks.scale(big, 0f)))
        assertEquals(
            CameraLooks.dslrStyles.size,
            CameraLooks.dslrStyles.map { it.id }.toSet().size
        )
    }

    @Test
    fun cameraFilters_are75WithDistinctIdsAndParams() {
        val all = NexCameraFilters.all
        assertEquals(75, all.size)
        assertEquals(75, all.map { it.id }.toSet().size)
        assertEquals(75, all.map { it.params }.toSet().size)
        assertEquals(75, NexCameraFilters.categories.sumOf { NexCameraFilters.inCategory(it).size })
        assertTrue(all.none { CameraLooks.isNeutral(it.params) })
        assertNotNull(NexCameraFilters.find("cf_neon_tokyo"))
    }

    @Test
    fun registry_isHonest_aboutPresetsAndPlannedFeatures() {
        val e = NexFeatureRegistry.buildEntries()
        val byId = e.associateBy { it.id }
        assertEquals(com.example.core.registry.FeatureImplState.PRESET, byId["reg_mode_portrait"]?.implState)
        assertEquals(com.example.core.registry.FeatureImplState.IMPLEMENTED, byId["reg_mode_night"]?.implState)
        assertTrue(e.any { it.implState == com.example.core.registry.FeatureImplState.PLANNED })
    }

    @Test
    fun step2_cameraAids_areRegisteredAndHonest() {
        val byId = NexFeatureRegistry.buildEntries().associateBy { it.id }
        listOf("cam_af_lock", "cam_awb_lock", "cam_rgb_histogram", "cam_false_color", "cam_photo_resolution")
            .forEach { assertEquals(com.example.core.registry.FeatureImplState.IMPLEMENTED, byId[it]?.implState) }
        assertEquals(com.example.core.registry.FeatureImplState.PARTIAL, byId["cam_heif"]?.implState)
        assertTrue(byId["plan_af_lock"] == null)
        assertEquals(5, com.example.core.camera.PhotoResolution.entries.size)
    }

    private fun solid(w: Int, h: Int, rgb: Int) =
        com.example.core.camera.NexCaptureEngines.Raster(w, h, IntArray(w * h) { (0xFF shl 24) or rgb })

    @Test
    fun captureEngines_averageLightenAndScreen() {
        val E = com.example.core.camera.NexCaptureEngines
        val avg = E.Accumulator(2, 2, E.AccumulateMode.AVERAGE)
        avg.add(solid(2, 2, 0x000000)); avg.add(solid(2, 2, 0xFFFFFF))
        assertEquals(0xFF808080.toInt(), avg.build().px[0])
        val lit = E.Accumulator(2, 2, E.AccumulateMode.LIGHTEN)
        lit.add(solid(2, 2, 0xFF0000)); lit.add(solid(2, 2, 0x0000FF))
        assertEquals(0xFFFF00FF.toInt(), lit.build().px[0])
        assertEquals(0xFFFFFFFF.toInt(), E.screenBlend(solid(2, 2, 0xFFFFFF), solid(2, 2, 0x000000)).px[0])
        assertEquals(0xFF000000.toInt(), E.screenBlend(solid(2, 2, 0), solid(2, 2, 0)).px[0])
    }

    @Test
    fun captureEngines_focusStackPicksSharperFrame() {
        val E = com.example.core.camera.NexCaptureEngines
        val w = 32; val h = 32
        val flat = solid(w, h, 0x808080)
        val sharp = E.Raster(w, h, IntArray(w * h) { if ((it % w + it / w) % 2 == 0) -0x1 else -0x1000000 })
        val out = E.focusStack(listOf(flat, sharp))!!
        assertEquals(sharp.px[5], out.px[5])
        assertEquals(sharp.px[w + 3], out.px[w + 3])
    }

    @Test
    fun captureEngines_panoramaStitchesShiftedFrames() {
        val E = com.example.core.camera.NexCaptureEngines
        val fullW = 240; val h = 90; val w = 120
        val scene = IntArray(fullW * h) { i ->
            val x = i % fullW; val y = i / fullW
            var n = (x / 3).toLong() * 374761393L + (y / 3).toLong() * 668265263L
            n = ((n xor (n shr 13)) * 1274126177L) and 0xFFFFFFFFL
            val v = ((n xor (n shr 16)) and 0xFF).toInt()
            (0xFF shl 24) or (v shl 16) or ((255 - v) shl 8) or ((v * 3) % 256)
        }
        fun crop(x0: Int) = E.Raster(w, h, IntArray(w * h) { scene[(it / w) * fullW + x0 + it % w] })
        val pano = E.stitchStrips(listOf(crop(0), crop(50), crop(100)))
        assertTrue("stitching failed", pano != null)
        assertTrue("panorama should be wider than one frame, was ${pano!!.width}", pano.width > w + 60)
    }

    @Test
    fun step3_enginesRegistered() {
        val byId = NexFeatureRegistry.buildEntries().associateBy { it.id }
        assertEquals(com.example.core.registry.FeatureImplState.IMPLEMENTED, byId["eng_interval"]?.implState)
        assertEquals(com.example.core.registry.FeatureImplState.PARTIAL, byId["eng_panorama"]?.implState)
        assertTrue(byId["plan_panorama"] == null)
    }

    @Test
    fun export_targetSizeNeverUpscalesAndKeepsAspect() {
        val E = com.example.core.imaging.NexExport
        assertEquals(4000 to 3000, E.targetSize(4000, 3000, 0))
        assertEquals(2000 to 1500, E.targetSize(4000, 3000, 2000))
        assertEquals(1500 to 2000, E.targetSize(3000, 4000, 2000))
        assertEquals(1000 to 800, E.targetSize(1000, 800, 4096))
    }

    @Test
    fun export_watermarkOriginStaysInsideCanvas() {
        val E = com.example.core.imaging.NexExport
        com.example.core.imaging.WatermarkPosition.entries.forEach { pos ->
            val (x, y) = E.watermarkOrigin(1000, 800, 200f, 40f, 20f, pos)
            assertTrue("x for $pos", x >= 0f && x + 200f <= 1000f)
            assertTrue("y for $pos", y >= 0f && y + 40f <= 800f)
        }
    }

    @Test
    fun step4_securityAndExportRegistered() {
        val byId = NexFeatureRegistry.buildEntries().associateBy { it.id }
        assertEquals(com.example.core.registry.FeatureImplState.IMPLEMENTED, byId["sec_flag_secure"]?.implState)
        assertEquals(com.example.core.registry.FeatureImplState.LIMITED, byId["sec_app_lock"]?.implState)
        assertTrue(byId["plan_watermark"] == null && byId["plan_biometric"] == null)
        assertTrue(byId["plan_export_history"] != null)
    }

    @Test
    fun detailEdit_identityCurveIsIdentityAndLiftedBlackWorks() {
        val D = com.example.core.imaging.NexDetailEdit
        val id = D.buildCurveLut(com.example.core.imaging.DetailEdit.IDENTITY_CURVE)
        for (i in 0..255) assertEquals(i, id[i])
        val lifted = D.buildCurveLut(listOf(0.1f, 0.25f, 0.5f, 0.75f, 1f))
        assertTrue(lifted[0] in 25..26)
        for (i in 1..255) assertTrue("monotone at $i", lifted[i] >= lifted[i - 1])
    }

    @Test
    fun detailEdit_hslShiftsOnlyTheChosenBand() {
        val D = com.example.core.imaging.NexDetailEdit
        val hue = MutableList(8) { 0f }
        val sat = MutableList(8) { 0f }
        sat[com.example.core.imaging.HslBand.RED.ordinal] = -1f
        val e = com.example.core.imaging.DetailEdit(hue = hue, sat = sat)
        val px = intArrayOf(0xFFCC3333.toInt(), 0xFF3333CC.toInt(), 0xFF808080.toInt())
        D.applyToPixels(px, 3, 1, e)
        val r0 = (px[0] shr 16) and 0xFF; val g0 = (px[0] shr 8) and 0xFF
        assertTrue("red should be desaturated", r0 - g0 < 0xCC - 0x33)
        assertEquals(0xFF3333CC.toInt(), px[1])
        assertEquals(0xFF808080.toInt(), px[2])
    }

    @Test
    fun detailEdit_dehazeAndTextureKeepSizeAndRange() {
        val D = com.example.core.imaging.NexDetailEdit
        val w = 64; val h = 48
        val px = IntArray(w * h) { i -> val v = 120 + (i % 7) * 5; (0xFF shl 24) or (v shl 16) or (v shl 8) or (v + 10) }
        D.applyToPixels(px, w, h, com.example.core.imaging.DetailEdit(dehaze = 0.8f, texture = 0.6f))
        assertEquals(w * h, px.size)
        assertTrue(px.all { (it ushr 24) == 0xFF })
    }

    @Test
    fun step5_editorToolsRegistered() {
        val byId = NexFeatureRegistry.buildEntries().associateBy { it.id }
        assertEquals(com.example.core.registry.FeatureImplState.IMPLEMENTED, byId["ed_hsl"]?.implState)
        assertEquals(com.example.core.registry.FeatureImplState.PARTIAL, byId["ed_dehaze"]?.implState)
        assertTrue(byId["plan_hsl"] == null && byId["plan_curves"] == null && byId["plan_flip"] == null)
    }

    @Test
    fun localEdit_radialMaskIsStrongInsideAndZeroOutside() {
        val L = com.example.core.imaging.NexLocalEdit
        val m = com.example.core.imaging.LocalAdjust(kind = com.example.core.imaging.MaskKind.RADIAL, size = 0.2f, feather = 0.5f)
        assertEquals(1f, L.parametricMask(m, 0.5f, 0.5f, 1f), 0.001f)
        assertEquals(0f, L.parametricMask(m, 0.95f, 0.5f, 1f), 0.001f)
        val inv = m.copy(invert = true)
        assertEquals(0f, L.parametricMask(inv, 0.5f, 0.5f, 1f), 0.001f)
    }

    @Test
    fun localEdit_exposureOnlyChangesMaskedPixels() {
        val L = com.example.core.imaging.NexLocalEdit
        val w = 40; val h = 40
        val px = IntArray(w * h) { 0xFF404040.toInt() }
        val m = com.example.core.imaging.LocalAdjust(kind = com.example.core.imaging.MaskKind.RADIAL, cx = 0.5f, cy = 0.5f, size = 0.2f, feather = 0.3f, exposure = 1f)
        L.applyToPixels(px, w, h, listOf(m))
        assertTrue("centre brightened", (px[20 * w + 20] and 0xFF) > 0x50)
        assertEquals(0xFF404040.toInt(), px[0])
    }

    @Test
    fun retouch_healReplacesAnOutlierSpotWithSurroundings() {
        val R = com.example.core.imaging.NexRetouch
        val w = 80; val h = 80
        val px = IntArray(w * h) { 0xFF808080.toInt() }
        for (y in 38..42) for (x in 38..42) px[y * w + x] = 0xFFFF0000.toInt()
        R.applyToPixels(px, w, h, listOf(com.example.core.imaging.RetouchOp(com.example.core.imaging.RetouchKind.HEAL, 0.5f, 0.5f, 0.08f)))
        assertEquals(0xFF808080.toInt(), px[40 * w + 40])
    }

    @Test
    fun overlays_frameMarginsGrowOnlyWhenFramed() {
        val O = com.example.core.imaging.NexOverlays
        assertEquals(listOf(0, 0, 0, 0), O.frameMargins(1000, 800, com.example.core.imaging.FrameStyle.NONE).toList())
        val pol = O.frameMargins(1000, 800, com.example.core.imaging.FrameStyle.POLAROID)
        assertTrue(pol[3] > pol[0])
        assertTrue(!O.needsDraw(emptyList(), com.example.core.imaging.FrameStyle.NONE))
    }

    @Test
    fun step6_editorToolsRegistered() {
        val byId = NexFeatureRegistry.buildEntries().associateBy { it.id }
        assertEquals(com.example.core.registry.FeatureImplState.IMPLEMENTED, byId["ed_mask_linear"]?.implState)
        assertEquals(com.example.core.registry.FeatureImplState.PARTIAL, byId["ed_eraser"]?.implState)
        assertTrue(byId["plan_collage"] == null && byId["plan_healing"] == null && byId["plan_tilt_shift"] == null)
    }

    @Test
    fun portrait_backgroundColourUsesTheMatte() {
        val P = com.example.core.imaging.NexPortrait
        val w = 8; val h = 8
        val none = com.example.core.imaging.PersonMask(2, 2, FloatArray(4) { 0f })
        val all = com.example.core.imaging.PersonMask(2, 2, FloatArray(4) { 1f })
        val edit = com.example.core.imaging.PortraitEdit(bgMode = com.example.core.imaging.BgMode.COLOR, bgColor = 0xFF00FF00.toInt())
        val a = IntArray(w * h) { 0xFF101010.toInt() }
        P.applyToPixels(a, w, h, edit, emptyList(), none)
        assertEquals(0xFF00FF00.toInt(), a[0])
        val b = IntArray(w * h) { 0xFF101010.toInt() }
        P.applyToPixels(b, w, h, edit, emptyList(), all)
        assertEquals(0xFF101010.toInt(), b[0])
        val cut = P.cutOut(IntArray(w * h) { 0xFF336699.toInt() }, w, h, none)
        assertEquals(0, cut[0] ushr 24)
    }

    @Test
    fun portrait_skinSmoothingReducesNoiseOnSkinTones() {
        val P = com.example.core.imaging.NexPortrait
        val w = 80; val h = 80
        val px = IntArray(w * h) { i -> if ((i % w + i / w) % 2 == 0) 0xFFC89678.toInt() else 0xFFBE8C6E.toInt() }
        val face = com.example.core.imaging.FaceInfo(0.1f, 0.1f, 0.9f, 0.9f)
        val before = Math.abs(((px[40 * w + 40] shr 16) and 0xFF) - ((px[40 * w + 41] shr 16) and 0xFF))
        P.applyToPixels(px, w, h, com.example.core.imaging.PortraitEdit(skinSmooth = 1f), listOf(face), null)
        val after = Math.abs(((px[40 * w + 40] shr 16) and 0xFF) - ((px[40 * w + 41] shr 16) and 0xFF))
        assertTrue("neighbour difference should shrink ($before -> $after)", after < before)
    }

    @Test
    fun step7_onDeviceAiRegistered() {
        val byId = NexFeatureRegistry.buildEntries().associateBy { it.id }
        assertEquals(com.example.core.registry.FeatureImplState.IMPLEMENTED, byId["ai_face_detect"]?.implState)
        assertEquals(com.example.core.registry.FeatureImplState.PARTIAL, byId["ai_people_filter"]?.implState)
        assertTrue(byId["plan_face_group"] == null && byId["plan_bg_remove"] == null)
    }

    @Test
    fun video_supportedFpsFollowsRanges() {
        val o = com.example.core.camera.NexVideoOptions.supportedFps(listOf(15 to 30, 30 to 30))
        assertTrue(com.example.core.camera.VideoFps.FPS24 in o)
        assertTrue(com.example.core.camera.VideoFps.FPS30 in o)
        assertTrue(com.example.core.camera.VideoFps.FPS60 !in o)
        assertTrue(com.example.core.camera.VideoFps.AUTO in o)
    }

    @Test
    fun video_slowMoPrefers60WhenAuto() {
        val V = com.example.core.camera.NexVideoOptions
        val sup = listOf(com.example.core.camera.VideoFps.AUTO, com.example.core.camera.VideoFps.FPS30, com.example.core.camera.VideoFps.FPS60)
        assertEquals(60, V.effectiveFps(com.example.core.camera.VideoFps.AUTO, com.example.core.camera.VideoSpecial.SLOW_2X, sup))
        assertEquals(0, V.effectiveFps(com.example.core.camera.VideoFps.AUTO, com.example.core.camera.VideoSpecial.NORMAL, sup))
        assertEquals(30, V.effectiveFps(com.example.core.camera.VideoFps.FPS30, com.example.core.camera.VideoSpecial.SLOW_2X, sup))
        assertEquals(0, V.effectiveFps(com.example.core.camera.VideoFps.FPS60, com.example.core.camera.VideoSpecial.NORMAL, listOf(com.example.core.camera.VideoFps.AUTO)))
    }

    @Test
    fun video_audioMeterMath() {
        val V = com.example.core.camera.NexVideoOptions
        assertEquals(0f, V.normaliseAmplitude(-1.0), 0f)
        assertEquals(0.5f, V.normaliseAmplitude(0.5), 1e-6f)
        assertEquals(0.5f, V.normaliseAmplitude(16383.5), 1e-3f)
        assertEquals(1f, V.meterPosition(1f), 1e-6f)
        assertEquals(0.5f, V.meterPosition(0.0316228f), 1e-3f)
        assertEquals(0f, V.meterPosition(0f), 0f)
        assertEquals(4f, V.outputDurationSec(8f, com.example.core.camera.VideoSpecial.TIMELAPSE_8X) * 4f, 1e-5f)
        assertEquals(20f, V.outputDurationSec(10f, com.example.core.camera.VideoSpecial.SLOW_2X), 1e-5f)
    }

    @Test
    fun step8_videoCaptureRegistered() {
        val byId = NexFeatureRegistry.buildEntries().associateBy { it.id }
        assertEquals(com.example.core.registry.FeatureImplState.IMPLEMENTED, byId["vid_audio_meter"]?.implState)
        assertEquals(com.example.core.registry.FeatureImplState.PARTIAL, byId["vid_slowmo"]?.implState)
        assertTrue(byId["plan_slow_mo"] == null && byId["plan_video_snapshot"] == null)
    }

    @Test
    fun movie_subtitleLookupUsesHalfOpenRange() {
        val V = com.example.core.video.NexVideoProject
        val list = listOf(com.example.core.video.Subtitle(1000, 2000, "Hi"), com.example.core.video.Subtitle(2000, 3000, "Bye"))
        assertEquals(null, V.subtitleAt(list, 999_000L))
        assertEquals("Hi", V.subtitleAt(list, 1_000_000L)?.text)
        assertEquals("Bye", V.subtitleAt(list, 2_000_000L)?.text)
        assertEquals(null, V.subtitleAt(list, 3_000_000L))
    }

    @Test
    fun movie_fadeFactorRampsInAndOut() {
        val V = com.example.core.video.NexVideoProject
        assertEquals(0f, V.fadeFactor(0, 4_000_000, 500_000), 1e-6f)
        assertEquals(0.5f, V.fadeFactor(250_000, 4_000_000, 500_000), 1e-6f)
        assertEquals(1f, V.fadeFactor(2_000_000, 4_000_000, 500_000), 1e-6f)
        assertEquals(0f, V.fadeFactor(4_000_000, 4_000_000, 500_000), 1e-6f)
        assertEquals(1f, V.fadeFactor(10, 4_000_000, 0), 0f)
    }

    @Test
    fun movie_reversePlanIsNewestFirstAndCapped() {
        val V = com.example.core.video.NexVideoProject
        val plan = V.reverseFramePlan(2000, 10, 12_000)
        assertEquals(20, plan.size)
        assertTrue(plan.first() > plan.last())
        assertEquals(0L, plan.last())
        assertTrue(plan.all { it < 2_000_000L })
        assertEquals(12, V.reverseFramePlan(60_000, 12, 1000).size)
        assertTrue(V.reverseFramePlan(0).isEmpty())
    }

    @Test
    fun movie_cubeLutParsesAndIndexesRedFastest() {
        val text = """
            # test
            TITLE "t"
            LUT_3D_SIZE 2
            0 0 0
            1 0 0
            0 1 0
            1 1 0
            0 0 1
            1 0 1
            0 1 1
            1 1 1
        """.trimIndent()
        val cube = com.example.core.video.NexCubeLut.parse(text)!!
        assertEquals(2, cube.size)
        val a = cube.toArray3d()
        assertEquals(0xFFFF0000.toInt(), a[1][0][0])
        assertEquals(0xFF00FF00.toInt(), a[0][1][0])
        assertEquals(0xFF0000FF.toInt(), a[0][0][1])
        assertEquals(0xFFFFFFFF.toInt(), a[1][1][1])
    }

    @Test
    fun movie_cubeLutRejectsBadFiles() {
        val N = com.example.core.video.NexCubeLut
        assertEquals(null, N.parse("LUT_1D_SIZE 4\n0 0 0\n"))
        assertEquals(null, N.parse("LUT_3D_SIZE 2\n0 0 0\n"))
        assertEquals(null, N.parse("nothing"))
    }

    @Test
    fun step9_movieMakerRegistered() {
        val byId = NexFeatureRegistry.buildEntries().associateBy { it.id }
        assertEquals(com.example.core.registry.FeatureImplState.IMPLEMENTED, byId["mov_lut"]?.implState)
        assertEquals(com.example.core.registry.FeatureImplState.PARTIAL, byId["mov_reverse"]?.implState)
        assertTrue(byId["plan_vid_merge"] == null && byId["plan_vid_export"] == null)
    }

    @Test
    fun tools_depthOfFieldMatchesTextbook() {
        val d = com.example.core.tools.NexPhotoMath.depthOfField(50.0, 8.0, 3.0, 0.029)
        assertEquals(10.83, d.hyperfocalM, 0.02)
        assertEquals(2.36, d.nearM, 0.02)
        assertEquals(4.12, d.farM, 0.02)
        val far = com.example.core.tools.NexPhotoMath.depthOfField(50.0, 8.0, 50.0, 0.029)
        assertTrue(far.farM.isInfinite())
    }

    @Test
    fun tools_fieldOfViewAndExposure() {
        val M = com.example.core.tools.NexPhotoMath
        val fov = M.fieldOfView(50.0, 36.0, 24.0)
        assertEquals(39.6, fov.horizontalDeg, 0.1)
        assertEquals(46.8, fov.diagonalDeg, 0.1)
        assertEquals(1.0, M.cropFactor(36.0, 24.0), 1e-9)
        assertEquals(14.64, M.ev100(16.0, 1.0 / 100.0, 100.0), 0.01)
        assertEquals(0.01568, M.equivalentShutter(4.0, 1.0 / 125.0, 100.0, 5.6, 100.0), 1e-4)
        assertEquals(0.01, M.sunny16Shutter(16.0, 100.0), 1e-9)
        assertEquals(0.0, M.meterOffsetEv(0.466f).toFloat(), 0.1f)
        assertTrue(M.meterOffsetEv(0.8f) > 1.0)
    }

    @Test
    fun tools_socialCropAndFit() {
        val S = com.example.core.tools.NexSocial
        val r = S.cropRect(4000, 3000, com.example.core.tools.SocialPreset.IG_SQUARE)
        assertEquals(500, r[0]); assertEquals(0, r[1]); assertEquals(3500, r[2]); assertEquals(3000, r[3])
        val t = S.cropRect(3000, 4000, com.example.core.tools.SocialPreset.IG_SQUARE)
        assertEquals(500, t[1]); assertEquals(3500, t[3])
        val f = S.fitRect(4000, 3000, com.example.core.tools.SocialPreset.IG_SQUARE)
        assertEquals(1080, f[2] - f[0]); assertEquals(810, f[3] - f[1]); assertEquals(135, f[1])
    }

    @Test
    fun tools_sunTimesLondonSolstice() {
        // 2026-06-21, London: about 03:43 and 20:21 UTC
        val day = java.util.GregorianCalendar(java.util.TimeZone.getTimeZone("UTC")).apply { clear(); set(2026, 5, 21, 12, 0) }.timeInMillis
        val t = com.example.core.tools.NexSunMoon.sunTimes(day, 51.5, -0.12)
        fun minutes(ms: Long) = ((ms % 86_400_000L) / 60_000L).toInt()
        assertEquals(3 * 60 + 43, minutes(t.sunriseMs!!), 3)
        assertEquals(20 * 60 + 21, minutes(t.sunsetMs!!), 3)
        assertTrue(t.eveningGoldenStartMs!! < t.sunsetMs!!)
        assertTrue(t.eveningBlueStartMs!! > t.sunsetMs!! - 60_000L * 120)
    }

    @Test
    fun tools_polarNightHasNoSunrise() {
        val day = java.util.GregorianCalendar(java.util.TimeZone.getTimeZone("UTC")).apply { clear(); set(2026, 11, 21, 12, 0) }.timeInMillis
        assertEquals(null, com.example.core.tools.NexSunMoon.sunTimes(day, 80.0, 0.0).sunriseMs)
    }

    @Test
    fun tools_moonPhase() {
        val full = java.util.GregorianCalendar(java.util.TimeZone.getTimeZone("UTC")).apply { clear(); set(2000, 0, 21, 4, 40) }.timeInMillis
        val m = com.example.core.tools.NexSunMoon.moon(full)
        assertEquals("Full Moon", m.phaseName)
        assertTrue(m.illumination > 0.98)
        assertEquals("New Moon", com.example.core.tools.NexSunMoon.moon(947_182_440_000L).phaseName)
    }

    @Test
    fun tools_exportLogRoundTripAndCap() {
        val L = com.example.core.tools.NexExportLog
        val e = com.example.core.tools.ExportLogEntry(5L, "ED\tIT", "JPEG", "content://a\nb")
        assertEquals(listOf(e), L.decode(L.encode(listOf(e))))
        var list = emptyList<com.example.core.tools.ExportLogEntry>()
        repeat(80) { list = L.append(list, com.example.core.tools.ExportLogEntry(it.toLong(), "K", "PNG", "u$it")) }
        assertEquals(L.MAX, list.size)
        assertEquals(79L, list.first().timeMs)
    }

    @Test
    fun tools_slideshowIndexWraps() {
        val S = com.example.feature.gallery.NexSlideshow
        assertEquals(0, S.next(2, 3)); assertEquals(2, S.previous(0, 3)); assertEquals(0, S.next(0, 0))
    }

    @Test
    fun step10_toolsRegisteredAndRoadmapShrunk() {
        val byId = NexFeatureRegistry.buildEntries().associateBy { it.id }
        assertEquals(com.example.core.registry.FeatureImplState.IMPLEMENTED, byId["calc_dof"]?.implState)
        assertEquals(com.example.core.registry.FeatureImplState.PARTIAL, byId["widget"]?.implState)
        assertTrue(byId["plan_slideshow"] == null && byId["plan_export_history"] == null)
        assertTrue(byId["plan_motion_photo"] != null)
    }
}
