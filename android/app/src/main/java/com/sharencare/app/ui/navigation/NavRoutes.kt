package com.sharencare.app.ui.navigation

sealed class Screen(val route: String) {
    object Splash : Screen("splash")
    object Onboarding : Screen("onboarding")
    object Home : Screen("home")
    object Connect : Screen("connect")
    object IncomingRequest : Screen("incoming_request/{requestId}") {
        fun withId(requestId: String) = "incoming_request/$requestId"
    }
    object SessionPermissions : Screen("session_permissions/{requestId}") {
        fun withId(requestId: String) = "session_permissions/$requestId"
    }
    object PrivacyManager : Screen("privacy_manager")
    object RemoteViewer : Screen("remote_viewer/{sessionId}") {
        fun withId(sessionId: String) = "remote_viewer/$sessionId"
    }
    object ActiveSession : Screen("active_session/{sessionId}") {
        fun withId(sessionId: String) = "active_session/$sessionId"
    }
    object TrustedContacts : Screen("trusted_contacts")
    object ConnectionHistory : Screen("connection_history")
    object Settings : Screen("settings")
    object PrivacyInfo : Screen("privacy_info")
}
