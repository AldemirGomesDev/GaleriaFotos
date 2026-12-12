package br.com.aldemir.galeria.core.gallery

import android.app.Activity
import android.content.ContentUris
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val DELETE_REQUEST_CODE = 2001
private const val WRITE_REQUEST_CODE = 2002

private lateinit var appContext: Context
private var galleryActivity: Activity? = null
private var pendingDeleteCallback: ((Boolean) -> Unit)? = null

private var pendingSaveUri: Uri? = null
private var pendingSaveBitmap: Bitmap? = null
private var pendingSaveOriginalUri: String? = null
private var pendingSaveStringCallback: ((String?) -> Unit)? = null

/** Deve ser chamado uma vez, na inicialização do app Android. */
fun initGalleryModule(context: Context) {
    appContext = context.applicationContext
}

/** Deve ser chamado uma vez, na Activity principal (necessário para exclusão/edição com confirmação). */
fun initGalleryActivity(activity: Activity) {
    galleryActivity = activity
}

/** Encaminhado pela Activity em [Activity.onActivityResult] ao concluir a exclusão. */
fun notifyDeleteResult(requestCode: Int, resultCode: Int) {
    if (requestCode != DELETE_REQUEST_CODE) return
    val deleted = resultCode == Activity.RESULT_OK
    pendingDeleteCallback?.invoke(deleted)
    pendingDeleteCallback = null
}

/** Encaminhado pela Activity em [Activity.onActivityResult] ao concluir a edição/gravação. */
fun notifyWriteResult(requestCode: Int, resultCode: Int) {
    if (requestCode != WRITE_REQUEST_CODE) return
    val success = resultCode == Activity.RESULT_OK
    if (success) {
        val uri = pendingSaveUri
        val bitmap = pendingSaveBitmap
        val originalUri = pendingSaveOriginalUri
        if (uri != null && bitmap != null && originalUri != null) {
            try {
                appContext.contentResolver.openOutputStream(uri, "w")?.use { out ->
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 90, out)
                }
                val cachedBustedUri = "$originalUri?t=${System.currentTimeMillis()}"
                pendingSaveStringCallback?.invoke(cachedBustedUri)
            } catch (e: Exception) {
                e.printStackTrace()
                pendingSaveStringCallback?.invoke(null)
            }
        } else {
            pendingSaveStringCallback?.invoke(null)
        }
    } else {
        pendingSaveStringCallback?.invoke(null)
    }
    pendingSaveUri = null
    pendingSaveBitmap = null
    pendingSaveOriginalUri = null
    pendingSaveStringCallback = null
}

actual fun createGalleryRepository(): GalleryRepository = AndroidGalleryRepository(appContext)

actual fun hasSystemDeleteConfirmation(): Boolean =
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.R

private fun loadBitmapWithExif(context: Context, uri: Uri, additionalRotation: Float): Bitmap? {
    val inputStream = context.contentResolver.openInputStream(uri) ?: return null
    val bitmap = BitmapFactory.decodeStream(inputStream)
    inputStream.close()

    var totalRotation = additionalRotation
    try {
        context.contentResolver.openInputStream(uri)?.use { exifStream ->
            val exif = ExifInterface(exifStream)
            val orientation = exif.getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
            val exifDegrees = when (orientation) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
            totalRotation += exifDegrees
        }
    } catch (e: Exception) {
        e.printStackTrace()
    }

    if (totalRotation != 0f) {
        val matrix = Matrix().apply { postRotate(totalRotation) }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }
    return bitmap
}

actual suspend fun saveRotatedPhoto(uriString: String, rotationDegrees: Float, onResult: (String?) -> Unit) {
    if (rotationDegrees == 0f) {
        onResult(uriString)
        return
    }
    withContext(Dispatchers.IO) {
        try {
            val baseUriString = uriString.substringBefore("?t=")
            val uri = Uri.parse(baseUriString)
            val rotatedBitmap = loadBitmapWithExif(appContext, uri, rotationDegrees) ?: run {
                onResult(null)
                return@withContext
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val activity = galleryActivity
                if (activity == null) {
                    try {
                        appContext.contentResolver.openOutputStream(uri, "w")?.use { out ->
                            rotatedBitmap.compress(Bitmap.CompressFormat.JPEG, 90, out)
                        }
                        onResult("$baseUriString?t=${System.currentTimeMillis()}")
                    } catch (e: Exception) {
                        e.printStackTrace()
                        onResult(null)
                    }
                    return@withContext
                }

                pendingSaveUri = uri
                pendingSaveBitmap = rotatedBitmap
                pendingSaveOriginalUri = baseUriString
                pendingSaveStringCallback = onResult

                val pendingIntent = MediaStore.createWriteRequest(appContext.contentResolver, listOf(uri))
                activity.startIntentSenderForResult(
                    pendingIntent.intentSender,
                    WRITE_REQUEST_CODE,
                    null,
                    0,
                    0,
                    0,
                )
            } else {
                appContext.contentResolver.openOutputStream(uri, "w")?.use { out ->
                    rotatedBitmap.compress(Bitmap.CompressFormat.JPEG, 90, out)
                }
                onResult("$baseUriString?t=${System.currentTimeMillis()}")
            }
        } catch (e: Exception) {
            e.printStackTrace()
            onResult(null)
        }
    }
}

actual suspend fun saveCroppedPhoto(uriString: String, cropRect: CropRect, rotationDegrees: Float, onResult: (String?) -> Unit) {
    withContext(Dispatchers.IO) {
        try {
            val baseUriString = uriString.substringBefore("?t=")
            val uri = Uri.parse(baseUriString)
            val rotatedBitmap = loadBitmapWithExif(appContext, uri, rotationDegrees) ?: run {
                onResult(null)
                return@withContext
            }

            val startX = (cropRect.left * rotatedBitmap.width).toInt().coerceIn(0, rotatedBitmap.width - 1)
            val startY = (cropRect.top * rotatedBitmap.height).toInt().coerceIn(0, rotatedBitmap.height - 1)
            val cropWidth = ((cropRect.right - cropRect.left) * rotatedBitmap.width).toInt().coerceIn(1, rotatedBitmap.width - startX)
            val cropHeight = ((cropRect.bottom - cropRect.top) * rotatedBitmap.height).toInt().coerceIn(1, rotatedBitmap.height - startY)

            val croppedBitmap = Bitmap.createBitmap(rotatedBitmap, startX, startY, cropWidth, cropHeight)

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val activity = galleryActivity
                if (activity == null) {
                    try {
                        appContext.contentResolver.openOutputStream(uri, "w")?.use { out ->
                            croppedBitmap.compress(Bitmap.CompressFormat.JPEG, 90, out)
                        }
                        onResult("$baseUriString?t=${System.currentTimeMillis()}")
                    } catch (e: Exception) {
                        e.printStackTrace()
                        onResult(null)
                    }
                    return@withContext
                }

                pendingSaveUri = uri
                pendingSaveBitmap = croppedBitmap
                pendingSaveOriginalUri = baseUriString
                pendingSaveStringCallback = onResult

                val pendingIntent = MediaStore.createWriteRequest(appContext.contentResolver, listOf(uri))
                activity.startIntentSenderForResult(
                    pendingIntent.intentSender,
                    WRITE_REQUEST_CODE,
                    null,
                    0,
                    0,
                    0,
                )
            } else {
                appContext.contentResolver.openOutputStream(uri, "w")?.use { out ->
                    croppedBitmap.compress(Bitmap.CompressFormat.JPEG, 90, out)
                }
                onResult("$baseUriString?t=${System.currentTimeMillis()}")
            }
        } catch (e: Exception) {
            e.printStackTrace()
            onResult(null)
        }
    }
}

internal class AndroidGalleryRepository(
    private val context: Context,
) : GalleryRepository {

    override suspend fun loadPhotos(limit: Int, offset: Int): List<Photo> = withContext(Dispatchers.IO) {
        val allMedia = queryAllMediaMeta()
        val pagedMeta = allMedia.drop(offset).take(limit)

        pagedMeta.mapNotNull { meta ->
            queryPhotoDetail(meta.id, meta.isVideo)
        }
    }

    override suspend fun getMediaCount(): Int = withContext(Dispatchers.IO) {
        val imageCount = queryCount(MediaStore.Images.Media.EXTERNAL_CONTENT_URI)
        val videoCount = queryCount(MediaStore.Video.Media.EXTERNAL_CONTENT_URI)
        imageCount + videoCount
    }

    private data class MediaMeta(
        val id: Long,
        val isVideo: Boolean,
        val dateTaken: Long,
    )

    private fun queryAllMediaMeta(): List<MediaMeta> {
        val list = mutableListOf<MediaMeta>()
        list += queryMetaCollection(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, isVideo = false)
        list += queryMetaCollection(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, isVideo = true)
        return list.sortedByDescending { it.dateTaken }
    }

    private fun queryMetaCollection(collection: Uri, isVideo: Boolean): List<MediaMeta> {
        val projection = arrayOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.DATE_TAKEN,
            MediaStore.MediaColumns.DATE_MODIFIED,
        )
        val result = mutableListOf<MediaMeta>()
        context.contentResolver.query(collection, projection, null, null, null)?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
            val dateCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_TAKEN)
            val dateModifiedCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_MODIFIED)

            while (cursor.moveToNext()) {
                val rawId = cursor.getLong(idCol)
                val dateTaken = maxOf(
                    cursor.getLong(dateCol),
                    cursor.getLong(dateModifiedCol) * 1000L,
                )
                result += MediaMeta(rawId, isVideo, dateTaken)
            }
        }
        return result
    }

    private fun queryPhotoDetail(rawId: Long, isVideo: Boolean): Photo? {
        val collection = if (isVideo) MediaStore.Video.Media.EXTERNAL_CONTENT_URI else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        val projection = arrayOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.DATE_TAKEN,
            MediaStore.MediaColumns.DATE_MODIFIED,
            MediaStore.MediaColumns.SIZE,
            MediaStore.MediaColumns.WIDTH,
            MediaStore.MediaColumns.HEIGHT,
            MediaStore.MediaColumns.BUCKET_ID,
            MediaStore.MediaColumns.BUCKET_DISPLAY_NAME,
        )
        val selection = "${MediaStore.MediaColumns._ID} = ?"
        val selectionArgs = arrayOf(rawId.toString())

        context.contentResolver.query(collection, projection, selection, selectionArgs, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
                val dateCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_TAKEN)
                val dateModifiedCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_MODIFIED)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.SIZE)
                val widthCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.WIDTH)
                val heightCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.HEIGHT)
                val bucketIdCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.BUCKET_ID)
                val bucketNameCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.BUCKET_DISPLAY_NAME)

                val id = cursor.getLong(idCol)
                return Photo(
                    id = if (isVideo) "video:$id" else "image:$id",
                    uri = ContentUris.withAppendedId(collection, id).toString(),
                    name = cursor.getString(nameCol) ?: id.toString(),
                    dateTaken = maxOf(
                        cursor.getLong(dateCol),
                        cursor.getLong(dateModifiedCol) * 1000L,
                    ),
                    sizeBytes = cursor.getLong(sizeCol),
                    width = cursor.getInt(widthCol),
                    height = cursor.getInt(heightCol),
                    isVideo = isVideo,
                    bucketId = cursor.getString(bucketIdCol) ?: "unknown",
                    bucketName = cursor.getString(bucketNameCol) ?: "Galeria",
                )
            }
        }
        return null
    }

    private fun queryCount(collection: Uri): Int {
        val projection = arrayOf(MediaStore.MediaColumns._ID)
        var count = 0
        context.contentResolver.query(collection, projection, null, null, null)?.use { cursor ->
            count = cursor.count
        }
        return count
    }

    /** Resolve a coleção do MediaStore e o id numérico a partir do [Photo.id] prefixado. */
    private fun parseId(id: String): Pair<Uri, Long> =
        if (id.startsWith("video:")) {
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI to id.removePrefix("video:").toLong()
        } else {
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI to id.removePrefix("image:").toLong()
        }

    override suspend fun deletePhotos(ids: List<String>, onResult: (Boolean) -> Unit) {
        if (ids.isEmpty()) {
            onResult(true)
            return
        }
        val uris = ids.map { id ->
            val (collection, rawId) = parseId(id)
            ContentUris.withAppendedId(collection, rawId)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            // Android 11+: a exclusão de mídia não própria exige confirmação via dialog do sistema.
            val activity = galleryActivity
            if (activity == null) {
                onResult(false)
                return
            }
            pendingDeleteCallback = onResult
            val pendingIntent = MediaStore.createDeleteRequest(context.contentResolver, uris)
            activity.startIntentSenderForResult(
                pendingIntent.intentSender,
                DELETE_REQUEST_CODE,
                null,
                0,
                0,
                0,
            )
        } else {
            withContext(Dispatchers.IO) {
                uris.forEach { context.contentResolver.delete(it, null, null) }
            }
            onResult(true)
        }
    }
}
