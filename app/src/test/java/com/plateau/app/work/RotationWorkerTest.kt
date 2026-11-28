package com.plateau.app.work

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.work.ListenableWorker
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.testing.TestListenableWorkerBuilder
import com.plateau.app.domain.model.RotationResult
import com.plateau.app.domain.usecase.RotatePlanUseCase
import com.plateau.app.notification.RotationNotifier
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.doSuspendableAnswer
import org.mockito.kotlin.mock
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class RotationWorkerTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    private class CountingNotifier(context: Context) : RotationNotifier(context) {
        val notified = mutableListOf<String>()
        override fun notifyDraftReady(planId: String) { notified += planId }
    }

    private val notifier = CountingNotifier(context)

    private fun worker(useCase: RotatePlanUseCase, attempt: Int = 0) =
        TestListenableWorkerBuilder<RotationWorker>(context)
            .setRunAttemptCount(attempt)
            .setWorkerFactory(object : WorkerFactory() {
                override fun createWorker(appContext: Context, workerClassName: String, workerParameters: WorkerParameters): ListenableWorker =
                    RotationWorker(appContext, workerParameters, useCase, notifier)
            })
            .build()

    @Test fun doWork_whenDue_createsOneDraft_andNotifiesOnce() = runBlocking {
        val useCase = mock<RotatePlanUseCase> { onBlocking { run() } doReturn RotationResult.Created("p2") }
        assertEquals(ListenableWorker.Result.success(), worker(useCase).doWork())
        assertEquals(listOf("p2"), notifier.notified)
    }

    @Test fun doWork_whenNotDue_returnsSuccess_withoutNotification() = runBlocking {
        val useCase = mock<RotatePlanUseCase> { onBlocking { run() } doReturn RotationResult.NotDue(10) }
        assertEquals(ListenableWorker.Result.success(), worker(useCase).doWork())
        assertEquals(emptyList<String>(), notifier.notified)
    }

    @Test fun doWork_twice_notifiesOnce() = runBlocking {
        var calls = 0
        val useCase = mock<RotatePlanUseCase> {
            onBlocking { run() } doSuspendableAnswer {
                if (calls++ == 0) RotationResult.Created("p2") else RotationResult.AlreadyPending("p2")
            }
        }
        worker(useCase).doWork()
        worker(useCase).doWork()
        assertEquals(listOf("p2"), notifier.notified)
    }

    @Test fun doWork_onException_retries_andFailsAfterThreeAttempts() = runBlocking {
        val useCase = mock<RotatePlanUseCase> { onBlocking { run() } doSuspendableAnswer { throw IllegalStateException("db") } }
        assertEquals(ListenableWorker.Result.retry(), worker(useCase, attempt = 0).doWork())
        assertEquals(ListenableWorker.Result.retry(), worker(useCase, attempt = 1).doWork())
        assertEquals(ListenableWorker.Result.failure(), worker(useCase, attempt = 2).doWork())
    }
}
