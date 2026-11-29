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
class PhotoViewModel @Inject constructor(private val repository: BodyPhotoRepository) : ViewModel() {

    private val pose = MutableStateFlow(CapturePose.FRONT)

    val state: StateFlow<PhotoUiState> =
        combine(repository.observeReports(), repository.observeProfile(), pose) { reports, profile, p ->
            buildPhotoUiState(reports, profile, p, Calendar.getInstance().get(Calendar.YEAR))
        }
            .flowOn(Dispatchers.Default)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PhotoUiState())

    fun selectPose(pose: CapturePose) {
        this.pose.value = pose
    }

    /** Salva il profilo e poi chiama [onResult] (true se riuscito); lo stato si aggiorna dal Flow del profilo. */
    fun saveProfile(heightCm: Double, weightKg: Double, birthYear: Int, sexMale: Boolean, onResult: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            val ok = try {
                repository.saveProfile(heightCm, weightKg, birthYear, sexMale)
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
): PhotoUiState {
    val sorted = reports.sortedByDescending { it.photo.date }
    val history = sorted.filter { it.capturePose() == pose }
    val analysed = history.filter { it.result != null }
    val latest = analysed.getOrNull(0)
    val previous = analysed.getOrNull(1)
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
