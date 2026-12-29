package com.picwords.app.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.picwords.app.AppContainer
import com.picwords.app.PicWordsApp
import com.picwords.app.R
import com.picwords.app.speech.SpeechController

@Composable
fun appContainer(): AppContainer = PicWordsApp.container(LocalContext.current.applicationContext)

/**
 * For content that composes in a window of its own, such as a bottom sheet or a dialog's body: those do not
 * see the language the app runs in, which the system's may differ from, so it is handed down once more.
 */
@Composable
fun InAppLanguage(content: @Composable () -> Unit) {
    val settings by appContainer().settings.state.collectAsStateWithLifecycle()
    AppLanguage(settings.language, content)
}

/** Builds a ViewModel scoped to the current navigation entry, with the app's shared container. */
@Composable
inline fun <reified VM : ViewModel> appViewModel(crossinline create: (AppContainer) -> VM): VM {
    val container = appContainer()
    return viewModel(factory = viewModelFactory { initializer { create(container) } })
}

@Composable
fun rememberSpeech(): SpeechController = appContainer().speech

/** Speaker button for a word or sentence; hidden while no speech engine is available. */
@Composable
fun SpeakerButton(text: String, modifier: Modifier = Modifier, tint: Color = LocalContentColor.current) {
    val speech = rememberSpeech()
    val available by speech.available.collectAsStateWithLifecycle()
    if (!available) return
    IconButton(onClick = { speech.speak(text) }, modifier = modifier) {
        Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = stringResource(R.string.speak), tint = tint)
    }
}

/** Small pill showing a CEFR level such as "B2". */
@Composable
fun LevelChip(text: String, modifier: Modifier = Modifier) {
    if (text.isBlank()) return
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
            style = MaterialTheme.typography.labelMedium,
        )
    }
}
