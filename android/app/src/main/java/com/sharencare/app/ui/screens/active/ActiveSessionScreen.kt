package com.sharencare.app.ui.screens.active

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.sharencare.app.domain.model.*
import com.sharencare.app.ui.components.*
import com.sharencare.app.ui.theme.*
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ActiveSessionScreen(
    sessionId: String,
    onSessionEnded: () -> Unit,
    viewModel: ActiveSessionViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()

    LaunchedEffect(sessionId) { viewModel.loadSession(sessionId) }
    LaunchedEffect(uiState.sessionEnded) {
        if (uiState.sessionEnded) onSessionEnded()
    }

    // Extension dialog
    if (uiState.showExtendDialog) {
        ExtendSessionDialog(
            currentMinutes = uiState.extensionMinutes,
            onConfirm = { viewModel.extendSession(it) },
            onDismiss = viewModel::hideExtendDialog
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Active Session", fontWeight = FontWeight.SemiBold) },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Session status card
            SessionStatusCard(uiState)

            // Network quality
            uiState.networkStats?.let { NetworkStatsCard(it) }

            // Live permissions panel
            SectionHeader("Live Permissions")
            LivePermissionsPanel(
                permissions = uiState.permissions,
                viewOnly = uiState.permissions.viewOnly,
                onPermissionsChanged = viewModel::updatePermissions
            )

            // Session actions
            SectionHeader("Session Controls")
            SessionControlsGrid(
                isPaused = uiState.isPaused,
                onPause = viewModel::pauseSharing,
                onExtend = viewModel::showExtendDialog,
                onDisconnect = viewModel::disconnectImmediately
            )

            // Danger zone
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = viewModel::disconnectImmediately,
                modifier = Modifier.fillMaxWidth().height(52.dp),
                shape = MaterialTheme.shapes.medium,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer
                ),
                enabled = !uiState.isEnding
            ) {
                Icon(Icons.Outlined.LinkOff, null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text("Disconnect Immediately", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun SessionStatusCard(uiState: ActiveSessionUiState) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column {
                    Text("Connected to", style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        uiState.config?.controllerNickname ?: "—",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                // Status dot
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(androidx.compose.foundation.shape.CircleShape)
                            .background(SuccessGreen)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("Live", style = MaterialTheme.typography.labelSmall, color = SuccessGreen)
                }
            }

            Spacer(Modifier.height(16.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                StatChip(
                    label = "Duration",
                    value = formatSeconds(uiState.elapsedSeconds),
                    icon = Icons.Outlined.Timer
                )
                if (uiState.remainingSeconds >= 0) {
                    StatChip(
                        label = "Remaining",
                        value = formatSeconds(uiState.remainingSeconds),
                        icon = Icons.Outlined.HourglassBottom,
                        highlight = uiState.remainingSeconds < 120
                    )
                } else {
                    StatChip(
                        label = "Duration",
                        value = "Unlimited",
                        icon = Icons.Outlined.AllInclusive
                    )
                }
            }
        }
    }
}

@Composable
private fun StatChip(
    label: String,
    value: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    highlight: Boolean = false
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(icon, null,
            tint = if (highlight) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(20.dp))
        Spacer(Modifier.height(4.dp))
        Text(value, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold,
            color = if (highlight) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
        Text(label, style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun NetworkStatsCard(stats: NetworkStats) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            Text("${stats.latencyMs}ms", style = MaterialTheme.typography.labelMedium)
            Text("${stats.bitrateKbps}kbps", style = MaterialTheme.typography.labelMedium)
            Text(
                if (stats.connectionType == ConnectionType.P2P) "P2P" else "Relay",
                style = MaterialTheme.typography.labelMedium,
                color = if (stats.connectionType == ConnectionType.P2P) SuccessGreen
                else WarningAmber
            )
        }
    }
}

@Composable
private fun LivePermissionsPanel(
    permissions: SessionPermissions,
    viewOnly: Boolean,
    onPermissionsChanged: (SessionPermissions) -> Unit
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            PermissionToggleRow("View Only", "Restrict to view-only",
                Icons.Outlined.Visibility, true, viewOnly) {
                onPermissionsChanged(permissions.copy(
                    viewOnly = it,
                    touch = if (it) false else permissions.touch,
                    textInput = if (it) false else permissions.textInput,
                    navigation = if (it) false else permissions.navigation
                ))
            }
            Divider(modifier = Modifier.padding(vertical = 2.dp))
            PermissionToggleRow("Touch", "", Icons.Outlined.TouchApp, !viewOnly,
                permissions.touch && !viewOnly) {
                onPermissionsChanged(permissions.copy(touch = it))
            }
            PermissionToggleRow("Text Input", "", Icons.Outlined.Keyboard, !viewOnly,
                permissions.textInput && !viewOnly) {
                onPermissionsChanged(permissions.copy(textInput = it))
            }
            PermissionToggleRow("Navigation", "", Icons.Outlined.NavigateNext, !viewOnly,
                permissions.navigation && !viewOnly) {
                onPermissionsChanged(permissions.copy(navigation = it))
            }
        }
    }
}

@Composable
private fun SessionControlsGrid(
    isPaused: Boolean,
    onPause: () -> Unit,
    onExtend: () -> Unit,
    onDisconnect: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        OutlinedButton(
            onClick = onPause,
            modifier = Modifier.weight(1f).height(48.dp),
            shape = MaterialTheme.shapes.medium
        ) {
            Icon(
                if (isPaused) Icons.Outlined.PlayArrow else Icons.Outlined.Pause,
                null, modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(4.dp))
            Text(if (isPaused) "Resume" else "Pause")
        }
        OutlinedButton(
            onClick = onExtend,
            modifier = Modifier.weight(1f).height(48.dp),
            shape = MaterialTheme.shapes.medium
        ) {
            Icon(Icons.Outlined.MoreTime, null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(4.dp))
            Text("Extend")
        }
    }
}

@Composable
private fun ExtendSessionDialog(
    currentMinutes: Int,
    onConfirm: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    var minutes by remember { mutableStateOf(currentMinutes) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Extend Session") },
        text = {
            Column {
                Text("Add additional minutes to the session:")
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { if (minutes > 5) minutes -= 5 }) {
                        Icon(Icons.Outlined.Remove, null)
                    }
                    Text("$minutes min", style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.width(80.dp),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    IconButton(onClick = { if (minutes < 120) minutes += 5 }) {
                        Icon(Icons.Outlined.Add, null)
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(minutes) }) { Text("Extend") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

private fun formatSeconds(seconds: Int): String {
    if (seconds < 0) return "∞"
    val h = seconds / 3600
    val m = (seconds % 3600) / 60
    val s = seconds % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s)
    else "%02d:%02d".format(m, s)
}
