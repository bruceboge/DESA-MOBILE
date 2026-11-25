package ke.ac.dkut.desa.admin

import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Article
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.FolderShared
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import dagger.hilt.android.AndroidEntryPoint
import ke.ac.dkut.desa.admin.core.auth.AuthEvent
import ke.ac.dkut.desa.admin.core.auth.AuthEventBus
import ke.ac.dkut.desa.admin.core.auth.BiometricHelper
import ke.ac.dkut.desa.admin.core.auth.TokenStore
import ke.ac.dkut.desa.admin.core.ui.DesaAdminTheme
import ke.ac.dkut.desa.admin.core.ui.DesaColors
import ke.ac.dkut.desa.admin.feature.auth.LoginScreen
import ke.ac.dkut.desa.admin.feature.content.ContentScreen
import ke.ac.dkut.desa.admin.feature.dashboard.DashboardScreen
import ke.ac.dkut.desa.admin.feature.meetings.MeetingsScreen
import ke.ac.dkut.desa.admin.feature.records.RecordsScreen
import ke.ac.dkut.desa.admin.feature.settings.SettingsScreen
import kotlinx.coroutines.delay
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : FragmentActivity() {

    @Inject
    lateinit var tokenStore: TokenStore

    @Inject
    lateinit var authEventBus: AuthEventBus

    @Inject
    lateinit var biometricHelper: BiometricHelper

    private var pendingDeepLink = mutableStateOf<SanitizedDeepLink?>(null)
    private var backgroundedAtMs: Long = 0L
    private var forceRelockSignal = mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // Hide screenshots and recents thumbnails in release builds (debug remains visible for preview)
        if (!BuildConfig.DEBUG) {
            window.setFlags(
                WindowManager.LayoutParams.FLAG_SECURE,
                WindowManager.LayoutParams.FLAG_SECURE
            )
        }

        pendingDeepLink.value = DeepLinkSanitizer.parse(intent?.dataString)

        ProcessLifecycleOwner.get().lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStop(owner: LifecycleOwner) {
                backgroundedAtMs = System.currentTimeMillis()
            }

            override fun onStart(owner: LifecycleOwner) {
                val now = System.currentTimeMillis()
                val session = tokenStore.readSession()
                if (session != null && backgroundedAtMs > 0L) {
                    val idleMs = session.idleTimeoutSeconds * 1000L
                    if (now - backgroundedAtMs > idleMs) {
                        forceRelockSignal.value = true
                    }
                }
            }
        })

        setContent {
            DesaAdminTheme {
                DesaAdminRoot(
                    tokenStore = tokenStore,
                    authEventBus = authEventBus,
                    pendingDeepLink = pendingDeepLink.value,
                    onConsumeDeepLink = { pendingDeepLink.value = null },
                    forceRelock = forceRelockSignal.value,
                    onClearRelock = { forceRelockSignal.value = false },
                    onPromptBiometric = { onSuccess ->
                        biometricHelper.promptUnlock(
                            activity = this,
                            onSuccess = onSuccess,
                            onError = {}
                        )
                    }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        pendingDeepLink.value = DeepLinkSanitizer.parse(intent.dataString)
    }

    override fun onUserInteraction() {
        super.onUserInteraction()
        tokenStore.touchActivity()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DesaAdminRoot(
    tokenStore: TokenStore,
    authEventBus: AuthEventBus,
    pendingDeepLink: SanitizedDeepLink?,
    onConsumeDeepLink: () -> Unit,
    forceRelock: Boolean,
    onClearRelock: () -> Unit,
    onPromptBiometric: (onSuccess: () -> Unit) -> Unit
) {
    var isAuthenticated by remember { mutableStateOf(tokenStore.readSession() != null) }
    var currentDest by rememberSaveable { mutableStateOf(AdminDestination.DASHBOARD) }
    var initialRecordGroup by rememberSaveable { mutableStateOf<String?>(null) }

    LaunchedEffect(authEventBus) {
        authEventBus.events.collect { event ->
            when (event) {
                is AuthEvent.SessionExpired,
                AuthEvent.LoggedOut -> {
                    isAuthenticated = false
                }
            }
        }
    }

    LaunchedEffect(forceRelock) {
        if (forceRelock) {
            isAuthenticated = false
            onClearRelock()
        }
    }

    // Periodic 15-minute idle check while foregrounded
    LaunchedEffect(isAuthenticated) {
        while (isAuthenticated) {
            delay(30_000L)
            val session = tokenStore.readSession()
            if (session == null) {
                isAuthenticated = false
            } else if (System.currentTimeMillis() - session.lastUpdatedEpochMs > session.idleTimeoutSeconds * 1000L) {
                isAuthenticated = false
            }
        }
    }

    // Apply sanitized deep link only when authenticated
    LaunchedEffect(isAuthenticated, pendingDeepLink) {
        if (isAuthenticated && pendingDeepLink != null) {
            currentDest = pendingDeepLink.destination
            initialRecordGroup = pendingDeepLink.recordGroup
            onConsumeDeepLink()
        }
    }

    if (!isAuthenticated) {
        LoginScreen(
            onAuthenticated = { isAuthenticated = true },
            onRequestBiometricUnlock = onPromptBiometric,
            environmentLabel = BuildConfig.ENVIRONMENT_LABEL
        )
        return
    }

    val navIcons = mapOf(
        AdminDestination.DASHBOARD to Icons.Rounded.Dashboard,
        AdminDestination.MEETINGS to Icons.Rounded.Event,
        AdminDestination.RECORDS to Icons.Rounded.FolderShared,
        AdminDestination.CONTENT to Icons.Rounded.Article,
        AdminDestination.SETTINGS to Icons.Rounded.Settings
    )

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useTabletRail = maxWidth >= 600.dp

        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            topBar = {
                Column {
                    TopAppBar(
                        title = {
                            Text("DESA Admin • ${currentDest.label}")
                        },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = DesaColors.PrimaryNavy,
                            titleContentColor = DesaColors.White
                        )
                    )
                    HorizontalDivider(
                        thickness = 2.5.dp,
                        color = DesaColors.Gold
                    )
                }
            },
            bottomBar = {
                if (!useTabletRail) {
                    Column {
                        HorizontalDivider(
                            thickness = 2.dp,
                            color = DesaColors.Gold
                        )
                        NavigationBar(containerColor = DesaColors.PrimaryNavy) {
                            AdminDestination.entries.forEach { dest ->
                                NavigationBarItem(
                                    selected = currentDest == dest,
                                    onClick = { currentDest = dest },
                                    icon = {
                                        Icon(
                                            imageVector = navIcons.getValue(dest),
                                            contentDescription = dest.label
                                        )
                                    },
                                    label = { Text(dest.label) },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = DesaColors.DeepNavy,
                                        selectedTextColor = DesaColors.GoldBright,
                                        indicatorColor = DesaColors.Gold,
                                        unselectedIconColor = DesaColors.White.copy(alpha = 0.75f),
                                        unselectedTextColor = DesaColors.White.copy(alpha = 0.75f)
                                    )
                                )
                            }
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useTabletRail) {
                    NavigationRail(containerColor = DesaColors.PrimaryNavy) {
                        AdminDestination.entries.forEach { dest ->
                            NavigationRailItem(
                                selected = currentDest == dest,
                                onClick = { currentDest = dest },
                                icon = {
                                    Icon(
                                        imageVector = navIcons.getValue(dest),
                                        contentDescription = dest.label
                                    )
                                },
                                label = { Text(dest.label) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = DesaColors.DeepNavy,
                                    selectedTextColor = DesaColors.GoldBright,
                                    indicatorColor = DesaColors.Gold,
                                    unselectedIconColor = DesaColors.White.copy(alpha = 0.75f),
                                    unselectedTextColor = DesaColors.White.copy(alpha = 0.75f)
                                )
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f)) {
                    when (currentDest) {
                        AdminDestination.DASHBOARD -> DashboardScreen(
                            onNavigateToMeetings = { currentDest = AdminDestination.MEETINGS },
                            onNavigateToRecords = { group ->
                                initialRecordGroup = group
                                currentDest = AdminDestination.RECORDS
                            },
                            onNavigateToContent = { currentDest = AdminDestination.CONTENT }
                        )

                        AdminDestination.MEETINGS -> MeetingsScreen()

                        AdminDestination.RECORDS -> RecordsScreen(
                            initialGroupWire = initialRecordGroup
                        )

                        AdminDestination.CONTENT -> ContentScreen()

                        AdminDestination.SETTINGS -> SettingsScreen(
                            appVersionLabel = BuildConfig.VERSION_NAME,
                            environmentLabel = BuildConfig.ENVIRONMENT_LABEL,
                            webBaseUrl = BuildConfig.API_BASE_URL
                        )
                    }
                }
            }
        }
    }
}
