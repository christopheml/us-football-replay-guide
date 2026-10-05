package com.nflmustwatch.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.nflmustwatch.core.model.Highlight
import com.nflmustwatch.core.text.Labels

/** The reasons behind a rating, as tonal chips. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HighlightChips(
    highlights: List<Highlight>,
    modifier: Modifier = Modifier,
    max: Int = Int.MAX_VALUE,
    containerColor: Color? = null,
    contentColor: Color? = null,
) {
    if (highlights.isEmpty()) return
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        highlights.take(max).forEach { highlight ->
            Surface(
                shape = MaterialTheme.shapes.small,
                color = containerColor ?: MaterialTheme.colorScheme.surfaceContainerHighest,
                contentColor = contentColor ?: MaterialTheme.colorScheme.onSurfaceVariant,
            ) {
                Text(
                    text = Labels.highlight(highlight),
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(PaddingValues(horizontal = 10.dp, vertical = 6.dp)),
                )
            }
        }
    }
}
