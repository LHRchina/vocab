package com.picwords.app.data.ai

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class AiConfig(
    /**
     * API key from open.bigmodel.cn. A standard key goes with the standard endpoint and a GLM Coding Plan key
     * with the Coding Plan endpoint, although the plan's terms only allow it inside the supported coding tools.
     */
    val apiKey: String = "",
    /** Which endpoint the key belongs to: [ENDPOINT_STANDARD] or [ENDPOINT_CODING]. */
    val endpoint: String = ENDPOINT_STANDARD,
    val textModel: String = DEFAULT_TEXT_MODEL,
    /** How hard the model thinks before answering; one of [EFFORTS]. */
    val effort: String = DEFAULT_EFFORT,
    /** Also generate an illustration when a card is generated. */
    val generateImage: Boolean = true,
    val imageModel: String = DEFAULT_IMAGE_MODEL,
) {
    val isConfigured: Boolean get() = apiKey.isNotBlank()

    /** Base URL of the chat endpoint that goes with the key. */
    val chatBaseUrl: String
        get() = if (endpoint == ENDPOINT_CODING) BigModelClient.CODING_BASE_URL else BigModelClient.DEFAULT_BASE_URL

    /** A client for this configuration: chat on the key's own endpoint, images on the standard one. */
    fun newClient() = BigModelClient(apiKey, chatBaseUrl, BigModelClient.DEFAULT_BASE_URL)

    companion object {
        const val ENDPOINT_STANDARD = "standard"
        const val ENDPOINT_CODING = "coding"
        const val DEFAULT_TEXT_MODEL = "glm-5.4"
        const val DEFAULT_EFFORT = "high"
        const val DEFAULT_IMAGE_MODEL = "cogview-4"
        /** Free, and therefore the one that works without a topped-up balance. */
        const val FREE_IMAGE_MODEL = "cogview-3-flash"
        val EFFORTS = listOf("low", "high", "max")
    }
}

/**
 * AI options, including the API key. They live in their own preferences file, which the backup rules leave
 * out, so the key never leaves the device in a backup.
 */
class AiSettings(context: Context) {
    private val prefs = context.getSharedPreferences("ai_secrets", Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(read())
    val state: StateFlow<AiConfig> = _state.asStateFlow()

    private fun read() = AiConfig(
        apiKey = prefs.getString(API_KEY, "").orEmpty(),
        endpoint = prefs.getString(ENDPOINT, AiConfig.ENDPOINT_STANDARD) ?: AiConfig.ENDPOINT_STANDARD,
        textModel = prefs.getString(TEXT_MODEL, AiConfig.DEFAULT_TEXT_MODEL) ?: AiConfig.DEFAULT_TEXT_MODEL,
        effort = prefs.getString(EFFORT, AiConfig.DEFAULT_EFFORT) ?: AiConfig.DEFAULT_EFFORT,
        generateImage = prefs.getBoolean(GENERATE_IMAGE, true),
        imageModel = prefs.getString(IMAGE_MODEL, AiConfig.DEFAULT_IMAGE_MODEL) ?: AiConfig.DEFAULT_IMAGE_MODEL,
    )

    private fun edit(block: SharedPreferences.Editor.() -> Unit) {
        prefs.edit().apply(block).apply()
        _state.value = read()
    }

    fun setApiKey(value: String) = edit { putString(API_KEY, value.trim()) }
    fun setEndpoint(value: String) = edit { putString(ENDPOINT, value) }
    fun setTextModel(value: String) = edit { putString(TEXT_MODEL, value.trim()) }
    fun setEffort(value: String) = edit { putString(EFFORT, value) }
    fun setGenerateImage(value: Boolean) = edit { putBoolean(GENERATE_IMAGE, value) }
    fun setImageModel(value: String) = edit { putString(IMAGE_MODEL, value.trim()) }

    private companion object {
        const val API_KEY = "api_key"
        const val ENDPOINT = "endpoint"
        const val TEXT_MODEL = "text_model"
        const val EFFORT = "effort"
        const val GENERATE_IMAGE = "generate_image"
        const val IMAGE_MODEL = "image_model"
    }
}
