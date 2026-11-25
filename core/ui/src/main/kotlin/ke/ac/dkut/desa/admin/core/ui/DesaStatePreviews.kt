package ke.ac.dkut.desa.admin.core.ui

import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.EventBusy
import androidx.compose.material.icons.rounded.FolderOff
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp

@Preview(name = "States - Error & Message Banners (Light)", showBackground = true)
@Composable
private fun ErrorAndMessageLightPreview() {
    DesaAdminTheme(darkTheme = false) {
        Surface {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                DesaErrorCard(
                    title = "Sync Failed",
                    message = "Unable to reach DESA server. Please check your connection and try again.",
                    onRetry = {},
                    onDismiss = {}
                )
                DesaMessageBanner(
                    message = "Meeting saved and audited on DESA server.",
                    isSuccess = true,
                    onDismiss = {}
                )
                DesaMessageBanner(
                    message = "Offline: Queued for background sync (not published yet).",
                    isSuccess = false
                )
            }
        }
    }
}

@Preview(
    name = "States - Error & Message Banners (Dark)",
    showBackground = true,
    uiMode = Configuration.UI_MODE_NIGHT_YES
)
@Composable
private fun ErrorAndMessageDarkPreview() {
    DesaAdminTheme(darkTheme = true) {
        Surface {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                DesaErrorCard(
                    title = "Session Expired",
                    message = "Your administrator session is no longer valid. Sign in again to continue.",
                    onRetry = {}
                )
                DesaMessageBanner(
                    message = "Cleared local record cache, drafts, and sync queue.",
                    isSuccess = true
                )
            }
        }
    }
}

@Preview(name = "States - Empty States", showBackground = true)
@Composable
private fun EmptyStatesPreview() {
    DesaAdminTheme(darkTheme = false) {
        Surface {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                DesaEmptyState(
                    title = "No Roll-Call Window Open Right Now",
                    subtitle = "Open or schedule a meeting in the Meetings tab for student check-in.",
                    icon = Icons.Rounded.EventBusy,
                    actionLabel = "Schedule Meeting",
                    onAction = {}
                )
                DesaEmptyState(
                    title = "No Members Found",
                    subtitle = "Try clearing filters or refresh from the server.",
                    icon = Icons.Rounded.FolderOff
                )
            }
        }
    }
}

@Preview(name = "States - Dashboard Skeleton Loader", showBackground = true)
@Composable
private fun DashboardSkeletonPreview() {
    DesaAdminTheme(darkTheme = false) {
        Surface {
            DesaDashboardSkeleton()
        }
    }
}

@Preview(name = "States - List Skeleton Loader", showBackground = true)
@Composable
private fun ListSkeletonPreview() {
    DesaAdminTheme(darkTheme = false) {
        Surface {
            DesaListSkeleton()
        }
    }
}
