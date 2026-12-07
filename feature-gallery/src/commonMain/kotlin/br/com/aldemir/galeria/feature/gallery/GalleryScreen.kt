package br.com.aldemir.galeria.feature.gallery

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import br.com.aldemir.galeria.core.gallery.Album
import br.com.aldemir.galeria.core.gallery.Photo
import br.com.aldemir.galeria.core.gallery.hasSystemDeleteConfirmation
import br.com.aldemir.galeria.core.permission.PermissionStatus
import br.com.aldemir.galeria.core.shared.ui.PhotoThumbnail
import org.jetbrains.compose.ui.tooling.preview.Preview

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GalleryScreen(
    uiState: GalleryUiState,
    gridState: LazyGridState,
    onRetry: () -> Unit,
    onRequestPermission: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenAlbums: () -> Unit,
    onSelectAlbum: (String?) -> Unit,
    onLoadMore: () -> Unit,
    onSelectTab: (GalleryTab) -> Unit,
    onPhotoClick: (Photo) -> Unit,
    onToggleSelection: (String) -> Unit,
    onToggleFavorite: (Photo) -> Unit,
    onClearSelection: () -> Unit,
    onShareSelected: () -> Unit,
    onDeleteSelected: () -> Unit,
    onSettingsSelected: () -> Unit,
) {
    val selectionMode = uiState.selectedIds.isNotEmpty()
    var showDeleteDialog by remember { mutableStateOf(false) }

    // Reseta o scroll ao trocar de aba, sem afetar a posição preservada ao voltar do viewer.
    var lastTab by remember { mutableStateOf(uiState.activeTab) }
    LaunchedEffect(uiState.activeTab) {
        if (lastTab != uiState.activeTab) {
            gridState.scrollToItem(0)
            lastTab = uiState.activeTab
        }
    }

    val shouldLoadMore = remember(uiState.photos.size) {
        derivedStateOf {
            val lastVisibleItem = gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            lastVisibleItem >= uiState.photos.size - 20 && uiState.photos.size > 0
        }
    }

    LaunchedEffect(shouldLoadMore.value) {
        if (shouldLoadMore.value && uiState.hasMore && !uiState.isLoadingMore) {
            onLoadMore()
        }
    }

    Scaffold(
        topBar = {
            Column {
                TopAppBar(
                    title = {
                        val albumName = uiState.albums.find { it.id == uiState.selectedBucketId }?.name
                        Text(
                            when {
                                selectionMode -> "${uiState.selectedIds.size} selecionada(s)"
                                albumName != null -> albumName
                                uiState.totalCount > 0 -> "Galeria (${uiState.totalCount})"
                                else -> "Galeria"
                            }
                        )
                    },
                    navigationIcon = {
                        when {
                            selectionMode -> {
                                TextButton(onClick = onClearSelection) {
                                    Text("Cancelar")
                                }
                            }
                            uiState.selectedBucketId != null -> {
                                IconButton(onClick = { onSelectAlbum(null) }) {
                                    Icon(Icons.Default.ArrowBack, contentDescription = "Todas as fotos")
                                }
                            }
                        }
                    },
                    actions = {
                        if (selectionMode) {
                            TooltipBox(
                                positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
                                tooltip = { Text("Compartilhar") },
                                state = rememberTooltipState(),
                            ) {
                                IconButton(onClick = onShareSelected) {
                                    Icon(Icons.Filled.Share, contentDescription = "Compartilhar")
                                }
                            }
                            TooltipBox(
                                positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
                                tooltip = { Text("Excluir") },
                                state = rememberTooltipState(),
                            ) {
                                IconButton(
                                    onClick = {
                                        if (hasSystemDeleteConfirmation()) {
                                            onDeleteSelected()
                                        } else {
                                            showDeleteDialog = true
                                        }
                                    },
                                ) {
                                    Icon(Icons.Filled.Delete, contentDescription = "Excluir")
                                }
                            }
                        } else {
                            TooltipBox(
                                positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
                                tooltip = { Text("Álbuns") },
                                state = rememberTooltipState(),
                            ) {
                                IconButton(onClick = onOpenAlbums) {
                                    Icon(Icons.Default.Folder, contentDescription = "Álbuns")
                                }
                            }
                            TooltipBox(
                                positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
                                tooltip = { Text("Política de privacidade") },
                                state = rememberTooltipState(),
                            ) {
                                IconButton(onClick = onSettingsSelected) {
                                    Icon(Icons.Filled.Settings, contentDescription = "Privacidade")
                                }
                            }
                        }
                    },
                )
                if (!selectionMode) {
                    val allCount = if (uiState.selectedBucketId == null && uiState.totalCount > 0) {
                        uiState.totalCount
                    } else {
                        uiState.photos.size
                    }
                    TabRow(selectedTabIndex = uiState.activeTab.ordinal) {
                        Tab(
                            selected = uiState.activeTab == GalleryTab.All,
                            onClick = { onSelectTab(GalleryTab.All) },
                            text = { Text("Todas ($allCount)") },
                        )
                        Tab(
                            selected = uiState.activeTab == GalleryTab.Favorites,
                            onClick = { onSelectTab(GalleryTab.Favorites) },
                            text = { Text("Favoritas (${uiState.photos.count { it.isFavorite }})") },
                        )
                    }
                }
                if (uiState.isLoadingMore) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
            }
        },
    ) { padding ->
        val contentModifier = Modifier.fillMaxSize().padding(padding)
        val status = uiState.permissionStatus
        val showPermission = status == PermissionStatus.Denied || status == PermissionStatus.PermanentlyDenied
        val displayedPhotos = if (uiState.activeTab == GalleryTab.Favorites) {
            uiState.photos.filter { it.isFavorite }
        } else {
            uiState.photos
        }

        when {
            showPermission -> PermissionRequiredScreen(
                status = status ?: PermissionStatus.Denied,
                onRequest = onRequestPermission,
                onOpenSettings = onOpenSettings,
                modifier = contentModifier,
            )
            uiState.isLoading -> Box(contentModifier, contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            uiState.error != null -> ErrorState(
                message = uiState.error,
                onRetry = onRetry,
                modifier = contentModifier,
            )
            displayedPhotos.isEmpty() -> Box(contentModifier, contentAlignment = Alignment.Center) {
                Text(
                    if (uiState.activeTab == GalleryTab.Favorites) "Nenhuma foto favorita."
                    else "Nenhuma foto encontrada.",
                )
            }
            else -> PhotoGrid(
                photos = displayedPhotos,
                selectedIds = uiState.selectedIds,
                gridState = gridState,
                onPhotoClick = onPhotoClick,
                onToggleSelection = onToggleSelection,
                onToggleFavorite = onToggleFavorite,
                modifier = contentModifier,
            )
        }
    }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text("Excluir fotos?") },
            text = { Text("As fotos selecionadas serão excluídas permanentemente.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteDialog = false
                        onDeleteSelected()
                    },
                ) {
                    Text("Excluir")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) {
                    Text("Cancelar")
                }
            },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PhotoGrid(
    photos: List<Photo>,
    selectedIds: Set<String>,
    gridState: LazyGridState,
    onPhotoClick: (Photo) -> Unit,
    onToggleSelection: (String) -> Unit,
    onToggleFavorite: (Photo) -> Unit,
    modifier: Modifier = Modifier,
) {
    val selectionMode = selectedIds.isNotEmpty()
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 112.dp),
        state = gridState,
        modifier = modifier,
        contentPadding = PaddingValues(8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(photos, key = { it.id }) { photo ->
            PhotoThumbnail(
                photo = photo,
                isSelected = photo.id in selectedIds,
                onClick = {
                    if (selectionMode) onToggleSelection(photo.id)
                    else onPhotoClick(photo)
                },
                onLongClick = {
                    if (!selectionMode) onToggleSelection(photo.id)
                },
                onToggleFavorite = { onToggleFavorite(photo) },
            )
        }
    }
}

@Composable
private fun PermissionRequiredScreen(
    status: PermissionStatus,
    onRequest: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = "Acesso às fotos necessário",
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(12.dp))
        Text(
            text = if (status == PermissionStatus.PermanentlyDenied) {
                "A permissão foi negada. Ative o acesso às fotos nas configurações do aplicativo."
            } else {
                "Para exibir suas fotos, permita o acesso à galeria."
            },
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(24.dp))
        if (status == PermissionStatus.Denied) {
            Button(onClick = onRequest) {
                Text("Conceder acesso")
            }
            Spacer(Modifier.height(8.dp))
        }
        OutlinedButton(onClick = onOpenSettings) {
            Text("Abrir configurações")
        }
    }
}

@Composable
private fun ErrorState(
    message: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(text = message, style = MaterialTheme.typography.bodyLarge)
        Button(onClick = onRetry, modifier = Modifier.padding(top = 16.dp)) {
            Text("Tentar novamente")
        }
    }
}

@Preview
@Composable
fun GalleryScreenPreview() {
    val samplePhotos = listOf(
        Photo(id = "1", uri = "", name = "Photo 1.jpg", dateTaken = 123456789L, sizeBytes = 1024, width = 1080, height = 1920, isFavorite = true, bucketName = "Camera"),
        Photo(id = "2", uri = "", name = "Photo 2.jpg", dateTaken = 123456789L, sizeBytes = 2048, width = 1080, height = 1920, isFavorite = false, bucketName = "Camera"),
    )
    val sampleAlbums = listOf(
        Album(id = "cam", name = "Camera", coverUri = null, photoCount = 2)
    )
    val uiState = GalleryUiState(
        isLoading = false,
        photos = samplePhotos,
        allPhotos = samplePhotos,
        albums = sampleAlbums,
        permissionStatus = PermissionStatus.Granted
    )
    GalleryScreen(
        uiState = uiState,
        gridState = rememberLazyGridState(),
        onRetry = {},
        onRequestPermission = {},
        onOpenSettings = {},
        onOpenAlbums = {},
        onSelectAlbum = {},
        onLoadMore = {},
        onSelectTab = {},
        onPhotoClick = {},
        onToggleSelection = {},
        onToggleFavorite = {},
        onClearSelection = {},
        onShareSelected = {},
        onDeleteSelected = {},
        onSettingsSelected = {}
    )
}
