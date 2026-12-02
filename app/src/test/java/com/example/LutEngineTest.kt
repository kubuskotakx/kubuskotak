package com.example

import com.example.lut.BuiltinLutGenerator
import com.example.lut.LutData
import com.example.lut.LutImporter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.io.File

@RunWith(RobolectricTestRunner::class)
class LutEngineTest {

    @Test
    fun builtinProfilesGenerateValid33CubeLuts() {
        val profiles = BuiltinLutGenerator.getBuiltinProfiles()
        assertTrue(profiles.size >= 8)
        for (profile in profiles) {
            val lut = BuiltinLutGenerator.generateLutForId(profile.id)
            assertEquals(LutData.GPU_LUT_SIZE, lut.size)
            assertEquals(33 * 33 * 33 * 3, lut.rgbData.size)
        }
    }

    @Test
    fun tiledRgbaBitmapHasExpectedDimensions() {
        val identity = LutData.identity(33)
        val bmp = identity.toTiledRgbaBitmap()
        assertEquals(33 * 33, bmp.width)
        assertEquals(33, bmp.height)
    }

    @Test
    fun importCubeAndLightroomXmpSucceeds() {
        val context = RuntimeEnvironment.getApplication()
        val tempDir = File(context.cacheDir, "test_luts").apply {
            deleteRecursively()
            mkdirs()
        }

        // Create a valid 2x2x2 .cube LUT file
        val cubeFile = File(tempDir, "Test_Sony_Look.cube")
        cubeFile.writeText(
            """
            TITLE "Test Sony Look"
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
        )
        val cubeUri = android.net.Uri.fromFile(cubeFile)
        val cubeOutDir = File(context.cacheDir, "out_luts")
        val cubeResult = LutImporter.importFromUri(context, cubeUri, cubeOutDir)
        assertTrue(cubeResult.isSuccess)
        assertEquals("Test Sony Look", cubeResult.getOrNull()?.profile?.name)

        // Create a Lightroom .xmp preset file
        val xmpFile = File(tempDir, "Tokyo_Mood.xmp")
        xmpFile.writeText(
            """
            <x:xmpmeta xmlns:x="adobe:ns:meta/">
              <rdf:RDF xmlns:rdf="http://www.w3.org/1999/02/22-rdf-syntax-ns#">
                <rdf:Description rdf:about=""
                  xmlns:crs="http://ns.adobe.com/camera-raw-settings/1.0/"
                  crs:Exposure2012="+0.45"
                  crs:Contrast2012="20"
                  crs:Highlights2012="-35"
                  crs:Shadows2012="25"
                  crs:Vibrance="18"
                  crs:Saturation="-10"
                  crs:SplitToningShadowHue="210"
                  crs:SplitToningShadowSaturation="25" />
              </rdf:RDF>
            </x:xmpmeta>
            """.trimIndent()
        )
        val xmpUri = android.net.Uri.fromFile(xmpFile)
        val xmpResult = LutImporter.importFromUri(context, xmpUri, cubeOutDir)
        assertTrue(xmpResult.isSuccess)
        val importedXmp = xmpResult.getOrNull()
        assertNotNull(importedXmp)
        assertEquals(0.45f, importedXmp!!.profile.defaultGrade.exposure, 0.01f)
        assertEquals(0.20f, importedXmp.profile.defaultGrade.contrast, 0.01f)
    }

    @Test
    fun cpuLutProcessorRespectsOriginalBypassAndAppliesGrade() {
        val src = android.graphics.Bitmap.createBitmap(16, 16, android.graphics.Bitmap.Config.ARGB_8888)
        src.eraseColor(android.graphics.Color.rgb(120, 120, 120))
        val flLut = BuiltinLutGenerator.generateLutForId("builtin_fl")

        val oriOut = com.example.lut.CpuLutProcessor.processBitmapSync(
            source = src,
            lutData = flLut,
            grade = com.example.model.ColorGradeParams(exposure = 0.8f),
            isOriginal = true
        )
        assertEquals(android.graphics.Color.rgb(120, 120, 120), oriOut.getPixel(8, 8))

        val gradedOut = com.example.lut.CpuLutProcessor.processBitmapSync(
            source = src,
            lutData = flLut,
            grade = com.example.model.ColorGradeParams(exposure = 0.5f),
            isOriginal = false
        )
        val px = gradedOut.getPixel(8, 8)
        assertTrue(android.graphics.Color.red(px) > 120)
    }
}
