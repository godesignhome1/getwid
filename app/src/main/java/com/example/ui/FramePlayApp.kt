package com.example.ui

import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Widgets
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.ui.screens.ConnectWidgetScreen
import com.example.ui.screens.StyleCustomizeScreen
import com.example.ui.screens.WidgetStudioScreen

private enum class StudioTab(
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val tag: String
) {
    WIDGET(R.string.nav_widget, Icons.Rounded.Widgets, Icons.Outlined.Widgets, "nav_widget_tab"),
    STYLE(R.string.nav_style, Icons.Rounded.Palette, Icons.Outlined.Palette, "nav_style_tab"),
    CONNECT(R.string.nav_connect, Icons.Rounded.Link, Icons.Outlined.Link, "nav_connect_tab")
}

@Composable
fun FramePlayApp(
    viewModel: FramePlayViewModel = viewModel()
) {
    val context = LocalContext.current
    val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
    val widgetConfig by viewModel.widgetConfig.collectAsStateWithLifecycle()
    val statusBanner by viewModel.statusBanner.collectAsStateWithLifecycle()
    val showFirstLaunchNotifDialog by viewModel.showFirstLaunchNotifDialog.collectAsStateWithLifecycle()

    var currentTab by rememberSaveable { mutableStateOf(StudioTab.WIDGET) }
    val snackbarHostState = remember { SnackbarHostState() }

    // Refresh real NotificationListenerService state whenever returning from Android Settings
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.onResume()
    }

    // Back press from secondary tabs returns to primary Widget tab
    BackHandler(enabled = currentTab != StudioTab.WIDGET) {
        currentTab = StudioTab.WIDGET
    }

    LaunchedEffect(statusBanner) {
        val message = statusBanner ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        viewModel.clearBanner()
    }

    // Zero-permission Android Photo Picker for custom Album Cover
    val coverPhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) viewModel.setCustomCoverUri(uri)
    }

    // Zero-permission Android Photo Picker for custom Artist Portrait
    val artistPhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) viewModel.setCustomArtistUri(uri)
    }

    // Zero-permission SAF Document Picker for importing real local audio files
    val localAudioPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.importLocalAudio(uri)
    }

    val openNotificationSettings = {
        runCatching {
            val intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
        Unit
    }

    if (showFirstLaunchNotifDialog) {
        AlertDialog(
            onDismissRequest = viewModel::dismissNotificationPrompt,
            icon = {
                Icon(
                    imageVector = Icons.Rounded.NotificationsActive,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            },
            title = {
                Text(
                    text = stringResource(R.string.dialog_notif_title),
                    style = MaterialTheme.typography.titleLarge
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.dialog_notif_message),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.dismissNotificationPrompt()
                        openNotificationSettings()
                    },
                    modifier = Modifier.testTag("popup_enable_notifications_button")
                ) {
                    Text(text = stringResource(R.string.dialog_notif_confirm))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = viewModel::dismissNotificationPrompt,
                    modifier = Modifier.testTag("popup_dismiss_notifications_button")
                ) {
                    Text(text = stringResource(R.string.dialog_notif_later))
                }
            },
            containerColor = MaterialTheme.colorScheme.surfaceContainer
        )
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!useNavigationRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        StudioTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag(tab.tag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavigationRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.statusBarsPadding()
                    ) {
                        StudioTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag(tab.tag)
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    val contentModifier = Modifier.widthIn(max = 640.dp)

                    when (currentTab) {
                        StudioTab.WIDGET -> WidgetStudioScreen(
                            state = playbackState,
                            config = widgetConfig,
                            onPlayPause = viewModel::togglePlayPause,
                            onNext = viewModel::skipNext,
                            onPrevious = viewModel::skipPrevious,
                            onSeek = viewModel::seekTo,
                            onToggleFavorite = viewModel::toggleFavorite,
                            onShare = viewModel::shareTrack,
                            onSelectTrack = viewModel::selectTrack,
                            onSelectBackdrop = viewModel::setBackdropPreset,
                            onPinWidget = viewModel::requestPinWidget,
                            onImportAudio = { localAudioPicker.launch(arrayOf("audio/*")) },
                            onOpenStyleTab = { currentTab = StudioTab.STYLE },
                            modifier = contentModifier
                        )

                        StudioTab.STYLE -> StyleCustomizeScreen(
                            state = playbackState,
                            config = widgetConfig,
                            onPlayPause = viewModel::togglePlayPause,
                            onNext = viewModel::skipNext,
                            onPrevious = viewModel::skipPrevious,
                            onSeek = viewModel::seekTo,
                            onToggleFavorite = viewModel::toggleFavorite,
                            onShare = viewModel::shareTrack,
                            onLayoutStyleChange = viewModel::setLayoutStyle,
                            onFrameStyleChange = viewModel::setFrameStyle,
                            onCornerRadiusChange = viewModel::setCornerRadius,
                            onGlassOpacityChange = viewModel::setGlassOpacity,
                            onShowArtistAvatarChange = viewModel::setShowArtistAvatar,
                            onShowShareButtonChange = viewModel::setShowShareButton,
                            onShowFavoriteButtonChange = viewModel::setShowFavoriteButton,
                            onShowRemainingTimeChange = viewModel::setShowRemainingTime,
                            onShowTrackTitleFirstChange = viewModel::setShowTrackTitleFirst,
                            onPickCustomCover = {
                                coverPhotoPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            onPickCustomArtist = {
                                artistPhotoPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            onResetArtwork = viewModel::resetCustomArtwork,
                            modifier = contentModifier
                        )

                        StudioTab.CONNECT -> ConnectWidgetScreen(
                            state = playbackState,
                            onOpenNotificationAccess = openNotificationSettings,
                            onRefreshSession = viewModel::onResume,
                            onPinWidget = viewModel::requestPinWidget,
                            modifier = contentModifier
                        )
                    }
                }
            }
        }
    }
}
