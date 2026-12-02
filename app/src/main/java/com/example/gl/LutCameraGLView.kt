package com.example.gl

import android.content.Context
import android.graphics.Outline
import android.graphics.SurfaceTexture
import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.util.Size
import android.view.Surface
import android.view.View
import android.view.ViewOutlineProvider
import androidx.camera.core.Preview
import androidx.camera.core.SurfaceRequest
import com.example.lut.LutData
import com.example.model.ColorGradeParams
import java.util.concurrent.Executor
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

/**
 * Framework-managed GLSurfaceView implementing CameraX Preview.SurfaceProvider.
 * Uses Android's standard GLSurfaceView EGL lifecycle (avoiding custom EGL14/TextureView issues)
 * to render live camera frames through the 3D LUT & color grading GLSL shader at 60fps.
 */
class LutCameraGLView(context: Context) : GLSurfaceView(context), Preview.SurfaceProvider {

    private var shader: LutShaderProgram? = null
    private var oesTextureId: Int = 0
    private var lutTextureId: Int = 0
    private var cameraSurfaceTexture: SurfaceTexture? = null
    private var cameraSurface: Surface? = null

    private var viewWidth: Int = 1
    private var viewHeight: Int = 1
    private var bufferSize: Size = Size(1920, 1080)
    private var rotationDegrees: Int = 90

    private val stMatrix = FloatArray(16).apply {
        System.arraycopy(LutShaderProgram.IDENTITY_MATRIX, 0, this, 0, 16)
    }

    @Volatile
    private var pendingLutData: LutData = LutData.identity()
    @Volatile
    private var lutDirty: Boolean = true
    @Volatile
    private var currentLutSize: Int = LutData.GPU_LUT_SIZE

    @Volatile
    private var currentGrade: ColorGradeParams = ColorGradeParams.DEFAULT
    @Volatile
    private var isOriginalBypass: Boolean = false

    private var pendingSurfaceRequest: SurfaceRequest? = null

    private val glExecutor = Executor { runnable ->
        queueEvent(runnable)
    }

    init {
        setEGLContextClientVersion(2)
        setPreserveEGLContextOnPause(true)
        clipToOutline = true
        outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) {
                val radiusPx = 22f * view.resources.displayMetrics.density
                outline.setRoundRect(0, 0, view.width, view.height, radiusPx)
            }
        }

        setRenderer(object : Renderer {
            override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
                shader = LutShaderProgram(isExternalOes = true).apply { init(flipYTexCoord = false) }
                oesTextureId = createOesTexture()
                lutTextureId = LutShaderProgram.uploadLutTexture(0, pendingLutData)
                lutDirty = false

                cameraSurfaceTexture?.setOnFrameAvailableListener(null)
                cameraSurface?.release()
                cameraSurfaceTexture?.release()

                val camSt = SurfaceTexture(oesTextureId).apply {
                    setOnFrameAvailableListener {
                        requestRender()
                    }
                }
                cameraSurfaceTexture = camSt

                pendingSurfaceRequest?.let { req ->
                    pendingSurfaceRequest = null
                    provideSurfaceOnGlThread(req)
                }
            }

            override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
                viewWidth = width.coerceAtLeast(1)
                viewHeight = height.coerceAtLeast(1)
                GLES20.glViewport(0, 0, viewWidth, viewHeight)
            }

            override fun onDrawFrame(gl: GL10?) {
                val st = cameraSurfaceTexture ?: return
                runCatching {
                    st.updateTexImage()
                    st.getTransformMatrix(stMatrix)
                }

                if (lutDirty) {
                    lutTextureId = LutShaderProgram.uploadLutTexture(lutTextureId, pendingLutData)
                    lutDirty = false
                }

                GLES20.glClearColor(0.03f, 0.03f, 0.04f, 1f)
                GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)

                val isRotated = rotationDegrees == 90 || rotationDegrees == 270
                val bufW = if (isRotated) bufferSize.height else bufferSize.width
                val bufH = if (isRotated) bufferSize.width else bufferSize.height
                val bufAspect = bufW.toFloat() / bufH.coerceAtLeast(1).toFloat()
                val viewAspect = viewWidth.toFloat() / viewHeight.coerceAtLeast(1).toFloat()

                val (cropX, cropY) = if (bufAspect > viewAspect) {
                    (bufAspect / viewAspect) to 1f
                } else {
                    1f to (viewAspect / bufAspect)
                }

                shader?.draw(
                    inputTextureId = oesTextureId,
                    lutTextureId = lutTextureId,
                    lutSize = currentLutSize,
                    texMatrix = stMatrix,
                    cropScaleX = cropX,
                    cropScaleY = cropY,
                    grade = currentGrade,
                    isOriginalBypass = isOriginalBypass
                )
            }
        })
        renderMode = RENDERMODE_WHEN_DIRTY
    }

    fun updateLutAndGrade(lutData: LutData?, grade: ColorGradeParams, isOriginal: Boolean) {
        if (lutData != null && lutData !== pendingLutData) {
            pendingLutData = lutData
            currentLutSize = lutData.size
            lutDirty = true
        }
        currentGrade = grade
        isOriginalBypass = isOriginal
        requestRender()
    }

    override fun onSurfaceRequested(request: SurfaceRequest) {
        bufferSize = request.resolution
        request.setTransformationInfoListener(glExecutor) { info ->
            rotationDegrees = info.rotationDegrees
        }
        queueEvent {
            if (cameraSurfaceTexture == null) {
                pendingSurfaceRequest = request
            } else {
                provideSurfaceOnGlThread(request)
            }
        }
    }

    private fun provideSurfaceOnGlThread(request: SurfaceRequest) {
        val st = cameraSurfaceTexture ?: run {
            pendingSurfaceRequest = request
            return
        }
        bufferSize = request.resolution
        st.setDefaultBufferSize(bufferSize.width, bufferSize.height)
        cameraSurface?.release()
        val newSurface = Surface(st)
        cameraSurface = newSurface
        request.provideSurface(newSurface, glExecutor) {
            // Released by CameraX
        }
    }

    private fun createOesTexture(): Int {
        val ids = IntArray(1)
        GLES20.glGenTextures(1, ids, 0)
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, ids[0])
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        return ids[0]
    }

    fun releaseResources() {
        pendingSurfaceRequest = null
        queueEvent {
            cameraSurfaceTexture?.setOnFrameAvailableListener(null)
            cameraSurface?.release()
            cameraSurface = null
            cameraSurfaceTexture?.release()
            cameraSurfaceTexture = null
            shader?.release()
            shader = null
            if (oesTextureId != 0) {
                GLES20.glDeleteTextures(1, intArrayOf(oesTextureId), 0)
                oesTextureId = 0
            }
            if (lutTextureId != 0) {
                GLES20.glDeleteTextures(1, intArrayOf(lutTextureId), 0)
                lutTextureId = 0
            }
        }
    }
}
