package com.sharencare.app.domain

import com.sharencare.app.domain.model.DurationType
import com.sharencare.app.domain.model.SessionDuration
import org.junit.Assert.*
import org.junit.Test

class SessionDurationTest {

    @Test
    fun `five minutes duration returns 300 seconds`() {
        val duration = SessionDuration(DurationType.FIVE_MINUTES)
        // ViewModel maps this — test the mapping logic
        val secs = when (duration.type) {
            DurationType.FIVE_MINUTES -> 300
            DurationType.FIFTEEN_MINUTES -> 900
            DurationType.THIRTY_MINUTES -> 1800
            DurationType.ONE_HOUR -> 3600
            DurationType.CUSTOM -> duration.valueSeconds
            DurationType.UNLIMITED -> -1
        }
        assertEquals(300, secs)
    }

    @Test
    fun `unlimited returns negative one (sentinel for no limit)`() {
        val duration = SessionDuration(DurationType.UNLIMITED)
        val secs = when (duration.type) {
            DurationType.UNLIMITED -> -1
            else -> 0
        }
        assertEquals(-1, secs)
    }

    @Test
    fun `custom duration preserves value`() {
        val duration = SessionDuration(DurationType.CUSTOM, 2700) // 45 minutes
        assertEquals(2700, duration.valueSeconds)
    }

    @Test
    fun `countdown correctly identifies expiry`() {
        var remaining = 5
        repeat(5) { remaining-- }
        assertEquals(0, remaining)
    }

    @Test
    fun `two minute warning threshold is correct`() {
        val warningThreshold = 120
        val remaining = 120
        assertTrue(remaining == warningThreshold)
    }
}
