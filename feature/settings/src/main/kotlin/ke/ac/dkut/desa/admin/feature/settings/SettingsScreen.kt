package ke.ac.dkut.desa.admin.feature.settings

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ke.ac.dkut.desa.admin.core.ui.DesaErrorCard
import ke.ac.dkut.desa.admin.core.ui.DesaMessageBanner
import ke.ac.dkut.desa.admin.core.ui.DoubleConfirmationDialog

@Composable
fun SettingsScreen(
    appVersionLabel: String,
    environmentLabel: String,
    webBaseUrl: String,
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    var confirmLogoutAll by remember { mutableStateOf(false) }
    var confirmLogoutSingle by remember { mutableStateOf(false) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.toggleNotifications(granted)
    }

    if (confirmLogoutSingle) {
        DoubleConfirmationDialog(
            title = "Sign Out?",
            message = "This revokes your active device session and clears cached admin records.",
            confirmLabel = "Sign Out",
            onConfirm = {
                confirmLogoutSingle = false
                viewModel.logout(allDevices = false)
            },
            onDismiss = { confirmLogoutSingle = false }
        )
    }

    if (confirmLogoutAll) {
        DoubleConfirmationDialog(
            title = "Emergency Logout All Devices?",
            message = "This revokes every active mobile session for ${state.adminEmail} across all devices.",
            confirmLabel = "Revoke All Sessions",
            requireExplicitSecondCheck = true,
            onConfirm = {
                confirmLogoutAll = false
                viewModel.logout(allDevices = true)
            },
            onDismiss = { confirmLogoutAll = false }
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (!state.errorMessage.isNullOrBlank()) {
            item { DesaErrorCard(message = state.errorMessage!!, onRetry = viewModel::loadSessionAndAudit) }
        }
        if (!state.statusMessage.isNullOrBlank()) {
            item { DesaMessageBanner(message = state.statusMessage!!) }
        }

        // Admin Profile & Session Security
        item {
            Card(border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.Security, contentDescription = null)
                        Text("Administrator Session", style = MaterialTheme.typography.titleMedium)
                    }
                    Text("Account: ${state.adminEmail.ifBlank { "Authorized Admin" }}")
                    Text("Role: DESA Secretariat / Executive Council (ADMIN_EMAILS)")
                    state.sessionInfo?.let { info ->
                        Text(
                            text = "Device: ${info.session.deviceLabel ?: "Android"} • Idle lock: ${info.session.idleTimeoutSeconds / 60}m",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "Absolute expiry: ${info.session.absoluteExpiresAt}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Security & Notification Preferences
        item {
            Card(border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Biometric App Unlock", fontWeight = FontWeight.SemiBold)
                            Text(
                                text = if (state.biometricSupported) {
                                    "Optional unlock overlay; server password auth remains authoritative."
                                } else {
                                    "Biometric hardware not configured on this device."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = state.biometricEnabled,
                            enabled = state.biometricSupported,
                            onCheckedChange = viewModel::toggleBiometric
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Pending Work Notifications", fontWeight = FontWeight.SemiBold)
                            Text(
                                text = "Alerts for pending blogs and roll-call windows (no member PII included).",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = state.notificationsEnabled,
                            onCheckedChange = { wantEnable ->
                                if (wantEnable && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    val granted = ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.POST_NOTIFICATIONS
                                    ) == PackageManager.PERMISSION_GRANTED
                                    if (!granted) {
                                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                        return@Switch
                                    }
                                }
                                viewModel.toggleNotifications(wantEnable)
                            }
                        )
                    }
                }
            }
        }

        // Cache Cleanup & Session Logout
        item {
            Card(border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = viewModel::clearLocalCache,
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                    ) {
                        Icon(Icons.Rounded.CleaningServices, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Clear Cached Lists & Drafts")
                    }

                    OutlinedButton(
                        onClick = { confirmLogoutSingle = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Sign Out This Device")
                    }

                    OutlinedButton(
                        onClick = { confirmLogoutAll = true },
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.error
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                    ) {
                        Text("Emergency Logout All Devices")
                    }
                }
            }
        }

        // Support, Privacy & Terms, and Engineering Credits
        item {
            Card(border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text("About & Compliance", style = MaterialTheme.typography.titleMedium)
                    Text("Version: $appVersionLabel ($environmentLabel)")
                    Text(
                        text = "Complies with Kenya Data Protection Act & DESA data minimization policy.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val cleanWeb = webBaseUrl.trimEnd('/')
                        TextButton(
                            onClick = {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("$cleanWeb/privacy")))
                            },
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                        ) { Text("Privacy") }
                        TextButton(
                            onClick = {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("$cleanWeb/terms")))
                            },
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                        ) { Text("Terms") }
                        TextButton(
                            onClick = {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("$cleanWeb/contact")))
                            },
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                        ) { Text("Support") }
                    }
                    Text(
                        text = "Designed for the Engineering Community",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Web Design & Engineering Acknowledgment: Adiel Mairani • Bruce Boge",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Audit History
        if (state.auditEvents.isNotEmpty()) {
            item {
                Text("Recent Audit History", style = MaterialTheme.typography.titleMedium)
            }
            items(state.auditEvents, key = { "${it.id}-${it.createdAt}" }) { evt ->
                Card(border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text("${evt.action} • ${evt.resourceType}", fontWeight = FontWeight.SemiBold)
                        Text(
                            "${evt.actorEmail} • ${evt.createdAt}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
