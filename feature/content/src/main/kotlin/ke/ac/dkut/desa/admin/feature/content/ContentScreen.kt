package ke.ac.dkut.desa.admin.feature.content

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Article
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import ke.ac.dkut.desa.admin.core.model.AdminRecordDto
import ke.ac.dkut.desa.admin.core.ui.DesaColors
import ke.ac.dkut.desa.admin.core.ui.DesaEmptyState
import ke.ac.dkut.desa.admin.core.ui.DesaErrorCard
import ke.ac.dkut.desa.admin.core.ui.DesaLoadingState
import ke.ac.dkut.desa.admin.core.ui.DesaMessageBanner
import ke.ac.dkut.desa.admin.core.ui.DesaPrimaryButton
import ke.ac.dkut.desa.admin.core.ui.DesaStatusBadge
import ke.ac.dkut.desa.admin.core.ui.DoubleConfirmationDialog

@Composable
fun ContentScreen(
    viewModel: ContentViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    var rejectTarget by remember { mutableStateOf<AdminRecordDto?>(null) }

    val newsImagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        uri?.let(viewModel::uploadCoverForNews)
    }

    val galleryImagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        uri?.let(viewModel::selectGalleryImage)
    }

    rejectTarget?.let { target ->
        DoubleConfirmationDialog(
            title = "Reject & Trash Submission?",
            message = "Move '${target.summaryTitle}' to Trash? Authors' original records stay recoverable in Trash.",
            confirmLabel = "Reject & Trash",
            onConfirm = {
                viewModel.rejectAndTrashArticle(target.id)
                rejectTarget = null
            },
            onDismiss = { rejectTarget = null }
        )
    }

    state.previewArticle?.let { article ->
        val markdownBody = ContentViewModel.field(article, "content")
        val imageUrl = ContentViewModel.field(article, "coverImage")
        AlertDialog(
            onDismissRequest = { viewModel.openArticlePreview(null) },
            title = { Text(article.summaryTitle) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = article.summarySubtitle,
                        style = MaterialTheme.typography.labelLarge
                    )
                    if (imageUrl.startsWith("https://")) {
                        OutlinedButton(
                            onClick = {
                                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(imageUrl))
                                context.startActivity(intent)
                            },
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                        ) {
                            Icon(Icons.Rounded.OpenInBrowser, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Open Linked Image")
                        }
                    }
                    Text(
                        text = markdownBody.ifBlank { "(No article body)" },
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            },
            confirmButton = {
                DesaPrimaryButton(
                    text = if (article.status == "Published") "Move to Pending" else "Approve & Publish",
                    onClick = {
                        val next = if (article.status == "Published") "Pending Review" else "Published"
                        viewModel.updateArticleStatus(article.id, next)
                    },
                    loading = state.isSubmitting
                )
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextButton(
                        onClick = { rejectTarget = article },
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                    ) {
                        Text("Reject", color = MaterialTheme.colorScheme.error)
                    }
                    TextButton(
                        onClick = { viewModel.openArticlePreview(null) },
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                    ) {
                        Text("Close")
                    }
                }
            }
        )
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TabRow(
            selectedTabIndex = state.activeTab.ordinal,
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.primary,
            indicator = { tabPositions ->
                TabRowDefaults.SecondaryIndicator(
                    modifier = Modifier.tabIndicatorOffset(tabPositions[state.activeTab.ordinal]),
                    height = 3.dp,
                    color = DesaColors.Gold
                )
            }
        ) {
            ContentTab.entries.forEach { tab ->
                Tab(
                    selected = state.activeTab == tab,
                    onClick = { viewModel.selectTab(tab) },
                    text = { Text(tab.label) }
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (!state.errorMessage.isNullOrBlank()) {
                DesaErrorCard(message = state.errorMessage!!, onRetry = viewModel::loadArticles)
            }
            if (!state.statusMessage.isNullOrBlank()) {
                DesaMessageBanner(message = state.statusMessage!!)
            }

            when (state.activeTab) {
                ContentTab.BLOG_REVIEW -> {
                    OutlinedTextField(
                        value = state.articleSearch,
                        onValueChange = { viewModel.updateArticleFilter(search = it) },
                        label = { Text("Search blog submissions") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("Pending Review", "Published", "All").forEach { filter ->
                            FilterChip(
                                selected = state.articleFilter == filter,
                                onClick = { viewModel.updateArticleFilter(status = filter) },
                                label = { Text(filter) }
                            )
                        }
                    }

                    if (state.isLoading) {
                        DesaLoadingState("Loading blog submissions...")
                    } else if (state.articles.isEmpty()) {
                        DesaEmptyState(
                            title = "No Articles Found",
                            subtitle = "No student engineering articles match the current filter.",
                            icon = Icons.AutoMirrored.Rounded.Article,
                            actionLabel = if (state.articleFilter != "All") "Show All" else null,
                            onAction = if (state.articleFilter != "All") {
                                { viewModel.updateArticleFilter(search = "", status = "All") }
                            } else {
                                null
                            }
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(bottom = 24.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(state.articles, key = { it.id }) { article ->
                                Card(
                                    onClick = { viewModel.openArticlePreview(article) },
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                                ) {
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
                                                text = article.summaryTitle,
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                modifier = Modifier.weight(1f)
                                            )
                                            DesaStatusBadge(article.status ?: "Pending Review")
                                        }
                                        Text(
                                            text = article.summarySubtitle,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            if (article.status != "Published") {
                                                OutlinedButton(
                                                    onClick = { viewModel.updateArticleStatus(article.id, "Published") },
                                                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                                                ) {
                                                    Icon(Icons.Rounded.Check, contentDescription = null)
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Text("Approve")
                                                }
                                            }
                                            OutlinedButton(
                                                onClick = { rejectTarget = article },
                                                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                                            ) {
                                                Icon(Icons.Rounded.DeleteOutline, contentDescription = null)
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text("Reject")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                ContentTab.NEWS_EVENTS -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (!state.draftSavedLabel.isNullOrBlank()) {
                            DesaMessageBanner(
                                message = state.draftSavedLabel!!,
                                isSuccess = false
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("event" to "Event", "news" to "News").forEach { (wire, label) ->
                                FilterChip(
                                    selected = state.newsDraft.type == wire,
                                    onClick = { viewModel.updateNewsDraft { it.copy(type = wire) } },
                                    label = { Text(label) }
                                )
                            }
                        }

                        OutlinedTextField(
                            value = state.newsDraft.title,
                            onValueChange = { v -> viewModel.updateNewsDraft { it.copy(title = v) } },
                            label = { Text("Headline (max 200 chars)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = state.newsDraft.eventDate,
                            onValueChange = { v -> viewModel.updateNewsDraft { it.copy(eventDate = v) } },
                            label = { Text("Event Date (YYYY-MM-DD EAT)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = state.newsDraft.location,
                            onValueChange = { v -> viewModel.updateNewsDraft { it.copy(location = v) } },
                            label = { Text("Venue / Location") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = state.newsDraft.excerpt,
                            onValueChange = { v -> viewModel.updateNewsDraft { it.copy(excerpt = v) } },
                            label = { Text("Summary Excerpt") },
                            minLines = 2,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = state.newsDraft.content,
                            onValueChange = { v -> viewModel.updateNewsDraft { it.copy(content = v) } },
                            label = { Text("Full Markdown Content") },
                            minLines = 5,
                            modifier = Modifier.fillMaxWidth()
                        )

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = {
                                    newsImagePicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                            ) {
                                Icon(Icons.Rounded.Image, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Upload Cover Photo")
                            }
                            if (state.newsDraft.coverImageUrl.isNotBlank()) {
                                DesaStatusBadge("Cover Ready")
                            }
                        }

                        DesaPrimaryButton(
                            text = "Publish News / Event",
                            onClick = viewModel::publishNewsEvent,
                            loading = state.isSubmitting,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                ContentTab.GALLERY -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        val prepared = state.galleryDraft.preparedImage
                        OutlinedButton(
                            onClick = {
                                galleryImagePicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                        ) {
                            Icon(Icons.Rounded.Image, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(if (prepared == null) "Select Photo (WebP/JPEG/PNG ≤ 4.5 MB)" else "Replace Photo")
                        }

                        if (prepared != null) {
                            Card(border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = "${prepared.fileName} • ${prepared.mimeType} • ${prepared.width}x${prepared.height} • ${prepared.sizeBytes / 1024} KB",
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        DesaStatusBadge("Valid Format & Size")
                                        TextButton(
                                            onClick = viewModel::clearSelectedGalleryImage,
                                            modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                                        ) {
                                            Icon(Icons.Rounded.Close, contentDescription = null)
                                            Text("Remove")
                                        }
                                    }
                                }
                            }
                        } else if (!state.galleryDraft.uploadedImageUrl.isNullOrBlank()) {
                            AsyncImage(
                                model = state.galleryDraft.uploadedImageUrl,
                                contentDescription = "Uploaded gallery preview",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(180.dp)
                            )
                        }

                        OutlinedTextField(
                            value = state.galleryDraft.title,
                            onValueChange = { v -> viewModel.updateGalleryDraft { it.copy(title = v) } },
                            label = { Text("Photo Title") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = state.galleryDraft.category,
                            onValueChange = { v -> viewModel.updateGalleryDraft { it.copy(category = v) } },
                            label = { Text("Category") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = state.galleryDraft.department,
                            onValueChange = { v -> viewModel.updateGalleryDraft { it.copy(department = v) } },
                            label = { Text("Department") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = state.galleryDraft.location,
                            onValueChange = { v -> viewModel.updateGalleryDraft { it.copy(location = v) } },
                            label = { Text("Location") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = state.galleryDraft.description,
                            onValueChange = { v -> viewModel.updateGalleryDraft { it.copy(description = v) } },
                            label = { Text("Caption / Description") },
                            minLines = 3,
                            modifier = Modifier.fillMaxWidth()
                        )

                        DesaPrimaryButton(
                            text = "Upload & Publish to Gallery",
                            onClick = viewModel::uploadAndPublishGalleryPhoto,
                            loading = state.isSubmitting,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    }
}
