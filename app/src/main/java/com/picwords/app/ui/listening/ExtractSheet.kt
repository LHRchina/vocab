package com.picwords.app.ui.listening

import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.picwords.app.R
import com.picwords.app.data.ai.AiFailure
import com.picwords.app.data.ai.WordExtractor
import com.picwords.app.ui.InAppLanguage
import com.picwords.app.ui.LevelChip
import com.picwords.app.ui.common.plainExample

/** How much of the screen the sheet takes, so that a long list has room and the sheet never changes height. */
private val SHEET_HEIGHT = 0.92f

/**
 * Picks words out of the subtitles of the episode being played: GLM reads them and lists the words of a CEFR
 * level, the user ticks the ones to learn and may type their own, and the cards are added to a deck.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExtractSheet(
    vm: ExtractViewModel,
    /** What a deck made for this episode is called. */
    newDeckName: String,
    onDismiss: () -> Unit,
    onOpenDeck: (deckId: Long) -> Unit,
    onOpenSettings: () -> Unit,
) {
    LaunchedEffect(Unit) { vm.onOpened() }
    val state by vm.ui.collectAsStateWithLifecycle()
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        // The sheet composes in a window of its own, without the app's language unless it is handed down.
        InAppLanguage {
            Column(Modifier.fillMaxWidth().fillMaxHeight(SHEET_HEIGHT).imePadding()) {
                Row(
                    Modifier.fillMaxWidth().padding(start = 20.dp, top = 4.dp, end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Outlined.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(10.dp))
                    Text(stringResource(R.string.extract_action), style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.weight(1f))
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = stringResource(R.string.extract_close))
                    }
                }
                if (state.step == ExtractStep.ADDED) {
                    AddedPanel(state, Modifier.weight(1f), onDone = onDismiss, onOpenDeck = onOpenDeck, onSkipImages = vm::skipImages)
                } else {
                    Column(Modifier.padding(horizontal = 20.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            for (level in WordExtractor.LEVELS) {
                                FilterChip(
                                    selected = level == state.level,
                                    onClick = { vm.setLevel(level) },
                                    label = { Text("$level+") },
                                    enabled = !state.settled,
                                )
                            }
                        }
                        DeckPicker(state, newDeckName, onSelect = vm::setDeck)
                        TypedField(state, vm)
                    }
                    HorizontalDivider()
                    Column(Modifier.fillMaxWidth().weight(1f)) {
                        if (state.words.isEmpty()) Spacer(Modifier.weight(1f)) else WordList(state, vm, Modifier.weight(1f))
                        if (state.knownCount > 0) {
                            Text(
                                text = pluralStringResource(R.plurals.extract_known, state.knownCount, state.knownCount),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                            )
                        }
                        when (state.step) {
                            ExtractStep.IDLE -> {
                                if (state.words.isEmpty()) Hint(stringResource(R.string.extract_hint))
                                StartButton(stringResource(R.string.extract_start), onClick = vm::extract)
                            }
                            ExtractStep.WORKING -> Working(stringResource(R.string.extract_working, state.level + "+"))
                            ExtractStep.FAILED -> Failure(state, onOpenSettings, onRetry = vm::extract)
                            ExtractStep.READY -> if (state.words.isEmpty()) Hint(stringResource(R.string.extract_none, state.level + "+"))
                            ExtractStep.ADDED -> Unit
                        }
                        if (state.step != ExtractStep.FAILED && (state.failure != null || state.needsKey)) Failure(state, onOpenSettings)
                        if (state.step == ExtractStep.READY && state.words.isNotEmpty()) AddBar(state, newDeckName, vm)
                    }
                }
            }
        }
    }
}

/** The words to pick from, under a box that picks or drops them all at once. */
@Composable
private fun WordList(state: ExtractUiState, vm: ExtractViewModel, modifier: Modifier) {
    Column(modifier) {
        if (state.step == ExtractStep.READY) {
            // The whole row, the label included, takes the place of the checkbox.
            Row(
                Modifier
                    .fillMaxWidth()
                    .toggleable(value = state.allPicked, role = Role.Checkbox, onValueChange = vm::pickAll)
                    .padding(start = 4.dp, end = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(checked = state.allPicked, onCheckedChange = null)
                Text(stringResource(R.string.extract_pick_all), style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.weight(1f))
                Text(
                    text = pluralStringResource(R.plurals.extract_picked, state.pickedCount, state.pickedCount),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            HorizontalDivider()
        }
        LazyColumn(Modifier.fillMaxWidth().weight(1f)) {
            items(state.words, key = { it.word }) { entry ->
                WordRow(entry, onToggle = { vm.toggle(entry) }, onRetry = { vm.retry(entry) }, onRemove = { vm.remove(entry) })
                HorizontalDivider(Modifier.padding(start = 56.dp))
            }
            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

/** One word of the list: ticking the row picks it or drops it; one whose card is still being written cannot be. */
@Composable
private fun WordRow(entry: ExtractWord, onToggle: () -> Unit, onRetry: () -> Unit, onRemove: () -> Unit) {
    val ready = entry.card != null
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(enabled = ready, onClick = onToggle)
            .padding(start = 4.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Checkbox(checked = entry.picked, enabled = ready, onCheckedChange = { onToggle() })
        Column(Modifier.weight(1f).padding(top = 10.dp, end = 8.dp, bottom = 8.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = entry.word,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                entry.card?.let { card ->
                    LevelChip(card.level)
                    LevelChip(card.pos)
                }
                if (entry.manual) {
                    Text(
                        text = stringResource(R.string.extract_manual),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            entry.card?.let { card ->
                if (card.meaning.isNotBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(card.meaning, style = MaterialTheme.typography.bodyMedium)
                }
                if (card.example.isNotBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = plainExample(card.example),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            when {
                entry.pending -> {
                    Spacer(Modifier.height(6.dp))
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.extract_manual_pending),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                entry.failed -> Text(
                    text = stringResource(R.string.extract_manual_failed),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
        when {
            entry.failed -> {
                IconButton(onClick = onRetry) { Icon(Icons.Default.Refresh, contentDescription = stringResource(R.string.extract_retry)) }
                IconButton(onClick = onRemove) { Icon(Icons.Default.Close, contentDescription = stringResource(R.string.extract_remove)) }
            }
            // A word the user typed can be taken off the list again; one GLM picked is simply not ticked.
            entry.manual && !entry.pending ->
                IconButton(onClick = onRemove) { Icon(Icons.Default.Close, contentDescription = stringResource(R.string.extract_remove)) }
        }
    }
}

/** The deck the words go to: one of the existing ones, or a new one named after the episode. */
@Composable
private fun DeckPicker(state: ExtractUiState, newDeckName: String, onSelect: (Long?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val chosen = state.decks.firstOrNull { it.id == state.deckId }?.name ?: stringResource(R.string.extract_deck_new, newDeckName)
    Box {
        Column {
            Text(
                text = stringResource(R.string.extract_deck),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(4.dp))
            OutlinedButton(
                onClick = { open = true },
                enabled = !state.settled,
                contentPadding = PaddingValues(horizontal = 12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                // The name takes the whole width, as deck names are long.
                Text(chosen, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Icon(Icons.Default.ArrowDropDown, contentDescription = null)
            }
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.extract_deck_new, newDeckName), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                onClick = {
                    open = false
                    onSelect(null)
                },
            )
            for (deck in state.decks) {
                DropdownMenuItem(
                    text = { Text(deck.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    onClick = {
                        open = false
                        onSelect(deck.id)
                    },
                )
            }
        }
    }
}

/** A word or phrase the user wants although GLM did not list it; its card is written while it is on the list. */
@Composable
private fun TypedField(state: ExtractUiState, vm: ExtractViewModel) {
    OutlinedTextField(
        value = state.typed,
        onValueChange = vm::setTyped,
        modifier = Modifier.fillMaxWidth(),
        label = { Text(stringResource(R.string.extract_typed_hint)) },
        singleLine = true,
        enabled = !state.settled,
        supportingText = if (state.typedExists) {
            { Text(stringResource(R.string.extract_typed_exists), color = MaterialTheme.colorScheme.error) }
        } else {
            null
        },
        trailingIcon = {
            IconButton(onClick = vm::addTyped, enabled = state.typed.isNotBlank() && !state.settled) {
                Icon(Icons.Default.Add, contentDescription = stringResource(R.string.extract_typed_add))
            }
        },
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, autoCorrect = false, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { vm.addTyped() }),
    )
}

@Composable
private fun Hint(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 16.dp),
    )
}

@Composable
private fun StartButton(label: String, onClick: () -> Unit) {
    Button(onClick = onClick, modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp)) {
        Icon(Icons.Outlined.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(label)
    }
}

@Composable
private fun Working(text: String) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
        Spacer(Modifier.width(12.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Why the last request failed, and what can be done: ask again, or set the key up first. */
@Composable
private fun Failure(state: ExtractUiState, onOpenSettings: () -> Unit, onRetry: (() -> Unit)? = null) {
    val text = when (state.failure) {
        AiFailure.API -> stringResource(R.string.ai_failed_api, state.failureDetail ?: "")
        AiFailure.TRUNCATED -> stringResource(R.string.ai_failed_truncated)
        AiFailure.NETWORK -> stringResource(R.string.ai_failed_network)
        AiFailure.PARSE -> stringResource(R.string.ai_failed_parse)
        null -> ""
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        if (text.isNotBlank()) {
            Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
            Spacer(Modifier.height(8.dp))
        }
        when {
            state.needsKey -> TextButton(onClick = onOpenSettings) { Text(stringResource(R.string.extract_need_key)) }
            onRetry != null -> Button(onClick = onRetry) { Text(stringResource(R.string.extract_retry)) }
        }
    }
}

@Composable
private fun AddBar(state: ExtractUiState, newDeckName: String, vm: ExtractViewModel) {
    Surface(tonalElevation = 3.dp, modifier = Modifier.fillMaxWidth()) {
        Button(
            onClick = { vm.addToDeck(newDeckName) },
            enabled = state.pickedCount > 0 && !state.writing,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
        ) {
            Text(stringResource(R.string.extract_add, state.pickedCount))
        }
    }
}

/** What was added, with the illustrations being drawn for it, and ways on to the deck or back to the episode. */
@Composable
private fun AddedPanel(
    state: ExtractUiState,
    modifier: Modifier,
    onDone: () -> Unit,
    onOpenDeck: (deckId: Long) -> Unit,
    onSkipImages: () -> Unit,
) {
    val added = state.added ?: return
    Column(
        modifier.padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            Icons.Default.CheckCircle,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(56.dp),
        )
        Spacer(Modifier.height(16.dp))
        Text(
            text = pluralStringResource(R.plurals.extract_added, added.cards.size, added.cards.size, added.deckName),
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(12.dp))
        val done = state.imagesDone
        when {
            done == null -> Unit
            done < added.cards.size -> {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.extract_images, done, added.cards.size),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                TextButton(onClick = onSkipImages) { Text(stringResource(R.string.extract_images_skip)) }
            }
            else -> Text(
                text = stringResource(R.string.extract_images_done),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(24.dp))
        Button(onClick = onDone) { Text(stringResource(R.string.extract_done)) }
        TextButton(onClick = {
            onDone()
            onOpenDeck(added.deckId)
        }) { Text(stringResource(R.string.extract_open_deck)) }
    }
}
