package com.plateau.app.ui.photo

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.plateau.app.data.repository.PhotoReport
import com.plateau.app.data.repository.BodyPhotoRepository
import com.plateau.app.domain.body.BodyComparison
import com.plateau.app.domain.body.BodyComposition
import com.plateau.app.domain.body.BodyProfile
import com.plateau.app.domain.body.CapturePose
import com.plateau.app.domain.body.ComparisonResult
import com.plateau.app.domain.body.Composition
import com.plateau.app.domain.body.Measurements
import com.plateau.app.data.repository.GoalRepository
import com.plateau.app.domain.model.GoalType
import com.plateau.app.domain.service.KcalAdvice
import com.plateau.app.domain.usecase.KcalAdviceUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Calendar
import javax.inject.Inject
import kotlin.math.abs

data class PhotoUiState(
    val loading: Boolean = true,
    val selectedPose: CapturePose = CapturePose.FRONT,
    val latest: PhotoReport? = null,          // ultima foto della posa scelta con risultato
    val previous: PhotoReport? = null,        // la precedente della stessa posa con risultato
    val comparison: ComparisonResult? = null, // BodyComparison.compare(latest, previous) se entrambi
    val composition: Composition? = null,     // BodyComposition.estimate(...) se c'è il profilo
    val profile: BodyProfile? = null,
    val history: List<PhotoReport> = emptyList(), // tutte le foto della posa scelta
)

@HiltViewModel
class PhotoViewModel @Inject constructor(
    private val repository: BodyPhotoRepository,
    private val kcalAdvice: KcalAdviceUseCase,
    private val goalRepository: GoalRepository,
) : ViewModel() {

    private val pose = MutableStateFlow(CapturePose.FRONT)
    /** Foto scelta come "prima" nel confronto; null = la precedente della stessa posa. */
    private val compareWith = MutableStateFlow<String?>(null)

    val state: StateFlow<PhotoUiState> =
        combine(repository.observeReports(), repository.observeProfile(), pose, compareWith) { reports, profile, p, base ->
            buildPhotoUiState(reports, profile, p, Calendar.getInstance().get(Calendar.YEAR), base)
        }
            .flowOn(Dispatchers.Default)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PhotoUiState())

    /** Obiettivo globale (lo stesso di Progressi e del generatore). */
    val goal: StateFlow<GoalType> = goalRepository.observeCurrent()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), GoalType.MAINTENANCE)

    /** Calorie dai dati reali (profilo, peso a 7 giorni, sedute); null mentre si calcola. */
    private val _kcal = MutableStateFlow<KcalAdvice?>(null)
    val kcal: StateFlow<KcalAdvice?> = _kcal

    // l'obiettivo si sceglie nel Profilo: a ogni cambio le calorie si ricalcolano (la prima emissione fa il calcolo iniziale)
    init { viewModelScope.launch { goalRepository.observeCurrent().collect { refreshKcal() } } }

    private fun refreshKcal() {
        viewModelScope.launch {
            _kcal.value = try { kcalAdvice.advice() } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
        }
    }

    fun selectPose(pose: CapturePose) {
        this.pose.value = pose
        compareWith.value = null
    }

    /** Confronta l'ultima foto con [photoId] invece che con la precedente. */
    fun compareWith(photoId: String) {
        compareWith.value = photoId
    }

    /** Salva il profilo e poi chiama [onResult] (true se riuscito); lo stato si aggiorna dal Flow del profilo. */
    fun saveProfile(heightCm: Double, weightKg: Double, birthYear: Int, sexMale: Boolean, onResult: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            val ok = try {
                repository.saveProfile(heightCm, weightKg, birthYear, sexMale)
                refreshKcal()
                true
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                false
            }
            onResult(ok)
        }
    }

    fun deletePhoto(id: String) {
        viewModelScope.launch {
            try {
                repository.deletePhoto(id)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // la foto resta nello storico: si può riprovare
            }
        }
    }
}

/** Una foto di lato vale per la composizione solo se scattata entro 14 giorni dalla frontale. */
internal const val SIDE_PHOTO_MAX_GAP_MS = 14L * 24 * 60 * 60 * 1000

internal fun PhotoReport.capturePose(): CapturePose? = CapturePose.entries.firstOrNull { it.name.lowercase() == photo.pose }

/** Lo stato del report: ultima e precedente della posa scelta (solo con analisi), storico e composizione. */
internal fun buildPhotoUiState(
    reports: List<PhotoReport>,
    profile: BodyProfile?,
    pose: CapturePose,
    currentYear: Int,
    compareWithId: String? = null,
): PhotoUiState {
    val sorted = reports.sortedByDescending { it.photo.date }
    val history = sorted.filter { it.capturePose() == pose }
    val analysed = history.filter { it.result != null }
    val latest = analysed.getOrNull(0)
    val previous = analysed.firstOrNull { it.photo.id == compareWithId && it != latest } ?: analysed.getOrNull(1)
    val comparison = if (latest != null && previous != null) BodyComparison.compare(latest.result!!, previous.result!!) else null

    val composition = profile?.let { p ->
        val front = sorted.firstOrNull { it.capturePose() == CapturePose.FRONT && it.result != null } ?: return@let null
        val frontResult = front.result!!
        val side = sidePhotoFor(front, sorted)?.result
        BodyComposition.estimate(
            m = frontResult.measurements,
            profile = p,
            quality = frontResult.conditions.quality,
            sideWaistDepthPx = side?.let { sideWaistDepthPx(frontResult.measurements, it.measurements) },
            currentYear = currentYear,
        )
    }
    return PhotoUiState(
        loading = false,
        selectedPose = pose,
        latest = latest,
        previous = previous,
        comparison = comparison,
        composition = composition,
        profile = profile,
        history = history,
    )
}

/** La foto di lato analizzata più vicina nel tempo a [front], entro [SIDE_PHOTO_MAX_GAP_MS]; null se non c'è. */
internal fun sidePhotoFor(front: PhotoReport, reports: List<PhotoReport>): PhotoReport? =
    reports
        .filter { it.capturePose() == CapturePose.SIDE && it.result != null && abs(it.photo.date - front.photo.date) <= SIDE_PHOTO_MAX_GAP_MS }
        .minByOrNull { abs(it.photo.date - front.photo.date) }

/**
 * Profondità della vita dalla foto di lato (la sua larghezza della vita), riportata nella scala in pixel
 * della foto frontale con il rapporto tra le altezze del corpo. null se una delle misure manca.
 */
internal fun sideWaistDepthPx(front: Measurements, side: Measurements): Double? {
    if (front.bodyHeightPx <= 0 || side.bodyHeightPx <= 0 || side.waistWidthPx <= 0) return null
    return side.waistWidthPx * front.bodyHeightPx / side.bodyHeightPx
}
