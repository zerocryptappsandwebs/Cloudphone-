package com.example.ui.viewmodel

import android.app.Application
import android.content.Intent
import android.graphics.drawable.Drawable
import android.net.Uri
import androidx.core.net.toUri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.apk.ApkPackageInspector
import com.example.data.device.InstalledApp
import com.example.data.device.InstalledAppScanner
import com.example.data.device.WebAppPreset
import com.example.data.local.CloneEngineMode
import com.example.data.local.CloneEntity
import com.example.data.local.ImportedApkEntity
import com.example.data.local.PreferencesRepository
import com.example.data.local.ThemeMode
import com.example.data.local.TwinSpaceDatabase
import com.example.data.local.VaultSettings
import com.example.data.local.WorkspaceTag
import com.example.data.repository.ApkActionResult
import com.example.data.repository.CloneLaunchResult
import com.example.data.repository.CloneRepository
import com.example.data.repository.DroppedImportOutcome
import com.example.profile.DeviceProfileInfo
import com.example.profile.ProfileAppEntry
import com.example.profile.WorkProfileManager
import com.example.sandbox.ActiveSandboxRegistry
import com.example.sandbox.ActiveSandboxSession
import com.example.sandbox.WebSandboxManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class TwinSpaceUiState(
  val clones: List<CloneEntity> = emptyList(),
  val importedApks: List<ImportedApkEntity> = emptyList(),
  val selectedTagFilter: WorkspaceTag? = null,
  val installedApps: List<InstalledApp> = emptyList(),
  val isScanningApps: Boolean = true,
  val isImportingApk: Boolean = false,
  val appSearchQuery: String = "",
  val showSystemApps: Boolean = false,
  val deviceProfiles: List<DeviceProfileInfo> = emptyList(),
  val secondaryProfileApps: List<ProfileAppEntry> = emptyList(),
  val multiProfileWebSupported: Boolean = false,
  val activeWebSandboxCount: Int = 0,
  val isProfileOwner: Boolean = false,
  val canProvisionWorkProfile: Boolean = false,
  val vaultSettings: VaultSettings = VaultSettings(),
  val activeSessions: List<ActiveSandboxSession> = emptyList(),
  val pendingPinUnlockClone: CloneEntity? = null,
  val needsWorkProfileGuideFor: CloneEntity? = null,
  val pendingEditUrlFor: CloneEntity? = null,
  val pendingInspectApk: ImportedApkEntity? = null,
  val pendingInstallIntent: Intent? = null,
  val pendingUnknownSourcesIntent: Intent? = null,
  val snackbarMessage: String? = null,
) {
  val filteredClones: List<CloneEntity>
    get() =
      if (selectedTagFilter == null) clones
      else clones.filter { it.tagEnum == selectedTagFilter }

  val filteredInstalledApps: List<InstalledApp>
    get() {
      val query = appSearchQuery.trim().lowercase()
      return installedApps.filter { app ->
        (showSystemApps || !app.isSystemApp) &&
          (query.isEmpty() ||
            app.appName.lowercase().contains(query) ||
            app.packageName.lowercase().contains(query))
      }
    }
}

class TwinSpaceViewModel(application: Application) : AndroidViewModel(application) {
  private val database = TwinSpaceDatabase.getInstance(application)
  private val preferencesRepository = PreferencesRepository(application)
  private val repository =
    CloneRepository(
      context = application,
      cloneDao = database.cloneDao(),
      importedApkDao = database.importedApkDao(),
      appScanner = InstalledAppScanner(application),
      apkInspector = ApkPackageInspector(application),
      workProfileManager = WorkProfileManager(application),
    )

  private val internalState = MutableStateFlow(TwinSpaceUiState())

  val uiState: StateFlow<TwinSpaceUiState> =
    combine(
        repository.clonesFlow,
        repository.importedApksFlow,
        preferencesRepository.settingsFlow,
        ActiveSandboxRegistry.sessions,
        internalState,
      ) { clones, apks, settings, sessions, local ->
        local.copy(
          clones = clones,
          importedApks = apks,
          vaultSettings = settings,
          activeSessions = sessions,
        )
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = TwinSpaceUiState(),
      )

  init {
    refreshEnvironment()
    scanInstalledApps()
  }

  fun refreshEnvironment() {
    internalState.update {
      it.copy(
        deviceProfiles = repository.getDeviceProfiles(),
        secondaryProfileApps = repository.getSecondaryProfileApps(),
        multiProfileWebSupported = repository.isMultiProfileWebSupported(),
        activeWebSandboxCount = repository.getActiveWebSandboxCount(),
        isProfileOwner = repository.workProfileManager.isProfileOwner(),
        canProvisionWorkProfile = repository.workProfileManager.canProvisionWorkProfile(),
      )
    }
  }

  fun scanInstalledApps() {
    viewModelScope.launch {
      internalState.update { it.copy(isScanningApps = true) }
      val apps = repository.scanInstalledApps()
      internalState.update { it.copy(installedApps = apps, isScanningApps = false) }
    }
  }

  fun loadAppIcon(packageName: String): Drawable? = repository.loadAppIcon(packageName)

  fun loadApkIcon(apkPath: String): Drawable? = repository.loadApkIcon(apkPath)

  fun isPackageInstalled(packageName: String): Boolean = repository.isPackageInstalled(packageName)

  fun importApkFromUri(uri: Uri, onComplete: () -> Unit = {}) {
    viewModelScope.launch {
      try {
        internalState.update { it.copy(isImportingApk = true) }
        val result =
          repository.importDroppedOrPickedFile(uri, uiState.value.vaultSettings.keepBackgroundAlive)
        internalState.update { it.copy(isImportingApk = false) }
        result
          .onSuccess { outcome ->
            when (outcome) {
              is DroppedImportOutcome.ApkImported -> {
                val imported = outcome.apk
                internalState.update { it.copy(pendingInspectApk = imported) }
                val suffix =
                  if (imported.hasBundledWebApp) " — Web bundle ready to run in-app!" else ""
                postMessage("Unpacked ${imported.appName} v${imported.versionName}$suffix")
              }
              is DroppedImportOutcome.HtmlSandboxLaunched -> {
                refreshEnvironment()
                if (outcome.launched) {
                  postMessage("Running ${outcome.clone.displayName} in Zerocrypt Cloud Twin")
                } else {
                  postMessage("Saved ${outcome.clone.displayName} in Clones workspace")
                }
              }
            }
          }
          .onFailure { err ->
            postMessage(err.message ?: "Failed to unpack dropped file")
          }
      } finally {
        onComplete()
      }
    }
  }

  fun handleDroppedText(rawText: String) {
    val trimmed = rawText.trim()
    if (trimmed.isEmpty()) return
    val normalized = WebSandboxManager.normalizeUrl(trimmed)
    if (!WebSandboxManager.isValidWebUrl(normalized)) {
      postMessage("Drop an .apk package, .html web file, or web URL")
      return
    }
    val hostLabel =
      runCatching { normalized.toUri().host?.removePrefix("www.") }
        .getOrNull()
        ?.takeIf { it.isNotBlank() }
        ?: "Web App"
    viewModelScope.launch {
      val cloneId =
        repository.createCustomWebClone(
          displayName = hostLabel,
          rawUrl = normalized,
          workspaceTag = WorkspaceTag.WORK,
          badgeColorHex = 0xFF22B8FFL,
          desktopUserAgent = false,
          isPinLocked = false,
        )
      refreshEnvironment()
      val saved = uiState.value.clones.firstOrNull { it.id == cloneId }
      if (saved != null) {
        executeLaunchClone(saved)
      } else {
        postMessage("Created web clone \"$hostLabel\"")
      }
    }
  }

  fun unpackInstalledAppApk(app: InstalledApp) {
    viewModelScope.launch {
      internalState.update { it.copy(isImportingApk = true) }
      val result = repository.unpackInstalledAppApk(app)
      internalState.update { it.copy(isImportingApk = false) }
      result
        .onSuccess { unpacked ->
          val suffix =
            if (unpacked.hasBundledWebApp) " — Web bundle ready to run in-app!"
            else " — Unpacked in APK Vault"
          postMessage("${unpacked.appName}$suffix")
        }
        .onFailure { err ->
          postMessage(err.message ?: "Could not unpack ${app.appName}")
        }
    }
  }

  fun runOrInstallApk(apk: ImportedApkEntity) {
    viewModelScope.launch {
      val keepAlive = uiState.value.vaultSettings.keepBackgroundAlive
      when (val action = repository.runImportedApk(apk, keepAlive)) {
        is ApkActionResult.LaunchedInstalled -> postMessage(action.message)
        is ApkActionResult.LaunchedBundledSandbox -> postMessage(action.message)
        is ApkActionResult.InstallSessionStarted -> postMessage(action.message)
        is ApkActionResult.OpenSystemInstaller -> {
          internalState.update { it.copy(pendingInstallIntent = action.intent) }
        }
        is ApkActionResult.NeedsInstallPermission -> {
          internalState.update { it.copy(pendingUnknownSourcesIntent = action.intent) }
        }
        is ApkActionResult.Failed -> postMessage(action.reason)
      }
    }
  }

  fun installApkViaSystem(apk: ImportedApkEntity) {
    viewModelScope.launch {
      when (val action = repository.prepareInstallApk(apk)) {
        is ApkActionResult.InstallSessionStarted -> postMessage(action.message)
        is ApkActionResult.OpenSystemInstaller -> {
          internalState.update { it.copy(pendingInstallIntent = action.intent) }
        }
        is ApkActionResult.NeedsInstallPermission -> {
          internalState.update { it.copy(pendingUnknownSourcesIntent = action.intent) }
        }
        is ApkActionResult.Failed -> postMessage(action.reason)
        else -> Unit
      }
    }
  }

  fun addImportedApkToWorkspace(apk: ImportedApkEntity) {
    viewModelScope.launch {
      repository.addImportedApkToWorkspace(apk)
      postMessage("Added \"${apk.appName} • Clone\" to Clones workspace")
    }
  }

  fun deleteImportedApk(apk: ImportedApkEntity) {
    viewModelScope.launch {
      repository.deleteImportedApk(apk)
      postMessage("Removed ${apk.appName} from APK Vault")
    }
  }

  fun clearPendingInstallIntent() {
    internalState.update { it.copy(pendingInstallIntent = null) }
  }

  fun clearPendingUnknownSourcesIntent() {
    internalState.update { it.copy(pendingUnknownSourcesIntent = null) }
  }

  fun clearPendingEditUrl() {
    internalState.update { it.copy(pendingEditUrlFor = null) }
  }

  fun clearPendingInspectApk() {
    internalState.update { it.copy(pendingInspectApk = null) }
  }

  fun setTagFilter(tag: WorkspaceTag?) {
    internalState.update { it.copy(selectedTagFilter = tag) }
  }

  fun setAppSearchQuery(query: String) {
    internalState.update { it.copy(appSearchQuery = query) }
  }

  fun setShowSystemApps(show: Boolean) {
    internalState.update { it.copy(showSystemApps = show) }
  }

  fun createCloneFromApp(
    app: InstalledApp,
    displayName: String,
    engineMode: CloneEngineMode,
    workspaceTag: WorkspaceTag,
    webUrl: String,
    badgeColorHex: Long,
    desktopUserAgent: Boolean,
    isPinLocked: Boolean,
  ) {
    viewModelScope.launch {
      repository.createCloneFromApp(
        app = app,
        displayName = displayName,
        engineMode = engineMode,
        workspaceTag = workspaceTag,
        webUrl = webUrl,
        badgeColorHex = badgeColorHex,
        desktopUserAgent = desktopUserAgent,
        isPinLocked = isPinLocked,
      )
      refreshEnvironment()
      postMessage("Created clone \"$displayName\"")
    }
  }

  fun createCloneFromPreset(
    preset: WebAppPreset,
    displayName: String,
    workspaceTag: WorkspaceTag,
    desktopUserAgent: Boolean,
    isPinLocked: Boolean,
  ) {
    viewModelScope.launch {
      repository.createCloneFromPreset(
        preset = preset,
        displayName = displayName,
        workspaceTag = workspaceTag,
        desktopUserAgent = desktopUserAgent,
        isPinLocked = isPinLocked,
      )
      refreshEnvironment()
      postMessage("Created sandbox \"$displayName\"")
    }
  }

  fun createCustomWebClone(
    displayName: String,
    rawUrl: String,
    workspaceTag: WorkspaceTag,
    badgeColorHex: Long,
    desktopUserAgent: Boolean,
    isPinLocked: Boolean,
  ) {
    viewModelScope.launch {
      repository.createCustomWebClone(
        displayName = displayName,
        rawUrl = rawUrl,
        workspaceTag = workspaceTag,
        badgeColorHex = badgeColorHex,
        desktopUserAgent = desktopUserAgent,
        isPinLocked = isPinLocked,
      )
      refreshEnvironment()
      postMessage("Created web clone \"$displayName\"")
    }
  }

  fun updateClone(clone: CloneEntity) {
    viewModelScope.launch {
      repository.updateClone(clone)
      postMessage("Updated \"${clone.displayName}\"")
    }
  }

  fun resetCloneSandbox(clone: CloneEntity) {
    viewModelScope.launch {
      repository.resetCloneSandbox(clone)
      refreshEnvironment()
      postMessage("Cleared isolated storage for ${clone.displayName}")
    }
  }

  fun deleteClone(clone: CloneEntity) {
    viewModelScope.launch {
      repository.deleteClone(clone)
      refreshEnvironment()
      postMessage("Removed ${clone.displayName}")
    }
  }

  fun requestLaunchClone(clone: CloneEntity) {
    val settings = uiState.value.vaultSettings
    if (clone.isPinLocked && settings.hasVaultPin) {
      internalState.update { it.copy(pendingPinUnlockClone = clone) }
    } else {
      executeLaunchClone(clone)
    }
  }

  fun unlockAndLaunchClone(pin: String) {
    val target = uiState.value.pendingPinUnlockClone ?: return
    viewModelScope.launch {
      if (preferencesRepository.verifyVaultPin(pin)) {
        internalState.update { it.copy(pendingPinUnlockClone = null) }
        executeLaunchClone(target)
      } else {
        postMessage("Incorrect Vault PIN")
      }
    }
  }

  fun dismissPinUnlock() {
    internalState.update { it.copy(pendingPinUnlockClone = null) }
  }

  fun dismissWorkProfileGuide() {
    internalState.update { it.copy(needsWorkProfileGuideFor = null) }
  }

  private fun executeLaunchClone(clone: CloneEntity) {
    viewModelScope.launch {
      val keepAlive = uiState.value.vaultSettings.keepBackgroundAlive
      when (val result = repository.launchClone(clone, keepAlive)) {
        is CloneLaunchResult.Launched -> {
          refreshEnvironment()
          postMessage(result.message)
        }
        is CloneLaunchResult.NeedsWorkProfile -> {
          internalState.update { it.copy(needsWorkProfileGuideFor = result.clone) }
        }
        is CloneLaunchResult.NeedsWebUrl -> {
          internalState.update { it.copy(pendingEditUrlFor = result.clone) }
        }
        is CloneLaunchResult.Failed -> {
          postMessage(result.reason)
        }
      }
    }
  }

  fun resumeActiveSession(session: ActiveSandboxSession) {
    val resumed =
      repository.resumeActiveSession(session, uiState.value.vaultSettings.keepBackgroundAlive)
    if (!resumed) {
      postMessage("Unable to resume ${session.displayName}")
    }
  }

  fun stopActiveSession(sessionKey: String) {
    repository.stopActiveSession(sessionKey)
    postMessage("Stopped background clone session")
  }

  fun stopAllActiveSessions() {
    repository.stopAllActiveSessions()
    postMessage("Stopped all background sessions")
  }

  fun setKeepBackgroundAlive(enabled: Boolean) {
    viewModelScope.launch {
      preferencesRepository.setKeepBackgroundAlive(enabled)
      if (!enabled) {
        repository.stopAllActiveSessions()
      }
      postMessage(
        if (enabled) "Background execution enabled for clones & APKed apps"
        else "Background keep-alive disabled"
      )
    }
  }

  fun launchSecondaryProfileApp(entry: ProfileAppEntry) {
    if (repository.workProfileManager.launchProfileEntry(entry)) {
      if (uiState.value.vaultSettings.keepBackgroundAlive) {
        ActiveSandboxRegistry.registerNativeOrExternalSession(
          context = getApplication(),
          sessionKey = "profile_${entry.packageName}",
          cloneId = entry.packageName.hashCode().toLong(),
          displayName = entry.label,
          packageName = entry.packageName,
        )
      }
      postMessage("Launched ${entry.label} in isolated profile")
    } else {
      postMessage("Unable to launch ${entry.label} in Work Profile")
    }
  }

  fun buildWorkProfileProvisionIntent(): Intent =
    repository.workProfileManager.buildProvisionManagedProfileIntent()

  fun setThemeMode(mode: ThemeMode) {
    viewModelScope.launch { preferencesRepository.setThemeMode(mode) }
  }

  fun setVaultPin(pin: String) {
    viewModelScope.launch {
      preferencesRepository.setVaultPin(pin)
      postMessage(if (pin.isBlank()) "Vault PIN disabled" else "Vault PIN saved")
    }
  }

  fun clearSnackbar() {
    internalState.update { it.copy(snackbarMessage = null) }
  }

  fun postMessage(message: String) {
    internalState.update { it.copy(snackbarMessage = message) }
  }
}
