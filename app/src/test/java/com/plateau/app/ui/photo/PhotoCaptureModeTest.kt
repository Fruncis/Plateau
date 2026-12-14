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

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        val checker = mock<LiveBodyChecker> { on { checks } doReturn MutableStateFlow(emptyList()) }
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
    fun palmIgnoredOutsidePalmMode() = runTest(dispatcher) {
        vm.onPalm(0)
        mode(ShutterMode.WHEN_READY)
        vm.onPalm(10)
        runCurrent()
        assertEquals(CaptureState.Idle, vm.state.value)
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
        mode(ShutterMode.PALM)
        advanceUntilIdle()
        // DataStore scrive sul suo thread: si aspetta il valore nuovo, con un limite
        val saved = withContext(Dispatchers.IO) { withTimeout(5_000) { store.mode.first { it == ShutterMode.PALM } } }
        assertEquals(ShutterMode.PALM, saved)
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
