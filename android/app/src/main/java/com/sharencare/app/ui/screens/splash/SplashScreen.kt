package com.sharencare.app.ui.screens.splash

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sharencare.app.ui.components.AppLogo
import kotlinx.coroutines.delay

@Composable
fun SplashScreen(
    onNavigateToOnboarding: () -> Unit,
    onNavigateToHome: () -> Unit,
    viewModel: SplashViewModel = hiltViewModel()
) {
    val shouldShowOnboarding by viewModel.shouldShowOnboarding.collectAsStateWithLifecycle()

    val scale by rememberInfiniteTransition(label = "logo_pulse").animateFloat(
        initialValue = 0.9f,
        targetValue  = 1.0f,
        animationSpec = infiniteRepeatable(
            animation   = tween(800, easing = EaseInOutSine),
            repeatMode  = RepeatMode.Reverse
        ),
        label = "scale"
    )

    LaunchedEffect(shouldShowOnboarding) {
        val value = shouldShowOnboarding ?: return@LaunchedEffect
        delay(800)
        if (value) onNavigateToOnboarding() else onNavigateToHome()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            AppLogo(
                modifier = Modifier
                    .size(96.dp)
                    .scale(scale)
            )
            Spacer(modifier = Modifier.height(24.dp))
            Text(
                text  = "Share N Care",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                text  = "Secure Remote Access",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
