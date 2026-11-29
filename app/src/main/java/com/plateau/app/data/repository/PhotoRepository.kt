package com.plateau.app.data.repository

import android.content.Context
import android.graphics.Bitmap
import com.plateau.app.data.body.BodyImageAnalyzer
import com.plateau.app.data.local.PlateauDatabase
import com.plateau.app.data.local.entity.BodyMetric
import com.plateau.app.data.local.entity.BodyPhoto
import com.plateau.app.data.local.entity.PhotoAnalysis
import com.plateau.app.data.local.entity.UserProfile
import com.plateau.app.domain.body.BodyAnalysisResult
import com.plateau.app.domain.body.BodyProfile
import com.plateau.app.domain.body.CaptureConditions
import com.plateau.app.domain.body.CapturePose
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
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
class PhotoRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    database: PlateauDatabase,
    private val analyzer: BodyImageAnalyzer,
) {
    private val photoDao = database.bodyPhotoDao()
    private val analysisDao = database.photoAnalysisDao()
    private val profileDao = database.userProfileDao()
    private val bodyMetricDao = database.bodyMetricDao()
    private val json = Json { ignoreUnknownKeys = true }

    private companion object {
        const val ANALYSIS_FAILED = "Analisi non riuscita: riprova con più luce e il corpo intero nell'inquadratura."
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

    suspend fun latestConditions(pose: CapturePose): CaptureConditions? {
        val last = photoDao.getLatestByPoseOnce(pose.name.lowercase()) ?: return null
        val analysis = analysisDao.getByPhotoId(last.id) ?: return null
        return runCatching { json.decodeFromString<BodyAnalysisResult>(analysis.regionMetrics).conditions }.getOrNull()
    }

    suspend fun saveAndAnalyze(bitmap: Bitmap, pose: CapturePose, goal: String): Result<PhotoReport> {
        val now = System.currentTimeMillis()
        val result = try {
            val reference = latestConditions(pose)
            analyzer.analyze(bitmap, pose, now, reference)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return Result.failure(IllegalStateException(ANALYSIS_FAILED, e))
        } catch (e: OutOfMemoryError) {
            return Result.failure(IllegalStateException(ANALYSIS_FAILED, e))
        } ?: return Result.failure(IllegalStateException("Non vedo il corpo intero: inquadra dalla testa ai piedi."))
        return try {
            val previous = photoDao.getLatestByPoseOnce(pose.name.lowercase())
            val id = UUID.randomUUID().toString()
            val file = withContext(Dispatchers.IO) {
                val dir = File(context.filesDir, "body_photos").apply { mkdirs() }
                File(dir, "$id.jpg").also { f ->
                    FileOutputStream(f).use { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }
                }
            }
            val photo = BodyPhoto(
                id = id,
                date = now,
                pose = pose.name.lowercase(),
                filePath = file.absolutePath,
                qualityScore = result.conditions.quality,
                goalAtCapture = goal,
            )
            try {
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
            } catch (e: Exception) {
                photoDao.deleteById(id)
                file.delete()
                throw e
            }
            Result.success(PhotoReport(photo, result))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deletePhoto(photoId: String) {
        val photo = photoDao.getById(photoId) ?: return
        withContext(Dispatchers.IO) { File(photo.filePath).delete() }
        photoDao.deleteById(photoId)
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
