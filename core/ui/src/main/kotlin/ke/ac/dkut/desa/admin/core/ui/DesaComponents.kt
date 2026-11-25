package ke.ac.dkut.desa.admin.core.ui

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.Inbox
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LockClock
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/**
 * Accessible status chip that always displays an icon and explicit text label (never color alone).
 */
@Composable
fun DesaStatusBadge(
    label: String,
    modifier: Modifier = Modifier
) {
    val normalized = label.lowercase()
    val (icon: ImageVector, containerColor: Color, contentColor: Color) = when {
        normalized.contains("open") ||
            normalized.contains("active") ||
            normalized.contains("published") ||
            normalized.contains("verified") ||
            normalized == "paid" -> Triple(
            Icons.Rounded.CheckCircle,
            Color(0xFFDCFCE7),
            Color(0xFF166534)
        )

        normalized.contains("closed automatically") -> Triple(
            Icons.Rounded.LockClock,
            Color(0xFFFEF3C7),
            Color(0xFF92400E)
        )

        normalized.contains("pending") ||
            normalized.contains("draft") ||
            normalized.contains("unpaid") -> Triple(
            Icons.Rounded.HourglassTop,
            Color(0xFFFEF3C7),
            Color(0xFF92400E)
        )

        normalized.contains("closed") ||
            normalized.contains("reject") ||
            normalized.contains("trash") ||
            normalized.contains("fail") ||
            normalized.contains("conflict") -> Triple(
            Icons.Rounded.WarningAmber,
            Color(0xFFFEE2E2),
            Color(0xFF991B1B)
        )

        else -> Triple(
            Icons.Rounded.EditNote,
            MaterialTheme.colorScheme.surfaceVariant,
            MaterialTheme.colorScheme.onSurfaceVariant
        )
    }

    Surface(
        modifier = modifier.semantics { contentDescription = "Status: $label" },
        shape = MaterialTheme.shapes.small,
        color = containerColor
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = contentColor,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
fun OfflineStaleBanner(
    isOffline: Boolean,
    lastSyncedLabel: String,
    onRetry: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = when {
            isOffline -> Color(0xFFFEF3C7)
            isDark -> MaterialTheme.colorScheme.surfaceVariant
            else -> MaterialTheme.colorScheme.surface
        },
        border = BorderStroke(
            1.dp,
            if (isOffline) Color(0xFFF59E0B) else MaterialTheme.colorScheme.outline
        ),
        shape = MaterialTheme.shapes.medium
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.CloudOff,
                    contentDescription = if (isOffline) "Offline cache active" else "Sync status",
                    tint = if (isOffline) Color(0xFF92400E) else MaterialTheme.colorScheme.tertiary
                )
                Column {
                    Text(
                        text = if (isOffline) "Offline • Cached view" else "Synced $lastSyncedLabel",
                        style = MaterialTheme.typography.labelLarge,
                        color = if (isOffline) Color(0xFF78350F) else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (isOffline) {
                        Text(
                            text = "Last synced $lastSyncedLabel",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color(0xFF92400E),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            if (onRetry != null) {
                TextButton(
                    onClick = onRetry,
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                ) {
                    Text(
                        text = "Refresh",
                        color = if (isOffline) Color(0xFF92400E) else MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@Composable
fun DesaMetricCard(
    title: String,
    value: String,
    subtitle: String? = null,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    accentColor: Color = DesaColors.Gold,
    isNavyCard: Boolean = false
) {
    val isDarkTheme = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val useNavy = isNavyCard && !isDarkTheme
    val cardContainer = if (useNavy) DesaColors.PrimaryNavy else MaterialTheme.colorScheme.surface
    val cardBorder = if (useNavy) DesaColors.ElevatedNavy else MaterialTheme.colorScheme.outline
    val titleColor = if (useNavy) Color(0xFFCBD5E1) else MaterialTheme.colorScheme.onSurfaceVariant
    val valueColor = if (useNavy) DesaColors.GoldBright else MaterialTheme.colorScheme.primary
    val subtitleColor = if (useNavy) DesaColors.White.copy(alpha = 0.85f) else MaterialTheme.colorScheme.onSurfaceVariant

    Card(
        modifier = modifier,
        onClick = onClick ?: {},
        enabled = onClick != null,
        colors = CardDefaults.cardColors(containerColor = cardContainer),
        border = BorderStroke(1.dp, cardBorder)
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .background(accentColor)
            )
            Column(modifier = Modifier.padding(14.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium,
                    color = titleColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = value,
                    style = MaterialTheme.typography.headlineMedium,
                    color = valueColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!subtitle.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = subtitleColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
fun DesaPrimaryButton(
    text: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    loading: Boolean = false,
    modifier: Modifier = Modifier
) {
    Button(
        onClick = onClick,
        enabled = enabled && !loading,
        modifier = modifier.defaultMinSize(minHeight = 48.dp)
    ) {
        if (loading) {
            CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                strokeWidth = 2.dp,
                color = MaterialTheme.colorScheme.onPrimary
            )
            Spacer(modifier = Modifier.width(8.dp))
        }
        Text(text)
    }
}

/**
 * Full-width inline error banner with clear error heading, descriptive error text,
 * and optional Retry / Dismiss actions. Adapts to both light and dark themes.
 */
@Composable
fun DesaErrorCard(
    message: String,
    onRetry: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    title: String = "Action could not be completed",
    onDismiss: (() -> Unit)? = null
) {
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val containerColor = if (isDark) Color(0xFF3B1219) else Color(0xFFFEE2E2)
    val borderColor = if (isDark) Color(0xFF7F1D1D) else Color(0xFFFCA5A5)
    val accentColor = if (isDark) Color(0xFFFCA5A5) else Color(0xFF991B1B)
    val bodyColor = if (isDark) Color(0xFFFEE2E2) else Color(0xFF7F1D1D)

    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = BorderStroke(1.dp, borderColor)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.ErrorOutline,
                    contentDescription = "Error",
                    tint = accentColor,
                    modifier = Modifier.padding(top = 2.dp)
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.labelLarge,
                        color = accentColor,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = bodyColor
                    )
                }
                if (onDismiss != null) {
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Dismiss error",
                            tint = accentColor
                        )
                    }
                }
            }
            if (onRetry != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    OutlinedButton(
                        onClick = onRetry,
                        border = BorderStroke(1.dp, borderColor),
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = null,
                            tint = accentColor,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Retry", color = accentColor)
                    }
                }
            }
        }
    }
}

/**
 * Full-width status/feedback message banner for non-error notifications
 * (e.g., confirmation messages, draft recovery notices, offline queue alerts).
 */
@Composable
fun DesaMessageBanner(
    message: String,
    modifier: Modifier = Modifier,
    isSuccess: Boolean = true,
    onDismiss: (() -> Unit)? = null
) {
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val (containerColor, borderColor, contentColor, icon) = if (isSuccess) {
        if (isDark) {
            listOf(Color(0xFF0F2E1D), Color(0xFF166534), Color(0xFFBBF7D0))
        } else {
            listOf(Color(0xFFDCFCE7), Color(0xFF86EFAC), Color(0xFF166534))
        }.let { Triple(it[0], it[1], it[2]) }.let { (bg, bd, fg) ->
            Quad(bg, bd, fg, Icons.Rounded.CheckCircle)
        }
    } else {
        if (isDark) {
            Quad(
                MaterialTheme.colorScheme.surfaceVariant,
                MaterialTheme.colorScheme.outline,
                MaterialTheme.colorScheme.onSurface,
                Icons.Rounded.Info
            )
        } else {
            Quad(
                Color(0xFFEFF6FF),
                Color(0xFFBFDBFE),
                Color(0xFF1E3A8A),
                Icons.Rounded.Info
            )
        }
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = BorderStroke(1.dp, borderColor)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = contentColor,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f)
            )
            if (onDismiss != null) {
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Dismiss message",
                        tint = contentColor
                    )
                }
            }
        }
    }
}

private data class Quad<A, B, C, D>(
    val first: A,
    val second: B,
    val third: C,
    val fourth: D
)

@Composable
fun rememberSkeletonBrush(): Brush {
    val transition = rememberInfiniteTransition(label = "skeleton_shimmer")
    val translateAnim by transition.animateFloat(
        initialValue = 0f,
        targetValue = 900f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1150),
            repeatMode = RepeatMode.Restart
        ),
        label = "skeleton_offset"
    )
    val base = MaterialTheme.colorScheme.surfaceVariant
    val highlight = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
    return Brush.linearGradient(
        colors = listOf(base, highlight, base),
        start = Offset(translateAnim - 300f, 0f),
        end = Offset(translateAnim, 200f)
    )
}

@Composable
fun DesaSkeletonBox(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(8.dp),
    brush: Brush = rememberSkeletonBrush()
) {
    Box(
        modifier = modifier
            .clip(shape)
            .background(brush)
    )
}

/**
 * Animated skeleton loader matching the Dashboard layout (sync banner, chips, 2x2 KPI cards, list cards).
 */
@Composable
fun DesaDashboardSkeleton(
    modifier: Modifier = Modifier
) {
    val brush = rememberSkeletonBrush()
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        DesaSkeletonBox(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            shape = MaterialTheme.shapes.medium,
            brush = brush
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            repeat(3) {
                DesaSkeletonBox(
                    modifier = Modifier
                        .weight(1f)
                        .height(36.dp),
                    shape = RoundedCornerShape(18.dp),
                    brush = brush
                )
            }
        }

        repeat(2) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                repeat(2) {
                    Card(
                        modifier = Modifier.weight(1f),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            DesaSkeletonBox(
                                modifier = Modifier
                                    .fillMaxWidth(0.6f)
                                    .height(14.dp),
                                brush = brush
                            )
                            DesaSkeletonBox(
                                modifier = Modifier
                                    .width(56.dp)
                                    .height(28.dp),
                                brush = brush
                            )
                            DesaSkeletonBox(
                                modifier = Modifier
                                    .fillMaxWidth(0.75f)
                                    .height(14.dp),
                                brush = brush
                            )
                        }
                    }
                }
            }
        }

        DesaSkeletonBox(
            modifier = Modifier
                .fillMaxWidth(0.55f)
                .height(20.dp),
            brush = brush
        )

        repeat(2) {
            DesaSkeletonListCard(brush = brush)
        }
    }
}

/**
 * Animated skeleton loader for list screens (Meetings, Records, Blog Review).
 */
@Composable
fun DesaListSkeleton(
    modifier: Modifier = Modifier,
    itemCount: Int = 4,
    showHeaderControls: Boolean = true
) {
    val brush = rememberSkeletonBrush()
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (showHeaderControls) {
            DesaSkeletonBox(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = MaterialTheme.shapes.medium,
                brush = brush
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                repeat(3) {
                    DesaSkeletonBox(
                        modifier = Modifier
                            .width(88.dp)
                            .height(32.dp),
                        shape = RoundedCornerShape(16.dp),
                        brush = brush
                    )
                }
            }
        }
        repeat(itemCount) {
            DesaSkeletonListCard(brush = brush)
        }
    }
}

@Composable
private fun DesaSkeletonListCard(brush: Brush) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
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
                DesaSkeletonBox(
                    modifier = Modifier
                        .fillMaxWidth(0.62f)
                        .height(18.dp),
                    brush = brush
                )
                DesaSkeletonBox(
                    modifier = Modifier
                        .width(68.dp)
                        .height(22.dp),
                    shape = MaterialTheme.shapes.small,
                    brush = brush
                )
            }
            DesaSkeletonBox(
                modifier = Modifier
                    .fillMaxWidth(0.88f)
                    .height(14.dp),
                brush = brush
            )
            DesaSkeletonBox(
                modifier = Modifier
                    .fillMaxWidth(0.45f)
                    .height(14.dp),
                brush = brush
            )
        }
    }
}

@Composable
fun DesaLoadingState(
    label: String = "Loading DESA records...",
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Top
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        DesaListSkeleton(modifier = Modifier.weight(1f))
    }
}

@Composable
fun DesaEmptyState(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    icon: ImageVector = Icons.Rounded.Inbox,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
            Surface(
                shape = CircleShape,
                color = if (isDark) MaterialTheme.colorScheme.surfaceVariant else DesaColors.GoldSoft,
                modifier = Modifier.size(52.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = if (isDark) DesaColors.GoldBright else DesaColors.PrimaryNavy,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            if (!actionLabel.isNullOrBlank() && onAction != null) {
                Spacer(modifier = Modifier.height(2.dp))
                OutlinedButton(
                    onClick = onAction,
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                ) {
                    Text(actionLabel)
                }
            }
        }
    }
}

@Composable
fun DoubleConfirmationDialog(
    title: String,
    message: String,
    confirmLabel: String,
    requireExplicitSecondCheck: Boolean = false,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    var checked by remember { mutableStateOf(!requireExplicitSecondCheck) }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Rounded.DeleteForever,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error
            )
        },
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(message, style = MaterialTheme.typography.bodyMedium)
                if (requireExplicitSecondCheck) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Checkbox(
                            checked = checked,
                            onCheckedChange = { checked = it }
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "I understand this action is audited and permanent.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                enabled = checked,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
            ) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun ConflictResolutionDialog(
    message: String,
    onReloadFromServer: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.WarningAmber, contentDescription = null) },
        title = { Text("Remote Edit Conflict") },
        text = {
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium
            )
        },
        confirmButton = {
            Button(
                onClick = onReloadFromServer,
                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
            ) {
                Text("Reload Latest")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
            ) {
                Text("Close")
            }
        }
    )
}
