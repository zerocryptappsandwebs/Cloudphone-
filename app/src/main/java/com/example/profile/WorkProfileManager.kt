package com.example.profile

import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.Process
import android.os.UserHandle
import android.os.UserManager

data class DeviceProfileInfo(
  val userHandle: UserHandle,
  val isPrimary: Boolean,
  val label: String,
  val isQuietModeEnabled: Boolean,
  val appCount: Int,
)

data class ProfileAppEntry(
  val packageName: String,
  val label: String,
  val componentName: ComponentName,
  val userHandle: UserHandle,
  val icon: Drawable?,
)

class WorkProfileManager(private val context: Context) {
  private val userManager = context.getSystemService(Context.USER_SERVICE) as? UserManager
  private val launcherApps = context.getSystemService(Context.LAUNCHER_APPS_SERVICE) as? LauncherApps
  private val devicePolicyManager =
    context.getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager

  fun isProfileOwner(): Boolean {
    return runCatching {
      devicePolicyManager?.isProfileOwnerApp(context.packageName) == true
    }.getOrDefault(false)
  }

  fun canProvisionWorkProfile(): Boolean {
    val intent = buildProvisionManagedProfileIntent()
    return intent.resolveActivity(context.packageManager) != null
  }

  fun buildProvisionManagedProfileIntent(): Intent {
    return Intent(DevicePolicyManager.ACTION_PROVISION_MANAGED_PROFILE).apply {
      putExtra(
        DevicePolicyManager.EXTRA_PROVISIONING_DEVICE_ADMIN_COMPONENT_NAME,
        TwinDeviceAdminReceiver.getComponentName(context),
      )
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        putExtra(DevicePolicyManager.EXTRA_PROVISIONING_SKIP_ENCRYPTION, true)
      }
    }
  }

  fun cloneExistingPackageToWorkProfile(packageName: String): Boolean {
    if (packageName.isBlank() || !isProfileOwner()) return false
    val dpm = devicePolicyManager ?: return false
    val admin = TwinDeviceAdminReceiver.getComponentName(context)
    return runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
          val installed = dpm.installExistingPackage(admin, packageName)
          if (installed) return@runCatching true
        }
        dpm.enableSystemApp(admin, packageName)
        true
      }
      .getOrDefault(false)
  }

  private fun queryUserHandles(): List<UserHandle> {
    val myHandle = Process.myUserHandle()
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      launcherApps?.profiles?.let { if (it.isNotEmpty()) return it }
    }
    return userManager?.userProfiles?.takeIf { it.isNotEmpty() } ?: listOf(myHandle)
  }

  fun getDeviceProfiles(): List<DeviceProfileInfo> {
    val myHandle = Process.myUserHandle()
    val handles = queryUserHandles()
    var secondaryIndex = 1
    return handles.map { handle ->
      val isPrimary = handle == myHandle
      val quiet =
        if (!isPrimary) {
          runCatching { userManager?.isQuietModeEnabled(handle) == true }.getOrDefault(false)
        } else {
          false
        }
      val apps =
        runCatching { launcherApps?.getActivityList(null, handle).orEmpty() }.getOrDefault(emptyList())
      val label =
        if (isPrimary) {
          "Primary Space"
        } else {
          val suffix = if (secondaryIndex == 1) "" else " #$secondaryIndex"
          secondaryIndex++
          "Isolated Work Profile$suffix"
        }
      DeviceProfileInfo(
        userHandle = handle,
        isPrimary = isPrimary,
        label = label,
        isQuietModeEnabled = quiet,
        appCount = apps.size,
      )
    }
  }

  fun getSecondaryProfileApps(): List<ProfileAppEntry> {
    val myHandle = Process.myUserHandle()
    val secondaryHandles = queryUserHandles().filter { it != myHandle }
    if (secondaryHandles.isEmpty()) return emptyList()
    return secondaryHandles.flatMap { handle ->
      runCatching {
          launcherApps?.getActivityList(null, handle).orEmpty().map { activityInfo ->
            ProfileAppEntry(
              packageName = activityInfo.applicationInfo.packageName,
              label = activityInfo.label?.toString().orEmpty(),
              componentName = activityInfo.componentName,
              userHandle = handle,
              icon = runCatching { activityInfo.getBadgedIcon(0) }.getOrNull(),
            )
          }
        }
        .getOrDefault(emptyList())
    }
  }

  fun launchInSecondaryProfile(packageName: String): Boolean {
    val match = getSecondaryProfileApps().firstOrNull { it.packageName == packageName } ?: return false
    return runCatching {
        launcherApps?.startMainActivity(match.componentName, match.userHandle, null, null)
        true
      }
      .getOrDefault(false)
  }

  fun launchProfileEntry(entry: ProfileAppEntry): Boolean {
    return runCatching {
        launcherApps?.startMainActivity(entry.componentName, entry.userHandle, null, null)
        true
      }
      .getOrDefault(false)
  }

  fun launchNativeMultiTask(packageName: String): Boolean {
    val intent = context.packageManager.getLaunchIntentForPackage(packageName) ?: return false
    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_MULTIPLE_TASK)
    return runCatching {
        context.startActivity(intent)
        true
      }
      .getOrDefault(false)
  }
}
