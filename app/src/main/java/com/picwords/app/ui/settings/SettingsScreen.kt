package com.picwords.app.ui.settings

import android.content.pm.PackageManager
import android.provider.Settings as AndroidSettings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.picwords.app.AppContainer
import com.picwords.app.R
import com.picwords.app.data.Settings
import com.picwords.app.data.SettingsSnapshot
import com.picwords.app.data.ai.AiConfig
import com.picwords.app.data.ai.AiFailure
import com.picwords.app.data.ai.AiSettings
import com.picwords.app.data.ai.BigModelException
import com.picwords.app.data.ai.ChatOptions
import com.picwords.app.data.ai.EmptyAnswerException
import com.picwords.app.playback.FloatingSubtitle
import com.picwords.app.ui.ConfirmDialog
import com.picwords.app.ui.appViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.IOException

/** Outcome of the "test connection" button. */
sealed interface AiTest {
    data object Running : AiTest
    data class Ok(val model: String, val seconds: String) : AiTest
    data class Failed(val reason: AiFailure, val detail: String? = null) : AiTest
}

class SettingsViewModel(private val container: AppContainer) : ViewModel() {
    val settings: StateFlow<SettingsSnapshot> = container.settings.state
    val speechAvailable: StateFlow<Boolean> = container.speech.available
    val ai: StateFlow<AiConfig> = container.ai.state

    private val _aiTest = MutableStateFlow<AiTest?>(null)
    val aiTest: StateFlow<AiTest?> = _aiTest.asStateFlow()

    fun setNewPerDay(value: Int) = container.settings.setNewPerDay(value)
    fun setReviewPerDay(value: Int) = container.settings.setReviewPerDay(value)
    fun setSpeakWord(value: Boolean) = container.settings.setSpeakWord(value)
    fun setSpeakExample(value: Boolean) = container.settings.setSpeakExample(value)
    fun setPictureOnFront(value: Boolean) = container.settings.setPictureOnFront(value)
    fun setFloatingSubtitles(value: Boolean) = container.settings.setFloatingSubtitles(value)
    fun setLanguage(code: String) = container.settings.setLanguage(code)
    val languageChoices: List<Pair<String, String>> = container.settings.languageChoices
    fun resetAll() = viewModelScope.launch { container.repository.resetAll() }

    // A previous test says nothing about the new settings, so it is dropped whenever they change.
    fun setApiKey(value: String) = changeAi { setApiKey(value) }
    fun setEndpoint(value: String) = changeAi { setEndpoint(value) }
    fun setTextModel(value: String) = changeAi { setTextModel(value) }
    fun setEffort(value: String) = changeAi { setEffort(value) }
    fun setGenerateImage(value: Boolean) = changeAi { setGenerateImage(value) }
    fun setImageModel(value: String) = changeAi { setImageModel(value) }

    /** Sends one tiny request with the configured key and model, and reports how long the answer took. */
    fun testConnection() {
        if (_aiTest.value == AiTest.Running) return
        val config = ai.value
        val model = config.textModel.ifBlank { AiConfig.DEFAULT_TEXT_MODEL }
        _aiTest.value = AiTest.Running
        viewModelScope.launch {
            val started = System.currentTimeMillis()
            _aiTest.value = try {
                config.newClient().chat(
                    systemPrompt = "You are a helpful assistant.",
                    userPrompt = "Reply with the single word OK.",
                    options = ChatOptions(model = model, effort = config.effort, jsonResponse = false, maxTokens = 1024),
                )
                AiTest.Ok(model, "%.1f".format((System.currentTimeMillis() - started) / 1000.0))
            } catch (e: BigModelException) {
                AiTest.Failed(AiFailure.API, e.message)
            } catch (e: EmptyAnswerException) {
                AiTest.Failed(AiFailure.TRUNCATED)
            } catch (e: IOException) {
                AiTest.Failed(AiFailure.NETWORK)
            }
        }
    }

    private fun changeAi(change: AiSettings.() -> Unit) {
        container.ai.change()
        _aiTest.value = null
    }
}

/** Daily limits, pronunciation, where the illustration appears, and a reset for all progress. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(onBack: () -> Unit, vm: SettingsViewModel = appViewModel { SettingsViewModel(it) }) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val speechAvailable by vm.speechAvailable.collectAsStateWithLifecycle()
    var confirmReset by remember { mutableStateOf(false) }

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

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                },
                title = { Text(stringResource(R.string.nav_settings)) },
            )
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 32.dp),
        ) {
            SectionHeader(stringResource(R.string.settings_learning))
            StepperRow(
                title = stringResource(R.string.daily_new_limit),
                value = settings.newPerDay,
                step = 5,
                range = 1..200,
                onChange = vm::setNewPerDay,
            )
            StepperRow(
                title = stringResource(R.string.daily_review_limit),
                value = settings.reviewPerDay,
                step = 50,
                range = 10..2000,
                onChange = vm::setReviewPerDay,
            )

            SectionHeader(stringResource(R.string.settings_speech))
            SwitchRow(stringResource(R.string.auto_speak_word), settings.speakWord, vm::setSpeakWord)
            SwitchRow(stringResource(R.string.auto_speak_example), settings.speakExample, vm::setSpeakExample)
            if (!speechAvailable) {
                Text(
                    text = stringResource(R.string.speech_unavailable),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            SectionHeader(stringResource(R.string.settings_illustration))
            SwitchRow(
                title = stringResource(R.string.picture_on_front),
                checked = settings.pictureOnFront,
                onChange = vm::setPictureOnFront,
                subtitle = stringResource(R.string.picture_on_front_hint),
            )

            SectionHeader(stringResource(R.string.settings_listening))
            SwitchRow(
                title = stringResource(R.string.floating_subtitles),
                checked = settings.floatingSubtitles,
                onChange = { enabled ->
                    vm.setFloatingSubtitles(enabled)
                    if (enabled && !overlayAllowed) {
                        runCatching { overlaySettings.launch(FloatingSubtitle.permissionIntent(context)) }
                    }
                },
                subtitle = stringResource(R.string.floating_subtitles_hint),
            )
            if (settings.floatingSubtitles && !overlayAllowed) {
                TextButton(
                    onClick = { runCatching { overlaySettings.launch(FloatingSubtitle.permissionIntent(context)) } },
                    modifier = Modifier.padding(horizontal = 8.dp),
                ) {
                    Text(
                        text = stringResource(R.string.floating_subtitles_need_permission),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }

            SectionHeader(stringResource(R.string.settings_language))
            Row(
                Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                for ((code, name) in vm.languageChoices) {
                    FilterChip(
                        selected = settings.language == code,
                        onClick = { vm.setLanguage(code) },
                        label = { Text(if (code == Settings.LANGUAGE_SYSTEM) stringResource(R.string.language_system) else name) },
                    )
                }
            }

            AiSection(vm)

            SectionHeader(stringResource(R.string.settings_data))
            TextButton(
                onClick = { confirmReset = true },
                modifier = Modifier.padding(horizontal = 8.dp),
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
            ) {
                Text(stringResource(R.string.reset_all_progress))
            }

            SectionHeader(stringResource(R.string.about))
            val context = LocalContext.current
            val version = remember(context) {
                @Suppress("DEPRECATION")
                try {
                    context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()
                } catch (_: PackageManager.NameNotFoundException) {
                    ""
                }
            }
            Text(
                text = stringResource(R.string.version, version),
                modifier = Modifier.padding(horizontal = 16.dp),
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                text = stringResource(R.string.about_body),
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    if (confirmReset) {
        ConfirmDialog(
            title = stringResource(R.string.reset_all_progress),
            text = stringResource(R.string.reset_all_confirm),
            onDismiss = { confirmReset = false },
            onConfirm = {
                vm.resetAll()
                confirmReset = false
            },
            destructive = true,
        )
    }
}

@Composable
internal fun SectionHeader(title: String) {
    Text(
        text = title,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 4.dp),
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.primary,
    )
}

@Composable
private fun StepperRow(title: String, value: Int, step: Int, range: IntRange, onChange: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        FilledTonalIconButton(onClick = { onChange((value - step).coerceAtLeast(range.first)) }, enabled = value > range.first) {
            Icon(Icons.Default.Remove, contentDescription = null)
        }
        Text(
            text = value.toString(),
            modifier = Modifier.width(64.dp),
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
        )
        FilledTonalIconButton(onClick = { onChange((value + step).coerceAtMost(range.last)) }, enabled = value < range.last) {
            Icon(Icons.Default.Add, contentDescription = null)
        }
    }
}

@Composable
internal fun SwitchRow(title: String, checked: Boolean, onChange: (Boolean) -> Unit, subtitle: String? = null) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) {
                Spacer(Modifier.height(2.dp))
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
