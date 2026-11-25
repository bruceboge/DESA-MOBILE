package ke.ac.dkut.desa.admin.feature.dashboard

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Article
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.FolderShared
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ke.ac.dkut.desa.admin.core.ui.DesaEmptyState
import ke.ac.dkut.desa.admin.core.ui.DesaErrorCard
import ke.ac.dkut.desa.admin.core.ui.DesaLoadingState
import ke.ac.dkut.desa.admin.core.ui.DesaMetricCard
import ke.ac.dkut.desa.admin.core.ui.DesaStatusBadge
import ke.ac.dkut.desa.admin.core.ui.OfflineStaleBanner

@Composable
fun DashboardScreen(
    onNavigateToMeetings: () -> Unit,
    onNavigateToRecords: (initialGroup: String) -> Unit,
    onNavigateToContent: () -> Unit,
    viewModel: DashboardViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    DashboardContent(
        state = state,
        onRefresh = { viewModel.refresh(initial = false) },
        onNavigateToMeetings = onNavigateToMeetings,
        onNavigateToRecords = onNavigateToRecords,
        onNavigateToContent = onNavigateToContent
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DashboardContent(
    state: DashboardUiState,
    onRefresh: () -> Unit,
    onNavigateToMeetings: () -> Unit,
    onNavigateToRecords: (initialGroup: String) -> Unit,
    onNavigateToContent: () -> Unit
) {
    if (state.isLoading) {
        DesaLoadingState("Loading DESA executive overview...")
        return
    }

    PullToRefreshBox(
        isRefreshing = state.isRefreshing,
        onRefresh = onRefresh,
        modifier = Modifier.fillMaxSize()
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                OfflineStaleBanner(
                    isOffline = state.isOffline,
                    lastSyncedLabel = state.lastSyncedLabel,
                    onRetry = onRefresh
                )
            }

            if (state.pendingQueueCount > 0) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.secondaryContainer
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${state.pendingQueueCount} queued operation(s) waiting for server confirmation",
                                style = MaterialTheme.typography.labelLarge
                            )
                            DesaStatusBadge("Pending Sync")
                        }
                    }
                }
            }

            if (!state.errorMessage.isNullOrBlank()) {
                item {
                    DesaErrorCard(
                        message = state.errorMessage!!,
                        onRetry = onRefresh
                    )
                }
            }

            // Quick Actions
            item {
                Text(
                    text = "Quick Actions",
                    style = MaterialTheme.typography.titleMedium
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AssistChip(
                        onClick = onNavigateToMeetings,
                        label = { Text("Meetings") },
                        leadingIcon = { Icon(Icons.Rounded.Event, contentDescription = null) },
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                    )
                    AssistChip(
                        onClick = onNavigateToContent,
                        label = { Text("Review & Publish") },
                        leadingIcon = { Icon(Icons.Rounded.Article, contentDescription = null) },
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                    )
                    AssistChip(
                        onClick = { onNavigateToRecords("members") },
                        label = { Text("Records") },
                        leadingIcon = { Icon(Icons.Rounded.FolderShared, contentDescription = null) },
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                    )
                }
            }

            val overview = state.overview
            if (overview != null) {
                // KPI Metric Grid
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            DesaMetricCard(
                                title = "Pending Blogs",
                                value = overview.stats.pendingArticles.toString(),
                                subtitle = "Awaiting approval",
                                onClick = onNavigateToContent,
                                modifier = Modifier.weight(1f)
                            )
                            DesaMetricCard(
                                title = "Registered Members",
                                value = overview.stats.members.toString(),
                                subtitle = "${overview.stats.pendingRegistrations} pending",
                                onClick = { onNavigateToRecords("members") },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            DesaMetricCard(
                                title = "Roll-Call Entries",
                                value = overview.stats.attendance.toString(),
                                subtitle = "${overview.stats.meetings} meetings",
                                onClick = onNavigateToMeetings,
                                modifier = Modifier.weight(1f)
                            )
                            DesaMetricCard(
                                title = "Gala & Contacts",
                                value = "${overview.stats.gala} / ${overview.stats.contacts}",
                                subtitle = "${overview.stats.trashed} in trash",
                                onClick = { onNavigateToRecords("gala") },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                // Active Roll Call
                item {
                    Text(
                        text = "Active Roll-Call Sessions (Africa/Nairobi)",
                        style = MaterialTheme.typography.titleMedium
                    )
                }

                if (overview.activeRollCallMeetings.isEmpty()) {
                    item {
                        DesaEmptyState(
                            title = "No Roll-Call Window Open Right Now",
                            subtitle = "Open or schedule a meeting in the Meetings tab for student check-in."
                        )
                    }
                } else {
                    items(overview.activeRollCallMeetings, key = { it.id }) { meeting ->
                        Card(
                            onClick = onNavigateToMeetings,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        meeting.title,
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    Text(
                                        "${meeting.sessionDate} • ${meeting.opensAt}–${meeting.closesAt} EAT • ${meeting.location}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                DesaStatusBadge(meeting.effectiveState)
                            }
                        }
                    }
                }

                // Sheets Mirror Status
                overview.sheetsSync?.let { sync ->
                    item {
                        Card(
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        "Google Sheets Mirror",
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    DesaStatusBadge(
                                        if (sync.configured) sync.lastStatus ?: "Configured" else "Not Configured"
                                    )
                                }
                                Text(
                                    text = sync.message ?: "Google Sheets acts as a read mirror only; Supabase Postgres remains the system of record.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                // Recent Attendance
                if (overview.recentAttendance.isNotEmpty()) {
                    item {
                        Text(
                            text = "Recent Attendance",
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                    items(overview.recentAttendance.take(5), key = { it.id }) { att ->
                        Card(border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(att.fullName, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        "${att.regNumber} • ${att.yearOfStudy} • ${att.sessionTopic}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                DesaStatusBadge(if (att.verified) "Verified Member" else "Guest")
                            }
                        }
                    }
                }

                // Recent Admin Audit History
                if (overview.recentActivity.isNotEmpty()) {
                    item {
                        Text(
                            text = "Recent Admin Activity",
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                    items(overview.recentActivity.take(8), key = { "${it.id}-${it.createdAt}" }) { event ->
                        Card(border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = "${event.action} (${event.resourceType})",
                                    style = MaterialTheme.typography.labelLarge
                                )
                                Text(
                                    text = "${event.actorEmail} • ${event.createdAt}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
