package com.sharencare.app.ui.screens.settings

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.sharencare.app.ui.components.SectionHeader

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onNavigateToPrivacyInfo: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    var showNicknameDialog by remember { mutableStateOf(false) }

    if (showNicknameDialog) {
        NicknameDialog(
            current = uiState.nickname,
            onConfirm = {
                viewModel.updateNickname(it)
                showNicknameDialog = false
            },
            onDismiss = { showNicknameDialog = false }
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Settings", fontWeight = FontWeight.SemiBold) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.Outlined.ArrowBack, "Back") }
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
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            // Device section
            SectionHeader("Device")
            SettingsItem(
                icon = Icons.Outlined.Badge,
                title = "Device Nickname",
                subtitle = uiState.nickname,
                onClick = { showNicknameDialog = true }
            )
            SettingsItem(
                icon = Icons.Outlined.Fingerprint,
                title = "Device ID",
                subtitle = uiState.deviceCode?.chunked(3)?.joinToString("-") ?: "Loading...",
                onClick = {}
            )

            Spacer(Modifier.height(8.dp))

            // Appearance
            SectionHeader("Appearance")
            SettingsSwitchItem(
                icon = Icons.Outlined.DarkMode,
                title = "Dark Theme",
                subtitle = "Use dark background",
                checked = uiState.darkTheme,
                onCheckedChange = viewModel::setDarkTheme
            )

            Spacer(Modifier.height(8.dp))

            // Streaming
            SectionHeader("Streaming")
            SettingsItem(
                icon = Icons.Outlined.Hd,
                title = "Default Quality",
                subtitle = uiState.defaultQuality,
                onClick = { /* quality picker TODO */ }
            )

            Spacer(Modifier.height(8.dp))

            // Permissions
            SectionHeader("Android Permissions")
            SettingsItem(
                icon = Icons.Outlined.Accessibility,
                title = "Accessibility Service",
                subtitle = if (uiState.accessibilityEnabled) "Enabled" else "Disabled — tap to enable",
                onClick = {
                    context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                },
                trailingIcon = if (uiState.accessibilityEnabled)
                    Icons.Outlined.CheckCircle else Icons.Outlined.Warning,
                trailingTint = if (uiState.accessibilityEnabled)
                    com.sharencare.app.ui.theme.SuccessGreen
                else MaterialTheme.colorScheme.error
            )
            SettingsItem(
                icon = Icons.Outlined.Notifications,
                title = "Notifications",
                subtitle = if (uiState.notificationsEnabled) "Enabled" else "Disabled — required for session alerts",
                onClick = {
                    context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                    })
                }
            )

            Spacer(Modifier.height(8.dp))

            // Security
            SectionHeader("Security")
            SettingsSwitchItem(
                icon = Icons.Outlined.Lock,
                title = "Auto-lock Disconnect",
                subtitle = "Disconnect when device locks",
                checked = uiState.autoDisconnectOnLock,
                onCheckedChange = viewModel::setAutoDisconnectOnLock
            )

            Spacer(Modifier.height(8.dp))

            // About
            SectionHeader("About")
            SettingsItem(
                icon = Icons.Outlined.Shield,
                title = "Privacy & Security",
                subtitle = "How your data is protected",
                onClick = onNavigateToPrivacyInfo
            )
            SettingsItem(
                icon = Icons.Outlined.Info,
                title = "Version",
                subtitle = "1.0.0 (Build 1)",
                onClick = {}
            )

            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun SettingsItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    trailingIcon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    trailingTint: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurfaceVariant
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium)
                Text(subtitle, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (trailingIcon != null) {
                Icon(trailingIcon, null, tint = trailingTint, modifier = Modifier.size(18.dp))
            } else {
                Icon(Icons.Outlined.ChevronRight, null,
                    tint = MaterialTheme.colorScheme.outlineVariant,
                    modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun SettingsSwitchItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium)
                Text(subtitle, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(checked = checked, onCheckedChange = onCheckedChange)
        }
    }
}

@Composable
private fun NicknameDialog(
    current: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var value by remember { mutableStateOf(current) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Device Nickname") },
        text = {
            OutlinedTextField(
                value = value,
                onValueChange = { value = it.take(32) },
                label = { Text("Nickname") },
                singleLine = true
            )
        },
        confirmButton = {
            Button(onClick = { if (value.isNotBlank()) onConfirm(value.trim()) }) {
                Text("Save")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
