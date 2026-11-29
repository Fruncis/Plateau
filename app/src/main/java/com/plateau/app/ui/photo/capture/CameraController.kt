package com.plateau.app.ui.photo.capture

import android.content.Context
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.concurrent.Executors
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Immagine catturata: JPEG come uscito dal sensore, rotazione da applicare, se è speculare. */
class CapturedImage(val jpeg: ByteArray, val rotationDegrees: Int, val mirrored: Boolean)

interface CameraController {
    fun bind(lifecycleOwner: LifecycleOwner, previewView: PreviewView, useFrontCamera: Boolean)
    /** Luminanza media (piano Y, 0-255) dei fotogrammi della preview. */
    fun lumaFlow(): Flow<Double>
    suspend fun capture(): CapturedImage
}

/** CameraX: Preview + ImageCapture + ImageAnalysis. La preview frontale è speculare, il file salvato no. */
class CameraXController(private val context: Context) : CameraController {
    private val luma = MutableStateFlow(128.0)
    private var imageCapture: ImageCapture? = null
    private val analysisExecutor = Executors.newSingleThreadExecutor()

    override fun bind(lifecycleOwner: LifecycleOwner, previewView: PreviewView, useFrontCamera: Boolean) {
        val providerFuture = ProcessCameraProvider.getInstance(context)
        providerFuture.addListener({
            val provider = providerFuture.get()
            val preview = Preview.Builder().build().also { it.setSurfaceProvider(previewView.surfaceProvider) }
            val capture = ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY).build()
            val analysis = ImageAnalysis.Builder()
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build()
                .also { it.setAnalyzer(analysisExecutor) { frame -> luma.value = meanLuma(frame); frame.close() } }
            val selector = if (useFrontCamera) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
            provider.unbindAll()
            provider.bindToLifecycle(lifecycleOwner, selector, preview, capture, analysis)
            imageCapture = capture
            mirrored = false // ImageCapture in memoria non applica lo specchio della preview
        }, ContextCompat.getMainExecutor(context))
    }

    private var mirrored = false

    override fun lumaFlow(): Flow<Double> = luma.asStateFlow()

    override suspend fun capture(): CapturedImage = suspendCancellableCoroutine { cont ->
        val capture = imageCapture ?: return@suspendCancellableCoroutine cont.resumeWithException(IllegalStateException("Fotocamera non pronta"))
        capture.takePicture(ContextCompat.getMainExecutor(context), object : ImageCapture.OnImageCapturedCallback() {
            override fun onCaptureSuccess(image: ImageProxy) {
                val buffer = image.planes[0].buffer
                val bytes = ByteArray(buffer.remaining()).also { buffer.get(it) }
                val rotation = image.imageInfo.rotationDegrees
                image.close()
                cont.resume(CapturedImage(bytes, rotation, mirrored))
            }

            override fun onError(exception: ImageCaptureException) {
                cont.resumeWithException(exception)
            }
        })
    }

    private fun meanLuma(frame: ImageProxy): Double {
        val plane = frame.planes[0]
        val buffer = plane.buffer
        val step = 16
        var sum = 0L
        var n = 0
        var i = 0
        while (i < buffer.remaining()) {
            sum += buffer.get(i).toInt() and 0xFF
            n++
            i += step
        }
        return if (n == 0) 0.0 else sum.toDouble() / n
    }
}
