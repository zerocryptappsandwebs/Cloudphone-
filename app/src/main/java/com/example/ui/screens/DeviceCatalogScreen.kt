package com.example.ui.screens

import android.graphics.drawable.Drawable
import android.text.format.Formatter
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.InstallMobile
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.device.InstalledApp
import com.example.data.device.WebAppCatalog
import com.example.data.device.WebAppPreset
import com.example.data.local.ImportedApkEntity
import com.example.ui.components.AppIconImage
import com.example.ui.viewmodel.TwinSpaceUiState

@Composable
fun DeviceCatalogScreen(
  uiState: TwinSpaceUiState,
  loadApkIcon: (String) -> Drawable?,
  isPackageInstalled: (String) -> Boolean,
  onSearchQueryChange: (String) -> Unit,
  onToggleSystemApps: (Boolean) -> Unit,
  onRefreshApps: () -> Unit,
  onImportApkClick: () -> Unit,
  onInspectApk: (ImportedApkEntity) -> Unit,
  onRunOrInstallApk: (ImportedApkEntity) -> Unit,
  onUnpackInstalledApp: (InstalledApp) -> Unit,
  onCloneInstalledApp: (InstalledApp) -> Unit,
  onCloneWebPreset: (WebAppPreset) -> Unit,
  onCreateCustomWebClone: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    LazyColumn(
      modifier = Modifier.fillMaxSize().widthIn(max = 720.dp),
      contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      item {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "App Catalog",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
              )
              Text(
                text = "Unpack APK files, clone device apps, or launch web sandboxes",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            IconButton(
              onClick = onRefreshApps,
              modifier = Modifier.testTag("refresh_apps_button"),
            ) {
              Icon(imageVector = Icons.Default.Refresh, contentDescription = "Rescan installed apps")
            }
          }

          ApkImportBannerCard(
            isImporting = uiState.isImportingApk,
            importedCount = uiState.importedApks.size,
            onImportApkClick = onImportApkClick,
          )

          OutlinedTextField(
            value = uiState.appSearchQuery,
            onValueChange = onSearchQueryChange,
            placeholder = { Text("Search apps or package names...") },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            trailingIcon = {
              if (uiState.appSearchQuery.isNotEmpty()) {
                IconButton(onClick = { onSearchQueryChange("") }) {
                  Icon(Icons.Default.Clear, contentDescription = "Clear search")
                }
              }
            },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth().testTag("apps_search_input"),
          )
        }
      }

      if (uiState.importedApks.isNotEmpty()) {
        item {
          Text(
            text = "Unpacked APK Vault (${uiState.importedApks.size})",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
          )
        }
        items(uiState.importedApks, key = { "apk_${it.id}" }) { apk ->
          val apkIcon = remember(apk.filePath) { loadApkIcon(apk.filePath) }
          val installed =
            remember(apk.packageName, uiState.installedApps) {
              isPackageInstalled(apk.packageName)
            }
          ImportedApkRow(
            apk = apk,
            icon = apkIcon,
            isInstalled = installed,
            onInspect = { onInspectApk(apk) },
            onRunOrInstall = { onRunOrInstallApk(apk) },
          )
        }
      }

      item {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text(
            text = "Instant Isolated Web Sandboxes",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
          )
          LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
              CustomWebPresetCard(onClick = onCreateCustomWebClone)
            }
            items(WebAppCatalog.presets, key = { it.id }) { preset ->
              WebPresetCard(preset = preset, onClick = { onCloneWebPreset(preset) })
            }
          }
        }
      }

      item {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = "Installed on Device (${uiState.filteredInstalledApps.size})",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
          )
          FilterChip(
            selected = uiState.showSystemApps,
            onClick = { onToggleSystemApps(!uiState.showSystemApps) },
            label = { Text("System Apps") },
            modifier = Modifier.testTag("toggle_system_apps_chip"),
          )
        }
      }

      if (uiState.isScanningApps) {
        item {
          Box(
            modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp),
            contentAlignment = Alignment.Center,
          ) {
            CircularProgressIndicator()
          }
        }
      } else if (uiState.filteredInstalledApps.isEmpty()) {
        item {
          Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier.padding(20.dp),
              verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Text(
                text = "No matching installed apps",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
              )
              Text(
                text =
                  "Try clearing your search, importing an .apk file above, or launching an isolated Web Sandbox.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      } else {
        items(uiState.filteredInstalledApps, key = { it.packageName }) { app ->
          InstalledAppRow(
            app = app,
            cloneCount = uiState.clones.count { it.sourcePackageName == app.packageName },
            onUnpackClick = { onUnpackInstalledApp(app) },
            onCloneClick = { onCloneInstalledApp(app) },
          )
        }
      }

      item { Spacer(modifier = Modifier.height(72.dp)) }
    }
  }
}

@Composable
private fun ApkImportBannerCard(
  isImporting: Boolean,
  importedCount: Int,
  onImportApkClick: () -> Unit,
) {
  Card(
    shape = RoundedCornerShape(18.dp),
    colors =
      CardDefaults.cardColors(
        containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)
      ),
    modifier =
      Modifier.fillMaxWidth()
        .border(
          width = 1.dp,
          color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.5f),
          shape = RoundedCornerShape(18.dp),
        )
        .clickable(enabled = !isImporting, onClick = onImportApkClick)
        .testTag("import_apk_banner"),
  ) {
    Column(modifier = Modifier.fillMaxWidth().padding(14.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.2f),
          modifier = Modifier.size(44.dp),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = Icons.Default.UploadFile,
              contentDescription = "Unload APK file",
              tint = MaterialTheme.colorScheme.secondary,
            )
          }
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Text(
            text = "Unload & Install APK File",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
          )
          Text(
            text =
              if (importedCount > 0) {
                "$importedCount unpacked APK(s) staged • Tap to load another .apk"
              } else {
                "Pick any .apk to unpack metadata, run web bundles, or install as a working app"
              },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        Button(
          onClick = onImportApkClick,
          enabled = !isImporting,
          modifier = Modifier.height(48.dp).testTag("import_apk_button"),
        ) {
          Text(if (isImporting) "Unpacking…" else "Load APK")
        }
      }
      if (isImporting) {
        Spacer(modifier = Modifier.height(10.dp))
        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
      }
    }
  }
}

@Composable
private fun ImportedApkRow(
  apk: ImportedApkEntity,
  icon: Drawable?,
  isInstalled: Boolean,
  onInspect: () -> Unit,
  onRunOrInstall: () -> Unit,
) {
  val context = LocalContext.current
  val sizeLabel = remember(apk.fileSizeBytes) { Formatter.formatFileSize(context, apk.fileSizeBytes) }

  Card(
    shape = RoundedCornerShape(16.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    modifier =
      Modifier.fillMaxWidth()
        .border(
          width = 1.dp,
          color =
            if (isInstalled) MaterialTheme.colorScheme.tertiary.copy(alpha = 0.45f)
            else MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f),
          shape = RoundedCornerShape(16.dp),
        )
        .clickable(onClick = onInspect)
        .testTag("imported_apk_card_${apk.id}"),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(12.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      AppIconImage(
        drawable = icon,
        fallbackLabel = apk.appName,
        accentColor =
          if (isInstalled) MaterialTheme.colorScheme.tertiary
          else MaterialTheme.colorScheme.secondary,
        size = 48.dp,
      )
      Spacer(modifier = Modifier.width(12.dp))
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = apk.appName,
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.SemiBold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = apk.packageName,
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text =
            buildString {
              append("v${apk.versionName} • $sizeLabel")
              when {
                isInstalled -> append(" • Installed")
                apk.hasBundledWebApp -> append(" • Web Bundle")
                else -> append(" • ${apk.dexCount} DEX")
              }
            },
          style = MaterialTheme.typography.bodySmall,
          color =
            if (isInstalled) MaterialTheme.colorScheme.tertiary
            else MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
        )
      }
      Spacer(modifier = Modifier.width(8.dp))
      FilledTonalButton(
        onClick = onRunOrInstall,
        modifier = Modifier.height(48.dp).testTag("apk_action_button_${apk.id}"),
      ) {
        Icon(
          imageVector =
            if (isInstalled || apk.hasBundledWebApp) Icons.Default.PlayArrow
            else Icons.Default.InstallMobile,
          contentDescription = null,
          modifier = Modifier.size(16.dp),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
          when {
            isInstalled -> "Run"
            apk.hasBundledWebApp -> "Run"
            else -> "Install"
          }
        )
      }
    }
  }
}

@Composable
private fun CustomWebPresetCard(onClick: () -> Unit) {
  Surface(
    shape = RoundedCornerShape(16.dp),
    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
    modifier =
      Modifier.width(144.dp)
        .clip(RoundedCornerShape(16.dp))
        .border(
          width = 1.dp,
          color = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f),
          shape = RoundedCornerShape(16.dp),
        )
        .clickable(onClick = onClick)
        .testTag("preset_custom_url_card"),
  ) {
    Column(
      modifier = Modifier.padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f),
        modifier = Modifier.size(38.dp),
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(
            imageVector = Icons.Default.Add,
            contentDescription = "Add custom web app clone",
            tint = MaterialTheme.colorScheme.primary,
          )
        }
      }
      Text(
        text = "Custom URL",
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
      )
      Text(
        text = "Any Web App",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.primary,
      )
    }
  }
}

@Composable
private fun WebPresetCard(preset: WebAppPreset, onClick: () -> Unit) {
  val accent = Color(preset.accentColorHex)
  Surface(
    shape = RoundedCornerShape(16.dp),
    color = MaterialTheme.colorScheme.surface,
    modifier =
      Modifier.width(148.dp)
        .clip(RoundedCornerShape(16.dp))
        .border(
          width = 1.dp,
          color = accent.copy(alpha = 0.35f),
          shape = RoundedCornerShape(16.dp),
        )
        .clickable(onClick = onClick)
        .testTag("preset_card_${preset.id}"),
  ) {
    Column(
      modifier = Modifier.padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      AppIconImage(
        drawable = null,
        fallbackLabel = preset.name,
        accentColor = accent,
        size = 38.dp,
      )
      Text(
        text = preset.name,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        Icon(
          imageVector = Icons.Default.Language,
          contentDescription = null,
          tint = accent,
          modifier = Modifier.size(12.dp),
        )
        Text(
          text = preset.category,
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
  }
}

@Composable
private fun InstalledAppRow(
  app: InstalledApp,
  cloneCount: Int,
  onUnpackClick: () -> Unit,
  onCloneClick: () -> Unit,
) {
  Card(
    shape = RoundedCornerShape(16.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    modifier =
      Modifier.fillMaxWidth()
        .border(
          width = 1.dp,
          color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f),
          shape = RoundedCornerShape(16.dp),
        )
        .testTag("installed_app_${app.packageName}"),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(12.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      AppIconImage(
        drawable = app.icon,
        fallbackLabel = app.appName,
        accentColor = MaterialTheme.colorScheme.primary,
        size = 46.dp,
      )
      Spacer(modifier = Modifier.width(12.dp))
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Text(
            text = app.appName,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
          )
          if (cloneCount > 0) {
            Surface(
              shape = RoundedCornerShape(6.dp),
              color = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.16f),
            ) {
              Text(
                text = "${cloneCount}×",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.tertiary,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
              )
            }
          }
        }
        Text(
          text = app.packageName,
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text =
            buildString {
              append("v${app.versionName}")
              if (app.suggestedWebUrl != null) append(" • In-App Sandbox Ready")
              else if (app.isSystemApp) append(" • System")
            },
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
        )
      }
      if (!app.sourceApkPath.isNullOrBlank()) {
        IconButton(
          onClick = onUnpackClick,
          modifier = Modifier.testTag("unpack_app_button_${app.packageName}"),
        ) {
          Icon(
            imageVector = Icons.Default.FolderZip,
            contentDescription = "Unpack APK of ${app.appName}",
            tint = MaterialTheme.colorScheme.secondary,
          )
        }
      }
      Spacer(modifier = Modifier.width(4.dp))
      FilledTonalButton(
        onClick = onCloneClick,
        modifier = Modifier.height(48.dp).testTag("clone_app_button_${app.packageName}"),
      ) {
        Icon(
          imageVector = Icons.Default.ContentCopy,
          contentDescription = null,
          modifier = Modifier.size(16.dp),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text("Clone")
      }
    }
  }
}
