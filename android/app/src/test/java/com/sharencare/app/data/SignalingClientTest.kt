package com.sharencare.app.data

import com.google.gson.GsonBuilder
import com.sharencare.app.data.remote.signaling.SignalingEnvelope
import org.junit.Assert.*
import org.junit.Test

class SignalingClientTest {

    private val gson = GsonBuilder().serializeNulls().create()

    @Test
    fun `signaling envelope serializes type correctly`() {
        val envelope = SignalingEnvelope(
            type = "offer",
            payload = mapOf("sdp" to "v=0\r\n..."),
            nonce = "test-nonce-1234",
            timestamp = 1700000000L
        )
        val json = gson.toJson(envelope)
        assertTrue(json.contains("\"type\":\"offer\""))
        assertTrue(json.contains("\"nonce\":\"test-nonce-1234\""))
    }

    @Test
    fun `ice candidate payload round trips correctly`() {
        val envelope = SignalingEnvelope(
            type = "ice_candidate",
            payload = mapOf(
                "candidate" to "candidate:...",
                "sdpMid" to "0",
                "sdpMLineIndex" to 0
            )
        )
        val json = gson.toJson(envelope)
        val decoded = gson.fromJson(json, SignalingEnvelope::class.java)
        assertEquals("ice_candidate", decoded.type)
        assertEquals("candidate:...", decoded.payload["candidate"])
    }

    @Test
    fun `nonce is unique per message`() {
        val e1 = SignalingEnvelope("heartbeat", emptyMap())
        val e2 = SignalingEnvelope("heartbeat", emptyMap())
        assertNotEquals(e1.nonce, e2.nonce)
    }

    @Test
    fun `permissions update payload serializes boolean map`() {
        val envelope = SignalingEnvelope(
            type = "permissions_update",
            payload = mapOf(
                "permissions" to mapOf(
                    "view" to true,
                    "touch" to false,
                    "text_input" to false,
                    "navigation" to false
                )
            )
        )
        val json = gson.toJson(envelope)
        assertTrue(json.contains("permissions_update"))
        assertTrue(json.contains("\"view\":true"))
    }
}
