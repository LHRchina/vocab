package com.picwords.app.ui.listening

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.picwords.app.R
import com.picwords.app.data.db.EpisodeEntity
import com.picwords.app.ui.ConfirmDialog
import com.picwords.app.ui.appViewModel
import com.picwords.app.ui.common.formatDuration
import com.picwords.app.ui.theme.FabBlue

/** The episodes of the listening module: what they are, how long they run and how far each was heard. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ListeningScreen(
    invitation: String? = null,
    onBack: () -> Unit,
    onOpenEpisode: (episodeId: Long) -> Unit,
    onImport: () -> Unit,
    vm: ListeningViewModel = appViewModel { ListeningViewModel(it) },
) {
    val state by vm.ui.collectAsStateWithLifecycle()
    val context = LocalContext.current.applicationContext
    var menuOpen by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<EpisodeEntity?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                },
                title = { Text(stringResource(R.string.nav_listening)) },
                actions = {
                    SyncAction(invitation)
                    Box {
                        IconButton(onClick = { menuOpen = true }) {
                            Icon(Icons.Default.MoreVert, contentDescription = stringResource(R.string.more_options))
                        }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.listening_restore)) },
                                onClick = {
                                    menuOpen = false
                                    vm.restoreBundled(context)
                                },
                            )
                        }
                    }
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = onImport,
                containerColor = FabBlue,
                contentColor = Color.White,
            ) {
                Icon(Icons.Default.Add, contentDescription = stringResource(R.string.listening_import))
            }
        },
    ) { padding ->
        when {
            // A spinner while the bundled episodes are still being imported at the first start.
            !state.seeded && state.episodes.isEmpty() -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            state.episodes.isEmpty() -> Box(
                Modifier.fillMaxSize().padding(padding).padding(32.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(R.string.listening_empty),
                    style = MaterialTheme.typography.bodyLarge,
                    textAlign = TextAlign.Center,
                )
            }
            else -> LazyColumn(Modifier.fillMaxSize(), contentPadding = padding) {
                items(state.episodes, key = { it.episode.id }) { item ->
                    EpisodeRow(
                        item,
                        onClick = { onOpenEpisode(item.episode.id) },
                        onDelete = { deleting = item.episode },
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
                // Clears the floating action button.
                item { Spacer(Modifier.height(88.dp)) }
            }
        }
    }

    deleting?.let { episode ->
        ConfirmDialog(
            title = stringResource(R.string.listening_delete_episode),
            text = stringResource(R.string.listening_delete_confirm, episode.title),
            onDismiss = { deleting = null },
            onConfirm = {
                vm.delete(episode)
                deleting = null
            },
            destructive = true,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun EpisodeRow(item: EpisodeUi, onClick: () -> Unit, onDelete: () -> Unit) {
    val episode = item.episode
    var menuOpen by remember { mutableStateOf(false) }
    Box {
        ListItem(
            headlineContent = {
                Text(episode.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            },
            supportingContent = {
                Column {
                    if (episode.series.isNotBlank()) {
                        Text(
                            text = episode.series,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(2.dp))
                    }
                    Text(episodeMeta(episode, item.lineCount), style = MaterialTheme.typography.bodySmall)
                    // The bar appears once something was heard; at nothing it would only show a dot.
                    if (episode.durationMs > 0L && episode.positionMs > 0L) {
                        Spacer(Modifier.height(8.dp))
                        LinearProgressIndicator(
                            progress = { episode.progress },
                            modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
                            trackColor = MaterialTheme.colorScheme.outlineVariant,
                        )
                    }
                }
            },
            leadingContent = { ProgressBadge(episode) },
            // Long-press is where deleting an episode lives, as with decks.
            modifier = Modifier.combinedClickable(onClick = onClick, onLongClick = { menuOpen = true }),
        )
        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.listening_delete_episode)) },
                onClick = {
                    menuOpen = false
                    onDelete()
                },
            )
        }
    }
}

/** "10:46 · 102 lines · Heard up to 3:20", leaving out what the episode does not have. */
@Composable
private fun episodeMeta(episode: EpisodeEntity, lineCount: Int): String {
    val parts = buildList {
        if (episode.durationMs > 0L) add(formatDuration(episode.durationMs))
        when {
            lineCount > 0 -> add(pluralStringResource(R.plurals.line_count, lineCount, lineCount))
            episode.positionMs > 0L || episode.durationMs > 0L -> add(stringResource(R.string.listening_no_subtitles))
        }
        when {
            episode.finished -> add(stringResource(R.string.listening_finished))
            episode.positionMs > 0L -> add(stringResource(R.string.listening_position, formatDuration(episode.positionMs)))
        }
    }
    return parts.joinToString(" · ")
}

/** A ring showing how much was heard, around a play mark, or a tick once the episode is finished. */
@Composable
private fun ProgressBadge(episode: EpisodeEntity) {
    Box(Modifier.size(52.dp), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(
            progress = { episode.progress },
            modifier = Modifier.fillMaxSize(),
            strokeWidth = 3.dp,
            trackColor = MaterialTheme.colorScheme.outlineVariant,
        )
        Icon(
            imageVector = if (episode.finished) Icons.Default.Check else Icons.Default.PlayArrow,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(24.dp),
        )
    }
}
