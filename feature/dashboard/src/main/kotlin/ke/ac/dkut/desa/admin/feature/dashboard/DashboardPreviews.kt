package ke.ac.dkut.desa.admin.feature.dashboard

import android.content.res.Configuration
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import ke.ac.dkut.desa.admin.core.network.PreviewDesaMockData
import ke.ac.dkut.desa.admin.core.ui.DesaAdminTheme

@Preview(
    name = "Dashboard - Populated (Light)",
    showBackground = true,
    uiMode = Configuration.UI_MODE_NIGHT_NO
)
@Composable
private fun DashboardPopulatedLightPreview() {
    DesaAdminTheme(darkTheme = false) {
        Surface {
            DashboardContent(
                state = DashboardUiState(
                    isLoading = false,
                    isRefreshing = false,
                    isOffline = false,
                    lastSyncedLabel = "25 Nov 11:20 EAT",
                    overview = PreviewDesaMockData.overview(),
                    pendingQueueCount = 2
                ),
                onRefresh = {},
                onNavigateToMeetings = {},
                onNavigateToRecords = {},
                onNavigateToContent = {}
            )
        }
    }
}

@Preview(
    name = "Dashboard - Populated (Dark)",
    showBackground = true,
    uiMode = Configuration.UI_MODE_NIGHT_YES
)
@Composable
private fun DashboardPopulatedDarkPreview() {
    DesaAdminTheme(darkTheme = true) {
        Surface {
            DashboardContent(
                state = DashboardUiState(
                    isLoading = false,
                    isRefreshing = false,
                    isOffline = false,
                    lastSyncedLabel = "25 Nov 11:20 EAT",
                    overview = PreviewDesaMockData.overview(),
                    pendingQueueCount = 0
                ),
                onRefresh = {},
                onNavigateToMeetings = {},
                onNavigateToRecords = {},
                onNavigateToContent = {}
            )
        }
    }
}

@Preview(
    name = "Dashboard - Offline & Error Banner",
    showBackground = true
)
@Composable
private fun DashboardOfflineErrorPreview() {
    DesaAdminTheme(darkTheme = false) {
        Surface {
            DashboardContent(
                state = DashboardUiState(
                    isLoading = false,
                    isOffline = true,
                    lastSyncedLabel = "24 Nov 18:05 EAT",
                    overview = PreviewDesaMockData.overview(),
                    errorMessage = "No internet connection or server unreachable."
                ),
                onRefresh = {},
                onNavigateToMeetings = {},
                onNavigateToRecords = {},
                onNavigateToContent = {}
            )
        }
    }
}

@Preview(
    name = "Dashboard - No Active Roll Call",
    showBackground = true
)
@Composable
private fun DashboardEmptyRollCallPreview() {
    val baseOverview = PreviewDesaMockData.overview()
    DesaAdminTheme(darkTheme = false) {
        Surface {
            DashboardContent(
                state = DashboardUiState(
                    isLoading = false,
                    lastSyncedLabel = "25 Nov 11:20 EAT",
                    overview = baseOverview.copy(
                        activeRollCallMeetings = emptyList()
                    )
                ),
                onRefresh = {},
                onNavigateToMeetings = {},
                onNavigateToRecords = {},
                onNavigateToContent = {}
            )
        }
    }
}

@Preview(
    name = "Dashboard - Loading State",
    showBackground = true
)
@Composable
private fun DashboardLoadingPreview() {
    DesaAdminTheme(darkTheme = false) {
        Surface {
            DashboardContent(
                state = DashboardUiState(isLoading = true),
                onRefresh = {},
                onNavigateToMeetings = {},
                onNavigateToRecords = {},
                onNavigateToContent = {}
            )
        }
    }
}

@Preview(
    name = "Dashboard - Tablet Viewport",
    showBackground = true,
    widthDp = 840,
    heightDp = 900
)
@Composable
private fun DashboardTabletPreview() {
    DesaAdminTheme(darkTheme = false) {
        Surface {
            DashboardContent(
                state = DashboardUiState(
                    isLoading = false,
                    lastSyncedLabel = "25 Nov 11:20 EAT",
                    overview = PreviewDesaMockData.overview(),
                    pendingQueueCount = 1
                ),
                onRefresh = {},
                onNavigateToMeetings = {},
                onNavigateToRecords = {},
                onNavigateToContent = {}
            )
        }
    }
}
