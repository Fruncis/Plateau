package com.plateau.app.ui.photo

import com.plateau.app.domain.model.Pose
import com.plateau.app.domain.model.WeakArea
import com.plateau.app.domain.service.Box
import com.plateau.app.domain.service.ComparisonResult
import com.plateau.app.domain.service.KcalAdvice

enum class PhotoError { NO_PERSON, MULTIPLE_PEOPLE, LOW_CONFIDENCE, LOW_QUALITY, STORAGE, CAMERA }

sealed interface PhotoReportUiState {
    data object Idle : PhotoReportUiState
    data object NeedsConsent : PhotoReportUiState
    data class Capturing(val pose: Pose) : PhotoReportUiState
    data object Analyzing : PhotoReportUiState
    data class Report(
        val comparison: ComparisonResult,
        val weakAreas: List<WeakArea>,
        val kcal: KcalAdvice,
        val imagePath: String? = null,
        val boxes: Map<String, Box> = emptyMap(),
        val pose: Pose = Pose.FRONT
    ) : PhotoReportUiState
    data class Error(val reason: PhotoError) : PhotoReportUiState
}

/** Dati della schermata Foto che non dipendono dal passo del flusso. */
data class PhotoOverview(
    val kcal: KcalAdvice? = null,
    val lastPhotoPath: Map<Pose, String> = emptyMap(),
    val photoCount: Int = 0
)

internal fun errorMessage(error: PhotoError): String = when (error) {
    PhotoError.NO_PERSON -> "Nessuna persona riconosciuta. Mettiti a figura intera davanti alla fotocamera."
    PhotoError.MULTIPLE_PEOPLE -> "Ci sono più persone nella foto. Scatta da solo, con lo sfondo libero."
    PhotoError.LOW_CONFIDENCE -> "Il corpo non è visibile per intero (spalle e anche). Allontanati o cambia inquadratura."
    PhotoError.LOW_QUALITY -> "Foto poco affidabile: luce, distanza o inclinazione diverse dalla precedente. Puoi riscattarla o salvarla senza confronto."
    PhotoError.STORAGE -> "Impossibile salvare la foto. Libera spazio e riprova."
    PhotoError.CAMERA -> "Fotocamera non disponibile."
}
