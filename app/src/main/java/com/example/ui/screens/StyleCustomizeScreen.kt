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
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.FrostedTone
import com.example.model.PlaybackUiState
import com.example.model.WidgetConfig
import com.example.ui.components.AmbientCarouselStage
import kotlin.math.roundToInt

@Composable
fun StyleCustomizeScreen(
    state: PlaybackUiState,
    config: WidgetConfig,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onOpenActivePlayer: () -> Unit,
    onFrostedToneChange: (FrostedTone) -> Unit,
    onBlurStrengthChange: (Float) -> Unit,
    onCornerRadiusChange: (Float) -> Unit,
    onCardOpacityChange: (Float) -> Unit,
    onPickCustomCover: () -> Unit,
    onResetArtwork: () -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Live Draggable 3-Card Carousel Preview
        item {
            AmbientCarouselStage(
                state = state,
                config = config,
                onPlayPause = onPlayPause,
                onNext = onNext,
                onPrevious = onPrevious,
                onOpenActivePlayer = onOpenActivePlayer
            )
        }

        // Light Frosted Glass Tone Picker
        item {
            SectionTitle(text = stringResource(R.string.section_frosted_tone))
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ToneOptionCard(
                    title = stringResource(R.string.tone_frosted_light),
                    subtitle = stringResource(R.string.tone_frosted_light_desc),
                    icon = Icons.Rounded.BlurOn,
                    selected = config.frostedTone == FrostedTone.FROSTED_TRANSLUCENT,
                    onClick = { onFrostedToneChange(FrostedTone.FROSTED_TRANSLUCENT) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("tone_frosted_translucent")
                )
                ToneOptionCard(
                    title = stringResource(R.string.tone_pearl_light),
                    subtitle = stringResource(R.string.tone_pearl_light_desc),
                    icon = Icons.Rounded.AutoAwesome,
                    selected = config.frostedTone == FrostedTone.PEARL_LIGHT,
                    onClick = { onFrostedToneChange(FrostedTone.PEARL_LIGHT) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("tone_pearl_light")
                )
            }
        }

        // Blur, Perspective Tilt, Corner Radius & Light Glass Opacity Sliders
        item {
            SectionTitle(text = stringResource(R.string.section_carousel_geometry))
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
                    SliderControlRow(
                        label = stringResource(R.string.label_blur_strength),
                        valueText = "${(config.blurStrength * 100f).roundToInt()}%",
                        value = config.blurStrength,
                        range = 0.20f..1.0f,
                        onValueChange = onBlurStrengthChange,
                        tag = "slider_blur_strength"
                    )

                    SliderControlRow(
                        label = stringResource(R.string.label_card_opacity),
                        valueText = "${(config.cardOpacity * 100f).roundToInt()}%",
                        value = config.cardOpacity,
                        range = 0.32f..0.86f,
                        onValueChange = onCardOpacityChange,
                        tag = "slider_card_opacity"
                    )

                    SliderControlRow(
                        label = stringResource(R.string.label_corner_radius),
                        valueText = "${config.cornerRadiusDp.roundToInt()} dp",
                        value = config.cornerRadiusDp,
                        range = 14f..28f,
                        onValueChange = onCornerRadiusChange,
                        tag = "slider_corner_radius"
                    )
                }
            }
        }

        // Custom Cover via Zero-Permission Android Photo Picker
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
                    FilledTonalButton(
                        onClick = onPickCustomCover,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("pick_cover_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Image,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(text = stringResource(R.string.btn_pick_cover))
                    }

                    if (config.customCoverUri != null) {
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
private fun ToneOptionCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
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
private fun SliderControlRow(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    tag: String
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary
            )
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = range,
            modifier = Modifier.testTag(tag)
        )
    }
}
