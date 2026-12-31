/*
 * Copyright (C) 2026 Christophe Michel
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * This file is part of US Football Replay Guide.
 *
 * US Football Replay Guide is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * US Football Replay Guide is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with US Football Replay Guide. If not, see <https://www.gnu.org/licenses/>.
 */

package com.usfootballreplayguide.app.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import com.usfootballreplayguide.app.platform.RequestDigestPermission
import com.usfootballreplayguide.app.ui.AppIcons
import com.usfootballreplayguide.app.ui.Formatting
import com.usfootballreplayguide.app.ui.Strings
import com.usfootballreplayguide.core.data.settings.ActionDigestMinimum
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.state.collectAsState()
    val settings = uiState.settings
    RequestDigestPermission(
        enabled = uiState.loaded && settings.digestEnabled,
        onDenied = { viewModel.setDigestEnabled(false) },
    )

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(Strings.settings) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(AppIcons.ArrowBack, contentDescription = Strings.back)
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            SettingCard {
                SwitchRow(
                    title = Strings.settingsDigestTitle,
                    subtitle = Strings.settingsDigestSubtitle,
                    checked = settings.digestEnabled,
                    onCheckedChange = viewModel::setDigestEnabled,
                )

                if (settings.digestEnabled) {
                    val clampedHour = settings.digestHour.coerceIn(MIN_DIGEST_HOUR, MAX_DIGEST_HOUR)
                    var draftHour by remember(clampedHour) {
                        mutableFloatStateOf(clampedHour.toFloat())
                    }
                    LabelledSlider(
                        title = Strings.settingsDigestHour,
                        value = Formatting.hourLabel(draftHour.roundToInt()),
                        position = draftHour,
                        range = MIN_DIGEST_HOUR.toFloat()..MAX_DIGEST_HOUR.toFloat(),
                        steps = MAX_DIGEST_HOUR - MIN_DIGEST_HOUR - 1,
                        onChange = { draftHour = it },
                        onChangeFinished = { viewModel.setDigestHour(draftHour.roundToInt()) },
                    )
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = Strings.settingsActionThreshold,
                            style = MaterialTheme.typography.bodyLarge,
                        )
                        Text(
                            text = Strings.settingsActionThresholdSubtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            ActionDigestMinimum.entries.forEach { option ->
                                FilterChip(
                                    selected = settings.actionDigestMinimum == option,
                                    onClick = { viewModel.setActionDigestMinimum(option) },
                                    label = {
                                        Text(Strings.actionDigestMinimumLabel(option))
                                    },
                                )
                            }
                        }
                    }
                }
            }

            SettingCard {
                Text(
                    text = Strings.settingsDataSourceTitle,
                    style = MaterialTheme.typography.titleMedium,
                )
                val linkColor = MaterialTheme.colorScheme.primary
                val sourceDescription = remember(linkColor) {
                    buildAnnotatedString {
                        append(Strings.settingsDataSourcePrefix)
                        withLink(
                            LinkAnnotation.Url(
                                url = Strings.settingsDataSourceLinkUrl,
                                styles = TextLinkStyles(
                                    style = SpanStyle(
                                        color = linkColor,
                                        textDecoration = TextDecoration.Underline,
                                    ),
                                ),
                            ),
                        ) {
                            append(Strings.settingsDataSourceLinkLabel)
                        }
                        append(Strings.settingsDataSourceSuffix)
                    }
                }
                Text(
                    text = sourceDescription,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                MetadataRow(
                    label = Strings.settingsDataLastDownloadedLabel,
                    value = uiState.feedMetadata?.fetchedAt?.let { Formatting.dayAndTime(it) }
                        ?: Strings.settingsDataTimestampUnavailable,
                )
                MetadataRow(
                    label = Strings.settingsDataLastGeneratedLabel,
                    value = uiState.feedMetadata?.generatedAt?.let { Formatting.dayAndTime(it) }
                        ?: Strings.settingsDataTimestampUnavailable,
                )
            }
        }
    }
}

/**
 * Earliest and latest local hours selectable for the morning digest.
 *
 * Night games (TNF/SNF/MNF/Saturday) are published by nflverse at 06:33 Paris time and deployed
 * around 06:47–07:25; starting at 08:00 keeps the digest reliable after the overnight batch.
 */
internal const val MIN_DIGEST_HOUR = 8
internal const val MAX_DIGEST_HOUR = 12

@Composable
private fun MetadataRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun SettingCard(content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content,
        )
    }
}

@Composable
private fun SwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(
                value = checked,
                role = Role.Switch,
                onValueChange = onCheckedChange,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 16.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}

@Composable
private fun LabelledSlider(
    title: String,
    value: String,
    position: Float,
    range: ClosedFloatingPointRange<Float>,
    steps: Int,
    onChange: (Float) -> Unit,
    onChangeFinished: () -> Unit,
    subtitle: String? = null,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Text(value, style = MaterialTheme.typography.titleMedium)
        }
        subtitle?.let {
            Text(
                text = it,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Slider(
            value = position,
            onValueChange = onChange,
            onValueChangeFinished = onChangeFinished,
            valueRange = range,
            steps = steps,
        )
    }
}
