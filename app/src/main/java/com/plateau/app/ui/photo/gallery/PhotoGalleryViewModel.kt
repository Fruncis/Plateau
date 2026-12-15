package com.plateau.app.ui.photo.gallery

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.plateau.app.data.repository.BodyPhotoRepository
import com.plateau.app.data.repository.PhotoReport
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.YearMonth
import java.time.ZoneId
import javax.inject.Inject

/** Galleria e foto a schermo intero: le due schermate condividono questo ViewModel. */
@HiltViewModel
class PhotoGalleryViewModel @Inject constructor(
    private val repository: BodyPhotoRepository,
    private val decoder: GalleryImageDecoder,
) : ViewModel() {

    val groups: StateFlow<List<Pair<YearMonth, List<PhotoReport>>>> = repository.observeReports()
        .map { reports ->
            val byId = reports.associateBy { it.photo.id }
            groupByMonth(reports.map { it.photo }, ZoneId.systemDefault()).map { (month, photos) -> month to photos.map { byId.getValue(it.id) } }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    /** true mentre una sostituzione dalla galleria è in corso. */
    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    fun delete(photoId: String) {
        viewModelScope.launch {
            try {
                repository.deletePhoto(photoId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _error.value = DELETE_FAILED
            }
        }
    }

    fun replaceFromGallery(photoId: String, uri: Uri) {
        if (_busy.value) return
        _busy.value = true
        _error.value = null
        viewModelScope.launch {
            val bitmap = withContext(Dispatchers.IO) { decoder.decode(uri) }
            if (bitmap == null) {
                _error.value = GalleryImageDecoder.IMPORT_FAILED
            } else {
                try {
                    repository.replacePhoto(photoId, bitmap).onFailure { _error.value = it.message }
                } finally {
                    bitmap.recycle()
                }
            }
            _busy.value = false
        }
    }

    fun dismissError() { _error.value = null }

    companion object {
        const val DELETE_FAILED = "Non sono riuscito a eliminare la foto. Riprova."
    }
}
