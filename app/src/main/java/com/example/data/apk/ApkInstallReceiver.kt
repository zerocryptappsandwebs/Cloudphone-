package com.example.data.apk

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import androidx.core.content.IntentCompat
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

sealed interface ApkInstallEvent {
  data class NeedsUserConfirmation(val confirmIntent: Intent) : ApkInstallEvent

  data object Succeeded : ApkInstallEvent

  data class Failed(val message: String) : ApkInstallEvent
}

object ApkInstallBus {
  private val _events = MutableSharedFlow<ApkInstallEvent>(extraBufferCapacity = 8)
  val events: SharedFlow<ApkInstallEvent> = _events.asSharedFlow()

  fun emit(event: ApkInstallEvent) {
    _events.tryEmit(event)
  }
}

class ApkInstallReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context?, intent: Intent?) {
    if (intent == null) return
    when (val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, -1)) {
      PackageInstaller.STATUS_PENDING_USER_ACTION -> {
        val confirmIntent =
          IntentCompat.getParcelableExtra(intent, Intent.EXTRA_INTENT, Intent::class.java)
        if (confirmIntent != null) {
          ApkInstallBus.emit(ApkInstallEvent.NeedsUserConfirmation(confirmIntent))
        }
      }
      PackageInstaller.STATUS_SUCCESS -> {
        ApkInstallBus.emit(ApkInstallEvent.Succeeded)
      }
      else -> {
        if (status != PackageInstaller.STATUS_FAILURE_ABORTED) {
          val msg =
            intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)
              ?: "Installation did not complete"
          ApkInstallBus.emit(ApkInstallEvent.Failed(msg))
        }
      }
    }
  }
}
