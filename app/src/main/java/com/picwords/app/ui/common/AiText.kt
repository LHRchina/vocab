package com.picwords.app.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.picwords.app.R
import com.picwords.app.data.ai.AiFailure

/** A sentence explaining why an AI request failed; for API errors it quotes the API's own message. */
@Composable
fun AiFailure.label(detail: String?): String = when (this) {
    AiFailure.NETWORK -> stringResource(R.string.ai_failed_network)
    AiFailure.PARSE -> stringResource(R.string.ai_failed_parse)
    AiFailure.TRUNCATED -> stringResource(R.string.ai_failed_truncated)
    AiFailure.API -> stringResource(R.string.ai_failed_api, detail.orEmpty())
}
