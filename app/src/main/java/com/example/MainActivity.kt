package com.example

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageInstaller
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.data.apk.ApkPackageInspector
import com.example.data.local.CloneEngineMode
import com.example.data.local.ImportedApkEntity
import com.example.data.local.ThemeMode
import com.example.ui.components.ApkInspectorSheet
import com.example.ui.components.CloneSheetTarget
import com.example.ui.components.CreateCloneSheet
import com.example.ui.components.UnlockClonePinDialog
import com.example.ui.screens.ClonesWorkspaceScreen
import com.example.ui.screens.DeviceCatalogScreen
import com.example.ui.screens.ProfilesVaultScreen
import com.example.ui.theme.TwinSpaceTheme
import com.example.ui.viewmodel.TwinSpaceViewModel
import kotlinx.serialization.Serializable

@Serializable object ClonesRoute

@Serializable object AppsRoute

@Serializable object ProfilesRoute

private data class TopDestination(
  val route: Any,
  val label: String,
  val selectedIcon: ImageVector,
  val unselectedIcon: ImageVector,
  val testTag: String,
)

private val TopDestinations =
  listOf(
    TopDestination(
      route = ClonesRoute,
      label = "Clones",
      selectedIcon = Icons.Filled.Layers,
      unselectedIcon = Icons.Outlined.Layers,
      testTag = "nav_clones",
    ),
    TopDestination(
      route = AppsRoute,
      label = "Apps",
      selectedIcon = Icons.Filled.Apps,
      unselectedIcon = Icons.Outlined.Apps,
      testTag = "nav_apps",
    ),
    TopDestination(
      route = ProfilesRoute,
      label = "Profiles",
      selectedIcon = Icons.Filled.Shield,
      unselectedIcon = Icons.Outlined.Shield,
      testTag = "nav_profiles",
    ),
  )

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    setContent { TwinSpaceApp() }
  }
}

@Composable
fun TwinSpaceApp(viewModel: TwinSpaceViewModel = viewModel()) {
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val isDark =
    when (uiState.vaultSettings.themeMode) {
      ThemeMode.DARK -> true
      ThemeMode.LIGHT -> false
      ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }

  DisposableEffect(lifecycleOwner) {
    val observer = LifecycleEventObserver { _, event ->
      if (event == Lifecycle.Event.ON_RESUME) {
        viewModel.refreshEnvironment()
        viewModel.scanInstalledApps()
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
  }

  DisposableEffect(context) {
    val installReceiver =
      object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
          if (intent == null) return
          when (val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, -1)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
              val confirmIntent =
                IntentCompat.getParcelableExtra(
                  intent,
                  Intent.EXTRA_INTENT,
                  Intent::class.java,
                )
              if (confirmIntent != null) {
                confirmIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                runCatching { context.startActivity(confirmIntent) }
              }
            }
            PackageInstaller.STATUS_SUCCESS -> {
              viewModel.refreshEnvironment()
              viewModel.scanInstalledApps()
              viewModel.postMessage("App installed! Tap Run to launch it.")
            }
            else -> {
              if (status != PackageInstaller.STATUS_FAILURE_ABORTED) {
                val msg =
                  intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)
                    ?: "Installation did not complete"
                viewModel.postMessage(msg)
              }
            }
          }
        }
      }
    ContextCompat.registerReceiver(
      context,
      installReceiver,
      IntentFilter(ApkPackageInspector.ACTION_APK_INSTALL_STATUS),
      ContextCompat.RECEIVER_NOT_EXPORTED,
    )
    onDispose { runCatching { context.unregisterReceiver(installReceiver) } }
  }

  TwinSpaceTheme(darkTheme = isDark) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    var activeCloneSheet by remember { mutableStateOf<CloneSheetTarget?>(null) }
    var inspectedApk by remember { mutableStateOf<ImportedApkEntity?>(null) }

    val navigateToTopRoute: (Any) -> Unit = { route ->
      navController.navigate(route) {
        popUpTo(navController.graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
      }
    }

    val apkPickerLauncher =
      rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
          viewModel.importApkFromUri(uri)
          navigateToTopRoute(AppsRoute)
        }
      }

    val openApkPicker: () -> Unit = {
      apkPickerLauncher.launch(
        arrayOf("application/vnd.android.package-archive", "application/octet-stream", "*/*")
      )
    }

    val workProfileLauncher =
      rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        viewModel.refreshEnvironment()
      }

    val launchWorkProfileProvisioner: () -> Unit = {
      if (uiState.canProvisionWorkProfile) {
        runCatching { workProfileLauncher.launch(viewModel.buildWorkProfileProvisionIntent()) }
          .onFailure {
            viewModel.postMessage(
              "Managed Profile provisioning is unavailable on this device build."
            )
          }
      } else {
        viewModel.postMessage(
          "Work Profile provisioning is not supported on this device/emulator configuration. Use In-App Sandbox."
        )
      }
    }

    LaunchedEffect(uiState.pendingEditUrlFor) {
      val editClone = uiState.pendingEditUrlFor ?: return@LaunchedEffect
      activeCloneSheet = CloneSheetTarget.EditClone(editClone)
      viewModel.postMessage("Enter the web URL to run ${editClone.displayName} inside TwinSpace")
      viewModel.clearPendingEditUrl()
    }

    LaunchedEffect(uiState.pendingInstallIntent) {
      val installIntent = uiState.pendingInstallIntent ?: return@LaunchedEffect
      runCatching { context.startActivity(installIntent) }
        .onFailure {
          viewModel.postMessage("Unable to open system package installer for this APK")
        }
      viewModel.clearPendingInstallIntent()
    }

    LaunchedEffect(uiState.snackbarMessage) {
      val message = uiState.snackbarMessage ?: return@LaunchedEffect
      snackbarHostState.showSnackbar(message)
      viewModel.clearSnackbar()
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
      val useNavRail = maxWidth >= 600.dp

      Scaffold(
        modifier = Modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        floatingActionButton = {
          val isOnProfiles = backStackEntry?.destination?.hasRoute(ProfilesRoute::class) == true
          if (!isOnProfiles) {
            ExtendedFloatingActionButton(
              onClick = { activeCloneSheet = CloneSheetTarget.CustomWebSandbox },
              icon = { Icon(Icons.Default.Add, contentDescription = null) },
              text = { Text("New Clone") },
              containerColor = MaterialTheme.colorScheme.primary,
              contentColor = MaterialTheme.colorScheme.onPrimary,
              modifier = Modifier.testTag("fab_new_clone"),
            )
          }
        },
        bottomBar = {
          if (!useNavRail) {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
              TopDestinations.forEach { dest ->
                val selected =
                  backStackEntry?.destination?.hasRoute(dest.route::class) == true
                NavigationBarItem(
                  selected = selected,
                  onClick = { navigateToTopRoute(dest.route) },
                  icon = {
                    Icon(
                      imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                      contentDescription = dest.label,
                    )
                  },
                  label = { Text(dest.label) },
                  modifier = Modifier.testTag(dest.testTag),
                )
              }
            }
          }
        },
      ) { innerPadding ->
        Row(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
          if (useNavRail) {
            NavigationRail(containerColor = MaterialTheme.colorScheme.surface) {
              TopDestinations.forEach { dest ->
                val selected =
                  backStackEntry?.destination?.hasRoute(dest.route::class) == true
                NavigationRailItem(
                  selected = selected,
                  onClick = { navigateToTopRoute(dest.route) },
                  icon = {
                    Icon(
                      imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                      contentDescription = dest.label,
                    )
                  },
                  label = { Text(dest.label) },
                  modifier = Modifier.testTag(dest.testTag),
                )
              }
            }
          }

          Box(modifier = Modifier.weight(1f).fillMaxSize()) {
            NavHost(navController = navController, startDestination = ClonesRoute) {
              composable<ClonesRoute> {
                ClonesWorkspaceScreen(
                  uiState = uiState,
                  loadAppIcon = viewModel::loadAppIcon,
                  onSelectTagFilter = viewModel::setTagFilter,
                  onLaunchClone = viewModel::requestLaunchClone,
                  onEditClone = { clone ->
                    activeCloneSheet = CloneSheetTarget.EditClone(clone)
                  },
                  onResetSandbox = viewModel::resetCloneSandbox,
                  onDeleteClone = viewModel::deleteClone,
                  onBrowseAppsClick = { navigateToTopRoute(AppsRoute) },
                  onImportApkClick = openApkPicker,
                  onCreateCustomWebClone = {
                    activeCloneSheet = CloneSheetTarget.CustomWebSandbox
                  },
                  onOpenProfilesTab = { navigateToTopRoute(ProfilesRoute) },
                )
              }

              composable<AppsRoute> {
                DeviceCatalogScreen(
                  uiState = uiState,
                  loadApkIcon = viewModel::loadApkIcon,
                  isPackageInstalled = viewModel::isPackageInstalled,
                  onSearchQueryChange = viewModel::setAppSearchQuery,
                  onToggleSystemApps = viewModel::setShowSystemApps,
                  onRefreshApps = viewModel::scanInstalledApps,
                  onImportApkClick = openApkPicker,
                  onInspectApk = { apk -> inspectedApk = apk },
                  onRunOrInstallApk = viewModel::runOrInstallApk,
                  onUnpackInstalledApp = viewModel::unpackInstalledAppApk,
                  onCloneInstalledApp = { app ->
                    activeCloneSheet = CloneSheetTarget.FromInstalledApp(app)
                  },
                  onCloneWebPreset = { preset ->
                    activeCloneSheet = CloneSheetTarget.FromWebPreset(preset)
                  },
                  onCreateCustomWebClone = {
                    activeCloneSheet = CloneSheetTarget.CustomWebSandbox
                  },
                )
              }

              composable<ProfilesRoute> {
                ProfilesVaultScreen(
                  uiState = uiState,
                  onRefreshProfiles = viewModel::refreshEnvironment,
                  onProvisionWorkProfile = launchWorkProfileProvisioner,
                  onLaunchSecondaryApp = viewModel::launchSecondaryProfileApp,
                  onSaveVaultPin = viewModel::setVaultPin,
                  onRemoveVaultPin = { viewModel.setVaultPin("") },
                  onSelectThemeMode = viewModel::setThemeMode,
                )
              }
            }
          }
        }
      }
    }

    activeCloneSheet?.let { target ->
      CreateCloneSheet(
        target = target,
        hasVaultPin = uiState.vaultSettings.hasVaultPin,
        hasSecondaryOsProfile = uiState.deviceProfiles.size > 1,
        onDismiss = { activeCloneSheet = null },
        onSaveNewFromApp = viewModel::createCloneFromApp,
        onSaveNewFromPreset = viewModel::createCloneFromPreset,
        onSaveCustomWeb = viewModel::createCustomWebClone,
        onSaveEditedClone = viewModel::updateClone,
      )
    }

    inspectedApk?.let { apk ->
      val apkIcon = remember(apk.filePath) { viewModel.loadApkIcon(apk.filePath) }
      val isInstalled =
        remember(apk.packageName, uiState.installedApps) {
          viewModel.isPackageInstalled(apk.packageName)
        }
      ApkInspectorSheet(
        apk = apk,
        apkIcon = apkIcon,
        isInstalled = isInstalled,
        onDismiss = { inspectedApk = null },
        onRunOrInstall = { viewModel.runOrInstallApk(apk) },
        onInstallSystemWide = { viewModel.installApkViaSystem(apk) },
        onAddToWorkspace = { viewModel.addImportedApkToWorkspace(apk) },
        onDeleteApk = { viewModel.deleteImportedApk(apk) },
      )
    }

    uiState.pendingUnknownSourcesIntent?.let { settingsIntent ->
      AlertDialog(
        onDismissRequest = viewModel::clearPendingUnknownSourcesIntent,
        title = { Text("Allow App Installation") },
        text = {
          Text(
            "To install a native unpacked APK onto your device, Android requires enabling \"Allow from this source\" for TwinSpace."
          )
        },
        confirmButton = {
          Button(
            onClick = {
              runCatching { context.startActivity(settingsIntent) }
              viewModel.clearPendingUnknownSourcesIntent()
            }
          ) {
            Text("Open Settings")
          }
        },
        dismissButton = {
          TextButton(onClick = viewModel::clearPendingUnknownSourcesIntent) {
            Text("Cancel")
          }
        },
      )
    }

    uiState.pendingPinUnlockClone?.let { lockedClone ->
      UnlockClonePinDialog(
        cloneName = lockedClone.displayName,
        onConfirmPin = viewModel::unlockAndLaunchClone,
        onDismiss = viewModel::dismissPinUnlock,
      )
    }

    uiState.needsWorkProfileGuideFor?.let { clone ->
      AlertDialog(
        onDismissRequest = viewModel::dismissWorkProfileGuide,
        title = { Text("Work Profile Required") },
        text = {
          Text(
            "\"${clone.displayName}\" is set to Work Profile mode, which isn't active on this device yet.\n\nProvision an Android Work Profile, or switch this clone to In-App Sandbox."
          )
        },
        confirmButton = {
          Button(
            onClick = {
              viewModel.dismissWorkProfileGuide()
              launchWorkProfileProvisioner()
            }
          ) {
            Text("Setup Work Profile")
          }
        },
        dismissButton = {
          TextButton(
            onClick = {
              viewModel.dismissWorkProfileGuide()
              viewModel.updateClone(clone.copy(engineMode = CloneEngineMode.WEB_SANDBOX.name))
            }
          ) {
            Text("Use In-App Sandbox")
          }
        },
      )
    }
  }
}
