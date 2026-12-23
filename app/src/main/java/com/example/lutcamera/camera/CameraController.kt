package com.example.lutcamera.camera

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.net.Uri
import android.view.Surface
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat
import androidx.exifinterface.media.ExifInterface
import androidx.lifecycle.LifecycleOwner
import com.example.lutcamera.data.LutCube
import com.example.lutcamera.gl.EglOffscreenProcessor
import com.example.lutcamera.media.MediaSaver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.util.concurrent.Executors
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class CameraController(private val context: Context) {

    private var cameraProvider: ProcessCameraProvider? = null
    private var imageCapture: ImageCapture? = null
    private var previewSurface: Surface? = null
    private val captureExecutor = Executors.newSingleThreadExecutor()

    fun bind(
        lifecycleOwner: LifecycleOwner,
        surfaceTexture: SurfaceTexture,
        lensFacing: Int,
        onBufferSize: (width: Int, height: Int) -> Unit,
        onError: (Throwable) -> Unit
    ) {
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({
            try {
                val provider = future.get()
                cameraProvider = provider

                val preview = Preview.Builder().build()
                preview.setSurfaceProvider { request ->
                    val res = request.resolution
                    surfaceTexture.setDefaultBufferSize(res.width, res.height)
                    onBufferSize(res.width, res.height)

                    previewSurface?.release()
                    val surface = Surface(surfaceTexture)
                    previewSurface = surface
                    request.provideSurface(surface, ContextCompat.getMainExecutor(context)) {
                        surface.release()
                        if (previewSurface === surface) previewSurface = null
                    }
                }

                val capture = ImageCapture.Builder()
                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
                    .build()
                imageCapture = capture

                val selector = CameraSelector.Builder()
                    .requireLensFacing(lensFacing)
                    .build()

                provider.unbindAll()
                provider.bindToLifecycle(lifecycleOwner, selector, preview, capture)
            } catch (t: Throwable) {
                onError(t)
            }
        }, ContextCompat.getMainExecutor(context))
    }

    suspend fun captureAndSave(
        lut: LutCube?,
        lutName: String,
        intensity: Float,
        mirrorHorizontal: Boolean
    ): Uri {
        val capture = imageCapture ?: error("Camera not ready")
        val jpegBytes = captureJpegBytes(capture)

        return withContext(Dispatchers.Default) {
            val decoded = decodeWithExifTransform(jpegBytes, mirrorHorizontal)
            var graded: Bitmap? = null
            try {
                val toSave = if (lut != null && intensity > 0.001f) {
                    graded = EglOffscreenProcessor.applyLut(decoded, lut, intensity)
                    graded
                } else {
                    decoded
                }
                withContext(Dispatchers.IO) {
                    MediaSaver.saveJpeg(context, toSave, lutName)
                }
            } finally {
                if (graded != null && graded !== decoded && !graded.isRecycled) {
                    graded.recycle()
                }
                if (!decoded.isRecycled) {
                    decoded.recycle()
                }
            }
        }
    }

    private suspend fun captureJpegBytes(capture: ImageCapture): ByteArray =
        suspendCancellableCoroutine { cont ->
            capture.takePicture(
                captureExecutor,
                object : ImageCapture.OnImageCapturedCallback() {
                    override fun onCaptureSuccess(image: ImageProxy) {
                        try {
                            val buffer = image.planes[0].buffer
                            val bytes = ByteArray(buffer.remaining())
                            buffer.get(bytes)
                            image.close()
                            cont.resume(bytes)
                        } catch (t: Throwable) {
                            image.close()
                            cont.resumeWithException(t)
                        }
                    }

                    override fun onError(exception: ImageCaptureException) {
                        cont.resumeWithException(exception)
                    }
                }
            )
        }

    private fun decodeWithExifTransform(bytes: ByteArray, mirrorHorizontal: Boolean): Bitmap {
        val exif = ExifInterface(ByteArrayInputStream(bytes))
        val orientation = exif.getAttributeInt(
            ExifInterface.TAG_ORIENTATION,
            ExifInterface.ORIENTATION_NORMAL
        )

        val opts = BitmapFactory.Options().apply {
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val raw = try {
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
        } catch (_: OutOfMemoryError) {
            // Safe fallback for high-MP captures on mid-range RAM (e.g., Realme XT 64MP mode)
            opts.inSampleSize = 2
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
        } ?: error("Failed to decode captured JPEG")

        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.postScale(-1f, 1f)
            }
        }
        if (mirrorHorizontal) {
            matrix.postScale(-1f, 1f)
        }

        if (matrix.isIdentity) return raw
        val transformed = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
        if (transformed !== raw) raw.recycle()
        return transformed
    }

    fun shutdown() {
        previewSurface?.release()
        previewSurface = null
        cameraProvider?.unbindAll()
        captureExecutor.shutdown()
    }
}
