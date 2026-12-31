package com.sharencare.app.ui.screens.privacy

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PrivacyInfoScreen(onBack: () -> Unit) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Privacy & Security", fontWeight = FontWeight.SemiBold) },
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
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            PrivacySection(
                icon = Icons.Outlined.Lock,
                title = "Data We Never Collect",
                items = listOf(
                    "Screen recordings or screenshots",
                    "Keystrokes or typed text",
                    "Private app content or notifications",
                    "Location or device sensors",
                    "Contact lists or messages"
                )
            )

            PrivacySection(
                icon = Icons.Outlined.Shield,
                title = "How Your Connection Is Secured",
                items = listOf(
                    "End-to-end encrypted via WebRTC DTLS-SRTP",
                    "Signaling traffic uses TLS 1.3",
                    "Session tokens are short-lived and device-bound",
                    "Credentials stored in Android Keystore",
                    "No passwords stored in plaintext anywhere"
                )
            )

            PrivacySection(
                icon = Icons.Outlined.VerifiedUser,
                title = "Consent & Control",
                items = listOf(
                    "Every connection requires your explicit approval",
                    "You set time limits before the session begins",
                    "You can disconnect instantly at any time",
                    "Session ends automatically when your device locks",
                    "No access is granted without your action",
                    "Sessions never resume automatically after reboot"
                )
            )

            PrivacySection(
                icon = Icons.Outlined.Warning,
                title = "Known Limitations",
                items = listOf(
                    "Foreground app detection is best-effort on Android; rapid app switching may briefly expose content",
                    "FLAG_SECURE content (e.g. banking apps) produces black frames — this is by design and is not bypassed",
                    "The Accessibility Service is only active during an approved session",
                    "Some manufacturers restrict Accessibility Services in battery-saving modes"
                )
            )

            PrivacySection(
                icon = Icons.Outlined.Accessibility,
                title = "Accessibility Service",
                items = listOf(
                    "Used only to dispatch authorized touch events during active sessions",
                    "Cannot read screen content or capture text",
                    "Automatically disabled when the session ends",
                    "You can revoke it at any time in Android Settings"
                )
            )

            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
            ) {
                Row(modifier = Modifier.padding(16.dp)) {
                    Icon(Icons.Outlined.OpenInNew, null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "Full privacy policy available at sharencare.app/privacy",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

@Composable
private fun PrivacySection(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    items: List<String>
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Icon(icon, null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(title, style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(12.dp))
            items.forEach { item ->
                Row(modifier = Modifier.padding(vertical = 2.dp)) {
                    Text("•", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.width(16.dp))
                    Text(item, style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
