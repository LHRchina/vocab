package com.picwords.app.ui.listening

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.picwords.app.AppContainer
import com.picwords.app.data.AudioSource
import com.picwords.app.data.Documents
import com.picwords.app.data.subtitles.SubtitleCue
import com.picwords.app.data.subtitles.Subtitles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** A file the user picked, as the picker names it. */
data class ChosenFile(val uri: Uri, val name: String)

enum class ImportProblem { AUDIO_UNREADABLE, SUBTITLES_UNREADABLE, COPY_FAILED }

data class ImportUiState(
    val title: String = "",
    val series: String = "",
    val audio: ChosenFile? = null,
    /** Zero until the audio was read, and also zero when it could not be. */
    val audioDurationMs: Long = 0L,
    val subtitles: ChosenFile? = null,
    /** Lines recognised in the subtitle file: null while none is chosen, -1 when none was recognised. */
    val lineCount: Int? = null,
    val importing: Boolean = false,
    val problem: ImportProblem? = null,
) {
    val canImport: Boolean
        get() = audio != null && audioDurationMs > 0L && lineCount != -1 && title.isNotBlank() && !importing
}

/** Collects an audio file and optional subtitles, then files them as one episode. */
class ImportViewModel(private val container: AppContainer) : ViewModel() {
    private val repo = container.repository
    private val _ui = MutableStateFlow(ImportUiState())
    val ui: StateFlow<ImportUiState> = _ui.asStateFlow()

    private val _imported = MutableSharedFlow<Long>(extraBufferCapacity = 1)
    /** The new episode's id, once it is in the database. */
    val imported: SharedFlow<Long> = _imported.asSharedFlow()

    /** The lines of the chosen subtitle file, as they will be stored. */
    private var cues: List<SubtitleCue> = emptyList()

    /** The title that follows from the audio's name, replaced when another audio file is picked. */
    private var automaticTitle = ""

    fun setTitle(value: String) = _ui.update { it.copy(title = value) }
    fun setSeries(value: String) = _ui.update { it.copy(series = value) }

    fun pickAudio(context: Context, uri: Uri) = viewModelScope.launch {
        val appContext = context.applicationContext
        val name = Documents.displayName(appContext, uri)
        val duration = AudioSource.durationMs(appContext, uri.toString())
        val fromName = name.substringBeforeLast('.')
        _ui.update { state ->
            state.copy(
                title = if (state.title.isBlank() || state.title == automaticTitle) fromName else state.title,
                audio = ChosenFile(uri, name),
                audioDurationMs = duration,
                problem = if (duration > 0L) null else ImportProblem.AUDIO_UNREADABLE,
            )
        }
        automaticTitle = fromName
    }

    fun clearAudio() = _ui.update { it.copy(audio = null, audioDurationMs = 0L, problem = null) }

    fun pickSubtitles(context: Context, uri: Uri) = viewModelScope.launch {
        val appContext = context.applicationContext
        val name = Documents.displayName(appContext, uri)
        val parsed = withContext(Dispatchers.IO) {
            runCatching { Subtitles.parse(Documents.readText(appContext, uri)) }.getOrDefault(emptyList())
        }
        cues = parsed
        _ui.update {
            it.copy(
                subtitles = ChosenFile(uri, name),
                lineCount = if (parsed.isEmpty()) -1 else parsed.size,
                problem = if (parsed.isEmpty()) ImportProblem.SUBTITLES_UNREADABLE else null,
            )
        }
    }

    fun clearSubtitles() {
        cues = emptyList()
        _ui.update { it.copy(subtitles = null, lineCount = null, problem = null) }
    }

    /** Copies the audio into the app and stores the episode; see [imported] for the result. */
    fun import(context: Context) {
        val state = _ui.value
        val audio = state.audio ?: return
        if (!state.canImport) return
        _ui.update { it.copy(importing = true, problem = null) }
        viewModelScope.launch {
            try {
                val id = repo.importEpisode(
                    context.applicationContext,
                    state.title.trim(),
                    state.series.trim(),
                    audio.uri,
                    cues,
                )
                _imported.emit(id)
            } catch (e: Exception) {
                _ui.update { it.copy(importing = false, problem = ImportProblem.COPY_FAILED) }
            }
        }
    }
}
