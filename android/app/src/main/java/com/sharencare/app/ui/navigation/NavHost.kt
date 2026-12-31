package com.sharencare.app.ui.navigation

import androidx.compose.runtime.Composable
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.sharencare.app.ui.screens.active.ActiveSessionScreen
import com.sharencare.app.ui.screens.connect.ConnectScreen
import com.sharencare.app.ui.screens.history.ConnectionHistoryScreen
import com.sharencare.app.ui.screens.home.HomeScreen
import com.sharencare.app.ui.screens.incoming.IncomingRequestScreen
import com.sharencare.app.ui.screens.onboarding.OnboardingScreen
import com.sharencare.app.ui.screens.permissions.SessionPermissionsScreen
import com.sharencare.app.ui.screens.privacy.PrivacyInfoScreen
import com.sharencare.app.ui.screens.privacy.PrivacyManagerScreen
import com.sharencare.app.ui.screens.settings.SettingsScreen
import com.sharencare.app.ui.screens.splash.SplashScreen
import com.sharencare.app.ui.screens.contacts.TrustedContactsScreen
import com.sharencare.app.ui.screens.viewer.RemoteViewerScreen

@Composable
fun ShareNCareNavHost() {
    val navController = rememberNavController()

    NavHost(
        navController = navController,
        startDestination = Screen.Splash.route
    ) {
        composable(Screen.Splash.route) {
            SplashScreen(
                onNavigateToOnboarding = { navController.navigate(Screen.Onboarding.route) },
                onNavigateToHome = {
                    navController.navigate(Screen.Home.route) {
                        popUpTo(Screen.Splash.route) { inclusive = true }
                    }
                }
            )
        }

        composable(Screen.Onboarding.route) {
            OnboardingScreen(
                onComplete = {
                    navController.navigate(Screen.Home.route) {
                        popUpTo(Screen.Onboarding.route) { inclusive = true }
                    }
                }
            )
        }

        composable(Screen.Home.route) {
            HomeScreen(
                onNavigateToConnect = { navController.navigate(Screen.Connect.route) },
                onNavigateToHistory = { navController.navigate(Screen.ConnectionHistory.route) },
                onNavigateToContacts = { navController.navigate(Screen.TrustedContacts.route) },
                onNavigateToSettings = { navController.navigate(Screen.Settings.route) },
                onNavigateToPrivacyManager = { navController.navigate(Screen.PrivacyManager.route) },
                onNavigateToIncoming = { requestId ->
                    navController.navigate(Screen.IncomingRequest.withId(requestId))
                },
                onNavigateToActiveSession = { sessionId ->
                    navController.navigate(Screen.ActiveSession.withId(sessionId))
                }
            )
        }

        composable(Screen.Connect.route) {
            ConnectScreen(
                onBack = { navController.popBackStack() },
                onSessionStarted = { sessionId ->
                    navController.navigate(Screen.RemoteViewer.withId(sessionId)) {
                        popUpTo(Screen.Connect.route) { inclusive = true }
                    }
                }
            )
        }

        composable(
            route = Screen.IncomingRequest.route,
            arguments = listOf(navArgument("requestId") { type = NavType.StringType })
        ) { backStackEntry ->
            val requestId = backStackEntry.arguments?.getString("requestId") ?: ""
            IncomingRequestScreen(
                requestId = requestId,
                onAccept = { requestId ->
                    navController.navigate(Screen.SessionPermissions.withId(requestId)) {
                        popUpTo(Screen.IncomingRequest.withId(requestId)) { inclusive = true }
                    }
                },
                onReject = { navController.popBackStack() }
            )
        }

        composable(
            route = Screen.SessionPermissions.route,
            arguments = listOf(navArgument("requestId") { type = NavType.StringType })
        ) { backStackEntry ->
            val requestId = backStackEntry.arguments?.getString("requestId") ?: ""
            SessionPermissionsScreen(
                requestId = requestId,
                onSessionStarted = { sessionId ->
                    navController.navigate(Screen.ActiveSession.withId(sessionId)) {
                        popUpTo(Screen.Home.route)
                    }
                },
                onCancel = { navController.popBackStack() }
            )
        }

        composable(Screen.PrivacyManager.route) {
            PrivacyManagerScreen(onBack = { navController.popBackStack() })
        }

        composable(
            route = Screen.RemoteViewer.route,
            arguments = listOf(navArgument("sessionId") { type = NavType.StringType })
        ) { backStackEntry ->
            val sessionId = backStackEntry.arguments?.getString("sessionId") ?: ""
            RemoteViewerScreen(
                sessionId = sessionId,
                onSessionEnded = {
                    navController.navigate(Screen.Home.route) {
                        popUpTo(Screen.Home.route) { inclusive = true }
                    }
                }
            )
        }

        composable(
            route = Screen.ActiveSession.route,
            arguments = listOf(navArgument("sessionId") { type = NavType.StringType })
        ) { backStackEntry ->
            val sessionId = backStackEntry.arguments?.getString("sessionId") ?: ""
            ActiveSessionScreen(
                sessionId = sessionId,
                onSessionEnded = {
                    navController.navigate(Screen.Home.route) {
                        popUpTo(Screen.Home.route) { inclusive = true }
                    }
                }
            )
        }

        composable(Screen.TrustedContacts.route) {
            TrustedContactsScreen(onBack = { navController.popBackStack() })
        }

        composable(Screen.ConnectionHistory.route) {
            ConnectionHistoryScreen(onBack = { navController.popBackStack() })
        }

        composable(Screen.Settings.route) {
            SettingsScreen(
                onBack = { navController.popBackStack() },
                onNavigateToPrivacyInfo = { navController.navigate(Screen.PrivacyInfo.route) }
            )
        }

        composable(Screen.PrivacyInfo.route) {
            PrivacyInfoScreen(onBack = { navController.popBackStack() })
        }
    }
}
