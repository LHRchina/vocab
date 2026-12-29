package com.picwords.app.ui.listening

import android.Manifest
import android.os.Build
import android.provider.Settings as AndroidSettings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.PictureInPictureAlt
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.picwords.app.R
import com.picwords.app.data.db.CueEntity
import com.picwords.app.data.words.Token
import com.picwords.app.data.words.WordIndex
import com.picwords.app.playback.FloatingSubtitle
import com.picwords.app.playback.PlayerState
import com.picwords.app.ui.appContainer
import com.picwords.app.ui.appViewModel
import com.picwords.app.ui.common.formatDuration
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** How many lines above the heard one are kept in view when the transcript follows the sound. */
private const val LINES_ABOVE = 2

/**
 * The listening screen: the line being spoken on top, the whole transcript below it with that line
 * marked, and the player's controls underneath. Words can be tapped to see their card.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EpisodeScreen(
    episodeId: Long,
    startAtMs: Long,
    onBack: () -> Unit,
    onOpenCard: (cardId: Long) -> Unit,
    onAddWord: (deckId: Long, word: String) -> Unit,
    onOpenDeck: (deckId: Long) -> Unit,
    onOpenSettings: () -> Unit,
    vm: EpisodeViewModel = appViewModel { EpisodeViewModel(it, episodeId, startAtMs) },
) {
    val state by vm.ui.collectAsStateWithLifecycle()
    val lookup by vm.lookup.collectAsStateWithLifecycle()
    val words by vm.words.collectAsStateWithLifecycle()
    val deck by vm.deck.collectAsStateWithLifecycle()
    val addDeckId by vm.addDeckId.collectAsStateWithLifecycle()
    // The sheet that picks words out of the subtitles; its results outlive it until the screen is left.
    val extractVm: ExtractViewModel = appViewModel { ExtractViewModel(it, episodeId) }
    var showExtract by remember { mutableStateOf(false) }

    // While it plays, the screen stays on; the sound itself goes on in the background (see PlaybackService).
    val view = LocalView.current
    DisposableEffect(state.player.isPlaying) {
        view.keepScreenOn = state.player.isPlaying
        onDispose { view.keepScreenOn = false }
    }
    // Leaving the screen is what ends the sound, by the back arrow or by the system's back gesture alike.
    BackHandler {
        vm.close()
        onBack()
    }
    // From Android 13 on, the user is asked once whether the playback notification may be shown: it is what
    // controls the sound while the app is in the background.
    val askNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    val settings = appContainer().settings
    val settingsState by settings.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var overlayAllowed by remember { mutableStateOf(AndroidSettings.canDrawOverlays(context)) }
    val overlaySettings = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        overlayAllowed = AndroidSettings.canDrawOverlays(context)
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) overlayAllowed = AndroidSettings.canDrawOverlays(context)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(state.player.isPlaying) {
        val asked = settings.state.value.notificationsAsked
        if (state.player.isPlaying && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !asked) {
            settings.markNotificationsAsked()
            askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    // Whether the transcript scrolls along with the heard line; it gives up when the reader scrolls away.
    var following by remember { mutableStateOf(true) }
    // Set when the reader starts dragging, until the list comes to rest.
    var dragging by remember { mutableStateOf(false) }
    val heard by rememberUpdatedState(state.current)

    /** Whether a line is wholly in view, so that a long line above cannot hide it below the fold. */
    fun lineOnScreen(index: Int): Boolean {
        val info = listState.layoutInfo
        val item = info.visibleItemsInfo.firstOrNull { it.index == index } ?: return false
        return item.offset + item.size <= info.viewportEndOffset
    }

    /** Scrolls to the heard line with two lines above it, or to the top when those lines are long. */
    suspend fun bringLine(index: Int, animate: Boolean) {
        if (animate) listState.animateScrollToItem(maxOf(0, index - LINES_ABOVE)) else listState.scrollToItem(maxOf(0, index - LINES_ABOVE))
        if (!lineOnScreen(index)) {
            if (animate) listState.animateScrollToItem(index) else listState.scrollToItem(index)
        }
    }

    // The transcript opens on the line being heard, without an animation.
    LaunchedEffect(listState) {
        snapshotFlow { heard }.filter { it >= 0 }.first()?.let { bringLine(it, animate = false) }
    }
    LaunchedEffect(listState) {
        listState.interactionSource.interactions.collect {
            if (it is DragInteraction.Start) {
                following = false
                dragging = true
            }
        }
    }
    LaunchedEffect(listState) {
        // Once the reader lets go, the heard line is followed again if it is on screen.
        snapshotFlow { listState.isScrollInProgress }.distinctUntilChanged().filter { !it }.collect {
            if (dragging) {
                dragging = false
                following = heard < 0 || lineOnScreen(heard)
            }
        }
    }
    LaunchedEffect(state.current) { vm.lineChanged() }
    LaunchedEffect(state.current, state.player.isPlaying) {
        if (following && state.player.isPlaying && heard >= 0) bringLine(heard, animate = true)
    }
    val jumpTo: (Int) -> Unit = { index ->
        vm.seekToLine(index)
        following = true
        scope.launch { bringLine(index, animate = true) }
    }

    Scaffold(
        topBar = {
            val hidden = state.subtitlesHidden
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = {
                        vm.close()
                        onBack()
                    }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                },
                title = {
                    Text(
                        text = state.episode?.title.orEmpty(),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                actions = {
                    IconButton(onClick = vm::toggleLoop) {
                        Icon(
                            imageVector = Icons.Default.RepeatOne,
                            contentDescription = stringResource(R.string.player_loop),
                            tint = if (state.loop) MaterialTheme.colorScheme.primary else LocalContentColor.current,
                        )
                    }
                    IconButton(onClick = vm::toggleSubtitles) {
                        Icon(
                            imageVector = if (hidden) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                            contentDescription = stringResource(if (hidden) R.string.player_show_subtitles else R.string.player_hide_subtitles),
                            tint = if (hidden) MaterialTheme.colorScheme.primary else LocalContentColor.current,
                        )
                    }
                    IconButton(onClick = {
                        // The sound is silenced while the words are picked, as it is for a word that is looked up.
                        vm.pause()
                        showExtract = true
                    }) {
                        Icon(Icons.Outlined.AutoAwesome, contentDescription = stringResource(R.string.extract_action))
                    }
                },
            )
        },
        bottomBar = {
            val floatingActive = settingsState.floatingSubtitles && overlayAllowed
            Controls(
                state = state,
                floatingActive = floatingActive,
                onTogglePlay = vm::togglePlay,
                onSeek = vm::seekTo,
                onPrevious = vm::previousLine,
                onNext = vm::nextLine,
                onSpeed = vm::setSpeed,
                onToggleFloating = {
                    if (!overlayAllowed) {
                        settings.setFloatingSubtitles(true)
                        runCatching { overlaySettings.launch(FloatingSubtitle.permissionIntent(context)) }
                    } else {
                        settings.setFloatingSubtitles(!settingsState.floatingSubtitles)
                    }
                },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            NowPlaying(
                state = state,
                words = words,
                onWord = vm::lookUp,
                onReveal = vm::reveal,
                onTranslate = vm::translate,
                onOpenSettings = onOpenSettings,
            )
            MacStudyRow(episodeId, vm::pause) { index ->
                jumpTo(index)
                if (!state.player.isPlaying) vm.togglePlay()
            }
            deck?.let { deck ->
                DeckStrip(deck.name, onOpen = { onOpenDeck(deck.id) })
            }
            Box(Modifier.weight(1f)) {
                when {
                    state.cues.isEmpty() && state.episode != null -> Box(
                        Modifier.fillMaxSize().padding(32.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = stringResource(R.string.listening_no_subtitles),
                            style = MaterialTheme.typography.bodyLarge,
                            textAlign = TextAlign.Center,
                        )
                    }
                    else -> LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
                        itemsIndexed(state.cues, key = { _, cue -> cue.id }) { index, cue ->
                            CueRow(
                                cue = cue,
                                current = index == state.current,
                                hidden = state.subtitlesHidden,
                                onClick = { jumpTo(index) },
                            )
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant,
                                modifier = Modifier.padding(start = 56.dp),
                            )
                        }
                        item { Spacer(Modifier.height(16.dp)) }
                    }
                }
                if (!following) {
                    FilledTonalButton(
                        onClick = { heard.takeIf { it >= 0 }?.let(jumpTo) },
                        modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp),
                        contentPadding = PaddingValues(horizontal = 16.dp),
                    ) {
                        Text(stringResource(R.string.player_jump_to_current))
                    }
                }
            }
        }
    }

    lookup?.let { current ->
        WordSheet(
            lookup = current,
            onDismiss = vm::dismissLookup,
            onOpenCard = {
                vm.dismissLookup()
                onOpenCard(it)
            },
            onAddWord = { word ->
                vm.dismissLookup()
                onAddWord(addDeckId, word)
            },
        )
    }

    if (showExtract) {
        val extract by extractVm.ui.collectAsStateWithLifecycle()
        ExtractSheet(
            vm = extractVm,
            newDeckName = stringResource(R.string.extract_deck_name, state.episode?.title.orEmpty(), extract.level + "+"),
            onDismiss = { showExtract = false },
            onOpenDeck = { deckId ->
                showExtract = false
                onOpenDeck(deckId)
            },
            onOpenSettings = {
                showExtract = false
                onOpenSettings()
            },
        )
    }
}

/** The line being spoken, large and word by word, with its translation when it has one. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NowPlaying(
    state: EpisodeUiState,
    words: WordIndex,
    onWord: (Token) -> Unit,
    onReveal: () -> Unit,
    onTranslate: (CueEntity) -> Unit,
    onOpenSettings: () -> Unit,
) {
    val cue = state.cue
    // Before the first line begins, it is already shown, dimmed, as what is coming.
    val upcoming = state.current < 0 && state.cues.isNotEmpty()
    val shown = cue ?: state.cues.firstOrNull()

    Surface(color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.sizeIn(minWidth = 24.dp)) { SpeakerPill(shown?.speaker.orEmpty()) }
                Spacer(Modifier.width(8.dp))
                Text(
                    text = when {
                        cue != null -> formatDuration(cue.startMs)
                        upcoming -> stringResource(R.string.player_up_next)
                        else -> ""
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.weight(1f))
                if (!state.subtitlesHidden && state.cues.isNotEmpty()) {
                    Text(
                        text = stringResource(R.string.player_tap_hint),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            when {
                state.player.failed -> Text(
                    text = stringResource(R.string.player_error),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.error,
                )
                shown == null -> Text(
                    text = stringResource(R.string.listening_no_subtitles),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                state.subtitlesHidden && !state.revealed -> HiddenLine(onReveal)
                else -> {
                    val tokens = remember(shown.id, shown.text, words) { words.annotate(shown.text) }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier.padding(end = 8.dp),
                    ) {
                        for (token in tokens) {
                            Word(token, dim = cue == null, onClick = { onWord(token) })
                        }
                    }
                    if (shown.translation.isNotBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = shown.translation,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            when {
                state.player.ended -> Text(
                    text = stringResource(R.string.player_ended),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 8.dp, bottom = 4.dp),
                )
                cue != null && cue.translation.isBlank() && !state.subtitlesHidden -> TranslateRow(
                    state,
                    onTranslate = { onTranslate(cue) },
                    onOpenSettings = onOpenSettings,
                )
            }
        }
    }
}

/** One word of the line; a word that is on a card is underlined in the app's blue. */
@Composable
private fun Word(token: Token, dim: Boolean, onClick: () -> Unit) {
    val onCard = token.card != null
    Text(
        text = token.text,
        style = MaterialTheme.typography.bodyLarge,
        color = when {
            dim -> MaterialTheme.colorScheme.onSurfaceVariant
            onCard -> MaterialTheme.colorScheme.primary
            else -> MaterialTheme.colorScheme.onSurface
        },
        fontWeight = if (onCard) FontWeight.SemiBold else FontWeight.Normal,
        textDecoration = if (onCard) TextDecoration.Underline else null,
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 1.dp),
    )
}

/** Stands in for the line while the subtitles are hidden; tapping it shows the line. */
@Composable
private fun HiddenLine(onReveal: () -> Unit) {
    Surface(
        onClick = onReveal,
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxWidth().padding(end = 8.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 14.dp),
        ) {
            Icon(Icons.Default.Visibility, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.player_reveal),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Asks for the translation of the heard line, or shows that it is being worked on or went wrong. */
@Composable
private fun TranslateRow(state: EpisodeUiState, onTranslate: () -> Unit, onOpenSettings: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 4.dp)) {
        when {
            state.translating -> {
                CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.translating),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            state.translationFailed -> TextButton(onClick = onTranslate) {
                Text(stringResource(R.string.translate_retry))
            }
            state.translationNeedsKey -> TextButton(onClick = onOpenSettings) {
                Text(stringResource(R.string.translate_need_key))
            }
            else -> TextButton(onClick = onTranslate, contentPadding = PaddingValues(horizontal = 8.dp)) {
                Icon(Icons.Default.Translate, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.translate))
            }
        }
    }
}

/** A strip naming the deck whose words come from the episode, leading to that deck. */
@Composable
private fun DeckStrip(deckName: String, onOpen: () -> Unit) {
    TextButton(onClick = onOpen, contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
        Text(
            text = stringResource(R.string.listening_related_deck, deckName),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.secondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** One line of the transcript; the heard line is marked, and tapping any line jumps to it. */
@Composable
private fun CueRow(cue: CueEntity, current: Boolean, hidden: Boolean, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.Top,
        modifier = Modifier
            .fillMaxWidth()
            .background(if (current) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
    ) {
        Box(Modifier.sizeIn(minWidth = 24.dp).padding(top = 3.dp)) { SpeakerPill(cue.speaker) }
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = if (hidden) HIDDEN_TEXT else cue.text,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (current) FontWeight.SemiBold else FontWeight.Normal,
                color = if (current) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface,
            )
            if (!hidden && cue.translation.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = cue.translation,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** Who speaks: a coloured circle for "A" and "B", a pill for a name. */
@Composable
private fun SpeakerPill(name: String, modifier: Modifier = Modifier) {
    if (name.isBlank()) return
    val colors = listOf(
        MaterialTheme.colorScheme.primary,
        MaterialTheme.colorScheme.tertiary,
        MaterialTheme.colorScheme.secondary,
    )
    val color = colors[Math.floorMod(name.lowercase().hashCode(), colors.size)]
    val short = name.length <= 2
    Surface(
        color = color.copy(alpha = 0.16f),
        contentColor = color,
        shape = if (short) CircleShape else RoundedCornerShape(50),
        modifier = modifier,
    ) {
        Box(
            modifier = if (short) Modifier.size(22.dp) else Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = name,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                textAlign = TextAlign.Center,
            )
        }
    }
}

private const val HIDDEN_TEXT = "·····"

/** Room for the speed button on the right, so that play sits in the middle. */
private val SpeedSlot = 72.dp

/** Seek bar, the clock, and play, step, speed and floating subtitle toggle. */
@Composable
private fun Controls(
    state: EpisodeUiState,
    floatingActive: Boolean,
    onTogglePlay: () -> Unit,
    onSeek: (Long) -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onSpeed: (Float) -> Unit,
    onToggleFloating: () -> Unit,
) {
    val player = state.player
    val usable = player.durationMs > 0L && !player.failed
    // Where the thumb is while it is being dragged, before the player follows it.
    var scrubbing by remember { mutableStateOf<Float?>(null) }

    Surface(tonalElevation = 3.dp, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.navigationBarsPadding().padding(start = 16.dp, end = 16.dp, top = 4.dp)) {
            Slider(
                value = scrubbing ?: player.progress,
                onValueChange = { scrubbing = it },
                onValueChangeFinished = {
                    scrubbing?.let { onSeek((it * player.durationMs).toLong()) }
                    scrubbing = null
                },
                enabled = usable,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(Modifier.fillMaxWidth()) {
                val shown = scrubbing?.let { (it * player.durationMs).toLong() } ?: player.positionMs
                Text(formatDuration(shown), style = MaterialTheme.typography.labelMedium)
                Spacer(Modifier.weight(1f))
                Text(
                    text = if (player.durationMs > 0L) formatDuration(player.durationMs) else "",
                    style = MaterialTheme.typography.labelMedium,
                )
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                SpeedMenu(state.speed, onSpeed)
                Spacer(Modifier.weight(1f))
                ControlIcon(Icons.Default.SkipPrevious, R.string.player_prev, enabled = usable, onClick = onPrevious)
                Spacer(Modifier.width(16.dp))
                FilledIconButton(onClick = onTogglePlay, enabled = usable, modifier = Modifier.size(64.dp)) {
                    Icon(
                        imageVector = if (player.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = stringResource(if (player.isPlaying) R.string.player_pause else R.string.player_play),
                        modifier = Modifier.size(36.dp),
                    )
                }
                Spacer(Modifier.width(16.dp))
                ControlIcon(Icons.Default.SkipNext, R.string.player_next, enabled = usable, onClick = onNext)
                Spacer(Modifier.weight(1f))
                Box(Modifier.width(SpeedSlot), contentAlignment = Alignment.Center) {
                    IconButton(onClick = onToggleFloating) {
                        Icon(
                            imageVector = Icons.Outlined.PictureInPictureAlt,
                            contentDescription = stringResource(R.string.player_floating_subtitles),
                            tint = if (floatingActive) MaterialTheme.colorScheme.primary else LocalContentColor.current,
                        )
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun ControlIcon(icon: ImageVector, label: Int, enabled: Boolean, onClick: () -> Unit) {
    IconButton(onClick = onClick, enabled = enabled) {
        Icon(icon, contentDescription = stringResource(label), modifier = Modifier.size(28.dp))
    }
}

/** The current speed; tapping it offers the others. */
@Composable
private fun SpeedMenu(speed: Float, onSpeed: (Float) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        TextButton(
            onClick = { open = true },
            contentPadding = PaddingValues(horizontal = 8.dp),
            modifier = Modifier.width(SpeedSlot),
        ) {
            Text(EpisodeViewModel.speedLabel(speed), style = MaterialTheme.typography.titleMedium)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            for (value in EpisodeViewModel.SPEEDS) {
                DropdownMenuItem(
                    text = { Text(EpisodeViewModel.speedLabel(value)) },
                    trailingIcon = {
                        if (value == speed) Icon(Icons.Default.Check, contentDescription = null)
                    },
                    onClick = {
                        open = false
                        onSpeed(value)
                    },
                )
            }
        }
    }
}
