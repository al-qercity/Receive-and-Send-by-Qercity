package com.alqercity.wirelessreceive.server

import com.alqercity.wirelessreceive.data.ActiveTransfer
import com.alqercity.wirelessreceive.data.BatchApprovalRequest
import com.alqercity.wirelessreceive.data.DEFAULT_SERVER_PORT
import com.alqercity.wirelessreceive.data.MDNS_HOSTNAME
import com.alqercity.wirelessreceive.data.ServerUiState
import com.alqercity.wirelessreceive.data.TransferStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Process-local reactive bridge between ReceivingService and MainViewModel.
 */
object TransferStateHolder {
    private val _state = MutableStateFlow(ServerUiState())
    val state: StateFlow<ServerUiState> = _state.asStateFlow()

    @Volatile
    var onCancelTransferRequested: ((String) -> Unit)? = null

    @Volatile
    var onBatchDecision: ((batchId: String, approved: Boolean) -> Unit)? = null

    @Volatile
    var onRegeneratePinRequested: (() -> Unit)? = null

    fun setRunning(
        running: Boolean,
        localIp: String?,
        pin: String,
        port: Int = DEFAULT_SERVER_PORT,
        error: String? = null
    ) {
        _state.update {
            it.copy(
                isRunning = running,
                localIp = localIp,
                hostnameUrl = "http://$MDNS_HOSTNAME:$port",
                ipUrl = localIp?.let { ip -> "http://$ip:$port" },
                pin = pin,
                serverError = error,
                pendingApproval = if (running) it.pendingApproval else null,
                mdnsActive = if (running) it.mdnsActive else false
            )
        }
    }

    fun updateNetworkInfo(localIp: String?, port: Int = DEFAULT_SERVER_PORT) {
        _state.update {
            it.copy(
                localIp = localIp,
                hostnameUrl = "http://$MDNS_HOSTNAME:$port",
                ipUrl = localIp?.let { ip -> "http://$ip:$port" }
            )
        }
    }

    fun setMdnsActive(active: Boolean) {
        _state.update { it.copy(mdnsActive = active) }
    }

    fun setPin(pin: String) {
        _state.update { it.copy(pin = pin, lockoutRemainingMs = 0L) }
    }

    fun setLockoutRemainingMs(ms: Long) {
        _state.update { it.copy(lockoutRemainingMs = ms.coerceAtLeast(0L)) }
    }

    fun setPendingApproval(request: BatchApprovalRequest?) {
        _state.update { it.copy(pendingApproval = request) }
    }

    fun upsertTransfer(transfer: ActiveTransfer) {
        _state.update { current ->
            val updated = current.activeTransfers.toMutableList()
            val idx = updated.indexOfFirst { it.id == transfer.id }
            if (idx >= 0) {
                updated[idx] = transfer
            } else {
                updated.add(0, transfer)
            }
            // Keep list bounded cleanly while retaining all active uploads.
            val active = updated.filter {
                it.status == TransferStatus.UPLOADING || it.status == TransferStatus.WAITING_APPROVAL
            }
            val finished = updated.filter {
                it.status != TransferStatus.UPLOADING && it.status != TransferStatus.WAITING_APPROVAL
            }.take(12)
            current.copy(activeTransfers = active + finished)
        }
    }

    fun clearFinishedTransfers() {
        _state.update { current ->
            current.copy(
                activeTransfers = current.activeTransfers.filter {
                    it.status == TransferStatus.UPLOADING || it.status == TransferStatus.WAITING_APPROVAL
                }
            )
        }
    }

    fun setError(message: String?) {
        _state.update { it.copy(serverError = message) }
    }
}
