package com.example

import android.content.Context
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.apk.ApkPackageInspector
import com.example.data.local.CloneEngineMode
import com.example.data.local.CloneEntity
import com.example.data.local.ImportedApkEntity
import com.example.data.local.TwinSpaceDatabase
import com.example.data.local.WorkspaceTag
import com.example.sandbox.WebSandboxManager
import java.io.File
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun `app name matches Zerocrypt Cloud Twin`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("Zerocrypt Cloud Twin", appName)
  }

  @Test
  fun `web sandbox url normalization and validation`() {
    assertEquals("https://discord.com/app", WebSandboxManager.normalizeUrl("discord.com/app"))
    assertEquals("https://github.com", WebSandboxManager.normalizeUrl("https://github.com"))
    assertTrue(WebSandboxManager.isValidWebUrl("https://discord.com/app"))
    assertFalse(WebSandboxManager.isValidWebUrl("javascript:alert(1)"))
    assertFalse(WebSandboxManager.isValidWebUrl(""))
  }

  @Test
  fun `local web bundle url prevents path traversal`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val bundlesDir = File(context.filesDir, "web_bundles/abc").apply { mkdirs() }
    val validEntry = File(bundlesDir, "index.html").apply { writeText("<html></html>") }
    val invalidOutside = File(context.filesDir, "secret.txt").apply { writeText("nope") }

    assertEquals(
      "https://appassets.androidplatform.net/web_bundles/abc/index.html",
      WebSandboxManager.buildLocalBundleUrl(context, validEntry.absolutePath),
    )
    assertEquals("", WebSandboxManager.buildLocalBundleUrl(context, invalidOutside.absolutePath))
  }

  @Test
  fun `apk inspector rejects non-apk file and stages valid fileprovider intent`() = runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val inspector = ApkPackageInspector(context)

    val badFile = File(context.cacheDir, "bad.txt").apply { writeText("not a zip apk") }
    val result = inspector.importAndUnpackApk(Uri.fromFile(badFile))
    assertTrue(result.isFailure)

    val stagedDir = File(context.filesDir, "imported_apks").apply { mkdirs() }
    val dummyApk = File(stagedDir, "sample.apk").apply { writeBytes(byteArrayOf(0x50, 0x4B, 0x03, 0x04)) }
    val intent = inspector.buildSystemInstallIntent(dummyApk.absolutePath)
    assertNotNull(intent)
    assertEquals("application/vnd.android.package-archive", intent?.type)
  }

  @Test
  fun `dropped html file unpacks into local web bundle url`() = runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val inspector = ApkPackageInspector(context)
    val htmlFile =
      File(context.cacheDir, "mini_app.html").apply {
        writeText("<!doctype html><html><head><title>Mini App</title></head><body>Hi</body></html>")
      }

    val imported = inspector.importDroppedOrPickedFile(Uri.fromFile(htmlFile)).getOrThrow()
    assertTrue(imported is com.example.data.apk.ImportedFileResult.LocalHtmlApp)
    val localApp = imported as com.example.data.apk.ImportedFileResult.LocalHtmlApp
    assertEquals("Mini App", localApp.title)
    assertTrue(
      WebSandboxManager.buildLocalBundleUrl(context, localApp.entryFilePath)
        .startsWith(WebSandboxManager.LOCAL_BUNDLE_PREFIX)
    )
  }

  @Test
  fun `apk install receiver forwards package installer status to bus`() = runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val receiver = com.example.data.apk.ApkInstallReceiver()
    val statusIntent =
      android.content.Intent().apply {
        putExtra(
          android.content.pm.PackageInstaller.EXTRA_STATUS,
          android.content.pm.PackageInstaller.STATUS_SUCCESS,
        )
      }

    var emitted: com.example.data.apk.ApkInstallEvent? = null
    val collector =
      launch(start = CoroutineStart.UNDISPATCHED) {
        emitted = com.example.data.apk.ApkInstallBus.events.first()
      }
    receiver.onReceive(context, statusIntent)
    collector.join()
    assertEquals(com.example.data.apk.ApkInstallEvent.Succeeded, emitted)
  }

  @Test
  fun `active sandbox registry retains sessions in background until stopped`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    com.example.sandbox.ActiveSandboxRegistry.stopAllSessions(context)
    com.example.sandbox.ActiveSandboxRegistry.registerNativeOrExternalSession(
      context = context,
      sessionKey = "clone_42",
      cloneId = 42L,
      displayName = "Signal • Work",
      packageName = "org.thoughtcrime.securesms",
    )
    assertTrue(com.example.sandbox.ActiveSandboxRegistry.isSessionActive("clone_42"))
    assertEquals(1, com.example.sandbox.ActiveSandboxRegistry.sessions.value.size)

    com.example.sandbox.ActiveSandboxRegistry.stopSession(context, "clone_42")
    assertFalse(com.example.sandbox.ActiveSandboxRegistry.isSessionActive("clone_42"))
    assertEquals(0, com.example.sandbox.ActiveSandboxRegistry.sessions.value.size)
  }

  @Test
  fun `room database persists clones and imported apks`() = runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val db =
      Room.inMemoryDatabaseBuilder(context, TwinSpaceDatabase::class.java)
        .allowMainThreadQueries()
        .build()
    try {
      val cloneDao = db.cloneDao()
      val cloneId =
        cloneDao.insertClone(
          CloneEntity(
            displayName = "Discord Work",
            sourcePackageName = "com.discord",
            engineMode = CloneEngineMode.WEB_SANDBOX.name,
            workspaceTag = WorkspaceTag.WORK.name,
            sandboxProfileId = "twin_test_1",
            webUrl = "https://discord.com/app",
          )
        )
      cloneDao.recordLaunch(cloneId, 123456L)
      val clones = cloneDao.observeAllClones().first()
      assertEquals(1, clones.size)
      assertEquals(1, clones.first().launchCount)

      val apkDao = db.importedApkDao()
      apkDao.insertImportedApk(
        ImportedApkEntity(
          appName = "Sample App",
          packageName = "com.sample.app",
          versionName = "2.1.0",
          versionCode = 21L,
          minSdk = 24,
          targetSdk = 35,
          filePath = "/tmp/sample.apk",
          fileSizeBytes = 2048L,
          sha256 = "abcd1234",
          dexCount = 2,
          abisCsv = "arm64-v8a",
          permissionsCsv = "INTERNET",
          activitiesCount = 3,
          bundledWebEntryPath = "",
        )
      )
      val apks = apkDao.observeImportedApks().first()
      assertEquals(1, apks.size)
      assertEquals("com.sample.app", apks.first().packageName)
    } finally {
      db.close()
    }
  }
}
