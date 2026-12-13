package com.example.ui.screens

import android.graphics.drawable.Drawable
import android.text.format.DateUtils
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.StopCircle
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.WorkOutline
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.CloneEngineMode
import com.example.data.local.CloneEntity
import com.example.data.local.WorkspaceTag
import com.example.sandbox.ActiveSandboxRegistry
import com.example.sandbox.ActiveSandboxSession
import com.example.ui.components.AppIconImage
import com.example.ui.viewmodel.TwinSpaceUiState

@Composable
fun ClonesWorkspaceScreen(
  uiState: TwinSpaceUiState,
  loadAppIcon: (String) -> Drawable?,
  onSelectTagFilter: (WorkspaceTag?) -> Unit,
  onLaunchClone: (CloneEntity) -> Unit,
  onEditClone: (CloneEntity) -> Unit,
  onResetSandbox: (CloneEntity) -> Unit,
  onDeleteClone: (CloneEntity) -> Unit,
  onResumeActiveSession: (ActiveSandboxSession) -> Unit,
  onStopActiveSession: (String) -> Unit,
  onStopAllSessions: () -> Unit,
  onBrowseAppsClick: () -> Unit,
  onImportApkClick: () -> Unit,
  onCreateCustomWebClone: () -> Unit,
  onOpenProfilesTab: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Box(
    modifier = modifier.fillMaxSize(),
    contentAlignment = Alignment.TopCenter,
  ) {
    LazyColumn(
      modifier = Modifier.fillMaxSize().widthIn(max = 720.dp),
      contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      item {
        WorkspaceStatusBanner(
          totalClones = uiState.clones.size,
          osProfileCount = uiState.deviceProfiles.size,
          activeBackgroundCount = uiState.activeSessions.size,
          multiProfileWebSupported = uiState.multiProfileWebSupported,
          onOpenProfilesTab = onOpenProfilesTab,
        )
      }

      if (uiState.activeSessions.isNotEmpty()) {
        item {
          ActiveBackgroundSessionsCard(
            sessions = uiState.activeSessions,
            onResumeSession = onResumeActiveSession,
            onStopSession = onStopActiveSession,
            onStopAll = onStopAllSessions,
          )
        }
      }

      if (uiState.clones.isNotEmpty()) {
        item {
          LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
              FilterChip(
                selected = uiState.selectedTagFilter == null,
                onClick = { onSelectTagFilter(null) },
                label = { Text("All (${uiState.clones.size})") },
                modifier = Modifier.testTag("filter_chip_all"),
              )
            }
            items(WorkspaceTag.entries) { tag ->
              val count = uiState.clones.count { it.tagEnum == tag }
              FilterChip(
                selected = uiState.selectedTagFilter == tag,
                onClick = { onSelectTagFilter(tag) },
                label = { Text("${tag.label} ($count)") },
                modifier = Modifier.testTag("filter_chip_${tag.name.lowercase()}"),
              )
            }
          }
        }
      }

      if (uiState.filteredClones.isEmpty()) {
        item {
          AnimatedVisibility(
            visible = true,
            enter = fadeIn() + slideInVertically { it / 8 },
          ) {
            EmptyWorkspaceCard(
              hasAnyClones = uiState.clones.isNotEmpty(),
              onBrowseAppsClick = onBrowseAppsClick,
              onImportApkClick = onImportApkClick,
              onCreateCustomWebClone = onCreateCustomWebClone,
            )
          }
        }
      } else {
        items(uiState.filteredClones, key = { it.id }) { clone ->
          val icon =
            remember(clone.sourcePackageName) {
              if (clone.sourcePackageName.isNotBlank()) loadAppIcon(clone.sourcePackageName)
              else null
            }
          val isBackgroundLive =
            uiState.activeSessions.any {
              it.sessionKey == ActiveSandboxRegistry.sessionKeyForClone(clone.id)
            }
          CloneInstanceCard(
            clone = clone,
            appIcon = icon,
            isBackgroundLive = isBackgroundLive,
            onRun = { onLaunchClone(clone) },
            onEdit = { onEditClone(clone) },
            onReset = { onResetSandbox(clone) },
            onDelete = { onDeleteClone(clone) },
          )
        }
      }

      item { Spacer(modifier = Modifier.height(72.dp)) }
    }
  }
}

@Composable
private fun WorkspaceStatusBanner(
  totalClones: Int,
  osProfileCount: Int,
  activeBackgroundCount: Int,
  multiProfileWebSupported: Boolean,
  onOpenProfilesTab: () -> Unit,
) {
  Card(
    shape = RoundedCornerShape(22.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    modifier =
      Modifier.fillMaxWidth()
        .border(
          width = 1.dp,
          color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
          shape = RoundedCornerShape(22.dp),
        ),
  ) {
    Box(modifier = Modifier.fillMaxWidth()) {
      Image(
        painter = painterResource(id = R.drawable.img_sandbox_hero_1797180505538),
        contentDescription = "Zerocrypt Cloud Twin sandbox architecture banner",
        contentScale = ContentScale.Crop,
        alpha = 0.28f,
        modifier = Modifier.matchParentSize(),
      )
      Box(
        modifier =
          Modifier.matchParentSize()
            .background(
              Brush.horizontalGradient(
                colors =
                  listOf(
                    MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                    MaterialTheme.colorScheme.surface.copy(alpha = 0.70f),
                  )
              )
            )
      )
      Column(
        modifier = Modifier.fillMaxWidth().padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "Zerocrypt Cloud Twin",
              style = MaterialTheme.typography.headlineSmall,
              fontWeight = FontWeight.Bold,
            )
            Text(
              text = "Persistent multi-account clones & background sandboxes",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.16f),
            modifier = Modifier.clickable(onClick = onOpenProfilesTab),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Box(
                modifier =
                  Modifier.size(8.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.tertiary)
              )
              Text(
                text =
                  when {
                    activeBackgroundCount > 0 -> "$activeBackgroundCount BG LIVE"
                    multiProfileWebSupported -> "ISOLATION READY"
                    else -> "SANDBOX ACTIVE"
                  },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.tertiary,
              )
            }
          }
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          MetricPill(
            label = "CLONES",
            value = totalClones.toString(),
            modifier = Modifier.weight(1f),
          )
          MetricPill(
            label = "BG ACTIVE",
            value = activeBackgroundCount.toString(),
            modifier = Modifier.weight(1f),
          )
          MetricPill(
            label = "OS PROFILES",
            value = osProfileCount.toString(),
            modifier = Modifier.weight(1f),
          )
        }
      }
    }
  }
}

@Composable
private fun ActiveBackgroundSessionsCard(
  sessions: List<ActiveSandboxSession>,
  onResumeSession: (ActiveSandboxSession) -> Unit,
  onStopSession: (String) -> Unit,
  onStopAll: () -> Unit,
) {
  Card(
    shape = RoundedCornerShape(18.dp),
    colors =
      CardDefaults.cardColors(
        containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.25f)
      ),
    modifier =
      Modifier.fillMaxWidth()
        .border(
          width = 1.dp,
          color = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.45f),
          shape = RoundedCornerShape(18.dp),
        )
        .testTag("active_background_sessions_card"),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Box(
            modifier =
              Modifier.size(9.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.tertiary)
          )
          Text(
            text = "Working in Background (${sessions.size})",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.tertiary,
          )
        }
        TextButton(onClick = onStopAll, modifier = Modifier.testTag("stop_all_bg_button")) {
          Icon(
            imageVector = Icons.Default.StopCircle,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
          )
          Spacer(modifier = Modifier.width(4.dp))
          Text("Stop All")
        }
      }

      sessions.forEach { session ->
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = MaterialTheme.colorScheme.surface,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = session.displayName,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Text(
                text =
                  if (session.isWebSession) session.currentUrl.ifBlank { "Live Sandbox" }
                  else session.packageName,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
            FilledTonalButton(
              onClick = { onResumeSession(session) },
              modifier = Modifier.height(48.dp).testTag("resume_bg_${session.sessionKey}"),
            ) {
              Text("Resume")
            }
            IconButton(
              onClick = { onStopSession(session.sessionKey) },
              modifier = Modifier.testTag("stop_bg_${session.sessionKey}"),
            ) {
              Icon(
                imageVector = Icons.Default.Close,
                contentDescription = "Stop ${session.displayName}",
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun MetricPill(label: String, value: String, modifier: Modifier = Modifier) {
  Surface(
    shape = RoundedCornerShape(12.dp),
    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
    modifier = modifier,
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
      verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Text(
        text = value,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
      )
    }
  }
}

@Composable
private fun EmptyWorkspaceCard(
  hasAnyClones: Boolean,
  onBrowseAppsClick: () -> Unit,
  onImportApkClick: () -> Unit,
  onCreateCustomWebClone: () -> Unit,
) {
  Card(
    shape = RoundedCornerShape(22.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    modifier =
      Modifier.fillMaxWidth()
        .border(
          width = 1.dp,
          color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
          shape = RoundedCornerShape(22.dp),
        ),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(20.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Image(
        painter = painterResource(id = R.drawable.img_sandbox_hero_1797180505538),
        contentDescription = "Create your first cloned app workspace",
        contentScale = ContentScale.Crop,
        modifier =
          Modifier.fillMaxWidth().height(148.dp).clip(RoundedCornerShape(16.dp)),
      )
      Text(
        text = if (hasAnyClones) "No clones in this workspace" else "Clone or Unload an App",
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold,
      )
      Text(
        text =
          if (hasAnyClones) {
            "Switch filter tags or add a new app clone to this workspace."
          } else {
            "Clone an installed app, load an .apk file to unpack & install it, or spin up an isolated web sandbox."
          },
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Button(
          onClick = onBrowseAppsClick,
          modifier = Modifier.weight(1f).height(48.dp).testTag("empty_browse_apps_button"),
        ) {
          Icon(
            imageVector = Icons.Default.Apps,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text("Browse Apps")
        }
        OutlinedButton(
          onClick = onImportApkClick,
          modifier = Modifier.weight(1f).height(48.dp).testTag("empty_import_apk_button"),
        ) {
          Icon(
            imageVector = Icons.Default.UploadFile,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text("Load APK")
        }
      }
      OutlinedButton(
        onClick = onCreateCustomWebClone,
        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("empty_new_web_clone_button"),
      ) {
        Icon(
          imageVector = Icons.Default.Add,
          contentDescription = null,
          modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text("New Isolated Web Sandbox")
      }
    }
  }
}

@Composable
private fun CloneInstanceCard(
  clone: CloneEntity,
  appIcon: Drawable?,
  isBackgroundLive: Boolean,
  onRun: () -> Unit,
  onEdit: () -> Unit,
  onReset: () -> Unit,
  onDelete: () -> Unit,
) {
  var menuExpanded by remember { mutableStateOf(false) }
  val accentColor = Color(clone.badgeColorHex)
  val modeIcon =
    when (clone.modeEnum) {
      CloneEngineMode.WEB_SANDBOX -> Icons.Default.Language
      CloneEngineMode.WORK_PROFILE -> Icons.Default.WorkOutline
      CloneEngineMode.MULTI_TASK -> Icons.Default.OpenInNew
    }
  val lastRunText =
    if (clone.lastLaunchedAt > 0L) {
      DateUtils.getRelativeTimeSpanString(
          clone.lastLaunchedAt,
          System.currentTimeMillis(),
          DateUtils.MINUTE_IN_MILLIS,
        )
        .toString()
    } else {
      "Never run"
    }

  Card(
    shape = RoundedCornerShape(18.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    modifier =
      Modifier.fillMaxWidth()
        .border(
          width = 1.dp,
          color = accentColor.copy(alpha = 0.28f),
          shape = RoundedCornerShape(18.dp),
        )
        .testTag("clone_card_${clone.id}"),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        AppIconImage(
          drawable = appIcon,
          fallbackLabel = clone.displayName,
          accentColor = accentColor,
          size = 52.dp,
          showCloneBadge = true,
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Text(
              text = clone.displayName,
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.SemiBold,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f, fill = false),
            )
            if (clone.isPinLocked) {
              Icon(
                imageVector = Icons.Default.Lock,
                contentDescription = "PIN protected",
                tint = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.size(15.dp),
              )
            }
          }
          Text(
            text =
              when {
                clone.modeEnum == CloneEngineMode.WEB_SANDBOX && clone.webUrl.isNotBlank() ->
                  clone.webUrl
                clone.sourcePackageName.isNotBlank() -> clone.sourcePackageName
                else -> clone.sandboxProfileId
              },
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Surface(
              shape = RoundedCornerShape(8.dp),
              color = accentColor.copy(alpha = 0.14f),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
              ) {
                Icon(
                  imageVector = modeIcon,
                  contentDescription = null,
                  tint = accentColor,
                  modifier = Modifier.size(12.dp),
                )
                Text(
                  text = clone.modeEnum.label,
                  style = MaterialTheme.typography.labelSmall,
                  color = accentColor,
                )
              }
            }
            if (isBackgroundLive) {
              Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.16f),
              ) {
                Text(
                  text = "BG LIVE",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.tertiary,
                  modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                )
              }
            } else {
              Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
              ) {
                Text(
                  text = clone.tagEnum.label,
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                )
              }
            }
          }
        }
        Box {
          IconButton(
            onClick = { menuExpanded = true },
            modifier = Modifier.testTag("clone_menu_${clone.id}"),
          ) {
            Icon(
              imageVector = Icons.Default.MoreVert,
              contentDescription = "Clone options for ${clone.displayName}",
            )
          }
          DropdownMenu(
            expanded = menuExpanded,
            onDismissRequest = { menuExpanded = false },
          ) {
            DropdownMenuItem(
              text = { Text("Configure") },
              leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null) },
              onClick = {
                menuExpanded = false
                onEdit()
              },
            )
            if (clone.modeEnum == CloneEngineMode.WEB_SANDBOX) {
              DropdownMenuItem(
                text = { Text("Clear Sandbox Data") },
                leadingIcon = { Icon(Icons.Default.DeleteSweep, contentDescription = null) },
                onClick = {
                  menuExpanded = false
                  onReset()
                },
              )
            }
            DropdownMenuItem(
              text = { Text("Delete Clone", color = MaterialTheme.colorScheme.error) },
              leadingIcon = {
                Icon(
                  Icons.Default.DeleteOutline,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.error,
                )
              },
              onClick = {
                menuExpanded = false
                onDelete()
              },
            )
          }
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "${clone.launchCount} launches • $lastRunText",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FilledTonalButton(
          onClick = onRun,
          modifier = Modifier.height(48.dp).testTag("run_clone_${clone.id}"),
        ) {
          Icon(
            imageVector = Icons.Default.PlayArrow,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(if (isBackgroundLive) "Resume" else "Run")
        }
      }
    }
  }
}
