package com.plateau.app.ui.photo

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.plateau.app.MainThreadRule
import com.plateau.app.TestDb
import com.plateau.app.data.body.BodyImageAnalyzer
import com.plateau.app.data.local.PlateauDatabase
import com.plateau.app.data.local.entity.BodyPhoto
import com.plateau.app.data.repository.BodyPhotoRepository
import com.plateau.app.ui.photo.gallery.GalleryImageDecoder
import com.plateau.app.ui.photo.gallery.PhotoGalleryViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.any
import org.mockito.kotlin.anyOrNull
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.robolectric.RobolectricTestRunner
import java.io.File

@RunWith(RobolectricTestRunner::class)
class PhotoGalleryViewModelTest {
    @get:Rule val main = MainThreadRule()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var db: PlateauDatabase
    private lateinit var vm: PhotoGalleryViewModel

    @Before
    fun setUp() = runBlocking {
        db = TestDb.create()
        // l'analisi non vede mai un corpo: ogni sostituzione fallisce
        val analyzer = mock<BodyImageAnalyzer> { onBlocking { analyze(any(), any(), any(), anyOrNull()) } doReturn null }
        val decoder = mock<GalleryImageDecoder> { on { decode(any()) } doReturn Bitmap.createBitmap(10, 20, Bitmap.Config.ARGB_8888) }
        val dir = File(context.filesDir, "body_photos").apply { mkdirs() }
        listOf("a" to 1L, "b" to 2L).forEach { (id, date) ->
            val f = File(dir, "$id.jpg").apply { writeBytes(byteArrayOf(1)) }
            db.bodyPhotoDao().insert(BodyPhoto(id, date, "front", f.absolutePath, 0.9, "BULK"))
        }
        vm = PhotoGalleryViewModel(BodyPhotoRepository(context, db, analyzer), decoder)
    }

    @After
    fun tearDown() {
        db.close()
        File(context.filesDir, "body_photos").deleteRecursively()
    }

    private fun ids() = runBlocking {
        withTimeout(5_000) { vm.groups.first { it.isNotEmpty() } }.flatMap { g -> g.second.map { it.photo.id } }
    }

    @Test
    fun deleteRemovesFromGroups() = runBlocking {
        assertEquals(listOf("b", "a"), ids())
        vm.delete("b")
        val left = withTimeout(5_000) { vm.groups.first { g -> g.flatMap { it.second }.size == 1 } }
        assertEquals("a", left.single().second.single().photo.id)
    }

    @Test
    fun deleteFailureShowsErrorInsteadOfCrashing() = runBlocking {
        val broken = mock<BodyPhotoRepository> {
            on { observeReports() } doReturn kotlinx.coroutines.flow.flowOf(emptyList())
            onBlocking { deletePhoto(any()) } doAnswer { throw IllegalStateException("disco pieno") }
        }
        val failing = PhotoGalleryViewModel(broken, mock())
        failing.delete("a")
        val message = withTimeout(5_000) { failing.error.first { it != null } }
        assertEquals(PhotoGalleryViewModel.DELETE_FAILED, message)
    }

    @Test
    fun replaceFromGalleryFailureShowsError() = runBlocking {
        val before = db.bodyPhotoDao().getById("a")
        vm.replaceFromGallery("a", Uri.parse("content://test/x"))
        val message = withTimeout(5_000) { vm.error.first { it != null } }
        assertEquals("Non vedo il corpo intero: inquadra dalla testa ai piedi.", message)
        assertEquals(before, db.bodyPhotoDao().getById("a"))
    }
}
