package br.com.aldemir.galeria.feature.gallery

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import br.com.aldemir.galeria.core.gallery.Album
import br.com.aldemir.galeria.core.gallery.GalleryRepository
import br.com.aldemir.galeria.core.gallery.Photo
import br.com.aldemir.galeria.core.gallery.createGalleryRepository
import br.com.aldemir.galeria.core.favorites.createFavoritesStore
import br.com.aldemir.galeria.core.favorites.createEditorStore
import br.com.aldemir.galeria.core.permission.PermissionStatus
import br.com.aldemir.galeria.core.permission.createPermissionController
import br.com.aldemir.galeria.core.sharing.ShareItem
import br.com.aldemir.galeria.core.sharing.createPhotoSharer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class GalleryTab { All, Favorites }

data class GalleryUiState(
    val isLoading: Boolean = true,
    val photos: List<Photo> = emptyList(),
    val allPhotos: List<Photo> = emptyList(),
    val albums: List<Album> = emptyList(),
    val totalCount: Int = 0,
    val selectedBucketId: String? = null,
    val error: String? = null,
    val permissionStatus: PermissionStatus? = null,
    val selectedIds: Set<String> = emptySet(),
    val activeTab: GalleryTab = GalleryTab.All,
    val isLoadingMore: Boolean = false,
    val hasMore: Boolean = true,
)

class GalleryViewModel(
    private val repository: GalleryRepository = createGalleryRepository(),
) : ViewModel() {

    private val permission = createPermissionController()
    private val sharer = createPhotoSharer()
    private val favorites = createFavoritesStore()
    private val editorStore = createEditorStore()

    private val _uiState = MutableStateFlow(GalleryUiState())
    val uiState: StateFlow<GalleryUiState> = _uiState.asStateFlow()

    private var currentPage = 0
    private val pageSize = 100

    fun load() {
        viewModelScope.launch {
            when (val status = permission.photoPermissionStatus()) {
                PermissionStatus.Granted -> fetchPhotos()
                PermissionStatus.NotDetermined -> requestPermission()
                PermissionStatus.Denied,
                PermissionStatus.PermanentlyDenied -> showPermissionRequired(status)
            }
        }
    }

    fun requestPermission() {
        _uiState.value = GalleryUiState(isLoading = true)
        permission.requestPhotoPermission { status ->
            if (status == PermissionStatus.Granted) {
                load()
            } else {
                showPermissionRequired(status)
            }
        }
    }

    fun openSettings() {
        permission.openAppSettings()
    }

    fun selectTab(tab: GalleryTab) {
        _uiState.update { it.copy(activeTab = tab) }
    }

    fun selectAlbum(bucketId: String?) {
        _uiState.update { state ->
            val filteredPhotos = if (bucketId == null) {
                state.allPhotos
            } else {
                state.allPhotos.filter { it.bucketId == bucketId }
            }
            state.copy(
                selectedBucketId = bucketId,
                photos = filteredPhotos,
                selectedIds = emptySet()
            )
        }
    }

    fun loadMorePhotos() {
        val state = _uiState.value
        if (state.isLoadingMore || !state.hasMore) {
            return
        }

        _uiState.update { it.copy(isLoadingMore = true) }
        viewModelScope.launch {
            try {
                currentPage++
                val nextBatch = withMetadata(repository.loadPhotos(limit = pageSize, offset = currentPage * pageSize))
                if (nextBatch.isNotEmpty()) {
                    _uiState.update { currentState ->
                        val updatedAll = currentState.allPhotos + nextBatch
                        val filtered = if (currentState.selectedBucketId == null) {
                            updatedAll
                        } else {
                            updatedAll.filter { it.bucketId == currentState.selectedBucketId }
                        }
                        currentState.copy(
                            allPhotos = updatedAll,
                            photos = filtered,
                            albums = computeAlbums(updatedAll),
                            isLoadingMore = false,
                            hasMore = updatedAll.size < currentState.totalCount,
                        )
                    }
                } else {
                    _uiState.update { it.copy(isLoadingMore = false, hasMore = false) }
                }
            } catch (_: Exception) {
                _uiState.update { it.copy(isLoadingMore = false) }
            }
        }
    }

    fun toggleFavorite(photo: Photo) {
        val nowFavorite = !photo.isFavorite
        favorites.setFavorite(photo.id, nowFavorite)
        _uiState.update { state ->
            val updatedPhotos = state.photos.map {
                if (it.id == photo.id) it.copy(isFavorite = nowFavorite) else it
            }
            val updatedAll = state.allPhotos.map {
                if (it.id == photo.id) it.copy(isFavorite = nowFavorite) else it
            }
            state.copy(
                photos = updatedPhotos,
                allPhotos = updatedAll,
            )
        }
    }

    fun share(photo: Photo) {
        sharer.sharePhoto(photo.uri, photo.name)
    }

    fun updatePhotoUri(photoId: String, newUri: String) {
        _uiState.update { state ->
            val updatedAll = state.allPhotos.map {
                if (it.id == photoId) it.copy(uri = newUri) else it
            }
            val updatedPhotos = state.photos.map {
                if (it.id == photoId) it.copy(uri = newUri) else it
            }
            state.copy(allPhotos = updatedAll, photos = updatedPhotos)
        }
    }

    fun deletePhoto(photo: Photo, onDeleted: () -> Unit) {
        viewModelScope.launch {
            repository.deletePhotos(listOf(photo.id)) { deleted ->
                refresh()
                if (deleted) onDeleted()
            }
        }
    }

    fun toggleSelection(id: String) {
        _uiState.update { state ->
            val selected = if (id in state.selectedIds) state.selectedIds - id else state.selectedIds + id
            state.copy(selectedIds = selected)
        }
    }

    fun clearSelection() {
        _uiState.update { it.copy(selectedIds = emptySet()) }
    }

    fun shareSelected() {
        val items = _uiState.value.photos
            .filter { it.id in _uiState.value.selectedIds }
            .map { ShareItem(it.uri, it.name) }
        if (items.isEmpty()) return
        sharer.sharePhotos(items)
    }

    fun deleteSelected() {
        val ids = _uiState.value.selectedIds.toList()
        if (ids.isEmpty()) return
        clearSelection()
        viewModelScope.launch {
            repository.deletePhotos(ids) {
                refresh()
            }
        }
    }

    /** Recarrega as fotos sem exibir o indicador de carregamento. */
    fun refresh() {
        currentPage = 0
        viewModelScope.launch {
            if (permission.photoPermissionStatus() != PermissionStatus.Granted) return@launch
            try {
                val total = repository.getMediaCount()
                val photos = withMetadata(repository.loadPhotos(limit = pageSize, offset = 0))
                val albums = computeAlbums(photos)
                _uiState.update { state ->
                    val filteredPhotos = if (state.selectedBucketId == null) {
                        photos
                    } else {
                        photos.filter { it.bucketId == state.selectedBucketId }
                    }
                    state.copy(
                        photos = filteredPhotos,
                        allPhotos = photos,
                        albums = albums,
                        totalCount = total,
                        error = null,
                        hasMore = photos.size < total,
                    )
                }
            } catch (_: Exception) {
                // Mantém a lista atual em caso de falha transitória.
            }
        }
    }

    private suspend fun fetchPhotos() {
        currentPage = 0
        _uiState.value = GalleryUiState(isLoading = true)
        try {
            val total = repository.getMediaCount()
            val photos = withMetadata(repository.loadPhotos(limit = pageSize, offset = 0))
            val albums = computeAlbums(photos)
            val selectedBucketId = _uiState.value.selectedBucketId
            val filteredPhotos = if (selectedBucketId == null) {
                photos
            } else {
                photos.filter { it.bucketId == selectedBucketId }
            }
            _uiState.value = GalleryUiState(
                isLoading = false,
                photos = filteredPhotos,
                allPhotos = photos,
                albums = albums,
                totalCount = total,
                selectedBucketId = selectedBucketId,
                permissionStatus = PermissionStatus.Granted,
                hasMore = photos.size < total,
            )
        } catch (e: Exception) {
            showError(e.message ?: "Não foi possível carregar as fotos.")
        }
    }

    private fun computeAlbums(photos: List<Photo>): List<Album> {
        return photos.groupBy { it.bucketId }
            .map { (bucketId, bucketPhotos) ->
                Album(
                    id = bucketId,
                    name = bucketPhotos.firstOrNull()?.bucketName ?: "Galeria",
                    coverUri = bucketPhotos.firstOrNull()?.uri,
                    photoCount = bucketPhotos.size
                )
            }
            .sortedBy { it.name }
    }

    private fun withMetadata(photos: List<Photo>): List<Photo> {
        val favoriteIds = favorites.loadFavorites()
        val rotations = editorStore.loadRotations()
        val timestamps = editorStore.loadTimestamps()
        return photos.map { photo ->
            val time = timestamps[photo.id] ?: 0L
            val cleanUri = photo.uri.substringBefore("?t=")
            val finalUri = if (time > 0L) "$cleanUri?t=$time" else cleanUri
            photo.copy(
                uri = finalUri,
                isFavorite = photo.id in favoriteIds,
                rotation = rotations[photo.id] ?: 0,
                lastModified = time,
            )
        }
    }

    private fun showPermissionRequired(status: PermissionStatus) {
        _uiState.value = GalleryUiState(isLoading = false, permissionStatus = status)
    }

    private fun showError(message: String) {
        _uiState.value = GalleryUiState(isLoading = false, error = message)
    }
}
