package com.picwords.app.ui.common

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.picwords.app.data.db.CardEntity
import com.picwords.app.ui.SpeakerButton

/** The example sentence with the word highlighted, its translation, and a button that reads it aloud. */
@Composable
fun ExampleSentence(card: CardEntity, modifier: Modifier = Modifier) {
    val highlight = MaterialTheme.colorScheme.primary
    val sentence = remember(card.example, card.word) { buildExample(card.example, card.word, highlight) }
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(sentence, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                SpeakerButton(plainExample(card.example))
            }
            if (card.exampleZh.isNotBlank()) {
                Text(
                    text = card.exampleZh,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
