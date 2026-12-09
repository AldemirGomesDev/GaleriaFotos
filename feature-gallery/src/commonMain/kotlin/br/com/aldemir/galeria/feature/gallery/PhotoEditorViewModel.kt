package br.com.aldemir.galeria.feature.gallery

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import br.com.aldemir.galeria.core.favorites.createEditorStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class EditorUiState(
    val rotationDegrees: Float = 0f,
    val isSaving: Boolean = false,
)

class PhotoEditorViewModel : ViewModel() {
    private val editorStore = createEditorStore()
    private val _uiState = MutableStateFlow(EditorUiState())
    val uiState: StateFlow<EditorUiState> = _uiState.asStateFlow()

    fun setRotation(rotation: Int) {
        _uiState.update { it.copy(rotationDegrees = rotation.toFloat()) }
    }

    fun rotateClockwise() {
        _uiState.update { it.copy(rotationDegrees = (it.rotationDegrees + 90f) % 360f) }
    }

    fun save(photoId: String, onSaved: (Int) -> Unit) {
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true) }
            val currentRotation = (_uiState.value.rotationDegrees % 360f).toInt()
            editorStore.setRotation(photoId, currentRotation)
            _uiState.update { it.copy(isSaving = false) }
            onSaved(currentRotation)
        }
    }
}
