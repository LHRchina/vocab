package com.picwords.app.ui.edit

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.picwords.app.R
import com.picwords.app.data.ai.AiStage
import com.picwords.app.data.ai.AiStatus
import com.picwords.app.ui.ConfirmDialog
import com.picwords.app.ui.appViewModel
import com.picwords.app.ui.common.Illustration
import com.picwords.app.ui.common.label

private val CommonLevels = listOf("A2", "B1", "B2", "C1", "C2")

/** Form for adding a word or editing one; the tick in the app bar saves. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditWordScreen(
    cardId: Long,
    deckId: Long,
    initialWord: String = "",
    onOpenSettings: () -> Unit,
    onDone: () -> Unit,
    vm: EditWordViewModel = appViewModel { EditWordViewModel(it, cardId, deckId, initialWord) },
) {
    val state by vm.ui.collectAsStateWithLifecycle()
    val draft = state.draft
    val context = LocalContext.current
    val keyboard = LocalSoftwareKeyboardController.current
    var showDiscard by remember { mutableStateOf(false) }
    var showDeckPicker by remember { mutableStateOf(false) }

    val pickPicture = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            vm.pickPicture(context, uri) {
                Toast.makeText(context, R.string.picture_import_failed, Toast.LENGTH_SHORT).show()
            }
        }
    }
    val choosePicture: () -> Unit = {
        pickPicture.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }
    // Leaving with unsaved changes asks first.
    val leave: () -> Unit = { if (state.dirty) showDiscard = true else onDone() }

    BackHandler { leave() }
    LaunchedEffect(Unit) { vm.saved.collect { onDone() } }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = leave) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                },
                title = { Text(stringResource(if (cardId > 0) R.string.edit_word else R.string.add_word)) },
                actions = {
                    IconButton(onClick = { vm.save(context) }) {
                        Icon(Icons.Default.Check, contentDescription = stringResource(R.string.save))
                    }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Illustration(
                    draft.illustration,
                    draft.word,
                    Modifier.size(104.dp).clickable { choosePicture() },
                )
                Spacer(Modifier.size(16.dp))
                Column {
                    Button(onClick = choosePicture) {
                        Icon(Icons.Default.PhotoCamera, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(8.dp))
                        Text(stringResource(R.string.choose_picture))
                    }
                    if (draft.illustration.isNotBlank()) {
                        TextButton(onClick = vm::removePicture) { Text(stringResource(R.string.remove_illustration)) }
                    }
                }
            }

            WordField(
                label = R.string.field_word,
                value = draft.word,
                onValueChange = { text -> vm.update { copy(word = text) } },
                isError = state.wordError,
            )
            AiGenerator(
                status = state.aiStatus,
                hasIllustration = draft.illustration.isNotBlank(),
                onGenerate = {
                    keyboard?.hide()
                    vm.generateWithAi(context)
                },
                onOpenSettings = onOpenSettings,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                WordField(
                    label = R.string.field_phonetic,
                    value = draft.phonetic,
                    onValueChange = { text -> vm.update { copy(phonetic = text) } },
                    modifier = Modifier.weight(1f),
                )
                WordField(
                    label = R.string.field_level,
                    value = draft.level,
                    onValueChange = { text -> vm.update { copy(level = text) } },
                    modifier = Modifier.weight(0.5f),
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (level in CommonLevels) {
                    FilterChip(
                        selected = draft.level == level,
                        onClick = { vm.update { copy(level = if (level == draft.level) "" else level) } },
                        label = { Text(level) },
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                WordField(
                    label = R.string.field_pos,
                    value = draft.pos,
                    onValueChange = { text -> vm.update { copy(pos = text) } },
                    modifier = Modifier.weight(0.4f),
                )
                WordField(
                    label = R.string.field_meaning,
                    value = draft.meaning,
                    onValueChange = { text -> vm.update { copy(meaning = text) } },
                    modifier = Modifier.weight(0.6f),
                    isError = state.meaningError,
                    capitalization = KeyboardCapitalization.Sentences,
                )
            }
            WordField(
                label = R.string.field_tip,
                value = draft.tip,
                onValueChange = { text -> vm.update { copy(tip = text) } },
                minLines = 2,
                capitalization = KeyboardCapitalization.Sentences,
            )
            WordField(
                label = R.string.field_example,
                value = draft.example,
                onValueChange = { text -> vm.update { copy(example = text) } },
                minLines = 2,
            )
            WordField(
                label = R.string.field_example_zh,
                value = draft.exampleZh,
                onValueChange = { text -> vm.update { copy(exampleZh = text) } },
                minLines = 2,
                capitalization = KeyboardCapitalization.Sentences,
            )

            val deckName = state.decks.firstOrNull { it.id == draft.deckId }?.name.orEmpty()
            OutlinedButton(onClick = { showDeckPicker = true }, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.field_deck), color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.weight(1f))
                Text(deckName)
                Icon(Icons.Default.ArrowDropDown, contentDescription = null)
            }
            Spacer(Modifier.height(32.dp))
        }
    }

    if (showDiscard) {
        ConfirmDialog(
            title = stringResource(R.string.discard_changes),
            confirmLabel = stringResource(R.string.discard),
            onDismiss = { showDiscard = false },
            onConfirm = {
                vm.discard(context)
                onDone()
            },
            destructive = true,
        )
    }

    if (showDeckPicker) {
        AlertDialog(
            onDismissRequest = { showDeckPicker = false },
            title = { Text(stringResource(R.string.field_deck)) },
            text = {
                Column {
                    for (deck in state.decks) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    vm.update { copy(deckId = deck.id) }
                                    showDeckPicker = false
                                }
                                .padding(vertical = 6.dp),
                        ) {
                            RadioButton(selected = deck.id == draft.deckId, onClick = null)
                            Spacer(Modifier.size(8.dp))
                            Text(deck.name)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showDeckPicker = false }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
}

/** The "generate with AI" button with its progress and the outcome of the last run. */
@Composable
private fun AiGenerator(
    status: AiStatus,
    hasIllustration: Boolean,
    onGenerate: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        FilledTonalButton(onClick = onGenerate, enabled = status !is AiStatus.Working) {
            Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.size(8.dp))
            Text(stringResource(R.string.ai_generate))
        }
        Text(
            text = stringResource(R.string.ai_generate_hint),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (status is AiStatus.Working) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
        }
        val message = status.describe(hasIllustration)
        if (message != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(message, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                if (status == AiStatus.NeedKey) {
                    TextButton(onClick = onOpenSettings) { Text(stringResource(R.string.go_to_settings)) }
                }
            }
        }
    }
}

@Composable
private fun AiStatus.describe(hasIllustration: Boolean): String? = when (this) {
    AiStatus.Idle -> null
    AiStatus.NeedKey -> stringResource(R.string.ai_need_key)
    AiStatus.NeedWord -> stringResource(R.string.ai_need_word)
    is AiStatus.Working -> if (stage == AiStage.TEXT) {
        stringResource(R.string.ai_generating_text, model)
    } else {
        stringResource(R.string.ai_generating_image)
    }
    is AiStatus.Done -> when {
        imageFailure != null -> stringResource(R.string.ai_image_failed, imageFailure.label(detail))
        hasIllustration -> stringResource(R.string.ai_done_with_image)
        else -> stringResource(R.string.ai_done)
    }
    is AiStatus.Failed -> reason.label(detail)
}

@Composable
private fun WordField(
    @StringRes label: Int,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    isError: Boolean = false,
    minLines: Int = 1,
    capitalization: KeyboardCapitalization = KeyboardCapitalization.None,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth(),
        label = { Text(stringResource(label)) },
        isError = isError,
        singleLine = minLines == 1,
        minLines = minLines,
        keyboardOptions = KeyboardOptions(capitalization = capitalization, keyboardType = KeyboardType.Text),
    )
}
