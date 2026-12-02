package com.example.gl

import android.graphics.Bitmap
import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.opengl.GLUtils
import com.example.lut.LutData
import com.example.model.ColorGradeParams
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer

/**
 * Shared OpenGL ES 2.0 Shader Program for real-time 3D LUT + direct color grading.
 * Supports both camera external OES textures and standard 2D bitmap textures.
 */
class LutShaderProgram(private val isExternalOes: Boolean) {

    private var programId: Int = 0
    private var aPositionLoc: Int = -1
    private var aTexCoordLoc: Int = -1
    private var uTexMatrixLoc: Int = -1
    private var uCropScaleLoc: Int = -1
    private var uInputTextureLoc: Int = -1
    private var uLutTextureLoc: Int = -1
    private var uLutSizeLoc: Int = -1
    private var uLutIntensityLoc: Int = -1
    private var uIsOriginalLoc: Int = -1
    private var uExposureLoc: Int = -1
    private var uContrastLoc: Int = -1
    private var uHighlightsLoc: Int = -1
    private var uShadowsLoc: Int = -1
    private var uTemperatureLoc: Int = -1
    private var uTintLoc: Int = -1
    private var uSaturationLoc: Int = -1
    private var uVibranceLoc: Int = -1
    private var uFadeLoc: Int = -1
    private var uVignetteLoc: Int = -1

    private val vertexBuffer: FloatBuffer = ByteBuffer
        .allocateDirect(QUAD_VERTICES.size * 4)
        .order(ByteOrder.nativeOrder())
        .asFloatBuffer()
        .apply {
            put(QUAD_VERTICES)
            position(0)
        }

    private val texCoordBuffer: FloatBuffer = ByteBuffer
        .allocateDirect(8 * 4)
        .order(ByteOrder.nativeOrder())
        .asFloatBuffer()

    fun init(flipYTexCoord: Boolean) {
        val texCoords = if (flipYTexCoord) TEX_COORDS_FLIPPED_Y else TEX_COORDS_NORMAL
        texCoordBuffer.clear()
        texCoordBuffer.put(texCoords)
        texCoordBuffer.position(0)

        val fragmentSource = buildFragmentShader(isExternalOes)
        programId = createProgram(VERTEX_SHADER, fragmentSource)
        aPositionLoc = GLES20.glGetAttribLocation(programId, "aPosition")
        aTexCoordLoc = GLES20.glGetAttribLocation(programId, "aTexCoord")
        uTexMatrixLoc = GLES20.glGetUniformLocation(programId, "uTexMatrix")
        uCropScaleLoc = GLES20.glGetUniformLocation(programId, "uCropScale")
        uInputTextureLoc = GLES20.glGetUniformLocation(programId, "uInputTexture")
        uLutTextureLoc = GLES20.glGetUniformLocation(programId, "uLutTexture")
        uLutSizeLoc = GLES20.glGetUniformLocation(programId, "uLutSize")
        uLutIntensityLoc = GLES20.glGetUniformLocation(programId, "uLutIntensity")
        uIsOriginalLoc = GLES20.glGetUniformLocation(programId, "uIsOriginal")
        uExposureLoc = GLES20.glGetUniformLocation(programId, "uExposure")
        uContrastLoc = GLES20.glGetUniformLocation(programId, "uContrast")
        uHighlightsLoc = GLES20.glGetUniformLocation(programId, "uHighlights")
        uShadowsLoc = GLES20.glGetUniformLocation(programId, "uShadows")
        uTemperatureLoc = GLES20.glGetUniformLocation(programId, "uTemperature")
        uTintLoc = GLES20.glGetUniformLocation(programId, "uTint")
        uSaturationLoc = GLES20.glGetUniformLocation(programId, "uSaturation")
        uVibranceLoc = GLES20.glGetUniformLocation(programId, "uVibrance")
        uFadeLoc = GLES20.glGetUniformLocation(programId, "uFade")
        uVignetteLoc = GLES20.glGetUniformLocation(programId, "uVignette")
    }

    fun draw(
        inputTextureId: Int,
        lutTextureId: Int,
        lutSize: Int,
        texMatrix: FloatArray,
        cropScaleX: Float,
        cropScaleY: Float,
        grade: ColorGradeParams,
        isOriginalBypass: Boolean
    ) {
        if (programId == 0) return
        GLES20.glUseProgram(programId)

        GLES20.glUniformMatrix4fv(uTexMatrixLoc, 1, false, texMatrix, 0)
        GLES20.glUniform2f(uCropScaleLoc, cropScaleX, cropScaleY)

        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        val target = if (isExternalOes) GLES11Ext.GL_TEXTURE_EXTERNAL_OES else GLES20.GL_TEXTURE_2D
        GLES20.glBindTexture(target, inputTextureId)
        GLES20.glUniform1i(uInputTextureLoc, 0)

        GLES20.glActiveTexture(GLES20.GL_TEXTURE1)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, lutTextureId)
        GLES20.glUniform1i(uLutTextureLoc, 1)

        GLES20.glUniform1f(uLutSizeLoc, lutSize.toFloat())
        GLES20.glUniform1f(uLutIntensityLoc, grade.lutIntensity)
        GLES20.glUniform1f(uIsOriginalLoc, if (isOriginalBypass) 1.0f else 0.0f)

        GLES20.glUniform1f(uExposureLoc, grade.exposure)
        GLES20.glUniform1f(uContrastLoc, grade.contrast)
        GLES20.glUniform1f(uHighlightsLoc, grade.highlights)
        GLES20.glUniform1f(uShadowsLoc, grade.shadows)
        GLES20.glUniform1f(uTemperatureLoc, grade.temperature)
        GLES20.glUniform1f(uTintLoc, grade.tint)
        GLES20.glUniform1f(uSaturationLoc, grade.saturation)
        GLES20.glUniform1f(uVibranceLoc, grade.vibrance)
        GLES20.glUniform1f(uFadeLoc, grade.fade)
        GLES20.glUniform1f(uVignetteLoc, grade.vignette)

        vertexBuffer.position(0)
        GLES20.glEnableVertexAttribArray(aPositionLoc)
        GLES20.glVertexAttribPointer(aPositionLoc, 2, GLES20.GL_FLOAT, false, 0, vertexBuffer)

        texCoordBuffer.position(0)
        GLES20.glEnableVertexAttribArray(aTexCoordLoc)
        GLES20.glVertexAttribPointer(aTexCoordLoc, 2, GLES20.GL_FLOAT, false, 0, texCoordBuffer)

        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)

        GLES20.glDisableVertexAttribArray(aPositionLoc)
        GLES20.glDisableVertexAttribArray(aTexCoordLoc)
    }

    fun release() {
        if (programId != 0) {
            GLES20.glDeleteProgram(programId)
            programId = 0
        }
    }

    companion object {
        private val QUAD_VERTICES = floatArrayOf(
            -1f, -1f,
             1f, -1f,
            -1f,  1f,
             1f,  1f
        )

        // OpenGL standard: bottom-left (0,0), top-right (1,1) — used with SurfaceTexture
        private val TEX_COORDS_NORMAL = floatArrayOf(
            0f, 0f,
            1f, 0f,
            0f, 1f,
            1f, 1f
        )

        // Flipped Y for Bitmap display in EGL window surface (y=+1 is top -> v=0 top of bitmap)
        private val TEX_COORDS_FLIPPED_Y = floatArrayOf(
            0f, 1f,
            1f, 1f,
            0f, 0f,
            1f, 0f
        )

        val IDENTITY_MATRIX = floatArrayOf(
            1f, 0f, 0f, 0f,
            0f, 1f, 0f, 0f,
            0f, 0f, 1f, 0f,
            0f, 0f, 0f, 1f
        )

        fun uploadLutTexture(existingTexId: Int, lutData: LutData): Int {
            val texId = if (existingTexId != 0) {
                existingTexId
            } else {
                val ids = IntArray(1)
                GLES20.glGenTextures(1, ids, 0)
                ids[0]
            }
            val bitmap = lutData.toTiledRgbaBitmap()
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texId)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
            GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bitmap, 0)
            bitmap.recycle()
            return texId
        }

        fun uploadBitmapTexture(existingTexId: Int, bitmap: Bitmap): Int {
            val texId = if (existingTexId != 0) {
                existingTexId
            } else {
                val ids = IntArray(1)
                GLES20.glGenTextures(1, ids, 0)
                ids[0]
            }
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texId)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
            GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bitmap, 0)
            return texId
        }

        private const val VERTEX_SHADER = """
            attribute vec4 aPosition;
            attribute vec2 aTexCoord;
            uniform mat4 uTexMatrix;
            uniform vec2 uCropScale;
            varying vec2 vTexCoord;
            varying vec2 vScreenCoord;
            void main() {
                gl_Position = vec4(aPosition.xy * uCropScale, 0.0, 1.0);
                vTexCoord = (uTexMatrix * vec4(aTexCoord, 0.0, 1.0)).xy;
                vScreenCoord = aPosition.xy * 0.5 + 0.5;
            }
        """

        private fun buildFragmentShader(isExternalOes: Boolean): String {
            val extHeader = if (isExternalOes) {
                "#extension GL_OES_EGL_image_external : require\n"
            } else {
                ""
            }
            val samplerType = if (isExternalOes) "samplerExternalOES" else "sampler2D"

            return """
                $extHeader
                #ifdef GL_FRAGMENT_PRECISION_HIGH
                precision highp float;
                #else
                precision mediump float;
                #endif
                varying vec2 vTexCoord;
                varying vec2 vScreenCoord;
                uniform $samplerType uInputTexture;
                uniform sampler2D uLutTexture;
                uniform float uLutSize;
                uniform float uLutIntensity;
                uniform float uIsOriginal;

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

                vec3 sampleLut3D(vec3 color) {
                    float size = max(uLutSize, 2.0);
                    float maxIdx = size - 1.0;
                    float totalWidth = size * size;
                    vec3 c = clamp(color, 0.0, 1.0);

                    float bluePos = c.b * maxIdx;
                    float slice0 = floor(bluePos);
                    float slice1 = min(slice0 + 1.0, maxIdx);
                    float fracB = bluePos - slice0;

                    float rCoord = 0.5 + c.r * maxIdx;
                    float vCoord = (0.5 + c.g * maxIdx) / size;

                    float u0 = (slice0 * size + rCoord) / totalWidth;
                    float u1 = (slice1 * size + rCoord) / totalWidth;

                    vec3 col0 = texture2D(uLutTexture, vec2(u0, vCoord)).rgb;
                    vec3 col1 = texture2D(uLutTexture, vec2(u1, vCoord)).rgb;
                    return mix(col0, col1, fracB);
                }

                void main() {
                    vec4 src = texture2D(uInputTexture, vTexCoord);
                    if (uIsOriginal > 0.5) {
                        gl_FragColor = vec4(src.rgb, 1.0);
                        return;
                    }

                    vec3 col = src.rgb;

                    // 1. Exposure (EV)
                    col = col * pow(2.0, uExposure);

                    // 2. White Balance (Temperature & Tint)
                    col.r += uTemperature * 0.12 + uTint * 0.06;
                    col.g -= uTint * 0.09;
                    col.b -= uTemperature * 0.12 - uTint * 0.06;
                    col = clamp(col, 0.0, 1.0);

                    // 3. Shadows & Highlights recovery
                    float lum = dot(col, vec3(0.2126, 0.7152, 0.0722));
                    float shadowMask = pow(1.0 - lum, 2.0);
                    float highlightMask = pow(lum, 2.0);
                    col += uShadows * shadowMask * 0.35;
                    col += uHighlights * highlightMask * 0.35;
                    col = clamp(col, 0.0, 1.0);

                    // 4. Contrast
                    float contrastFactor = 1.0 + uContrast * 0.65;
                    col = clamp((col - 0.5) * contrastFactor + 0.5, 0.0, 1.0);

                    // 5. Vibrance & Saturation
                    float lum2 = dot(col, vec3(0.2126, 0.7152, 0.0722));
                    float maxC = max(col.r, max(col.g, col.b));
                    float minC = min(col.r, min(col.g, col.b));
                    float satAmt = maxC - minC;
                    float vibFactor = 1.0 + uVibrance * (1.0 - satAmt) * 0.9;
                    col = mix(vec3(lum2), col, vibFactor);
                    col = mix(vec3(lum2), col, 1.0 + uSaturation);
                    col = clamp(col, 0.0, 1.0);

                    // 6. 3D LUT Lookup + Intensity Mix
                    vec3 lutCol = sampleLut3D(col);
                    col = mix(col, lutCol, clamp(uLutIntensity, 0.0, 1.0));

                    // 7. Film Matte Fade
                    if (uFade > 0.001) {
                        float lift = uFade * 0.14;
                        col = lift + col * (1.0 - lift);
                    }

                    // 8. Optical Lens Vignette
                    if (uVignette > 0.001) {
                        vec2 d = vScreenCoord - vec2(0.5);
                        float distSq = dot(d, d);
                        float vig = smoothstep(0.65, 0.12, distSq * (0.7 + uVignette * 1.4));
                        col *= mix(1.0, vig, uVignette * 0.85);
                    }

                    gl_FragColor = vec4(clamp(col, 0.0, 1.0), 1.0);
                }
            """.trimIndent()
        }

        private fun createProgram(vertexSource: String, fragmentSource: String): Int {
            val vs = compileShader(GLES20.GL_VERTEX_SHADER, vertexSource)
            val fs = compileShader(GLES20.GL_FRAGMENT_SHADER, fragmentSource)
            if (vs == 0 || fs == 0) {
                if (vs != 0) GLES20.glDeleteShader(vs)
                if (fs != 0) GLES20.glDeleteShader(fs)
                return 0
            }
            val program = GLES20.glCreateProgram()
            GLES20.glAttachShader(program, vs)
            GLES20.glAttachShader(program, fs)
            GLES20.glLinkProgram(program)
            val linkStatus = IntArray(1)
            GLES20.glGetProgramiv(program, GLES20.GL_LINK_STATUS, linkStatus, 0)
            GLES20.glDeleteShader(vs)
            GLES20.glDeleteShader(fs)
            if (linkStatus[0] == 0) {
                android.util.Log.e("LutShaderProgram", "Link failed: ${GLES20.glGetProgramInfoLog(program)}")
                GLES20.glDeleteProgram(program)
                return 0
            }
            return program
        }

        private fun compileShader(type: Int, source: String): Int {
            val shader = GLES20.glCreateShader(type)
            GLES20.glShaderSource(shader, source)
            GLES20.glCompileShader(shader)
            val compiled = IntArray(1)
            GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, compiled, 0)
            if (compiled[0] == 0) {
                android.util.Log.e("LutShaderProgram", "Compile failed: ${GLES20.glGetShaderInfoLog(shader)}")
                GLES20.glDeleteShader(shader)
                return 0
            }
            return shader
        }
    }
}
