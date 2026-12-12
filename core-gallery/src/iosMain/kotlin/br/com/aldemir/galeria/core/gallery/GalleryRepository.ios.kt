package br.com.aldemir.galeria.core.gallery

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import platform.Foundation.NSSortDescriptor
import platform.Photos.PHAsset
import platform.Photos.PHAssetChangeRequest
import platform.Photos.PHAssetMediaType
import platform.Photos.PHAssetMediaTypeImage
import platform.Photos.PHAssetMediaTypeVideo
import platform.Photos.PHFetchOptions
import platform.Photos.PHPhotoLibrary

actual fun createGalleryRepository(): GalleryRepository = IosGalleryRepository()

actual fun hasSystemDeleteConfirmation(): Boolean = false

actual suspend fun saveRotatedPhoto(uriString: String, rotationDegrees: Float, onResult: (String?) -> Unit) {
    onResult(uriString)
}

actual suspend fun saveCroppedPhoto(uriString: String, cropRect: CropRect, rotationDegrees: Float, onResult: (String?) -> Unit) {
    onResult(uriString)
}

internal class IosGalleryRepository : GalleryRepository {

    override suspend fun loadPhotos(limit: Int, offset: Int): List<Photo> = withContext(Dispatchers.Default) {
        val images = fetchAssets(PHAssetMediaTypeImage, isVideo = false, limit)
        val videos = fetchAssets(PHAssetMediaTypeVideo, isVideo = true, limit)
        (images + videos).sortedWith(compareByDescending { it.dateTaken ?: Long.MIN_VALUE }).take(limit)
    }

    override suspend fun getMediaCount(): Int = withContext(Dispatchers.Default) {
        val images = PHAsset.fetchAssetsWithMediaType(PHAssetMediaTypeImage, null)
        val videos = PHAsset.fetchAssetsWithMediaType(PHAssetMediaTypeVideo, null)
        (images.count + videos.count).toInt()
    }

    private fun fetchAssets(mediaType: PHAssetMediaType, isVideo: Boolean, limit: Int): List<Photo> {
        val options = PHFetchOptions().apply {
            sortDescriptors = listOf(
                NSSortDescriptor(key = "creationDate", ascending = false),
            )
            fetchLimit = limit.toULong()
        }
        val result = PHAsset.fetchAssetsWithMediaType(mediaType, options)
        val count = result.count.toInt()

        return buildList {
            for (i in 0 until count) {
                val asset = result.objectAtIndex(i.toULong()) as? PHAsset ?: continue
                add(
                    Photo(
                        id = asset.localIdentifier,
                        uri = asset.localIdentifier,
                        name = asset.localIdentifier,
                        dateTaken = asset.creationDate?.timeIntervalSince1970?.times(1000)?.toLong(),
                        sizeBytes = 0L,
                        width = asset.pixelWidth.toInt(),
                        height = asset.pixelHeight.toInt(),
                        isVideo = isVideo,
                        bucketId = "camera_roll",
                        bucketName = "Câmera",
                    ),
                )
            }
        }
    }

    override suspend fun deletePhotos(ids: List<String>, onResult: (Boolean) -> Unit) = withContext(Dispatchers.Default) {
        // TODO(ios): validar interop de PHPhotoLibrary.performChanges ao compilar com o SDK.
        val assets = PHAsset.fetchAssetsWithLocalIdentifiers(ids, null)
        PHPhotoLibrary.sharedPhotoLibrary().performChanges(
            changeBlock = { PHAssetChangeRequest.deleteAssets(assets) },
            completionHandler = { success, _ -> onResult(success) },
        )
    }
}
