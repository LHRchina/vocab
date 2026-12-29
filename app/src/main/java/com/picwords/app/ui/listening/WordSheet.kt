package com.picwords.app.ui.listening

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.picwords.app.R
import com.picwords.app.ui.InAppLanguage
import com.picwords.app.ui.LevelChip
import com.picwords.app.ui.SpeakerButton
import com.picwords.app.ui.common.ExampleSentence
import com.picwords.app.ui.common.Illustration

/** A tapped word: its card, or an offer to add the word when it is on none. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WordSheet(
    lookup: Lookup,
    onDismiss: () -> Unit,
    onOpenCard: (cardId: Long) -> Unit,
    onAddWord: (word: String) -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        // The sheet composes in a window of its own, without the app's language unless it is handed down.
        InAppLanguage {
            Column(
                Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(start = 20.dp, end = 20.dp, bottom = 32.dp),
            ) {
                val card = lookup.card
                if (card == null) {
                    WordHeading(lookup.word)
                    lookup.line?.let { line ->
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = stringResource(R.string.lookup_in_line),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = line.text,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.height(16.dp))
                    Text(stringResource(R.string.lookup_not_found), style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(16.dp))
                    Button(onClick = { onAddWord(lookup.word) }, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.lookup_add))
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        Illustration(
                            card.illustration,
                            card.word,
                            Modifier.size(104.dp),
                            shape = RoundedCornerShape(20.dp),
                        )
                        Column(Modifier.weight(1f)) {
                            WordHeading(card.word)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                LevelChip(card.level)
                                LevelChip(card.pos)
                            }
                            if (card.phonetic.isNotBlank()) {
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = card.phonetic,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    Text(
                        text = card.meaning,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    if (card.tip.isNotBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Text(card.tip, style = MaterialTheme.typography.bodyMedium)
                    }
                    if (card.example.isNotBlank()) {
                        Spacer(Modifier.height(16.dp))
                        ExampleSentence(card)
                    }
                    Spacer(Modifier.height(16.dp))
                    FilledTonalButton(onClick = { onOpenCard(card.id) }, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.lookup_open))
                    }
                }
            }
        }
    }
}

/** The word with the button that reads it aloud. */
@Composable
private fun WordHeading(word: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = word,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f),
        )
        SpeakerButton(word)
    }
}
