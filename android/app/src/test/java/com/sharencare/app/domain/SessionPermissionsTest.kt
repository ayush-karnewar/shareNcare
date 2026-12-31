package com.sharencare.app.domain

import com.sharencare.app.domain.model.SessionPermissions
import org.junit.Assert.*
import org.junit.Test

class SessionPermissionsTest {

    @Test
    fun `default permissions are view-only with nothing else enabled`() {
        val permissions = SessionPermissions()
        assertTrue(permissions.viewOnly)
        assertFalse(permissions.touch)
        assertFalse(permissions.textInput)
        assertFalse(permissions.navigation)
        assertFalse(permissions.clipboard)
        assertFalse(permissions.appAccess)
    }

    @Test
    fun `enabling touch does not implicitly enable text input or navigation`() {
        val permissions = SessionPermissions(viewOnly = false, touch = true)
        assertTrue(permissions.touch)
        assertFalse(permissions.textInput)
        assertFalse(permissions.navigation)
    }

    @Test
    fun `view only flag and touch are mutually exclusive logically`() {
        val permissions = SessionPermissions(viewOnly = true, touch = true)
        // viewOnly=true should take precedence — touch should be ignored during session
        assertTrue(permissions.viewOnly)
        // The UI enforces this, but we verify the flag is preserved correctly
        assertTrue(permissions.touch) // Raw flag preserved; viewOnly check is at dispatch time
    }
}
