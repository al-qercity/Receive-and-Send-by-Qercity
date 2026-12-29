package com.alqercity.wirelessreceive.data

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.core.content.FileProvider
import androidx.documentfile.provider.DocumentFile
import java.io.File

object FileActions {

    fun openFile(context: Context, file: ReceivedFileEntity): String? {
        val uri = shareableUri(context, file.contentUri)
            ?: return "That file was moved or deleted outside the app."
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, file.mimeType.ifBlank { "*/*" })
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(intent)
            null
        } catch (_: ActivityNotFoundException) {
            "No app on this phone can open that file type."
        } catch (_: Exception) {
            "That file could not be opened."
        }
    }

    fun shareFile(context: Context, file: ReceivedFileEntity): String? {
        val uri = shareableUri(context, file.contentUri)
            ?: return "That file was moved or deleted outside the app."
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = file.mimeType.ifBlank { "*/*" }
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, file.displayName).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(chooser)
            null
        } catch (_: Exception) {
            "Could not share that file."
        }
    }

    fun deletePhysicalFile(context: Context, contentUriString: String): Boolean {
        val uri = Uri.parse(contentUriString)
        return try {
            when (uri.scheme) {
                "file" -> {
                    val path = uri.path ?: return true
                    val f = File(path)
                    !f.exists() || f.delete()
                }
                "content" -> {
                    if (DocumentsContract.isDocumentUri(context, uri)) {
                        DocumentFile.fromSingleUri(context, uri)?.delete() ?: false
                    } else {
                        context.contentResolver.delete(uri, null, null) > 0
                    }
                }
                else -> false
            }
        } catch (_: Exception) {
            false
        }
    }

    private fun shareableUri(context: Context, rawUri: String): Uri? {
        val uri = Uri.parse(rawUri)
        if (uri.scheme == "file") {
            val file = uri.path?.let { File(it) } ?: return null
            if (!file.exists()) return null
            return try {
                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            } catch (_: Exception) {
                null
            }
        }
        return uri
    }
}
