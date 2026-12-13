package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.draganddrop.dragAndDropTarget
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExtendedFloatingActionButton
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
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draganddrop.DragAndDropEvent
import androidx.compose.ui.draganddrop.DragAndDropTarget
import androidx.compose.ui.draganddrop.toAndroidDragEvent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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
import com.example.data.apk.ApkInstallBus
import com.example.data.apk.ApkInstallEvent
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
  private var incomingIntentState by mutableStateOf<Intent?>(null)

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    incomingIntentState = intent
    setContent {
      TwinSpaceApp(
        incomingIntent = incomingIntentState,
        onConsumeIncomingIntent = { incomingIntentState = null },
      )
    }
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    incomingIntentState = intent
  }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TwinSpaceApp(
  incomingIntent: Intent? = null,
  onConsumeIncomingIntent: () -> Unit = {},
  viewModel: TwinSpaceViewModel = viewModel(),
) {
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

  LaunchedEffect(context) {
    ApkInstallBus.events.collect { event ->
      when (event) {
        is ApkInstallEvent.NeedsUserConfirmation -> {
          val confirmIntent =
            Intent(event.confirmIntent).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
          runCatching { context.startActivity(confirmIntent) }
        }
        ApkInstallEvent.Succeeded -> {
          viewModel.refreshEnvironment()
          viewModel.scanInstalledApps()
          viewModel.postMessage("App installed! Tap Run to launch it.")
        }
        is ApkInstallEvent.Failed -> {
          viewModel.postMessage(event.message)
        }
      }
    }
  }

  TwinSpaceTheme(darkTheme = isDark) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    var activeCloneSheet by remember { mutableStateOf<CloneSheetTarget?>(null) }
    var inspectedApk by remember { mutableStateOf<ImportedApkEntity?>(null) }
    var isDraggingOver by remember { mutableStateOf(false) }

    val navigateToTopRoute: (Any) -> Unit = { route ->
      navController.navigate(route) {
        popUpTo(navController.graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
      }
    }

    LaunchedEffect(incomingIntent) {
      val intent = incomingIntent ?: return@LaunchedEffect
      val sharedUri =
        when (intent.action) {
          Intent.ACTION_VIEW -> intent.data
          Intent.ACTION_SEND ->
            IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
              ?: intent.data
          else -> null
        }
      if (sharedUri != null) {
        val scheme = sharedUri.scheme?.lowercase()
        if (scheme == "http" || scheme == "https") {
          viewModel.handleDroppedText(sharedUri.toString())
        } else {
          viewModel.importApkFromUri(sharedUri)
          navigateToTopRoute(AppsRoute)
        }
      } else if (intent.action == Intent.ACTION_SEND) {
        val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT)
        if (!sharedText.isNullOrBlank()) {
          viewModel.handleDroppedText(sharedText)
        }
      }
      onConsumeIncomingIntent()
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
        arrayOf(
          "application/vnd.android.package-archive",
          "text/html",
          "application/octet-stream",
          "*/*",
        )
      )
    }

    val dropTarget =
      remember(context, viewModel) {
        object : DragAndDropTarget {
          override fun onStarted(event: DragAndDropEvent) {
            isDraggingOver = true
          }

          override fun onEntered(event: DragAndDropEvent) {
            isDraggingOver = true
          }

          override fun onExited(event: DragAndDropEvent) {
            isDraggingOver = false
          }

          override fun onEnded(event: DragAndDropEvent) {
            isDraggingOver = false
          }

          override fun onDrop(event: DragAndDropEvent): Boolean {
            isDraggingOver = false
            val androidEvent = event.toAndroidDragEvent()
            val clipData = androidEvent.clipData ?: return false
            if (clipData.itemCount == 0) return false
            val activity = context as? ComponentActivity
            val permissions = activity?.requestDragAndDropPermissions(androidEvent)
            for (i in 0 until clipData.itemCount) {
              val item = clipData.getItemAt(i)
              val uri = item.uri
              if (uri != null) {
                val scheme = uri.scheme?.lowercase()
                if (scheme == "http" || scheme == "https") {
                  permissions?.release()
                  viewModel.handleDroppedText(uri.toString())
                } else {
                  viewModel.importApkFromUri(uri) { permissions?.release() }
                  navigateToTopRoute(AppsRoute)
                }
                return true
              }
              val text = item.text?.toString()
              if (!text.isNullOrBlank()) {
                permissions?.release()
                viewModel.handleDroppedText(text)
                return true
              }
            }
            permissions?.release()
            return false
          }
        }
      }

    val notificationPermissionLauncher =
      rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    var notificationPromptShown by remember { mutableStateOf(false) }

    LaunchedEffect(uiState.activeSessions.size, uiState.vaultSettings.keepBackgroundAlive) {
      if (
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
          !notificationPromptShown &&
          uiState.activeSessions.isNotEmpty() &&
          uiState.vaultSettings.keepBackgroundAlive
      ) {
        val granted =
          ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        if (!granted) {
          notificationPromptShown = true
          notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
      }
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

    BackHandler(
      enabled =
        backStackEntry?.destination?.hasRoute(ClonesRoute::class) == true &&
          uiState.activeSessions.isNotEmpty() &&
          uiState.vaultSettings.keepBackgroundAlive
    ) {
      (context as? ComponentActivity)?.moveTaskToBack(true)
    }

    LaunchedEffect(uiState.pendingInspectApk) {
      val apk = uiState.pendingInspectApk ?: return@LaunchedEffect
      inspectedApk = apk
      viewModel.clearPendingInspectApk()
    }

    LaunchedEffect(uiState.pendingEditUrlFor) {
      val editClone = uiState.pendingEditUrlFor ?: return@LaunchedEffect
      activeCloneSheet = CloneSheetTarget.EditClone(editClone)
      viewModel.postMessage(
        "Enter the web URL to run ${editClone.displayName} inside Zerocrypt Cloud Twin"
      )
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

    val glowColor = MaterialTheme.colorScheme.primary.copy(alpha = if (isDark) 0.14f else 0.10f)
    val navBarItemColors =
      NavigationBarItemDefaults.colors(
        selectedIconColor = MaterialTheme.colorScheme.primary,
        selectedTextColor = MaterialTheme.colorScheme.primary,
        indicatorColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    val navRailItemColors =
      NavigationRailItemDefaults.colors(
        selectedIconColor = MaterialTheme.colorScheme.primary,
        selectedTextColor = MaterialTheme.colorScheme.primary,
        indicatorColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
      )

    Box(
      modifier =
        Modifier.fillMaxSize()
          .background(MaterialTheme.colorScheme.background)
          .drawBehind {
            drawCircle(
              brush =
                Brush.radialGradient(
                  colors = listOf(glowColor, Color.Transparent),
                  center = Offset(size.width * 0.5f, size.height * 0.08f),
                  radius = size.maxDimension * 0.65f,
                ),
              radius = size.maxDimension * 0.65f,
              center = Offset(size.width * 0.5f, size.height * 0.08f),
            )
          }
          .dragAndDropTarget(shouldStartDragAndDrop = { true }, target = dropTarget)
    ) {
      BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp

        Scaffold(
          modifier = Modifier.fillMaxSize(),
          containerColor = Color.Transparent,
          contentWindowInsets = WindowInsets.safeDrawing,
          snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
          floatingActionButton = {
            val isOnProfiles = backStackEntry?.destination?.hasRoute(ProfilesRoute::class) == true
            if (!isOnProfiles) {
              ExtendedFloatingActionButton(
                onClick = { activeCloneSheet = CloneSheetTarget.CustomWebSandbox },
                icon = { Icon(Icons.Default.Add, contentDescription = null) },
                text = { Text("New Clone", fontWeight = FontWeight.SemiBold) },
                shape = RoundedCornerShape(16.dp),
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("fab_new_clone"),
              )
            }
          },
          bottomBar = {
            if (!useNavRail) {
              Column {
                HorizontalDivider(
                  thickness = 1.dp,
                  color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f),
                )
                NavigationBar(
                  containerColor = MaterialTheme.colorScheme.surface,
                  tonalElevation = 0.dp,
                ) {
                  TopDestinations.forEach { dest ->
                    val selected =
                      backStackEntry?.destination?.hasRoute(dest.route::class) == true
                    NavigationBarItem(
                      selected = selected,
                      onClick = { navigateToTopRoute(dest.route) },
                      colors = navBarItemColors,
                      icon = {
                        Icon(
                          imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                          contentDescription = dest.label,
                        )
                      },
                      label = {
                        Text(
                          text = dest.label,
                          fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        )
                      },
                      modifier = Modifier.testTag(dest.testTag),
                    )
                  }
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
                    colors = navRailItemColors,
                    icon = {
                      Icon(
                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                        contentDescription = dest.label,
                      )
                    },
                    label = {
                      Text(
                        text = dest.label,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                      )
                    },
                    modifier = Modifier.testTag(dest.testTag),
                  )
                }
              }
              VerticalDivider(
                thickness = 1.dp,
                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f),
              )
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
                  onResumeActiveSession = viewModel::resumeActiveSession,
                  onStopActiveSession = viewModel::stopActiveSession,
                  onStopAllSessions = viewModel::stopAllActiveSessions,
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
                  onToggleKeepBackgroundAlive = viewModel::setKeepBackgroundAlive,
                )
              }
            }
          }
        }
      }
      }

      AnimatedVisibility(
        visible = isDraggingOver,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = Modifier.fillMaxSize(),
      ) {
        Box(
          modifier =
            Modifier.fillMaxSize()
              .background(MaterialTheme.colorScheme.background.copy(alpha = 0.88f))
              .padding(24.dp),
          contentAlignment = Alignment.Center,
        ) {
          Surface(
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier =
              Modifier.border(
                1.5.dp,
                MaterialTheme.colorScheme.primary,
                RoundedCornerShape(26.dp),
              ),
          ) {
            Column(
              modifier = Modifier.padding(horizontal = 32.dp, vertical = 28.dp),
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                modifier = Modifier.size(64.dp),
              ) {
                Box(contentAlignment = Alignment.Center) {
                  Icon(
                    imageVector = Icons.Default.UploadFile,
                    contentDescription = "Drop file to run in Zerocrypt Cloud Twin",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(34.dp),
                  )
                }
              }
              Text(
                text = "Drop File to Unpack & Run",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
              )
              Text(
                text = "Supports Android .apk packages, .html web apps, and links",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
              )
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
            "To install a native unpacked APK onto your device, Android requires enabling \"Allow from this source\" for Zerocrypt Cloud Twin."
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
