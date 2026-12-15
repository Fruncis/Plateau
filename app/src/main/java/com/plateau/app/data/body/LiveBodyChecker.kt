package com.plateau.app.data.body

import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.pose.PoseDetection
import com.google.mlkit.vision.pose.defaults.PoseDetectorOptions
import com.plateau.app.domain.body.BodyMask
import com.plateau.app.domain.body.CaptureCheck
import com.plateau.app.domain.body.CaptureConditions
import com.plateau.app.domain.body.CaptureQuality
import com.plateau.app.domain.body.Landmark
import com.plateau.app.domain.body.LumaImage
import com.plateau.app.domain.body.Point
import com.plateau.app.domain.body.PoseLandmarks
import android.graphics.Bitmap
import android.graphics.Matrix
import com.plateau.app.BuildConfig
import com.plateau.app.domain.body.PalmVote
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Calendar
import java.util.concurrent.Executor
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject

/**
 * Controlli dal vivo sull'anteprima della fotocamera, tutto sul telefono.
 *
 * Al massimo ogni [MIN_INTERVAL_MS] usa il pose detector veloce (STREAM_MODE) e la luminanza del piano Y.
 * Non c'è segmentazione: la maschera è il rettangolo che contiene i landmark, allargato del 15%.
 * Per questo il controllo delle ombre conta anche il contorno del corpo dentro il rettangolo: è una stima
 * per eccesso e il dettaglio lo dice ([LIVE_SHADOW_NOTE]); la foto salvata usa la segmentazione e lo esclude.
 *
 * Spazio delle coordinate: landmark, maschera e luminanza stanno tutti nell'immagine **dritta**
 * (ruotata di rotationDegrees, come la vede ML Kit), ridotta di [SUBSAMPLE] e, con la fotocamera
 * frontale ([mirrored]), specchiata in orizzontale come l'anteprima e come la foto salvata.
 *
 * Va chiuso con [close] (detector ed executor).
 */
class LiveBodyChecker @Inject constructor(private val palmDetector: PalmDetector) : ImageAnalysis.Analyzer {

    /** Executor su cui CameraX deve chiamare [analyze]; anche i risultati di ML Kit arrivano qui. */
    val executor: ExecutorService = Executors.newSingleThreadExecutor()

    // I risultati di ML Kit possono arrivare dopo close(): se l'executor è già chiuso girano sul thread di ML Kit.
    private val listenerExecutor = Executor { r ->
        try { executor.execute(r) } catch (e: RejectedExecutionException) { r.run() }
    }

    private val detector = PoseDetection.getClient(
        PoseDetectorOptions.Builder().setDetectorMode(PoseDetectorOptions.STREAM_MODE).build()
    )
    private val busy = AtomicBoolean(false)
    private val closed = AtomicBoolean(false)
    private var lastStart = 0L

    private val _checks = MutableStateFlow<List<CaptureCheck>>(emptyList())
    val checks: StateFlow<List<CaptureCheck>> = _checks.asStateFlow()

    /** Condizioni dell'ultimo scatto della posa scelta (impostate dal ViewModel). */
    @Volatile var reference: CaptureConditions? = null

    /** Cerca il palmo aperto (modo "Con la mano", in attesa). Spento: nessun costo. */
    @Volatile var palmEnabled: Boolean = false
        // il voto vive sul thread dell'analisi: qui si chiede solo di azzerarlo, lo fa checkPalm
        set(value) { field = value; if (!value) palmResetPending = true }

    private val palmVote = PalmVote()
    @Volatile private var palmBroken = false
    @Volatile private var palmResetPending = false
    private var lastPalm = 0L
    private val _palm = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    /** Un evento ogni volta che il palmo è visto in 3 degli ultimi 5 controlli. */
    val palm: SharedFlow<Unit> = _palm.asSharedFlow()

    private val _palmFailed = MutableStateFlow(false)
    /** true se il riconoscitore del palmo non funziona su questo telefono. */
    val palmFailed: StateFlow<Boolean> = _palmFailed.asStateFlow()

    private val _palmProbe = MutableStateFlow<String?>(null)
    /** Solo nella build di prova ([BuildConfig.PALM_PROBE]): cosa vede il riconoscitore. */
    val palmProbe: StateFlow<String?> = _palmProbe.asStateFlow()
    private val probeVote = ArrayDeque<Boolean>()

    /** true con la fotocamera frontale: i dati vengono specchiati come l'anteprima. */
    @Volatile var mirrored: Boolean = false

    /** Svuota i controlli (es. cambio posa o fotocamera) finché arriva un nuovo risultato. */
    fun reset() {
        _checks.value = emptyList()
    }

    @OptIn(ExperimentalGetImage::class)
    override fun analyze(image: ImageProxy) {
        val now = SystemClock.elapsedRealtime()
        if (!closed.get() && !palmBroken && (palmEnabled || BuildConfig.PALM_PROBE) && now - lastPalm >= PALM_INTERVAL_MS && !busy.get()) {
            lastPalm = now
            checkPalm(image)
        }
        val media = image.image
        if (closed.get() || media == null || now - lastStart < MIN_INTERVAL_MS || !busy.compareAndSet(false, true)) {
            image.close()
            return
        }
        lastStart = now
        val rotation = image.imageInfo.rotationDegrees
        val mirror = mirrored
        val luma = try {
            uprightLuma(image, rotation, mirror)
        } catch (e: Exception) {
            busy.set(false)
            image.close()
            return
        }
        // L'immagine resta aperta finché ML Kit non ha finito, poi si chiude sempre.
        detector.process(InputImage.fromMediaImage(media, rotation))
            .addOnSuccessListener(listenerExecutor) { pose ->
                if (closed.get()) return@addOnSuccessListener
                val landmarks = toLumaSpace(pose.toPoseLandmarks(), luma.width, mirror)
                if (landmarks.points.isEmpty()) { // nessuna persona nell'inquadratura
                    _checks.value = emptyList()
                    return@addOnSuccessListener
                }
                val conditions = CaptureQuality.conditions(landmarks, landmarkRectMask(landmarks, luma.width, luma.height), luma, hourNow())
                _checks.value = CaptureQuality.checks(conditions, reference).map {
                    if (it.id == "shadows") it.copy(detail = it.detail + LIVE_SHADOW_NOTE) else it
                }
            }
            .addOnCompleteListener(listenerExecutor) {
                image.close()
                busy.set(false)
            }
    }

    /** Sul thread dell'analisi, prima del pose detector: l'immagine è ancora aperta. */
    private fun checkPalm(image: ImageProxy) {
        val result = try {
            val raw = image.toBitmap()
            val upright = if (image.imageInfo.rotationDegrees == 0) raw
            else Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, Matrix().apply { postRotate(image.imageInfo.rotationDegrees.toFloat()) }, true)
            palmDetector.detect(upright).also { if (upright !== raw) upright.recycle(); raw.recycle() }
        } catch (e: Throwable) {
            // anche gli errori della libreria nativa (es. inizializzazione fallita): il palmo si spegne, la fotocamera resta
            palmBroken = true
            _palmFailed.value = true
            if (BuildConfig.PALM_PROBE) _palmProbe.value = "Palmo: errore ${e.javaClass.simpleName}"
            return
        }
        if (palmResetPending) {
            palmResetPending = false
            palmVote.reset()
        }
        if (palmEnabled && palmVote.add(result.open)) {
            palmVote.reset()
            _palm.tryEmit(Unit)
        }
        if (BuildConfig.PALM_PROBE) {
            probeVote.addLast(result.open)
            if (probeVote.size > 5) probeVote.removeFirst()
            _palmProbe.value = (if (result.open) "Palmo: SÌ" else "Palmo: no") +
                " · ${result.gesture ?: "nessuna mano"} ${"%.2f".format(result.score)} · ${probeVote.count { it }}/5"
        }
    }

    fun close() {
        if (!closed.compareAndSet(false, true)) return
        palmDetector.close()
        detector.close()
        executor.shutdown()
    }

    private fun hourNow() = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)

    internal companion object {
        const val MIN_INTERVAL_MS = 500L
        const val PALM_INTERVAL_MS = 200L
        const val SUBSAMPLE = 2
        const val MASK_GROW = 0.15 // TARABILE: allargamento totale del rettangolo dei landmark (metà per lato)
        const val LIVE_SHADOW_NOTE = " (stima dal vivo: conta anche il contorno)"

        /**
         * Piano Y -> luminanza 0..1 nell'immagine dritta, un pixel ogni [SUBSAMPLE].
         * CameraX: rotationDegrees = rotazione oraria che rende l'immagine dritta (la stessa che usa ML Kit).
         */
        fun uprightLuma(image: ImageProxy, rotation: Int, mirror: Boolean): LumaImage {
            val plane = image.planes[0]
            val buffer = plane.buffer
            val rowStride = plane.rowStride
            val pixelStride = plane.pixelStride
            val w = image.width
            val h = image.height
            val swap = rotation == 90 || rotation == 270
            val uprightW = if (swap) h else w
            val uprightH = if (swap) w else h
            val outW = uprightW / SUBSAMPLE
            val outH = uprightH / SUBSAMPLE
            val out = FloatArray(outW * outH)
            for (oy in 0 until outH) {
                val uy = oy * SUBSAMPLE
                for (ox in 0 until outW) {
                    val ux = ox * SUBSAMPLE
                    // dritta (ux, uy) -> sensore (sx, sy)
                    val sx: Int
                    val sy: Int
                    when (rotation) {
                        90 -> { sx = uy; sy = h - 1 - ux }
                        180 -> { sx = w - 1 - ux; sy = h - 1 - uy }
                        270 -> { sx = w - 1 - uy; sy = ux }
                        else -> { sx = ux; sy = uy }
                    }
                    val y = buffer.get(sy * rowStride + sx * pixelStride).toInt() and 0xFF
                    val tx = if (mirror) outW - 1 - ox else ox
                    out[oy * outW + tx] = y / 255f
                }
            }
            return LumaImage(outW, outH, out)
        }

        /**
         * Landmark di ML Kit (pixel dell'immagine dritta) -> pixel della luminanza ridotta.
         * Specchiando si scambiano anche sinistra e destra, come se ML Kit avesse visto l'immagine specchiata.
         */
        fun toLumaSpace(pose: PoseLandmarks, lumaWidth: Int, mirror: Boolean): PoseLandmarks {
            val points = HashMap<Landmark, Point>()
            val visibility = HashMap<Landmark, Float>()
            for ((l, p) in pose.points) {
                val x = p.x / SUBSAMPLE
                val y = p.y / SUBSAMPLE
                val target = if (mirror) swapSide(l) else l
                points[target] = Point(if (mirror) lumaWidth - 1 - x else x, y)
                visibility[target] = pose.visibility[l] ?: 0f
            }
            return PoseLandmarks(points, visibility)
        }

        /** Maschera approssimata: 1 dentro il rettangolo dei landmark allargato di [MASK_GROW], 0 fuori. */
        fun landmarkRectMask(pose: PoseLandmarks, width: Int, height: Int): BodyMask {
            val values = FloatArray(width * height)
            val pts = pose.points.values
            if (pts.isEmpty()) return BodyMask(width, height, values)
            val minX = pts.minOf { it.x }
            val maxX = pts.maxOf { it.x }
            val minY = pts.minOf { it.y }
            val maxY = pts.maxOf { it.y }
            val growX = (maxX - minX) * MASK_GROW.toFloat() / 2
            val growY = (maxY - minY) * MASK_GROW.toFloat() / 2
            val left = (minX - growX).toInt().coerceAtLeast(0)
            val right = (maxX + growX).toInt().coerceAtMost(width - 1)
            val top = (minY - growY).toInt().coerceAtLeast(0)
            val bottom = (maxY + growY).toInt().coerceAtMost(height - 1)
            for (y in top..bottom) for (x in left..right) values[y * width + x] = 1f
            return BodyMask(width, height, values)
        }

        private fun swapSide(l: Landmark): Landmark {
            val name = l.name
            return when {
                name.startsWith("LEFT_") -> Landmark.valueOf("RIGHT_" + name.removePrefix("LEFT_"))
                name.startsWith("RIGHT_") -> Landmark.valueOf("LEFT_" + name.removePrefix("RIGHT_"))
                else -> l
            }
        }
    }
}
