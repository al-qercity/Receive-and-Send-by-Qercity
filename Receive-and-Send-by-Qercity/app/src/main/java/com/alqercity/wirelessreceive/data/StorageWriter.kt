package com.alqercity.wirelessreceive.data

import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.DocumentsContract
import android.provider.MediaStore
import androidx.annotation.RequiresApi
import androidx.documentfile.provider.DocumentFile
import com.alqercity.wirelessreceive.security.FilenameSanitizer
import com.alqercity.wirelessreceive.util.Formatters
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.OutputStream

data class SavedFileInfo(
    val displayName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val contentUri: String,
    val destinationLabel: String
)

sealed interface OpenTargetResult {
    data class Opened(val target: WriteTarget) : OpenTargetResult
    data class InsufficientSpace(val availableBytes: Long, val requiredBytes: Long) : OpenTargetResult
    data class Error(val message: String) : OpenTargetResult
}

interface WriteTarget {
    val finalFileName: String
    val destinationLabel: String
    val outputStream: OutputStream
    fun commit(totalBytesWritten: Long): SavedFileInfo
    fun abortAndDelete()
}

interface UploadStorage {
    fun availableBytes(): Long
    fun openWriteTarget(sanitizedName: String, mimeType: String, expectedBytes: Long): OpenTargetResult
}

class AndroidUploadStorage(
    private val context: Context,
    private val preferencesProvider: () -> AppPreferences
) : UploadStorage {

    override fun availableBytes(): Long {
        val prefs = preferencesProvider()
        val customUriStr = prefs.customFolderUri
        if (customUriStr != null) {
            safAvailableBytes(Uri.parse(customUriStr))?.let { return it }
        }
        return try {
            val dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            if (!dir.exists()) dir.mkdirs()
            val stat = StatFs(if (dir.exists()) dir.path else Environment.getDataDirectory().path)
            stat.availableBytes
        } catch (_: Exception) {
            try {
                StatFs(Environment.getDataDirectory().path).availableBytes
            } catch (_: Exception) {
                Long.MAX_VALUE
            }
        }
    }

    override fun openWriteTarget(
        sanitizedName: String,
        mimeType: String,
        expectedBytes: Long
    ): OpenTargetResult {
        val prefs = preferencesProvider()
        val avail = availableBytes()
        if (expectedBytes > 0L && avail != Long.MAX_VALUE && expectedBytes + SAFETY_BUFFER_BYTES > avail) {
            return OpenTargetResult.InsufficientSpace(availableBytes = avail, requiredBytes = expectedBytes)
        }

        val customUriStr = prefs.customFolderUri
        if (customUriStr != null) {
            val customLabel = prefs.customFolderLabel ?: "Custom folder"
            return openSafTarget(Uri.parse(customUriStr), customLabel, sanitizedName, mimeType)
        }

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            openMediaStoreTarget(sanitizedName, mimeType)
        } else {
            openLegacyDownloadsTarget(sanitizedName, mimeType)
        }
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun openMediaStoreTarget(sanitizedName: String, mimeType: String): OpenTargetResult {
        val resolver = context.contentResolver
        val relativePath = "${Environment.DIRECTORY_DOWNLOADS}/$APP_FOLDER_NAME/"
        val existingNames = queryExistingMediaStoreNames(resolver, relativePath)
        val uniqueName = FilenameSanitizer.uniqueName(sanitizedName) { it in existingNames }

        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, uniqueName)
            put(MediaStore.Downloads.MIME_TYPE, mimeType)
            put(MediaStore.Downloads.RELATIVE_PATH, relativePath)
            put(MediaStore.Downloads.IS_PENDING, 1)
        }

        val uri = try {
            resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
        } catch (_: Exception) {
            null
        } ?: return OpenTargetResult.Error("Could not create the file in Downloads / $APP_FOLDER_NAME.")

        val stream = try {
            resolver.openOutputStream(uri, "w")
        } catch (_: Exception) {
            try { resolver.delete(uri, null, null) } catch (_: Exception) {}
            null
        } ?: run {
            try { resolver.delete(uri, null, null) } catch (_: Exception) {}
            return OpenTargetResult.Error("Could not open storage to save the file.")
        }

        val target = object : WriteTarget {
            override val finalFileName: String = uniqueName
            override val destinationLabel: String = "Downloads / $APP_FOLDER_NAME"
            override val outputStream: OutputStream = stream

            override fun commit(totalBytesWritten: Long): SavedFileInfo {
                try { outputStream.flush() } catch (_: Exception) {}
                try { outputStream.close() } catch (_: Exception) {}
                val finalizeValues = ContentValues().apply {
                    put(MediaStore.Downloads.IS_PENDING, 0)
                    put(MediaStore.Downloads.SIZE, totalBytesWritten)
                }
                resolver.update(uri, finalizeValues, null, null)
                return SavedFileInfo(
                    displayName = uniqueName,
                    mimeType = mimeType,
                    sizeBytes = totalBytesWritten,
                    contentUri = uri.toString(),
                    destinationLabel = destinationLabel
                )
            }

            override fun abortAndDelete() {
                try { outputStream.close() } catch (_: Exception) {}
                try { resolver.delete(uri, null, null) } catch (_: Exception) {}
            }
        }
        return OpenTargetResult.Opened(target)
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun queryExistingMediaStoreNames(resolver: ContentResolver, relativePath: String): Set<String> {
        val names = mutableSetOf<String>()
        val projection = arrayOf(MediaStore.Downloads.DISPLAY_NAME)
        val selection = "${MediaStore.Downloads.RELATIVE_PATH} = ? OR ${MediaStore.Downloads.RELATIVE_PATH} = ?"
        val trimmed = relativePath.trimEnd('/')
        val selectionArgs = arrayOf(relativePath, trimmed)
        try {
            resolver.query(
                MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                projection,
                selection,
                selectionArgs,
                null
            )?.use { cursor ->
                val idx = cursor.getColumnIndex(MediaStore.Downloads.DISPLAY_NAME)
                if (idx >= 0) {
                    while (cursor.moveToNext()) {
                        cursor.getString(idx)?.let { names.add(it) }
                    }
                }
            }
        } catch (_: Exception) {}
        return names
    }

    private fun openLegacyDownloadsTarget(sanitizedName: String, mimeType: String): OpenTargetResult {
        val downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        val destDir = File(downloadsDir, APP_FOLDER_NAME)
        if (!destDir.exists() && !destDir.mkdirs()) {
            return OpenTargetResult.Error(
                "Cannot write to Downloads / $APP_FOLDER_NAME. Grant storage permission or pick a folder in Settings."
            )
        }
        val baseCanonical = try {
            destDir.canonicalPath
        } catch (_: IOException) {
            return OpenTargetResult.Error("The save folder is not available.")
        }

        val uniqueName = FilenameSanitizer.uniqueName(sanitizedName) { candidate ->
            File(destDir, candidate).exists()
        }
        val targetFile = File(destDir, uniqueName)
        val targetCanonical = try {
            targetFile.canonicalPath
        } catch (_: IOException) {
            return OpenTargetResult.Error("Invalid destination file path.")
        }
        if (!targetCanonical.startsWith(baseCanonical + File.separator)) {
            return OpenTargetResult.Error("The file name tries to leave the save folder.")
        }

        val stream = try {
            FileOutputStream(targetFile)
        } catch (_: Exception) {
            return OpenTargetResult.Error(
                "Storage permission is required on older Android versions. Allow it or pick a folder in Settings."
            )
        }

        val target = object : WriteTarget {
            override val finalFileName: String = uniqueName
            override val destinationLabel: String = "Downloads / $APP_FOLDER_NAME"
            override val outputStream: OutputStream = stream

            override fun commit(totalBytesWritten: Long): SavedFileInfo {
                try { outputStream.flush() } catch (_: Exception) {}
                try { outputStream.close() } catch (_: Exception) {}
                MediaScannerConnection.scanFile(
                    context,
                    arrayOf(targetFile.absolutePath),
                    arrayOf(mimeType),
                    null
                )
                return SavedFileInfo(
                    displayName = uniqueName,
                    mimeType = mimeType,
                    sizeBytes = totalBytesWritten,
                    contentUri = Uri.fromFile(targetFile).toString(),
                    destinationLabel = destinationLabel
                )
            }

            override fun abortAndDelete() {
                try { outputStream.close() } catch (_: Exception) {}
                try { if (targetFile.exists()) targetFile.delete() } catch (_: Exception) {}
            }
        }
        return OpenTargetResult.Opened(target)
    }

    private fun openSafTarget(
        treeUri: Uri,
        label: String,
        sanitizedName: String,
        mimeType: String
    ): OpenTargetResult {
        val tree = DocumentFile.fromTreeUri(context, treeUri)
            ?: return OpenTargetResult.Error("The selected save folder is no longer available. Pick a folder in Settings.")
        if (!tree.canWrite()) {
            return OpenTargetResult.Error("Cannot write to \"$label\". Pick the folder again in Settings.")
        }

        val existingNames = tree.listFiles().mapNotNull { it.name }.toSet()
        val uniqueName = FilenameSanitizer.uniqueName(sanitizedName) { it in existingNames }

        val docFile = try {
            tree.createFile(mimeType, uniqueName)
        } catch (_: Exception) {
            null
        } ?: return OpenTargetResult.Error("Could not create \"$uniqueName\" in \"$label\".")

        val stream = try {
            context.contentResolver.openOutputStream(docFile.uri, "w")
        } catch (_: Exception) {
            try { docFile.delete() } catch (_: Exception) {}
            null
        } ?: run {
            try { docFile.delete() } catch (_: Exception) {}
            return OpenTargetResult.Error("Could not open \"$uniqueName\" for writing.")
        }

        val target = object : WriteTarget {
            override val finalFileName: String = docFile.name ?: uniqueName
            override val destinationLabel: String = label
            override val outputStream: OutputStream = stream

            override fun commit(totalBytesWritten: Long): SavedFileInfo {
                try { outputStream.flush() } catch (_: Exception) {}
                try { outputStream.close() } catch (_: Exception) {}
                return SavedFileInfo(
                    displayName = finalFileName,
                    mimeType = mimeType,
                    sizeBytes = totalBytesWritten,
                    contentUri = docFile.uri.toString(),
                    destinationLabel = destinationLabel
                )
            }

            override fun abortAndDelete() {
                try { outputStream.close() } catch (_: Exception) {}
                try { docFile.delete() } catch (_: Exception) {}
            }
        }
        return OpenTargetResult.Opened(target)
    }

    private fun safAvailableBytes(treeUri: Uri): Long? {
        return try {
            val docId = DocumentsContract.getTreeDocumentId(treeUri)
            val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
            val volume = docId.substringBefore(':', "")
            if (volume.equals("primary", ignoreCase = true)) {
                val stat = StatFs(Environment.getExternalStorageDirectory().path)
                return stat.availableBytes
            }
            // Attempt querying descriptor if supported by provider.
            context.contentResolver.openFileDescriptor(docUri, "r")?.use { pfd ->
                android.system.Os.fstatvfs(pfd.fileDescriptor).let { st ->
                    st.f_bavail * st.f_bsize
                }
            }
        } catch (_: Exception) {
            null
        }
    }

    companion object {
        const val APP_FOLDER_NAME = "Wireless Receive"
        const val SAFETY_BUFFER_BYTES = 16L * 1024L * 1024L // 16 MB safety margin
    }
}

/**
 * Simple directory-backed UploadStorage for unit tests and desktop verification.
 */
class DirectoryUploadStorage(
    private val directory: File,
    private val freeBytesProvider: () -> Long = { directory.usableSpace },
    private val safetyBufferBytes: Long = 0L
) : UploadStorage {

    override fun availableBytes(): Long = freeBytesProvider()

    override fun openWriteTarget(
        sanitizedName: String,
        mimeType: String,
        expectedBytes: Long
    ): OpenTargetResult {
        if (!directory.exists() && !directory.mkdirs()) {
            return OpenTargetResult.Error("Could not create destination folder.")
        }
        val avail = availableBytes()
        if (expectedBytes > 0L && expectedBytes + safetyBufferBytes > avail) {
            return OpenTargetResult.InsufficientSpace(availableBytes = avail, requiredBytes = expectedBytes)
        }
        val baseCanonical = directory.canonicalPath
        val uniqueName = FilenameSanitizer.uniqueName(sanitizedName) { candidate ->
            File(directory, candidate).exists()
        }
        val file = File(directory, uniqueName)
        if (!file.canonicalPath.startsWith(baseCanonical + File.separator)) {
            return OpenTargetResult.Error("The file name tries to leave the destination folder.")
        }
        val stream = FileOutputStream(file)
        val target = object : WriteTarget {
            override val finalFileName: String = uniqueName
            override val destinationLabel: String = directory.name
            override val outputStream: OutputStream = stream

            override fun commit(totalBytesWritten: Long): SavedFileInfo {
                try { outputStream.flush() } catch (_: Exception) {}
                try { outputStream.close() } catch (_: Exception) {}
                return SavedFileInfo(
                    displayName = uniqueName,
                    mimeType = mimeType.ifBlank { Formatters.guessMimeType(uniqueName) },
                    sizeBytes = totalBytesWritten,
                    contentUri = file.toURI().toString(),
                    destinationLabel = destinationLabel
                )
            }

            override fun abortAndDelete() {
                try { outputStream.close() } catch (_: Exception) {}
                if (file.exists()) file.delete()
            }
        }
        return OpenTargetResult.Opened(target)
    }
}
