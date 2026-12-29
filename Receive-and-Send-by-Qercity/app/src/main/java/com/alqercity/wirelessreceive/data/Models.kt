package com.alqercity.wirelessreceive.data

const val DEFAULT_ACCENT_COLOR: Int = 0xFFFFD400.toInt()
const val DEFAULT_SERVER_PORT: Int = 8080
const val MDNS_HOSTNAME: String = "receive.local"

enum class ThemeMode(val key: String) {
    LIGHT("light"),
    DARK("dark"),
    SYSTEM("system");

    companion object {
        fun fromKey(key: String?): ThemeMode = entries.firstOrNull { it.key == key } ?: SYSTEM
    }
}

data class AppPreferences(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val accentColorArgb: Int = DEFAULT_ACCENT_COLOR,
    val customFolderUri: String? = null,
    val customFolderLabel: String? = null,
    val askBeforeAccepting: Boolean = false
)

enum class TransferDirection {
    RECEIVE,
    SEND
}

enum class TransferStatus {
    WAITING_APPROVAL,
    UPLOADING,
    COMPLETED,
    CANCELED,
    FAILED
}

data class ActiveTransfer(
    val id: String,
    val fileName: String,
    val bytesReceived: Long,
    val totalBytes: Long,
    val speedBytesPerSec: Long,
    val status: TransferStatus,
    val errorMessage: String? = null,
    val startedAtMs: Long = System.currentTimeMillis(),
    val direction: TransferDirection = TransferDirection.RECEIVE
)

data class BatchApprovalRequest(
    val batchId: String,
    val senderLabel: String,
    val senderIp: String,
    val fileCount: Int,
    val totalBytes: Long,
    val createdAtMs: Long = System.currentTimeMillis()
)

enum class BatchApprovalDecision {
    PENDING,
    APPROVED,
    DECLINED
}

data class ServerUiState(
    val isRunning: Boolean = false,
    val localIp: String? = null,
    val hostnameUrl: String = "http://$MDNS_HOSTNAME:$DEFAULT_SERVER_PORT",
    val ipUrl: String? = null,
    val pin: String = "",
    val lockoutRemainingMs: Long = 0L,
    val mdnsActive: Boolean = false,
    val activeTransfers: List<ActiveTransfer> = emptyList(),
    val pendingApproval: BatchApprovalRequest? = null,
    val serverError: String? = null
) {
    val hasActiveUploads: Boolean
        get() = activeTransfers.any { it.status == TransferStatus.UPLOADING }
}
