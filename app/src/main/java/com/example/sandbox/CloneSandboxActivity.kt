package com.example.sandbox

import android.app.ActivityManager
import android.os.Build
import android.os.Bundle
import android.view.ViewGroup
import android.webkit.WebView
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.ui.theme.TwinSpaceTheme

class CloneSandboxActivity : ComponentActivity() {
  private var webViewRef: WebView? = null
  private var cloneId: Long = 0L
  private var sessionKey: String = ""
  private var keepAliveInBackground: Boolean = true
  private var stopSessionOnExit: Boolean = false

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()

    cloneId = intent.getLongExtra(EXTRA_CLONE_ID, System.currentTimeMillis())
    sessionKey = ActiveSandboxRegistry.sessionKeyForClone(cloneId)
    val displayName = intent.getStringExtra(EXTRA_DISPLAY_NAME) ?: "Clone Sandbox"
    val initialUrl = intent.getStringExtra(EXTRA_TARGET_URL) ?: "https://example.com"
    val profileId = intent.getStringExtra(EXTRA_PROFILE_ID) ?: "twin_default"
    val accentHex = intent.getLongExtra(EXTRA_ACCENT_COLOR, 0xFF22B8FF)
    val initialDesktopMode = intent.getBooleanExtra(EXTRA_DESKTOP_MODE, false)
    keepAliveInBackground = intent.getBooleanExtra(EXTRA_KEEP_BACKGROUND_ALIVE, true)

    applyTaskDescription(displayName, accentHex)

    setContent {
      TwinSpaceTheme(darkTheme = true) {
        SandboxContainerScreen(
          cloneId = cloneId,
          cloneName = displayName,
          initialUrl = initialUrl,
          profileId = profileId,
          accentHex = accentHex,
          accentColor = Color(accentHex),
          initialDesktopMode = initialDesktopMode,
          keepAliveInBackground = keepAliveInBackground,
          onWebViewReady = { webViewRef = it },
          onMinimizeToBackground = {
            if (keepAliveInBackground) {
              moveTaskToBack(true)
            } else {
              stopSessionOnExit = true
              finishAndRemoveTask()
            }
          },
          onStopAndClose = {
            stopSessionOnExit = true
            finishAndRemoveTask()
          },
        )
      }
    }
  }

  override fun onResume() {
    super.onResume()
    webViewRef?.onResume()
    webViewRef?.resumeTimers()
  }

  override fun onPause() {
    super.onPause()
    if (keepAliveInBackground && !stopSessionOnExit) {
      webViewRef?.onResume()
      webViewRef?.resumeTimers()
    } else {
      webViewRef?.onPause()
    }
  }

  override fun onDestroy() {
    if (stopSessionOnExit || !keepAliveInBackground) {
      ActiveSandboxRegistry.stopSession(applicationContext, sessionKey)
    } else {
      ActiveSandboxRegistry.detachActivityKeepAlive(applicationContext, sessionKey)
    }
    webViewRef = null
    super.onDestroy()
  }

  @Suppress("DEPRECATION")
  private fun applyTaskDescription(title: String, colorHex: Long) {
    val colorInt = (colorHex and 0xFFFFFFFFL).toInt()
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      setTaskDescription(
        ActivityManager.TaskDescription.Builder()
          .setLabel(title)
          .setPrimaryColor(colorInt)
          .build()
      )
    } else {
      setTaskDescription(ActivityManager.TaskDescription(title, null, colorInt))
    }
  }

  companion object {
    const val EXTRA_CLONE_ID = "extra_clone_id"
    const val EXTRA_DISPLAY_NAME = "extra_display_name"
    const val EXTRA_TARGET_URL = "extra_target_url"
    const val EXTRA_PROFILE_ID = "extra_profile_id"
    const val EXTRA_ACCENT_COLOR = "extra_accent_color"
    const val EXTRA_DESKTOP_MODE = "extra_desktop_mode"
    const val EXTRA_KEEP_BACKGROUND_ALIVE = "extra_keep_background_alive"
  }
}

@Composable
private fun SandboxContainerScreen(
  cloneId: Long,
  cloneName: String,
  initialUrl: String,
  profileId: String,
  accentHex: Long,
  accentColor: Color,
  initialDesktopMode: Boolean,
  keepAliveInBackground: Boolean,
  onWebViewReady: (WebView) -> Unit,
  onMinimizeToBackground: () -> Unit,
  onStopAndClose: () -> Unit,
) {
  var currentUrl by remember { mutableStateOf(initialUrl) }
  var pageTitle by remember { mutableStateOf(cloneName) }
  var loadProgress by remember { mutableIntStateOf(0) }
  var canGoBack by remember { mutableStateOf(false) }
  var canGoForward by remember { mutableStateOf(false) }
  var desktopMode by remember { mutableStateOf(initialDesktopMode) }
  var multiProfileAttached by remember { mutableStateOf(false) }
  var webViewInstance by remember { mutableStateOf<WebView?>(null) }
  var sandboxNotice by remember { mutableStateOf<String?>(null) }

  BackHandler {
    val wv = webViewInstance
    if (wv != null && wv.canGoBack()) {
      wv.goBack()
    } else {
      onMinimizeToBackground()
    }
  }

  Column(
    modifier =
      Modifier.fillMaxSize()
        .background(MaterialTheme.colorScheme.background)
        .windowInsetsPadding(WindowInsets.statusBars)
  ) {
    Surface(
      color = MaterialTheme.colorScheme.surface,
      tonalElevation = 0.dp,
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Box(
            modifier =
              Modifier.size(10.dp).clip(CircleShape).background(accentColor)
          )
          Spacer(modifier = Modifier.width(8.dp))
          Column(modifier = Modifier.weight(1f)) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Text(
                text = cloneName,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
              )
              Surface(
                shape = RoundedCornerShape(6.dp),
                color = accentColor.copy(alpha = 0.16f),
              ) {
                Text(
                  text = if (multiProfileAttached) "ISOLATED" else "SANDBOX",
                  style = MaterialTheme.typography.labelSmall,
                  color = accentColor,
                  modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                )
              }
              if (keepAliveInBackground) {
                Surface(
                  shape = RoundedCornerShape(6.dp),
                  color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                ) {
                  Text(
                    text = "BG LIVE",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                  )
                }
              }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
              if (currentUrl.startsWith("https://")) {
                Icon(
                  imageVector = Icons.Default.Lock,
                  contentDescription = "Secure HTTPS",
                  tint = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.size(12.dp),
                )
                Spacer(modifier = Modifier.width(4.dp))
              }
              Text(
                text = sandboxNotice ?: pageTitle.ifBlank { currentUrl },
                style = MaterialTheme.typography.bodySmall,
                color =
                  if (sandboxNotice != null) MaterialTheme.colorScheme.primary
                  else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
          IconButton(
            onClick = {
              val next = !desktopMode
              desktopMode = next
              ActiveSandboxRegistry.setDesktopMode(cloneId, next)
            },
            modifier = Modifier.testTag("sandbox_desktop_toggle"),
          ) {
            Icon(
              imageVector = if (desktopMode) Icons.Default.Computer else Icons.Default.PhoneAndroid,
              contentDescription = "Toggle Desktop Mode",
              tint =
                if (desktopMode) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          IconButton(
            onClick = {
              ActiveSandboxRegistry.resetWebViewStorage(cloneId, profileId, initialUrl)
            },
            modifier = Modifier.testTag("sandbox_reset_button"),
          ) {
            Icon(
              imageVector = Icons.Default.DeleteSweep,
              contentDescription = "Clear sandbox data",
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          if (keepAliveInBackground) {
            IconButton(
              onClick = onMinimizeToBackground,
              modifier = Modifier.testTag("sandbox_minimize_button"),
            ) {
              Icon(
                imageVector = Icons.Default.KeyboardArrowDown,
                contentDescription = "Keep running in background",
                tint = MaterialTheme.colorScheme.primary,
              )
            }
          }
          IconButton(
            onClick = onStopAndClose,
            modifier = Modifier.testTag("sandbox_close_button"),
          ) {
            Icon(
              imageVector = Icons.Default.Close,
              contentDescription = "Stop and close clone window",
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
        if (loadProgress in 1..99) {
          LinearProgressIndicator(
            progress = { loadProgress / 100f },
            modifier = Modifier.fillMaxWidth().height(2.dp),
            color = accentColor,
            trackColor = MaterialTheme.colorScheme.surfaceVariant,
          )
        } else {
          HorizontalDivider(
            thickness = 1.dp,
            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f),
          )
        }
      }
    }

    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
      AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { ctx ->
          val callbacks =
            object : SandboxWebCallbacks {
              override fun onProgressChanged(progress: Int) {
                loadProgress = progress
              }

              override fun onPageMetadataChanged(
                title: String?,
                url: String?,
                navBack: Boolean,
                navForward: Boolean,
              ) {
                if (!title.isNullOrBlank()) pageTitle = title
                if (!url.isNullOrBlank()) currentUrl = url
                canGoBack = navBack
                canGoForward = navForward
              }

              override fun onNotice(message: String) {
                sandboxNotice = message
              }
            }
          val wv =
            ActiveSandboxRegistry.acquireOrCreateWebView(
              activityContext = ctx,
              cloneId = cloneId,
              displayName = cloneName,
              initialUrl = initialUrl,
              profileId = profileId,
              accentColorHex = accentHex,
              initialDesktopMode = initialDesktopMode,
              callbacks = callbacks,
              onProfileAttached = { attached -> multiProfileAttached = attached },
            )
          (wv.parent as? ViewGroup)?.removeView(wv)
          webViewInstance = wv
          onWebViewReady(wv)
          wv
        },
      )
    }

    Surface(
      color = MaterialTheme.colorScheme.surface,
      tonalElevation = 0.dp,
      modifier = Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.navigationBars),
    ) {
      Column {
        HorizontalDivider(
          thickness = 1.dp,
          color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f),
        )
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          IconButton(
            onClick = { webViewInstance?.goBack() },
            enabled = canGoBack,
            modifier = Modifier.testTag("sandbox_back_button"),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Filled.ArrowBack,
              contentDescription = "Back",
            )
          }
          IconButton(
            onClick = { webViewInstance?.goForward() },
            enabled = canGoForward,
            modifier = Modifier.testTag("sandbox_forward_button"),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Filled.ArrowForward,
              contentDescription = "Forward",
            )
          }
          IconButton(
            onClick = { webViewInstance?.loadUrl(initialUrl) },
            modifier = Modifier.testTag("sandbox_home_button"),
          ) {
            Icon(imageVector = Icons.Default.Home, contentDescription = "Sandbox Home")
          }
          IconButton(
            onClick = { webViewInstance?.reload() },
            modifier = Modifier.testTag("sandbox_refresh_button"),
          ) {
            Icon(imageVector = Icons.Default.Refresh, contentDescription = "Reload")
          }
        }
      }
    }
  }
}
