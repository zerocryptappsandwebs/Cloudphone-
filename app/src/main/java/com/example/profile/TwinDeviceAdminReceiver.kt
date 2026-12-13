package com.example.profile

import android.app.admin.DeviceAdminReceiver
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent

class TwinDeviceAdminReceiver : DeviceAdminReceiver() {
  override fun onProfileProvisioningComplete(context: Context, intent: Intent) {
    super.onProfileProvisioningComplete(context, intent)
    val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager ?: return
    val admin = getComponentName(context)
    runCatching {
      dpm.setProfileName(admin, "Zerocrypt Sandbox")
      dpm.setProfileEnabled(admin)
    }
  }

  companion object {
    fun getComponentName(context: Context): ComponentName =
      ComponentName(context.applicationContext, TwinDeviceAdminReceiver::class.java)
  }
}
