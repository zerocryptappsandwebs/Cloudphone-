package com.example.data.apk

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.example.data.local.ImportedApkEntity
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.UUID
import java.util.zip.ZipInputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class ApkPackageInspector(private val context: Context) {
  private val packageManager: PackageManager = context.packageManager

  private val importedApkDir: File
    get() = File(context.filesDir, "imported_apks").apply { mkdirs() }

  private val webBundlesDir: File
    get() = File(context.filesDir, "web_bundles").apply { mkdirs() }

  suspend fun importAndUnpackApk(sourceUri: Uri): Result<ImportedApkEntity> =
    withContext(Dispatchers.IO) {
      val stagedFile = File(importedApkDir, "apk_${UUID.randomUUID()}.apk")
      try {
        val digest = MessageDigest.getInstance("SHA-256")
        var totalBytes = 0L

        val inputStream =
          context.contentResolver.openInputStream(sourceUri)
            ?: return@withContext Result.failure(
              IllegalArgumentException("Unable to read selected APK file")
            )

        inputStream.use { input ->
          FileOutputStream(stagedFile).use { output ->
            val buffer = ByteArray(16 * 1024)
            var read = input.read(buffer)
            while (read > 0) {
              output.write(buffer, 0, read)
              digest.update(buffer, 0, read)
              totalBytes += read
              read = input.read(buffer)
            }
          }
        }

        val sha256Hex = digest.digest().joinToString("") { "%02x".format(it) }
        val parsed =
          parseApkFile(
            apkFile = stagedFile,
            totalBytes = totalBytes,
            sha256Hex = sha256Hex,
          )
        if (parsed.isFailure) {
          stagedFile.delete()
        }
        parsed
      } catch (e: Exception) {
        stagedFile.delete()
        Result.failure(e)
      }
    }

  suspend fun unpackInstalledApkInPlace(sourceApkPath: String): Result<ImportedApkEntity> =
    withContext(Dispatchers.IO) {
      val apkFile = File(sourceApkPath)
      if (!apkFile.exists() || !apkFile.canRead()) {
        return@withContext Result.failure(
          IllegalArgumentException("Installed APK path is not readable on this device")
        )
      }
      try {
        val digest = MessageDigest.getInstance("SHA-256")
        var totalBytes = 0L
        FileInputStream(apkFile).use { fis ->
          val buffer = ByteArray(16 * 1024)
          var read = fis.read(buffer)
          while (read > 0) {
            digest.update(buffer, 0, read)
            totalBytes += read
            read = fis.read(buffer)
          }
        }
        val sha256Hex = digest.digest().joinToString("") { "%02x".format(it) }
        parseApkFile(apkFile = apkFile, totalBytes = totalBytes, sha256Hex = sha256Hex)
      } catch (e: Exception) {
        Result.failure(e)
      }
    }

  private fun parseApkFile(
    apkFile: File,
    totalBytes: Long,
    sha256Hex: String,
  ): Result<ImportedApkEntity> {
    if (totalBytes < 64 || !hasZipSignature(apkFile)) {
      return Result.failure(
        IllegalArgumentException("Selected file is not a valid Android APK archive")
      )
    }

    val archiveInfo =
      readPackageArchiveInfo(apkFile.absolutePath)
        ?: return Result.failure(
          IllegalArgumentException("Could not parse AndroidManifest from APK")
        )

    val appInfo = archiveInfo.applicationInfo
    if (appInfo != null) {
      appInfo.sourceDir = apkFile.absolutePath
      appInfo.publicSourceDir = apkFile.absolutePath
    }

    val appLabel =
      appInfo?.loadLabel(packageManager)?.toString()?.trim()?.takeIf { it.isNotEmpty() }
        ?: archiveInfo.packageName

    val versionCode =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        archiveInfo.longVersionCode
      } else {
        @Suppress("DEPRECATION") archiveInfo.versionCode.toLong()
      }

    val minSdk =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
        appInfo?.minSdkVersion ?: 24
      } else {
        24
      }

    val targetSdk = appInfo?.targetSdkVersion ?: Build.VERSION.SDK_INT
    val permissions =
      archiveInfo.requestedPermissions
        ?.map { it.substringAfterLast('.') }
        ?.distinct()
        ?.take(24)
        .orEmpty()
    val activitiesCount = archiveInfo.activities?.size ?: 0

    val inspection = inspectArchiveStructure(apkFile)
    val bundledWebPath =
      if (inspection.webAssetPrefix != null) {
        extractStaticWebBundle(apkFile, inspection.webAssetPrefix)
      } else {
        ""
      }

    return Result.success(
      ImportedApkEntity(
        appName = appLabel,
        packageName = archiveInfo.packageName,
        versionName = archiveInfo.versionName ?: "1.0",
        versionCode = versionCode,
        minSdk = minSdk,
        targetSdk = targetSdk,
        filePath = apkFile.absolutePath,
        fileSizeBytes = totalBytes,
        sha256 = sha256Hex,
        dexCount = inspection.dexCount,
        abisCsv = inspection.abis.joinToString(", "),
        permissionsCsv = permissions.joinToString(", "),
        activitiesCount = activitiesCount,
        bundledWebEntryPath = bundledWebPath,
      )
    )
  }

  suspend fun startPackageInstallerSession(apkPath: String): Result<Unit> =
    withContext(Dispatchers.IO) {
      val apkFile = File(apkPath)
      if (!apkFile.exists()) {
        return@withContext Result.failure(IllegalArgumentException("APK file not found"))
      }
      runCatching {
        val installer = packageManager.packageInstaller
        val params =
          PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        val sessionId = installer.createSession(params)
        val session = installer.openSession(sessionId)
        try {
          FileInputStream(apkFile).use { input ->
            session.openWrite("base.apk", 0, apkFile.length()).use { output ->
              input.copyTo(output)
              session.fsync(output)
            }
          }
          val statusIntent =
            Intent(ACTION_APK_INSTALL_STATUS).apply { setPackage(context.packageName) }
          val flags =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
              PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
            } else {
              PendingIntent.FLAG_UPDATE_CURRENT
            }
          val pendingIntent =
            PendingIntent.getBroadcast(context, sessionId, statusIntent, flags)
          session.commit(pendingIntent.intentSender)
        } catch (t: Throwable) {
          session.abandon()
          throw t
        }
      }
    }

  fun loadApkIcon(apkPath: String): Drawable? {
    if (apkPath.isBlank() || !File(apkPath).exists()) return null
    return runCatching {
        val info = readPackageArchiveInfo(apkPath) ?: return@runCatching null
        val appInfo = info.applicationInfo ?: return@runCatching null
        appInfo.sourceDir = apkPath
        appInfo.publicSourceDir = apkPath
        appInfo.loadIcon(packageManager)
      }
      .getOrNull()
  }

  fun isPackageInstalled(packageName: String): Boolean {
    if (packageName.isBlank()) return false
    return runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
          packageManager.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0L))
        } else {
          @Suppress("DEPRECATION") packageManager.getPackageInfo(packageName, 0)
        }
        true
      }
      .getOrDefault(false)
  }

  fun canRequestPackageInstalls(): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      runCatching { packageManager.canRequestPackageInstalls() }.getOrDefault(false)
    } else {
      true
    }
  }

  fun buildUnknownSourcesIntent(): Intent {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
        data = Uri.parse("package:${context.packageName}")
      }
    } else {
      Intent(Settings.ACTION_SECURITY_SETTINGS)
    }
  }

  fun buildSystemInstallIntent(apkPath: String): Intent? {
    val file = File(apkPath)
    if (!file.exists()) return null
    val contentUri =
      FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    return Intent(Intent.ACTION_VIEW).apply {
      setDataAndType(contentUri, "application/vnd.android.package-archive")
      addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
    }
  }

  fun deleteStagedFiles(apk: ImportedApkEntity) {
    val importedCanonical = runCatching { importedApkDir.canonicalPath + File.separator }.getOrNull()
    val fileCanonical = runCatching { File(apk.filePath).canonicalPath }.getOrNull()
    if (importedCanonical != null && fileCanonical != null && fileCanonical.startsWith(importedCanonical)) {
      runCatching { File(apk.filePath).delete() }
    }
    if (apk.bundledWebEntryPath.isNotBlank()) {
      runCatching { File(apk.bundledWebEntryPath).parentFile?.deleteRecursively() }
    }
  }

  private fun readPackageArchiveInfo(apkPath: String): PackageInfo? {
    val flags = PackageManager.GET_ACTIVITIES or PackageManager.GET_PERMISSIONS
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      packageManager.getPackageArchiveInfo(
        apkPath,
        PackageManager.PackageInfoFlags.of(flags.toLong()),
      )
    } else {
      @Suppress("DEPRECATION") packageManager.getPackageArchiveInfo(apkPath, flags)
    }
  }

  private fun hasZipSignature(file: File): Boolean {
    return FileInputStream(file).use { fis ->
      val header = ByteArray(4)
      val count = fis.read(header)
      count == 4 &&
        header[0] == 0x50.toByte() &&
        header[1] == 0x4B.toByte() &&
        header[2] == 0x03.toByte() &&
        header[3] == 0x04.toByte()
    }
  }

  private data class ArchiveStructure(
    val dexCount: Int,
    val abis: Set<String>,
    val webAssetPrefix: String?,
  )

  private fun inspectArchiveStructure(apkFile: File): ArchiveStructure {
    var dexCount = 0
    val abis = sortedSetOf<String>()
    var hasWwwIndex = false
    var hasPublicIndex = false
    var hasRootAssetIndex = false

    ZipInputStream(BufferedInputStream(FileInputStream(apkFile))).use { zis ->
      var entry = zis.nextEntry
      while (entry != null) {
        val name = entry.name
        if (!entry.isDirectory) {
          when {
            name.startsWith("classes") && name.endsWith(".dex") -> dexCount++
            name.startsWith("lib/") -> {
              val parts = name.split("/")
              if (parts.size >= 3 && parts[1].isNotBlank()) {
                abis.add(parts[1])
              }
            }
            name == "assets/www/index.html" -> hasWwwIndex = true
            name == "assets/public/index.html" -> hasPublicIndex = true
            name == "assets/index.html" -> hasRootAssetIndex = true
          }
        }
        zis.closeEntry()
        entry = zis.nextEntry
      }
    }

    val prefix =
      when {
        hasWwwIndex -> "assets/www/"
        hasPublicIndex -> "assets/public/"
        hasRootAssetIndex -> "assets/"
        else -> null
      }
    return ArchiveStructure(dexCount = dexCount, abis = abis, webAssetPrefix = prefix)
  }

  private fun extractStaticWebBundle(apkFile: File, prefix: String): String {
    val bundleId = UUID.randomUUID().toString().take(12)
    val bundleRoot = File(webBundlesDir, bundleId).apply { mkdirs() }
    val bundleRootCanonical = bundleRoot.canonicalPath + File.separator
    val allowedExtensions =
      setOf(
        "html",
        "htm",
        "js",
        "mjs",
        "css",
        "json",
        "svg",
        "png",
        "jpg",
        "jpeg",
        "webp",
        "gif",
        "woff",
        "woff2",
        "ttf",
        "txt",
      )

    ZipInputStream(BufferedInputStream(FileInputStream(apkFile))).use { zis ->
      var entry = zis.nextEntry
      while (entry != null) {
        val name = entry.name
        if (!entry.isDirectory && name.startsWith(prefix)) {
          val rel = name.removePrefix(prefix)
          val ext = rel.substringAfterLast('.', "").lowercase()
          if (rel.isNotBlank() && ext in allowedExtensions) {
            val outFile = File(bundleRoot, rel)
            if (outFile.canonicalPath.startsWith(bundleRootCanonical)) {
              outFile.parentFile?.mkdirs()
              FileOutputStream(outFile).use { out -> zis.copyTo(out) }
            }
          }
        }
        zis.closeEntry()
        entry = zis.nextEntry
      }
    }

    val entryHtml = File(bundleRoot, "index.html")
    return if (entryHtml.exists()) entryHtml.absolutePath else ""
  }

  companion object {
    const val ACTION_APK_INSTALL_STATUS = "com.example.ACTION_APK_INSTALL_STATUS"
  }
}
