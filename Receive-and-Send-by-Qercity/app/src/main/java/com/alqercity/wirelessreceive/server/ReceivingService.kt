package com.alqercity.wirelessreceive.server

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import com.alqercity.wirelessreceive.WirelessReceiveApp
import com.alqercity.wirelessreceive.data.ActiveTransfer
import com.alqercity.wirelessreceive.data.BatchApprovalRequest
import com.alqercity.wirelessreceive.data.DEFAULT_SERVER_PORT
import com.alqercity.wirelessreceive.data.MDNS_HOSTNAME
import com.alqercity.wirelessreceive.data.ReceivedFileEntity
import com.alqercity.wirelessreceive.data.SavedFileInfo
import com.alqercity.wirelessreceive.data.TransferDirection
import com.alqercity.wirelessreceive.data.TransferStatus
import com.alqercity.wirelessreceive.data.TrustedBrowserEntity
import com.alqercity.wirelessreceive.util.Formatters
import com.alqercity.wirelessreceive.util.NetworkUtils
import com.example.MainActivity
import com.example.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * connectedDevice foreground service hosting the mDNS responder and HTTP streaming server.
 * Holds CPU WakeLock and WifiLock strictly while active transfers are in progress.
 * All notifications are completely silent (vibration only on file completion).
 */
class ReceivingService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var httpServer: HttpUploadServer? = null
    private var mdnsResponder: MdnsResponder? = null
    private var multicastLock: WifiManager.MulticastLock? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null
    private var monitorJob: Job? = null
    private var lastNotificationUpdateMs = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopReceiving()
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_REGENERATE_PIN -> {
                val container = (application as WirelessReceiveApp).container
                val newPin = container.pinAuthManager.regeneratePin()
                TransferStateHolder.setPin(newPin)
                return START_STICKY
            }
            else -> startReceiving()
        }
        return START_STICKY
    }

    private fun startReceiving() {
        val notification = buildNotification(
            title = getString(R.string.notif_title_ready),
            text = "http://$MDNS_HOSTNAME:$DEFAULT_SERVER_PORT",
            progress = null
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        if (httpServer != null) return

        val app = application as WirelessReceiveApp
        val container = app.container
        val localAddr = NetworkUtils.findLocalIpv4Address()
        val pin = container.pinAuthManager.getCurrentPin()

        // Bridge interactive UI callbacks to the running server.
        TransferStateHolder.onCancelTransferRequested = { transferId ->
            httpServer?.cancelTransfer(transferId)
        }
        TransferStateHolder.onBatchDecision = { batchId, approved ->
            httpServer?.resolveBatchApproval(batchId, approved)
        }
        TransferStateHolder.onRegeneratePinRequested = {
            val newPin = container.pinAuthManager.regeneratePin()
            TransferStateHolder.setPin(newPin)
        }

        val trustedStore = object : TrustedBrowserStore {
            override suspend fun isTokenHashTrusted(tokenHash: String, clientIp: String): Boolean {
                val found = container.database.trustedBrowserDao().findByTokenHash(tokenHash) ?: return false
                container.database.trustedBrowserDao().touch(found.id, System.currentTimeMillis(), clientIp)
                return true
            }

            override suspend fun addTrustedBrowser(tokenHash: String, browserLabel: String, clientIp: String) {
                val now = System.currentTimeMillis()
                container.database.trustedBrowserDao().insert(
                    TrustedBrowserEntity(
                        tokenHash = tokenHash,
                        browserLabel = browserLabel,
                        ipAddress = clientIp,
                        createdAtMs = now,
                        lastSeenAtMs = now
                    )
                )
            }
        }

        val callbacks = object : UploadCallbacks {
            override fun onFileSaved(savedFile: SavedFileInfo) {
                serviceScope.launch {
                    container.database.receivedFileDao().insert(
                        ReceivedFileEntity(
                            displayName = savedFile.displayName,
                            mimeType = savedFile.mimeType,
                            sizeBytes = savedFile.sizeBytes,
                            receivedAtMs = System.currentTimeMillis(),
                            contentUri = savedFile.contentUri,
                            destinationLabel = savedFile.destinationLabel
                        )
                    )
                }
                vibrateSubtly()
            }

            override fun onTransferUpdated(transfer: ActiveTransfer) {
                TransferStateHolder.upsertTransfer(transfer)
                updateNotificationForTransfer(transfer)
            }

            override fun onActiveTransferCountChanged(count: Int) {
                if (count > 0) {
                    acquireTransferLocks()
                } else {
                    releaseTransferLocks()
                    updateNotificationReady()
                }
            }

            override fun onLockoutChanged(maxRemainingMs: Long) {
                TransferStateHolder.setLockoutRemainingMs(maxRemainingMs)
            }

            override fun onBatchApprovalRequested(request: BatchApprovalRequest?) {
                TransferStateHolder.setPendingApproval(request)
                if (request != null) {
                    updateNotification(
                        title = getString(R.string.notif_title_approval),
                        text = getString(
                            R.string.approval_body,
                            request.senderLabel,
                            request.fileCount,
                            Formatters.formatBytes(request.totalBytes)
                        ),
                        progress = null
                    )
                } else {
                    updateNotificationReady()
                }
            }
        }

        val outgoingStore = object : OutgoingFileStore {
            override suspend fun listFiles(): List<OutgoingFileDescriptor> {
                return container.database.outgoingFileDao().getAll().map { entity ->
                    OutgoingFileDescriptor(
                        shareId = entity.shareId,
                        displayName = entity.displayName,
                        mimeType = entity.mimeType,
                        sizeBytes = entity.sizeBytes
                    )
                }
            }

            override suspend fun openForDownload(shareId: String): OutgoingDownloadStream? {
                val entity = container.database.outgoingFileDao().findByShareId(shareId) ?: return null
                val uri = android.net.Uri.parse(entity.contentUri)
                val stream = try {
                    contentResolver.openInputStream(uri)
                } catch (_: Exception) {
                    null
                } ?: return null
                return OutgoingDownloadStream(
                    descriptor = OutgoingFileDescriptor(
                        shareId = entity.shareId,
                        displayName = entity.displayName,
                        mimeType = entity.mimeType,
                        sizeBytes = entity.sizeBytes
                    ),
                    inputStream = stream
                )
            }
        }

        val server = HttpUploadServer(
            port = DEFAULT_SERVER_PORT,
            pinAuthManager = container.pinAuthManager,
            trustedStore = trustedStore,
            storage = container.uploadStorage,
            preferencesProvider = { container.currentPreferences },
            callbacks = callbacks,
            outgoingStore = outgoingStore
        )

        try {
            server.start()
            httpServer = server
            TransferStateHolder.setRunning(
                running = true,
                localIp = localAddr?.ipv4,
                pin = pin,
                port = server.boundPort,
                error = null
            )
            startMdns()
            startMonitorLoop()
        } catch (e: Exception) {
            TransferStateHolder.setRunning(
                running = false,
                localIp = localAddr?.ipv4,
                pin = pin,
                port = DEFAULT_SERVER_PORT,
                error = "Could not start on port $DEFAULT_SERVER_PORT. Close other apps using that port and try again."
            )
            stopSelf()
        }
    }

    private fun startMdns() {
        try {
            val wifiManager = applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            multicastLock = wifiManager?.createMulticastLock("wireless_receive_mdns")?.apply {
                setReferenceCounted(false)
                acquire()
            }
        } catch (_: Exception) {}

        mdnsResponder = MdnsResponder(
            fqdn = MDNS_HOSTNAME,
            addressProvider = { NetworkUtils.findLocalIpv4Address()?.address },
            onStatusChanged = { active -> TransferStateHolder.setMdnsActive(active) }
        ).also { it.start() }
    }

    private fun startMonitorLoop() {
        monitorJob?.cancel()
        monitorJob = serviceScope.launch {
            val container = (application as WirelessReceiveApp).container
            while (isActive) {
                delay(1000L)
                val ip = NetworkUtils.findLocalIpv4Address()?.ipv4
                TransferStateHolder.updateNetworkInfo(ip, httpServer?.boundPort ?: DEFAULT_SERVER_PORT)
                TransferStateHolder.setLockoutRemainingMs(container.pinAuthManager.getGlobalLockoutRemainingMs())
            }
        }
    }

    private fun acquireTransferLocks() {
        try {
            if (wakeLock == null) {
                val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
                wakeLock = pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "WirelessReceive::TransferWakeLock")
                    ?.apply { setReferenceCounted(false) }
            }
            if (wakeLock?.isHeld == false) {
                wakeLock?.acquire(4 * 60 * 60 * 1000L) // Safety ceiling of 4 hours
            }
        } catch (_: Exception) {}

        try {
            if (wifiLock == null) {
                val wm = applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
                val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    WifiManager.WIFI_MODE_FULL_LOW_LATENCY
                } else {
                    @Suppress("DEPRECATION")
                    WifiManager.WIFI_MODE_FULL_HIGH_PERF
                }
                wifiLock = wm?.createWifiLock(mode, "WirelessReceive::TransferWifiLock")
                    ?.apply { setReferenceCounted(false) }
            }
            if (wifiLock?.isHeld == false) {
                wifiLock?.acquire()
            }
        } catch (_: Exception) {}
    }

    private fun releaseTransferLocks() {
        try { if (wakeLock?.isHeld == true) wakeLock?.release() } catch (_: Exception) {}
        try { if (wifiLock?.isHeld == true) wifiLock?.release() } catch (_: Exception) {}
    }

    private fun stopReceiving() {
        monitorJob?.cancel()
        monitorJob = null

        mdnsResponder?.stop()
        mdnsResponder = null

        try {
            if (multicastLock?.isHeld == true) multicastLock?.release()
        } catch (_: Exception) {}
        multicastLock = null

        httpServer?.stop()
        httpServer = null

        releaseTransferLocks()

        TransferStateHolder.onCancelTransferRequested = null
        TransferStateHolder.onBatchDecision = null
        TransferStateHolder.onRegeneratePinRequested = null

        val container = (application as WirelessReceiveApp).container
        TransferStateHolder.setRunning(
            running = false,
            localIp = NetworkUtils.findLocalIpv4Address()?.ipv4,
            pin = container.pinAuthManager.getCurrentPin(),
            port = DEFAULT_SERVER_PORT,
            error = null
        )

        stopForeground(STOP_FOREGROUND_REMOVE)
    }

    override fun onDestroy() {
        stopReceiving()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun updateNotificationForTransfer(transfer: ActiveTransfer) {
        val now = System.currentTimeMillis()
        if (transfer.status == TransferStatus.UPLOADING && now - lastNotificationUpdateMs < 500L) {
            return
        }
        lastNotificationUpdateMs = now
        when (transfer.status) {
            TransferStatus.UPLOADING -> {
                val pct = if (transfer.totalBytes > 0L) {
                    ((transfer.bytesReceived * 100L) / transfer.totalBytes).toInt().coerceIn(0, 100)
                } else 0
                val text = "${Formatters.formatBytes(transfer.bytesReceived)} / ${Formatters.formatBytes(transfer.totalBytes)} • ${Formatters.formatSpeed(transfer.speedBytesPerSec)}"
                val titleRes = if (transfer.direction == TransferDirection.SEND) {
                    R.string.notif_title_sending
                } else {
                    R.string.notif_title_transfer
                }
                updateNotification(
                    title = getString(titleRes, transfer.fileName),
                    text = text,
                    progress = pct
                )
            }
            TransferStatus.COMPLETED, TransferStatus.FAILED, TransferStatus.CANCELED -> {
                updateNotificationReady()
            }
            TransferStatus.WAITING_APPROVAL -> {}
        }
    }

    private fun updateNotificationReady() {
        val ip = NetworkUtils.findLocalIpv4Address()?.ipv4
        val text = if (ip != null) {
            "http://$MDNS_HOSTNAME:$DEFAULT_SERVER_PORT • $ip"
        } else {
            "http://$MDNS_HOSTNAME:$DEFAULT_SERVER_PORT"
        }
        updateNotification(getString(R.string.notif_title_ready), text, null)
    }

    private fun updateNotification(title: String, text: String, progress: Int?) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        nm.notify(NOTIFICATION_ID, buildNotification(title, text, progress))
    }

    private fun buildNotification(title: String, text: String, progress: Int?): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, ReceivingService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(openAppIntent)
            .setOngoing(true)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .addAction(0, getString(R.string.notif_action_stop), stopIntent)

        if (progress != null) {
            builder.setProgress(100, progress, false)
        } else {
            builder.setProgress(0, 0, false)
        }
        return builder.build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notif_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.notif_channel_desc)
                setSound(null, null)
                enableVibration(false)
            }
            val nm = getSystemService(NotificationManager::class.java)
            nm?.createNotificationChannel(channel)
        }
    }

    private fun vibrateSubtly() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator?.vibrate(VibrationEffect.createOneShot(35L, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                val v = getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    v?.vibrate(VibrationEffect.createOneShot(35L, VibrationEffect.DEFAULT_AMPLITUDE))
                } else {
                    @Suppress("DEPRECATION")
                    v?.vibrate(35L)
                }
            }
        } catch (_: Exception) {}
    }

    companion object {
        const val ACTION_START = "com.alqercity.wirelessreceive.ACTION_START"
        const val ACTION_STOP = "com.alqercity.wirelessreceive.ACTION_STOP"
        const val ACTION_REGENERATE_PIN = "com.alqercity.wirelessreceive.ACTION_REGENERATE_PIN"
        private const val CHANNEL_ID = "wireless_receive_status"
        private const val NOTIFICATION_ID = 4201

        fun start(context: Context) {
            val intent = Intent(context, ReceivingService::class.java).apply { action = ACTION_START }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, ReceivingService::class.java).apply { action = ACTION_STOP }
            context.startService(intent)
        }
    }
}
