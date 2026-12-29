package com.alqercity.wirelessreceive.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material.icons.outlined.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alqercity.wirelessreceive.data.ActiveTransfer
import com.alqercity.wirelessreceive.data.BatchApprovalRequest
import com.alqercity.wirelessreceive.data.ServerUiState
import com.alqercity.wirelessreceive.data.TransferDirection
import com.alqercity.wirelessreceive.data.TransferStatus
import com.alqercity.wirelessreceive.ui.components.FixedScreenHeader
import com.alqercity.wirelessreceive.ui.components.SafetyNoticeBanner
import com.alqercity.wirelessreceive.ui.components.SectionCard
import com.alqercity.wirelessreceive.ui.components.SoftIconBadge
import com.alqercity.wirelessreceive.ui.components.SoftInsetWell
import com.alqercity.wirelessreceive.ui.components.raisedSoftSurface
import com.alqercity.wirelessreceive.ui.theme.JetBrainsMonoFamily
import com.alqercity.wirelessreceive.ui.theme.LocalSemanticColors
import com.alqercity.wirelessreceive.util.Formatters
import com.alqercity.wirelessreceive.util.QrCodeGenerator
import com.example.R

@Composable
fun HomeScreen(
    serverState: ServerUiState,
    onToggleReceiving: () -> Unit,
    onRegeneratePin: () -> Unit,
    onCancelTransfer: (String) -> Unit,
    onClearFinished: () -> Unit,
    onApproveBatch: (String) -> Unit,
    onDeclineBatch: (String) -> Unit,
    onMessage: (String) -> Unit,
    bottomPadding: PaddingValues = PaddingValues(0.dp)
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val semantic = LocalSemanticColors.current

    val statusText = when {
        !serverState.isRunning -> stringResource(R.string.status_stopped)
        serverState.hasActiveUploads -> stringResource(R.string.status_transferring)
        else -> stringResource(R.string.status_listening)
    }

    val statusDotColor by animateColorAsState(
        targetValue = when {
            !serverState.isRunning -> MaterialTheme.colorScheme.onSurfaceVariant
            serverState.hasActiveUploads -> MaterialTheme.colorScheme.primary
            else -> semantic.successInk
        },
        label = "status_dot"
    )

    Column(modifier = Modifier.fillMaxSize()) {
        FixedScreenHeader(
            title = stringResource(R.string.app_name),
            subtitle = stringResource(R.string.home_subtitle),
            trailing = {
                Box(
                    modifier = Modifier.raisedSoftSurface(
                        cornerRadius = 99.dp,
                        surfaceColor = MaterialTheme.colorScheme.surface,
                        elevation = 4.dp
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(statusDotColor)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = statusText,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        )

        Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 600.dp),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 16.dp,
                    bottom = bottomPadding.calculateBottomPadding() + 24.dp
                ),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Hero Start / Stop action card
                item(key = "hero") {
                    HeroActionCard(
                        isRunning = serverState.isRunning,
                        hasWifi = serverState.localIp != null,
                        serverError = serverState.serverError,
                        onToggle = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onToggleReceiving()
                        }
                    )
                }

                // Mandatory safety notice
                item(key = "warning") {
                    SafetyNoticeBanner()
                }

                // Missing Wi-Fi guidance
                if (serverState.localIp == null) {
                    item(key = "no_wifi") {
                        SectionCard {
                            Row(
                                modifier = Modifier.padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.WifiOff,
                                    contentDescription = stringResource(R.string.no_wifi_warning),
                                    tint = semantic.dangerInk,
                                    modifier = Modifier.size(24.dp)
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(
                                    text = stringResource(R.string.no_wifi_warning),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }

                // Address + QR + PIN when running
                item(key = "connection_details") {
                    androidx.compose.animation.AnimatedVisibility(
                        visible = serverState.isRunning,
                        enter = fadeIn() + expandVertically(),
                        exit = fadeOut() + shrinkVertically()
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            AddressAndQrCard(
                                hostnameUrl = serverState.hostnameUrl,
                                ipUrl = serverState.ipUrl,
                                mdnsActive = serverState.mdnsActive,
                                onCopy = { url ->
                                    copyToClipboard(context, url)
                                    onMessage(context.getString(R.string.address_copied))
                                },
                                onShare = { url ->
                                    shareText(context, url)
                                }
                            )

                            PinCard(
                                pin = serverState.pin,
                                lockoutRemainingMs = serverState.lockoutRemainingMs,
                                onRegenerate = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onRegeneratePin()
                                }
                            )
                        }
                    }
                }

                // Current transfers section header
                item(key = "transfers_header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp, start = 4.dp, end = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.section_current_transfers),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        val hasFinished = serverState.activeTransfers.any {
                            it.status != TransferStatus.UPLOADING && it.status != TransferStatus.WAITING_APPROVAL
                        }
                        if (hasFinished) {
                            TextButton(
                                onClick = onClearFinished,
                                modifier = Modifier.testTag("clear_finished_transfers_button")
                            ) {
                                Text(stringResource(R.string.action_clear_done))
                            }
                        }
                    }
                }

                if (serverState.activeTransfers.isEmpty()) {
                    item(key = "transfers_empty") {
                        SectionCard {
                            Row(
                                modifier = Modifier.padding(18.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                SoftIconBadge(
                                    size = 44.dp,
                                    cornerRadius = 15.dp,
                                    raised = false
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Wifi,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(14.dp))
                                Text(
                                    text = stringResource(R.string.no_active_transfers),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                    items(serverState.activeTransfers, key = { it.id }) { transfer ->
                        TransferProgressCard(
                            transfer = transfer,
                            onCancel = { onCancelTransfer(transfer.id) }
                        )
                    }
                }
            }
        }
    }

    // Batch approval modal dialog (shown once per upload batch when enabled in Settings)
    val approval = serverState.pendingApproval
    if (approval != null) {
        BatchApprovalDialog(
            request = approval,
            onAccept = { onApproveBatch(approval.batchId) },
            onDecline = { onDeclineBatch(approval.batchId) }
        )
    }
}

@Composable
private fun HeroActionCard(
    isRunning: Boolean,
    hasWifi: Boolean,
    serverError: String?,
    onToggle: () -> Unit
) {
    val semantic = LocalSemanticColors.current
    SectionCard {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SoftIconBadge(
                    size = 50.dp,
                    cornerRadius = 18.dp,
                    backgroundColor = if (isRunning) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.surfaceVariant,
                    raised = isRunning
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Wifi,
                        contentDescription = null,
                        tint = if (isRunning) MaterialTheme.colorScheme.onPrimary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(24.dp)
                    )
                }
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isRunning) "Ready for browser uploads" else "Ready when you are",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (isRunning) {
                            if (hasWifi) "Open the address below on any device on this Wi-Fi."
                            else "Waiting for a Wi-Fi or hotspot connection."
                        } else {
                            "Tap once to open a local upload page on this Wi-Fi."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (!serverError.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = semantic.dangerBg,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = serverError,
                        style = MaterialTheme.typography.bodySmall,
                        color = semantic.dangerInk,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            Button(
                onClick = onToggle,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(62.dp)
                    .raisedSoftSurface(
                        cornerRadius = 22.dp,
                        surfaceColor = if (isRunning) MaterialTheme.colorScheme.surfaceVariant
                        else MaterialTheme.colorScheme.primary,
                        shadowColor = if (isRunning) semantic.shadow else MaterialTheme.colorScheme.primary,
                        highlightColor = Color.White,
                        elevation = 6.dp,
                        isDark = if (isRunning) semantic.isDark else false
                    )
                    .testTag("start_stop_button"),
                shape = RoundedCornerShape(22.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color.Transparent,
                    contentColor = if (isRunning) MaterialTheme.colorScheme.onSurface
                    else MaterialTheme.colorScheme.onPrimary
                ),
                elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp, 0.dp, 0.dp, 0.dp)
            ) {
                Icon(
                    imageVector = if (isRunning) Icons.Filled.Stop else Icons.Filled.PlayArrow,
                    contentDescription = null,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = if (isRunning) stringResource(R.string.action_stop_receiving)
                    else stringResource(R.string.action_start_receiving),
                    style = MaterialTheme.typography.titleMedium
                )
            }
        }
    }
}

@Composable
private fun AddressAndQrCard(
    hostnameUrl: String,
    ipUrl: String?,
    mdnsActive: Boolean,
    onCopy: (String) -> Unit,
    onShare: (String) -> Unit
) {
    val semantic = LocalSemanticColors.current
    val qrTarget = ipUrl ?: hostnameUrl
    val qrBitmap = remember(qrTarget) {
        QrCodeGenerator.generate(qrTarget, sizePx = 512)
    }

    SectionCard {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.label_browser_address),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = hostnameUrl,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 16.sp
                        ),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                IconButton(
                    onClick = { onCopy(hostnameUrl) },
                    modifier = Modifier.testTag("copy_hostname_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.ContentCopy,
                        contentDescription = stringResource(R.string.action_copy_url),
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(
                    onClick = { onShare(hostnameUrl) },
                    modifier = Modifier.testTag("share_hostname_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Share,
                        contentDescription = stringResource(R.string.action_share_url),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            if (ipUrl != null) {
                HorizontalDivider(color = semantic.border)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.label_backup_ip),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = ipUrl,
                            style = MaterialTheme.typography.bodyLarge.copy(
                                fontFamily = JetBrainsMonoFamily,
                                fontWeight = FontWeight.Medium
                            ),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    IconButton(
                        onClick = { onCopy(ipUrl) },
                        modifier = Modifier.testTag("copy_ip_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ContentCopy,
                            contentDescription = "Copy backup IP address",
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            Text(
                text = if (mdnsActive) {
                    stringResource(R.string.mdns_active_hint)
                } else {
                    "Local name discovery is unavailable on this network. Use the backup IP address or scan the QR code."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (qrBitmap != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .raisedSoftSurface(
                            cornerRadius = 22.dp,
                            surfaceColor = Color.White,
                            elevation = 6.dp,
                            isDark = false
                        )
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Image(
                            bitmap = qrBitmap.asImageBitmap(),
                            contentDescription = "QR code for $qrTarget",
                            modifier = Modifier
                                .size(176.dp)
                                .testTag("qr_code_image")
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Outlined.QrCode2,
                                contentDescription = null,
                                tint = Color(0xFF5A5850),
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.label_scan_qr),
                                style = MaterialTheme.typography.labelMedium,
                                color = Color(0xFF5A5850)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PinCard(
    pin: String,
    lockoutRemainingMs: Long,
    onRegenerate: () -> Unit
) {
    val semantic = LocalSemanticColors.current
    SectionCard {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Outlined.Key,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.label_pin),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                OutlinedButton(
                    onClick = onRegenerate,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.testTag("regenerate_pin_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.action_new_pin))
                }
            }

            SoftInsetWell(
                cornerRadius = 20.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier.padding(vertical = 15.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = Formatters.formatPinSpaced(pin),
                        style = MaterialTheme.typography.displaySmall.copy(
                            fontFamily = JetBrainsMonoFamily,
                            letterSpacing = 4.sp
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.testTag("pin_code_text")
                    )
                }
            }

            if (lockoutRemainingMs > 0L) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = semantic.dangerBg,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = stringResource(
                            R.string.pin_locked_message,
                            Formatters.formatCountdown(lockoutRemainingMs)
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        color = semantic.dangerInk,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            } else {
                Text(
                    text = stringResource(R.string.pin_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun TransferProgressCard(
    transfer: ActiveTransfer,
    onCancel: () -> Unit
) {
    val semantic = LocalSemanticColors.current
    val progress = if (transfer.totalBytes > 0L) {
        (transfer.bytesReceived.toDouble() / transfer.totalBytes.toDouble()).toFloat().coerceIn(0f, 1f)
    } else if (transfer.status == TransferStatus.COMPLETED) {
        1f
    } else {
        0f
    }

    SectionCard {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = transfer.fileName,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${Formatters.formatBytes(transfer.bytesReceived)} / ${Formatters.formatBytes(transfer.totalBytes)}",
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                when (transfer.status) {
                    TransferStatus.UPLOADING -> {
                        IconButton(
                            onClick = onCancel,
                            modifier = Modifier.testTag("cancel_transfer_${transfer.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = stringResource(R.string.action_cancel),
                                tint = semantic.dangerInk,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    TransferStatus.COMPLETED -> {
                        Icon(
                            imageVector = Icons.Outlined.CheckCircle,
                            contentDescription = "Completed",
                            tint = semantic.successInk,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    TransferStatus.FAILED, TransferStatus.CANCELED -> {
                        Icon(
                            imageVector = Icons.Outlined.ErrorOutline,
                            contentDescription = "Failed",
                            tint = semantic.dangerInk,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    TransferStatus.WAITING_APPROVAL -> {}
                }
            }

            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(99.dp)),
                color = when (transfer.status) {
                    TransferStatus.COMPLETED -> semantic.successInk
                    TransferStatus.FAILED, TransferStatus.CANCELED -> semantic.dangerInk
                    else -> MaterialTheme.colorScheme.primary
                },
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            )

            val isSending = transfer.direction == TransferDirection.SEND
            val footerText = when (transfer.status) {
                TransferStatus.UPLOADING -> {
                    val verb = if (isSending) "Sending" else "Receiving"
                    val pct = (progress * 100f).toInt()
                    val spd = if (transfer.speedBytesPerSec > 0L) " • ${Formatters.formatSpeed(transfer.speedBytesPerSec)}" else ""
                    "$verb • $pct%$spd"
                }
                TransferStatus.COMPLETED -> if (isSending) "Sent" else "Saved"
                TransferStatus.WAITING_APPROVAL -> "Waiting for approval…"
                TransferStatus.CANCELED, TransferStatus.FAILED -> transfer.errorMessage ?: "Transfer stopped."
            }
            Text(
                text = footerText,
                style = MaterialTheme.typography.labelSmall,
                color = when (transfer.status) {
                    TransferStatus.COMPLETED -> semantic.successInk
                    TransferStatus.FAILED, TransferStatus.CANCELED -> semantic.dangerInk
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
        }
    }
}

@Composable
private fun BatchApprovalDialog(
    request: BatchApprovalRequest,
    onAccept: () -> Unit,
    onDecline: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDecline,
        title = { Text(stringResource(R.string.approval_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(
                        R.string.approval_body,
                        request.senderLabel,
                        request.fileCount,
                        Formatters.formatBytes(request.totalBytes)
                    ),
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    text = "IP: ${request.senderIp}",
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onAccept,
                modifier = Modifier.testTag("approval_accept_button")
            ) {
                Text(stringResource(R.string.action_accept))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDecline,
                modifier = Modifier.testTag("approval_decline_button")
            ) {
                Text(stringResource(R.string.action_decline))
            }
        }
    )
}

private fun copyToClipboard(context: Context, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    cm.setPrimaryClip(ClipData.newPlainText("Receive & Send URL", text))
}

private fun shareText(context: Context, text: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }
    try {
        context.startActivity(Intent.createChooser(intent, text))
    } catch (_: Exception) {}
}
