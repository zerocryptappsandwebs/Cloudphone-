package com.example.data.repository

import android.content.Context
import android.content.Intent
import android.graphics.drawable.Drawable
import android.net.Uri
import com.example.data.apk.ApkPackageInspector
import com.example.data.apk.ImportedFileResult
import com.example.data.device.InstalledApp
import com.example.data.device.InstalledAppScanner
import com.example.data.device.WebAppCatalog
import com.example.data.device.WebAppPreset
import com.example.data.local.CloneDao
import com.example.data.local.CloneEngineMode
import com.example.data.local.CloneEntity
import com.example.data.local.ImportedApkDao
import com.example.data.local.ImportedApkEntity
import com.example.data.local.WorkspaceTag
import com.example.profile.DeviceProfileInfo
import com.example.profile.ProfileAppEntry
import com.example.profile.WorkProfileManager
import com.example.sandbox.WebSandboxManager
import java.util.UUID
import kotlinx.coroutines.flow.Flow

sealed interface DroppedImportOutcome {
  data class ApkImported(val apk: ImportedApkEntity) : DroppedImportOutcome

  data class HtmlSandboxLaunched(val clone: CloneEntity, val launched: Boolean) :
    DroppedImportOutcome
}

sealed interface CloneLaunchResult {
  data class Launched(val message: String) : CloneLaunchResult

  data class NeedsWorkProfile(val clone: CloneEntity) : CloneLaunchResult

  data class NeedsWebUrl(val clone: CloneEntity) : CloneLaunchResult

  data class Failed(val reason: String) : CloneLaunchResult
}

sealed interface ApkActionResult {
  data class LaunchedInstalled(val message: String) : ApkActionResult

  data class LaunchedBundledSandbox(val message: String) : ApkActionResult

  data class InstallSessionStarted(val message: String) : ApkActionResult

  data class NeedsInstallPermission(val intent: Intent) : ApkActionResult

  data class OpenSystemInstaller(val intent: Intent) : ApkActionResult

  data class Failed(val reason: String) : ApkActionResult
}

class CloneRepository(
  private val context: Context,
  private val cloneDao: CloneDao,
  private val importedApkDao: ImportedApkDao,
  private val appScanner: InstalledAppScanner,
  private val apkInspector: ApkPackageInspector,
  val workProfileManager: WorkProfileManager,
) {
  val clonesFlow: Flow<List<CloneEntity>> = cloneDao.observeAllClones()
  val importedApksFlow: Flow<List<ImportedApkEntity>> = importedApkDao.observeImportedApks()

  suspend fun scanInstalledApps(): List<InstalledApp> = appScanner.scanLaunchableApps()

  fun loadAppIcon(packageName: String): Drawable? = appScanner.loadAppIcon(packageName)

  fun loadApkIcon(apkPath: String): Drawable? = apkInspector.loadApkIcon(apkPath)

  fun isPackageInstalled(packageName: String): Boolean = apkInspector.isPackageInstalled(packageName)

  fun getDeviceProfiles(): List<DeviceProfileInfo> = workProfileManager.getDeviceProfiles()

  fun getSecondaryProfileApps(): List<ProfileAppEntry> = workProfileManager.getSecondaryProfileApps()

  fun isMultiProfileWebSupported(): Boolean = WebSandboxManager.isMultiProfileSupported()

  fun getActiveWebSandboxCount(): Int = WebSandboxManager.getActiveSandboxProfiles().size

  suspend fun importDroppedOrPickedFile(uri: Uri): Result<DroppedImportOutcome> {
    return apkInspector.importDroppedOrPickedFile(uri).map { imported ->
      when (imported) {
        is ImportedFileResult.UnpackedApk -> {
          val id = importedApkDao.insertImportedApk(imported.apk)
          DroppedImportOutcome.ApkImported(imported.apk.copy(id = id))
        }
        is ImportedFileResult.LocalHtmlApp -> {
          val bundleUrl = WebSandboxManager.buildLocalBundleUrl(context, imported.entryFilePath)
          val profileId = "twin_${UUID.randomUUID().toString().take(12)}"
          val entity =
            CloneEntity(
              displayName = imported.title,
              sourcePackageName = "",
              engineMode = CloneEngineMode.WEB_SANDBOX.name,
              workspaceTag = WorkspaceTag.WORK.name,
              sandboxProfileId = profileId,
              webUrl = bundleUrl,
            )
          val id = cloneDao.insertClone(entity)
          val saved = entity.copy(id = id)
          val launched = WebSandboxManager.launchCloneWindow(context, saved)
          if (launched) {
            cloneDao.recordLaunch(id, System.currentTimeMillis())
          }
          DroppedImportOutcome.HtmlSandboxLaunched(clone = saved, launched = launched)
        }
      }
    }
  }

  suspend fun importApkFromUri(uri: Uri): Result<ImportedApkEntity> {
    val result = apkInspector.importAndUnpackApk(uri)
    return result.map { entity ->
      val id = importedApkDao.insertImportedApk(entity)
      entity.copy(id = id)
    }
  }

  suspend fun unpackInstalledAppApk(app: InstalledApp): Result<ImportedApkEntity> {
    val apkPath =
      app.sourceApkPath
        ?: return Result.failure(
          IllegalArgumentException("No APK path available for ${app.appName}")
        )
    val result = apkInspector.unpackInstalledApkInPlace(apkPath)
    return result.map { entity ->
      val id = importedApkDao.insertImportedApk(entity)
      entity.copy(id = id)
    }
  }

  suspend fun deleteImportedApk(apk: ImportedApkEntity) {
    apkInspector.deleteStagedFiles(apk)
    importedApkDao.deleteById(apk.id)
  }

  suspend fun prepareInstallApk(apk: ImportedApkEntity): ApkActionResult {
    if (!apkInspector.canRequestPackageInstalls()) {
      return ApkActionResult.NeedsInstallPermission(apkInspector.buildUnknownSourcesIntent())
    }
    val sessionResult = apkInspector.startPackageInstallerSession(apk.filePath)
    if (sessionResult.isSuccess) {
      return ApkActionResult.InstallSessionStarted(
        "Preparing Android installer for ${apk.appName}…"
      )
    }
    val fallbackIntent =
      apkInspector.buildSystemInstallIntent(apk.filePath)
        ?: return ApkActionResult.Failed("Staged APK file is no longer available")
    return ApkActionResult.OpenSystemInstaller(fallbackIntent)
  }

  suspend fun runImportedApk(apk: ImportedApkEntity): ApkActionResult {
    if (apk.hasBundledWebApp) {
      val bundleUrl = WebSandboxManager.buildLocalBundleUrl(context, apk.bundledWebEntryPath)
      if (bundleUrl.isNotBlank()) {
        val sandboxClone =
          CloneEntity(
            id = 900000L + apk.id,
            displayName = apk.appName,
            sourcePackageName = apk.packageName,
            engineMode = CloneEngineMode.WEB_SANDBOX.name,
            workspaceTag = WorkspaceTag.WORK.name,
            sandboxProfileId = "twin_apk_${apk.id}",
            webUrl = bundleUrl,
          )
        if (WebSandboxManager.launchCloneWindow(context, sandboxClone)) {
          return ApkActionResult.LaunchedBundledSandbox(
            "Running ${apk.appName} directly inside TwinSpace Sandbox"
          )
        }
      }
    }
    if (apkInspector.isPackageInstalled(apk.packageName)) {
      return if (workProfileManager.launchInSecondaryProfile(apk.packageName)) {
        ApkActionResult.LaunchedInstalled("Launched ${apk.appName} in Work Profile")
      } else if (workProfileManager.launchNativeMultiTask(apk.packageName)) {
        ApkActionResult.LaunchedInstalled("Launched ${apk.appName}")
      } else {
        ApkActionResult.Failed("Installed package ${apk.appName} has no launcher activity")
      }
    }
    return prepareInstallApk(apk)
  }

  suspend fun addImportedApkToWorkspace(apk: ImportedApkEntity): Long {
    val profileId = "twin_${UUID.randomUUID().toString().take(12)}"
    val bundleUrl =
      if (apk.hasBundledWebApp) {
        WebSandboxManager.buildLocalBundleUrl(context, apk.bundledWebEntryPath)
      } else {
        WebAppCatalog.suggestWebUrlForPackage(apk.packageName).orEmpty()
      }
    val mode =
      if (bundleUrl.isNotBlank()) {
        CloneEngineMode.WEB_SANDBOX
      } else if (workProfileManager.isProfileOwner() || getDeviceProfiles().size > 1) {
        CloneEngineMode.WORK_PROFILE
      } else {
        CloneEngineMode.MULTI_TASK
      }
    return cloneDao.insertClone(
      CloneEntity(
        displayName = "${apk.appName} • Clone",
        sourcePackageName = apk.packageName,
        engineMode = mode.name,
        workspaceTag = WorkspaceTag.WORK.name,
        sandboxProfileId = profileId,
        webUrl = bundleUrl,
      )
    )
  }

  suspend fun createCloneFromApp(
    app: InstalledApp,
    displayName: String,
    engineMode: CloneEngineMode,
    workspaceTag: WorkspaceTag,
    webUrl: String,
    badgeColorHex: Long,
    desktopUserAgent: Boolean,
    isPinLocked: Boolean,
  ): Long {
    val profileId = "twin_${UUID.randomUUID().toString().take(12)}"
    var resolvedUrl =
      if (webUrl.isNotBlank()) WebSandboxManager.normalizeUrl(webUrl)
      else app.suggestedWebUrl.orEmpty()

    if (engineMode == CloneEngineMode.WEB_SANDBOX && resolvedUrl.isBlank() && !app.sourceApkPath.isNullOrBlank()) {
      val unpacked = apkInspector.unpackInstalledApkInPlace(app.sourceApkPath).getOrNull()
      if (unpacked != null && unpacked.hasBundledWebApp) {
        resolvedUrl = WebSandboxManager.buildLocalBundleUrl(context, unpacked.bundledWebEntryPath)
      }
    }

    if (engineMode == CloneEngineMode.WORK_PROFILE && workProfileManager.isProfileOwner()) {
      workProfileManager.cloneExistingPackageToWorkProfile(app.packageName)
    }

    val entity =
      CloneEntity(
        displayName = displayName.trim().ifEmpty { "${app.appName} Clone" },
        sourcePackageName = app.packageName,
        engineMode = engineMode.name,
        workspaceTag = workspaceTag.name,
        sandboxProfileId = profileId,
        webUrl = resolvedUrl,
        badgeColorHex = badgeColorHex,
        desktopUserAgent = desktopUserAgent,
        isPinLocked = isPinLocked,
      )
    return cloneDao.insertClone(entity)
  }

  suspend fun createCloneFromPreset(
    preset: WebAppPreset,
    displayName: String,
    workspaceTag: WorkspaceTag,
    desktopUserAgent: Boolean,
    isPinLocked: Boolean,
  ): Long {
    val profileId = "twin_${UUID.randomUUID().toString().take(12)}"
    val entity =
      CloneEntity(
        displayName = displayName.trim().ifEmpty { "${preset.name} Twin" },
        sourcePackageName = preset.fallbackPackageName,
        engineMode = CloneEngineMode.WEB_SANDBOX.name,
        workspaceTag = workspaceTag.name,
        sandboxProfileId = profileId,
        webUrl = preset.url,
        badgeColorHex = preset.accentColorHex,
        desktopUserAgent = desktopUserAgent,
        isPinLocked = isPinLocked,
      )
    return cloneDao.insertClone(entity)
  }

  suspend fun createCustomWebClone(
    displayName: String,
    rawUrl: String,
    workspaceTag: WorkspaceTag,
    badgeColorHex: Long,
    desktopUserAgent: Boolean,
    isPinLocked: Boolean,
  ): Long {
    val profileId = "twin_${UUID.randomUUID().toString().take(12)}"
    val entity =
      CloneEntity(
        displayName = displayName.trim().ifEmpty { "Web Clone" },
        sourcePackageName = "",
        engineMode = CloneEngineMode.WEB_SANDBOX.name,
        workspaceTag = workspaceTag.name,
        sandboxProfileId = profileId,
        webUrl = WebSandboxManager.normalizeUrl(rawUrl),
        badgeColorHex = badgeColorHex,
        desktopUserAgent = desktopUserAgent,
        isPinLocked = isPinLocked,
      )
    return cloneDao.insertClone(entity)
  }

  suspend fun updateClone(clone: CloneEntity) {
    cloneDao.updateClone(clone)
  }

  suspend fun resetCloneSandbox(clone: CloneEntity): Boolean {
    return WebSandboxManager.deleteSandboxProfile(clone.sandboxProfileId)
  }

  suspend fun deleteClone(clone: CloneEntity) {
    WebSandboxManager.deleteSandboxProfile(clone.sandboxProfileId)
    cloneDao.deleteCloneById(clone.id)
  }

  suspend fun launchClone(clone: CloneEntity): CloneLaunchResult {
    return when (clone.modeEnum) {
      CloneEngineMode.WEB_SANDBOX -> {
        val url = WebSandboxManager.normalizeUrl(clone.webUrl)
        if (!WebSandboxManager.isValidWebUrl(url)) {
          CloneLaunchResult.NeedsWebUrl(clone)
        } else if (WebSandboxManager.launchCloneWindow(context, clone.copy(webUrl = url))) {
          cloneDao.recordLaunch(clone.id, System.currentTimeMillis())
          CloneLaunchResult.Launched("Running ${clone.displayName} inside TwinSpace Sandbox")
        } else {
          CloneLaunchResult.Failed("Unable to open sandbox window for ${clone.displayName}")
        }
      }

      CloneEngineMode.WORK_PROFILE -> {
        val launched =
          workProfileManager.launchInSecondaryProfile(clone.sourcePackageName) ||
            (workProfileManager.cloneExistingPackageToWorkProfile(clone.sourcePackageName) &&
              workProfileManager.launchInSecondaryProfile(clone.sourcePackageName))
        if (launched) {
          cloneDao.recordLaunch(clone.id, System.currentTimeMillis())
          CloneLaunchResult.Launched("Launched ${clone.displayName} in Work Profile")
        } else {
          CloneLaunchResult.NeedsWorkProfile(clone)
        }
      }

      CloneEngineMode.MULTI_TASK -> {
        if (workProfileManager.launchNativeMultiTask(clone.sourcePackageName)) {
          cloneDao.recordLaunch(clone.id, System.currentTimeMillis())
          CloneLaunchResult.Launched("Opened device app for ${clone.displayName}")
        } else {
          CloneLaunchResult.Failed("App ${clone.sourcePackageName} is not available to launch")
        }
      }
    }
  }
}
