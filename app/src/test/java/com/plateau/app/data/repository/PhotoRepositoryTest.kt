package com.plateau.app.data.repository

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.plateau.app.TestDb
import com.plateau.app.data.local.PlateauDatabase
import com.plateau.app.data.local.entity.PhotoAnalysis
import com.plateau.app.domain.model.GoalType
import com.plateau.app.domain.model.Pose
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
class PhotoRepositoryTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var db: PlateauDatabase
    private lateinit var repo: PhotoRepository
    private val jpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 1, 2, 3)

    @Before fun setUp() { db = TestDb.create(); repo = PhotoRepository(context, db) }
    @After fun tearDown() { db.close(); repo.photosDir.deleteRecursively() }

    @Test fun save_writesInsideFilesDirPhotos() = runBlocking {
        val p = repo.save(jpeg, Pose.FRONT, 0.8, GoalType.BULK, 1000)
        assertTrue(p.filePath.startsWith(File(context.filesDir, "photos").absolutePath))
        assertTrue(File(p.filePath).readBytes().contentEquals(jpeg))
        assertFalse(p.filePath.startsWith(context.getExternalFilesDir(null)?.absolutePath ?: "///"))
    }

    @Test fun save_storesGoalAtCapture_andPoseKey() = runBlocking {
        val p = repo.save(jpeg, Pose.SIDE, 0.7, GoalType.CUT, 1000)
        val stored = db.bodyPhotoDao().getById(p.id)!!
        assertEquals("side", stored.pose); assertEquals("CUT", stored.goalAtCapture)
    }

    @Test fun save_whenFileWriteFails_leavesNoOrphanRow() = runBlocking {
        repo.writer = { _, _ -> throw IOException("disk full") }
        try { repo.save(jpeg, Pose.FRONT, 0.8, GoalType.BULK, 1000); throw AssertionError("expected failure") } catch (e: IOException) { }
        assertTrue(db.bodyPhotoDao().getAllOnce().isEmpty())
        assertTrue(repo.photosDir.listFiles().orEmpty().isEmpty())
    }

    @Test fun delete_removesFile_andAnalysisRows() = runBlocking {
        val p = repo.save(jpeg, Pose.FRONT, 0.8, GoalType.BULK, 1000)
        repo.saveAnalysis(PhotoAnalysis("a", p.id, null, "{}", 0.8, "geometry-v1"))
        repo.delete(p.id)
        assertFalse(File(p.filePath).exists())
        assertNull(db.bodyPhotoDao().getById(p.id))
        assertNull(repo.analysisOf(p.id))
    }

    @Test fun deleteAll_removesFilesAndRows() = runBlocking {
        repo.save(jpeg, Pose.FRONT, 0.8, GoalType.BULK, 1000)
        repo.save(jpeg, Pose.BACK, 0.8, GoalType.BULK, 2000)
        repo.deleteAll()
        assertTrue(db.bodyPhotoDao().getAllOnce().isEmpty())
        assertTrue(repo.photosDir.listFiles().orEmpty().isEmpty())
    }
}
