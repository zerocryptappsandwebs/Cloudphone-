package com.example.sandbox

import android.content.Context
import android.content.Intent
import android.webkit.WebView
import androidx.core.net.toUri
import androidx.webkit.ProfileStore
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.example.data.local.CloneEntity
import java.io.File

object WebSandboxManager {
  const val LOCAL_BUNDLE_PREFIX = "https://appassets.androidplatform.net/web_bundles/"

  fun isMultiProfileSupported(): Boolean {
    return runCatching { WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE) }
      .getOrDefault(false)
  }

  fun getActiveSandboxProfiles(): List<String> {
    return runCatching {
        if (WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
          ProfileStore.getInstance().allProfileNames
        } else {
          emptyList()
        }
      }
      .getOrDefault(emptyList())
  }

  fun deleteSandboxProfile(profileId: String): Boolean {
    if (profileId.isBlank()) return false
    return runCatching {
        if (WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
          ProfileStore.getInstance().deleteProfile(profileId)
        } else {
          false
        }
      }
      .getOrDefault(false)
  }

  fun attachProfile(webView: WebView, profileId: String): Boolean {
    if (profileId.isBlank()) return false
    return runCatching {
        if (WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
          ProfileStore.getInstance().getOrCreateProfile(profileId)
          WebViewCompat.setProfile(webView, profileId)
          true
        } else {
          false
        }
      }
      .getOrDefault(false)
  }

  fun buildLocalBundleUrl(context: Context, entryFilePath: String): String {
    val bundlesRoot = File(context.filesDir, "web_bundles").canonicalPath + File.separator
    val entryCanonical = runCatching { File(entryFilePath).canonicalPath }.getOrNull() ?: return ""
    if (!entryCanonical.startsWith(bundlesRoot)) return ""
    val relative = entryCanonical.removePrefix(bundlesRoot).replace(File.separatorChar, '/')
    return "$LOCAL_BUNDLE_PREFIX$relative"
  }

  fun normalizeUrl(rawInput: String): String {
    val trimmed = rawInput.trim()
    if (trimmed.isEmpty()) return ""
    return if (trimmed.startsWith("http://", ignoreCase = true) ||
      trimmed.startsWith("https://", ignoreCase = true)
    ) {
      trimmed
    } else {
      "https://$trimmed"
    }
  }

  fun isValidWebUrl(url: String): Boolean {
    if (url.isBlank()) return false
    val uri = runCatching { url.toUri() }.getOrNull() ?: return false
    val scheme = uri.scheme?.lowercase()
    return (scheme == "http" || scheme == "https") && !uri.host.isNullOrBlank()
  }

  fun buildLaunchIntent(
    context: Context,
    clone: CloneEntity,
    keepAliveInBackground: Boolean = true,
  ): Intent {
    val normalized = normalizeUrl(clone.webUrl)
    return Intent(context, CloneSandboxActivity::class.java).apply {
      data = "twinspace://clone/${clone.id}".toUri()
      addFlags(
        Intent.FLAG_ACTIVITY_NEW_DOCUMENT or
          Intent.FLAG_ACTIVITY_MULTIPLE_TASK or
          Intent.FLAG_ACTIVITY_NEW_TASK or
          Intent.FLAG_ACTIVITY_RETAIN_IN_RECENTS
      )
      putExtra(CloneSandboxActivity.EXTRA_CLONE_ID, clone.id)
      putExtra(CloneSandboxActivity.EXTRA_DISPLAY_NAME, clone.displayName)
      putExtra(CloneSandboxActivity.EXTRA_TARGET_URL, normalized)
      putExtra(CloneSandboxActivity.EXTRA_PROFILE_ID, clone.sandboxProfileId)
      putExtra(CloneSandboxActivity.EXTRA_ACCENT_COLOR, clone.badgeColorHex)
      putExtra(CloneSandboxActivity.EXTRA_DESKTOP_MODE, clone.desktopUserAgent)
      putExtra(CloneSandboxActivity.EXTRA_KEEP_BACKGROUND_ALIVE, keepAliveInBackground)
    }
  }

  fun launchCloneWindow(
    context: Context,
    clone: CloneEntity,
    keepAliveInBackground: Boolean = true,
  ): Boolean {
    val normalized = normalizeUrl(clone.webUrl)
    if (!isValidWebUrl(normalized)) return false
    val intent = buildLaunchIntent(context, clone, keepAliveInBackground)
    return runCatching {
        context.startActivity(intent)
        true
      }
      .getOrDefault(false)
  }
}
