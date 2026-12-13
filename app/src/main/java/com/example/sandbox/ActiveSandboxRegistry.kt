package com.example.sandbox

import android.annotation.SuppressLint
import android.content.Context
import android.content.MutableContextWrapper
import android.graphics.Bitmap
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.webkit.WebViewAssetLoader
import com.example.data.local.CloneEntity
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class ActiveSandboxSession(
  val sessionKey: String,
  val cloneId: Long,
  val displayName: String,
  val targetUrl: String,
  val profileId: String,
  val accentColorHex: Long,
  val desktopMode: Boolean,
  val isWebSession: Boolean,
  val packageName: String = "",
  val startedAt: Long = System.currentTimeMillis(),
  val isWindowVisible: Boolean = true,
  val currentTitle: String = displayName,
  val currentUrl: String = targetUrl,
)

interface SandboxWebCallbacks {
  fun onProgressChanged(progress: Int)

  fun onPageMetadataChanged(title: String?, url: String?, canGoBack: Boolean, canGoForward: Boolean)

  fun onNotice(message: String)
}

@SuppressLint("StaticFieldLeak")
object ActiveSandboxRegistry {
  private class HeldWebContainer(
    val contextWrapper: MutableContextWrapper,
    val webView: WebView,
    var callbacks: SandboxWebCallbacks?,
  )

  private val heldWebContainers = ConcurrentHashMap<String, HeldWebContainer>()
  private val _sessions = MutableStateFlow<List<ActiveSandboxSession>>(emptyList())
  val sessions: StateFlow<List<ActiveSandboxSession>> = _sessions.asStateFlow()

  fun sessionKeyForClone(cloneId: Long): String = "clone_$cloneId"

  fun acquireOrCreateWebView(
    activityContext: Context,
    cloneId: Long,
    displayName: String,
    initialUrl: String,
    profileId: String,
    accentColorHex: Long,
    initialDesktopMode: Boolean,
    callbacks: SandboxWebCallbacks,
    onProfileAttached: (Boolean) -> Unit,
  ): WebView {
    val key = sessionKeyForClone(cloneId)
    val existing = heldWebContainers[key]
    if (existing != null) {
      existing.callbacks = callbacks
      existing.contextWrapper.baseContext = activityContext
      (existing.webView.parent as? ViewGroup)?.removeView(existing.webView)
      existing.webView.onResume()
      existing.webView.resumeTimers()
      val isMultiProfile = WebSandboxManager.isMultiProfileSupported()
      onProfileAttached(isMultiProfile)
      callbacks.onPageMetadataChanged(
        title = existing.webView.title,
        url = existing.webView.url,
        canGoBack = existing.webView.canGoBack(),
        canGoForward = existing.webView.canGoForward(),
      )
      upsertSession(
        ActiveSandboxSession(
          sessionKey = key,
          cloneId = cloneId,
          displayName = displayName,
          targetUrl = initialUrl,
          profileId = profileId,
          accentColorHex = accentColorHex,
          desktopMode = initialDesktopMode,
          isWebSession = true,
          isWindowVisible = true,
          currentTitle = existing.webView.title ?: displayName,
          currentUrl = existing.webView.url ?: initialUrl,
        )
      )
      CloneKeepAliveService.sync(activityContext)
      return existing.webView
    }

    val appCtx = activityContext.applicationContext
    val wrapper = MutableContextWrapper(activityContext)
    lateinit var holder: HeldWebContainer

    @SuppressLint("SetJavaScriptEnabled")
    val webView =
      WebView(wrapper).apply {
        layoutParams =
          ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT,
          )
        val attached = WebSandboxManager.attachProfile(this, profileId)
        onProfileAttached(attached)
        settings.apply {
          javaScriptEnabled = true
          domStorageEnabled = true
          databaseEnabled = true
          useWideViewPort = true
          loadWithOverviewMode = true
          setSupportZoom(true)
          builtInZoomControls = true
          displayZoomControls = false
          applySandboxUserAgent(this, initialDesktopMode)
        }
        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
        setDownloadListener { _, _, _, mimeType, _ ->
          holder.callbacks?.onNotice(
            if (mimeType.contains("package-archive")) {
              "Load .apk files via Apps -> Load APK to unpack & run"
            } else {
              "Direct file download blocked inside isolated sandbox"
            }
          )
        }

        webChromeClient =
          object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
              holder.callbacks?.onProgressChanged(newProgress)
            }

            override fun onReceivedTitle(view: WebView?, title: String?) {
              if (!title.isNullOrBlank()) {
                updateSessionMeta(key, title = title, url = view?.url)
              }
              holder.callbacks?.onPageMetadataChanged(
                title = title,
                url = view?.url,
                canGoBack = view?.canGoBack() == true,
                canGoForward = view?.canGoForward() == true,
              )
            }
          }

        val assetLoader =
          WebViewAssetLoader.Builder()
            .addPathHandler(
              "/web_bundles/",
              WebViewAssetLoader.InternalStoragePathHandler(
                appCtx,
                File(appCtx.filesDir, "web_bundles"),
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
              if (!url.isNullOrBlank()) {
                updateSessionMeta(key, title = view?.title, url = url)
              }
              holder.callbacks?.onPageMetadataChanged(
                title = view?.title,
                url = url,
                canGoBack = view?.canGoBack() == true,
                canGoForward = view?.canGoForward() == true,
              )
            }

            override fun onPageFinished(view: WebView?, url: String?) {
              if (!url.isNullOrBlank()) {
                updateSessionMeta(key, title = view?.title, url = url)
              }
              holder.callbacks?.onPageMetadataChanged(
                title = view?.title,
                url = url,
                canGoBack = view?.canGoBack() == true,
                canGoForward = view?.canGoForward() == true,
              )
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
      }

    holder = HeldWebContainer(contextWrapper = wrapper, webView = webView, callbacks = callbacks)
    heldWebContainers[key] = holder
    upsertSession(
      ActiveSandboxSession(
        sessionKey = key,
        cloneId = cloneId,
        displayName = displayName,
        targetUrl = initialUrl,
        profileId = profileId,
        accentColorHex = accentColorHex,
        desktopMode = initialDesktopMode,
        isWebSession = true,
        isWindowVisible = true,
      )
    )
    CloneKeepAliveService.sync(activityContext)
    return webView
  }

  fun detachActivityKeepAlive(context: Context, sessionKey: String) {
    val container = heldWebContainers[sessionKey]
    if (container != null) {
      container.callbacks = null
      (container.webView.parent as? ViewGroup)?.removeView(container.webView)
      container.contextWrapper.baseContext = context.applicationContext
      container.webView.onResume()
      container.webView.resumeTimers()
    }
    _sessions.update { list ->
      list.map { if (it.sessionKey == sessionKey) it.copy(isWindowVisible = false) else it }
    }
    CloneKeepAliveService.sync(context)
  }

  fun registerNativeOrExternalSession(
    context: Context,
    sessionKey: String,
    cloneId: Long,
    displayName: String,
    packageName: String,
    accentColorHex: Long = 0xFF38BDF8L,
  ) {
    upsertSession(
      ActiveSandboxSession(
        sessionKey = sessionKey,
        cloneId = cloneId,
        displayName = displayName,
        targetUrl = "",
        profileId = sessionKey,
        accentColorHex = accentColorHex,
        desktopMode = false,
        isWebSession = false,
        packageName = packageName,
        isWindowVisible = false,
      )
    )
    CloneKeepAliveService.sync(context)
  }

  fun resetWebViewStorage(cloneId: Long, profileId: String, initialUrl: String) {
    val key = sessionKeyForClone(cloneId)
    val webView = heldWebContainers[key]?.webView ?: return
    webView.clearCache(true)
    if (WebSandboxManager.isMultiProfileSupported()) {
      WebSandboxManager.deleteSandboxProfile(profileId)
      WebSandboxManager.attachProfile(webView, profileId)
    } else {
      CookieManager.getInstance().removeAllCookies(null)
    }
    webView.loadUrl(initialUrl)
  }

  fun setDesktopMode(cloneId: Long, desktopMode: Boolean) {
    val key = sessionKeyForClone(cloneId)
    val webView = heldWebContainers[key]?.webView ?: return
    applySandboxUserAgent(webView.settings, desktopMode)
    webView.reload()
    _sessions.update { list ->
      list.map { if (it.sessionKey == key) it.copy(desktopMode = desktopMode) else it }
    }
  }

  fun stopSession(context: Context, sessionKey: String) {
    val removed = heldWebContainers.remove(sessionKey)
    if (removed != null) {
      removed.callbacks = null
      (removed.webView.parent as? ViewGroup)?.removeView(removed.webView)
      removed.webView.stopLoading()
      removed.webView.destroy()
    }
    _sessions.update { list -> list.filterNot { it.sessionKey == sessionKey } }
    CloneKeepAliveService.sync(context)
  }

  fun stopAllSessions(context: Context) {
    val keys = heldWebContainers.keys.toList()
    keys.forEach { key ->
      val removed = heldWebContainers.remove(key)
      if (removed != null) {
        removed.callbacks = null
        (removed.webView.parent as? ViewGroup)?.removeView(removed.webView)
        removed.webView.stopLoading()
        removed.webView.destroy()
      }
    }
    _sessions.value = emptyList()
    CloneKeepAliveService.sync(context)
  }

  fun isSessionActive(sessionKey: String): Boolean =
    _sessions.value.any { it.sessionKey == sessionKey }

  fun toCloneEntity(session: ActiveSandboxSession): CloneEntity =
    CloneEntity(
      id = session.cloneId,
      displayName = session.displayName,
      sourcePackageName = session.packageName,
      sandboxProfileId = session.profileId,
      webUrl = session.targetUrl,
      badgeColorHex = session.accentColorHex,
      desktopUserAgent = session.desktopMode,
    )

  private fun upsertSession(session: ActiveSandboxSession) {
    _sessions.update { current ->
      val filtered = current.filterNot { it.sessionKey == session.sessionKey }
      listOf(session) + filtered
    }
  }

  private fun updateSessionMeta(sessionKey: String, title: String?, url: String?) {
    _sessions.update { current ->
      current.map { existing ->
        if (existing.sessionKey == sessionKey) {
          existing.copy(
            currentTitle = title?.takeIf { it.isNotBlank() } ?: existing.currentTitle,
            currentUrl = url?.takeIf { it.isNotBlank() } ?: existing.currentUrl,
          )
        } else {
          existing
        }
      }
    }
  }

  private fun applySandboxUserAgent(settings: WebSettings, desktopMode: Boolean) {
    settings.userAgentString =
      if (desktopMode) {
        "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
      } else {
        null
      }
  }
}
