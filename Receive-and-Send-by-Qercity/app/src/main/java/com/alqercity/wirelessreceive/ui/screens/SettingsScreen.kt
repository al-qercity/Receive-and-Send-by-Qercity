package com.alqercity.wirelessreceive.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.RemoveCircleOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.alqercity.wirelessreceive.data.AppPreferences
import com.alqercity.wirelessreceive.data.ThemeMode
import com.alqercity.wirelessreceive.data.TrustedBrowserEntity
import com.alqercity.wirelessreceive.ui.components.AccentColorPicker
import com.alqercity.wirelessreceive.ui.components.FixedScreenHeader
import com.alqercity.wirelessreceive.ui.components.SafetyNoticeBanner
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
fun SettingsScreen(
    preferences: AppPreferences,
    trustedBrowsers: List<TrustedBrowserEntity>,
    onPickFolder: (Uri) -> Unit,
    onResetFolder: () -> Unit,
    onSetAskBeforeAccepting: (Boolean) -> Unit,
    onRemoveBrowser: (TrustedBrowserEntity) -> Unit,
    onRemoveAllBrowsers: () -> Unit,
    onSetThemeMode: (ThemeMode) -> Unit,
    onSetAccentColor: (Int) -> Unit,
    onMessage: (String) -> Unit,
    bottomPadding: PaddingValues = PaddingValues(0.dp)
) {
    val context = LocalContext.current
    val semantic = LocalSemanticColors.current
    val donateUrl = stringResource(R.string.donate_url)

    val folderPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) onPickFolder(uri)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Fixed header with required top-right Donate button
        FixedScreenHeader(
            title = stringResource(R.string.nav_settings),
            trailing = {
                Button(
                    onClick = {
                        try {
                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(donateUrl)).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            context.startActivity(intent)
                        } catch (_: Exception) {
                            onMessage(context.getString(R.string.donate_error))
                        }
                    },
                    shape = RoundedCornerShape(18.dp),
                    contentPadding = PaddingValues(horizontal = 15.dp, vertical = 10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.Transparent,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp, 0.dp, 0.dp, 0.dp),
                    modifier = Modifier
                        .raisedSoftSurface(
                            cornerRadius = 18.dp,
                            surfaceColor = MaterialTheme.colorScheme.primary,
                            shadowColor = MaterialTheme.colorScheme.primary,
                            highlightColor = Color.White,
                            elevation = 5.dp,
                            isDark = false
                        )
                        .testTag("donate_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Favorite,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.action_donate))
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
                // Save folder
                item(key = "storage") {
                    SectionCard {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            SectionTitleRow(
                                icon = Icons.Outlined.Folder,
                                title = stringResource(R.string.section_storage)
                            )
                            SoftInsetWell(
                                cornerRadius = 16.dp,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = preferences.customFolderLabel
                                        ?: stringResource(R.string.default_folder_label),
                                    style = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFamily),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                                )
                            }
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Button(
                                    onClick = { folderPicker.launch(null) },
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("choose_folder_button")
                                ) {
                                    Text(stringResource(R.string.action_choose_folder))
                                }
                                if (preferences.customFolderUri != null) {
                                    OutlinedButton(
                                        onClick = onResetFolder,
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier.testTag("reset_folder_button")
                                    ) {
                                        Text(stringResource(R.string.action_use_default_folder))
                                    }
                                }
                            }
                        }
                    }
                }

                // Security & Ask before accepting
                item(key = "security") {
                    SectionCard {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            SectionTitleRow(
                                icon = Icons.Outlined.Lock,
                                title = stringResource(R.string.section_security)
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { onSetAskBeforeAccepting(!preferences.askBeforeAccepting) }
                                    .padding(vertical = 4.dp)
                                    .testTag("ask_before_accepting_row"),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.ask_before_accepting),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = stringResource(R.string.ask_before_accepting_desc),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Switch(
                                    checked = preferences.askBeforeAccepting,
                                    onCheckedChange = onSetAskBeforeAccepting,
                                    modifier = Modifier.testTag("ask_before_accepting_switch")
                                )
                            }
                            SafetyNoticeBanner()
                        }
                    }
                }

                // Trusted browsers
                item(key = "trusted_browsers") {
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
                                SectionTitleRow(
                                    icon = Icons.Outlined.Devices,
                                    title = stringResource(R.string.section_trusted_browsers)
                                )
                                if (trustedBrowsers.isNotEmpty()) {
                                    TextButton(
                                        onClick = onRemoveAllBrowsers,
                                        modifier = Modifier.testTag("remove_all_browsers_button")
                                    ) {
                                        Text(stringResource(R.string.action_remove_all))
                                    }
                                }
                            }

                            if (trustedBrowsers.isEmpty()) {
                                Text(
                                    text = stringResource(R.string.trusted_empty),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                trustedBrowsers.forEachIndexed { index, browser ->
                                    if (index > 0) {
                                        HorizontalDivider(color = semantic.border)
                                    }
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = browser.browserLabel,
                                                style = MaterialTheme.typography.titleSmall,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Text(
                                                text = "${browser.ipAddress} • ${Formatters.formatTimestamp(browser.lastSeenAtMs)}",
                                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        IconButton(
                                            onClick = { onRemoveBrowser(browser) },
                                            modifier = Modifier.testTag("remove_browser_${browser.id}")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.RemoveCircleOutline,
                                                contentDescription = stringResource(R.string.action_remove),
                                                tint = semantic.dangerInk,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Appearance: Theme + Presets + Color Wheel
                item(key = "appearance") {
                    SectionCard {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            SectionTitleRow(
                                icon = Icons.Outlined.Palette,
                                title = stringResource(R.string.section_appearance)
                            )

                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = stringResource(R.string.theme_mode_label),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                val modes = listOf(
                                    ThemeMode.LIGHT to stringResource(R.string.theme_light),
                                    ThemeMode.DARK to stringResource(R.string.theme_dark),
                                    ThemeMode.SYSTEM to stringResource(R.string.theme_system)
                                )
                                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                                    modes.forEachIndexed { index, (mode, label) ->
                                        SegmentedButton(
                                            selected = preferences.themeMode == mode,
                                            onClick = { onSetThemeMode(mode) },
                                            shape = SegmentedButtonDefaults.itemShape(
                                                index = index,
                                                count = modes.size
                                            ),
                                            modifier = Modifier.testTag("theme_mode_${mode.key}")
                                        ) {
                                            Text(label)
                                        }
                                    }
                                }
                            }

                            HorizontalDivider(color = semantic.border)

                            AccentColorPicker(
                                selectedColorArgb = preferences.accentColorArgb,
                                onColorSelected = onSetAccentColor
                            )
                        }
                    }
                }

                // About card
                item(key = "about") {
                    SectionCard {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            SectionTitleRow(
                                icon = Icons.Outlined.Info,
                                title = stringResource(R.string.section_about)
                            )
                            Text(
                                text = stringResource(R.string.app_full_name),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            SoftInsetWell(cornerRadius = 12.dp) {
                                Text(
                                    text = stringResource(R.string.app_version_label),
                                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFamily),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier
                                        .padding(horizontal = 12.dp, vertical = 5.dp)
                                        .testTag("about_version_text")
                                )
                            }
                            Text(
                                text = stringResource(R.string.about_offline_note),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionTitleRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        SoftIconBadge(size = 36.dp, cornerRadius = 12.dp, raised = true) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(18.dp)
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
