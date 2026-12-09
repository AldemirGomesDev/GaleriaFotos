package br.com.aldemir.galeria.feature.gallery

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material3.BottomAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import br.com.aldemir.galeria.core.gallery.Photo
import coil3.compose.AsyncImage
import org.jetbrains.compose.ui.tooling.preview.Preview

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PhotoEditorScreen(
    photo: Photo,
    onBack: () -> Unit,
    onSaveSuccess: (Int) -> Unit,
    viewModel: PhotoEditorViewModel = viewModel(key = photo.id) { PhotoEditorViewModel() },
) {
    BackHandler(onBack = onBack)
    val uiState by viewModel.uiState.collectAsState()

    LaunchedEffect(photo.rotation) {
        viewModel.setRotation(photo.rotation)
    }

    var viewportSize by remember { mutableStateOf(IntSize.Zero) }
    var imageSize by remember { mutableStateOf(IntSize(photo.width, photo.height)) }

    val rotationInt = (uiState.rotationDegrees % 360f).toInt()
    val isRotated90Or270 = rotationInt == 90 || rotationInt == 270 || rotationInt == -90 || rotationInt == -270
    val effectiveWidth = if (isRotated90Or270) imageSize.height else imageSize.width
    val effectiveHeight = if (isRotated90Or270) imageSize.width else imageSize.height

    val fitScale = if (isRotated90Or270) {
        if (viewportSize.width > 0 && viewportSize.height > 0 && effectiveWidth > 0 && effectiveHeight > 0) {
            minOf(
                viewportSize.width.toFloat() / effectiveWidth.toFloat(),
                viewportSize.height.toFloat() / effectiveHeight.toFloat()
            )
        } else {
            1f
        }
    } else {
        1f
    }

    Scaffold(
        containerColor = Color.Black,
        topBar = {
            TopAppBar(
                title = { Text("Editar Foto") },
                navigationIcon = {
                    TextButton(onClick = onBack) {
                        Text("Cancelar")
                    }
                },
                actions = {
                    TextButton(
                        onClick = {
                            viewModel.save(photoId = photo.id, onSaved = onSaveSuccess)
                        },
                        enabled = !uiState.isSaving
                    ) {
                        if (uiState.isSaving) {
                            CircularProgressIndicator(modifier = Modifier.padding(4.dp))
                        } else {
                            Text("Salvar")
                        }
                    }
                }
            )
        },
        bottomBar = {
            BottomAppBar(
                containerColor = Color.DarkGray,
                contentColor = Color.White
            ) {
                IconButton(onClick = { viewModel.rotateClockwise() }) {
                    Icon(Icons.AutoMirrored.Filled.RotateRight, contentDescription = "Girar 90°")
                }
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(Color.Black)
                .onSizeChanged { viewportSize = it },
            contentAlignment = Alignment.Center
        ) {
            AsyncImage(
                model = photo.uri,
                contentDescription = photo.name,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer(
                        rotationZ = uiState.rotationDegrees,
                        scaleX = fitScale,
                        scaleY = fitScale,
                    ),
                contentScale = ContentScale.Fit,
                onSuccess = { state ->
                    imageSize = IntSize(state.result.image.width, state.result.image.height)
                },
            )
        }
    }
}

@Preview
@Composable
fun PhotoEditorScreenPreview() {
    PhotoEditorScreen(
        photo = Photo(
            id = "1",
            uri = "",
            name = "Sample.jpg",
            dateTaken = 123456789L,
            sizeBytes = 1024,
            width = 1080,
            height = 1920,
            rotation = 90
        ),
        onBack = {},
        onSaveSuccess = {}
    )
}
