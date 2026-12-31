package com.sharencare.app.ui.screens.connect

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.sharencare.app.ui.components.ErrorCard
import com.sharencare.app.ui.components.PrimaryButton

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConnectScreen(
    onBack: () -> Unit,
    onSessionStarted: (String) -> Unit,
    viewModel: ConnectViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()

    LaunchedEffect(uiState.sessionId) {
        uiState.sessionId?.let { onSessionStarted(it) }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Connect to Device", fontWeight = FontWeight.SemiBold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Outlined.ArrowBack, contentDescription = "Back")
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
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Instructions
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Outlined.Info,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        "Ask the host to share their 6-character connection code from their Share N Care home screen.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            // Code Input
            OutlinedTextField(
                value = uiState.codeInput,
                onValueChange = { viewModel.onCodeChanged(it.uppercase().take(6)) },
                label = { Text("Connection Code") },
                placeholder = { Text("A3X7K2") },
                leadingIcon = {
                    Icon(Icons.Outlined.Key, contentDescription = null)
                },
                trailingIcon = {
                    if (uiState.codeInput.isNotEmpty()) {
                        IconButton(onClick = { viewModel.onCodeChanged("") }) {
                            Icon(Icons.Outlined.Clear, contentDescription = "Clear")
                        }
                    }
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Characters,
                    keyboardType = KeyboardType.Text,
                    imeAction = ImeAction.Go
                ),
                keyboardActions = KeyboardActions(
                    onGo = {
                        if (uiState.codeInput.length == 6) viewModel.connect()
                    }
                ),
                isError = uiState.codeError != null,
                supportingText = {
                    uiState.codeError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                        ?: if (uiState.hostNickname != null) {
                            Text("Host: ${uiState.hostNickname}", color = MaterialTheme.colorScheme.primary)
                        } else Unit
                }
            )

            // Connect Button
            PrimaryButton(
                text = "Connect",
                onClick = { viewModel.connect() },
                modifier = Modifier.fillMaxWidth(),
                enabled = uiState.codeInput.length == 6 && !uiState.isConnecting,
                isLoading = uiState.isConnecting,
                icon = Icons.Outlined.ConnectWithoutContact
            )

            // QR scan option
            Divider(modifier = Modifier.padding(vertical = 8.dp))

            OutlinedButton(
                onClick = { /* QR scan TODO */ },
                modifier = Modifier.fillMaxWidth().height(52.dp),
                shape = MaterialTheme.shapes.medium
            ) {
                Icon(Icons.Outlined.QrCodeScanner, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Scan QR Code")
            }

            // Error
            uiState.error?.let { error ->
                ErrorCard(message = error, onDismiss = { viewModel.clearError() })
            }

            // Status messages
            if (uiState.isConnecting) {
                Row(
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        uiState.connectingStatus.ifEmpty { "Sending connection request..." },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                TextButton(
                    onClick = { viewModel.cancelConnect() },
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                ) {
                    Text("Cancel", color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}
