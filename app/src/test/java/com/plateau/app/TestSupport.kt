package com.plateau.app

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExecutorCoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.rules.TestWatcher
import org.junit.runner.Description
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.util.concurrent.Executors

/** Orologio regolabile per i test. */
class MutableClock(var now: Instant, private val zone: ZoneId = ZoneId.of("Europe/Rome")) : Clock() {
    override fun getZone(): ZoneId = zone
    override fun withZone(zone: ZoneId): Clock = MutableClock(now, zone)
    override fun instant(): Instant = now
    fun advanceSeconds(s: Long) { now = now.plusSeconds(s) }
}

/**
 * Sostituisce Dispatchers.Main con un thread dedicato: i ViewModel (viewModelScope) girano davvero
 * mentre il test attende con runBlocking, anche con Room e Robolectric.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class MainThreadRule : TestWatcher() {
    private lateinit var dispatcher: ExecutorCoroutineDispatcher
    override fun starting(description: Description) {
        dispatcher = Executors.newSingleThreadExecutor().asCoroutineDispatcher()
        Dispatchers.setMain(dispatcher)
    }
    override fun finished(description: Description) {
        // Prima si ferma il thread (i ViewModel del test sono ancora vivi), poi si ripristina Main;
        // se una coroutine sta ancora leggendo Dispatchers.Main si riprova poco dopo.
        dispatcher.close()
        repeat(20) {
            try {
                Dispatchers.resetMain()
                return
            } catch (e: IllegalStateException) {
                Thread.sleep(25)
            }
        }
        Dispatchers.resetMain()
    }
}

/** Primo valore che soddisfa [predicate], con timeout. */
suspend fun <T> Flow<T>.awaitValue(timeoutMs: Long = 5_000, predicate: (T) -> Boolean): T =
    withTimeout(timeoutMs) { first(predicate) }

/** DataStore di preferenze su un file temporaneo nuovo. */
fun testDataStore(): androidx.datastore.core.DataStore<androidx.datastore.preferences.core.Preferences> {
    val file = java.io.File.createTempFile("prefs", ".preferences_pb").apply { delete(); deleteOnExit() }
    return androidx.datastore.preferences.core.PreferenceDataStoreFactory.create(
        scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO + kotlinx.coroutines.SupervisorJob()),
        produceFile = { file }
    )
}
