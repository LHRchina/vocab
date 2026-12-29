package com.picwords.app.ui.study

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.picwords.app.R
import com.picwords.app.data.db.CardEntity
import com.picwords.app.sched.Rating
import com.picwords.app.sched.Schedule
import com.picwords.app.ui.LevelChip
import com.picwords.app.ui.SpeakerButton
import com.picwords.app.ui.appViewModel
import com.picwords.app.ui.common.CountKind
import com.picwords.app.ui.common.ExampleSentence
import com.picwords.app.ui.common.Illustration
import com.picwords.app.ui.common.SectionTitle
import com.picwords.app.ui.common.countColor
import com.picwords.app.ui.common.formatDuration
import com.picwords.app.ui.common.intervalLabel
import com.picwords.app.ui.theme.AgainRed
import com.picwords.app.ui.theme.EasyBlue
import com.picwords.app.ui.theme.GoodGreen
import com.picwords.app.ui.theme.HardOrange
import com.picwords.app.ui.theme.TipAmber

/** The reviewer: question, answer, and AnkiDroid's four answer buttons with their next intervals. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudyScreen(
    deckId: Long,
    onBack: () -> Unit,
    vm: StudyViewModel = appViewModel { StudyViewModel(it, deckId) },
) {
    val state by vm.ui.collectAsStateWithLifecycle()
    val step = state.step
    val currentCard = when (step) {
        is StudyStep.Question -> step.card
        is StudyStep.Answer -> step.card
        else -> null
    }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                },
                title = {
                    Column {
                        Text(
                            text = state.deckName,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                        )
                        // Remaining cards of this session: new / learning / due.
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            RemainingCount(CountKind.NEW, state.counts.new)
                            Slash()
                            RemainingCount(CountKind.LEARN, state.counts.learn)
                            Slash()
                            RemainingCount(CountKind.DUE, state.counts.due)
                        }
                    }
                },
                actions = {
                    if (currentCard != null) {
                        IconButton(onClick = vm::toggleStar) {
                            if (currentCard.starred) {
                                Icon(Icons.Default.Favorite, contentDescription = stringResource(R.string.unstar), tint = HardOrange)
                            } else {
                                Icon(Icons.Default.FavoriteBorder, contentDescription = stringResource(R.string.star))
                            }
                        }
                    }
                    IconButton(onClick = vm::undo, enabled = state.canUndo) {
                        Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = stringResource(R.string.undo))
                    }
                },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            val remaining = state.counts.new + state.counts.learn + state.counts.due
            val total = remaining + state.studied
            LinearProgressIndicator(
                progress = { if (total == 0) 0f else state.studied.toFloat() / total },
                modifier = Modifier.fillMaxWidth().height(4.dp),
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
            )

            Box(Modifier.weight(1f)) {
                when (step) {
                    StudyStep.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                    is StudyStep.Question -> QuestionContent(step.card, step.showPicture, onReveal = vm::reveal)
                    is StudyStep.Answer -> AnswerContent(step.card)
                    is StudyStep.Waiting -> WaitingContent(step.secondsLeft)
                    is StudyStep.Finished -> FinishedContent(step.emptyDeck, step.waitingCount, state.studied, state.again, state.elapsedMs)
                }
            }

            when (step) {
                is StudyStep.Question -> Button(
                    onClick = vm::reveal,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp).height(56.dp),
                ) {
                    Text(stringResource(R.string.show_answer), style = MaterialTheme.typography.titleMedium)
                }
                is StudyStep.Answer -> AnswerButtons(step.options, onAnswer = vm::answer)
                is StudyStep.Waiting -> TextButton(
                    onClick = vm::finishEarly,
                    modifier = Modifier.align(Alignment.CenterHorizontally).padding(8.dp),
                ) {
                    Text(stringResource(R.string.finish_now))
                }
                is StudyStep.Finished -> Button(
                    onClick = onBack,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp).height(56.dp),
                ) {
                    Text(stringResource(R.string.back_to_decks), style = MaterialTheme.typography.titleMedium)
                }
                StudyStep.Loading -> Spacer(Modifier.height(14.dp))
            }
        }
    }
}

@Composable
private fun RemainingCount(kind: CountKind, count: Int) {
    Text(text = count.toString(), style = MaterialTheme.typography.labelLarge, color = countColor(kind))
}

@Composable
private fun Slash() {
    Text(text = "/", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** The question side: picture (unless recall mode is on), the word and how it is pronounced. */
@Composable
private fun QuestionContent(card: CardEntity, showPicture: Boolean, onReveal: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            // Tapping the card answers, as it does in AnkiDroid.
            .clickable(onClick = onReveal)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        // Centred on tall screens; longer content still scrolls from the top.
        verticalArrangement = Arrangement.Center,
    ) {
        val picture = Modifier.fillMaxWidth().aspectRatio(1f)
        if (showPicture) {
            Illustration(card.illustration, card.word, picture.clip(RoundedCornerShape(28.dp)))
        } else {
            HiddenPicture(picture)
        }
        Spacer(Modifier.height(20.dp))
        Text(
            text = card.word,
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (card.phonetic.isNotBlank()) {
                Text(text = card.phonetic, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            LevelChip(card.level)
        }
        SpeakerButton(card.word)
    }
}

/** Recall mode: the picture waits for the answer so it cannot give the meaning away. */
@Composable
private fun HiddenPicture(modifier: Modifier) {
    Box(
        modifier
            .clip(RoundedCornerShape(28.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Default.VisibilityOff, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.picture_hidden),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** The answer side: the same picture, smaller, followed by meaning, memory tip and example. */
@Composable
private fun AnswerContent(card: CardEntity) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Illustration(card.illustration, card.word, Modifier.size(112.dp))
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(card.word, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (card.phonetic.isNotBlank()) {
                        Text(card.phonetic, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    LevelChip(card.level)
                }
                SpeakerButton(card.word)
            }
        }
        Spacer(Modifier.height(12.dp))
        HorizontalDivider()
        Spacer(Modifier.height(16.dp))

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LevelChip(card.pos)
            Text(
                text = card.meaning,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        if (card.tip.isNotBlank()) {
            Spacer(Modifier.height(16.dp))
            SectionTitle(Icons.Default.Lightbulb, R.string.memory_tip, TipAmber)
            Text(card.tip, style = MaterialTheme.typography.bodyLarge)
        }
        if (card.example.isNotBlank()) {
            Spacer(Modifier.height(16.dp))
            SectionTitle(Icons.AutoMirrored.Filled.MenuBook, R.string.example, MaterialTheme.colorScheme.secondary)
            ExampleSentence(card)
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun WaitingContent(secondsLeft: Long) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        CircularProgressIndicator()
        Spacer(Modifier.height(20.dp))
        Text(
            text = stringResource(R.string.next_card_in, formatDuration(secondsLeft * 1_000)),
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun FinishedContent(emptyDeck: Boolean, waitingCount: Int, studied: Int, again: Int, elapsedMs: Long) {
    Column(
        Modifier.fillMaxSize().padding(32.dp).verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        if (emptyDeck) {
            Icon(Icons.AutoMirrored.Filled.MenuBook, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(64.dp))
            Spacer(Modifier.height(16.dp))
            Text(stringResource(R.string.nothing_to_study), style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.study_nothing_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        } else {
            Icon(Icons.Outlined.EmojiEvents, contentDescription = null, tint = TipAmber, modifier = Modifier.size(88.dp))
            Spacer(Modifier.height(12.dp))
            Text(
                text = stringResource(R.string.congratulations),
                style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.Center,
            )
            if (studied > 0) {
                Spacer(Modifier.height(12.dp))
                Text(
                    text = pluralStringResource(R.plurals.study_summary, studied, studied, again, formatDuration(elapsedMs)),
                    style = MaterialTheme.typography.bodyLarge,
                    textAlign = TextAlign.Center,
                )
            }
            if (waitingCount > 0) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = pluralStringResource(R.plurals.learning_cards_later, waitingCount, waitingCount),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

/** Four buttons in AnkiDroid's colours, each naming the interval the answer leads to. */
@Composable
private fun AnswerButtons(options: List<Pair<Rating, Schedule>>, onAnswer: (Rating) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for ((rating, schedule) in options) {
            Button(
                onClick = { onAnswer(rating) },
                modifier = Modifier.weight(1f).height(72.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = rating.color(), contentColor = Color.White),
                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(stringResource(rating.labelRes()), style = MaterialTheme.typography.titleSmall, maxLines = 1)
                    Text(intervalLabel(schedule), style = MaterialTheme.typography.labelSmall, maxLines = 1)
                }
            }
        }
    }
}

private fun Rating.color(): Color = when (this) {
    Rating.AGAIN -> AgainRed
    Rating.HARD -> HardOrange
    Rating.GOOD -> GoodGreen
    Rating.EASY -> EasyBlue
}

@StringRes
private fun Rating.labelRes(): Int = when (this) {
    Rating.AGAIN -> R.string.rating_again
    Rating.HARD -> R.string.rating_hard
    Rating.GOOD -> R.string.rating_good
    Rating.EASY -> R.string.rating_easy
}
