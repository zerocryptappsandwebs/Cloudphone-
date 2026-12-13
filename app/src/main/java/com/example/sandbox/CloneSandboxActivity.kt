package com.example.sandbox

import android.annotation.SuppressLint
import android.app.ActivityManager
import android.graphics.Bitmap
import android.os.Build
import android.os.Bundle
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.webkit.WebViewAssetLoader
import java.io.File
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
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Refresh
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

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()

    val displayName = intent.getStringExtra(EXTRA_DISPLAY_NAME) ?: "Clone Sandbox"
    val initialUrl = intent.getStringExtra(EXTRA_TARGET_URL) ?: "https://example.com"
    val profileId = intent.getStringExtra(EXTRA_PROFILE_ID) ?: "twin_default"
    val accentHex = intent.getLongExtra(EXTRA_ACCENT_COLOR, 0xFF38BDF8)
    val initialDesktopMode = intent.getBooleanExtra(EXTRA_DESKTOP_MODE, false)

    applyTaskDescription(displayName, accentHex)

    setContent {
      TwinSpaceTheme(darkTheme = true) {
        SandboxContainerScreen(
          cloneName = displayName,
          initialUrl = initialUrl,
          profileId = profileId,
          accentColor = Color(accentHex),
          initialDesktopMode = initialDesktopMode,
          onWebViewCreated = { webViewRef = it },
          onClose = { finishAndRemoveTask() },
        )
      }
    }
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

  override fun onDestroy() {
    webViewRef?.apply {
      stopLoading()
      destroy()
    }
    webViewRef = null
    super.onDestroy()
  }

  companion object {
    const val EXTRA_CLONE_ID = "extra_clone_id"
    const val EXTRA_DISPLAY_NAME = "extra_display_name"
    const val EXTRA_TARGET_URL = "extra_target_url"
    const val EXTRA_PROFILE_ID = "extra_profile_id"
    const val EXTRA_ACCENT_COLOR = "extra_accent_color"
    const val EXTRA_DESKTOP_MODE = "extra_desktop_mode"
  }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun SandboxContainerScreen(
  cloneName: String,
  initialUrl: String,
  profileId: String,
  accentColor: Color,
  initialDesktopMode: Boolean,
  onWebViewCreated: (WebView) -> Unit,
  onClose: () -> Unit,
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
      onClose()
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
      tonalElevation = 4.dp,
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
            Row(verticalAlignment = Alignment.CenterVertically) {
              Text(
                text = cloneName,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Spacer(modifier = Modifier.width(6.dp))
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
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
              if (currentUrl.startsWith("https://")) {
                Icon(
                  imageVector = Icons.Default.Lock,
                  contentDescription = "Secure HTTPS",
                  tint = MaterialTheme.colorScheme.tertiary,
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
              webViewInstance?.let { wv ->
                applyUserAgent(wv.settings, next)
                wv.reload()
              }
            },
            modifier = Modifier.testTag("sandbox_desktop_toggle"),
          ) {
            Icon(
              imageVector = if (desktopMode) Icons.Default.Computer else Icons.Default.PhoneAndroid,
              contentDescription = "Toggle Desktop Mode",
            )
          }
          IconButton(
            onClick = {
              webViewInstance?.clearCache(true)
              if (multiProfileAttached) {
                WebSandboxManager.deleteSandboxProfile(profileId)
                webViewInstance?.let { WebSandboxManager.attachProfile(it, profileId) }
              } else {
                CookieManager.getInstance().removeAllCookies(null)
              }
              webViewInstance?.loadUrl(initialUrl)
            },
            modifier = Modifier.testTag("sandbox_reset_button"),
          ) {
            Icon(
              imageVector = Icons.Default.DeleteSweep,
              contentDescription = "Clear sandbox data",
            )
          }
          IconButton(
            onClick = onClose,
            modifier = Modifier.testTag("sandbox_close_button"),
          ) {
            Icon(
              imageVector = Icons.Default.Close,
              contentDescription = "Close clone window",
            )
          }
        }
        if (loadProgress in 1..99) {
          LinearProgressIndicator(
            progress = { loadProgress / 100f },
            modifier = Modifier.fillMaxWidth().height(2.dp),
            color = accentColor,
          )
        }
      }
    }

    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
      AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { ctx ->
          WebView(ctx).apply {
            layoutParams =
              ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
              )
            multiProfileAttached = WebSandboxManager.attachProfile(this, profileId)
            settings.apply {
              javaScriptEnabled = true
              domStorageEnabled = true
              databaseEnabled = true
              useWideViewPort = true
              loadWithOverviewMode = true
              setSupportZoom(true)
              builtInZoomControls = true
              displayZoomControls = false
              applyUserAgent(this, desktopMode)
            }
            CookieManager.getInstance().setAcceptCookie(true)
            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
            setDownloadListener { _, _, _, mimeType, _ ->
              sandboxNotice =
                if (mimeType.contains("package-archive")) {
                  "Load .apk files via Apps -> Load APK to unpack & run"
                } else {
                  "Direct file download blocked inside isolated sandbox"
                }
            }

            webChromeClient =
              object : WebChromeClient() {
                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                  loadProgress = newProgress
                }

                override fun onReceivedTitle(view: WebView?, title: String?) {
                  if (!title.isNullOrBlank()) pageTitle = title
                }
              }

            val assetLoader =
              WebViewAssetLoader.Builder()
                .addPathHandler(
                  "/web_bundles/",
                  WebViewAssetLoader.InternalStoragePathHandler(
                    ctx,
                    File(ctx.filesDir, "web_bundles"),
                  ),
                )
                .build()

            webViewClient =
              object : WebViewClient() {
                override fun shouldInterceptRequest(
                  view: WebView?,
                  request: WebResourceRequest?,
                ): WebResourceResponse? {
                  val url = request?.url ?: return null
                  return assetLoader.shouldInterceptRequest(url)
                }

                override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                  if (!url.isNullOrBlank()) currentUrl = url
                  canGoBack = view?.canGoBack() == true
                  canGoForward = view?.canGoForward() == true
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                  if (!url.isNullOrBlank()) currentUrl = url
                  canGoBack = view?.canGoBack() == true
                  canGoForward = view?.canGoForward() == true
                }

                override fun shouldOverrideUrlLoading(
                  view: WebView?,
                  request: WebResourceRequest?,
                ): Boolean {
                  val scheme = request?.url?.scheme?.lowercase()
                  return scheme != "http" && scheme != "https"
                }
              }

            loadUrl(initialUrl)
            webViewInstance = this
            onWebViewCreated(this)
          }
        },
      )
    }

    Surface(
      color = MaterialTheme.colorScheme.surface,
      tonalElevation = 4.dp,
      modifier = Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.navigationBars),
    ) {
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

private fun applyUserAgent(settings: WebSettings, desktopMode: Boolean) {
  settings.userAgentString =
    if (desktopMode) {
      "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
    } else {
      null
    }
}
