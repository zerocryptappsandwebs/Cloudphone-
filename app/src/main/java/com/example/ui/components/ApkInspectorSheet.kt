package com.example.ui.components

import android.graphics.drawable.Drawable
import android.text.format.Formatter
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.InstallMobile
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.ImportedApkEntity

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ApkInspectorSheet(
  apk: ImportedApkEntity,
  apkIcon: Drawable?,
  isInstalled: Boolean,
  onDismiss: () -> Unit,
  onRunOrInstall: () -> Unit,
  onInstallSystemWide: () -> Unit,
  onAddToWorkspace: () -> Unit,
  onDeleteApk: () -> Unit,
) {
  val context = LocalContext.current
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  val formattedSize = remember(apk.fileSizeBytes) { Formatter.formatFileSize(context, apk.fileSizeBytes) }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = MaterialTheme.colorScheme.surface,
  ) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 20.dp)
          .padding(bottom = 24.dp)
          .navigationBarsPadding(),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        AppIconImage(
          drawable = apkIcon,
          fallbackLabel = apk.appName,
          accentColor = MaterialTheme.colorScheme.primary,
          size = 58.dp,
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Text(
            text = apk.appName,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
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
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Surface(
              shape = RoundedCornerShape(8.dp),
              color =
                if (isInstalled) MaterialTheme.colorScheme.tertiary.copy(alpha = 0.16f)
                else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
              ) {
                Icon(
                  imageVector =
                    if (isInstalled) Icons.Default.Verified
                    else if (apk.hasBundledWebApp) Icons.Default.Language
                    else Icons.Default.InstallMobile,
                  contentDescription = null,
                  tint =
                    if (isInstalled) MaterialTheme.colorScheme.tertiary
                    else MaterialTheme.colorScheme.primary,
                  modifier = Modifier.size(13.dp),
                )
                Text(
                  text =
                    when {
                      isInstalled -> "INSTALLED"
                      apk.hasBundledWebApp -> "WEB BUNDLE READY"
                      else -> "UNPACKED APK"
                    },
                  style = MaterialTheme.typography.labelSmall,
                  color =
                    if (isInstalled) MaterialTheme.colorScheme.tertiary
                    else MaterialTheme.colorScheme.primary,
                )
              }
            }
          }
        }
      }

      Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier =
          Modifier.fillMaxWidth()
            .border(
              1.dp,
              MaterialTheme.colorScheme.outline.copy(alpha = 0.3f),
              RoundedCornerShape(16.dp),
            ),
      ) {
        Column(
          modifier = Modifier.padding(14.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          InspectorMetaRow("Version", "v${apk.versionName} (${apk.versionCode})")
          InspectorMetaRow("Archive Size", formattedSize)
          InspectorMetaRow("SDK Compatibility", "API ${apk.minSdk} → ${apk.targetSdk}")
          InspectorMetaRow("DEX / Activities", "${apk.dexCount} DEX • ${apk.activitiesCount} Activities")
          InspectorMetaRow(
            "Native ABIs",
            apk.abisList.ifEmpty { listOf("Universal / Pure Dalvik") }.joinToString(", "),
          )
          InspectorMetaRow("SHA-256", "${apk.sha256.take(16)}…${apk.sha256.takeLast(12)}")
        }
      }

      if (apk.permissionsList.isNotEmpty()) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text(
            text = "Requested Permissions (${apk.permissionsList.size})",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
          )
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            apk.permissionsList.take(12).forEach { perm ->
              AssistChip(
                onClick = {},
                label = { Text(perm, style = MaterialTheme.typography.labelSmall) },
              )
            }
          }
        }
      }

      Button(
        onClick = {
          onRunOrInstall()
          onDismiss()
        },
        modifier = Modifier.fillMaxWidth().height(52.dp).testTag("apk_sheet_primary_action"),
      ) {
        Icon(
          imageVector =
            if (isInstalled || apk.hasBundledWebApp) Icons.Default.PlayArrow
            else Icons.Default.InstallMobile,
          contentDescription = null,
          modifier = Modifier.size(20.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
          text =
            when {
              isInstalled -> "Run Working App"
              apk.hasBundledWebApp -> "Run Bundled App in Sandbox"
              else -> "Install & Make Working"
            }
        )
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        FilledTonalButton(
          onClick = {
            onAddToWorkspace()
            onDismiss()
          },
          modifier = Modifier.weight(1f).height(48.dp).testTag("apk_sheet_add_clone"),
        ) {
          Icon(
            imageVector = Icons.Default.ContentCopy,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text("Add Clone")
        }

        if (!isInstalled && apk.hasBundledWebApp) {
          OutlinedButton(
            onClick = {
              onInstallSystemWide()
              onDismiss()
            },
            modifier = Modifier.weight(1f).height(48.dp).testTag("apk_sheet_install_system"),
          ) {
            Icon(
              imageVector = Icons.Default.InstallMobile,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text("Install OS")
          }
        }
      }

      TextButton(
        onClick = {
          onDeleteApk()
          onDismiss()
        },
        modifier = Modifier.align(Alignment.CenterHorizontally).testTag("apk_sheet_delete"),
      ) {
        Icon(
          imageVector = Icons.Default.DeleteOutline,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.error,
          modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text("Remove Unpacked APK", color = MaterialTheme.colorScheme.error)
      }
    }
  }
}

@Composable
private fun InspectorMetaRow(label: String, value: String) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Text(
      text = value,
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onSurface,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}
