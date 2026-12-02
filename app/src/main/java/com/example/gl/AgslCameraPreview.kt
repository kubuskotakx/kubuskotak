package com.example.gl

import android.content.Context
import android.graphics.BitmapShader
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.camera.view.PreviewView
import com.example.lut.LutData
import com.example.model.ColorGradeParams

/**
 * Hardware-accelerated AGSL RuntimeShader 3D LUT + Color Grading helper for CameraX PreviewView
 * on Android 13+ (API 33+). Runs inside HWUI's RenderNode without spawning an app EGLContext
 * or SurfaceView, eliminating BLASTBufferQueue resize rejections and emulator eglQueryContext errors.
 */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
class AgslLutEffectHelper {

    private var runtimeShader: RuntimeShader? = null
    private var shaderInitFailed: Boolean = false
    private var lastLutData: LutData? = null
    private var lutBitmapShader: BitmapShader? = null
    private var currentLutSize: Int = LutData.GPU_LUT_SIZE

    fun createCompatiblePreviewView(context: Context): PreviewView {
        return PreviewView(context).apply {
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }

    fun applyEffect(
        previewView: PreviewView,
        lutData: LutData?,
        grade: ColorGradeParams,
        isOriginal: Boolean
    ) {
        if (isOriginal || (lutData == null && grade.isNeutral())) {
            previewView.setRenderEffect(null)
            return
        }

        val shader = ensureShader() ?: run {
            previewView.setRenderEffect(null)
            return
        }

        if (lutData != null && lutData !== lastLutData) {
            lastLutData = lutData
            currentLutSize = lutData.size
            val tiledBitmap = lutData.toTiledRgbaBitmap()
            lutBitmapShader = BitmapShader(
                tiledBitmap,
                Shader.TileMode.CLAMP,
                Shader.TileMode.CLAMP
            ).apply {
                filterMode = BitmapShader.FILTER_MODE_LINEAR
            }
        }

        val activeLutShader = lutBitmapShader ?: run {
            val fallback = LutData.identity()
            lastLutData = fallback
            currentLutSize = fallback.size
            BitmapShader(
                fallback.toTiledRgbaBitmap(),
                Shader.TileMode.CLAMP,
                Shader.TileMode.CLAMP
            ).apply {
                filterMode = BitmapShader.FILTER_MODE_LINEAR
            }.also { lutBitmapShader = it }
        }

        val width = previewView.width.coerceAtLeast(1).toFloat()
        val height = previewView.height.coerceAtLeast(1).toFloat()

        runCatching {
            shader.setInputShader("lutShader", activeLutShader)
            shader.setFloatUniform("iResolution", width, height)
            shader.setFloatUniform("uLutSize", currentLutSize.toFloat())
            shader.setFloatUniform("uLutIntensity", grade.lutIntensity)
            shader.setFloatUniform("uExposure", grade.exposure)
            shader.setFloatUniform("uContrast", grade.contrast)
            shader.setFloatUniform("uHighlights", grade.highlights)
            shader.setFloatUniform("uShadows", grade.shadows)
            shader.setFloatUniform("uTemperature", grade.temperature)
            shader.setFloatUniform("uTint", grade.tint)
            shader.setFloatUniform("uSaturation", grade.saturation)
            shader.setFloatUniform("uVibrance", grade.vibrance)
            shader.setFloatUniform("uFade", grade.fade)
            shader.setFloatUniform("uVignette", grade.vignette)

            previewView.setRenderEffect(
                RenderEffect.createRuntimeShaderEffect(shader, "inputShader")
            )
        }.onFailure { err ->
            Log.e("AgslLutEffect", "Failed applying AGSL RenderEffect", err)
            previewView.setRenderEffect(null)
        }
    }

    private fun ensureShader(): RuntimeShader? {
        if (shaderInitFailed) return null
        runtimeShader?.let { return it }
        return runCatching {
            RuntimeShader(AGSL_LUT_GRADE_SHADER).also { runtimeShader = it }
        }.onFailure { err ->
            Log.e("AgslLutEffect", "Failed compiling AGSL shader", err)
            shaderInitFailed = true
        }.getOrNull()
    }

    fun release() {
        runtimeShader = null
        lutBitmapShader = null
        lastLutData = null
    }

    companion object {
        private val AGSL_LUT_GRADE_SHADER = """
            uniform shader inputShader;
            uniform shader lutShader;
            uniform float2 iResolution;
            uniform float uLutSize;
            uniform float uLutIntensity;
            uniform float uExposure;
            uniform float uContrast;
            uniform float uHighlights;
            uniform float uShadows;
            uniform float uTemperature;
            uniform float uTint;
            uniform float uSaturation;
            uniform float uVibrance;
            uniform float uFade;
            uniform float uVignette;

            float3 sampleLut3D(float3 color) {
                float sz = max(uLutSize, 2.0);
                float maxIdx = sz - 1.0;
                float3 c = clamp(color, 0.0, 1.0);

                float bluePos = c.b * maxIdx;
                float slice0 = floor(bluePos);
                float slice1 = min(slice0 + 1.0, maxIdx);
                float fracB = bluePos - slice0;

                float rCoord = 0.5 + c.r * maxIdx;
                float gCoord = 0.5 + c.g * maxIdx;

                float3 col0 = lutShader.eval(float2(slice0 * sz + rCoord, gCoord)).rgb;
                float3 col1 = lutShader.eval(float2(slice1 * sz + rCoord, gCoord)).rgb;
                return mix(col0, col1, fracB);
            }

            half4 main(float2 fragCoord) {
                half4 src = inputShader.eval(fragCoord);
                float alpha = float(src.a);
                float3 col = alpha > 0.001 ? float3(src.rgb) / alpha : float3(0.0);

                // 1. Exposure (EV)
                col = col * exp2(uExposure);

                // 2. White Balance (Temperature & Tint)
                col.r += uTemperature * 0.12 + uTint * 0.06;
                col.g -= uTint * 0.09;
                col.b -= uTemperature * 0.12 - uTint * 0.06;
                col = clamp(col, 0.0, 1.0);

                // 3. Shadows & Highlights recovery
                float lum = dot(col, float3(0.2126, 0.7152, 0.0722));
                float shadowMask = (1.0 - lum) * (1.0 - lum);
                float highlightMask = lum * lum;
                col += uShadows * shadowMask * 0.35;
                col += uHighlights * highlightMask * 0.35;
                col = clamp(col, 0.0, 1.0);

                // 4. Contrast
                float contrastFactor = 1.0 + uContrast * 0.65;
                col = clamp((col - 0.5) * contrastFactor + 0.5, 0.0, 1.0);

                // 5. Vibrance & Saturation
                float lum2 = dot(col, float3(0.2126, 0.7152, 0.0722));
                float maxC = max(col.r, max(col.g, col.b));
                float minC = min(col.r, min(col.g, col.b));
                float satAmt = maxC - minC;
                float vibFactor = 1.0 + uVibrance * (1.0 - satAmt) * 0.9;
                col = mix(float3(lum2), col, vibFactor);
                col = mix(float3(lum2), col, 1.0 + uSaturation);
                col = clamp(col, 0.0, 1.0);

                // 6. 3D LUT Lookup + Intensity Mix
                float3 lutCol = sampleLut3D(col);
                col = mix(col, lutCol, clamp(uLutIntensity, 0.0, 1.0));

                // 7. Film Matte Fade
                if (uFade > 0.001) {
                    float lift = uFade * 0.14;
                    col = lift + col * (1.0 - lift);
                }

                // 8. Optical Lens Vignette
                if (uVignette > 0.001) {
                    float2 safeRes = max(iResolution, float2(1.0));
                    float2 d = (fragCoord / safeRes) - float2(0.5);
                    float distSq = dot(d, d);
                    float vig = smoothstep(0.65, 0.12, distSq * (0.7 + uVignette * 1.4));
                    col *= mix(1.0, vig, uVignette * 0.85);
                }

                col = clamp(col, 0.0, 1.0);
                return half4(half3(col * alpha), half(alpha));
            }
        """.trimIndent()
    }
}
