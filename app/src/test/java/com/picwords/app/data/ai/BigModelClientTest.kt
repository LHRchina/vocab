package com.picwords.app.data.ai

import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Runs the client against a local server that imitates open.bigmodel.cn, so the wire format is checked. */
class BigModelClientTest {
    private lateinit var server: MockWebServer
    private lateinit var client: BigModelClient

    @Before
    fun startServer() {
        server = MockWebServer()
        server.start()
        client = BigModelClient("test-key", chatBaseUrl = server.url("/api/paas/v4").toString().trimEnd('/'))
    }

    @After
    fun stopServer() {
        server.shutdown()
    }

    @Test
    fun `chat sends the model, effort and JSON mode and returns only the answer`() = runBlocking {
        server.enqueue(reply(chatReply("{\"meaning\":\"x\"}")))

        val answer = client.chat("system text", "user text", ChatOptions(model = "glm-5.4", effort = "high"))

        assertEquals("{\"meaning\":\"x\"}", answer)
        val request = server.takeRequest()
        assertEquals("POST", request.method)
        assertEquals("/api/paas/v4/chat/completions", request.path)
        assertEquals("Bearer test-key", request.getHeader("Authorization"))
        val body = JSONObject(request.body.readUtf8())
        assertEquals("glm-5.4", body.getString("model"))
        assertEquals("high", body.getString("reasoning_effort"))
        assertEquals("enabled", body.getJSONObject("thinking").getString("type"))
        assertEquals("json_object", body.getJSONObject("response_format").getString("type"))
        val messages = body.getJSONArray("messages")
        assertEquals("system", messages.getJSONObject(0).getString("role"))
        assertEquals("system text", messages.getJSONObject(0).getString("content"))
        assertEquals("user text", messages.getJSONObject(1).getString("content"))
    }

    @Test
    fun `chat retries without thinking and JSON mode when the API rejects those parameters`() = runBlocking {
        server.enqueue(reply("""{"error":{"code":"1211","message":"不支持的参数"}}""", status = 400))
        server.enqueue(reply(chatReply("plain answer")))

        val answer = client.chat("system text", "user text", ChatOptions(model = "glm-4-flash", effort = "high"))

        assertEquals("plain answer", answer)
        val retry = JSONObject(server.takeRequest().body.readUtf8()) // the rejected request
        assertTrue(retry.has("reasoning_effort"))
        val second = JSONObject(server.takeRequest().body.readUtf8())
        assertFalse(second.has("reasoning_effort"))
        assertFalse(second.has("thinking"))
        assertFalse(second.has("response_format"))
        assertEquals("glm-4-flash", second.getString("model"))
        assertEquals(2, second.getJSONArray("messages").length())
    }

    @Test
    fun `an error reply is reported with the API's code and message`() {
        server.enqueue(reply("""{"error":{"code":"1000","message":"Authorization Token 非法"}}""", status = 401))

        val error = assertThrows(BigModelException::class.java) {
            runBlocking { client.chat("system", "user", ChatOptions(model = "glm-5.4", effort = "high")) }
        }
        assertEquals("1000", error.code)
        assertEquals(401, error.httpStatus)
        assertEquals("Authorization Token 非法", error.message)
    }

    @Test
    fun `an error reply without a JSON body still becomes an exception`() {
        server.enqueue(reply("<html>bad gateway</html>", status = 502))

        val error = assertThrows(BigModelException::class.java) {
            runBlocking { client.chat("system", "user", ChatOptions(model = "glm-5.4", effort = "high")) }
        }
        assertEquals("502", error.code)
        assertEquals(502, error.httpStatus)
    }

    @Test
    fun `an answer that is empty because reasoning used all the tokens is reported as such`() {
        server.enqueue(reply(chatReply("")))

        assertThrows(EmptyAnswerException::class.java) {
            runBlocking { client.chat("system", "user", ChatOptions(model = "glm-5.4", effort = "high")) }
        }
    }

    @Test
    fun `image generation sends the prompt and returns the temporary URL`() = runBlocking {
        server.enqueue(reply("""{"created":1,"data":[{"url":"https://img.example/a.png"}]}"""))

        val url = client.generateImageUrl("a flat picture", model = "cogview-4", size = "1024x1024")

        assertEquals("https://img.example/a.png", url)
        val request = server.takeRequest()
        assertEquals("/api/paas/v4/images/generations", request.path)
        assertEquals("Bearer test-key", request.getHeader("Authorization"))
        val body = JSONObject(request.body.readUtf8())
        assertEquals("cogview-4", body.getString("model"))
        assertEquals("1024x1024", body.getString("size"))
        assertEquals("a flat picture", body.getString("prompt"))
    }

    @Test
    fun `images go to the image endpoint even when chat uses another one`() = runBlocking {
        server.enqueue(reply("""{"created":1,"data":[{"url":"https://img.example/a.png"}]}"""))
        // The key is the dummy one every test in this class uses; only the mock server ever sees it.
        val codingChat = BigModelClient(
            "test-key",
            chatBaseUrl = server.url("/api/coding/paas/v4").toString().trimEnd('/'),
            imageBaseUrl = server.url("/api/paas/v4").toString().trimEnd('/'),
        )

        codingChat.generateImageUrl("a flat picture", model = "cogview-3-flash", size = "1024x1024")

        val request = server.takeRequest()
        assertEquals("/api/paas/v4/images/generations", request.path)
        assertEquals("cogview-3-flash", JSONObject(request.body.readUtf8()).getString("model"))
    }

    @Test
    fun `download fetches the bytes behind a URL without sending the API key`() = runBlocking {
        server.enqueue(MockResponse().setBody("image-bytes"))
        val url = server.url("/img.png").toString()

        val bytes = client.download(url)

        assertEquals("image-bytes", bytes.toString(Charsets.UTF_8))
        val request = server.takeRequest()
        assertEquals("GET", request.method)
        assertNull(request.getHeader("Authorization"))
    }

    private fun reply(body: String, status: Int = 200) = MockResponse().setResponseCode(status).setBody(body)

    private fun chatReply(content: String): String = JSONObject()
        .put("id", "1")
        .put(
            "choices",
            JSONArray().put(
                JSONObject().put("index", 0).put("finish_reason", "stop").put(
                    "message",
                    JSONObject().put("role", "assistant").put("reasoning_content", "let me think…").put("content", content),
                ),
            ),
        )
        .toString()
}
