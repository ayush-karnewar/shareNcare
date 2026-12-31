package com.sharencare.app.ui.screens.viewer

import android.view.SurfaceView
import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.hilt.navigation.compose.hiltViewModel
import com.sharencare.app.ui.theme.ErrorRed
import com.sharencare.app.ui.theme.WarningAmber
import kotlinx.coroutines.launch
import org.webrtc.SurfaceViewRenderer
@Composable
fun RemoteViewerScreen(
    sessionId: String,
    onSessionEnded: () -> Unit,
    viewModel: RemoteViewerViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    var showControls by remember { mutableStateOf(true) }
    var surfaceViewRenderer by remember { mutableStateOf<SurfaceViewRenderer?>(null) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(sessionId) { viewModel.initSession(sessionId) }
    LaunchedEffect(uiState.sessionEnded) { if (uiState.sessionEnded) onSessionEnded() }

    LaunchedEffect(surfaceViewRenderer) {
        surfaceViewRenderer?.let { renderer ->
            viewModel.attachRenderer(renderer)
        }
    }

    // Auto-hide controls
    LaunchedEffect(showControls) {
        if (showControls) {
            kotlinx.coroutines.delay(4000)
            showControls = false
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        // Remote screen surface
        if (uiState.isConnected) {
            AndroidView(
                factory = { ctx ->
                    SurfaceViewRenderer(ctx).also {
                        it.init(viewModel.getEglBaseContext(), null)
                        it.setMirror(false)
                        it.setEnableHardwareScaler(true)
                        surfaceViewRenderer = it
                    }
                },
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(uiState.permissions) {
                        detectTapGestures(
                            onTap = { offset ->
                                showControls = !showControls
                                viewModel.onTap(offset)
                            },
                            onLongPress = { offset ->
                                viewModel.onLongPress(offset)
                            }
                        )
                    }
                    .pointerInput(uiState.permissions) {
                        detectDragGestures(
                            onDragStart = { },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                viewModel.onDrag(change.position, dragAmount)
                            },
                            onDragEnd = {
                                viewModel.onDragEnd()
                            }
                        )
                    }
                    .pointerInput(Unit) {
                        detectTransformGestures { _, _, zoom, _ ->
                            // pinch-to-zoom future feature placeholder
                        }
                    }
            )
        } else {
            // Connecting state
            Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                CircularProgressIndicator(color = Color.White)
                Spacer(Modifier.height(16.dp))
                Text("Connecting...", color = Color.White, style = MaterialTheme.typography.bodyLarge)
            }
        }

        // Privacy restriction overlay
        AnimatedVisibility(
            visible = uiState.isPrivacyRestricted,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.95f)),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(32.dp)) {
                    Icon(Icons.Outlined.VisibilityOff, null, tint = Color.White,
                        modifier = Modifier.size(56.dp))
                    Spacer(Modifier.height(16.dp))
                    Text("Screen Hidden", style = MaterialTheme.typography.headlineSmall,
                        color = Color.White, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "The host has restricted viewing of this content.\n${uiState.restrictedAppName ?: ""}",
                        style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(0.7f),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                }
            }
        }

        // Overlay controls (auto-hide)
        AnimatedVisibility(
            visible = showControls,
            enter = fadeIn() + slideInVertically(),
            exit = fadeOut() + slideOutVertically(),
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            ViewerTopBar(
                peerName = uiState.peerName,
                quality = uiState.quality,
                latencyMs = uiState.networkStats?.latencyMs,
                onDisconnect = viewModel::disconnect,
                onQualityChange = viewModel::cycleQuality
            )
        }
    }
}

@Composable
private fun ViewerTopBar(
    peerName: String,
    quality: String,
    latencyMs: Int?,
    onDisconnect: () -> Unit,
    onQualityChange: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = Color.Black.copy(alpha = 0.7f)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .statusBarsPadding(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(peerName, style = MaterialTheme.typography.titleSmall,
                    color = Color.White, fontWeight = FontWeight.SemiBold)
                latencyMs?.let {
                    Text("${it}ms · $quality", style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(0.6f))
                }
            }
            IconButton(onClick = onQualityChange) {
                Icon(Icons.Outlined.Hd, null, tint = Color.White)
            }
            IconButton(onClick = onDisconnect) {
                Icon(Icons.Outlined.CallEnd, null, tint = ErrorRed)
            }
        }
    }
}
