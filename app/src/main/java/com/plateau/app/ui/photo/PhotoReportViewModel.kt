package com.plateau.app.ui.photo

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.plateau.app.data.local.entity.PhotoAnalysis
import com.plateau.app.data.repository.ExerciseRepository
import com.plateau.app.data.repository.GoalRepository
import com.plateau.app.data.repository.PhotoConsentStore
import com.plateau.app.data.repository.PhotoRepository
import com.plateau.app.data.repository.PlanRepository
import com.plateau.app.data.repository.ProgressRepository
import com.plateau.app.data.repository.UserProfileRepository
import com.plateau.app.di.DefaultDispatcher
import com.plateau.app.domain.model.Pose
import com.plateau.app.domain.service.AnalyzedPhoto
import com.plateau.app.domain.service.BodyAnalysis
import com.plateau.app.domain.service.BodyAnalyzer
import com.plateau.app.domain.service.ComparisonResult
import com.plateau.app.domain.service.FramingChecker
import com.plateau.app.domain.service.LightingChecker
import com.plateau.app.domain.service.PhotoComparator
import com.plateau.app.domain.service.PhotoQuality
import com.plateau.app.domain.service.Region
import com.plateau.app.domain.service.RegionMeasure
import com.plateau.app.domain.service.RegionMetricsCalculator
import com.plateau.app.domain.service.TiltChecker
import com.plateau.app.domain.service.WeakAreaDetector
import com.plateau.app.domain.usecase.KcalAdviceUseCase
import com.plateau.app.ui.photo.capture.CapturedImage
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.util.UUID
import javax.inject.Inject

/** Condizioni misurate al momento dello scatto (luce media della preview, rollio del telefono). */
data class CaptureContext(val meanLuma: Double, val rollDegrees: Double)

/** Foto decodificata e raddrizzata: bitmap per l'analisi, JPEG da salvare. */
data class DecodedPhoto(val bitmap: Bitmap, val jpeg: ByteArray)

interface PhotoDecoder {
    fun decode(image: CapturedImage): DecodedPhoto?
}

/** Applica la rotazione del sensore; il file salvato non è mai speculare. */
class AndroidPhotoDecoder @Inject constructor() : PhotoDecoder {
    override fun decode(image: CapturedImage): DecodedPhoto? {
        val raw = BitmapFactory.decodeByteArray(image.jpeg, 0, image.jpeg.size) ?: return null
        val matrix = Matrix().apply {
            postRotate(image.rotationDegrees.toFloat())
            if (image.mirrored) postScale(-1f, 1f)
        }
        val upright = if (image.rotationDegrees == 0 && !image.mirrored) raw
        else Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
        val out = ByteArrayOutputStream()
        upright.compress(Bitmap.CompressFormat.JPEG, 90, out)
        return DecodedPhoto(upright, out.toByteArray())
    }
}

/**
 * Flusso: consenso → cattura → analisi on-device → qualità → salvataggio → confronto con l'ultima foto della
 * stessa posa → zone carenti → kcal. Nessun invio a servizi cloud.
 */
@HiltViewModel
class PhotoReportViewModel @Inject constructor(
    private val consentStore: PhotoConsentStore,
    private val analyzer: BodyAnalyzer,
    private val decoder: PhotoDecoder,
    private val photoRepository: PhotoRepository,
    private val goalRepository: GoalRepository,
    private val progressRepository: ProgressRepository,
    private val planRepository: PlanRepository,
    private val exerciseRepository: ExerciseRepository,
    private val profileRepository: UserProfileRepository,
    private val kcalAdvice: KcalAdviceUseCase,
    private val clock: Clock,
    @DefaultDispatcher private val dispatcher: CoroutineDispatcher
) : ViewModel() {

    private val _uiState = MutableStateFlow<PhotoReportUiState>(PhotoReportUiState.Idle)
    val uiState: StateFlow<PhotoReportUiState> = _uiState.asStateFlow()

    private val _overview = MutableStateFlow(PhotoOverview())
    val overview: StateFlow<PhotoOverview> = _overview.asStateFlow()

    private var pendingPose: Pose = Pose.FRONT
    private var pending: Pending? = null

    private data class Pending(
        val decoded: DecodedPhoto,
        val pose: Pose,
        val quality: Double,
        val measures: Map<Region, RegionMeasure>,
        val bodyHeightFraction: Double,
        val boxes: Map<String, com.plateau.app.domain.service.Box>,
        val previous: AnalyzedPhoto?
    )

    init { refreshOverview() }

    fun refreshOverview() {
        viewModelScope.launch {
            val photos = photoRepository.allOnce()
            val last = Pose.entries.mapNotNull { p -> photos.firstOrNull { it.pose == p.key }?.let { p to it.filePath } }.toMap()
            _overview.update { it.copy(kcal = kcalAdvice.advice(), lastPhotoPath = last, photoCount = photos.size) }
        }
    }

    fun onStartCapture(pose: Pose) {
        pendingPose = pose
        viewModelScope.launch {
            _uiState.value = if (consentStore.accepted.first()) PhotoReportUiState.Capturing(pose) else PhotoReportUiState.NeedsConsent
        }
    }

    fun onAcceptConsent() {
        viewModelScope.launch {
            consentStore.accept()
            _uiState.value = PhotoReportUiState.Capturing(pendingPose)
        }
    }

    fun onCameraError() { _uiState.value = PhotoReportUiState.Error(PhotoError.CAMERA) }

    fun onCaptured(image: CapturedImage, context: CaptureContext) {
        val pose = (uiState.value as? PhotoReportUiState.Capturing)?.pose ?: pendingPose
        _uiState.value = PhotoReportUiState.Analyzing
        viewModelScope.launch {
            val decoded = withContext(dispatcher) { decoder.decode(image) }
            if (decoded == null) { _uiState.value = PhotoReportUiState.Error(PhotoError.CAMERA); return@launch }
            when (val analysis = withContext(dispatcher) { analyzer.analyze(decoded.bitmap) }) {
                BodyAnalysis.NoPerson -> _uiState.value = PhotoReportUiState.Error(PhotoError.NO_PERSON)
                BodyAnalysis.MultiplePeople -> _uiState.value = PhotoReportUiState.Error(PhotoError.MULTIPLE_PEOPLE)
                BodyAnalysis.LowConfidence -> _uiState.value = PhotoReportUiState.Error(PhotoError.LOW_CONFIDENCE)
                is BodyAnalysis.Success -> handleSuccess(decoded, pose, analysis, context)
            }
        }
    }

    private suspend fun handleSuccess(decoded: DecodedPhoto, pose: Pose, analysis: BodyAnalysis.Success, context: CaptureContext) {
        val previousPhoto = photoRepository.latestByPoseOnce(pose)
        val previousSelf = previousPhoto?.let { photoRepository.selfAnalysisOf(it.id) }?.let { decodeSelf(it.regionMetrics) }
        val previous = previousPhoto?.let { p ->
            AnalyzedPhoto(p.id, pose, Instant.ofEpochMilli(p.date).atZone(clock.zone).toLocalDate(), p.qualityScore, previousSelf?.first.orEmpty())
        }
        val framing = FramingChecker.evaluate(analysis.bodyHeightFraction, previousSelf?.second)
        val quality = PhotoQuality.score(
            LightingChecker.evaluate(context.meanLuma), framing, TiltChecker.isLevel(context.rollDegrees), analysis.poseConfidence
        )
        val measures = RegionMetricsCalculator.compute(analysis, pose)
        val boxes = RegionMetricsCalculator.boxes(analysis, pose).mapKeys { it.key.name }
        pending = Pending(decoded, pose, quality, measures, analysis.bodyHeightFraction, boxes, previous)
        if (quality < PhotoQuality.COMPARISON_MIN_QUALITY) {
            _uiState.value = PhotoReportUiState.Error(PhotoError.LOW_QUALITY)
            return
        }
        saveAndReport()
    }

    /** Foto di qualità bassa: la salva con il suo punteggio, senza confronto. */
    fun onSaveAnyway() {
        if (pending == null) return
        viewModelScope.launch { saveAndReport() }
    }

    fun onRetake() {
        pending = null
        _uiState.value = PhotoReportUiState.Capturing(pendingPose)
    }

    fun onDismiss() {
        pending = null
        _uiState.value = PhotoReportUiState.Idle
        refreshOverview()
    }

    private suspend fun saveAndReport() {
        val p = pending ?: return
        pending = null
        _uiState.value = PhotoReportUiState.Analyzing
        val goal = goalRepository.currentOnce()
        val photo = try {
            photoRepository.save(p.decoded.jpeg, p.pose, p.quality, goal, clock.millis())
        } catch (e: IOException) {
            _uiState.value = PhotoReportUiState.Error(PhotoError.STORAGE)
            return
        }
        photoRepository.saveAnalysis(
            PhotoAnalysis(UUID.randomUUID().toString(), photo.id, null, encodeSelf(p.measures, p.bodyHeightFraction), p.quality, PhotoComparator.MODEL_VERSION)
        )
        val current = AnalyzedPhoto(photo.id, p.pose, LocalDate.now(clock), p.quality, p.measures)
        val result = PhotoComparator.compare(current, p.previous, goal)
        val weakAreas = if (result is ComparisonResult.Available) {
            photoRepository.saveAnalysis(
                PhotoAnalysis(
                    UUID.randomUUID().toString(), photo.id, result.comparison.previousPhotoId,
                    PhotoComparator.encode(result.comparison.regionMetrics), result.comparison.confidence, PhotoComparator.MODEL_VERSION
                )
            )
            val plan = planRepository.getActiveOnce()?.let { planRepository.getDetailOnce(it.id) }
            WeakAreaDetector.detect(
                result.comparison,
                progressRepository.averageWeeklySetsByMuscle(),
                profileRepository.getProfileOnce()?.level ?: 1,
                plan?.days?.flatMap { d -> d.exercises.map { it.exercise.id } }?.toSet().orEmpty(),
                exerciseRepository.getAllOnce()
            )
        } else emptyList()
        _uiState.value = PhotoReportUiState.Report(result, weakAreas, kcalAdvice.advice(), photo.filePath, p.boxes, p.pose)
        refreshOverview()
    }

    fun onEnterWeight(weightKg: Double) {
        if (weightKg !in 30.0..300.0) return
        viewModelScope.launch {
            kcalAdvice.saveWeight(weightKg)
            val advice = kcalAdvice.advice()
            _overview.update { it.copy(kcal = advice) }
            (uiState.value as? PhotoReportUiState.Report)?.let { _uiState.value = it.copy(kcal = advice) }
        }
    }

    /** Eliminazione completa delle foto e delle analisi. */
    fun deleteAll() {
        viewModelScope.launch {
            photoRepository.deleteAll()
            pending = null
            _uiState.value = PhotoReportUiState.Idle
            refreshOverview()
        }
    }

    companion object {
        private const val FRACTION_KEY = "BODY_HEIGHT_FRACTION"
        private val selfSerializer = MapSerializer(String.serializer(), Double.serializer())
        private val json = Json { ignoreUnknownKeys = true }

        /** Misure grezze della foto (per confrontarla con la successiva) e frazione d'altezza (per l'inquadratura). */
        internal fun encodeSelf(measures: Map<Region, RegionMeasure>, fraction: Double): String =
            json.encodeToString(selfSerializer, measures.mapKeys { it.key.name }.mapValues { it.value.widthRatio } + (FRACTION_KEY to fraction))

        internal fun decodeSelf(text: String): Pair<Map<Region, RegionMeasure>, Double?>? = try {
            val map = json.decodeFromString(selfSerializer, text)
            val measures = map.mapNotNull { (k, v) -> Region.entries.firstOrNull { it.name == k }?.let { it to RegionMeasure(v) } }.toMap()
            measures to map[FRACTION_KEY]
        } catch (e: Exception) {
            null
        }
    }
}
