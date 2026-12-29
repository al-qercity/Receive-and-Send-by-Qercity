package com.alqercity.wirelessreceive.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.InsertDriveFile
import androidx.compose.material.icons.outlined.Upload
import androidx.compose.material.icons.outlined.VideoFile
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material.icons.outlined.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.alqercity.wirelessreceive.data.OutgoingFileEntity
import com.alqercity.wirelessreceive.ui.components.FixedScreenHeader
import com.alqercity.wirelessreceive.ui.components.SectionCard
import com.alqercity.wirelessreceive.ui.components.SoftIconBadge
import com.alqercity.wirelessreceive.ui.components.SoftInsetWell
import com.alqercity.wirelessreceive.ui.components.raisedSoftSurface
import androidx.compose.ui.graphics.Color
import com.alqercity.wirelessreceive.ui.theme.JetBrainsMonoFamily
import com.alqercity.wirelessreceive.ui.theme.LocalSemanticColors
import com.alqercity.wirelessreceive.util.Formatters
import com.example.R

@Composable
fun SendScreen(
    outgoingFiles: List<OutgoingFileEntity>,
    isServerRunning: Boolean,
    serverAddress: String,
    onAddFiles: (List<Uri>) -> Unit,
    onRemoveFile: (OutgoingFileEntity) -> Unit,
    onClearAll: () -> Unit,
    bottomPadding: PaddingValues = PaddingValues(0.dp)
) {
    val semantic = LocalSemanticColors.current
    val documentPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            onAddFiles(uris)
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        FixedScreenHeader(
            title = stringResource(R.string.nav_send),
            subtitle = stringResource(R.string.send_subtitle),
            trailing = {
                if (outgoingFiles.isNotEmpty()) {
                    SoftInsetWell(cornerRadius = 99.dp) {
                        Text(
                            text = "${outgoingFiles.size}",
                            style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFamily),
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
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
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item(key = "send_controls") {
                    SectionCard {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            SoftInsetWell(
                                cornerRadius = 16.dp,
                                backgroundColor = if (isServerRunning) semantic.successBg else semantic.warningBg,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = if (isServerRunning) Icons.Outlined.Wifi else Icons.Outlined.WifiOff,
                                        contentDescription = null,
                                        tint = if (isServerRunning) semantic.successInk else semantic.warningInk,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(
                                        text = if (isServerRunning) {
                                            "${stringResource(R.string.send_server_on_hint)}\n$serverAddress"
                                        } else {
                                            stringResource(R.string.send_server_off_hint)
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (isServerRunning) semantic.successInk else semantic.warningInk
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Button(
                                    onClick = { documentPicker.launch(arrayOf("*/*")) },
                                    shape = RoundedCornerShape(18.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = Color.Transparent,
                                        contentColor = MaterialTheme.colorScheme.onPrimary
                                    ),
                                    elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp, 0.dp, 0.dp, 0.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(54.dp)
                                        .raisedSoftSurface(
                                            cornerRadius = 18.dp,
                                            surfaceColor = MaterialTheme.colorScheme.primary,
                                            shadowColor = MaterialTheme.colorScheme.primary,
                                            highlightColor = Color.White,
                                            elevation = 5.dp,
                                            isDark = false
                                        )
                                        .testTag("add_outgoing_files_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Add,
                                        contentDescription = null,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(stringResource(R.string.action_add_files))
                                }

                                if (outgoingFiles.isNotEmpty()) {
                                    OutlinedButton(
                                        onClick = onClearAll,
                                        shape = RoundedCornerShape(16.dp),
                                        modifier = Modifier
                                            .height(52.dp)
                                            .testTag("clear_outgoing_files_button")
                                    ) {
                                        Text(stringResource(R.string.action_clear_all))
                                    }
                                }
                            }
                        }
                    }
                }

                if (outgoingFiles.isEmpty()) {
                    item(key = "send_empty") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 48.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            SoftIconBadge(
                                size = 76.dp,
                                cornerRadius = 26.dp,
                                raised = true
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Upload,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(34.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(16.dp))
                            Text(
                                text = stringResource(R.string.send_empty_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onBackground,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = stringResource(R.string.send_empty_body),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                } else {
                    items(outgoingFiles, key = { it.id }) { file ->
                        OutgoingFileCard(
                            file = file,
                            onRemove = { onRemoveFile(file) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OutgoingFileCard(
    file: OutgoingFileEntity,
    onRemove: () -> Unit
) {
    val semantic = LocalSemanticColors.current
    SectionCard(modifier = Modifier.testTag("outgoing_file_card_${file.id}")) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, top = 12.dp, bottom = 12.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SoftIconBadge(size = 46.dp, cornerRadius = 16.dp) {
                Icon(
                    imageVector = outgoingIconForMime(file.mimeType),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = file.displayName,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = Formatters.formatBytes(file.sizeBytes),
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(
                onClick = onRemove,
                modifier = Modifier.testTag("remove_outgoing_${file.id}")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = stringResource(R.string.action_remove),
                    tint = semantic.dangerInk,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

private fun outgoingIconForMime(mimeType: String): ImageVector {
    val lower = mimeType.lowercase()
    return when {
        lower.startsWith("image/") -> Icons.Outlined.Image
        lower.startsWith("video/") -> Icons.Outlined.VideoFile
        lower.startsWith("audio/") -> Icons.Outlined.AudioFile
        lower.contains("zip") || lower.contains("tar") || lower.contains("gzip") || lower.contains("7z") ->
            Icons.Outlined.FolderZip
        lower.startsWith("text/") || lower == "application/pdf" || lower == "application/json" ->
            Icons.Outlined.Description
        else -> Icons.Outlined.InsertDriveFile
    }
}
