package com.example

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.alqercity.wirelessreceive.ui.MainViewModel
import com.alqercity.wirelessreceive.ui.components.AdaptiveSideRail
import com.alqercity.wirelessreceive.ui.components.AppTab
import com.alqercity.wirelessreceive.ui.components.SlidingHighlightBottomBar
import com.alqercity.wirelessreceive.ui.screens.FilesScreen
import com.alqercity.wirelessreceive.ui.screens.HomeScreen
import com.alqercity.wirelessreceive.ui.screens.SendScreen
import com.alqercity.wirelessreceive.ui.screens.SettingsScreen
import com.alqercity.wirelessreceive.ui.theme.WirelessReceiveTheme
import kotlinx.coroutines.flow.collectLatest

class MainActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val preferences by viewModel.preferences.collectAsStateWithLifecycle()
            WirelessReceiveTheme(
                themeMode = preferences.themeMode,
                accentColorArgb = preferences.accentColorArgb
            ) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    WirelessReceiveRoot(viewModel = viewModel)
                }
            }
        }
    }
}

@Composable
private fun WirelessReceiveRoot(viewModel: MainViewModel) {
    val context = LocalContext.current
    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    val serverState by viewModel.serverState.collectAsStateWithLifecycle()
    val receivedFiles by viewModel.receivedFiles.collectAsStateWithLifecycle()
    val outgoingFiles by viewModel.outgoingFiles.collectAsStateWithLifecycle()
    val trustedBrowsers by viewModel.trustedBrowsers.collectAsStateWithLifecycle()

    var selectedTab by rememberSaveable { mutableStateOf(AppTab.HOME) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        viewModel.messages.collectLatest { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    // Back from Files or Settings returns to Home cleanly.
    if (selectedTab != AppTab.HOME) {
        BackHandler { selectedTab = AppTab.HOME }
    }

    // Request POST_NOTIFICATIONS (API 33+) and legacy WRITE_EXTERNAL_STORAGE (API <= 28 only).
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
            preferences.customFolderUri == null &&
            results[Manifest.permission.WRITE_EXTERNAL_STORAGE] == false
        ) {
            viewModel.emitMessage(context.getString(R.string.permission_storage_denied))
        }
        viewModel.toggleReceiving()
    }

    val handleToggleReceiving: () -> Unit = {
        if (serverState.isRunning) {
            viewModel.toggleReceiving()
        } else {
            val needed = mutableListOf<String>()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
                    != PackageManager.PERMISSION_GRANTED
                ) {
                    needed.add(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q && preferences.customFolderUri == null) {
                if (ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE)
                    != PackageManager.PERMISSION_GRANTED
                ) {
                    needed.add(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                }
            }
            if (needed.isNotEmpty()) {
                permissionLauncher.launch(needed.toTypedArray())
            } else {
                viewModel.toggleReceiving()
            }
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useSideRail = maxWidth >= 720.dp

        Scaffold(
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            containerColor = MaterialTheme.colorScheme.background,
            bottomBar = {
                if (!useSideRail) {
                    SlidingHighlightBottomBar(
                        selectedTab = selectedTab,
                        onSelectTab = { selectedTab = it }
                    )
                }
            }
        ) { innerPadding ->
            val contentBottomPadding = if (useSideRail) {
                PaddingValues(bottom = innerPadding.calculateBottomPadding())
            } else {
                PaddingValues(bottom = innerPadding.calculateBottomPadding())
            }

            Row(modifier = Modifier.fillMaxSize()) {
                if (useSideRail) {
                    AdaptiveSideRail(
                        selectedTab = selectedTab,
                        onSelectTab = { selectedTab = it }
                    )
                }

                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    AnimatedContent(
                        targetState = selectedTab,
                        transitionSpec = {
                            val movingForward = targetState.ordinal > initialState.ordinal
                            val slideTween = tween<androidx.compose.ui.unit.IntOffset>(
                                durationMillis = 240,
                                easing = FastOutSlowInEasing
                            )
                            val fadeTween = tween<Float>(durationMillis = 180)
                            if (movingForward) {
                                (slideInHorizontally(animationSpec = slideTween) { fullWidth -> fullWidth / 3 } +
                                    fadeIn(animationSpec = fadeTween)) togetherWith
                                    (slideOutHorizontally(animationSpec = slideTween) { fullWidth -> -fullWidth / 3 } +
                                        fadeOut(animationSpec = fadeTween))
                            } else {
                                (slideInHorizontally(animationSpec = slideTween) { fullWidth -> -fullWidth / 3 } +
                                    fadeIn(animationSpec = fadeTween)) togetherWith
                                    (slideOutHorizontally(animationSpec = slideTween) { fullWidth -> fullWidth / 3 } +
                                        fadeOut(animationSpec = fadeTween))
                            }
                        },
                        label = "tab_content"
                    ) { tab ->
                        when (tab) {
                            AppTab.HOME -> HomeScreen(
                                serverState = serverState,
                                onToggleReceiving = handleToggleReceiving,
                                onRegeneratePin = viewModel::regeneratePin,
                                onCancelTransfer = viewModel::cancelTransfer,
                                onClearFinished = viewModel::clearFinishedTransfers,
                                onApproveBatch = { batchId -> viewModel.respondToBatchApproval(batchId, true) },
                                onDeclineBatch = { batchId -> viewModel.respondToBatchApproval(batchId, false) },
                                onMessage = viewModel::emitMessage,
                                bottomPadding = contentBottomPadding
                            )

                            AppTab.SEND -> SendScreen(
                                outgoingFiles = outgoingFiles,
                                isServerRunning = serverState.isRunning,
                                serverAddress = serverState.ipUrl ?: serverState.hostnameUrl,
                                onAddFiles = viewModel::addOutgoingFiles,
                                onRemoveFile = viewModel::removeOutgoingFile,
                                onClearAll = viewModel::clearOutgoingFiles,
                                bottomPadding = contentBottomPadding
                            )

                            AppTab.FILES -> FilesScreen(
                                files = receivedFiles,
                                onOpenFile = viewModel::openFile,
                                onShareFile = viewModel::shareFile,
                                onDeleteFile = viewModel::deleteFile,
                                bottomPadding = contentBottomPadding
                            )

                            AppTab.SETTINGS -> SettingsScreen(
                                preferences = preferences,
                                trustedBrowsers = trustedBrowsers,
                                onPickFolder = viewModel::setCustomFolderUri,
                                onResetFolder = viewModel::resetToDefaultFolder,
                                onSetAskBeforeAccepting = viewModel::setAskBeforeAccepting,
                                onRemoveBrowser = viewModel::removeTrustedBrowser,
                                onRemoveAllBrowsers = viewModel::removeAllTrustedBrowsers,
                                onSetThemeMode = viewModel::setThemeMode,
                                onSetAccentColor = viewModel::setAccentColor,
                                onMessage = viewModel::emitMessage,
                                bottomPadding = contentBottomPadding
                            )
                        }
                    }
                }
            }
        }
    }
}
