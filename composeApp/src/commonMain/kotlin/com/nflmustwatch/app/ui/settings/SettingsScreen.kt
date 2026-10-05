package com.nflmustwatch.app.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.nflmustwatch.app.platform.RequestDigestPermission
import com.nflmustwatch.app.ui.AppIcons
import com.nflmustwatch.app.ui.Formatting
import com.nflmustwatch.app.ui.Strings
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val settings by viewModel.state.collectAsState()
    RequestDigestPermission(enabled = settings.digestEnabled)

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
                    title = Strings.settingsSpoilerTitle,
                    subtitle = Strings.settingsSpoilerSubtitle,
                    checked = settings.spoilerFree,
                    onCheckedChange = viewModel::setSpoilerFree,
                )
            }

            SettingCard {
                SwitchRow(
                    title = Strings.settingsDigestTitle,
                    subtitle = Strings.settingsDigestSubtitle,
                    checked = settings.digestEnabled,
                    onCheckedChange = viewModel::setDigestEnabled,
                )

                if (settings.digestEnabled) {
                    LabelledSlider(
                        title = Strings.settingsDigestHour,
                        value = Formatting.hourLabel(settings.digestHour),
                        position = settings.digestHour.toFloat(),
                        range = 5f..12f,
                        steps = 6,
                        onChange = { viewModel.setDigestHour(it.roundToInt()) },
                    )
                    LabelledSlider(
                        title = Strings.settingsThreshold,
                        subtitle = Strings.settingsThresholdSubtitle,
                        value = settings.digestThreshold.toString(),
                        position = settings.digestThreshold.toFloat(),
                        range = 30f..90f,
                        // Unstepped, so the default can sit on a tier floor that is not a
                        // multiple of five.
                        steps = 0,
                        onChange = { viewModel.setThreshold(it.roundToInt()) },
                    )
                }
            }

            Text(
                text = Strings.settingsAbout,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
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
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f).padding(end = 16.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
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
            valueRange = range,
            steps = steps,
        )
    }
}
