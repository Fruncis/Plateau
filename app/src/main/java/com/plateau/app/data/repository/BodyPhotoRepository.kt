package com.plateau.app.data.repository

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.room.withTransaction
import com.plateau.app.data.body.BodyImageAnalyzer
import com.plateau.app.data.local.PlateauDatabase
import com.plateau.app.data.local.entity.BodyMetric
import com.plateau.app.data.local.entity.BodyPhoto
import com.plateau.app.data.local.entity.PhotoAnalysis
import com.plateau.app.data.local.entity.UserProfile
import android.util.Log
import com.plateau.app.domain.body.BodyAnalysisResult
import com.plateau.app.domain.body.BodyProfile
import com.plateau.app.domain.body.CaptureConditions
import com.plateau.app.domain.body.CapturePose
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream
import java.util.Calendar
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

data class PhotoReport(val photo: BodyPhoto, val result: BodyAnalysisResult?)

/** Foto e analisi restano nella memoria interna del telefono. */
@Singleton
class BodyPhotoRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val database: PlateauDatabase,
    private val analyzer: BodyImageAnalyzer,
) {
    private val photoDao = database.bodyPhotoDao()
    private val analysisDao = database.photoAnalysisDao()
    private val profileDao = database.userProfileDao()
    private val bodyMetricDao = database.bodyMetricDao()
    // encodeDefaults: salva anche modelVersion e gli altri campi con default.
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private companion object {
        const val ANALYSIS_FAILED = "Analisi non riuscita: riprova con più luce e il corpo intero nell'inquadratura."
        const val SAVE_FAILED = "Salvataggio non riuscito: riprova."
    }

    fun observeReports(): Flow<List<PhotoReport>> =
        combine(photoDao.observeAll(), analysisDao.observeAll()) { photos, analyses ->
            val byPhoto = analyses.associateBy { it.photoId }
            photos.map { photo ->
                val result = byPhoto[photo.id]?.let {
                    runCatching { json.decodeFromString<BodyAnalysisResult>(it.regionMetrics) }.getOrNull()
                }
                PhotoReport(photo, result)
            }
        }

    suspend fun photo(photoId: String): BodyPhoto? = photoDao.getById(photoId)

    suspend fun latestConditions(pose: CapturePose): CaptureConditions? {
        return conditionsOf(photoDao.getLatestByPoseOnce(pose.name.lowercase()))
    }

    suspend fun saveAndAnalyze(bitmap: Bitmap, pose: CapturePose, goal: String): Result<PhotoReport> {
        val now = System.currentTimeMillis()
        val result = analyze(bitmap, pose, now) { latestConditions(pose) }.getOrElse { return Result.failure(it) }
        // Da qui l'analisi è fatta: file e righe si scrivono fino in fondo anche se l'utente esce dalla schermata.
        return withContext(NonCancellable) {
            val id = UUID.randomUUID().toString()
            var file: File? = null
            try {
                file = writeJpeg("$id.jpg", bitmap)
                val photo = BodyPhoto(
                    id = id,
                    date = now,
                    pose = pose.name.lowercase(),
                    filePath = file.absolutePath,
                    qualityScore = result.conditions.quality,
                    goalAtCapture = goal,
                )
                database.withTransaction {
                    val previous = photoDao.getLatestByPoseOnce(pose.name.lowercase())
                    photoDao.insert(photo)
                    analysisDao.insert(
                        PhotoAnalysis(
                            id = UUID.randomUUID().toString(),
                            photoId = id,
                            comparedToPhotoId = previous?.id,
                            regionMetrics = json.encodeToString(result),
                            confidence = result.overallReliability / 100.0,
                            modelVersion = result.modelVersion,
                        )
                    )
                }
                Result.success(PhotoReport(photo, result))
            } catch (e: Exception) {
                // la transazione non ha scritto nulla: resta solo da togliere il file
                file?.let { f -> runCatching { withContext(Dispatchers.IO) { f.delete() } } }
                Result.failure(IllegalStateException(SAVE_FAILED, e))
            }
        }
    }

    /**
     * Cambia l'immagine di una foto: data, posa e obiettivo restano. L'analisi si rifà contro la foto precedente
     * per data della stessa posa, poi si rifà quella della foto successiva, che la usa come riferimento.
     */
    suspend fun replacePhoto(photoId: String, bitmap: Bitmap): Result<PhotoReport> {
        val old = photoDao.getById(photoId) ?: return Result.failure(IllegalStateException(SAVE_FAILED))
        val pose = CapturePose.valueOf(old.pose.uppercase())
        val previous = photoDao.getPreviousByPose(old.pose, old.date)
        val result = analyze(bitmap, pose, old.date) { conditionsOf(previous) }.getOrElse { return Result.failure(it) }
        return withContext(NonCancellable) {
            var file: File? = null
            val updated = try {
                file = writeJpeg("$photoId-${UUID.randomUUID()}.jpg", bitmap)
                val photo = old.copy(filePath = file.absolutePath, qualityScore = result.conditions.quality)
                database.withTransaction {
                    photoDao.update(photo)
                    replaceAnalysis(photo.id, previous?.id, result)
                }
                photo
            } catch (e: Exception) {
                file?.let { f -> runCatching { withContext(Dispatchers.IO) { f.delete() } } }
                return@withContext Result.failure(IllegalStateException(SAVE_FAILED, e))
            }
            // la foto è già sostituita: se la successiva non si rianalizza resta la sua analisi vecchia
            runCatching { photoDao.getNextByPose(old.pose, old.date)?.let { reanalyze(it) } }
            // il file vecchio può già mancare: delete() allora torna false e va bene così
            withContext(Dispatchers.IO) { File(old.filePath).delete() }
            Result.success(PhotoReport(updated, result))
        }
    }

    suspend fun deletePhoto(photoId: String) {
        val photo = photoDao.getById(photoId) ?: return
        // prima la riga (l'analisi va via in cascata), poi il file: mai una riga che punta a un file sparito
        photoDao.deleteById(photoId)
        // uscire dalla schermata non lascia la foto sul disco né la successiva con il confronto sbagliato
        withContext(NonCancellable) {
            withContext(Dispatchers.IO) { File(photo.filePath).delete() }
            // la successiva della stessa posa perde il suo riferimento: si confronta con la nuova precedente
            runCatching { photoDao.getNextByPose(photo.pose, photo.date)?.let { reanalyze(it) } }
        }
    }

    /**
     * Rifà le analisi salvate con una versione precedente dell'analisi, dalla foto più vecchia: così ognuna si
     * confronta con la precedente già aggiornata. Una foto che non si rianalizza tiene l'analisi vecchia.
     */
    suspend fun reanalyzeOutdated() {
        for (photo in photoDao.getAllOnce().asReversed()) {
            val version = analysisDao.getByPhotoId(photo.id)?.modelVersion ?: continue
            if (version == BodyAnalysisResult.MODEL_VERSION) continue
            try {
                reanalyze(photo)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("BodyPhotoRepository", "Rianalisi non riuscita", e)
            }
        }
    }

    /** Rifà l'analisi di una foto già salvata. Se il file non si legge o l'analisi fallisce, resta quella vecchia. */
    private suspend fun reanalyze(photo: BodyPhoto) {
        val bitmap = withContext(Dispatchers.IO) { BitmapFactory.decodeFile(photo.filePath) } ?: return
        val previous = photoDao.getPreviousByPose(photo.pose, photo.date)
        val pose = CapturePose.valueOf(photo.pose.uppercase())
        val result = analyze(bitmap, pose, photo.date) { conditionsOf(previous) }.getOrNull() ?: return
        database.withTransaction { replaceAnalysis(photo.id, previous?.id, result) }
    }

    private suspend fun replaceAnalysis(photoId: String, comparedTo: String?, result: BodyAnalysisResult) {
        analysisDao.deleteByPhotoId(photoId)
        analysisDao.insert(
            PhotoAnalysis(
                id = UUID.randomUUID().toString(),
                photoId = photoId,
                comparedToPhotoId = comparedTo,
                regionMetrics = json.encodeToString(result),
                confidence = result.overallReliability / 100.0,
                modelVersion = result.modelVersion,
            )
        )
    }

    private suspend fun conditionsOf(photo: BodyPhoto?): CaptureConditions? {
        val analysis = photo?.let { analysisDao.getByPhotoId(it.id) } ?: return null
        return runCatching { json.decodeFromString<BodyAnalysisResult>(analysis.regionMetrics).conditions }.getOrNull()
    }

    private suspend fun analyze(
        bitmap: Bitmap,
        pose: CapturePose,
        at: Long,
        reference: suspend () -> CaptureConditions?,
    ): Result<BodyAnalysisResult> {
        val result = try {
            analyzer.analyze(bitmap, pose, at, reference())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return Result.failure(IllegalStateException(ANALYSIS_FAILED, e))
        } catch (e: OutOfMemoryError) {
            return Result.failure(IllegalStateException(ANALYSIS_FAILED, e))
        } ?: return Result.failure(IllegalStateException("Non vedo il corpo intero: inquadra dalla testa ai piedi."))
        return Result.success(result)
    }

    private suspend fun writeJpeg(name: String, bitmap: Bitmap): File = withContext(Dispatchers.IO) {
        val dir = File(context.filesDir, "body_photos").apply { mkdirs() }
        File(dir, name).also { f -> FileOutputStream(f).use { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) } }
    }

    fun observeProfile(): Flow<BodyProfile?> =
        combine(profileDao.getProfile(), bodyMetricDao.getRecent(1)) { profile, metrics ->
            val weight = metrics.firstOrNull()?.weightKg
            if (profile == null || weight == null || profile.heightCm <= 0.0 || profile.birthYear <= 0) {
                null
            } else {
                val male = when (profile.sex) {
                    "M" -> true
                    "F" -> false
                    else -> return@combine null
                }
                BodyProfile(profile.heightCm, weight, profile.birthYear, male)
            }
        }

    suspend fun saveProfile(heightCm: Double, weightKg: Double, birthYear: Int, sexMale: Boolean) {
        val sex = if (sexMale) "M" else "F"
        val existing = profileDao.getProfileOnce()
        if (existing == null) {
            profileDao.insert(
                UserProfile(sex = sex, birthYear = birthYear, heightCm = heightCm, level = 2, equipment = "[]")
            )
        } else {
            profileDao.update(existing.copy(sex = sex, birthYear = birthYear, heightCm = heightCm))
        }
        bodyMetricDao.insert(BodyMetric(date = startOfToday(), weightKg = weightKg))
    }

    private fun startOfToday(): Long = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis
}
