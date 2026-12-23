package com.example.lutcamera.gl

import android.graphics.SurfaceTexture
import android.opengl.GLES11Ext
import android.opengl.GLES30
import android.opengl.GLSurfaceView
import com.example.lutcamera.data.LutCube
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.concurrent.atomic.AtomicBoolean
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

class LutPreviewRenderer(
    private val onSurfaceTextureReady: (SurfaceTexture) -> Unit,
    private val onFrameAvailable: () -> Unit
) : GLSurfaceView.Renderer {

    private var program = 0
    private var cameraTexId = 0
    private var lutTexId = 0
    private var surfaceTexture: SurfaceTexture? = null

    private var uTexMatrixLoc = -1
    private var uCropScaleLoc = -1
    private var uCameraTexLoc = -1
    private var uLutTexLoc = -1
    private var uHasLutLoc = -1
    private var uLutSizeLoc = -1
    private var uIntensityLoc = -1

    private val texMatrix = FloatArray(16)
    private val frameAvailable = AtomicBoolean(false)

    @Volatile
    private var pendingLut: LutCube? = null
    @Volatile
    private var lutDirty = false
    @Volatile
    private var activeLut: LutCube? = null
    @Volatile
    private var lutSize = 1f
    @Volatile
    private var intensity = 1f

    private var viewWidth = 1
    private var viewHeight = 1
    private var bufferWidth = 0
    private var bufferHeight = 0

    private val vertexBuffer: FloatBuffer = createFloatBuffer(
        floatArrayOf(
            -1f, -1f,
             1f, -1f,
            -1f,  1f,
             1f,  1f
        )
    )
    private val texCoordBuffer: FloatBuffer = createFloatBuffer(
        floatArrayOf(
            0f, 0f,
            1f, 0f,
            0f, 1f,
            1f, 1f
        )
    )

    fun setLut(lut: LutCube?) {
        pendingLut = lut
        activeLut = lut
        lutDirty = true
    }

    fun setIntensity(value: Float) {
        intensity = value.coerceIn(0f, 1f)
    }

    fun setBufferSize(width: Int, height: Int) {
        bufferWidth = width
        bufferHeight = height
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES30.glClearColor(0f, 0f, 0f, 1f)

        program = LutShaders.buildProgram(LutShaders.PREVIEW_VERTEX, LutShaders.PREVIEW_FRAGMENT)
        uTexMatrixLoc = GLES30.glGetUniformLocation(program, "uTexMatrix")
        uCropScaleLoc = GLES30.glGetUniformLocation(program, "uCropScale")
        uCameraTexLoc = GLES30.glGetUniformLocation(program, "uCameraTex")
        uLutTexLoc = GLES30.glGetUniformLocation(program, "uLutTex")
        uHasLutLoc = GLES30.glGetUniformLocation(program, "uHasLut")
        uLutSizeLoc = GLES30.glGetUniformLocation(program, "uLutSize")
        uIntensityLoc = GLES30.glGetUniformLocation(program, "uIntensity")

        val texIds = IntArray(1)
        GLES30.glGenTextures(1, texIds, 0)
        cameraTexId = texIds[0]
        GLES30.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, cameraTexId)
        GLES30.glTexParameteri(
            GLES11Ext.GL_TEXTURE_EXTERNAL_OES,
            GLES30.GL_TEXTURE_MIN_FILTER,
            GLES30.GL_LINEAR
        )
        GLES30.glTexParameteri(
            GLES11Ext.GL_TEXTURE_EXTERNAL_OES,
            GLES30.GL_TEXTURE_MAG_FILTER,
            GLES30.GL_LINEAR
        )
        GLES30.glTexParameteri(
            GLES11Ext.GL_TEXTURE_EXTERNAL_OES,
            GLES30.GL_TEXTURE_WRAP_S,
            GLES30.GL_CLAMP_TO_EDGE
        )
        GLES30.glTexParameteri(
            GLES11Ext.GL_TEXTURE_EXTERNAL_OES,
            GLES30.GL_TEXTURE_WRAP_T,
            GLES30.GL_CLAMP_TO_EDGE
        )

        // Restore active LUT after GL context loss
        lutTexId = 0
        pendingLut = activeLut
        lutDirty = activeLut != null

        surfaceTexture?.release()
        val st = SurfaceTexture(cameraTexId)
        st.setOnFrameAvailableListener {
            frameAvailable.set(true)
            onFrameAvailable()
        }
        surfaceTexture = st
        onSurfaceTextureReady(st)
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        viewWidth = width.coerceAtLeast(1)
        viewHeight = height.coerceAtLeast(1)
        GLES30.glViewport(0, 0, viewWidth, viewHeight)
    }

    override fun onDrawFrame(gl: GL10?) {
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)

        val st = surfaceTexture ?: return
        if (frameAvailable.compareAndSet(true, false)) {
            st.updateTexImage()
        }
        st.getTransformMatrix(texMatrix)

        if (lutDirty) {
            lutDirty = false
            val lut = pendingLut
            if (lut != null) {
                lutTexId = LutShaders.uploadLutTexture3D(lut, lutTexId)
                lutSize = lut.size.toFloat()
            } else if (lutTexId != 0) {
                GLES30.glDeleteTextures(1, intArrayOf(lutTexId), 0)
                lutTexId = 0
                lutSize = 1f
            }
        }

        val (scaleX, scaleY) = computeCropScale()

        GLES30.glUseProgram(program)

        GLES30.glUniformMatrix4fv(uTexMatrixLoc, 1, false, texMatrix, 0)
        GLES30.glUniform2f(uCropScaleLoc, scaleX, scaleY)

        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, cameraTexId)
        GLES30.glUniform1i(uCameraTexLoc, 0)

        if (lutTexId != 0) {
            GLES30.glActiveTexture(GLES30.GL_TEXTURE1)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_3D, lutTexId)
            GLES30.glUniform1i(uLutTexLoc, 1)
            GLES30.glUniform1i(uHasLutLoc, 1)
            GLES30.glUniform1f(uLutSizeLoc, lutSize)
            GLES30.glUniform1f(uIntensityLoc, intensity)
        } else {
            GLES30.glUniform1i(uHasLutLoc, 0)
            GLES30.glUniform1f(uIntensityLoc, 0f)
        }

        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 2, GLES30.GL_FLOAT, false, 0, vertexBuffer)

        GLES30.glEnableVertexAttribArray(1)
        GLES30.glVertexAttribPointer(1, 2, GLES30.GL_FLOAT, false, 0, texCoordBuffer)

        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)

        GLES30.glDisableVertexAttribArray(0)
        GLES30.glDisableVertexAttribArray(1)
    }

    private fun computeCropScale(): Pair<Float, Float> {
        if (bufferWidth <= 0 || bufferHeight <= 0) return 1f to 1f
        val viewAspect = viewWidth.toFloat() / viewHeight.toFloat()
        // Camera buffer in portrait is rotated 90 deg by texMatrix
        val bufAspect = bufferHeight.toFloat() / bufferWidth.toFloat()
        return if (viewAspect > bufAspect) {
            1f to (bufAspect / viewAspect)
        } else {
            (viewAspect / bufAspect) to 1f
        }
    }

    fun release() {
        surfaceTexture?.release()
        surfaceTexture = null
    }

    private fun createFloatBuffer(data: FloatArray): FloatBuffer {
        return ByteBuffer.allocateDirect(data.size * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .apply {
                put(data)
                position(0)
            }
    }
}
