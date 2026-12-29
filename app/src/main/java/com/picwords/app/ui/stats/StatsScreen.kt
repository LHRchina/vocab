package com.picwords.app.ui.stats

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.picwords.app.R
import com.picwords.app.ui.appViewModel
import com.picwords.app.ui.common.formatDuration
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/** Today's numbers, a two-week chart of reviews and how far each deck has progressed. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatsScreen(onBack: () -> Unit, vm: StatsViewModel = appViewModel { StatsViewModel(it) }) {
    val state by vm.ui.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                },
                title = { Text(stringResource(R.string.nav_stats)) },
            )
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Panel {
                Text(stringResource(R.string.today), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth()) {
                    StatTile(stringResource(R.string.reviewed), state.reviewedToday.toString(), Modifier.weight(1f))
                    StatTile(stringResource(R.string.again_count), state.againToday.toString(), Modifier.weight(1f))
                    StatTile(
                        stringResource(R.string.retention),
                        state.retentionPercent?.let { stringResource(R.string.percent, it) } ?: "—",
                        Modifier.weight(1f),
                    )
                    StatTile(stringResource(R.string.time_spent), formatDuration(state.timeTodayMs), Modifier.weight(1f))
                }
            }

            Panel {
                Text(stringResource(R.string.last_14_days), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(12.dp))
                BarChart(counts = state.days.map { it.count })
                Spacer(Modifier.height(4.dp))
                Row(Modifier.fillMaxWidth()) {
                    for (day in state.days) {
                        Text(
                            text = day.day.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault()),
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                val first = state.days.firstOrNull()?.day
                val last = state.days.lastOrNull()?.day
                if (first != null && last != null) {
                    val format = DateTimeFormatter.ofPattern("M/d")
                    Text(
                        text = "${first.format(format)} – ${last.format(format)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Panel {
                Text(stringResource(R.string.deck_progress_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(8.dp))
                DeckProgressHeader()
                for (row in state.decks) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    ProgressLine(row.name, listOf(row.new.toString(), row.learning.toString(), (row.young + row.mature).toString()))
                }
            }
        }
    }
}

@Composable
private fun Panel(content: @Composable () -> Unit) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp)) { content() }
    }
}

@Composable
private fun StatTile(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** One bar per day; today's bar is highlighted. */
@Composable
private fun BarChart(counts: List<Int>) {
    val barColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
    val todayColor = MaterialTheme.colorScheme.primary
    Canvas(Modifier.fillMaxWidth().height(160.dp)) {
        val tallest = (counts.maxOrNull() ?: 0).coerceAtLeast(1)
        val slot = size.width / counts.size
        val barWidth = slot * 0.56f
        val radius = CornerRadius(6.dp.toPx())
        counts.forEachIndexed { index, count ->
            val barHeight = size.height * count / tallest
            drawRoundRect(
                color = if (index == counts.lastIndex) todayColor else barColor,
                topLeft = Offset(index * slot + (slot - barWidth) / 2, size.height - barHeight),
                size = Size(barWidth, barHeight),
                cornerRadius = radius,
            )
        }
    }
}

@Composable
private fun DeckProgressHeader() {
    val style = MaterialTheme.typography.labelMedium
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Text(stringResource(R.string.nav_decks), style = style, color = color, modifier = Modifier.weight(2.2f))
        Text(stringResource(R.string.count_new), style = style, color = color, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
        Text(stringResource(R.string.count_learn), style = style, color = color, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
        Text(stringResource(R.string.state_review), style = style, color = color, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
    }
}

@Composable
private fun ProgressLine(name: String, values: List<String>) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Text(name, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(2.2f))
        for (value in values) {
            Text(value, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
        }
    }
}
