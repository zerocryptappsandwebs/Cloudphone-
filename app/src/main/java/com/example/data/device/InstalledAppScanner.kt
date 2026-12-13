package com.example.data.device

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class InstalledAppScanner(private val context: Context) {
  private val packageManager: PackageManager = context.packageManager

  suspend fun scanLaunchableApps(): List<InstalledApp> =
    withContext(Dispatchers.IO) {
      val launcherIntent =
        Intent(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_LAUNCHER) }
      val resolveInfos =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
          packageManager.queryIntentActivities(
            launcherIntent,
            PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_ALL.toLong()),
          )
        } else {
          @Suppress("DEPRECATION")
          packageManager.queryIntentActivities(launcherIntent, 0)
        }

      val selfPackage = context.packageName
      resolveInfos
        .mapNotNull { info ->
          val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
          if (pkg == selfPackage) return@mapNotNull null
          val appInfo = info.activityInfo?.applicationInfo
          val label = info.loadLabel(packageManager)?.toString()?.trim().orEmpty()
          if (label.isEmpty()) return@mapNotNull null

          val pkgInfo =
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                  packageManager.getPackageInfo(
                    pkg,
                    PackageManager.PackageInfoFlags.of(0L),
                  )
                } else {
                  @Suppress("DEPRECATION") packageManager.getPackageInfo(pkg, 0)
                }
              }
              .getOrNull()

          val isSystem =
            appInfo != null && (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0

          InstalledApp(
            packageName = pkg,
            appName = label,
            versionName = pkgInfo?.versionName ?: "1.0",
            isSystemApp = isSystem,
            targetSdk = appInfo?.targetSdkVersion ?: Build.VERSION.SDK_INT,
            sourceApkPath = appInfo?.publicSourceDir,
            suggestedWebUrl = WebAppCatalog.suggestWebUrlForPackage(pkg),
            icon = runCatching { info.loadIcon(packageManager) }.getOrNull(),
          )
        }
        .distinctBy { it.packageName }
        .sortedWith(compareBy<InstalledApp> { it.isSystemApp }.thenBy { it.appName.lowercase() })
    }

  fun loadAppIcon(packageName: String): Drawable? {
    if (packageName.isBlank()) return null
    return runCatching { packageManager.getApplicationIcon(packageName) }.getOrNull()
  }
}
