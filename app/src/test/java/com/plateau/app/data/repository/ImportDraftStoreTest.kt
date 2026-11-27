package com.plateau.app.data.repository

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.plateau.app.ui.navigation.Destination
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

@RunWith(RobolectricTestRunner::class)
class ImportDraftStoreTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val store = ImportDraftStore(context)

    @Test fun putAndGet_roundTrips() = runBlocking {
        val id = store.put("## Lunedì\nPanca 4x8 àè")
        assertEquals("## Lunedì\nPanca 4x8 àè", store.get(id))
    }

    @Test fun get_unknownId_returnsNull() = runBlocking {
        assertNull(store.get("00000000-0000-0000-0000-000000000000"))
    }

    @Test fun clear_deletesFile() = runBlocking {
        val id = store.put("x")
        store.clear(id)
        assertNull(store.get(id))
    }

    @Test fun largeText_5000lines_roundTrips() = runBlocking {
        val text = (1..5000).joinToString("\n") { "Esercizio $it 3x10" }
        assertEquals(text, store.get(store.put(text)))
    }

    @Test fun purgeOlderThan_removesOnlyOldFiles() = runBlocking {
        val old = store.put("old")
        val fresh = store.put("fresh")
        val now = System.currentTimeMillis()
        File(File(context.cacheDir, ImportDraftStore.DIR), "$old.txt").setLastModified(now - 25 * 60 * 60 * 1000L)
        store.purgeOlderThan(ImportDraftStore.MAX_AGE_MS, now)
        assertNull(store.get(old))
        assertEquals("fresh", store.get(fresh))
    }

    @Test fun ids_areNotGuessablePaths() = runBlocking {
        File(context.cacheDir, "secret.txt").writeText("segreto")
        assertNull(store.get("../secret"))
        assertNull(store.get("..%2Fsecret"))
        store.clear("../secret")
        assertTrue(File(context.cacheDir, "secret.txt").exists())
    }

    @Test fun draft_survivesNewInstance() = runBlocking {
        val id = store.put("bozza")
        assertEquals("bozza", ImportDraftStore(context).get(id))
    }

    @Test fun importReviewRoute_containsOnlyTheId() = runBlocking {
        val id = store.put("x".repeat(1024 * 1024))
        val route = Destination.ImportReview(id).route
        assertTrue(route.length < 100)
        assertEquals("import-review/$id", route)
    }
}
