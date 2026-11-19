package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.ViewSidebar
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.FrameStyle
import com.example.model.PlaybackUiState
import com.example.model.WidgetConfig
import com.example.model.WidgetLayoutStyle
import com.example.ui.components.AmbientWallpaperStage
import kotlin.math.roundToInt

@Composable
fun StyleCustomizeScreen(
    state: PlaybackUiState,
    config: WidgetConfig,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSeek: (Float) -> Unit,
    onToggleFavorite: () -> Unit,
    onShare: () -> Unit,
    onLayoutStyleChange: (WidgetLayoutStyle) -> Unit,
    onFrameStyleChange: (FrameStyle) -> Unit,
    onCornerRadiusChange: (Float) -> Unit,
    onGlassOpacityChange: (Float) -> Unit,
    onShowArtistAvatarChange: (Boolean) -> Unit,
    onShowShareButtonChange: (Boolean) -> Unit,
    onShowFavoriteButtonChange: (Boolean) -> Unit,
    onShowRemainingTimeChange: (Boolean) -> Unit,
    onShowTrackTitleFirstChange: (Boolean) -> Unit,
    onPickCustomCover: () -> Unit,
    onPickCustomArtist: () -> Unit,
    onResetArtwork: () -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Live 2:1 Widget Preview so every customization updates instantly
        item {
            AmbientWallpaperStage(
                state = state,
                config = config,
                onPlayPause = onPlayPause,
                onNext = onNext,
                onPrevious = onPrevious,
                onSeek = onSeek,
                onToggleFavorite = onToggleFavorite,
                onShare = onShare
            )
        }

        // 2:1 Layout Mode Picker
        item {
            SectionTitle(text = stringResource(R.string.section_layout_2x1))
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                LayoutModeCard(
                    title = stringResource(R.string.layout_immersive),
                    subtitle = stringResource(R.string.layout_immersive_desc),
                    icon = Icons.Rounded.AspectRatio,
                    selected = config.layoutStyle == WidgetLayoutStyle.IMMERSIVE_2X1,
                    onClick = { onLayoutStyleChange(WidgetLayoutStyle.IMMERSIVE_2X1) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("layout_immersive_option")
                )
                LayoutModeCard(
                    title = stringResource(R.string.layout_split),
                    subtitle = stringResource(R.string.layout_split_desc),
                    icon = Icons.Rounded.ViewSidebar,
                    selected = config.layoutStyle == WidgetLayoutStyle.EDITORIAL_SPLIT_2X1,
                    onClick = { onLayoutStyleChange(WidgetLayoutStyle.EDITORIAL_SPLIT_2X1) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("layout_split_option")
                )
            }
        }

        // Frame & Smoked-Glass Controls
        item {
            SectionTitle(text = stringResource(R.string.section_frame_glass))
            Spacer(Modifier.height(10.dp))
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FrameChip(
                            label = stringResource(R.string.frame_smoked_dark),
                            selected = config.frameStyle == FrameStyle.SMOKED_DARK,
                            onClick = { onFrameStyleChange(FrameStyle.SMOKED_DARK) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("frame_smoked_dark")
                        )
                        FrameChip(
                            label = stringResource(R.string.frame_frosted_light),
                            selected = config.frameStyle == FrameStyle.FROSTED_LIGHT,
                            onClick = { onFrameStyleChange(FrameStyle.FROSTED_LIGHT) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("frame_frosted_light")
                        )
                        FrameChip(
                            label = stringResource(R.string.frame_none),
                            selected = config.frameStyle == FrameStyle.FRAMELESS,
                            onClick = { onFrameStyleChange(FrameStyle.FRAMELESS) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("frame_none")
                        )
                    }

                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = stringResource(R.string.label_corner_radius),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "${config.cornerRadiusDp.roundToInt()} dp",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Slider(
                            value = config.cornerRadiusDp,
                            onValueChange = onCornerRadiusChange,
                            valueRange = 18f..34f,
                            modifier = Modifier.testTag("slider_corner_radius")
                        )
                    }

                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = stringResource(R.string.label_glass_opacity),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "${(config.glassOpacity * 100f).roundToInt()}%",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Slider(
                            value = config.glassOpacity,
                            onValueChange = onGlassOpacityChange,
                            valueRange = 0.35f..0.85f,
                            modifier = Modifier.testTag("slider_glass_opacity")
                        )
                    }
                }
            }
        }

        // Custom Cover & Artist Photo via Zero-Permission Android Photo Picker
        item {
            SectionTitle(text = stringResource(R.string.section_custom_media))
            Spacer(Modifier.height(10.dp))
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        FilledTonalButton(
                            onClick = onPickCustomCover,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("pick_cover_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Image,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.btn_pick_cover),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        FilledTonalButton(
                            onClick = onPickCustomArtist,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("pick_artist_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AccountCircle,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.btn_pick_artist),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    if (config.customCoverUri != null || config.customArtistUri != null) {
                        OutlinedButton(
                            onClick = onResetArtwork,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("reset_artwork_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.RestartAlt,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(text = stringResource(R.string.btn_reset_artwork))
                        }
                    }
                }
            }
        }

        // Toggleable Widget Overlay Elements
        item {
            SectionTitle(text = stringResource(R.string.section_widget_elements))
            Spacer(Modifier.height(10.dp))
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                    SettingToggleRow(
                        label = stringResource(R.string.toggle_artist_photo),
                        checked = config.showArtistAvatar,
                        onCheckedChange = onShowArtistAvatarChange,
                        tag = "toggle_artist_photo"
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    SettingToggleRow(
                        label = stringResource(R.string.toggle_share_button),
                        checked = config.showShareButton,
                        onCheckedChange = onShowShareButtonChange,
                        tag = "toggle_share_button"
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    SettingToggleRow(
                        label = stringResource(R.string.toggle_favorite_button),
                        checked = config.showFavoriteButton,
                        onCheckedChange = onShowFavoriteButtonChange,
                        tag = "toggle_favorite_button"
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    SettingToggleRow(
                        label = stringResource(R.string.toggle_remaining_time),
                        checked = config.showRemainingTime,
                        onCheckedChange = onShowRemainingTimeChange,
                        tag = "toggle_remaining_time"
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    SettingToggleRow(
                        label = stringResource(R.string.toggle_title_first),
                        checked = config.showTrackTitleFirst,
                        onCheckedChange = onShowTrackTitleFirstChange,
                        tag = "toggle_title_first"
                    )
                }
            }
        }

        item { Spacer(Modifier.height(12.dp)) }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
private fun LayoutModeCard(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp)
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = if (selected) {
                    MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun FrameChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = modifier
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp)
        )
    }
}

@Composable
private fun SettingToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    tag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(tag)
        )
    }
}
