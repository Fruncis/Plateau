package com.plateau.app.ui.plans

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.plateau.app.data.repository.FileReadResult
import com.plateau.app.data.repository.ImportDraftStore
import com.plateau.app.data.repository.PlanFileReader
import com.plateau.app.domain.service.ImportLimits
import com.plateau.app.domain.service.SharedContent
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface ImportEntryEvent {
    data class NavigateToReview(val importId: String) : ImportEntryEvent
}

data class ImportEntryUiState(val isWorking: Boolean = false, val error: String? = null)

/** Ingresso dell'import: file (SAF), testo incollato o condiviso → bozza in cache → revisione. */
@HiltViewModel
class ImportEntryViewModel @Inject constructor(
    private val reader: PlanFileReader,
    private val store: ImportDraftStore
) : ViewModel() {

    private val _uiState = MutableStateFlow(ImportEntryUiState())
    val uiState: StateFlow<ImportEntryUiState> = _uiState.asStateFlow()

    private val _events = Channel<ImportEntryEvent>(Channel.BUFFERED)
    /** Eventi monouso: consegnati una sola volta, non ripetuti dopo una rotazione. */
    val events: Flow<ImportEntryEvent> = _events.receiveAsFlow()

    fun onFilePicked(uri: Uri) = launchWork {
        when (val r = reader.read(uri)) {
            is FileReadResult.Text -> storeAndNavigate(r.content)
            FileReadResult.TooLarge -> fail("Il file supera 1 MB")
            FileReadResult.Empty -> fail("Il file è vuoto")
            FileReadResult.Unreadable -> fail("Impossibile leggere il file")
        }
    }

    fun onPastedText(text: String) = launchWork {
        when {
            text.isBlank() -> fail("Incolla il testo della scheda")
            text.length > ImportLimits.MAX_CHARS -> fail("Il testo supera 1 MB")
            else -> storeAndNavigate(text)
        }
    }

    fun onShared(content: SharedContent) = when (content) {
        is SharedContent.Text -> onPastedText(content.text)
        is SharedContent.Stream -> onFilePicked(content.uri)
    }

    fun clearError() = _uiState.update { it.copy(error = null) }

    private suspend fun storeAndNavigate(text: String) {
        val id = store.put(text)
        _uiState.update { it.copy(error = null) }
        _events.send(ImportEntryEvent.NavigateToReview(id))
    }

    private fun fail(message: String) = _uiState.update { it.copy(error = message) }

    private fun launchWork(block: suspend () -> Unit) {
        viewModelScope.launch {
            _uiState.update { it.copy(isWorking = true, error = null) }
            try {
                block()
            } finally {
                _uiState.update { it.copy(isWorking = false) }
            }
        }
    }
}
