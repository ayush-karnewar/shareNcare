package com.sharencare.app.ui.screens.privacy

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import coil.compose.AsyncImage
import com.sharencare.app.domain.model.AppInfo
import com.sharencare.app.domain.model.PrivacyMode
import com.sharencare.app.ui.components.SectionHeader

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PrivacyManagerScreen(
    onBack: () -> Unit,
    viewModel: PrivacyManagerViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("App Privacy", fontWeight = FontWeight.SemiBold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Outlined.ArrowBack, "Back")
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
        ) {
            // Mode selector
            Column(modifier = Modifier.padding(16.dp)) {
                SectionHeader("Privacy Mode")
                Text(
                    "Controls which apps are shared during a session.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                PrivacyModeSelector(
                    selected = uiState.privacyMode,
                    onSelected = viewModel::setPrivacyMode
                )

                Spacer(Modifier.height(8.dp))

                // Mode description
                val modeDesc = when (uiState.privacyMode) {
                    PrivacyMode.STANDARD ->
                        "All apps are shared by default. System restrictions (FLAG_SECURE) still apply."
                    PrivacyMode.ALLOWLIST ->
                        "Only apps you select below can be shared. All others are blocked."
                    PrivacyMode.BLOCKLIST ->
                        "All apps are shared except those you block below."
                }
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Outlined.Info, null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            modeDesc,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Spacer(Modifier.height(8.dp))

                // Search
                OutlinedTextField(
                    value = uiState.searchQuery,
                    onValueChange = viewModel::onSearchChanged,
                    placeholder = { Text("Search apps…") },
                    leadingIcon = { Icon(Icons.Outlined.Search, null, modifier = Modifier.size(20.dp)) },
                    trailingIcon = {
                        if (uiState.searchQuery.isNotEmpty()) {
                            IconButton(onClick = { viewModel.onSearchChanged("") }) {
                                Icon(Icons.Outlined.Clear, null, modifier = Modifier.size(16.dp))
                            }
                        }
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium
                )
            }

            // Warning for sensitive apps
            if (uiState.privacyMode != PrivacyMode.STANDARD) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.4f)
                ) {
                    Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.Top) {
                        Icon(
                            Icons.Outlined.Warning, null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "Foreground app detection is best-effort. Switching apps rapidly may briefly expose content. For sensitive use, stay on View Only mode.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
            }

            // App list
            if (uiState.isLoading) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    if (uiState.privacyMode != PrivacyMode.STANDARD) {
                        items(
                            uiState.filteredApps,
                            key = { it.packageName }
                        ) { app ->
                            AppPrivacyRow(
                                app = app,
                                mode = uiState.privacyMode,
                                onViewToggle = { viewModel.toggleViewAllowed(app.packageName) },
                                onControlToggle = { viewModel.toggleControlAllowed(app.packageName) }
                            )
                        }
                    } else {
                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(32.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    "In Standard mode all apps share by default.\nSwitch to Allowlist or Blocklist to configure per-app rules.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PrivacyModeSelector(
    selected: PrivacyMode,
    onSelected: (PrivacyMode) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        PrivacyMode.entries.forEach { mode ->
            val label = when (mode) {
                PrivacyMode.STANDARD -> "Standard"
                PrivacyMode.ALLOWLIST -> "Allowlist"
                PrivacyMode.BLOCKLIST -> "Blocklist"
            }
            FilterChip(
                selected = selected == mode,
                onClick = { onSelected(mode) },
                label = { Text(label, style = MaterialTheme.typography.labelMedium) },
                modifier = Modifier.weight(1f),
                leadingIcon = if (selected == mode) {
                    { Icon(Icons.Outlined.Check, null, modifier = Modifier.size(14.dp)) }
                } else null
            )
        }
    }
}

@Composable
private fun AppPrivacyRow(
    app: AppInfo,
    mode: PrivacyMode,
    onViewToggle: () -> Unit,
    onControlToggle: () -> Unit
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // App icon
            AsyncImage(
                model = app.icon,
                contentDescription = app.appName,
                modifier = Modifier
                    .size(40.dp)
                    .clip(MaterialTheme.shapes.small)
            )
            Spacer(Modifier.width(12.dp))

            // App name + package
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    app.appName,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    app.packageName,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }

            Spacer(Modifier.width(8.dp))

            // Toggles
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    "View",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Switch(
                    checked = when (mode) {
                        PrivacyMode.ALLOWLIST -> app.viewAllowed
                        PrivacyMode.BLOCKLIST -> app.viewAllowed
                        PrivacyMode.STANDARD -> true
                    },
                    onCheckedChange = { onViewToggle() },
                    modifier = Modifier.size(width = 40.dp, height = 24.dp)
                )
            }

            Spacer(Modifier.width(8.dp))

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    "Control",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Switch(
                    checked = when (mode) {
                        PrivacyMode.ALLOWLIST -> app.controlAllowed && app.viewAllowed
                        PrivacyMode.BLOCKLIST -> app.controlAllowed && app.viewAllowed
                        PrivacyMode.STANDARD -> true
                    },
                    onCheckedChange = { onControlToggle() },
                    enabled = app.viewAllowed,
                    modifier = Modifier.size(width = 40.dp, height = 24.dp)
                )
            }
        }
    }
}
