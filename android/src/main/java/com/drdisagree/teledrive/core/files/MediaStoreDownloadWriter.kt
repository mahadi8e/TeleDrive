package com.drdisagree.teledrive.core.files

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.MediaStore
import androidx.annotation.RequiresApi
import com.drdisagree.teledrive.core.common.SafeLog
import java.io.File
import java.io.OutputStream

/**
 * Downloads/TeleDrive survives uninstall and gets indexed; MediaStore owns the entry from Android
 * 10, older releases write directly.
 */
class MediaStoreDownloadWriter(
    private val context: Context
) : DownloadWriter {

    /**
     * [folderPath] mirrors the drive folder, so downloading a folder recreates its tree; null when
     * the copy could not be written.
     */
    override fun write(
        fileName: String,
        mimeType: String,
        folderPath: String?,
        body: (OutputStream) -> Unit
    ): String? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            writeThroughMediaStore(fileName, mimeType, folderPath, body)
        } else {
            writeDirectly(fileName, folderPath, body)
        }

    override fun downloadRoot(): File = directoryFor(null)

    override fun restoreOriginalMetadata(path: String, mimeType: String, modifiedAt: Long) {
        runCatching {
            val actualPath = if (path.startsWith("content://")) {
                context.contentResolver.query(
                    Uri.parse(path), arrayOf(MediaStore.MediaColumns.DATA), null, null, null
                )?.use { if (it.moveToFirst()) it.getString(0) else null }
            } else path
            val file = actualPath?.let(::File)?.takeIf { it.isFile } ?: return@runCatching
            if (modifiedAt > 0L && !file.setLastModified(modifiedAt)) {
                SafeLog.w(TAG, "Original modification time could not be restored")
            }
            if (MimeTypes.isImage(mimeType) || MimeTypes.isVideo(mimeType) || MimeTypes.isAudio(mimeType)) {
                // Android indexes Date Taken from the original image/video bytes; no EXIF rewrite.
                MediaScannerConnection.scanFile(
                    context, arrayOf(file.absolutePath), arrayOf(mimeType), null
                )
            }
        }.onFailure { SafeLog.w(TAG, "Original download metadata could not be restored", it) }
    }

    override fun openPartial(
        fileName: String,
        mimeType: String,
        folderPath: String?,
        token: String?
    ): PartialDownload? = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStorePartialDownload.open(
                context.contentResolver,
                fileName,
                mimeType,
                relativePath(folderPath),
                token
            )
        } else {
            FilePartialDownload.open(directoryFor(folderPath), fileName, token)
        }
    }.onFailure { SafeLog.w(TAG, "Could not open a partial download", it) }.getOrNull()

    override fun freeBytes(folderPath: String?): Long? = runCatching {
        StatFs(Environment.getExternalStorageDirectory().path).availableBytes
    }.getOrNull()

    override fun findCopy(
        fileName: String,
        folderPath: String?,
        sizeBytes: Long,
        contentHash: String
    ): String? = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            findThroughMediaStore(fileName, folderPath, sizeBytes, contentHash)
        } else {
            FileCopyFinder.find(directoryFor(folderPath), fileName, sizeBytes, contentHash)
        }
    }.onFailure { SafeLog.w(TAG, "Could not look for an existing copy", it) }.getOrNull()

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun findThroughMediaStore(
        fileName: String,
        folderPath: String?,
        sizeBytes: Long,
        contentHash: String
    ): String? {
        val collection = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val path = relativePath(folderPath)
        val names = setOf(fileName, FileNameUtils.sanitize(fileName))
        val resolver = context.contentResolver
        val candidates = resolver.query(
            collection,
            arrayOf(
                MediaStore.MediaColumns._ID,
                MediaStore.MediaColumns.DISPLAY_NAME,
                MediaStore.MediaColumns.DATA
            ),
            "${MediaStore.MediaColumns.RELATIVE_PATH} IN (?, ?) AND ${MediaStore.MediaColumns.SIZE} = ?",
            arrayOf(path, "$path/", sizeBytes.toString()),
            null
        )?.use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    val name = cursor.getString(1) ?: continue
                    if (names.none { FileNameUtils.isCopyOf(name, it) }) continue
                    val uri = ContentUris.withAppendedId(collection, cursor.getLong(0))
                    add(Triple(name, uri, cursor.getString(2) ?: uri.toString()))
                }
            }
        }.orEmpty()
        return candidates
            .sortedBy { it.first.length }
            .firstOrNull { (_, uri, _) ->
                resolver.openInputStream(uri)?.let(Hashing::sha256) == contentHash
            }
            ?.third
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun writeThroughMediaStore(
        fileName: String,
        mimeType: String,
        folderPath: String?,
        body: (OutputStream) -> Unit
    ): String? {
        val collection = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
            put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
            put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath(folderPath))
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }

        val resolver = context.contentResolver
        val uri = runCatching { resolver.insert(collection, values) }
            .onFailure { SafeLog.w("DownloadStoreInsertFailed", "Could not create download", it) }
            .getOrNull() ?: return null

        val written = runCatching {
            resolver.openOutputStream(uri)?.use(body) ?: error("No output stream")
        }.onFailure { SafeLog.w("DownloadStoreWriteFailed", "Could not write download", it) }.isSuccess

        if (!written) {
            runCatching { resolver.delete(uri, null, null) }
            return null
        }

        val published = runCatching {
            resolver.update(
                uri,
                ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) },
                null,
                null
            ) > 0
        }.onFailure { SafeLog.w("DownloadStorePublishFailed", "Could not publish download", it) }.getOrDefault(false)
        if (!published) {
            SafeLog.w("DownloadStorePublishFailed", "Pending download could not be made visible")
            runCatching { resolver.delete(uri, null, null) }
            return null
        }

        return resolver.query(
            uri,
            arrayOf(MediaStore.MediaColumns.DATA),
            null,
            null,
            null
        )?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        } ?: uri.toString()
    }

    private fun writeDirectly(
        fileName: String,
        folderPath: String?,
        body: (OutputStream) -> Unit
    ): String? {
        val directory = directoryFor(folderPath)
        if (!directory.exists() && !directory.mkdirs()) return null

        val existingNames = directory.list()?.toSet().orEmpty()
        val target = File(directory, FileNameUtils.uniqueName(fileName) { it in existingNames })
        return runCatching {
            target.outputStream().buffered().use(body)
            target.absolutePath
        }.getOrElse {
            SafeLog.w(TAG, "Download write failed", it)
            target.delete()
            null
        }
    }

    private fun directoryFor(folderPath: String?): File {
        val root = File(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
            FOLDER_NAME
        )
        return folderPath?.takeIf { it.isNotBlank() }?.let { File(root, it) } ?: root
    }

    private fun relativePath(folderPath: String?): String {
        val suffix = folderPath?.trim('/')?.takeIf { it.isNotBlank() } ?: return RELATIVE_PATH
        return "$RELATIVE_PATH/$suffix"
    }

    private companion object {
        const val TAG = "DownloadWriter"
        const val FOLDER_NAME = "TeleDrive"
        val RELATIVE_PATH = "${Environment.DIRECTORY_DOWNLOADS}/$FOLDER_NAME"
    }
}
