package com.plateau.app.ui.photo

import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import com.plateau.app.data.body.LiveBodyChecker
import com.plateau.app.data.repository.BodyPhotoRepository
import com.plateau.app.data.repository.ShutterModeStore
import com.plateau.app.domain.body.CaptureCheck
import com.plateau.app.domain.body.CapturePose
import com.plateau.app.domain.body.CheckStatus
import com.plateau.app.domain.body.ShutterMode
import com.plateau.app.testDataStore
import com.plateau.app.ui.photo.capture.CaptureState
import com.plateau.app.ui.photo.capture.CountdownBeeper
import com.plateau.app.ui.photo.capture.PhotoCaptureViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class PhotoCaptureModeTest {

    private val dispatcher = StandardTestDispatcher()
    private val store = ShutterModeStore(testDataStore())
    private val beeps = mutableListOf<String>()
    private val beeper = object : CountdownBeeper {
        override fun tick() { beeps += "tick" }
        override fun shutter() { beeps += "shutter" }
    }
    private lateinit var vm: PhotoCaptureViewModel

    private val ok = listOf(CaptureCheck("light", "Luce", CheckStatus.OK, ""), CaptureCheck("framing", "Corpo", CheckStatus.OK, ""))
    private val fail = listOf(CaptureCheck("light", "Luce", CheckStatus.FAIL, ""), CaptureCheck("framing", "Corpo", CheckStatus.OK, ""))

    private val palmEvents = kotlinx.coroutines.flow.MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    private val palmFailed = MutableStateFlow(false)

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        val checker = mock<LiveBodyChecker> {
            on { checks } doReturn MutableStateFlow(emptyList()); on { palm } doReturn palmEvents; on { palmFailed } doReturn palmFailed
        }
        vm = PhotoCaptureViewModel(
            ApplicationProvider.getApplicationContext(), mock<BodyPhotoRepository>(), checker, SavedStateHandle(), store, beeper,
        )
    }

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.mode(m: ShutterMode) {
        vm.selectMode(m)
        runCurrent()
    }

    @Test
    fun captureWithReplaceIdCallsReplace() = runTest(dispatcher) {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val db = com.plateau.app.TestDb.create()
        val dir = java.io.File(context.filesDir, "body_photos").apply { mkdirs() }
        val old = java.io.File(dir, "s1.jpg").apply { writeBytes(byteArrayOf(1)) }
        db.bodyPhotoDao().insert(com.plateau.app.data.local.entity.BodyPhoto("s1", 5L, "side", old.absolutePath, 0.5, "BULK"))
        val analyzer = mock<com.plateau.app.data.body.BodyImageAnalyzer> {
            onBlocking { analyze(org.mockito.kotlin.any(), org.mockito.kotlin.any(), org.mockito.kotlin.any(), org.mockito.kotlin.anyOrNull()) } doReturn null
        }
        val repo = BodyPhotoRepository(context, db, analyzer)
        val checker = mock<LiveBodyChecker> { on { checks } doReturn MutableStateFlow(emptyList()); on { palm } doReturn kotlinx.coroutines.flow.MutableSharedFlow(); on { palmFailed } doReturn MutableStateFlow(false) }
        val replacing = PhotoCaptureViewModel(
            context, repo, checker, SavedStateHandle(mapOf(PhotoCaptureViewModel.ARG_REPLACE to "s1")), store, beeper,
        )
        advanceUntilIdle()
        // la posa viene dalla foto da sostituire, e non si cambia
        withContext(Dispatchers.Default) { withTimeout(5_000) { replacing.pose.first { it == CapturePose.SIDE } } }
        replacing.selectPose(CapturePose.FRONT)
        assertEquals(CapturePose.SIDE, replacing.pose.value)
        replacing.capture(android.graphics.Bitmap.createBitmap(10, 20, android.graphics.Bitmap.Config.ARGB_8888))
        advanceUntilIdle()
        val end = withContext(Dispatchers.Default) { withTimeout(5_000) { replacing.state.first { it is CaptureState.Error } } }
        // l'analisi finta non vede il corpo: errore di replacePhoto, nessuna foto nuova salvata
        assertEquals(CaptureState.Error("Non vedo il corpo intero: inquadra dalla testa ai piedi."), end)
        assertEquals(1, db.bodyPhotoDao().getAllOnce().size)
        db.close()
        dir.deleteRecursively()
    }

    @Test
    fun manualShootsImmediately() = runTest(dispatcher) {
        vm.requestShot()
        assertEquals(CaptureState.Analyzing, vm.state.value)
    }

    @Test
    fun whenReadyStartsAfterOneSecondAllOk() = runTest(dispatcher) {
        mode(ShutterMode.WHEN_READY)
        vm.onChecks(ok, 0)
        vm.onChecks(ok, 900)
        runCurrent()
        assertEquals(CaptureState.Idle, vm.state.value)
        vm.onChecks(ok, 1000)
        runCurrent()
        assertEquals(CaptureState.Countdown(5), vm.state.value)
    }

    @Test
    fun whenReadyPausesOnFail() = runTest(dispatcher) {
        mode(ShutterMode.WHEN_READY)
        vm.onChecks(ok, 0)
        vm.onChecks(ok, 1000)
        runCurrent()
        vm.onChecks(fail, 2000)
        advanceUntilIdle()
        assertTrue(vm.state.value is CaptureState.Paused)
        assertTrue("shutter" !in beeps)
    }

    @Test
    fun whenReadyRestartsFromFive() = runTest(dispatcher) {
        mode(ShutterMode.WHEN_READY)
        vm.onChecks(ok, 0)
        vm.onChecks(ok, 1000)
        runCurrent()
        advanceTimeBy(2_500)
        vm.onChecks(fail, 3500)
        vm.onChecks(ok, 4000)
        vm.onChecks(ok, 5000)
        runCurrent()
        assertEquals(CaptureState.Countdown(5), vm.state.value)
    }

    @Test
    fun palmStartsCountdownInEveryMode() = runTest(dispatcher) {
        // Manuale
        vm.onPalm(0)
        runCurrent()
        assertEquals(CaptureState.Countdown(5), vm.state.value)
        vm.cancelCountdown()
        // Tutto a posto, anche con il conto in pausa
        mode(ShutterMode.WHEN_READY)
        vm.onPalm(10)
        runCurrent()
        assertEquals(CaptureState.Countdown(5), vm.state.value)
    }

    @Test
    fun palmStartsCountdownInPalmMode() = runTest(dispatcher) {
        mode(ShutterMode.PALM)
        vm.onPalm(0)
        runCurrent()
        assertEquals(CaptureState.Countdown(5), vm.state.value)
        vm.onChecks(fail, 100)
        runCurrent()
        assertEquals(CaptureState.Countdown(5), vm.state.value)
    }

    @Test
    fun poseChangeCancelsCountdown() = runTest(dispatcher) {
        mode(ShutterMode.PALM)
        vm.onPalm(0)
        runCurrent()
        vm.selectPose(CapturePose.SIDE)
        advanceUntilIdle()
        assertEquals(CaptureState.Idle, vm.state.value)
        assertTrue("shutter" !in beeps)
    }

    @Test
    fun modeIsRemembered() = runTest(dispatcher) {
        // il file DataStore su Windows a volte non si rinomina in tempo: qui conta che il ViewModel chieda il salvataggio
        val spyStore = mock<ShutterModeStore> { on { mode } doReturn kotlinx.coroutines.flow.flowOf(ShutterMode.MANUAL) }
        val checker = mock<LiveBodyChecker> { on { checks } doReturn MutableStateFlow(emptyList()); on { palm } doReturn kotlinx.coroutines.flow.MutableSharedFlow(); on { palmFailed } doReturn MutableStateFlow(false) }
        val remembering = PhotoCaptureViewModel(
            ApplicationProvider.getApplicationContext(), mock<BodyPhotoRepository>(), checker, SavedStateHandle(), spyStore, beeper,
        )
        advanceUntilIdle()
        remembering.selectMode(ShutterMode.PALM)
        advanceUntilIdle()
        org.mockito.kotlin.verifyBlocking(spyStore, org.mockito.Mockito.timeout(5_000)) { set(ShutterMode.PALM) }
    }

    @Test
    fun palmSeenByCameraStartsCountdown() = runTest(dispatcher) {
        mode(ShutterMode.PALM)
        palmEvents.tryEmit(Unit)
        runCurrent()
        assertEquals(CaptureState.Countdown(5), vm.state.value)
    }

    @Test
    fun whenReadyIgnoresTimeOfDayAndPose() = runTest(dispatcher) {
        mode(ShutterMode.WHEN_READY)
        // ora diversa dall'ultima foto: non si sistema stando davanti al telefono
        val offHours = ok + CaptureCheck("time", "Orario", CheckStatus.FAIL, "") + CaptureCheck("pose", "Posa", CheckStatus.WARN, "")
        vm.onChecks(offHours, 0)
        vm.onChecks(offHours, 1_000)
        runCurrent()
        assertEquals(CaptureState.Countdown(5), vm.state.value)
    }

    @Test
    fun whenReadyPausesWhenBodyLeavesFrame() = runTest(dispatcher) {
        mode(ShutterMode.WHEN_READY)
        vm.onChecks(ok, 0)
        vm.onChecks(ok, 1000)
        runCurrent()
        vm.onChecks(emptyList(), 2000)
        advanceUntilIdle()
        assertEquals(CaptureState.Paused("Entra nell'inquadratura"), vm.state.value)
    }

    @Test
    fun errorClearsByItselfInAutomaticModes() = runTest(dispatcher) {
        mode(ShutterMode.PALM)
        vm.requestShot()
        vm.onCaptureFailed()
        assertTrue(vm.state.value is CaptureState.Error)
        advanceTimeBy(PhotoCaptureViewModel.ERROR_RESET_MS + 1)
        assertEquals(CaptureState.Idle, vm.state.value)
    }

    @Test
    fun errorStaysInManualMode() = runTest(dispatcher) {
        vm.requestShot()
        vm.onCaptureFailed()
        advanceTimeBy(PhotoCaptureViewModel.ERROR_RESET_MS + 1)
        assertTrue(vm.state.value is CaptureState.Error)
    }

    @Test
    fun brokenPalmFallsBackToManualWithMessage() = runTest(dispatcher) {
        mode(ShutterMode.PALM)
        palmFailed.value = true
        runCurrent()
        assertEquals(ShutterMode.MANUAL, vm.shutterMode.value)
        assertEquals(CaptureState.Error(PhotoCaptureViewModel.PALM_UNAVAILABLE), vm.state.value)
    }

    @Test
    fun beeperTicksFiveTimesThenShutter() = runTest(dispatcher) {
        mode(ShutterMode.PALM)
        vm.onPalm(0)
        advanceUntilIdle()
        assertEquals(List(5) { "tick" } + "shutter", beeps)
        assertEquals(CaptureState.Analyzing, vm.state.value)
    }
}
