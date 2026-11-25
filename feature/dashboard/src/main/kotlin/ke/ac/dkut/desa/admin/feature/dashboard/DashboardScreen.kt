package ke.ac.dkut.desa.admin.feature.dashboard

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Article
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.EventBusy
import androidx.compose.material.icons.rounded.FolderShared
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ke.ac.dkut.desa.admin.core.ui.DesaColors
import ke.ac.dkut.desa.admin.core.ui.DesaDashboardSkeleton
import ke.ac.dkut.desa.admin.core.ui.DesaEmptyState
import ke.ac.dkut.desa.admin.core.ui.DesaErrorCard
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
        DesaDashboardSkeleton()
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
                        ),
                        border = BorderStroke(1.dp, DesaColors.Gold)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${state.pendingQueueCount} queued",
                                style = MaterialTheme.typography.labelLarge,
                                color = DesaColors.DeepNavy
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
                OverviewSectionHeader(title = "Quick Actions")
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val quickChipColors = AssistChipDefaults.assistChipColors(
                        containerColor = DesaColors.PrimaryNavy,
                        labelColor = DesaColors.White,
                        leadingIconContentColor = DesaColors.GoldBright
                    )
                    AssistChip(
                        onClick = onNavigateToMeetings,
                        label = { Text("Meetings", maxLines = 1) },
                        leadingIcon = { Icon(Icons.Rounded.Event, contentDescription = null) },
                        colors = quickChipColors,
                        border = BorderStroke(1.dp, DesaColors.ElevatedNavy),
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                    )
                    AssistChip(
                        onClick = onNavigateToContent,
                        label = { Text("Content", maxLines = 1) },
                        leadingIcon = { Icon(Icons.Rounded.Article, contentDescription = null) },
                        colors = quickChipColors,
                        border = BorderStroke(1.dp, DesaColors.ElevatedNavy),
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                    )
                    AssistChip(
                        onClick = { onNavigateToRecords("members") },
                        label = { Text("Records", maxLines = 1) },
                        leadingIcon = { Icon(Icons.Rounded.FolderShared, contentDescription = null) },
                        colors = quickChipColors,
                        border = BorderStroke(1.dp, DesaColors.ElevatedNavy),
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                    )
                }
            }

            val overview = state.overview
            if (overview != null) {
                // KPI Metric Grid (alternating Navy and White cards with Gold accents)
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            DesaMetricCard(
                                title = "Pending Blogs",
                                value = overview.stats.pendingArticles.toString(),
                                subtitle = "Needs review",
                                onClick = onNavigateToContent,
                                accentColor = DesaColors.Gold,
                                isNavyCard = true,
                                modifier = Modifier.weight(1f)
                            )
                            DesaMetricCard(
                                title = "Members",
                                value = overview.stats.members.toString(),
                                subtitle = "${overview.stats.pendingRegistrations} pending",
                                onClick = { onNavigateToRecords("members") },
                                accentColor = DesaColors.PrimaryNavy,
                                isNavyCard = false,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            DesaMetricCard(
                                title = "Attendance",
                                value = overview.stats.attendance.toString(),
                                subtitle = "${overview.stats.meetings} meetings",
                                onClick = onNavigateToMeetings,
                                accentColor = DesaColors.Gold,
                                isNavyCard = false,
                                modifier = Modifier.weight(1f)
                            )
                            DesaMetricCard(
                                title = "Gala & Inbox",
                                value = "${overview.stats.gala} / ${overview.stats.contacts}",
                                subtitle = "${overview.stats.trashed} trashed",
                                onClick = { onNavigateToRecords("gala") },
                                accentColor = DesaColors.Gold,
                                isNavyCard = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                // Active Roll Call
                item {
                    OverviewSectionHeader(title = "Active Roll Call")
                }

                if (overview.activeRollCallMeetings.isEmpty()) {
                    item {
                        DesaEmptyState(
                            title = "No Active Roll Call",
                            subtitle = "Open a meeting to start check-in.",
                            icon = Icons.Rounded.EventBusy,
                            actionLabel = "Meetings",
                            onAction = onNavigateToMeetings
                        )
                    }
                } else {
                    items(overview.activeRollCallMeetings, key = { it.id }) { meeting ->
                        Card(
                            onClick = onNavigateToMeetings,
                            colors = CardDefaults.cardColors(containerColor = DesaColors.PrimaryNavy),
                            border = BorderStroke(1.dp, DesaColors.Gold)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(end = 10.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = meeting.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = DesaColors.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${meeting.opensAt}–${meeting.closesAt} • ${meeting.location}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = DesaColors.GoldBright,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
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
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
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
                                        text = "Sheets Mirror",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = sync.message ?: if (sync.configured) "Sync active" else "Not configured",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                DesaStatusBadge(
                                    if (sync.configured) sync.lastStatus ?: "Active" else "Offline"
                                )
                            }
                        }
                    }
                }

                // Recent Attendance
                if (overview.recentAttendance.isNotEmpty()) {
                    item {
                        OverviewSectionHeader(title = "Recent Attendance")
                    }
                    items(overview.recentAttendance.take(5), key = { it.id }) { att ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(end = 10.dp)
                                ) {
                                    Text(
                                        text = att.fullName,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${att.regNumber} • ${att.yearOfStudy}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                DesaStatusBadge(if (att.verified) "Verified" else "Guest")
                            }
                        }
                    }
                }

                // Recent Admin Audit History
                if (overview.recentActivity.isNotEmpty()) {
                    item {
                        OverviewSectionHeader(title = "Recent Activity")
                    }
                    items(overview.recentActivity.take(8), key = { "${it.id}-${it.createdAt}" }) { event ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = "${event.action} • ${event.resourceType}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${event.actorEmail} • ${event.createdAt}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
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
private fun OverviewSectionHeader(title: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .width(4.dp)
                .height(18.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(DesaColors.Gold)
        )
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary
        )
    }
}
