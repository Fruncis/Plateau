package com.plateau.app.data.repository

import android.content.Context
import androidx.room.withTransaction
import com.plateau.app.data.local.PlateauDatabase
import com.plateau.app.data.local.entity.BodyPhoto
import com.plateau.app.data.local.entity.PhotoAnalysis
import com.plateau.app.domain.model.GoalType
import com.plateau.app.domain.model.Pose
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Foto del corpo: solo in filesDir/photos (storage privato), mai in galleria, escluse dal backup e non
 * esposte da FileProvider. Il file si scrive prima della riga: se la scrittura fallisce non resta nulla.
 */
@Singleton
class PhotoRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val database: PlateauDatabase
) {
    private val photoDao = database.bodyPhotoDao()
    private val analysisDao = database.photoAnalysisDao()

    val photosDir: File get() = File(context.filesDir, DIR)

    /** Scrittura del file, sostituibile nei test per simulare un errore di storage. */
    internal var writer: (File, ByteArray) -> Unit = { file, bytes -> file.writeBytes(bytes) }

    suspend fun save(jpeg: ByteArray, pose: Pose, quality: Double, goal: GoalType, now: Long): BodyPhoto = withContext(Dispatchers.IO) {
        val dir = photosDir.apply { mkdirs() }
        val id = UUID.randomUUID().toString()
        val file = File(dir, "$id.jpg")
        try {
            writer(file, jpeg)
        } catch (e: IOException) {
            file.delete()
            throw e
        }
        val photo = BodyPhoto(id, now, pose.key, file.absolutePath, quality.coerceIn(0.0, 1.0), goal.name)
        try {
            photoDao.insert(photo)
        } catch (e: Exception) {
            file.delete()
            throw e
        }
        photo
    }

    suspend fun saveAnalysis(analysis: PhotoAnalysis) = analysisDao.insert(analysis)

    suspend fun analysisOf(photoId: String): PhotoAnalysis? = analysisDao.getByPhotoId(photoId)

    suspend fun selfAnalysisOf(photoId: String): PhotoAnalysis? = analysisDao.getSelf(photoId)

    suspend fun comparisonOf(photoId: String): PhotoAnalysis? = analysisDao.getComparisonOf(photoId)

    /** Elimina file e righe (le analisi cadono in cascata). */
    suspend fun delete(id: String) = withContext(Dispatchers.IO) {
        val photo = photoDao.getById(id) ?: return@withContext
        File(photo.filePath).delete()
        photoDao.deleteById(id)
    }

    /** Eliminazione completa: file della cartella photos e tutte le righe. */
    suspend fun deleteAll() = withContext(Dispatchers.IO) {
        database.withTransaction { photoDao.deleteAll() }
        photosDir.listFiles()?.forEach { it.delete() }
    }

    fun latestByPose(pose: Pose): Flow<BodyPhoto?> = photoDao.getLatestByPose(pose.key)

    suspend fun latestByPoseOnce(pose: Pose, excludingId: String? = null): BodyPhoto? =
        photoDao.getAllOnce().filter { it.pose == pose.key && it.id != excludingId }.maxByOrNull { it.date }

    suspend fun allOnce(): List<BodyPhoto> = photoDao.getAllOnce()

    companion object {
        const val DIR = "photos"
    }
}
