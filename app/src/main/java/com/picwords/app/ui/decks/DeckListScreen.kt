package com.picwords.app.ui.decks

import androidx.annotation.StringRes
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.picwords.app.R
import com.picwords.app.data.DeckOverview
import com.picwords.app.data.db.CardEntity
import com.picwords.app.data.db.DeckEntity
import com.picwords.app.ui.ConfirmDialog
import com.picwords.app.ui.TextInputDialog
import com.picwords.app.ui.appViewModel
import com.picwords.app.ui.common.CountKind
import com.picwords.app.ui.common.Illustration
import com.picwords.app.ui.common.LetterTile
import com.picwords.app.ui.common.countColor
import com.picwords.app.ui.common.formatDuration
import com.picwords.app.ui.theme.AppBarBlue
import com.picwords.app.ui.theme.FabBlue
import com.picwords.app.ui.theme.GoodGreen

/** The deck list, laid out like AnkiDroid's: a blue app bar with the due count, deck rows and an add button. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeckListScreen(
    onOpenDrawer: () -> Unit,
    onStudy: (deckId: Long) -> Unit,
    onAddWord: (deckId: Long) -> Unit,
    onBrowse: () -> Unit,
    vm: DeckListViewModel = appViewModel { DeckListViewModel(it) },
) {
    val state by vm.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current.applicationContext
    var menuOpen by remember { mutableStateOf(false) }
    var dialog by remember { mutableStateOf<DeckDialog?>(null) }

    val subtitle = if (state.dueToday > 0) {
        pluralStringResource(R.plurals.cards_due, state.dueToday, state.dueToday)
    } else {
        stringResource(R.string.all_done)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(stringResource(R.string.app_name), style = MaterialTheme.typography.titleLarge)
                        Text(subtitle, style = MaterialTheme.typography.titleSmall)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onOpenDrawer) {
                        Icon(Icons.Default.Menu, contentDescription = stringResource(R.string.nav_open_drawer))
                    }
                },
                actions = {
                    IconButton(onClick = onBrowse) {
                        Icon(Icons.Default.Search, contentDescription = stringResource(R.string.search))
                    }
                    Box {
                        IconButton(onClick = { menuOpen = true }) {
                            Icon(Icons.Default.MoreVert, contentDescription = stringResource(R.string.more_options))
                        }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.new_deck)) },
                                onClick = {
                                    menuOpen = false
                                    dialog = DeckDialog.NewDeck
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.restore_bundled)) },
                                onClick = {
                                    menuOpen = false
                                    vm.importBundled(context)
                                },
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = AppBarBlue,
                    titleContentColor = Color.White,
                    navigationIconContentColor = Color.White,
                    actionIconContentColor = Color.White,
                ),
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { onAddWord(state.firstDeckId) },
                containerColor = FabBlue,
                contentColor = Color.White,
            ) {
                Icon(Icons.Default.Add, contentDescription = stringResource(R.string.add_word))
            }
        },
    ) { padding ->
        when {
            // A spinner while the database loads; the caption only while the bundled vocabulary is being imported.
            state.seeded != true -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator()
                    if (state.seeded == false) {
                        Spacer(Modifier.height(16.dp))
                        Text(stringResource(R.string.seeding), style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
            state.decks.isEmpty() -> Box(
                Modifier.fillMaxSize().padding(padding).padding(32.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(R.string.no_decks),
                    style = MaterialTheme.typography.bodyLarge,
                    textAlign = TextAlign.Center,
                )
            }
            else -> LazyColumn(Modifier.fillMaxSize(), contentPadding = padding) {
                items(state.decks, key = { it.overview.deck.id }) { deck ->
                    DeckRow(
                        deck = deck,
                        onClick = { onStudy(deck.overview.deck.id) },
                        onRename = { dialog = DeckDialog.Rename(deck.overview.deck) },
                        onReset = { dialog = DeckDialog.Reset(deck.overview.deck) },
                        onDelete = { dialog = DeckDialog.Delete(deck.overview.deck, deck.totalCount) },
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
                item { TodayFooter(state.studiedToday, state.timeTodayMs) }
            }
        }
    }

    when (val current = dialog) {
        null -> Unit
        DeckDialog.NewDeck -> TextInputDialog(
            title = stringResource(R.string.new_deck),
            placeholder = stringResource(R.string.deck_name_hint),
            onDismiss = { dialog = null },
            onConfirm = {
                vm.createDeck(it)
                dialog = null
            },
        )
        is DeckDialog.Rename -> TextInputDialog(
            title = stringResource(R.string.rename_deck),
            initial = current.deck.name,
            onDismiss = { dialog = null },
            onConfirm = {
                vm.renameDeck(current.deck.id, it)
                dialog = null
            },
        )
        is DeckDialog.Reset -> ConfirmDialog(
            title = stringResource(R.string.reset_deck_progress),
            text = stringResource(R.string.reset_deck_confirm, current.deck.name),
            onDismiss = { dialog = null },
            onConfirm = {
                vm.resetDeck(current.deck.id)
                dialog = null
            },
            destructive = true,
        )
        is DeckDialog.Delete -> ConfirmDialog(
            title = stringResource(R.string.delete_deck),
            text = pluralStringResource(R.plurals.delete_deck_confirm, current.cardCount, current.deck.name, current.cardCount),
            onDismiss = { dialog = null },
            onConfirm = {
                vm.deleteDeck(context, current.deck.id)
                dialog = null
            },
            destructive = true,
        )
    }
}

private sealed interface DeckDialog {
    data object NewDeck : DeckDialog
    data class Rename(val deck: DeckEntity) : DeckDialog
    data class Reset(val deck: DeckEntity) : DeckDialog
    data class Delete(val deck: DeckEntity, val cardCount: Int) : DeckDialog
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DeckRow(
    deck: DeckUi,
    onClick: () -> Unit,
    onRename: () -> Unit,
    onReset: () -> Unit,
    onDelete: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    Box {
        ListItem(
            headlineContent = {
                Text(deck.overview.deck.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            },
            // Counts sit under the name rather than beside it, so long names keep the full width of the row.
            supportingContent = { DeckCounts(deck.overview, deck.totalCount) },
            leadingContent = { DeckCover(deck) },
            modifier = Modifier.combinedClickable(onClick = onClick, onLongClick = { menuOpen = true }),
        )
        // Long-press opens the same actions AnkiDroid keeps in its deck options.
        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
            DropdownMenuItem(text = { Text(stringResource(R.string.rename_deck)) }, onClick = { menuOpen = false; onRename() })
            DropdownMenuItem(text = { Text(stringResource(R.string.reset_deck_progress)) }, onClick = { menuOpen = false; onReset() })
            DropdownMenuItem(text = { Text(stringResource(R.string.delete_deck)) }, onClick = { menuOpen = false; onDelete() })
        }
    }
}

/** A small mosaic of the deck's pictures, or its initial when no card has one. */
@Composable
private fun DeckCover(deck: DeckUi) {
    val shape = RoundedCornerShape(16.dp)
    Box(Modifier.size(64.dp).clip(shape)) {
        val covers = deck.covers
        when (covers.size) {
            0 -> LetterTile(deck.overview.deck.name, Modifier.fillMaxSize())
            1 -> Illustration(covers[0].illustration, covers[0].word, Modifier.fillMaxSize(), shape = RectangleShape)
            else -> Column(Modifier.fillMaxSize()) {
                Row(Modifier.fillMaxSize().weight(1f)) {
                    covers.getOrNull(0)?.let { CoverTile(it) }
                    covers.getOrNull(1)?.let { CoverTile(it) }
                }
                Row(Modifier.fillMaxSize().weight(1f)) {
                    covers.getOrNull(2)?.let { CoverTile(it) }
                    covers.getOrNull(3)?.let { CoverTile(it) }
                }
            }
        }
    }
}

@Composable
private fun RowScope.CoverTile(card: CardEntity) {
    Illustration(card.illustration, card.word, Modifier.weight(1f).fillMaxSize(), shape = RectangleShape)
}

/** "34 cards", then today's new, learning and due counts in AnkiDroid's colours; zero counts are left out. */
@Composable
private fun DeckCounts(deck: DeckOverview, totalCount: Int) {
    val shown = listOf(
        CountKind.NEW to deck.newCount,
        CountKind.LEARN to deck.learnCount,
        CountKind.DUE to deck.dueCount,
    ).filter { it.second > 0 }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = pluralStringResource(R.plurals.deck_card_count, totalCount, totalCount),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        for ((kind, count) in shown) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = count.toString(),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = countColor(kind),
                )
                Text(
                    text = stringResource(kind.labelRes()),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (shown.isEmpty()) {
            Icon(
                Icons.Default.CheckCircle,
                contentDescription = stringResource(R.string.all_done),
                tint = GoodGreen,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@StringRes
private fun CountKind.labelRes(): Int = when (this) {
    CountKind.NEW -> R.string.count_new
    CountKind.LEARN -> R.string.count_learn
    CountKind.DUE -> R.string.count_due
}

@Composable
private fun TodayFooter(studied: Int, timeMs: Long) {
    val text = if (studied == 0) {
        stringResource(R.string.studied_nothing_today)
    } else {
        pluralStringResource(R.plurals.studied_today, studied, studied, formatDuration(timeMs))
    }
    Box(Modifier.fillMaxWidth().padding(vertical = 20.dp, horizontal = 16.dp), contentAlignment = Alignment.Center) {
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
