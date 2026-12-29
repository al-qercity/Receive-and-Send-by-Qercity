package com.alqercity.wirelessreceive.server

import com.alqercity.wirelessreceive.data.ActiveTransfer
import com.alqercity.wirelessreceive.data.AppPreferences
import com.alqercity.wirelessreceive.data.BatchApprovalDecision
import com.alqercity.wirelessreceive.data.BatchApprovalRequest
import com.alqercity.wirelessreceive.data.DEFAULT_SERVER_PORT
import com.alqercity.wirelessreceive.data.OpenTargetResult
import com.alqercity.wirelessreceive.data.SavedFileInfo
import com.alqercity.wirelessreceive.data.TransferDirection
import com.alqercity.wirelessreceive.data.TransferStatus
import com.alqercity.wirelessreceive.data.TrustedBrowserEntity
import com.alqercity.wirelessreceive.data.UploadStorage
import com.alqercity.wirelessreceive.security.FilenameSanitizer
import com.alqercity.wirelessreceive.security.FilenameValidationResult
import com.alqercity.wirelessreceive.security.PinAuthManager
import com.alqercity.wirelessreceive.security.PinCheckResult
import com.alqercity.wirelessreceive.util.Formatters
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

data class OutgoingFileDescriptor(
    val shareId: String,
    val displayName: String,
    val mimeType: String,
    val sizeBytes: Long
)

data class OutgoingDownloadStream(
    val descriptor: OutgoingFileDescriptor,
    val inputStream: InputStream
)

interface OutgoingFileStore {
    suspend fun listFiles(): List<OutgoingFileDescriptor>
    suspend fun openForDownload(shareId: String): OutgoingDownloadStream?
}

object EmptyOutgoingFileStore : OutgoingFileStore {
    override suspend fun listFiles(): List<OutgoingFileDescriptor> = emptyList()
    override suspend fun openForDownload(shareId: String): OutgoingDownloadStream? = null
}

interface TrustedBrowserStore {
    suspend fun isTokenHashTrusted(tokenHash: String, clientIp: String): Boolean
    suspend fun addTrustedBrowser(tokenHash: String, browserLabel: String, clientIp: String)
}

interface UploadCallbacks {
    fun onFileSaved(savedFile: SavedFileInfo) {}
    fun onTransferUpdated(transfer: ActiveTransfer) {}
    fun onActiveTransferCountChanged(count: Int) {}
    fun onLockoutChanged(maxRemainingMs: Long) {}
    fun onBatchApprovalRequested(request: BatchApprovalRequest?) {}
}

/**
 * Pure-Kotlin HTTP/1.1 streaming upload server.
 * Handles raw XMLHttpRequest bodies with URL-encoded filenames (no multipart parsing)
 * and streams in fixed 64 KB chunks with Long byte counters so files over 4 GB work cleanly.
 */
class HttpUploadServer(
    private val port: Int = DEFAULT_SERVER_PORT,
    private val pinAuthManager: PinAuthManager,
    private val trustedStore: TrustedBrowserStore,
    private val storage: UploadStorage,
    private val preferencesProvider: () -> AppPreferences,
    private val callbacks: UploadCallbacks = object : UploadCallbacks {},
    private val bindAddress: InetAddress? = null,
    private val outgoingStore: OutgoingFileStore = EmptyOutgoingFileStore
) {
    private val running = AtomicBoolean(false)
    private val activeUploadCount = AtomicInteger(0)
    private val executor = Executors.newCachedThreadPool { r ->
        Thread(r, "http-upload-worker").apply { isDaemon = true }
    }
    private val activeCancelFlags = ConcurrentHashMap<String, AtomicBoolean>()
    private val activeSockets = ConcurrentHashMap<String, Socket>()
    private val batchDecisions = ConcurrentHashMap<String, BatchApprovalDecision>()
    private val batchRequests = ConcurrentHashMap<String, BatchApprovalRequest>()

    @Volatile
    private var serverSocket: ServerSocket? = null
    private var acceptThread: Thread? = null

    val boundPort: Int
        get() = serverSocket?.localPort ?: port

    fun start() {
        if (!running.compareAndSet(false, true)) return
        val ss = ServerSocket(port, 50, bindAddress)
        ss.reuseAddress = true
        serverSocket = ss
        acceptThread = Thread({
            while (running.get()) {
                try {
                    val client = ss.accept()
                    client.tcpNoDelay = true
                    client.soTimeout = SOCKET_TIMEOUT_MS
                    executor.execute { handleClient(client) }
                } catch (_: SocketException) {
                    if (!running.get()) break
                } catch (_: IOException) {
                    if (!running.get()) break
                }
            }
        }, "http-upload-accept").apply {
            isDaemon = true
            start()
        }
    }

    fun stop() {
        if (!running.compareAndSet(true, false)) return
        // Abort all in-flight transfers so partial files get cleaned up immediately.
        activeCancelFlags.values.forEach { it.set(true) }
        activeSockets.values.forEach { try { it.close() } catch (_: Exception) {} }
        activeSockets.clear()
        batchDecisions.clear()
        batchRequests.clear()
        callbacks.onBatchApprovalRequested(null)
        try { serverSocket?.close() } catch (_: Exception) {}
        serverSocket = null
        acceptThread?.interrupt()
        acceptThread = null
        executor.shutdownNow()
    }

    fun cancelTransfer(transferId: String) {
        activeCancelFlags[transferId]?.set(true)
        activeSockets[transferId]?.let { sock ->
            try { sock.close() } catch (_: Exception) {}
        }
    }

    fun resolveBatchApproval(batchId: String, approved: Boolean) {
        batchDecisions[batchId] = if (approved) {
            BatchApprovalDecision.APPROVED
        } else {
            BatchApprovalDecision.DECLINED
        }
        batchRequests.remove(batchId)
        val nextPending = batchRequests.values.minByOrNull { it.createdAtMs }
        callbacks.onBatchApprovalRequested(nextPending)
    }

    private fun handleClient(socket: Socket) {
        try {
            socket.use { sock ->
                val input = BufferedInputStream(sock.getInputStream(), BUFFER_SIZE)
                val output = sock.getOutputStream()
                val header = readHttpRequestHeader(input) ?: return
                val clientIp = sock.inetAddress?.hostAddress ?: "unknown"

                val path = header.target.substringBefore('?')
                val query = parseQueryParams(header.target.substringAfter('?', ""))
                val userAgent = header.headers["user-agent"]
                val browserLabel = Formatters.friendlyBrowserLabel(userAgent)
                val cookies = parseCookies(header.headers["cookie"])
                val sessionToken = cookies[COOKIE_NAME]
                val isTrusted = isRequestTrusted(sessionToken, clientIp)

                when {
                    header.method == "GET" && (path == "/" || path == "/index.html") -> {
                        val prefs = preferencesProvider()
                        val lockout = pinAuthManager.getClientLockout(clientIp).remainingMillis
                        val html = WebPortalHtml.build(
                            accentColorArgb = prefs.accentColorArgb,
                            themeMode = prefs.themeMode,
                            trusted = isTrusted,
                            askBeforeAccepting = prefs.askBeforeAccepting,
                            lockoutRemainingMs = lockout
                        )
                        sendResponse(output, 200, "OK", "text/html; charset=utf-8", html)
                    }

                    header.method == "GET" && path == "/api/theme" -> {
                        val json = buildThemeJson(preferencesProvider())
                        sendResponse(output, 200, "OK", "application/json; charset=utf-8", json)
                    }

                    header.method == "GET" && path == "/api/status" -> {
                        val prefs = preferencesProvider()
                        val lockout = pinAuthManager.getClientLockout(clientIp).remainingMillis
                        val json = """{"trusted":$isTrusted,"askBeforeAccepting":${prefs.askBeforeAccepting},"lockoutRemainingMs":$lockout,"theme":${buildThemeJson(prefs)}}"""
                        sendResponse(output, 200, "OK", "application/json; charset=utf-8", json)
                    }

                    header.method == "POST" && path == "/api/pin" -> {
                        handlePinSubmission(input, output, header, clientIp, browserLabel)
                    }

                    header.method == "POST" && path == "/api/request-batch" -> {
                        if (!isTrusted) {
                            sendJsonError(output, 403, "Forbidden", "Enter the PIN on this browser first.")
                            return
                        }
                        handleBatchRequest(input, output, header, clientIp, browserLabel)
                    }

                    header.method == "GET" && path == "/api/batch-status" -> {
                        if (!isTrusted) {
                            sendJsonError(output, 403, "Forbidden", "Enter the PIN on this browser first.")
                            return
                        }
                        val batchId = query["id"].orEmpty()
                        val status = when (batchDecisions[batchId]) {
                            BatchApprovalDecision.APPROVED -> "approved"
                            BatchApprovalDecision.DECLINED -> "declined"
                            BatchApprovalDecision.PENDING -> "pending"
                            null -> if (preferencesProvider().askBeforeAccepting) "pending" else "approved"
                        }
                        sendResponse(output, 200, "OK", "application/json; charset=utf-8", """{"status":"$status"}""")
                    }

                    header.method == "POST" && path == "/upload" -> {
                        if (!isTrusted) {
                            sendJsonError(output, 403, "Forbidden", "This browser is not trusted. Enter the 6-digit PIN first.")
                            return
                        }
                        handleFileUpload(sock, input, output, header, query)
                    }

                    header.method == "GET" && path == "/api/outgoing" -> {
                        if (!isTrusted) {
                            sendJsonError(output, 403, "Forbidden", "This browser is not trusted. Enter the 6-digit PIN first.")
                            return
                        }
                        handleListOutgoing(output)
                    }

                    header.method == "GET" && path == "/download" -> {
                        if (!isTrusted) {
                            sendJsonError(output, 403, "Forbidden", "This browser is not trusted. Enter the 6-digit PIN first.")
                            return
                        }
                        handleFileDownload(sock, output, query)
                    }

                    header.method == "GET" && path == "/favicon.ico" -> {
                        sendResponse(output, 204, "No Content", "text/plain", "")
                    }

                    else -> {
                        sendJsonError(output, 404, "Not Found", "That page does not exist on this phone.")
                    }
                }
            }
        } catch (_: Exception) {
            // Connection closed or malformed request; safely ignored.
        }
    }

    private fun isRequestTrusted(rawToken: String?, clientIp: String): Boolean {
        if (rawToken.isNullOrBlank()) return false
        val tokenHash = PinAuthManager.hashToken(rawToken)
        return kotlinx.coroutines.runBlocking {
            trustedStore.isTokenHashTrusted(tokenHash, clientIp)
        }
    }

    private fun handlePinSubmission(
        input: BufferedInputStream,
        output: OutputStream,
        header: HttpRequestHeader,
        clientIp: String,
        browserLabel: String
    ) {
        val body = readSmallBody(input, header.contentLength, maxBytes = 1024)
            ?: run {
                sendJsonError(output, 400, "Bad Request", "Could not read PIN request.")
                return
            }
        val pin = extractJsonString(body, "pin").orEmpty()
        when (val result = pinAuthManager.verifyPin(clientIp, pin)) {
            is PinCheckResult.Success -> {
                kotlinx.coroutines.runBlocking {
                    trustedStore.addTrustedBrowser(result.tokenHash, browserLabel, clientIp)
                }
                callbacks.onLockoutChanged(pinAuthManager.getGlobalLockoutRemainingMs())
                val cookie = "$COOKIE_NAME=${result.rawToken}; Path=/; Max-Age=31536000; HttpOnly; SameSite=Strict"
                sendResponse(
                    output = output,
                    statusCode = 200,
                    statusText = "OK",
                    contentType = "application/json; charset=utf-8",
                    body = """{"trusted":true}""",
                    extraHeaders = listOf("Set-Cookie" to cookie)
                )
            }

            is PinCheckResult.WrongPin -> {
                callbacks.onLockoutChanged(pinAuthManager.getGlobalLockoutRemainingMs())
                val triesWord = if (result.attemptsRemaining == 1) "try" else "tries"
                sendJsonError(
                    output,
                    401,
                    "Unauthorized",
                    "Wrong PIN. ${result.attemptsRemaining} $triesWord left before lockout."
                )
            }

            is PinCheckResult.LockedOut -> {
                callbacks.onLockoutChanged(pinAuthManager.getGlobalLockoutRemainingMs())
                val waitText = Formatters.formatCountdown(result.remainingMillis)
                val bodyJson = """{"error":"Too many wrong PINs. Wait $waitText or create a new PIN on the phone.","lockoutRemainingMs":${result.remainingMillis}}"""
                sendResponse(output, 429, "Too Many Requests", "application/json; charset=utf-8", bodyJson)
            }

            PinCheckResult.InvalidFormat -> {
                sendJsonError(output, 400, "Bad Request", "Please enter a 6-digit PIN.")
            }
        }
    }

    private fun handleBatchRequest(
        input: BufferedInputStream,
        output: OutputStream,
        header: HttpRequestHeader,
        clientIp: String,
        browserLabel: String
    ) {
        val body = readSmallBody(input, header.contentLength, maxBytes = 4096) ?: "{}"
        val batchId = extractJsonString(body, "batchId") ?: UUID.randomUUID().toString()
        val fileCount = extractJsonLong(body, "fileCount")?.toInt()?.coerceAtLeast(1) ?: 1
        val totalBytes = extractJsonLong(body, "totalBytes")?.coerceAtLeast(0L) ?: 0L

        if (!preferencesProvider().askBeforeAccepting) {
            batchDecisions[batchId] = BatchApprovalDecision.APPROVED
            sendResponse(output, 200, "OK", "application/json; charset=utf-8", """{"batchId":"${Formatters.escapeJson(batchId)}","status":"approved"}""")
            return
        }

        val existing = batchDecisions[batchId]
        if (existing != null && existing != BatchApprovalDecision.PENDING) {
            val statusStr = if (existing == BatchApprovalDecision.APPROVED) "approved" else "declined"
            sendResponse(output, 200, "OK", "application/json; charset=utf-8", """{"batchId":"${Formatters.escapeJson(batchId)}","status":"$statusStr"}""")
            return
        }

        batchDecisions[batchId] = BatchApprovalDecision.PENDING
        val req = BatchApprovalRequest(
            batchId = batchId,
            senderLabel = browserLabel,
            senderIp = clientIp,
            fileCount = fileCount,
            totalBytes = totalBytes
        )
        batchRequests[batchId] = req
        callbacks.onBatchApprovalRequested(req)
        sendResponse(output, 200, "OK", "application/json; charset=utf-8", """{"batchId":"${Formatters.escapeJson(batchId)}","status":"pending"}""")
    }

    private fun handleFileUpload(
        socket: Socket,
        input: BufferedInputStream,
        output: OutputStream,
        header: HttpRequestHeader,
        query: Map<String, String>
    ) {
        // Enforce batch approval when "Ask before accepting" is enabled.
        if (preferencesProvider().askBeforeAccepting) {
            val batchId = query["batch"].orEmpty()
            val decision = batchDecisions[batchId]
            if (decision != BatchApprovalDecision.APPROVED) {
                val msg = if (decision == BatchApprovalDecision.DECLINED) {
                    "This upload was declined on the phone."
                } else {
                    "Approval is required on the phone before uploading."
                }
                sendJsonError(output, 409, "Conflict", msg)
                return
            }
        }

        // Validate URL-encoded filename strictly before touching storage.
        val rawEncodedName = query["name"] ?: ""
        val sanitizedName = when (val validation = FilenameSanitizer.decodeUrlFilename(rawEncodedName)) {
            is FilenameValidationResult.Valid -> validation.name
            is FilenameValidationResult.Rejected -> {
                sendJsonError(output, 400, "Bad Request", validation.reason)
                return
            }
        }

        // Reject chunked encoding; XMLHttpRequest.send(file) supplies exact Content-Length (Long).
        val transferEncoding = header.headers["transfer-encoding"]
        if (transferEncoding != null && transferEncoding.contains("chunked", ignoreCase = true)) {
            sendJsonError(output, 411, "Length Required", "Please send the file with a known file size.")
            return
        }

        val contentLength = header.contentLength
        if (contentLength == null || contentLength < 0L) {
            sendJsonError(output, 411, "Length Required", "The browser did not send a valid file size.")
            return
        }

        val mimeType = Formatters.guessMimeType(sanitizedName)
        val target = when (val opened = storage.openWriteTarget(sanitizedName, mimeType, contentLength)) {
            is OpenTargetResult.Opened -> opened.target
            is OpenTargetResult.InsufficientSpace -> {
                val availText = Formatters.formatBytes(opened.availableBytes)
                val reqText = Formatters.formatBytes(opened.requiredBytes)
                sendJsonError(
                    output,
                    507,
                    "Insufficient Storage",
                    "Not enough free space on this phone ($availText free, need $reqText)."
                )
                return
            }
            is OpenTargetResult.Error -> {
                sendJsonError(output, 500, "Internal Server Error", opened.message)
                return
            }
        }

        // If client requested Expect: 100-continue, approve stream now that checks passed.
        if (header.headers["expect"]?.equals("100-continue", ignoreCase = true) == true) {
            try {
                output.write("HTTP/1.1 100 Continue\r\n\r\n".toByteArray(StandardCharsets.US_ASCII))
                output.flush()
            } catch (_: IOException) {
                target.abortAndDelete()
                return
            }
        }

        val transferId = UUID.randomUUID().toString()
        val cancelFlag = AtomicBoolean(false)
        activeCancelFlags[transferId] = cancelFlag
        activeSockets[transferId] = socket

        val activeNow = activeUploadCount.incrementAndGet()
        callbacks.onActiveTransferCountChanged(activeNow)

        val startedAt = System.currentTimeMillis()
        var lastReportMs = startedAt
        var lastReportedBytes = 0L
        var bytesWritten = 0L
        var currentSpeed = 0L

        callbacks.onTransferUpdated(
            ActiveTransfer(
                id = transferId,
                fileName = target.finalFileName,
                bytesReceived = 0L,
                totalBytes = contentLength,
                speedBytesPerSec = 0L,
                status = TransferStatus.UPLOADING,
                startedAtMs = startedAt
            )
        )

        val buffer = ByteArray(BUFFER_SIZE)
        var succeeded = false
        var failureReason: String? = null

        try {
            var remaining = contentLength
            while (remaining > 0L) {
                if (cancelFlag.get() || !running.get()) {
                    failureReason = "Canceled on the phone."
                    break
                }
                val toRead = if (remaining > buffer.size.toLong()) buffer.size else remaining.toInt()
                val read = input.read(buffer, 0, toRead)
                if (read == -1) {
                    failureReason = "The upload stopped before finishing."
                    break
                }
                target.outputStream.write(buffer, 0, read)
                bytesWritten += read.toLong()
                remaining -= read.toLong()

                val now = System.currentTimeMillis()
                val elapsed = now - lastReportMs
                if (elapsed >= 200L) {
                    val deltaBytes = bytesWritten - lastReportedBytes
                    currentSpeed = (deltaBytes * 1000L) / elapsed.coerceAtLeast(1L)
                    lastReportMs = now
                    lastReportedBytes = bytesWritten
                    callbacks.onTransferUpdated(
                        ActiveTransfer(
                            id = transferId,
                            fileName = target.finalFileName,
                            bytesReceived = bytesWritten,
                            totalBytes = contentLength,
                            speedBytesPerSec = currentSpeed,
                            status = TransferStatus.UPLOADING,
                            startedAtMs = startedAt
                        )
                    )
                }
            }

            if (failureReason == null && bytesWritten == contentLength) {
                val saved = target.commit(bytesWritten)
                succeeded = true
                callbacks.onFileSaved(saved)
                callbacks.onTransferUpdated(
                    ActiveTransfer(
                        id = transferId,
                        fileName = saved.displayName,
                        bytesReceived = bytesWritten,
                        totalBytes = contentLength,
                        speedBytesPerSec = currentSpeed,
                        status = TransferStatus.COMPLETED,
                        startedAtMs = startedAt
                    )
                )
                val json = """{"ok":true,"savedName":"${Formatters.escapeJson(saved.displayName)}","sizeBytes":$bytesWritten}"""
                sendResponse(output, 200, "OK", "application/json; charset=utf-8", json)
            } else {
                target.abortAndDelete()
                val status = if (cancelFlag.get()) TransferStatus.CANCELED else TransferStatus.FAILED
                val errMsg = failureReason ?: "The upload was incomplete."
                callbacks.onTransferUpdated(
                    ActiveTransfer(
                        id = transferId,
                        fileName = target.finalFileName,
                        bytesReceived = bytesWritten,
                        totalBytes = contentLength,
                        speedBytesPerSec = 0L,
                        status = status,
                        errorMessage = errMsg,
                        startedAtMs = startedAt
                    )
                )
                try {
                    sendJsonError(output, if (cancelFlag.get()) 499 else 400, "Upload Incomplete", errMsg)
                } catch (_: Exception) {}
            }
        } catch (e: IOException) {
            if (!succeeded) {
                target.abortAndDelete()
                val isCancel = cancelFlag.get()
                val errMsg = if (isCancel) {
                    "Canceled on the phone."
                } else if (e.message?.contains("ENOSPC", ignoreCase = true) == true ||
                    e.message?.contains("No space", ignoreCase = true) == true
                ) {
                    "The phone ran out of storage space. Partial file removed."
                } else {
                    "Connection lost during transfer. Partial file removed."
                }
                callbacks.onTransferUpdated(
                    ActiveTransfer(
                        id = transferId,
                        fileName = target.finalFileName,
                        bytesReceived = bytesWritten,
                        totalBytes = contentLength,
                        speedBytesPerSec = 0L,
                        status = if (isCancel) TransferStatus.CANCELED else TransferStatus.FAILED,
                        errorMessage = errMsg,
                        startedAtMs = startedAt
                    )
                )
                try {
                    sendJsonError(output, 507, "Transfer Error", errMsg)
                } catch (_: Exception) {}
            }
        } finally {
            activeCancelFlags.remove(transferId)
            activeSockets.remove(transferId)
            val remainingCount = activeUploadCount.decrementAndGet().coerceAtLeast(0)
            callbacks.onActiveTransferCountChanged(remainingCount)
        }
    }

    private fun handleListOutgoing(output: OutputStream) {
        val files = kotlinx.coroutines.runBlocking {
            outgoingStore.listFiles()
        }
        val itemsJson = files.joinToString(",") { f ->
            """{"id":"${Formatters.escapeJson(f.shareId)}","name":"${Formatters.escapeJson(f.displayName)}","mimeType":"${Formatters.escapeJson(f.mimeType)}","sizeBytes":${f.sizeBytes}}"""
        }
        sendResponse(output, 200, "OK", "application/json; charset=utf-8", """{"files":[$itemsJson]}""")
    }

    private fun handleFileDownload(
        socket: Socket,
        output: OutputStream,
        query: Map<String, String>
    ) {
        val shareId = query["id"].orEmpty().trim()
        if (shareId.isEmpty() || shareId.length > 80) {
            sendJsonError(output, 400, "Bad Request", "Invalid file link.")
            return
        }

        val streamInfo = kotlinx.coroutines.runBlocking {
            outgoingStore.openForDownload(shareId)
        } ?: run {
            sendJsonError(output, 404, "Not Found", "That file is no longer available on the phone.")
            return
        }

        val descriptor = streamInfo.descriptor
        val transferId = UUID.randomUUID().toString()
        val cancelFlag = AtomicBoolean(false)
        activeCancelFlags[transferId] = cancelFlag
        activeSockets[transferId] = socket

        val activeNow = activeUploadCount.incrementAndGet()
        callbacks.onActiveTransferCountChanged(activeNow)

        val startedAt = System.currentTimeMillis()
        var lastReportMs = startedAt
        var lastReportedBytes = 0L
        var bytesSent = 0L
        var currentSpeed = 0L

        val safeDisposition = buildContentDisposition(descriptor.displayName)
        val mime = descriptor.mimeType.ifBlank { "application/octet-stream" }

        callbacks.onTransferUpdated(
            ActiveTransfer(
                id = transferId,
                fileName = descriptor.displayName,
                bytesReceived = 0L,
                totalBytes = descriptor.sizeBytes,
                speedBytesPerSec = 0L,
                status = TransferStatus.UPLOADING,
                startedAtMs = startedAt,
                direction = TransferDirection.SEND
            )
        )

        var failureMessage: String? = null
        try {
            streamInfo.inputStream.use { inStream ->
                val headers = buildString {
                    append("HTTP/1.1 200 OK\r\n")
                    append("Content-Type: ").append(mime).append("\r\n")
                    if (descriptor.sizeBytes >= 0L) {
                        append("Content-Length: ").append(descriptor.sizeBytes).append("\r\n")
                    }
                    append("Content-Disposition: ").append(safeDisposition).append("\r\n")
                    append("X-Content-Type-Options: nosniff\r\n")
                    append("Cache-Control: no-store\r\n")
                    append("Connection: close\r\n\r\n")
                }
                output.write(headers.toByteArray(StandardCharsets.US_ASCII))
                output.flush()

                val buffer = ByteArray(BUFFER_SIZE)
                while (true) {
                    if (cancelFlag.get() || !running.get()) {
                        failureMessage = "Canceled on the phone."
                        break
                    }
                    val read = inStream.read(buffer)
                    if (read == -1) break
                    output.write(buffer, 0, read)
                    bytesSent += read.toLong()

                    val now = System.currentTimeMillis()
                    val elapsed = now - lastReportMs
                    if (elapsed >= 200L) {
                        currentSpeed = ((bytesSent - lastReportedBytes) * 1000L) / elapsed.coerceAtLeast(1L)
                        lastReportMs = now
                        lastReportedBytes = bytesSent
                        callbacks.onTransferUpdated(
                            ActiveTransfer(
                                id = transferId,
                                fileName = descriptor.displayName,
                                bytesReceived = bytesSent,
                                totalBytes = descriptor.sizeBytes,
                                speedBytesPerSec = currentSpeed,
                                status = TransferStatus.UPLOADING,
                                startedAtMs = startedAt,
                                direction = TransferDirection.SEND
                            )
                        )
                    }
                }
                output.flush()
            }

            if (failureMessage == null) {
                callbacks.onTransferUpdated(
                    ActiveTransfer(
                        id = transferId,
                        fileName = descriptor.displayName,
                        bytesReceived = bytesSent,
                        totalBytes = if (descriptor.sizeBytes > 0L) descriptor.sizeBytes else bytesSent,
                        speedBytesPerSec = currentSpeed,
                        status = TransferStatus.COMPLETED,
                        startedAtMs = startedAt,
                        direction = TransferDirection.SEND
                    )
                )
            } else {
                callbacks.onTransferUpdated(
                    ActiveTransfer(
                        id = transferId,
                        fileName = descriptor.displayName,
                        bytesReceived = bytesSent,
                        totalBytes = descriptor.sizeBytes,
                        speedBytesPerSec = 0L,
                        status = TransferStatus.CANCELED,
                        errorMessage = failureMessage,
                        startedAtMs = startedAt,
                        direction = TransferDirection.SEND
                    )
                )
            }
        } catch (_: IOException) {
            val isCancel = cancelFlag.get()
            callbacks.onTransferUpdated(
                ActiveTransfer(
                    id = transferId,
                    fileName = descriptor.displayName,
                    bytesReceived = bytesSent,
                    totalBytes = descriptor.sizeBytes,
                    speedBytesPerSec = 0L,
                    status = if (isCancel) TransferStatus.CANCELED else TransferStatus.FAILED,
                    errorMessage = if (isCancel) "Canceled on the phone." else "Browser stopped the download.",
                    startedAtMs = startedAt,
                    direction = TransferDirection.SEND
                )
            )
        } finally {
            activeCancelFlags.remove(transferId)
            activeSockets.remove(transferId)
            val remainingCount = activeUploadCount.decrementAndGet().coerceAtLeast(0)
            callbacks.onActiveTransferCountChanged(remainingCount)
        }
    }

    private fun buildThemeJson(prefs: AppPreferences): String {
        val accentHex = Formatters.toHexColor(prefs.accentColorArgb)
        val onAccentHex = Formatters.contrastTextHex(prefs.accentColorArgb)
        return """{"accent":"$accentHex","onAccent":"$onAccentHex","themeMode":"${prefs.themeMode.key}"}"""
    }

    private data class HttpRequestHeader(
        val method: String,
        val target: String,
        val headers: Map<String, String>,
        val contentLength: Long?
    )

    private fun readHttpRequestHeader(input: BufferedInputStream): HttpRequestHeader? {
        val headerBuf = ByteArrayOutputStream(512)
        var state = 0 // 0=normal, 1=\r, 2=\r\n, 3=\r\n\r
        while (headerBuf.size() < MAX_HEADER_BYTES) {
            val b = input.read()
            if (b == -1) return null
            headerBuf.write(b)
            when (state) {
                0 -> if (b == '\r'.code) state = 1
                1 -> state = if (b == '\n'.code) 2 else if (b == '\r'.code) 1 else 0
                2 -> state = if (b == '\r'.code) 3 else 0
                3 -> if (b == '\n'.code) {
                    return parseHeaderBytes(headerBuf.toString(StandardCharsets.ISO_8859_1.name()))
                } else {
                    state = if (b == '\r'.code) 1 else 0
                }
            }
        }
        return null
    }

    private fun parseHeaderBytes(raw: String): HttpRequestHeader? {
        val lines = raw.split("\r\n").filter { it.isNotEmpty() }
        if (lines.isEmpty()) return null
        val requestLine = lines.first().split(' ')
        if (requestLine.size < 2) return null
        val method = requestLine[0].uppercase()
        val target = requestLine[1]

        val headers = mutableMapOf<String, String>()
        for (i in 1 until lines.size) {
            val line = lines[i]
            val colon = line.indexOf(':')
            if (colon > 0) {
                val key = line.substring(0, colon).trim().lowercase()
                val value = line.substring(colon + 1).trim()
                headers[key] = value
            }
        }
        val contentLength = headers["content-length"]?.toLongOrNull()
        return HttpRequestHeader(method, target, headers, contentLength)
    }

    private fun parseQueryParams(query: String): Map<String, String> {
        if (query.isEmpty()) return emptyMap()
        val map = mutableMapOf<String, String>()
        for (pair in query.split('&')) {
            if (pair.isEmpty()) continue
            val eq = pair.indexOf('=')
            if (eq >= 0) {
                val k = pair.substring(0, eq)
                val v = pair.substring(eq + 1)
                // Keep raw encoded value for "name" so FilenameSanitizer performs strict validation.
                map[k] = if (k == "name") v else try {
                    URLDecoder.decode(v, StandardCharsets.UTF_8.name())
                } catch (_: Exception) {
                    v
                }
            }
        }
        return map
    }

    private fun parseCookies(cookieHeader: String?): Map<String, String> {
        if (cookieHeader.isNullOrBlank()) return emptyMap()
        val result = mutableMapOf<String, String>()
        for (part in cookieHeader.split(';')) {
            val trimmed = part.trim()
            val eq = trimmed.indexOf('=')
            if (eq > 0) {
                result[trimmed.substring(0, eq).trim()] = trimmed.substring(eq + 1).trim()
            }
        }
        return result
    }

    private fun readSmallBody(
        input: BufferedInputStream,
        contentLength: Long?,
        maxBytes: Int
    ): String? {
        val len = contentLength ?: return ""
        if (len < 0L || len > maxBytes.toLong()) return null
        val targetLen = len.toInt()
        val buf = ByteArray(targetLen)
        var offset = 0
        while (offset < targetLen) {
            val read = input.read(buf, offset, targetLen - offset)
            if (read == -1) return null
            offset += read
        }
        return String(buf, StandardCharsets.UTF_8)
    }

    private fun extractJsonString(json: String, key: String): String? {
        val regex = Regex(""""${Regex.escape(key)}"\s*:\s*"((?:\\.|[^"\\])*)"""")
        return regex.find(json)?.groupValues?.get(1)?.replace("\\\"", "\"")?.replace("\\\\", "\\")
    }

    private fun extractJsonLong(json: String, key: String): Long? {
        val regex = Regex(""""${Regex.escape(key)}"\s*:\s*(\d+)""")
        return regex.find(json)?.groupValues?.get(1)?.toLongOrNull()
    }

    private fun sendJsonError(output: OutputStream, code: Int, text: String, message: String) {
        val json = """{"error":"${Formatters.escapeJson(message)}"}"""
        sendResponse(output, code, text, "application/json; charset=utf-8", json)
    }

    private fun sendResponse(
        output: OutputStream,
        statusCode: Int,
        statusText: String,
        contentType: String,
        body: String,
        extraHeaders: List<Pair<String, String>> = emptyList()
    ) {
        val bodyBytes = body.toByteArray(StandardCharsets.UTF_8)
        val sb = StringBuilder()
        sb.append("HTTP/1.1 ").append(statusCode).append(' ').append(statusText).append("\r\n")
        sb.append("Content-Type: ").append(contentType).append("\r\n")
        sb.append("Content-Length: ").append(bodyBytes.size).append("\r\n")
        sb.append("Cache-Control: no-store\r\n")
        sb.append("X-Content-Type-Options: nosniff\r\n")
        sb.append("Connection: close\r\n")
        for ((k, v) in extraHeaders) {
            sb.append(k).append(": ").append(v).append("\r\n")
        }
        sb.append("\r\n")
        output.write(sb.toString().toByteArray(StandardCharsets.US_ASCII))
        output.write(bodyBytes)
        output.flush()
    }

    companion object {
        const val COOKIE_NAME = "wr_session"
        private const val BUFFER_SIZE = 64 * 1024
        private const val MAX_HEADER_BYTES = 16 * 1024
        private const val SOCKET_TIMEOUT_MS = 60_000

        /**
         * Encodes a header-injection-safe RFC 5987 Content-Disposition header value.
         */
        fun buildContentDisposition(rawFileName: String): String {
            val cleaned = rawFileName
                .replace("\r", "")
                .replace("\n", "")
                .replace("\u0000", "")
                .ifBlank { "download" }
            val asciiFallback = buildString {
                for (ch in cleaned) {
                    append(if (ch.code in 0x20..0x7E && ch != '"' && ch != '\\' && ch != ';') ch else '_')
                }
            }.ifBlank { "download" }
            val encodedUtf8 = URLEncoder.encode(cleaned, StandardCharsets.UTF_8.name())
                .replace("+", "%20")
            return """attachment; filename="$asciiFallback"; filename*=UTF-8''$encodedUtf8"""
        }
    }
}
