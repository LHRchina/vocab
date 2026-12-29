package com.picwords.app.data.ai

import com.picwords.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL

/** An error reported by the API, or a reply that was not 2xx. [code] is the API's error code when it sent one. */
class BigModelException(val code: String, val httpStatus: Int, override val message: String) : IOException(message)

/** The model spent its whole output budget on reasoning and returned no answer. */
class EmptyAnswerException : IOException()

data class ChatOptions(
    val model: String,
    val effort: String,
    /** Ask the API for a JSON object as the answer. */
    val jsonResponse: Boolean = true,
    val maxTokens: Int = 8192,
)

/** Minimal client for the chat-completion and image-generation endpoints of open.bigmodel.cn. */
class BigModelClient(
    private val apiKey: String,
    private val chatBaseUrl: String = DEFAULT_BASE_URL,
    /** Only the standard endpoint serves images, whichever endpoint the chat key belongs to. */
    private val imageBaseUrl: String = chatBaseUrl,
) {
    /** Runs one chat turn and returns the assistant's final answer, not its reasoning. */
    suspend fun chat(systemPrompt: String, userPrompt: String, options: ChatOptions): String = withContext(Dispatchers.IO) {
        val messages = JSONArray()
            .put(message("system", systemPrompt))
            .put(message("user", userPrompt))
        val full = JSONObject()
            .put("model", options.model)
            .put("messages", messages)
            .put("max_tokens", options.maxTokens)
            .put("thinking", JSONObject().put("type", "enabled"))
            .put("reasoning_effort", options.effort)
        if (options.jsonResponse) full.put("response_format", JSONObject().put("type", "json_object"))

        val reply = try {
            post("$chatBaseUrl/chat/completions", full)
        } catch (e: BigModelException) {
            // Models that predate thinking and JSON mode reject those parameters; ask again without them.
            if (e.httpStatus != HTTP_BAD_REQUEST) throw e
            post("$chatBaseUrl/chat/completions", JSONObject().put("model", options.model).put("messages", messages).put("max_tokens", options.maxTokens))
        }
        val choice = reply.getJSONArray("choices").optJSONObject(0) ?: throw EmptyAnswerException()
        val content = choice.optJSONObject("message")?.optString("content").orEmpty()
        if (content.isBlank()) throw EmptyAnswerException()
        content
    }

    /** Generates one image and returns its temporary URL, which the API keeps valid for 30 days. */
    suspend fun generateImageUrl(prompt: String, model: String, size: String): String = withContext(Dispatchers.IO) {
        val reply = post(
            "$imageBaseUrl/images/generations",
            JSONObject().put("model", model).put("prompt", prompt).put("size", size),
        )
        reply.getJSONArray("data").optJSONObject(0)?.optString("url")?.takeIf { it.isNotBlank() }
            ?: throw EmptyAnswerException()
    }

    suspend fun download(url: String): ByteArray = withContext(Dispatchers.IO) {
        val connection = open(url).apply {
            requestMethod = "GET"
            readTimeout = DOWNLOAD_TIMEOUT_MS
        }
        try {
            val status = connection.responseCode
            if (status !in 200..299) throw IOException("HTTP $status")
            connection.inputStream.use { it.readBytes(MAX_DOWNLOAD_BYTES) }
        } finally {
            connection.disconnect()
        }
    }

    private fun message(role: String, content: String) = JSONObject().put("role", role).put("content", content)

    private fun post(url: String, body: JSONObject): JSONObject {
        val connection = open(url).apply {
            requestMethod = "POST"
            doOutput = true
            setRequestProperty("Authorization", "Bearer $apiKey")
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
            setRequestProperty("Accept", "application/json")
        }
        try {
            connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.use { it.readBytes(MAX_REPLY_BYTES).toString(Charsets.UTF_8) }.orEmpty()
            if (status !in 200..299) throw apiError(status, text)
            return JSONObject(text)
        } finally {
            connection.disconnect()
        }
    }

    private fun open(url: String): HttpURLConnection = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = CONNECT_TIMEOUT_MS
        readTimeout = READ_TIMEOUT_MS
    }

    private fun apiError(status: Int, text: String): BigModelException {
        val error = runCatching { JSONObject(text).optJSONObject("error") }.getOrNull()
        return BigModelException(
            code = error?.optString("code")?.takeIf { it.isNotBlank() } ?: status.toString(),
            httpStatus = status,
            message = error?.optString("message")?.takeIf { it.isNotBlank() } ?: "HTTP $status",
        )
    }

    private fun InputStream.readBytes(limit: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(16 * 1024)
        while (true) {
            val read = read(buffer)
            if (read == -1) break
            if (out.size() + read > limit) throw IOException("reply too large")
            out.write(buffer, 0, read)
        }
        return out.toByteArray()
    }

    companion object {
        /** open.bigmodel.cn unless the build was given another endpoint; see tools/mock_bigmodel.py. */
        const val DEFAULT_BASE_URL = BuildConfig.AI_BASE_URL

        /** The endpoint that goes with a GLM Coding Plan key; standard keys do not work here and vice versa. */
        const val CODING_BASE_URL = "https://open.bigmodel.cn/api/coding/paas/v4"
        private const val HTTP_BAD_REQUEST = 400
        private const val CONNECT_TIMEOUT_MS = 20_000
        private const val READ_TIMEOUT_MS = 120_000
        private const val DOWNLOAD_TIMEOUT_MS = 60_000
        private const val MAX_REPLY_BYTES = 4 * 1024 * 1024
        private const val MAX_DOWNLOAD_BYTES = 25 * 1024 * 1024
    }
}
