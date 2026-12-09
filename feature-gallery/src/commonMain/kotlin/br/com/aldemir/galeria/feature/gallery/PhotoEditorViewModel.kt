package br.com.aldemir.galeria.feature.gallery

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import br.com.aldemir.galeria.core.favorites.createEditorStore
import br.com.aldemir.galeria.core.favorites.getCurrentTimeMillis
import br.com.aldemir.galeria.core.gallery.Photo
import br.com.aldemir.galeria.core.gallery.saveRotatedPhoto
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class EditorUiState(
    val rotationDegrees: Float = 0f,
    val isSaving: Boolean = false,
)

class PhotoEditorViewModel(
    private val photo: Photo,
) : ViewModel() {
    private val editorStore = createEditorStore()
    private val _uiState = MutableStateFlow(EditorUiState())
    val uiState: StateFlow<EditorUiState> = _uiState.asStateFlow()

    fun reset() {
        _uiState.value = EditorUiState()
    }

    fun rotateClockwise() {
        _uiState.update { it.copy(rotationDegrees = (it.rotationDegrees + 90f) % 360f) }
    }

    fun save(onSaved: (String?) -> Unit) {
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true) }
            val currentRotation = _uiState.value.rotationDegrees
            if (currentRotation != 0f) {
                saveRotatedPhoto(photo.uri, currentRotation) { newUri ->
                    if (newUri != null) {
                        editorStore.setTimestamp(photo.id, getCurrentTimeMillis())
                    }
                    _uiState.update { it.copy(isSaving = false) }
                    onSaved(newUri)
                }
            } else {
                _uiState.update { it.copy(isSaving = false) }
                onSaved(photo.uri)
            }
        }
    }
}
