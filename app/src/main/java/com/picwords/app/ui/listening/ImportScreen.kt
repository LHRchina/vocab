package com.picwords.app.ui.listening

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.picwords.app.R
import com.picwords.app.ui.ConfirmDialog
import com.picwords.app.ui.appViewModel
import com.picwords.app.ui.common.formatDuration

/** Form for adding an episode: pick the audio, optionally its subtitles, name it and import. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImportScreen(
    onBack: () -> Unit,
    onImported: (episodeId: Long) -> Unit,
    vm: ImportViewModel = appViewModel { ImportViewModel(it) },
) {
    val state by vm.ui.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var confirmNoSubtitles by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { vm.imported.collect { onImported(it) } }

    // Any file may be offered: the format is recognised from the content, and pickers label files loosely.
    val pickAudio = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.pickAudio(context, uri)
    }
    val pickSubtitles = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.pickSubtitles(context, uri)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                },
                title = { Text(stringResource(R.string.listening_import)) },
            )
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedTextField(
                value = state.title,
                onValueChange = vm::setTitle,
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.import_field_title)) },
                singleLine = true,
                enabled = !state.importing,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            )
            OutlinedTextField(
                value = state.series,
                onValueChange = vm::setSeries,
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.import_field_series)) },
                singleLine = true,
                enabled = !state.importing,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            )
            Spacer(Modifier.height(4.dp))
            FilePicker(
                label = R.string.import_pick_audio,
                file = state.audio,
                enabled = !state.importing,
                onPick = { pickAudio.launch(arrayOf("*/*")) },
                onClear = vm::clearAudio,
            )
            FilePicker(
                label = R.string.import_pick_subtitles,
                file = state.subtitles,
                enabled = !state.importing,
                onPick = { pickSubtitles.launch(arrayOf("*/*")) },
                onClear = vm::clearSubtitles,
            )
            Text(
                text = stringResource(R.string.import_subtitles_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            val lines = state.lineCount
            when (lines) {
                null -> Unit
                -1 -> Text(
                    text = stringResource(R.string.import_subtitles_bad),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
                else -> Text(
                    text = pluralStringResource(R.plurals.import_lines_found, lines, lines),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (state.audioDurationMs > 0L) {
                Text(
                    text = stringResource(R.string.import_audio_length, formatDuration(state.audioDurationMs)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (state.audio != null && state.audioDurationMs == 0L) {
                Text(
                    text = stringResource(R.string.import_audio_bad),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            if (state.importing) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
            }
            Button(
                onClick = {
                    if (state.lineCount == null || state.lineCount == 0) confirmNoSubtitles = true else vm.import(context)
                },
                modifier = Modifier.fillMaxWidth(),
                enabled = state.canImport,
            ) {
                Text(stringResource(R.string.import_do))
            }
            if (state.problem == ImportProblem.COPY_FAILED) {
                Text(
                    text = stringResource(R.string.import_copy_failed),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    if (confirmNoSubtitles) {
        ConfirmDialog(
            title = stringResource(R.string.import_no_subtitles_title),
            text = stringResource(R.string.import_no_subtitles_confirm),
            onDismiss = { confirmNoSubtitles = false },
            onConfirm = {
                confirmNoSubtitles = false
                vm.import(context)
            },
        )
    }
}

/** A button that opens the picker, the file chosen so far, and a cross to take it back. */
@Composable
private fun FilePicker(
    @StringRes label: Int,
    file: ChosenFile?,
    enabled: Boolean,
    onPick: () -> Unit,
    onClear: () -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = onPick, enabled = enabled) {
            Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.size(6.dp))
            Text(stringResource(if (file == null) label else R.string.import_change))
        }
        Text(
            text = file?.name ?: stringResource(R.string.import_none_chosen),
            style = MaterialTheme.typography.bodyMedium,
            color = if (file == null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (file != null) {
            IconButton(onClick = onClear, enabled = enabled) {
                Icon(Icons.Default.Close, contentDescription = stringResource(R.string.import_clear))
            }
        }
    }
}
