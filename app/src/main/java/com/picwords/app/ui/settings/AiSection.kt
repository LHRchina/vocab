package com.picwords.app.ui.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.picwords.app.R
import com.picwords.app.data.ai.AiConfig
import com.picwords.app.ui.common.label

/** Endpoint, key, models and reasoning effort for GLM card generation, plus a button that tries them out. */
@Composable
internal fun AiSection(vm: SettingsViewModel) {
    val ai by vm.ai.collectAsStateWithLifecycle()
    val test by vm.aiTest.collectAsStateWithLifecycle()
    var keyVisible by remember { mutableStateOf(false) }
    val codingPlan = ai.endpoint == AiConfig.ENDPOINT_CODING

    SectionHeader(stringResource(R.string.ai_section))
    Hint(stringResource(R.string.ai_intro))

    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(stringResource(R.string.ai_endpoint), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        FilterChip(
            selected = !codingPlan,
            onClick = { vm.setEndpoint(AiConfig.ENDPOINT_STANDARD) },
            label = { Text(stringResource(R.string.ai_endpoint_standard)) },
        )
        FilterChip(
            selected = codingPlan,
            onClick = { vm.setEndpoint(AiConfig.ENDPOINT_CODING) },
            label = { Text(stringResource(R.string.ai_endpoint_coding)) },
        )
    }
    if (codingPlan) Hint(stringResource(R.string.ai_coding_notice))

    OutlinedTextField(
        value = ai.apiKey,
        onValueChange = vm::setApiKey,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        label = { Text(stringResource(R.string.ai_api_key)) },
        singleLine = true,
        visualTransformation = if (keyVisible) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        trailingIcon = {
            val toggle = if (keyVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility
            IconButton(onClick = { keyVisible = !keyVisible }) { Icon(toggle, contentDescription = null) }
        },
    )
    Hint(stringResource(R.string.ai_api_key_hint))

    OutlinedTextField(
        value = ai.textModel,
        onValueChange = vm::setTextModel,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        label = { Text(stringResource(R.string.ai_text_model)) },
        placeholder = { Text(AiConfig.DEFAULT_TEXT_MODEL) },
        singleLine = true,
    )
    if (!codingPlan) Hint(stringResource(R.string.ai_text_model_hint))

    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(stringResource(R.string.ai_effort), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        for (effort in AiConfig.EFFORTS) {
            FilterChip(
                selected = ai.effort == effort,
                onClick = { vm.setEffort(effort) },
                label = { Text(stringResource(effort.labelRes())) },
            )
        }
    }

    // Illustrations always come from the standard endpoint, whichever endpoint the chat key belongs to.
    SwitchRow(stringResource(R.string.ai_image), ai.generateImage, vm::setGenerateImage)
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(stringResource(R.string.ai_image_model), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        ImageModelChip(AiConfig.DEFAULT_IMAGE_MODEL, R.string.ai_image_model_paid, ai.imageModel, vm::setImageModel)
        ImageModelChip(AiConfig.FREE_IMAGE_MODEL, R.string.ai_image_model_free, ai.imageModel, vm::setImageModel)
    }
    Hint(stringResource(R.string.ai_image_model_hint))

    Row(
        Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FilledTonalButton(
            onClick = vm::testConnection,
            enabled = ai.isConfigured && test != AiTest.Running,
        ) {
            Text(stringResource(R.string.ai_test_connection))
        }
        Spacer(Modifier.size(16.dp))
        val message = when (val current = test) {
            null -> null
            AiTest.Running -> null
            is AiTest.Ok -> stringResource(R.string.ai_test_ok, current.model, current.seconds)
            is AiTest.Failed -> current.reason.label(current.detail)
        }
        if (message != null) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = if (test is AiTest.Failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
        } else if (test == AiTest.Running) {
            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
        }
    }
}

@Composable
private fun ImageModelChip(model: String, @StringRes label: Int, current: String, onClick: (String) -> Unit) {
    FilterChip(selected = current == model, onClick = { onClick(model) }, label = { Text(stringResource(label)) })
}

@Composable
private fun Hint(text: String) {
    Text(
        text = text,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

private fun String.labelRes(): Int = when (this) {
    "low" -> R.string.ai_effort_low
    "max" -> R.string.ai_effort_max
    else -> R.string.ai_effort_high
}
