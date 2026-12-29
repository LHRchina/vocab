package com.picwords.app.data.ai

/** Asks GLM for the Chinese translation of one line of an episode. */
object SentenceTranslator {
    const val SYSTEM_PROMPT = "你是英译中译者。用户会给你一句英语，多为播客对话，由语音识别转写，可能有识别错误，请结合语境理解。" +
        "把它翻译成自然流畅的简体中文，只输出译文，不要解释，不要加引号。"

    /** Translation is simple, so the model is not asked to think hard; this keeps the wait short. */
    const val EFFORT = "low"

    fun clean(answer: String): String = answer.trim().trim('"', '“', '”').trim()
}
