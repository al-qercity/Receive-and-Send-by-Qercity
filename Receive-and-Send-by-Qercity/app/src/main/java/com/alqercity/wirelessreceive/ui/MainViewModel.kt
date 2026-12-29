package com.alqercity.wirelessreceive.ui

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.documentfile.provider.DocumentFile
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.alqercity.wirelessreceive.WirelessReceiveApp
import com.alqercity.wirelessreceive.data.AppPreferences
import com.alqercity.wirelessreceive.data.FileActions
import com.alqercity.wirelessreceive.data.OutgoingFileEntity
import com.alqercity.wirelessreceive.data.ReceivedFileEntity
import com.alqercity.wirelessreceive.data.ServerUiState
import com.alqercity.wirelessreceive.data.ThemeMode
import com.alqercity.wirelessreceive.data.TrustedBrowserEntity
import com.alqercity.wirelessreceive.server.ReceivingService
import com.alqercity.wirelessreceive.server.TransferStateHolder
import com.alqercity.wirelessreceive.util.Formatters
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val container = (application as WirelessReceiveApp).container

    val serverState: StateFlow<ServerUiState> = TransferStateHolder.state

    val preferences: StateFlow<AppPreferences> = container.preferencesRepository.preferencesFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = container.currentPreferences
        )

    val receivedFiles: StateFlow<List<ReceivedFileEntity>> = container.database.receivedFileDao()
        .observeAll()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val outgoingFiles: StateFlow<List<OutgoingFileEntity>> = container.database.outgoingFileDao()
        .observeAll()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val trustedBrowsers: StateFlow<List<TrustedBrowserEntity>> = container.database.trustedBrowserDao()
        .observeAll()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    fun toggleReceiving() {
        val ctx = getApplication<Application>()
        if (serverState.value.isRunning) {
            ReceivingService.stop(ctx)
        } else {
            ReceivingService.start(ctx)
        }
    }

    fun regeneratePin() {
        val callback = TransferStateHolder.onRegeneratePinRequested
        if (callback != null) {
            callback()
        } else {
            val newPin = container.pinAuthManager.regeneratePin()
            TransferStateHolder.setPin(newPin)
        }
        _messages.tryEmit("New PIN ready")
    }

    fun cancelTransfer(transferId: String) {
        TransferStateHolder.onCancelTransferRequested?.invoke(transferId)
    }

    fun clearFinishedTransfers() {
        TransferStateHolder.clearFinishedTransfers()
    }

    fun respondToBatchApproval(batchId: String, approved: Boolean) {
        TransferStateHolder.onBatchDecision?.invoke(batchId, approved)
        TransferStateHolder.setPendingApproval(null)
    }

    fun openFile(file: ReceivedFileEntity) {
        val error = FileActions.openFile(getApplication(), file)
        if (error != null) _messages.tryEmit(error)
    }

    fun shareFile(file: ReceivedFileEntity) {
        val error = FileActions.shareFile(getApplication(), file)
        if (error != null) _messages.tryEmit(error)
    }

    fun deleteFile(file: ReceivedFileEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            FileActions.deletePhysicalFile(getApplication(), file.contentUri)
            container.database.receivedFileDao().deleteById(file.id)
            _messages.tryEmit("File removed")
        }
    }

    fun addOutgoingFiles(uris: List<Uri>) {
        if (uris.isEmpty()) return
        val ctx = getApplication<Application>()
        viewModelScope.launch(Dispatchers.IO) {
            var addedCount = 0
            for (uri in uris) {
                try {
                    ctx.contentResolver.takePersistableUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                } catch (_: SecurityException) {
                    // Some providers grant session read access without persistable flags.
                }

                var displayName = "shared_file"
                var sizeBytes = 0L
                try {
                    ctx.contentResolver.query(
                        uri,
                        arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                        null,
                        null,
                        null
                    )?.use { cursor ->
                        if (cursor.moveToFirst()) {
                            val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                            val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                            if (nameIdx >= 0 && !cursor.isNull(nameIdx)) {
                                displayName = cursor.getString(nameIdx)
                            }
                            if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                                sizeBytes = cursor.getLong(sizeIdx)
                            }
                        }
                    }
                } catch (_: Exception) {}

                if (displayName == "shared_file") {
                    DocumentFile.fromSingleUri(ctx, uri)?.name?.let { displayName = it }
                }
                if (sizeBytes <= 0L) {
                    DocumentFile.fromSingleUri(ctx, uri)?.length()?.let { if (it > 0L) sizeBytes = it }
                }

                val mimeType = ctx.contentResolver.getType(uri)
                    ?.takeIf { it.isNotBlank() }
                    ?: Formatters.guessMimeType(displayName)

                container.database.outgoingFileDao().insert(
                    OutgoingFileEntity(
                        shareId = UUID.randomUUID().toString(),
                        displayName = displayName,
                        mimeType = mimeType,
                        sizeBytes = sizeBytes,
                        contentUri = uri.toString(),
                        addedAtMs = System.currentTimeMillis()
                    )
                )
                addedCount++
            }
            if (addedCount > 0) {
                _messages.tryEmit("Added $addedCount file(s) to send")
            }
        }
    }

    fun removeOutgoingFile(file: OutgoingFileEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            container.database.outgoingFileDao().deleteById(file.id)
            _messages.tryEmit("Removed from outgoing list")
        }
    }

    fun clearOutgoingFiles() {
        viewModelScope.launch(Dispatchers.IO) {
            container.database.outgoingFileDao().deleteAll()
            _messages.tryEmit("Cleared outgoing files")
        }
    }

    fun removeTrustedBrowser(browser: TrustedBrowserEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            container.database.trustedBrowserDao().deleteById(browser.id)
            _messages.tryEmit("Browser access removed")
        }
    }

    fun removeAllTrustedBrowsers() {
        viewModelScope.launch(Dispatchers.IO) {
            container.database.trustedBrowserDao().deleteAll()
            _messages.tryEmit("All trusted browsers removed")
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { container.preferencesRepository.setThemeMode(mode) }
    }

    fun setAccentColor(argb: Int) {
        viewModelScope.launch { container.preferencesRepository.setAccentColor(argb) }
    }

    fun setAskBeforeAccepting(enabled: Boolean) {
        viewModelScope.launch { container.preferencesRepository.setAskBeforeAccepting(enabled) }
    }

    fun setCustomFolderUri(uri: Uri) {
        val ctx = getApplication<Application>()
        try {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            ctx.contentResolver.takePersistableUriPermission(uri, flags)
        } catch (_: SecurityException) {
            _messages.tryEmit("Could not keep access to that folder. Please try picking it again.")
            return
        }
        val docName = DocumentFile.fromTreeUri(ctx, uri)?.name ?: "Custom folder"
        viewModelScope.launch {
            container.preferencesRepository.setCustomFolder(uri.toString(), docName)
            _messages.tryEmit("Saving to $docName")
        }
    }

    fun resetToDefaultFolder() {
        viewModelScope.launch {
            container.preferencesRepository.setCustomFolder(null, null)
            _messages.tryEmit("Saving to Downloads / Wireless Receive")
        }
    }

    fun emitMessage(msg: String) {
        _messages.tryEmit(msg)
    }
}
