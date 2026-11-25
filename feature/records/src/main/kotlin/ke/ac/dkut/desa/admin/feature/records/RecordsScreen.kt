package ke.ac.dkut.desa.admin.feature.records

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FolderOff
import androidx.compose.material.icons.rounded.RestoreFromTrash
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import ke.ac.dkut.desa.admin.core.model.AdminRecordDto
import ke.ac.dkut.desa.admin.core.ui.ConflictResolutionDialog
import ke.ac.dkut.desa.admin.core.ui.DesaEmptyState
import ke.ac.dkut.desa.admin.core.ui.DesaErrorCard
import ke.ac.dkut.desa.admin.core.ui.DesaLoadingState
import ke.ac.dkut.desa.admin.core.ui.DesaMessageBanner
import ke.ac.dkut.desa.admin.core.ui.DesaPrimaryButton
import ke.ac.dkut.desa.admin.core.ui.DesaStatusBadge
import ke.ac.dkut.desa.admin.core.ui.DoubleConfirmationDialog
import ke.ac.dkut.desa.admin.core.ui.OfflineStaleBanner

@Composable
fun RecordsScreen(
    initialGroupWire: String? = null,
    viewModel: RecordsViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    var pendingTrashAction by remember { mutableStateOf<Pair<AdminRecordDto, String>?>(null) }

    LaunchedEffect(initialGroupWire) {
        if (!initialGroupWire.isNullOrBlank()) {
            RecordGroupOption.entries.firstOrNull { it.wire == initialGroupWire }?.let {
                viewModel.selectGroup(it)
            }
        }
    }

    state.conflictMessage?.let { msg ->
        ConflictResolutionDialog(
            message = msg,
            onReloadFromServer = viewModel::dismissConflict,
            onDismiss = viewModel::dismissConflict
        )
    }

    pendingTrashAction?.let { (record, action) ->
        val isPermanent = action == "permanentDelete"
        DoubleConfirmationDialog(
            title = when (action) {
                "restore" -> "Restore Record?"
                "permanentDelete" -> "Permanently Delete Record?"
                else -> "Move Record to Trash?"
            },
            message = if (isPermanent) {
                "Permanent deletion removes '${record.summaryTitle}' irreversibly from Supabase."
            } else {
                "Apply '$action' to '${record.summaryTitle}'?"
            },
            confirmLabel = when (action) {
                "restore" -> "Restore"
                "permanentDelete" -> "Delete Forever"
                else -> "Move to Trash"
            },
            requireExplicitSecondCheck = isPermanent,
            onConfirm = {
                viewModel.executeTrashAction(record, action)
                pendingTrashAction = null
            },
            onDismiss = { pendingTrashAction = null }
        )
    }

    state.exportedCsvPreview?.let { csv ->
        AlertDialog(
            onDismissRequest = viewModel::dismissCsvPreview,
            title = { Text("Exported ${state.group.label} CSV") },
            text = {
                Text(
                    text = csv.lines().take(12).joinToString("\n"),
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/csv"
                            putExtra(Intent.EXTRA_SUBJECT, "DESA ${state.group.label} Export")
                            putExtra(Intent.EXTRA_TEXT, csv)
                        }
                        context.startActivity(Intent.createChooser(intent, "Share DESA CSV"))
                        viewModel.dismissCsvPreview()
                    },
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                ) {
                    Text("Share")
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

    state.selectedRecord?.let { rec ->
        var memberStatus by remember(rec.id) {
            mutableStateOf(RecordsViewModel.fieldString(rec, "membershipStatus").ifBlank { "Active" })
        }
        var paymentStatus by remember(rec.id) {
            mutableStateOf(RecordsViewModel.fieldString(rec, "paymentStatus").ifBlank { "Unpaid" })
        }
        var mpesaRef by remember(rec.id) {
            mutableStateOf(RecordsViewModel.fieldString(rec, "mpesaRef"))
        }
        var contactStatus by remember(rec.id) {
            mutableStateOf(RecordsViewModel.fieldString(rec, "status").ifBlank { "Pending" })
        }

        AlertDialog(
            onDismissRequest = { viewModel.selectRecord(null) },
            title = { Text(rec.summaryTitle) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "${rec.recordType.uppercase()} • Updated ${rec.updatedAt}",
                        style = MaterialTheme.typography.labelMedium
                    )
                    Text(rec.summarySubtitle, style = MaterialTheme.typography.bodyMedium)

                    if (rec.recordType == "membership" || rec.recordType == "registration") {
                        OutlinedTextField(
                            value = memberStatus,
                            onValueChange = { memberStatus = it },
                            label = { Text("Membership Status (Active / Pending / Alumni)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = paymentStatus,
                            onValueChange = { paymentStatus = it },
                            label = { Text("Payment Status (Paid / Unpaid)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else if (rec.recordType == "gala") {
                        OutlinedTextField(
                            value = paymentStatus,
                            onValueChange = { paymentStatus = it },
                            label = { Text("Gala Status (Unpaid / Pending verification / Verified / Rejected)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = mpesaRef,
                            onValueChange = { mpesaRef = it },
                            label = { Text("M-Pesa Reference") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else if (rec.recordType == "contact") {
                        OutlinedTextField(
                            value = contactStatus,
                            onValueChange = { contactStatus = it },
                            label = { Text("Contact Status (Pending / Resolved)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    // Show non-secret summary fields cleanly
                    rec.fields
                        .filterKeys { it !in setOf("email", "phone") }
                        .entries
                        .take(8)
                        .forEach { (k, v) ->
                            Text(
                                text = "$k: ${v.toString().trim('"')}",
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                }
            },
            confirmButton = {
                if (rec.trashedAt != null) {
                    DesaPrimaryButton(
                        text = "Restore",
                        onClick = { pendingTrashAction = rec to "restore" },
                        loading = state.isMutating
                    )
                } else if (rec.recordType in setOf("membership", "registration", "gala", "contact")) {
                    DesaPrimaryButton(
                        text = "Save Allowed Fields",
                        onClick = {
                            viewModel.updateMemberOrPaymentFields(
                                record = rec,
                                membershipStatus = memberStatus,
                                paymentStatus = paymentStatus,
                                department = null,
                                yearOfStudy = null,
                                galaPaymentStatus = paymentStatus,
                                galaMpesaRef = mpesaRef,
                                contactStatus = contactStatus
                            )
                        },
                        loading = state.isMutating
                    )
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (rec.trashedAt != null) {
                        TextButton(
                            onClick = { pendingTrashAction = rec to "permanentDelete" },
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                        ) {
                            Text("Delete Forever", color = MaterialTheme.colorScheme.error)
                        }
                    } else {
                        TextButton(
                            onClick = { pendingTrashAction = rec to "trash" },
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                        ) {
                            Text("Trash", color = MaterialTheme.colorScheme.error)
                        }
                    }
                    TextButton(
                        onClick = { viewModel.selectRecord(null) },
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                    ) {
                        Text("Close")
                    }
                }
            }
        )
    }

    if (state.isLoading) {
        DesaLoadingState("Loading ${state.group.label}...")
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        OfflineStaleBanner(
            isOffline = state.isOffline,
            lastSyncedLabel = "${state.total} total in ${state.group.label}",
            onRetry = { viewModel.loadPage(resetPage = true) }
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            RecordGroupOption.entries.forEach { opt ->
                FilterChip(
                    selected = state.group == opt,
                    onClick = { viewModel.selectGroup(opt) },
                    label = { Text(opt.label) }
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = state.searchQuery,
                onValueChange = viewModel::updateSearch,
                label = { Text("Search ${state.group.label}") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            OutlinedButton(
                onClick = viewModel::exportGroupCsv,
                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
            ) {
                Icon(Icons.Rounded.Download, contentDescription = "Export CSV")
            }
        }

        if (!state.errorMessage.isNullOrBlank()) {
            DesaErrorCard(
                message = state.errorMessage!!,
                onRetry = { viewModel.loadPage(resetPage = true) }
            )
        }

        if (!state.statusMessage.isNullOrBlank()) {
            DesaMessageBanner(message = state.statusMessage!!)
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (state.records.isEmpty()) {
                item {
                    DesaEmptyState(
                        title = "No ${state.group.label} found",
                        subtitle = "Try clearing filters or refresh from the server.",
                        icon = Icons.Rounded.FolderOff,
                        actionLabel = "Refresh",
                        onAction = { viewModel.loadPage(resetPage = true) }
                    )
                }
            } else {
                items(state.records, key = { it.id }) { item ->
                    Card(
                        onClick = { viewModel.selectRecord(item) },
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = item.summaryTitle,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f)
                                )
                                DesaStatusBadge(item.status ?: item.recordType)
                            }
                            if (item.summarySubtitle.isNotBlank()) {
                                Text(
                                    text = item.summarySubtitle,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (item.trashedAt != null) {
                                    OutlinedButton(
                                        onClick = { pendingTrashAction = item to "restore" },
                                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                                    ) {
                                        Icon(Icons.Rounded.RestoreFromTrash, contentDescription = null)
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Restore")
                                    }
                                    OutlinedButton(
                                        onClick = { pendingTrashAction = item to "permanentDelete" },
                                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                                    ) {
                                        Icon(
                                            Icons.Rounded.DeleteForever,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.error
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Delete Forever")
                                    }
                                } else {
                                    OutlinedButton(
                                        onClick = { pendingTrashAction = item to "trash" },
                                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                                    ) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = null)
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Trash")
                                    }
                                }
                            }
                        }
                    }
                }

                if (state.hasMore) {
                    item {
                        Spacer(modifier = Modifier.height(6.dp))
                        OutlinedButton(
                            onClick = viewModel::loadNextPage,
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                        ) {
                            Text("Load More (${state.records.size} of ${state.total})")
                        }
                    }
                }
            }
        }
    }
}
