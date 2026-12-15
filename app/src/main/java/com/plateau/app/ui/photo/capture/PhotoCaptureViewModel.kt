package com.plateau.app.ui.photo.capture

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.plateau.app.data.body.LiveBodyChecker
import com.plateau.app.data.repository.BodyPhotoRepository
import com.plateau.app.data.repository.ShutterModeStore
import com.plateau.app.domain.body.CaptureCheck
import com.plateau.app.domain.body.CapturePose
import com.plateau.app.domain.body.CheckStatus
import com.plateau.app.domain.body.ShutterMode
import com.plateau.app.domain.service.CheckAdvice
import com.plateau.app.ui.photo.gallery.GalleryImageDecoder
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject

sealed interface CaptureState {
    data object Idle : CaptureState
    data class Countdown(val n: Int) : CaptureState
    /** Conto fermato in "Quando è tutto a posto": [reason] è cosa sistemare. */
    data class Paused(val reason: String) : CaptureState
    data object Analyzing : CaptureState
    data class Error(val message: String) : CaptureState
    data object Done : CaptureState
}

@HiltViewModel
class PhotoCaptureViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val repository: BodyPhotoRepository,
    val liveChecker: LiveBodyChecker,
    savedStateHandle: SavedStateHandle,
    private val modeStore: ShutterModeStore,
    private val beeper: CountdownBeeper,
) : ViewModel() {

    /** Posa iniziale: quella scelta nel report (argomento di navigazione "pose"). */
    private val initialPose = savedStateHandle.get<String>(ARG_POSE)
        ?.let { name -> CapturePose.entries.firstOrNull { it.name == name } } ?: CapturePose.FRONT

    /** Foto da sostituire (argomento "replace"): la posa resta la sua, lo scatto la rimpiazza. */
    private val replaceId: String? = savedStateHandle.get<String>(ARG_REPLACE)?.takeIf { it.isNotEmpty() }

    private val decoder = GalleryImageDecoder(context)

    private val _pose = MutableStateFlow(initialPose)
    val pose: StateFlow<CapturePose> = _pose.asStateFlow()

    val checks: StateFlow<List<CaptureCheck>> = liveChecker.checks

    private val _state = MutableStateFlow<CaptureState>(CaptureState.Idle)
    val state: StateFlow<CaptureState> = _state.asStateFlow()

    private val _shutterMode = MutableStateFlow(ShutterMode.MANUAL)
    val shutterMode: StateFlow<ShutterMode> = _shutterMode.asStateFlow()

    private val _palmStarted = MutableStateFlow(false)
    /** true se il conto in corso è partito dal palmo aperto ("Palmo visto"). */
    val palmStarted: StateFlow<Boolean> = _palmStarted.asStateFlow()

    /** Da quando (ms) i controlli sono tutti OK di fila; null se ora non lo sono. */
    private var allOkSince: Long? = null
    private var modeChosen = false

    /** Ogni elemento chiede alla schermata di scattare adesso con ImageCapture. */
    private val _shutter = Channel<Unit>(Channel.CONFLATED)
    val shutter: Flow<Unit> = _shutter.receiveAsFlow()

    /** true da "Scatta" (o dalla scelta in galleria) fino al risultato: impedisce doppi scatti e doppi salvataggi. */
    private val inFlight = AtomicBoolean(false)

    /** true tra il segnale di scatto e la bitmap consegnata da capture(). */
    private val awaitingShot = AtomicBoolean(false)

    private var referenceJob: Job? = null
    private var countdownJob: Job? = null

    init {
        if (replaceId != null) {
            viewModelScope.launch {
                val photo = runCatching { repository.photo(replaceId) }.getOrNull() ?: return@launch
                val pose = CapturePose.entries.firstOrNull { it.name.equals(photo.pose, ignoreCase = true) } ?: return@launch
                _pose.value = pose
                liveChecker.reset()
                loadReference(pose)
            }
        } else {
            loadReference(initialPose)
        }
        viewModelScope.launch {
            val saved = runCatching { modeStore.mode.first() }.getOrNull() ?: return@launch
            if (!modeChosen) _shutterMode.value = saved
        }
        // il palmo aperto fa partire il conto in ogni modo: si cerca quando nessuno scatto è in corso
        viewModelScope.launch {
            _state.collect { s -> liveChecker.palmEnabled = s is CaptureState.Idle || s is CaptureState.Paused }
        }
        viewModelScope.launch { liveChecker.palm.collect { onPalm(SystemClock.elapsedRealtime()) } }
        // riconoscitore guasto: si torna a Manuale (senza salvarlo) e lo si dice
        viewModelScope.launch {
            liveChecker.palmFailed.collect { failed ->
                if (failed && _shutterMode.value == ShutterMode.PALM) {
                    cancelCountdown()
                    _shutterMode.value = ShutterMode.MANUAL
                    _state.value = CaptureState.Error(PALM_UNAVAILABLE)
                }
            }
        }
    }

    fun selectPose(pose: CapturePose) {
        if (pose == _pose.value || replaceId != null) return
        cancelCountdown()
        _pose.value = pose
        liveChecker.reset()
        loadReference(pose)
    }

    fun selectMode(mode: ShutterMode) {
        modeChosen = true
        if (mode == _shutterMode.value) return
        cancelCountdown()
        _shutterMode.value = mode
        allOkSince = null
        viewModelScope.launch(Dispatchers.IO) { runCatching { modeStore.set(mode) } }
    }

    /** Bottone "Scatta": subito, in ogni modo (annulla un conto in corso). */
    fun requestShot() {
        val s = _state.value
        if (s is CaptureState.Analyzing || s is CaptureState.Done) return
        val counting = countdownJob?.isActive == true
        countdownJob?.cancel()
        if (!counting && !inFlight.compareAndSet(false, true)) return
        shoot()
    }

    /** Ogni nuovo esito dei controlli dal vivo, con l'ora del fotogramma ([nowMs], orologio monotono). */
    fun onChecks(checks: List<CaptureCheck>, nowMs: Long) {
        if (_shutterMode.value != ShutterMode.WHEN_READY) return
        // orario e posa non si sistemano stando davanti al telefono: contano luce, ombre, esposizione, inquadratura, distanza
        val checks = checks.filter { it.id !in NOT_FOR_READY }
        val allOk = checks.isNotEmpty() && checks.all { it.status == CheckStatus.OK }
        if (!allOk) {
            allOkSince = null
            // uscire dall'inquadratura ferma il conto come un controllo rosso: altrimenti lo scatto non vede il corpo
            if (_state.value is CaptureState.Countdown && (checks.isEmpty() || checks.any { it.status == CheckStatus.FAIL })) {
                stopCountdown(CaptureState.Paused(CheckAdvice.headline(checks)))
            }
            return
        }
        val since = allOkSince ?: nowMs.also { allOkSince = it }
        val s = _state.value
        if (nowMs - since >= READY_MS && (s is CaptureState.Idle || s is CaptureState.Paused)) startCountdown()
    }

    /** Palmo aperto visto dalla fotocamera: parte il conto, in ogni modo (anche con il conto in pausa). */
    @Suppress("UNUSED_PARAMETER")
    fun onPalm(nowMs: Long) {
        val s = _state.value
        if (s !is CaptureState.Idle && s !is CaptureState.Paused) return
        allOkSince = null
        startCountdown(byPalm = true)
    }

    /** Ferma il conto (tocco sull'anteprima, cambio di posa o di fotocamera) e torna in attesa. */
    fun cancelCountdown() {
        if (_state.value is CaptureState.Countdown || _state.value is CaptureState.Paused) stopCountdown(CaptureState.Idle)
    }

    private fun stopCountdown(next: CaptureState) {
        countdownJob?.cancel()
        countdownJob = null
        inFlight.set(false)
        _state.value = next
    }

    private fun startCountdown(byPalm: Boolean = false) {
        if (!inFlight.compareAndSet(false, true)) return
        _palmStarted.value = byPalm
        countdownJob = viewModelScope.launch {
            for (n in TIMER_SECONDS downTo 1) {
                _state.value = CaptureState.Countdown(n)
                beeper.tick()
                delay(1_000)
            }
            shoot()
        }
    }

    /** Da qui in poi la schermata mostra "Analisi in corso…": i bottoni restano spenti fino al risultato. */
    private fun shoot() {
        beeper.shutter()
        _state.value = CaptureState.Analyzing
        awaitingShot.set(true)
        _shutter.trySend(Unit)
    }

    /** Foto già dritta (e specchiata per la frontale): la analizza e la salva. */
    fun capture(bitmap: Bitmap, goal: String = DEFAULT_GOAL) {
        // Accetta la bitmap dello scatto atteso, oppure una chiamata diretta se nulla è in corso.
        val claimed = awaitingShot.compareAndSet(true, false) || inFlight.compareAndSet(false, true)
        if (!claimed || _state.value is CaptureState.Done) {
            bitmap.recycle()
            return
        }
        analyze(bitmap, goal)
    }

    private fun analyze(bitmap: Bitmap, goal: String) {
        _state.value = CaptureState.Analyzing
        viewModelScope.launch {
            val result = try {
                if (replaceId != null) repository.replacePhoto(replaceId, bitmap)
                else repository.saveAndAnalyze(bitmap, _pose.value, goal)
            } finally {
                bitmap.recycle()
            }
            // Dopo Done inFlight resta true: niente altri scatti mentre la schermata si chiude.
            result.fold(
                onSuccess = { _state.value = CaptureState.Done },
                onFailure = { fail(it.message ?: ANALYSIS_FAILED) },
            )
        }
    }

    fun onCaptureFailed() {
        if (!awaitingShot.compareAndSet(true, false)) return
        fail(CAPTURE_FAILED)
    }

    private fun fail(message: String) {
        val error = CaptureState.Error(message)
        _state.value = error
        inFlight.set(false)
        if (_shutterMode.value != ShutterMode.MANUAL) viewModelScope.launch {
            delay(ERROR_RESET_MS)
            if (_state.value == error) _state.value = CaptureState.Idle
        }
    }

    /** Foto scelta dalla galleria: ImageDecoder applica l'orientamento EXIF; il lato lungo resta entro 2560 px. */
    fun importFromGallery(uri: Uri, goal: String = DEFAULT_GOAL) {
        if (_state.value is CaptureState.Done || !inFlight.compareAndSet(false, true)) return
        _state.value = CaptureState.Analyzing
        viewModelScope.launch {
            val bitmap = withContext(Dispatchers.IO) { decoder.decode(uri) }
            if (bitmap == null) fail(GalleryImageDecoder.IMPORT_FAILED) else analyze(bitmap, goal)
        }
    }

    fun dismissError() {
        if (_state.value is CaptureState.Error) _state.value = CaptureState.Idle
    }

    private fun loadReference(pose: CapturePose) {
        referenceJob?.cancel()
        liveChecker.reference = null
        referenceJob = viewModelScope.launch {
            liveChecker.reference = runCatching { repository.latestConditions(pose) }
                .onFailure { if (it is CancellationException) throw it }
                .getOrNull()
        }
    }

    override fun onCleared() {
        countdownJob?.cancel()
        liveChecker.close()
    }

    companion object {
        const val ARG_POSE = "pose"
        const val ARG_REPLACE = "replace"
        private val NOT_FOR_READY = setOf("time", "pose")
        const val DEFAULT_GOAL = "BULK"
        const val TIMER_SECONDS = 5
        /** Tutto a posto per almeno 1 s di fila prima di far partire il conto. */
        const val READY_MS = 1_000L
        /** Nei modi automatici l'errore si toglie da solo: chi è a 3 m non deve tornare al telefono. */
        const val ERROR_RESET_MS = 4_000L
        const val PALM_UNAVAILABLE = "Su questo telefono la mano non si riconosce: usa Scatta o Tutto a posto."
        private const val ANALYSIS_FAILED = "Analisi non riuscita: riprova."
        private const val CAPTURE_FAILED = "Scatto non riuscito: riprova."
    }
}
