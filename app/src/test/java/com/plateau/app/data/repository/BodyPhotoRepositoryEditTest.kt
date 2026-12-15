package com.plateau.app.data.repository

import android.content.Context
import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
import com.plateau.app.TestDb
import com.plateau.app.data.body.BodyImageAnalyzer
import com.plateau.app.data.local.PlateauDatabase
import com.plateau.app.data.local.entity.BodyPhoto
import com.plateau.app.data.local.entity.PhotoAnalysis
import com.plateau.app.domain.body.BodyAnalysisResult
import com.plateau.app.domain.body.CaptureConditions
import com.plateau.app.domain.body.CapturePose
import com.plateau.app.domain.body.Estimate
import com.plateau.app.domain.body.Measurements
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.any
import org.mockito.kotlin.anyOrNull
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.mock
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.io.FileOutputStream

@RunWith(RobolectricTestRunner::class)
class BodyPhotoRepositoryEditTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var db: PlateauDatabase
    private lateinit var repo: BodyPhotoRepository
    private val json = Json { encodeDefaults = true }

    /** Ogni chiamata all'analisi: il riferimento ricevuto (hourOfDay = data della foto di riferimento). */
    private val references = mutableListOf<CaptureConditions?>()
    private var analyzerReturnsNull = false
    /** Dalla chiamata numero N in poi l'analisi lancia un'eccezione (0 = mai). */
    private var throwFromCall = 0
    private val dir get() = File(context.filesDir, "body_photos")

    @Before
    fun setUp() {
        db = TestDb.create()
        val analyzer = mock<BodyImageAnalyzer> {
            onBlocking { analyze(any(), any(), any(), anyOrNull()) } doAnswer { inv ->
                references += inv.getArgument<CaptureConditions?>(3)
                if (throwFromCall in 1..references.size) throw IllegalStateException("analisi rotta")
                if (analyzerReturnsNull) null else result(hour = 99)
            }
        }
        repo = BodyPhotoRepository(context, db, analyzer)
        dir.deleteRecursively()
    }

    @After
    fun tearDown() {
        db.close()
        dir.deleteRecursively()
    }

    private fun result(hour: Int) = BodyAnalysisResult(
        pose = CapturePose.FRONT,
        regions = emptyList(),
        separation = Estimate(0.0, 0),
        separationGrade = "Bassa",
        proportions = null,
        symmetry = null,
        measurements = Measurements(0.0, 0.0, 0.0, 0.0, 0.0, emptyList(), emptyList(), emptyList()),
        conditions = CaptureConditions(0.5, 0.5, 0.1, 0.8, 1.0, true, emptyList(), hour, 0.9),
        checks = emptyList(),
        overallReliability = 80,
    )

    private fun bitmap() = Bitmap.createBitmap(10, 20, Bitmap.Config.ARGB_8888)

    /** Tre foto front alle date 1, 2, 3; la loro analisi porta la data in hourOfDay. */
    private fun seed(): List<BodyPhoto> = runBlocking {
        dir.mkdirs()
        (1..3).map { d ->
            val f = File(dir, "p$d.jpg").also { FileOutputStream(it).use { o -> bitmap().compress(Bitmap.CompressFormat.JPEG, 90, o) } }
            val photo = BodyPhoto("p$d", d.toLong(), "front", f.absolutePath, 0.9, "BULK")
            db.bodyPhotoDao().insert(photo)
            db.photoAnalysisDao().insert(
                PhotoAnalysis(
                    id = "a$d", photoId = photo.id, comparedToPhotoId = if (d > 1) "p${d - 1}" else null,
                    regionMetrics = json.encodeToString(result(hour = d)), confidence = 0.8, modelVersion = "plateau-body-1",
                )
            )
            photo
        }
    }

    @Test
    fun outdatedAnalysesAreRedoneOnceFromTheOldest() = runBlocking {
        seed() // analisi salvate con "plateau-body-1"
        repo.reanalyzeOutdated()
        assertEquals(3, references.size)
        assertNull(references.first()) // la più vecchia non ha riferimento
        listOf("p1", "p2", "p3").forEach {
            assertEquals(BodyAnalysisResult.MODEL_VERSION, db.photoAnalysisDao().getByPhotoId(it)?.modelVersion)
        }
        repo.reanalyzeOutdated()
        assertEquals(3, references.size) // già aggiornate: nessuna nuova analisi
    }

    @Test
    fun replaceKeepsDateAndPoseAndChangesFile() = runBlocking {
        val old = seed()[1]
        val r = repo.replacePhoto("p2", bitmap())
        assertTrue(r.isSuccess)
        val now = db.bodyPhotoDao().getById("p2")!!
        assertEquals(2L, now.date)
        assertEquals("front", now.pose)
        assertNotEquals(old.filePath, now.filePath)
        assertTrue(File(now.filePath).exists())
        assertFalse(File(old.filePath).exists())
    }

    @Test
    fun replaceSucceedsWhenNextReanalysisThrows() = runBlocking {
        val old = seed()[1]
        throwFromCall = 2 // la foto sostituita si analizza, la successiva no
        val r = repo.replacePhoto("p2", bitmap())
        assertTrue(r.isSuccess)
        assertFalse(File(old.filePath).exists())
    }

    @Test
    fun replaceAnalysesAgainstPreviousByDate() = runBlocking {
        seed()
        repo.replacePhoto("p2", bitmap())
        assertEquals(1, references.first()?.hourOfDay)
    }

    @Test
    fun replaceReanalysesOnlyTheNextPhoto() = runBlocking {
        seed()
        repo.replacePhoto("p2", bitmap())
        assertEquals(2, references.size)
        assertEquals("p2", db.photoAnalysisDao().getByPhotoId("p3")?.comparedToPhotoId)
    }

    @Test
    fun replaceFailureKeepsOldPhoto() = runBlocking {
        val old = seed()[1]
        analyzerReturnsNull = true
        val r = repo.replacePhoto("p2", bitmap())
        assertTrue(r.isFailure)
        assertEquals(old, db.bodyPhotoDao().getById("p2"))
        assertTrue(File(old.filePath).exists())
        assertEquals(setOf("p1.jpg", "p2.jpg", "p3.jpg"), dir.list()!!.toSet())
    }

    @Test
    fun replaceWorksWhenOldFileIsMissing() = runBlocking {
        val old = seed()[1]
        File(old.filePath).delete()
        assertTrue(repo.replacePhoto("p2", bitmap()).isSuccess)
    }

    @Test
    fun deleteFirstPhotoReanalysesNextWithoutReference() = runBlocking {
        seed()
        repo.deletePhoto("p1")
        assertEquals(1, references.size)
        assertNull(references.single())
        assertNull(db.photoAnalysisDao().getByPhotoId("p2")?.comparedToPhotoId)
    }

    @Test
    fun deleteMiddlePhotoLinksNextToPrevious() = runBlocking {
        seed()
        repo.deletePhoto("p2")
        assertEquals("p1", db.photoAnalysisDao().getByPhotoId("p3")?.comparedToPhotoId)
    }
}
