package br.com.aldemir.galeria.feature.gallery

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.filled.Crop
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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import br.com.aldemir.galeria.core.gallery.CropRect
import br.com.aldemir.galeria.core.gallery.Photo
import coil3.compose.AsyncImage
import org.jetbrains.compose.ui.tooling.preview.Preview

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PhotoEditorScreen(
    photo: Photo,
    onBack: () -> Unit,
    onSaveSuccess: (String?) -> Unit,
    viewModel: PhotoEditorViewModel = viewModel(key = photo.id) { PhotoEditorViewModel(photo) },
) {
    BackHandler(onBack = onBack)
    val uiState by viewModel.uiState.collectAsState()

    LaunchedEffect(Unit) {
        viewModel.reset()
    }

    var viewportSize by remember { mutableStateOf(IntSize.Zero) }
    var imageSize by remember(photo.uri) { mutableStateOf(IntSize.Zero) }

    val rotationInt = (uiState.rotationDegrees % 360f).toInt()
    val isRotated90Or270 = rotationInt == 90 || rotationInt == 270 || rotationInt == -90 || rotationInt == -270
    val actualWidth = if (imageSize.width > 0) imageSize.width else photo.width
    val actualHeight = if (imageSize.height > 0) imageSize.height else photo.height
    val effectiveWidth = if (isRotated90Or270) actualHeight else actualWidth
    val effectiveHeight = if (isRotated90Or270) actualWidth else actualHeight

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
                title = { Text(if (uiState.isCropping) "Cortar Foto" else "Editar Foto") },
                navigationIcon = {
                    TextButton(onClick = {
                        if (uiState.isCropping) viewModel.toggleCropping() else onBack()
                    }) {
                        Text(if (uiState.isCropping) "Voltar" else "Cancelar")
                    }
                },
                actions = {
                    TextButton(
                        onClick = {
                            viewModel.save(onSaved = onSaveSuccess)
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
                Spacer(modifier = Modifier.weight(1f))
                if (!uiState.isCropping) {
                    IconButton(onClick = { viewModel.rotateClockwise() }) {
                        Icon(Icons.AutoMirrored.Filled.RotateRight, contentDescription = "Girar 90°")
                    }
                }
                IconButton(onClick = { viewModel.toggleCropping() }) {
                    Icon(Icons.Default.Crop, contentDescription = "Cortar")
                }
                Spacer(modifier = Modifier.weight(1f))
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

            if (uiState.isCropping && viewportSize.width > 0 && viewportSize.height > 0 && effectiveWidth > 0 && effectiveHeight > 0) {
                val viewportWidth = viewportSize.width.toFloat()
                val viewportHeight = viewportSize.height.toFloat()
                val imageAspect = effectiveWidth.toFloat() / effectiveHeight.toFloat()
                val viewportAspect = viewportWidth / viewportHeight

                val renderedWidth: Float
                val renderedHeight: Float
                if (viewportAspect > imageAspect) {
                    renderedHeight = viewportHeight
                    renderedWidth = viewportHeight * imageAspect
                } else {
                    renderedWidth = viewportWidth
                    renderedHeight = viewportWidth / imageAspect
                }

                val offsetX = (viewportWidth - renderedWidth) / 2f
                val offsetY = (viewportHeight - renderedHeight) / 2f
                val imageDisplayRect = Rect(offsetX, offsetY, offsetX + renderedWidth, offsetY + renderedHeight)

                CropOverlay(
                    cropRect = uiState.cropRect,
                    imageDisplayRect = imageDisplayRect,
                    onCropRectChanged = { viewModel.updateCropRect(it) }
                )
            }
        }
    }
}

private enum class CropHandle {
    None, Center, Left, Top, Right, Bottom, TopLeft, TopRight, BottomLeft, BottomRight
}

@Composable
fun CropOverlay(
    cropRect: CropRect,
    imageDisplayRect: Rect,
    onCropRectChanged: (CropRect) -> Unit,
) {
    var activeHandle by remember { mutableStateOf(CropHandle.None) }
    var currentCrop by remember { mutableStateOf(cropRect) }

    LaunchedEffect(cropRect) {
        if (currentCrop != cropRect) {
            currentCrop = cropRect
        }
    }

    val currentCropState by rememberUpdatedState(currentCrop)
    val currentDisplayState by rememberUpdatedState(imageDisplayRect)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { offset ->
                        val display = currentDisplayState
                        val crop = currentCropState

                        val leftPx = display.left + crop.left * display.width
                        val topPx = display.top + crop.top * display.height
                        val rightPx = display.left + crop.right * display.width
                        val bottomPx = display.top + crop.bottom * display.height

                        val threshold = 70f
                        val x = offset.x
                        val y = offset.y

                        val nearLeft = kotlin.math.abs(x - leftPx) < threshold
                        val nearRight = kotlin.math.abs(x - rightPx) < threshold
                        val nearTop = kotlin.math.abs(y - topPx) < threshold
                        val nearBottom = kotlin.math.abs(y - bottomPx) < threshold

                        activeHandle = when {
                            nearLeft && nearTop -> CropHandle.TopLeft
                            nearRight && nearTop -> CropHandle.TopRight
                            nearLeft && nearBottom -> CropHandle.BottomLeft
                            nearRight && nearBottom -> CropHandle.BottomRight
                            nearLeft -> CropHandle.Left
                            nearRight -> CropHandle.Right
                            nearTop -> CropHandle.Top
                            nearBottom -> CropHandle.Bottom
                            x in leftPx..rightPx && y in topPx..bottomPx -> CropHandle.Center
                            else -> CropHandle.None
                        }
                    },
                    onDragEnd = {
                        activeHandle = CropHandle.None
                        onCropRectChanged(currentCrop)
                    },
                    onDragCancel = {
                        activeHandle = CropHandle.None
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        if (activeHandle != CropHandle.None) {
                            val display = currentDisplayState
                            val wPx = display.width
                            val hPx = display.height

                            var lPx = currentCrop.left * wPx
                            var tPx = currentCrop.top * hPx
                            var rPx = currentCrop.right * wPx
                            var bPx = currentCrop.bottom * hPx

                            val dx = dragAmount.x
                            val dy = dragAmount.y

                            val minWidth = 80f
                            val minHeight = 80f

                            when (activeHandle) {
                                CropHandle.Center -> {
                                    val boxW = rPx - lPx
                                    val boxH = bPx - tPx
                                    lPx = (lPx + dx).coerceIn(0f, wPx - boxW)
                                    tPx = (tPx + dy).coerceIn(0f, hPx - boxH)
                                    rPx = lPx + boxW
                                    bPx = tPx + boxH
                                }
                                CropHandle.Left -> lPx = (lPx + dx).coerceIn(0f, rPx - minWidth)
                                CropHandle.Right -> rPx = (rPx + dx).coerceIn(lPx + minWidth, wPx)
                                CropHandle.Top -> tPx = (tPx + dy).coerceIn(0f, bPx - minHeight)
                                CropHandle.Bottom -> bPx = (bPx + dy).coerceIn(tPx + minHeight, hPx)
                                CropHandle.TopLeft -> {
                                    lPx = (lPx + dx).coerceIn(0f, rPx - minWidth)
                                    tPx = (tPx + dy).coerceIn(0f, bPx - minHeight)
                                }
                                CropHandle.TopRight -> {
                                    rPx = (rPx + dx).coerceIn(lPx + minWidth, wPx)
                                    tPx = (tPx + dy).coerceIn(0f, bPx - minHeight)
                                }
                                CropHandle.BottomLeft -> {
                                    lPx = (lPx + dx).coerceIn(0f, rPx - minWidth)
                                    bPx = (bPx + dy).coerceIn(tPx + minHeight, hPx)
                                }
                                CropHandle.BottomRight -> {
                                    rPx = (rPx + dx).coerceIn(lPx + minWidth, wPx)
                                    bPx = (bPx + dy).coerceIn(tPx + minHeight, hPx)
                                }
                                CropHandle.None -> {}
                            }

                            currentCrop = CropRect(
                                left = (lPx / wPx).coerceIn(0f, 1f),
                                top = (tPx / hPx).coerceIn(0f, 1f),
                                right = (rPx / wPx).coerceIn(0f, 1f),
                                bottom = (bPx / hPx).coerceIn(0f, 1f)
                            )
                        }
                    }
                )
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            // Escurece toda a tela
            drawRect(color = Color.Black.copy(alpha = 0.6f))

            val left = imageDisplayRect.left + currentCrop.left * imageDisplayRect.width
            val top = imageDisplayRect.top + currentCrop.top * imageDisplayRect.height
            val right = imageDisplayRect.left + currentCrop.right * imageDisplayRect.width
            val bottom = imageDisplayRect.top + currentCrop.bottom * imageDisplayRect.height

            // Abre o furo transparente apenas na área real da imagem
            drawRect(
                color = Color.Transparent,
                topLeft = Offset(left, top),
                size = androidx.compose.ui.geometry.Size(right - left, bottom - top),
                blendMode = BlendMode.Clear
            )

            // Borda do corte
            drawRect(
                color = Color.White,
                topLeft = Offset(left, top),
                size = androidx.compose.ui.geometry.Size(right - left, bottom - top),
                style = Stroke(width = 2.dp.toPx())
            )

            // Alças nos 4 cantos
            val handleRadius = 12.dp.toPx()
            val corners = listOf(
                Offset(left, top),
                Offset(right, top),
                Offset(left, bottom),
                Offset(right, bottom)
            )
            for (corner in corners) {
                drawCircle(color = Color.White, radius = handleRadius, center = corner)
            }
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
            height = 1920
        ),
        onBack = {},
        onSaveSuccess = {}
    )
}
