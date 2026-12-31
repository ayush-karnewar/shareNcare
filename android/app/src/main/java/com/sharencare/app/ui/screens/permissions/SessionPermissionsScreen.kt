package com.sharencare.app.ui.screens.permissions

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.sharencare.app.domain.model.DurationType
import com.sharencare.app.ui.components.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SessionPermissionsScreen(
    requestId: String,
    onSessionStarted: (String) -> Unit,
    onCancel: () -> Unit,
    viewModel: SessionPermissionsViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()

    LaunchedEffect(requestId) { viewModel.loadRequest(requestId) }
    LaunchedEffect(uiState.sessionId) {
        uiState.sessionId?.let { onSessionStarted(it) }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Session Setup", fontWeight = FontWeight.SemiBold) },
                navigationIcon = {
                    IconButton(onClick = onCancel) {
                        Icon(Icons.Outlined.Close, "Cancel")
                    }
                },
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
            // Connecting to info
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceVariant
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Outlined.PhoneAndroid, null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp))
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text("Connecting to", style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(uiState.controllerNickname ?: "Unknown Device",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            // Session Duration
            SectionHeader("Session Duration")
            DurationSelector(
                selected = uiState.selectedDuration,
                customMinutes = uiState.customMinutes,
                onDurationSelected = viewModel::onDurationSelected,
                onCustomMinutesChanged = viewModel::onCustomMinutesChanged
            )

            Divider()

            // Permissions
            SectionHeader("Permissions")
            Text(
                "These permissions are disabled by default. Enable only what is necessary.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {

                    PermissionToggleRow(
                        label = "View Only",
                        description = "Controller can see your screen but not interact",
                        icon = Icons.Outlined.Visibility,
                        enabled = true,
                        checked = uiState.viewOnly,
                        onCheckedChange = viewModel::onViewOnlyChanged
                    )
                    Divider(modifier = Modifier.padding(vertical = 4.dp))
                    PermissionToggleRow(
                        label = "Touch Interaction",
                        description = "Controller can tap, swipe, and scroll",
                        icon = Icons.Outlined.TouchApp,
                        enabled = !uiState.viewOnly,
                        checked = uiState.touchEnabled && !uiState.viewOnly,
                        onCheckedChange = viewModel::onTouchChanged
                    )
                    PermissionToggleRow(
                        label = "Text Input",
                        description = "Controller can type text into fields",
                        icon = Icons.Outlined.Keyboard,
                        enabled = !uiState.viewOnly,
                        checked = uiState.textInputEnabled && !uiState.viewOnly,
                        onCheckedChange = viewModel::onTextInputChanged
                    )
                    PermissionToggleRow(
                        label = "Navigation",
                        description = "Controller can use Back and Home",
                        icon = Icons.Outlined.NavigateNext,
                        enabled = !uiState.viewOnly,
                        checked = uiState.navigationEnabled && !uiState.viewOnly,
                        onCheckedChange = viewModel::onNavigationChanged
                    )
                    PermissionToggleRow(
                        label = "Clipboard",
                        description = "Controller can read/write clipboard",
                        icon = Icons.Outlined.ContentPaste,
                        enabled = !uiState.viewOnly,
                        checked = uiState.clipboardEnabled && !uiState.viewOnly,
                        onCheckedChange = viewModel::onClipboardChanged
                    )
                }
            }

            // Error
            uiState.error?.let { ErrorCard(message = it, onDismiss = viewModel::clearError) }

            Spacer(Modifier.height(8.dp))

            // Start session button
            PrimaryButton(
                text = "Start Session",
                onClick = { viewModel.startSession(requestId) },
                modifier = Modifier.fillMaxWidth(),
                isLoading = uiState.isStarting,
                icon = Icons.Outlined.PlayArrow
            )

            Text(
                "You can modify permissions or end the session at any time.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.align(Alignment.CenterHorizontally)
            )
        }
    }
}

@Composable
private fun DurationSelector(
    selected: DurationType,
    customMinutes: Int,
    onDurationSelected: (DurationType) -> Unit,
    onCustomMinutesChanged: (Int) -> Unit
) {
    val options = listOf(
        DurationType.FIVE_MINUTES to "5 min",
        DurationType.FIFTEEN_MINUTES to "15 min",
        DurationType.THIRTY_MINUTES to "30 min",
        DurationType.ONE_HOUR to "1 hour",
        DurationType.CUSTOM to "Custom",
        DurationType.UNLIMITED to "Unlimited"
    )

    // Chips row (wrap) — uses Material3 experimental FlowRow
    @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
    androidx.compose.foundation.layout.FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        options.forEach { (type, label) ->
            FilterChip(
                selected = selected == type,
                onClick = { onDurationSelected(type) },
                label = { Text(label) },
                leadingIcon = if (selected == type) {
                    { Icon(Icons.Outlined.Check, null, modifier = Modifier.size(16.dp)) }
                } else null
            )
        }
    }

    if (selected == DurationType.CUSTOM) {
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Minutes:", style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.width(12.dp))
            OutlinedTextField(
                value = customMinutes.toString(),
                onValueChange = { it.toIntOrNull()?.let { v -> onCustomMinutesChanged(v.coerceIn(1, 480)) } },
                singleLine = true,
                modifier = Modifier.width(100.dp),
                shape = MaterialTheme.shapes.small,
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                    keyboardType = androidx.compose.ui.text.input.KeyboardType.Number
                )
            )
        }
    }

    if (selected == DurationType.UNLIMITED) {
        Surface(
            shape = MaterialTheme.shapes.small,
            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.4f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Warning, null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    "No time limit applies only to this session. Access will not be restored after the session ends or device reboots.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}
