package com.picwords.app.ui.detail

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.picwords.app.R
import com.picwords.app.data.StudyRepository
import com.picwords.app.data.db.CardEntity
import com.picwords.app.sched.CardState
import com.picwords.app.ui.ConfirmDialog
import com.picwords.app.ui.LevelChip
import com.picwords.app.ui.SpeakerButton
import com.picwords.app.ui.appViewModel
import com.picwords.app.ui.common.DueDescription
import com.picwords.app.ui.common.ExampleSentence
import com.picwords.app.ui.common.Illustration
import com.picwords.app.ui.common.LetterTile
import com.picwords.app.ui.common.SectionTitle
import com.picwords.app.ui.common.daysLabel
import com.picwords.app.ui.common.dueDescription
import com.picwords.app.ui.common.formatDateTime
import com.picwords.app.ui.common.formatDuration
import com.picwords.app.ui.common.stateLabelRes
import com.picwords.app.ui.theme.HardOrange
import com.picwords.app.ui.theme.TipAmber

private enum class Confirmable { RESET, DELETE }

/** One word on its own: the picture, everything on the card, its scheduling state and ways to change it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CardDetailScreen(
    cardId: Long,
    onBack: () -> Unit,
    onEdit: (cardId: Long) -> Unit,
    onListen: (episodeId: Long, atMs: Long) -> Unit,
    onDeleted: () -> Unit,
    vm: CardDetailViewModel = appViewModel { CardDetailViewModel(it, cardId) },
) {
    val state by vm.ui.collectAsStateWithLifecycle()
    val card = state.card
    val exampleLine by vm.exampleLine.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var viewerOpen by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf<Confirmable?>(null) }
    // The card is null before it loads and after it is deleted; only the latter should close the screen.
    var seen by remember { mutableStateOf(false) }

    val pickPicture = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            vm.changePicture(context, uri) {
                Toast.makeText(context, R.string.picture_import_failed, Toast.LENGTH_SHORT).show()
            }
        }
    }

    LaunchedEffect(card) {
        if (card != null) seen = true else if (seen) onDeleted()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                },
                title = { Text(card?.word.orEmpty()) },
                actions = {
                    if (card != null) {
                        IconButton(onClick = vm::toggleStar) {
                            if (card.starred) {
                                Icon(Icons.Default.Favorite, contentDescription = stringResource(R.string.unstar), tint = HardOrange)
                            } else {
                                Icon(Icons.Default.FavoriteBorder, contentDescription = stringResource(R.string.star))
                            }
                        }
                        IconButton(onClick = { onEdit(card.id) }) {
                            Icon(Icons.Outlined.Edit, contentDescription = stringResource(R.string.edit_word))
                        }
                    }
                },
            )
        },
    ) { padding ->
        if (card == null) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            return@Scaffold
        }

        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(bottom = 32.dp),
        ) {
            Illustration(
                card.illustration,
                card.word,
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .padding(16.dp)
                    .clip(RoundedCornerShape(28.dp))
                    .clickable { viewerOpen = true },
            )
            Column(Modifier.padding(horizontal = 20.dp)) {
                Text(card.word, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (card.phonetic.isNotBlank()) {
                        Text(card.phonetic, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    LevelChip(card.level)
                }
                SpeakerButton(card.word)
                Spacer(Modifier.height(8.dp))
                HorizontalDivider()
                Spacer(Modifier.height(16.dp))

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LevelChip(card.pos)
                    Text(
                        text = card.meaning,
                        style = MaterialTheme.typography.titleLarge,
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
                    // The example was heard in an episode: the sentence can be listened to where it was said.
                    exampleLine?.let { line ->
                        TextButton(
                            onClick = { onListen(line.episode.id, line.cue.startMs) },
                            contentPadding = PaddingValues(horizontal = 4.dp),
                        ) {
                            Icon(Icons.Default.Headphones, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = stringResource(
                                    R.string.listen_in_episode,
                                    line.episode.title,
                                    formatDuration(line.cue.startMs),
                                ),
                                maxLines = 2,
                            )
                        }
                    }
                }

                Spacer(Modifier.height(24.dp))
                ProgressCard(card, state.deckName)
                Spacer(Modifier.height(16.dp))
                Actions(
                    canRemovePicture = card.illustration.startsWith("file://"),
                    onReset = { confirm = Confirmable.RESET },
                    onChangePicture = { pickPicture.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    onRemovePicture = { vm.removePicture(context) },
                    onDelete = { confirm = Confirmable.DELETE },
                )
            }
        }
    }

    when (confirm) {
        Confirmable.RESET -> ConfirmDialog(
            title = stringResource(R.string.reset_card),
            text = stringResource(R.string.reset_card_confirm),
            onDismiss = { confirm = null },
            onConfirm = {
                vm.reset()
                confirm = null
            },
        )
        Confirmable.DELETE -> ConfirmDialog(
            title = stringResource(R.string.delete),
            text = stringResource(R.string.delete_card_confirm, card?.word.orEmpty()),
            onDismiss = { confirm = null },
            onConfirm = {
                vm.delete(context)
                confirm = null
            },
            destructive = true,
        )
        null -> Unit
    }

    if (viewerOpen && card != null) {
        PictureViewer(card, onDismiss = { viewerOpen = false })
    }
}

@Composable
private fun ProgressCard(card: CardEntity, deckName: String) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(stringResource(R.string.progress), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            ProgressRow(R.string.progress_state, stringResource(stateLabelRes(card.state)))
            if (card.reps > 0) ProgressRow(R.string.progress_reps, card.reps.toString())
            ProgressRow(R.string.progress_next, nextReviewText(card))
            if (card.state == CardState.REVIEW) ProgressRow(R.string.progress_interval, daysLabel(card.intervalDays))
            if (card.reps > 0) ProgressRow(R.string.progress_ease, "%.2f".format(card.ease))
            if (card.lapses > 0) ProgressRow(R.string.progress_lapses, card.lapses.toString())
            if (deckName.isNotBlank()) ProgressRow(R.string.field_deck, deckName)
        }
    }
}

@Composable
private fun ProgressRow(@StringRes label: Int, value: String) {
    Row(Modifier.fillMaxWidth()) {
        Text(
            text = stringResource(label),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun nextReviewText(card: CardEntity): String = when (val due = dueDescription(card, System.currentTimeMillis())) {
    DueDescription.NeverStudied -> stringResource(R.string.never_studied)
    DueDescription.DueNow -> stringResource(R.string.due_now)
    is DueDescription.Countdown -> stringResource(R.string.due_in, formatDuration(due.ms))
    is DueDescription.OnDate -> formatDateTime(due.epochMs)
}

@Composable
private fun Actions(
    canRemovePicture: Boolean,
    onReset: () -> Unit,
    onChangePicture: () -> Unit,
    onRemovePicture: () -> Unit,
    onDelete: () -> Unit,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onReset, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 4.dp)) {
                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text(stringResource(R.string.reset_card), maxLines = 1)
            }
            FilledTonalButton(onClick = onChangePicture, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 4.dp)) {
                Icon(Icons.Default.PhotoCamera, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text(stringResource(R.string.change_illustration), maxLines = 1)
            }
        }
        if (canRemovePicture) {
            TextButton(onClick = onRemovePicture) { Text(stringResource(R.string.remove_illustration)) }
        }
        TextButton(onClick = onDelete, colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)) {
            Icon(Icons.Outlined.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(4.dp))
            Text(stringResource(R.string.delete))
        }
    }
}

/** Full-bleed look at the illustration; tapping anywhere closes it. */
@Composable
private fun PictureViewer(card: CardEntity, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.94f))
                .clickable { onDismiss() },
            contentAlignment = Alignment.Center,
        ) {
            if (card.illustration.isBlank()) {
                LetterTile(card.word, Modifier.fillMaxSize().padding(48.dp))
            } else {
                AsyncImage(
                    model = StudyRepository.loadablePath(card.illustration),
                    contentDescription = stringResource(R.string.view_picture),
                    modifier = Modifier.fillMaxSize().padding(24.dp),
                    contentScale = ContentScale.Fit,
                )
            }
        }
    }
}
