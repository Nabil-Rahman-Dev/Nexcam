package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.core.app.ApplicationProvider
import com.example.core.capabilities.DeviceCapabilityManager
import com.example.core.imaging.ColorGradeParams
import com.example.core.imaging.NexComputationalPipeline
import com.example.core.imaging.NexTemplateCatalog
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class NexCamRobolectricTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun `main activity renders navigation bar and camera permission gate`() {
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("nav_camera").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_modes").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_studio").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_gallery").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_ai").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_settings").assertIsDisplayed()
    }

    @Test
    fun `device capability manager inspects device cleanly`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manager = DeviceCapabilityManager(context)
        val report = manager.inspectDevice()
        assertEquals(36, report.apiLevel)
        assertTrue(report.toExportableText().contains("NexCam Device Camera Capability Report"))
    }

    @Test
    fun `computational pipeline fuses frames and rejects high-motion frames`() = runTest {
        val f1 = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.rgb(80, 90, 100)) }
        val f2 = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.rgb(84, 92, 102)) }
        val f3Shaky = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.rgb(240, 240, 240)) }

        val res = NexComputationalPipeline.fuseFrames(
            frames = listOf(f1, f2, f3Shaky),
            enableHdrToneMap = true,
            enableDenoise = true,
            enableSharpen = true,
            digitalZoomRatio = 1.0f
        )

        assertEquals(2, res.framesFused)
        assertEquals(1, res.framesRejectedForMotion)
        assertEquals(64, res.bitmap.width)
    }

    @Test
    fun `color grading and template rendering produce real modified bitmaps`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val source = Bitmap.createBitmap(120, 120, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.rgb(180, 100, 60))
        }
        val bwOut = NexComputationalPipeline.applyColorGrade(
            source = source,
            params = ColorGradeParams(monochrome = true)
        )
        val centerPx = bwOut.getPixel(60, 60)
        val r = (centerPx ushr 16) and 0xFF
        val g = (centerPx ushr 8) and 0xFF
        val b = centerPx and 0xFF
        assertEquals(r, g)
        assertEquals(g, b)
        assertNotEquals(source.getPixel(60, 60), centerPx)

        val tpl = NexTemplateCatalog.allTemplates.first()
        val rendered = NexComputationalPipeline.renderTemplate(context, source, tpl, tpl.defaultEdit)
        assertEquals(1440, rendered.width)
        assertTrue(rendered.height >= 1440)
    }
}
