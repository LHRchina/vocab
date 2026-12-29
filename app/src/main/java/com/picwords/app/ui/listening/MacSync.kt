package com.picwords.app.ui.listening

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.picwords.app.AppContainer
import com.picwords.app.PicWordsApp
import com.picwords.app.R
import com.picwords.app.data.sync.*
import com.picwords.app.ui.appContainer
import com.picwords.app.ui.appViewModel
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONObject
import java.io.File
import java.util.UUID
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private val importing = Mutex()

internal data class MacUi(
    val busy: Boolean = false, val saving: Boolean = false, val megabytes: Int = 0,
    val percent: Int? = null, val error: Int? = null, val result: MacResult? = null,
)

internal class MacSyncModel(private val app: AppContainer, initial: String?) : ViewModel() {
    val state = MutableStateFlow(MacUi())
    var visible by mutableStateOf(initial != null)
    var link by mutableStateOf(initial.orEmpty())

    fun close() {
        if (state.value.busy) return
        visible = false
        link = ""
        state.value = MacUi()
    }

    fun receive(uri: Uri?) {
        if (state.value.busy) return
        val endpoint = MacLink.parse(link)
        if (uri == null && endpoint == null) {
            state.value = MacUi(error = R.string.mac_invalid)
            return
        }
        state.value = MacUi(busy = true)
        val ctx = app.appContext
        viewModelScope.launch(Dispatchers.IO) {
            val stage = File(ctx.cacheDir, "mac-" + UUID.randomUUID())
            var error = if (uri != null) R.string.mac_file_error else R.string.mac_network_error
            try {
                check(stage.mkdir())
                val job = currentCoroutineContext()
                var total = 0L
                val progress: (Long) -> Unit = { size ->
                    job.ensureActive()
                    state.value = MacUi(busy = true, megabytes = (size / 1048576).toInt(),
                        percent = if (total > 0) (100 * size / total).coerceAtMost(99).toInt() else null)
                }
                val pack = if (uri == null) {
                    endpoint!!.receive { input, length ->
                        total = length
                        MacReader.read(input, stage, progress)
                    }
                } else {
                    requireNotNull(ctx.contentResolver.openInputStream(uri)).use { MacReader.read(it, stage, progress) }
                }
                error = R.string.mac_file_error
                state.value = MacUi(busy = true, saving = true)
                (ctx as PicWordsApp).seeded.join()
                val result = importing.withLock { app.repository.macImport.merge(ctx, pack) }
                state.value = MacUi(result = result)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                state.value = MacUi(error = error)
            } finally {
                stage.deleteRecursively()
            }
        }
    }
}

@Composable
internal fun SyncAction(invitation: String?, vm: MacSyncModel = appViewModel { MacSyncModel(it, invitation) }) {
    val status by vm.state.collectAsStateWithLifecycle()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.receive(uri)
    }
    TextButton(onClick = { vm.visible = true }) { Text(stringResource(R.string.mac_sync)) }
    if (!vm.visible) return
    AlertDialog(
        onDismissRequest = vm::close,
        title = { Text(stringResource(R.string.mac_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                val result = status.result
                when {
                    status.busy -> {
                        val percent = status.percent
                        if (percent == null) LinearProgressIndicator(Modifier.fillMaxWidth())
                        else LinearProgressIndicator(progress = { percent / 100f }, modifier = Modifier.fillMaxWidth())
                        Text(if (status.saving) stringResource(R.string.mac_saving)
                             else stringResource(R.string.mac_loading, status.megabytes) + (percent?.let { " · $it%" } ?: ""))
                    }
                    result != null -> Text(stringResource(R.string.mac_done, result.newEpisodes, result.newCards, result.updates))
                    else -> {
                        Text(stringResource(R.string.mac_steps))
                        Text(stringResource(R.string.mac_safe), style = MaterialTheme.typography.bodySmall)
                        OutlinedTextField(vm.link, { vm.link = it.take(256) }, singleLine = true,
                            label = { Text(stringResource(R.string.mac_link)) },
                            visualTransformation = PasswordVisualTransformation())
                        OutlinedButton(onClick = { picker.launch(arrayOf("*/*")) }, modifier = Modifier.fillMaxWidth()) {
                            Text(stringResource(R.string.mac_file))
                        }
                        status.error?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error) }
                    }
                }
            }
        },
        confirmButton = {
            if (!status.busy && status.result == null) {
                Button(onClick = { vm.receive(null) }, enabled = vm.link.isNotBlank()) {
                    Text(stringResource(R.string.mac_receive))
                }
            }
        },
        dismissButton = {
            if (!status.busy) TextButton(onClick = vm::close) { Text(stringResource(R.string.extract_close)) }
        },
    )
}

@Composable
internal fun MacStudyRow(id: Long, pause: () -> Unit, jump: (Int) -> Unit) {
    val repo = appContainer().repository
    val data by produceState<JSONObject?>(null, id) { value = repo.macImport.study(id) }
    val material = data ?: return
    val sections = listOf(R.string.mac_before, R.string.mac_terms, R.string.mac_after)
    var tab by remember(id) { mutableIntStateOf(-1) }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
        sections.forEachIndexed { i, label ->
            TextButton(onClick = { pause(); tab = i }) { Text(stringResource(label)) }
        }
    }
    if (tab < 0) return
    val section = tab
    val list = remember(material, section) {
        if (section == 1) material.getJSONArray("terms")
        else material.getJSONObject("practice").getJSONArray(if (section == 0) "before" else "after")
    }
    fun replay(i: Int) { tab = -1; jump(i) }
    AlertDialog(onDismissRequest = { tab = -1 }, title = { Text(stringResource(sections[section])) },
        text = {
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 430.dp)) {
                items(list.length()) { i ->
                    val row = list.getJSONObject(i)
                    if (section == 1) {
                        TextButton(onClick = { replay(row.getInt("index")) }, modifier = Modifier.fillMaxWidth()) {
                            Text(row.getString("word"), Modifier.weight(1f))
                            Text("× " + row.getInt("count"))
                        }
                    } else {
                        var show by remember { mutableStateOf(false) }
                        Text((i + 1).toString() + ". " + row.getString("question"), Modifier.padding(top = 12.dp))
                        if (show) {
                            Text(row.getString("chinese"), Modifier.padding(vertical = 6.dp))
                            Text(row.getString("hint"), color = MaterialTheme.colorScheme.primary)
                        }
                        Row {
                            TextButton(onClick = { show = !show }) { Text(stringResource(R.string.mac_hint)) }
                            if (row.has("cue")) TextButton(onClick = { replay(row.getInt("cue")) }) {
                                Text(stringResource(R.string.mac_replay))
                            }
                        }
                    }
                    HorizontalDivider()
                }
            }
        },
        confirmButton = { TextButton(onClick = { tab = -1 }) { Text(stringResource(R.string.extract_close)) } })
}
