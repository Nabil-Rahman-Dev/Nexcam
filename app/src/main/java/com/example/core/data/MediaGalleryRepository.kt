package com.example.core.data

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import com.example.core.imaging.ExportFormat
import com.example.core.imaging.ExportOptions
import com.example.core.imaging.MetadataMode
import com.example.core.imaging.NexExport
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.core.content.FileProvider
import androidx.exifinterface.media.ExifInterface
import com.example.core.security.NexKeystoreSecurity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class GalleryMediaItem(
    val uri: String,
    val displayName: String,
    val mimeType: String,
    val isVideo: Boolean,
    val sizeBytes: Long,
    val dateAddedSec: Long,
    val isEditedExport: Boolean,
    val isTrashed: Boolean = false
)

data class MediaExifDetails(
    val resolution: String,
    val cameraMakeModel: String,
    val iso: String,
    val shutter: String,
    val focalLength: String,
    val software: String,
    val notes: String,
    val hasLocation: Boolean
)

data class VaultMediaEntry(
    val fileName: String,
    val sizeBytes: Long,
    val createdAtMs: Long
)

class MediaGalleryRepository(
    private val context: Context,
    private val dao: NexCamDao
) {
    private val vaultDir: File
        get() = File(context.filesDir, "nexcam_vault").apply { if (!exists()) mkdirs() }

    suspend fun loadNexCamMedia(importedList: List<ImportedMediaEntity>): List<GalleryMediaItem> =
        withContext(Dispatchers.IO) {
            val items = mutableListOf<GalleryMediaItem>()
            val trashedSet = importedList.filter { it.isTrashed }.map { it.uriString }.toSet()

            // Query app-created images in MediaStore (zero broad storage permission required)
            queryMediaStoreCollection(
                uri = MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                isVideo = false,
                trashedSet = trashedSet,
                out = items
            )
            queryMediaStoreCollection(
                uri = MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                isVideo = true,
                trashedSet = trashedSet,
                out = items
            )

            // Merge user-imported items via Photo Picker
            val existingUris = items.map { it.uri }.toSet()
            importedList.forEach { imp ->
                if (imp.uriString !in existingUris) {
                    items += GalleryMediaItem(
                        uri = imp.uriString,
                        displayName = imp.displayName,
                        mimeType = imp.mimeType,
                        isVideo = imp.mimeType.startsWith("video/"),
                        sizeBytes = 0L,
                        dateAddedSec = imp.addedAtMs / 1000L,
                        isEditedExport = imp.displayName.contains("EDIT", ignoreCase = true),
                        isTrashed = imp.isTrashed
                    )
                }
            }

            items.sortedByDescending { it.dateAddedSec }
        }

    private fun queryMediaStoreCollection(
        uri: Uri,
        isVideo: Boolean,
        trashedSet: Set<String>,
        out: MutableList<GalleryMediaItem>
    ) {
        val projection = arrayOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.MIME_TYPE,
            MediaStore.MediaColumns.SIZE,
            MediaStore.MediaColumns.DATE_ADDED
        )
        val selection = "${MediaStore.MediaColumns.DISPLAY_NAME} LIKE ?"
        val selectionArgs = arrayOf("NEX_%")
        try {
            context.contentResolver.query(
                uri,
                projection,
                selection,
                selectionArgs,
                "${MediaStore.MediaColumns.DATE_ADDED} DESC"
            )?.use { cursor ->
                val idCol = cursor.getColumnIndex(MediaStore.MediaColumns._ID)
                val nameCol = cursor.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME)
                val mimeCol = cursor.getColumnIndex(MediaStore.MediaColumns.MIME_TYPE)
                val sizeCol = cursor.getColumnIndex(MediaStore.MediaColumns.SIZE)
                val dateCol = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_ADDED)
                if (idCol < 0) return
                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val contentUri = ContentUris.withAppendedId(uri, id).toString()
                    val name = if (nameCol >= 0) cursor.getString(nameCol) ?: "NEX_MEDIA" else "NEX_MEDIA"
                    val mime = if (mimeCol >= 0) cursor.getString(mimeCol) ?: if (isVideo) "video/mp4" else "image/jpeg" else if (isVideo) "video/mp4" else "image/jpeg"
                    val size = if (sizeCol >= 0) cursor.getLong(sizeCol) else 0L
                    val dateAdded = if (dateCol >= 0) cursor.getLong(dateCol) else 0L
                    out += GalleryMediaItem(
                        uri = contentUri,
                        displayName = name,
                        mimeType = mime,
                        isVideo = isVideo,
                        sizeBytes = size,
                        dateAddedSec = dateAdded,
                        isEditedExport = name.contains("EDIT", ignoreCase = true) || name.contains("TPL", ignoreCase = true),
                        isTrashed = contentUri in trashedSet
                    )
                }
            }
        } catch (_: Exception) {
        }
    }

    suspend fun loadBitmapFromUri(uriString: String, maxDimension: Int = 1600): Bitmap? =
        withContext(Dispatchers.IO) {
            try {
                val uri = Uri.parse(uriString)
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, bounds)
                }
                var sampleSize = 1
                while (bounds.outWidth / sampleSize > maxDimension || bounds.outHeight / sampleSize > maxDimension) {
                    sampleSize *= 2
                }
                val opts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
                val decoded = context.contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, opts)
                } ?: return@withContext null
                // Photos from other apps / the Photo Picker rely on EXIF orientation; honour it so
                // they do not appear sideways in Studio and AI.
                val orientation = runCatching {
                    context.contentResolver.openInputStream(uri)?.use {
                        ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
                    }
                }.getOrNull() ?: ExifInterface.ORIENTATION_NORMAL
                applyExifOrientation(decoded, orientation)
            } catch (_: Exception) {
                null
            } catch (_: OutOfMemoryError) {
                null
            }
        }

    private fun applyExifOrientation(src: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> { matrix.postRotate(90f); matrix.postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_TRANSVERSE -> { matrix.postRotate(270f); matrix.postScale(-1f, 1f) }
            else -> return src
        }
        return try {
            val out = Bitmap.createBitmap(src, 0, 0, src.width, src.height, matrix, true)
            if (out !== src) src.recycle()
            out
        } catch (_: Exception) {
            src
        }
    }

    /**
     * Saves [bitmap] to DCIM/NexCam using the export options (format, quality, size, watermark, metadata).
     * [copyExifFrom] is an optional source photo whose camera EXIF may be carried over (JPEG only, per metadata mode).
     */
    suspend fun saveEditedBitmap(
        bitmap: Bitmap,
        prefix: String = "EDIT",
        opts: ExportOptions = ExportOptions(),
        copyExifFrom: String? = null
    ): Uri? =
        withContext(Dispatchers.IO) {
            val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).format(Date())
            val filename = "NEX_${prefix}_$timestamp.${opts.format.ext}"
            val prepared = try {
                NexExport.prepare(bitmap, opts)
            } catch (_: OutOfMemoryError) {
                return@withContext null
            }
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, filename)
                put(MediaStore.MediaColumns.MIME_TYPE, opts.format.mime)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Images.Media.RELATIVE_PATH, "DCIM/NexCam")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: run {
                if (prepared !== bitmap) prepared.recycle()
                return@withContext null
            }
            try {
                val stream = resolver.openOutputStream(uri) ?: throw IllegalStateException("No output stream")
                stream.buffered().use { out ->
                    if (!NexExport.encode(prepared, opts, out)) {
                        throw IllegalStateException("Image compression failed")
                    }
                }
                // Re-encoding already drops all original metadata. Only JPEG gets EXIF written back, and
                // only what the chosen metadata mode allows.
                if (opts.format == ExportFormat.JPEG && opts.metadata != MetadataMode.REMOVE_ALL) {
                    runCatching {
                        resolver.openFileDescriptor(uri, "rw")?.use { pfd ->
                            val exif = ExifInterface(pfd.fileDescriptor)
                            exif.setAttribute(ExifInterface.TAG_SOFTWARE, "NexCam by NexBrand")
                            if (copyExifFrom != null) {
                                val tags = mutableListOf(
                                    ExifInterface.TAG_DATETIME_ORIGINAL, ExifInterface.TAG_MAKE, ExifInterface.TAG_MODEL,
                                    ExifInterface.TAG_F_NUMBER, ExifInterface.TAG_EXPOSURE_TIME, ExifInterface.TAG_FOCAL_LENGTH
                                )
                                if (opts.metadata == MetadataMode.KEEP) {
                                    tags += listOf(
                                        ExifInterface.TAG_GPS_LATITUDE, ExifInterface.TAG_GPS_LATITUDE_REF,
                                        ExifInterface.TAG_GPS_LONGITUDE, ExifInterface.TAG_GPS_LONGITUDE_REF,
                                        ExifInterface.TAG_GPS_ALTITUDE, ExifInterface.TAG_GPS_ALTITUDE_REF
                                    )
                                }
                                context.contentResolver.openInputStream(Uri.parse(copyExifFrom))?.use { ins ->
                                    val src = ExifInterface(ins)
                                    tags.forEach { t -> src.getAttribute(t)?.let { v -> exif.setAttribute(t, v) } }
                                }
                            }
                            exif.saveAttributes()
                        }
                    }
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    values.clear()
                    values.put(MediaStore.Images.Media.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                }
                if (prepared !== bitmap) prepared.recycle()
                com.example.core.tools.NexExportLog.record(context, prefix, opts.format.name, uri.toString())
                uri
            } catch (_: Exception) {
                if (prepared !== bitmap) prepared.recycle()
                runCatching { resolver.delete(uri, null, null) }
                null
            }
        }

    /** Re-exports an existing photo with the given options (resize, format, watermark, metadata). */
    suspend fun exportMediaItem(uriString: String, opts: ExportOptions): Uri? {
        val bmp = loadBitmapFromUri(uriString, maxDimension = 4096) ?: return null
        return try {
            saveEditedBitmap(bmp, prefix = "EXPORT", opts = opts, copyExifFrom = uriString)
        } finally {
            if (!bmp.isRecycled) bmp.recycle()
        }
    }

    suspend fun readExifDetails(uriString: String): MediaExifDetails = withContext(Dispatchers.IO) {
        try {
            val uri = Uri.parse(uriString)
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val exif = ExifInterface(stream)
                val w = exif.getAttribute(ExifInterface.TAG_IMAGE_WIDTH) ?: "-"
                val h = exif.getAttribute(ExifInterface.TAG_IMAGE_LENGTH) ?: "-"
                val make = exif.getAttribute(ExifInterface.TAG_MAKE).orEmpty()
                val model = exif.getAttribute(ExifInterface.TAG_MODEL).orEmpty()
                val iso = exif.getAttribute(ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY) ?: "Auto"
                val exp = exif.getAttribute(ExifInterface.TAG_EXPOSURE_TIME) ?: "Auto"
                val focal = exif.getAttribute(ExifInterface.TAG_FOCAL_LENGTH) ?: "-"
                val sw = exif.getAttribute(ExifInterface.TAG_SOFTWARE) ?: "NexCam"
                val notes = exif.getAttribute(ExifInterface.TAG_IMAGE_DESCRIPTION) ?: "Standard Capture"
                val latLong = exif.latLong
                MediaExifDetails(
                    resolution = "${w}×${h}",
                    cameraMakeModel = "$make $model".trim().ifBlank { "Android Camera" },
                    iso = iso,
                    shutter = exp,
                    focalLength = focal,
                    software = sw,
                    notes = notes,
                    hasLocation = latLong != null
                )
            } ?: MediaExifDetails("-", "Unknown", "-", "-", "-", "NexCam", "-", false)
        } catch (_: Exception) {
            MediaExifDetails("-", "Unavailable", "-", "-", "-", "NexCam", "Unable to parse EXIF", false)
        }
    }

    suspend fun findSimilarImageGroups(items: List<GalleryMediaItem>): List<List<GalleryMediaItem>> =
        withContext(Dispatchers.Default) {
            val photos = items.filter { !it.isVideo && !it.isTrashed }.take(30)
            val hashes = photos.mapNotNull { item ->
                val bmp = loadBitmapFromUri(item.uri, maxDimension = 64) ?: return@mapNotNull null
                item to computeAverageHash(bmp)
            }
            val visited = mutableSetOf<String>()
            val groups = mutableListOf<List<GalleryMediaItem>>()
            for (i in hashes.indices) {
                val (itemA, hashA) = hashes[i]
                if (itemA.uri in visited) continue
                val group = mutableListOf(itemA)
                for (j in i + 1 until hashes.size) {
                    val (itemB, hashB) = hashes[j]
                    if (itemB.uri !in visited && java.lang.Long.bitCount(hashA xor hashB) <= 7) {
                        group += itemB
                        visited += itemB.uri
                    }
                }
                if (group.size > 1) {
                    visited += itemA.uri
                    groups += group
                }
            }
            groups
        }

    private fun computeAverageHash(bitmap: Bitmap): Long {
        val small = Bitmap.createScaledBitmap(bitmap, 8, 8, true)
        val pixels = IntArray(64)
        small.getPixels(pixels, 0, 8, 0, 0, 8, 8)
        val lumas = pixels.map { c ->
            (((c ushr 16) and 0xFF) * 77 + ((c ushr 8) and 0xFF) * 150 + (c and 0xFF) * 29) shr 8
        }
        val avg = lumas.average()
        var hash = 0L
        lumas.forEachIndexed { idx, l ->
            if (l >= avg) hash = hash or (1L shl idx)
        }
        return hash
    }

    /** Encrypts the ORIGINAL file bytes (full quality, EXIF intact) into the private vault. */
    suspend fun lockIntoPrivateVault(uriString: String): Boolean = withContext(Dispatchers.IO) {
        try {
            val original = context.contentResolver.openInputStream(Uri.parse(uriString))?.use { it.readBytes() }
                ?: return@withContext false
            if (original.isEmpty()) return@withContext false
            val encrypted = NexKeystoreSecurity.encryptBytes(original)
            val outFile = File(vaultDir, "VAULT_${System.currentTimeMillis()}.nxc")
            outFile.writeBytes(encrypted)
            true
        } catch (_: Exception) {
            false
        } catch (_: OutOfMemoryError) {
            false
        }
    }

    /** Decrypts a vault item back into the public gallery (DCIM/NexCam) and removes it from the vault. */
    suspend fun exportVaultEntry(fileName: String): Uri? = withContext(Dispatchers.IO) {
        try {
            val file = File(vaultDir, fileName)
            if (!file.exists()) return@withContext null
            val plain = NexKeystoreSecurity.decryptBytes(file.readBytes())
            if (plain.isEmpty()) return@withContext null
            val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, "NEX_RESTORED_$timestamp.jpg")
                put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Images.Media.RELATIVE_PATH, "DCIM/NexCam")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return@withContext null
            try {
                resolver.openOutputStream(uri)?.use { it.write(plain) } ?: throw IllegalStateException("No stream")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    values.clear()
                    values.put(MediaStore.Images.Media.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                }
                file.delete()
                uri
            } catch (_: Exception) {
                runCatching { resolver.delete(uri, null, null) }
                null
            }
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Permanently deletes a trashed item. App-created MediaStore items are deleted outright; items
     * the app does not own (picker imports) are only forgotten, because Android requires a system
     * consent dialog to delete another app's files.
     */
    suspend fun deleteMediaPermanently(uriString: String): Boolean = withContext(Dispatchers.IO) {
        val deleted = runCatching { context.contentResolver.delete(Uri.parse(uriString), null, null) > 0 }
            .getOrDefault(false)
        runCatching { dao.deleteImportedMedia(uriString) }
        deleted
    }

    /** Builds a share intent for the original file (full quality, works for photos and videos). */
    fun createShareIntentForUri(uriString: String, mimeType: String): Intent =
        Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, Uri.parse(uriString))
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }

    suspend fun listVaultEntries(): List<VaultMediaEntry> = withContext(Dispatchers.IO) {
        runCatching {
            vaultDir.listFiles()?.filter { it.extension == "nxc" }?.sortedByDescending { it.lastModified() }?.map {
                VaultMediaEntry(it.name, it.length(), it.lastModified())
            }.orEmpty()
        }.getOrDefault(emptyList())
    }

    suspend fun decryptVaultBitmap(fileName: String): Bitmap? = withContext(Dispatchers.IO) {
        try {
            val file = File(vaultDir, fileName)
            if (!file.exists()) return@withContext null
            val plain = NexKeystoreSecurity.decryptBytes(file.readBytes())
            if (plain.isEmpty()) return@withContext null
            // Bounded decode: vault items are now full resolution and must not blow the heap.
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(plain, 0, plain.size, bounds)
            var sample = 1
            while (bounds.outWidth / sample > 2048 || bounds.outHeight / sample > 2048) sample *= 2
            val orientation = runCatching {
                ExifInterface(plain.inputStream()).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
            }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
            val bmp = BitmapFactory.decodeByteArray(plain, 0, plain.size, BitmapFactory.Options().apply { inSampleSize = sample })
                ?: return@withContext null
            applyExifOrientation(bmp, orientation)
        } catch (_: Exception) {
            null
        } catch (_: OutOfMemoryError) {
            null
        }
    }

    suspend fun deleteVaultEntry(fileName: String): Boolean = withContext(Dispatchers.IO) {
        runCatching { File(vaultDir, fileName).delete() }.getOrDefault(false)
    }

    suspend fun importFromPhotoPicker(uri: Uri) {
        val name = "NEX_IMP_${System.currentTimeMillis()}.jpg"
        val mime = runCatching { context.contentResolver.getType(uri) }.getOrNull() ?: "image/jpeg"
        try {
            context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } catch (_: Exception) {
        }
        dao.upsertImportedMedia(
            ImportedMediaEntity(
                uriString = uri.toString(),
                displayName = name,
                mimeType = mime,
                isTrashed = false,
                addedAtMs = System.currentTimeMillis()
            )
        )
    }

    suspend fun createShareIntent(bitmap: Bitmap): Intent? = withContext(Dispatchers.IO) {
        // Drop share copies older than an hour so the cache does not grow without bound.
        context.cacheDir.listFiles { f -> f.name.startsWith("nexcam_share_") }?.forEach {
            if (System.currentTimeMillis() - it.lastModified() > 3_600_000L) it.delete()
        }
        val shareFile = File(context.cacheDir, "nexcam_share_${System.currentTimeMillis()}.jpg")
        shareFile.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 95, it) }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", shareFile)
        Intent(Intent.ACTION_SEND).apply {
            type = "image/jpeg"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }
}
