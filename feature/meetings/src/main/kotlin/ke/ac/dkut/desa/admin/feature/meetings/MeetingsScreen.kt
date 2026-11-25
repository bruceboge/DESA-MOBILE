package ke.ac.dkut.desa.admin.feature.meetings

import android.content.Intent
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EventBusy
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ke.ac.dkut.desa.admin.core.model.MeetingDto
import ke.ac.dkut.desa.admin.core.ui.ConflictResolutionDialog
import ke.ac.dkut.desa.admin.core.ui.DesaColors
import ke.ac.dkut.desa.admin.core.ui.DesaEmptyState
import ke.ac.dkut.desa.admin.core.ui.DesaErrorCard
import ke.ac.dkut.desa.admin.core.ui.DesaLoadingState
import ke.ac.dkut.desa.admin.core.ui.DesaMessageBanner
import ke.ac.dkut.desa.admin.core.ui.DesaPrimaryButton
import ke.ac.dkut.desa.admin.core.ui.DesaStatusBadge
import ke.ac.dkut.desa.admin.core.ui.DoubleConfirmationDialog
import ke.ac.dkut.desa.admin.core.ui.OfflineStaleBanner

@Composable
fun MeetingsScreen(
    viewModel: MeetingsViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    var confirmCloseTarget by remember { mutableStateOf<MeetingDto?>(null) }
    var confirmTrashTarget by remember { mutableStateOf<MeetingDto?>(null) }

    if (state.isLoading) {
        DesaLoadingState("Loading meetings (Africa/Nairobi)...")
        return
    }

    state.conflictMessage?.let { msg ->
        ConflictResolutionDialog(
            message = msg,
            onReloadFromServer = viewModel::dismissConflict,
            onDismiss = viewModel::dismissConflict
        )
    }

    confirmCloseTarget?.let { target ->
        DoubleConfirmationDialog(
            title = "Close Roll Call?",
            message = "Closing '${target.title}' stops new student check-ins immediately.",
            confirmLabel = "Close Meeting",
            onConfirm = {
                viewModel.updateMeetingStatus(target, "Closed")
                confirmCloseTarget = null
            },
            onDismiss = { confirmCloseTarget = null }
        )
    }

    confirmTrashTarget?.let { target ->
        DoubleConfirmationDialog(
            title = "Move Meeting to Trash?",
            message = "Meetings with attendance history remain protected from permanent deletion. Move '${target.title}' to Trash?",
            confirmLabel = "Move to Trash",
            onConfirm = {
                viewModel.trashMeeting(target.id)
                confirmTrashTarget = null
            },
            onDismiss = { confirmTrashTarget = null }
        )
    }

    state.exportedCsvPreview?.let { csv ->
        AlertDialog(
            onDismissRequest = viewModel::dismissCsvPreview,
            title = { Text("Attendance CSV Ready") },
            text = {
                Text(
                    text = csv.lines().take(12).joinToString("\n"),
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/csv"
                            putExtra(Intent.EXTRA_SUBJECT, "DESA Roll-Call Export")
                            putExtra(Intent.EXTRA_TEXT, csv)
                        }
                        context.startActivity(Intent.createChooser(shareIntent, "Share DESA CSV"))
                        viewModel.dismissCsvPreview()
                    },
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                ) {
                    Text("Share CSV")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = viewModel::dismissCsvPreview,
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                ) {
                    Text("Close")
                }
            }
        )
    }

    state.editor?.let { editor ->
        AlertDialog(
            onDismissRequest = viewModel::dismissEditor,
            title = {
                Text(if (editor.editingMeetingId == null) "Schedule Roll-Call Meeting" else "Edit Meeting")
            },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Timezone: Africa/Nairobi (EAT)",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    OutlinedTextField(
                        value = editor.title,
                        onValueChange = { v -> viewModel.updateEditor { it.copy(title = v) } },
                        label = { Text("Meeting Title") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = editor.sessionDate,
                        onValueChange = { v -> viewModel.updateEditor { it.copy(sessionDate = v) } },
                        label = { Text("Session Date (YYYY-MM-DD)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = editor.opensAt,
                            onValueChange = { v -> viewModel.updateEditor { it.copy(opensAt = v) } },
                            label = { Text("Opens (HH:mm)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = editor.closesAt,
                            onValueChange = { v -> viewModel.updateEditor { it.copy(closesAt = v) } },
                            label = { Text("Closes (HH:mm)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    OutlinedTextField(
                        value = editor.location,
                        onValueChange = { v -> viewModel.updateEditor { it.copy(location = v) } },
                        label = { Text("Location") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = editor.description,
                        onValueChange = { v -> viewModel.updateEditor { it.copy(description = v) } },
                        label = { Text("Description / Agenda") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("Open", "Draft", "Closed").forEach { st ->
                            FilterChip(
                                selected = editor.status == st,
                                onClick = { viewModel.updateEditor { it.copy(status = st) } },
                                label = { Text(st) }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                DesaPrimaryButton(
                    text = "Save",
                    onClick = viewModel::saveMeeting,
                    loading = state.isMutating
                )
            },
            dismissButton = {
                TextButton(
                    onClick = viewModel::dismissEditor,
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                ) {
                    Text("Cancel")
                }
            }
        )
    }

    val selected = state.selectedMeeting
    if (selected != null) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = viewModel::clearSelectedMeeting,
                        modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back to meetings")
                    }
                    Column {
                        Text(selected.title, style = MaterialTheme.typography.titleLarge)
                        Text(
                            "${selected.sessionDate} • ${selected.opensAt}–${selected.closesAt} EAT (${state.attendeeTotal} attendees)",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
                OutlinedButton(
                    onClick = { viewModel.exportAttendanceCsv(selected.id) },
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                ) {
                    Icon(Icons.Rounded.Download, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("CSV")
                }
            }

            OutlinedTextField(
                value = state.attendeeSearch,
                onValueChange = { viewModel.updateAttendeeFilters(search = it) },
                label = { Text("Search reg number or name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = state.attendeeVerifiedOnly == null,
                    onClick = { viewModel.updateAttendeeFilters(verifiedOnly = null) },
                    label = { Text("All") }
                )
                FilterChip(
                    selected = state.attendeeVerifiedOnly == true,
                    onClick = { viewModel.updateAttendeeFilters(verifiedOnly = true) },
                    label = { Text("Verified") }
                )
                FilterChip(
                    selected = state.attendeeVerifiedOnly == false,
                    onClick = { viewModel.updateAttendeeFilters(verifiedOnly = false) },
                    label = { Text("Guests") }
                )
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (state.attendees.isEmpty()) {
                    item {
                        DesaEmptyState(
                            title = "No matching attendees",
                            subtitle = "Adjust filters or wait for verified student check-ins.",
                            icon = Icons.Rounded.Groups
                        )
                    }
                } else {
                    items(state.attendees, key = { it.id }) { att ->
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
                                        "${att.regNumber} • ${att.yearOfStudy} • ${att.timestamp}",
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                }
                                DesaStatusBadge(if (att.verified) "Verified" else "Guest")
                            }
                        }
                    }
                }
            }
        }
        return
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            FloatingActionButton(
                onClick = viewModel::openCreateDialog,
                containerColor = DesaColors.Gold,
                contentColor = DesaColors.DeepNavy,
                modifier = Modifier.defaultMinSize(minWidth = 56.dp, minHeight = 56.dp)
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Create Meeting")
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                OfflineStaleBanner(
                    isOffline = state.isOffline,
                    lastSyncedLabel = "${state.nairobiDate} ${state.nairobiTime} EAT",
                    onRetry = viewModel::loadMeetings
                )
            }

            if (!state.errorMessage.isNullOrBlank()) {
                item {
                    DesaErrorCard(message = state.errorMessage!!, onRetry = viewModel::loadMeetings)
                }
            }

            if (!state.statusMessage.isNullOrBlank()) {
                item {
                    DesaMessageBanner(message = state.statusMessage!!)
                }
            }

            if (state.meetings.isEmpty()) {
                item {
                    DesaEmptyState(
                        title = "No Meetings Scheduled",
                        subtitle = "Tap below to schedule a roll-call session in Africa/Nairobi time.",
                        icon = Icons.Rounded.EventBusy,
                        actionLabel = "Schedule Meeting",
                        onAction = viewModel::openCreateDialog
                    )
                }
            } else {
                items(state.meetings, key = { it.id }) { meeting ->
                    Card(border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = meeting.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    modifier = Modifier.weight(1f)
                                )
                                DesaStatusBadge(meeting.effectiveState)
                            }
                            Text(
                                text = "${meeting.sessionDate} • ${meeting.opensAt}–${meeting.closesAt} EAT • ${meeting.location}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (meeting.description.isNotBlank()) {
                                Text(
                                    text = meeting.description,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { viewModel.selectMeetingForAttendees(meeting) },
                                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                                ) {
                                    Icon(Icons.Rounded.Groups, contentDescription = null)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Attendees")
                                }
                                OutlinedButton(
                                    onClick = { viewModel.openEditDialog(meeting) },
                                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                                ) {
                                    Icon(Icons.Rounded.Edit, contentDescription = null)
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Edit")
                                }
                                if (meeting.status != "Closed") {
                                    OutlinedButton(
                                        onClick = { confirmCloseTarget = meeting },
                                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                                    ) {
                                        Text("Close")
                                    }
                                } else {
                                    OutlinedButton(
                                        onClick = { viewModel.updateMeetingStatus(meeting, "Open") },
                                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                                    ) {
                                        Text("Reopen")
                                    }
                                }
                                IconButton(
                                    onClick = { confirmTrashTarget = meeting },
                                    modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.DeleteOutline,
                                        contentDescription = "Trash ${meeting.title}",
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
