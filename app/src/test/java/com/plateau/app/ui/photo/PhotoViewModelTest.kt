package com.plateau.app.ui.photo

import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
import com.plateau.app.MainThreadRule
import com.plateau.app.MutableClock
import com.plateau.app.TestDb
import com.plateau.app.awaitValue
import com.plateau.app.data.local.PlateauDatabase
import com.plateau.app.data.local.entity.UserProfile
import com.plateau.app.data.repository.ExerciseRepository
import com.plateau.app.data.repository.GoalRepository
import com.plateau.app.data.repository.KcalAdjustmentStore
import com.plateau.app.data.repository.PhotoConsentStore
import com.plateau.app.data.repository.PhotoRepository
import com.plateau.app.data.repository.PlanRepository
import com.plateau.app.data.repository.ProgressRepository
import com.plateau.app.data.repository.SeedRepository
import com.plateau.app.data.repository.SessionRepository
import com.plateau.app.data.repository.UserProfileRepository
import com.plateau.app.domain.model.Pose
import com.plateau.app.domain.service.BlockReason
import com.plateau.app.domain.service.BodyAnalysis
import com.plateau.app.domain.service.BodyAnalyzer
import com.plateau.app.domain.service.ComparisonResult
import com.plateau.app.domain.service.KcalAdvice
import com.plateau.app.domain.service.PhotoComparator
import com.plateau.app.domain.service.SyntheticFigure
import com.plateau.app.domain.service.UnavailableReason
import com.plateau.app.domain.usecase.KcalAdviceUseCase
import com.plateau.app.testDataStore
import com.plateau.app.ui.photo.capture.CapturedImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Instant
import java.time.ZoneOffset

@RunWith(RobolectricTestRunner::class)
class PhotoViewModelTest {
    @get:Rule val main = MainThreadRule()
    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val clock = MutableClock(Instant.parse("2026-11-26T10:00:00Z"), ZoneOffset.UTC)
    private lateinit var db: PlateauDatabase
    private lateinit var photos: PhotoRepository
    private lateinit var consent: PhotoConsentStore
    private var next: BodyAnalysis = SyntheticFigure.analysis()

    private val analyzer = object : BodyAnalyzer {
        override suspend fun analyze(bitmap: Bitmap): BodyAnalysis = next
    }
    private val decoder = object : PhotoDecoder {
        override fun decode(image: CapturedImage) = DecodedPhoto(Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888), image.jpeg)
    }
    private val image = CapturedImage(byteArrayOf(1, 2, 3), 0, false)
    private val good = CaptureContext(meanLuma = 120.0, rollDegrees = 0.0)

    @Before fun setUp() = runBlocking {
        db = TestDb.create()
        SeedRepository(db).seedIfEmpty()
        photos = PhotoRepository(context, db)
        consent = PhotoConsentStore(testDataStore())
        db.userProfileDao().insert(UserProfile(sex = "M", birthYear = 1990, heightCm = 180.0, level = 2, equipment = "[\"barbell\"]"))
    }

    @After fun tearDown() { db.close(); photos.photosDir.deleteRecursively() }

    private fun vm(): PhotoReportViewModel {
        val profile = UserProfileRepository(db)
        val goal = GoalRepository(db)
        val kcal = KcalAdviceUseCase(profile, goal, SessionRepository(db), KcalAdjustmentStore(testDataStore()), clock)
        return PhotoReportViewModel(
            consent, analyzer, decoder, photos, goal, ProgressRepository(db).also { it.clock = clock }, PlanRepository(db),
            ExerciseRepository(db), profile, kcal, clock, Dispatchers.Unconfined
        )
    }

    private suspend fun capture(v: PhotoReportViewModel, ctx: CaptureContext = good): PhotoReportUiState {
        v.onStartCapture(Pose.FRONT)
        v.uiState.awaitValue { it is PhotoReportUiState.Capturing }
        v.onCaptured(image, ctx)
        return v.uiState.awaitValue { it is PhotoReportUiState.Report || it is PhotoReportUiState.Error }
    }

    @Test fun consentRequired_beforeCapture() = runBlocking {
        val v = vm()
        v.onStartCapture(Pose.FRONT)
        assertEquals(PhotoReportUiState.NeedsConsent, v.uiState.awaitValue { it != PhotoReportUiState.Idle })
        v.onAcceptConsent()
        assertEquals(PhotoReportUiState.Capturing(Pose.FRONT), v.uiState.awaitValue { it is PhotoReportUiState.Capturing })
    }

    @Test fun noPerson_emitsError_andSavesNoAnalysis() = runBlocking {
        consent.accept(); next = BodyAnalysis.NoPerson
        assertEquals(PhotoReportUiState.Error(PhotoError.NO_PERSON), capture(vm()))
        assertTrue(photos.allOnce().isEmpty())
    }

    @Test fun multiplePeople_emitsError() = runBlocking {
        consent.accept(); next = BodyAnalysis.MultiplePeople
        assertEquals(PhotoReportUiState.Error(PhotoError.MULTIPLE_PEOPLE), capture(vm()))
    }

    @Test fun lowQuality_offersRetake_andSaveAnywayStoresQualityScore_withoutComparison() = runBlocking {
        consent.accept()
        val v = vm()
        assertEquals(PhotoReportUiState.Error(PhotoError.LOW_QUALITY), capture(v, CaptureContext(meanLuma = 20.0, rollDegrees = 0.0)))
        assertTrue(photos.allOnce().isEmpty())
        v.onSaveAnyway()
        val report = v.uiState.awaitValue { it is PhotoReportUiState.Report } as PhotoReportUiState.Report
        val saved = photos.allOnce().single()
        assertTrue(saved.qualityScore <= 0.5)
        assertTrue(report.comparison is ComparisonResult.Unavailable)
        assertEquals(null, photos.comparisonOf(saved.id))
    }

    @Test fun firstPhoto_savesAsReference_noComparison() = runBlocking {
        consent.accept()
        val r = capture(vm()) as PhotoReportUiState.Report
        assertEquals(ComparisonResult.Unavailable(UnavailableReason.NO_PREVIOUS), r.comparison)
        assertEquals(1, photos.allOnce().size)
        assertTrue(photos.selfAnalysisOf(photos.allOnce().single().id) != null)
    }

    @Test fun fullFlow_savesPhotoAndAnalysis_withModelVersionGeometryV1() = runBlocking {
        consent.accept()
        val v = vm()
        capture(v)
        v.onDismiss()
        clock.advanceSeconds(7 * 86_400)
        next = SyntheticFigure.analysis(shoulderHalfWidth = 53)
        val r = capture(v) as PhotoReportUiState.Report
        val c = (r.comparison as ComparisonResult.Available).comparison
        assertTrue(c.regionMetrics.getValue("SHOULDERS").changePercent > 0)
        val latest = photos.allOnce().first()
        val stored = photos.comparisonOf(latest.id)!!
        assertEquals("geometry-v1", stored.modelVersion)
        assertEquals(c.regionMetrics, PhotoComparator.decode(stored.regionMetrics))
    }

    @Test fun kcal_blockedForUnder18_evenWhenReportAvailable() = runBlocking {
        consent.accept()
        db.userProfileDao().insert(UserProfile(sex = "M", birthYear = 2012, heightCm = 160.0, level = 1, equipment = "[]"))
        val r = capture(vm()) as PhotoReportUiState.Report
        assertEquals(KcalAdvice.Blocked(BlockReason.UNDER_18), r.kcal)
    }

    @Test fun deleteAll_clearsPhotosAndResetsState() = runBlocking {
        consent.accept()
        val v = vm()
        capture(v)
        v.deleteAll()
        v.uiState.awaitValue { it == PhotoReportUiState.Idle }
        v.overview.awaitValue { it.photoCount == 0 }
        assertTrue(photos.allOnce().isEmpty())
        assertTrue(photos.photosDir.listFiles().orEmpty().isEmpty())
    }
}
