package com.sharencare.app.domain

import com.sharencare.app.data.webrtc.InputEvent
import com.sharencare.app.data.webrtc.InputEventType
import com.sharencare.app.data.webrtc.RemoteInputProtocol
import org.junit.Assert.*
import org.junit.Test

class RemoteInputProtocolTest {

    @Test
    fun `encode and decode round-trip produces identical event`() {
        val event = InputEvent(
            type = InputEventType.TAP,
            x = 0.5f,
            y = 0.75f,
            sessionId = "test-session-123",
            nonce = "fixed-nonce"
        )
        val encoded = RemoteInputProtocol.encode(event)
        val decoded = RemoteInputProtocol.decode(encoded)

        assertNotNull(decoded)
        assertEquals(event.type, decoded!!.type)
        assertEquals(event.x, decoded.x, 0.001f)
        assertEquals(event.y, decoded.y, 0.001f)
        assertEquals(event.sessionId, decoded.sessionId)
        assertEquals(event.nonce, decoded.nonce)
    }

    @Test
    fun `decode returns null for malformed bytes`() {
        val garbage = "not-json-at-all".toByteArray()
        val result = RemoteInputProtocol.decode(garbage)
        assertNull(result)
    }

    @Test
    fun `coordinate normalization stays within bounds`() {
        // Normalized coords must be 0.0 to 1.0
        val event = InputEvent(
            type = InputEventType.TAP,
            x = 1.0f,
            y = 0.0f,
            sessionId = "s"
        )
        val decoded = RemoteInputProtocol.decode(RemoteInputProtocol.encode(event))!!
        assertTrue(decoded.x in 0f..1f)
        assertTrue(decoded.y in 0f..1f)
    }

    @Test
    fun `swipe event preserves start and end points`() {
        val event = InputEvent(
            type = InputEventType.SWIPE,
            x = 0.2f, y = 0.8f,
            x2 = 0.8f, y2 = 0.2f,
            durationMs = 300,
            sessionId = "s"
        )
        val decoded = RemoteInputProtocol.decode(RemoteInputProtocol.encode(event))!!
        assertEquals(InputEventType.SWIPE, decoded.type)
        assertEquals(0.2f, decoded.x, 0.001f)
        assertEquals(0.8f, decoded.x2, 0.001f)
    }
}
