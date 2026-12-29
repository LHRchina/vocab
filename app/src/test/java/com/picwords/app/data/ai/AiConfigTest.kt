package com.picwords.app.data.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AiConfigTest {
    @Test
    fun `each endpoint has its own chat URL`() {
        val standard = AiConfig(apiKey = "k")
        val coding = AiConfig(apiKey = "k", endpoint = AiConfig.ENDPOINT_CODING)

        assertEquals(BigModelClient.DEFAULT_BASE_URL, standard.chatBaseUrl)
        assertEquals("https://open.bigmodel.cn/api/coding/paas/v4", coding.chatBaseUrl)
    }

    @Test
    fun `a key is configured only when present`() {
        assertFalse(AiConfig().isConfigured)
        assertFalse(AiConfig(apiKey = "   ").isConfigured)
        assertTrue(AiConfig(apiKey = "k").isConfigured)
    }
}
