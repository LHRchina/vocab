package com.picwords.app.data.ai

/** What the AI card generation is doing, or how it ended. */
sealed interface AiStatus {
    data object Idle : AiStatus
    data object NeedKey : AiStatus
    data object NeedWord : AiStatus
    data class Working(val stage: AiStage, val model: String) : AiStatus
    /** `imageFailure` is set when the text was generated but the illustration was not. */
    data class Done(val imageFailure: AiFailure? = null, val detail: String? = null) : AiStatus
    data class Failed(val reason: AiFailure, val detail: String? = null) : AiStatus
}

enum class AiStage { TEXT, IMAGE }

/** Why a generation failed. For [API] the API's own message is available too. */
enum class AiFailure { PARSE, TRUNCATED, NETWORK, API }
