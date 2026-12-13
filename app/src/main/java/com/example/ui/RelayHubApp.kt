package com.example.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.R
import com.example.ui.components.ChangelogBottomSheet
import com.example.ui.screens.DiagnosticsScreen
import com.example.ui.screens.HubScreen
import com.example.ui.screens.ReleasesScreen
import com.example.ui.screens.SettingsScreen
import com.example.updater.UpdaterUiEffect
import com.example.updater.model.UpdateState

object RelayRoutes {
  const val HUB = "hub"
  const val RELEASES = "releases"
  const val DIAGNOSTICS = "diagnostics"
  const val SETTINGS = "settings"
}

private data class NavDestinationItem(
  val route: String,
  val labelRes: Int,
  val selectedIcon: ImageVector,
  val unselectedIcon: ImageVector,
  val testTag: String,
)

private val Destinations =
  listOf(
    NavDestinationItem(
      route = RelayRoutes.HUB,
      labelRes = R.string.nav_hub,
      selectedIcon = Icons.Filled.Home,
      unselectedIcon = Icons.Outlined.Home,
      testTag = "nav_hub",
    ),
    NavDestinationItem(
      route = RelayRoutes.RELEASES,
      labelRes = R.string.nav_releases,
      selectedIcon = Icons.Filled.Inventory2,
      unselectedIcon = Icons.Outlined.Inventory2,
      testTag = "nav_releases",
    ),
    NavDestinationItem(
      route = RelayRoutes.DIAGNOSTICS,
      labelRes = R.string.nav_diagnostics,
      selectedIcon = Icons.Filled.BugReport,
      unselectedIcon = Icons.Outlined.BugReport,
      testTag = "nav_diagnostics",
    ),
    NavDestinationItem(
      route = RelayRoutes.SETTINGS,
      labelRes = R.string.nav_settings,
      selectedIcon = Icons.Filled.Settings,
      unselectedIcon = Icons.Outlined.Settings,
      testTag = "nav_settings",
    ),
  )

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RelayHubApp(
  widthSizeClass: WindowWidthSizeClass = WindowWidthSizeClass.Compact,
  triggerInstallOnLaunch: Boolean = false,
  viewModel: UpdateViewModel = viewModel(),
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val navController = rememberNavController()
  val navBackStackEntry by navController.currentBackStackEntryAsState()
  val currentDestination = navBackStackEntry?.destination

  val activityLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
      viewModel.refreshTelemetry()
    }

  val notificationPermissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
      viewModel.refreshTelemetry()
    }

  LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
    viewModel.refreshTelemetry()
  }

  LaunchedEffect(triggerInstallOnLaunch) {
    if (triggerInstallOnLaunch) {
      viewModel.installReadyApk()
    }
  }

  LaunchedEffect(Unit) {
    viewModel.uiEffects.collect { effect ->
      when (effect) {
        is UpdaterUiEffect.LaunchInstallConfirmation -> {
          activityLauncher.launch(effect.intent)
        }
        is UpdaterUiEffect.OpenUnknownSourcesSettings -> {
          activityLauncher.launch(effect.intent)
        }
      }
    }
  }

  val requestNotificationPermissionIfNeeded: () -> Unit = {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
  }

  val hasUpdateBadge =
    uiState.updateState is UpdateState.UpdateAvailable ||
      uiState.updateState is UpdateState.ReadyToInstall

  val useRail = widthSizeClass != WindowWidthSizeClass.Compact

  val navigateToRoute: (String) -> Unit = { route ->
    navController.navigate(route) {
      popUpTo(navController.graph.findStartDestination().id) { saveState = true }
      launchSingleTop = true
      restoreState = true
    }
  }

  Scaffold(
    containerColor = MaterialTheme.colorScheme.background,
    contentWindowInsets = WindowInsets.safeDrawing,
    topBar = {
      TopAppBar(
        title = {
          Text(
            text = stringResource(R.string.app_name),
            style = MaterialTheme.typography.titleLarge,
          )
        },
        colors =
          TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.background,
            titleContentColor = MaterialTheme.colorScheme.onBackground,
          ),
      )
    },
    bottomBar = {
      if (!useRail) {
        NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
          Destinations.forEach { dest ->
            val selected = currentDestination?.hierarchy?.any { it.route == dest.route } == true
            NavigationBarItem(
              selected = selected,
              onClick = { navigateToRoute(dest.route) },
              modifier = Modifier.testTag(dest.testTag),
              icon = {
                BadgedBox(
                  badge = {
                    if (dest.route == RelayRoutes.HUB && hasUpdateBadge) {
                      Badge()
                    }
                  }
                ) {
                  Icon(
                    imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                    contentDescription = stringResource(dest.labelRes),
                  )
                }
              },
              label = { Text(stringResource(dest.labelRes)) },
            )
          }
        }
      }
    },
  ) { innerPadding ->
    Row(
      modifier = Modifier.fillMaxSize().padding(innerPadding),
    ) {
      if (useRail) {
        NavigationRail(
          containerColor = MaterialTheme.colorScheme.surface,
          modifier = Modifier.fillMaxHeight(),
        ) {
          Destinations.forEach { dest ->
            val selected = currentDestination?.hierarchy?.any { it.route == dest.route } == true
            NavigationRailItem(
              selected = selected,
              onClick = { navigateToRoute(dest.route) },
              modifier = Modifier.testTag(dest.testTag),
              icon = {
                BadgedBox(
                  badge = {
                    if (dest.route == RelayRoutes.HUB && hasUpdateBadge) {
                      Badge()
                    }
                  }
                ) {
                  Icon(
                    imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                    contentDescription = stringResource(dest.labelRes),
                  )
                }
              },
              label = { Text(stringResource(dest.labelRes)) },
            )
          }
        }
      }

      Box(
        modifier = Modifier.weight(1f).fillMaxHeight(),
        contentAlignment = Alignment.TopCenter,
      ) {
        NavHost(
          navController = navController,
          startDestination = RelayRoutes.HUB,
          modifier = Modifier.widthIn(max = 760.dp).fillMaxSize(),
        ) {
          composable(RelayRoutes.HUB) {
            HubScreen(
              uiState = uiState,
              onCheckNow = viewModel::checkForUpdatesNow,
              onDownload = viewModel::startDownload,
              onPauseDownload = viewModel::pauseDownload,
              onResumeDownload = viewModel::resumeDownload,
              onCancelDownload = viewModel::cancelDownload,
              onRetry = viewModel::retryAction,
              onInstall = viewModel::installReadyApk,
              onOpenUnknownSourcesSettings = viewModel::openUnknownSourcesSettings,
              onViewChangelog = viewModel::openChangelog,
              onRequestNotificationPermission = requestNotificationPermissionIfNeeded,
              onConfigureRepository = { navigateToRoute(RelayRoutes.SETTINGS) },
            )
          }
          composable(RelayRoutes.RELEASES) {
            ReleasesScreen(
              uiState = uiState,
              onCheckNow = viewModel::checkForUpdatesNow,
              onDownload = { release ->
                viewModel.startDownload(release)
                navigateToRoute(RelayRoutes.HUB)
              },
              onViewChangelog = viewModel::openChangelog,
            )
          }
          composable(RelayRoutes.DIAGNOSTICS) {
            DiagnosticsScreen(
              uiState = uiState,
              onClearCache = viewModel::clearCache,
              onClearLogs = viewModel::clearDiagnosticLogs,
              onOpenUnknownSourcesSettings = viewModel::openUnknownSourcesSettings,
            )
          }
          composable(RelayRoutes.SETTINGS) {
            SettingsScreen(
              uiState = uiState,
              onSaveRepository = viewModel::saveGitHubRepository,
              onResetRepository = viewModel::resetGitHubRepository,
              onToggleAutoCheck = viewModel::setAutoCheck,
              onToggleAutoDownload = viewModel::setAutoDownload,
              onToggleNotifications = { enabled ->
                viewModel.setNotificationsEnabled(enabled)
                if (enabled && !uiState.hasNotificationPermission) {
                  requestNotificationPermissionIfNeeded()
                }
              },
              onToggleWifiOnly = viewModel::setWifiOnly,
              onSelectChannel = viewModel::setChannel,
              onCheckNow = viewModel::checkForUpdatesNow,
              onViewLatestChangelog = viewModel::openLatestChangelog,
            )
          }
        }
      }
    }
  }

  uiState.selectedChangelogRelease?.let { release ->
    ChangelogBottomSheet(
      release = release,
      onDismiss = viewModel::closeChangelog,
    )
  }
}
