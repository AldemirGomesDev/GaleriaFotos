package br.com.aldemir.galeria.core.gallery

import android.app.Activity
import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val DELETE_REQUEST_CODE = 2001

private lateinit var appContext: Context
private var galleryActivity: Activity? = null
private var pendingDeleteCallback: ((Boolean) -> Unit)? = null

/** Deve ser chamado uma vez, na inicialização do app Android. */
fun initGalleryModule(context: Context) {
    appContext = context.applicationContext
}

/** Deve ser chamado uma vez, na Activity principal (necessário para exclusão com confirmação). */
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

actual fun createGalleryRepository(): GalleryRepository = AndroidGalleryRepository(appContext)

actual fun hasSystemDeleteConfirmation(): Boolean =
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.R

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
