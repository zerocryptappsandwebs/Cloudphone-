package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DesktopWindows
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.WorkOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.device.InstalledApp
import com.example.data.device.WebAppPreset
import com.example.data.local.CloneEngineMode
import com.example.data.local.CloneEntity
import com.example.data.local.WorkspaceTag
import com.example.sandbox.WebSandboxManager
import com.example.ui.theme.CloneAccentPalette

sealed interface CloneSheetTarget {
  data class FromInstalledApp(val app: InstalledApp) : CloneSheetTarget

  data class FromWebPreset(val preset: WebAppPreset) : CloneSheetTarget

  data object CustomWebSandbox : CloneSheetTarget

  data class EditClone(val clone: CloneEntity) : CloneSheetTarget
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CreateCloneSheet(
  target: CloneSheetTarget,
  hasVaultPin: Boolean,
  hasSecondaryOsProfile: Boolean,
  onDismiss: () -> Unit,
  onSaveNewFromApp:
    (
      app: InstalledApp,
      displayName: String,
      engineMode: CloneEngineMode,
      tag: WorkspaceTag,
      webUrl: String,
      accentColorHex: Long,
      desktopMode: Boolean,
      isPinLocked: Boolean,
    ) -> Unit,
  onSaveNewFromPreset:
    (
      preset: WebAppPreset,
      displayName: String,
      tag: WorkspaceTag,
      desktopMode: Boolean,
      isPinLocked: Boolean,
    ) -> Unit,
  onSaveCustomWeb:
    (
      displayName: String,
      url: String,
      tag: WorkspaceTag,
      accentColorHex: Long,
      desktopMode: Boolean,
      isPinLocked: Boolean,
    ) -> Unit,
  onSaveEditedClone: (CloneEntity) -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

  val initialName =
    when (target) {
      is CloneSheetTarget.FromInstalledApp -> "${target.app.appName} • Work"
      is CloneSheetTarget.FromWebPreset -> "${target.preset.name} • Alt"
      CloneSheetTarget.CustomWebSandbox -> ""
      is CloneSheetTarget.EditClone -> target.clone.displayName
    }

  val initialMode =
    when (target) {
      is CloneSheetTarget.FromInstalledApp ->
        when {
          !target.app.suggestedWebUrl.isNullOrBlank() -> CloneEngineMode.WEB_SANDBOX
          hasSecondaryOsProfile -> CloneEngineMode.WORK_PROFILE
          else -> CloneEngineMode.WEB_SANDBOX
        }
      is CloneSheetTarget.FromWebPreset -> CloneEngineMode.WEB_SANDBOX
      CloneSheetTarget.CustomWebSandbox -> CloneEngineMode.WEB_SANDBOX
      is CloneSheetTarget.EditClone -> target.clone.modeEnum
    }

  val initialUrl =
    when (target) {
      is CloneSheetTarget.FromInstalledApp -> target.app.suggestedWebUrl ?: "https://"
      is CloneSheetTarget.FromWebPreset -> target.preset.url
      CloneSheetTarget.CustomWebSandbox -> "https://"
      is CloneSheetTarget.EditClone -> target.clone.webUrl
    }

  val initialTag =
    when (target) {
      is CloneSheetTarget.EditClone -> target.clone.tagEnum
      else -> WorkspaceTag.WORK
    }

  val initialColor =
    when (target) {
      is CloneSheetTarget.FromWebPreset -> target.preset.accentColorHex
      is CloneSheetTarget.EditClone -> target.clone.badgeColorHex
      else -> CloneAccentPalette.first()
    }

  val initialDesktop =
    when (target) {
      is CloneSheetTarget.FromWebPreset -> target.preset.defaultDesktopMode
      is CloneSheetTarget.EditClone -> target.clone.desktopUserAgent
      else -> false
    }

  val initialLocked =
    when (target) {
      is CloneSheetTarget.EditClone -> target.clone.isPinLocked
      else -> false
    }

  var displayName by remember(target) { mutableStateOf(initialName) }
  var selectedMode by remember(target) { mutableStateOf(initialMode) }
  var webUrl by remember(target) { mutableStateOf(initialUrl) }
  var selectedTag by remember(target) { mutableStateOf(initialTag) }
  var selectedColor by remember(target) { mutableLongStateOf(initialColor) }
  var desktopMode by remember(target) { mutableStateOf(initialDesktop) }
  var pinLocked by remember(target) { mutableStateOf(initialLocked) }

  val isWebOnlyTarget =
    target is CloneSheetTarget.FromWebPreset || target is CloneSheetTarget.CustomWebSandbox

  val normalizedUrl = WebSandboxManager.normalizeUrl(webUrl)
  val isUrlValid =
    selectedMode != CloneEngineMode.WEB_SANDBOX || WebSandboxManager.isValidWebUrl(normalizedUrl)
  val canSave = displayName.trim().isNotEmpty() && isUrlValid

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
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      Text(
        text =
          when (target) {
            is CloneSheetTarget.EditClone -> "Configure Clone"
            CloneSheetTarget.CustomWebSandbox -> "New Isolated Web Clone"
            is CloneSheetTarget.FromWebPreset -> "Clone ${target.preset.name}"
            is CloneSheetTarget.FromInstalledApp -> "Clone ${target.app.appName}"
          },
        style = MaterialTheme.typography.headlineSmall,
      )

      OutlinedTextField(
        value = displayName,
        onValueChange = { displayName = it },
        label = { Text("Clone Label") },
        placeholder = { Text("e.g., Instagram • Business") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag("clone_name_input"),
      )

      if (!isWebOnlyTarget) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text(
            text = "Execution Engine",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          CloneEngineMode.entries.forEach { mode ->
            val selected = selectedMode == mode
            val icon =
              when (mode) {
                CloneEngineMode.WEB_SANDBOX -> Icons.Default.Language
                CloneEngineMode.WORK_PROFILE -> Icons.Default.WorkOutline
                CloneEngineMode.MULTI_TASK -> Icons.Default.OpenInNew
              }
            val badgeNote =
              when (mode) {
                CloneEngineMode.WORK_PROFILE ->
                  if (hasSecondaryOsProfile) "Native OS Isolation" else "Setup in Profiles"
                CloneEngineMode.WEB_SANDBOX -> "Runs Inside TwinSpace"
                CloneEngineMode.MULTI_TASK -> "Opens Official App"
              }
            Surface(
              shape = RoundedCornerShape(14.dp),
              color =
                if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                else MaterialTheme.colorScheme.surfaceVariant,
              modifier =
                Modifier.fillMaxWidth()
                  .clip(RoundedCornerShape(14.dp))
                  .border(
                    width = if (selected) 1.5.dp else 1.dp,
                    color =
                      if (selected) MaterialTheme.colorScheme.primary
                      else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
                    shape = RoundedCornerShape(14.dp),
                  )
                  .clickable { selectedMode = mode }
                  .testTag("engine_mode_${mode.name.lowercase()}"),
            ) {
              Row(
                modifier = Modifier.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Icon(
                  imageVector = icon,
                  contentDescription = mode.label,
                  tint =
                    if (selected) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                  ) {
                    Text(
                      text = mode.label,
                      style = MaterialTheme.typography.titleSmall,
                      fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                      text = badgeNote,
                      style = MaterialTheme.typography.labelSmall,
                      color =
                        if (selected) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                  Text(
                    text = mode.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }
            }
          }
        }
      }

      if (selectedMode == CloneEngineMode.WEB_SANDBOX) {
        OutlinedTextField(
          value = webUrl,
          onValueChange = { webUrl = it },
          label = { Text("Sandbox Web App URL") },
          placeholder = { Text("https://app.example.com") },
          singleLine = true,
          isError = webUrl.isNotBlank() && !isUrlValid,
          supportingText = {
            Text(
              if (webUrl.isNotBlank() && !isUrlValid) {
                "Enter a valid web address (e.g., https://discord.com/app)"
              } else {
                "Runs in an isolated WebView profile with separate logins & storage"
              }
            )
          },
          modifier = Modifier.fillMaxWidth().testTag("clone_url_input"),
        )

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f),
          ) {
            Icon(
              imageVector = Icons.Default.DesktopWindows,
              contentDescription = "Desktop mode",
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Column {
              Text("Desktop User-Agent", style = MaterialTheme.typography.titleSmall)
              Text(
                "Recommended for WhatsApp Web, Discord & Notion",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
          Switch(
            checked = desktopMode,
            onCheckedChange = { desktopMode = it },
            modifier = Modifier.testTag("clone_desktop_switch"),
          )
        }
      }

      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
          text = "Workspace Tag",
          style = MaterialTheme.typography.titleSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          WorkspaceTag.entries.forEach { tag ->
            FilterChip(
              selected = selectedTag == tag,
              onClick = { selectedTag = tag },
              label = { Text(tag.label) },
              modifier = Modifier.testTag("tag_chip_${tag.name.lowercase()}"),
            )
          }
        }
      }

      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
          text = "Badge Accent",
          style = MaterialTheme.typography.titleSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
          CloneAccentPalette.forEach { colorHex ->
            val isChosen = selectedColor == colorHex
            Box(
              contentAlignment = Alignment.Center,
              modifier =
                Modifier.size(36.dp)
                  .clip(CircleShape)
                  .background(Color(colorHex))
                  .border(
                    width = if (isChosen) 2.5.dp else 0.dp,
                    color = if (isChosen) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                    shape = CircleShape,
                  )
                  .clickable { selectedColor = colorHex },
            ) {
              if (isChosen) {
                Icon(
                  imageVector = Icons.Default.Check,
                  contentDescription = "Selected badge color",
                  tint = Color(0xFF07111C),
                  modifier = Modifier.size(18.dp),
                )
              }
            }
          }
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          modifier = Modifier.weight(1f),
        ) {
          Icon(
            imageVector = Icons.Default.Lock,
            contentDescription = "Lock clone with PIN",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Column {
            Text("Require Vault PIN", style = MaterialTheme.typography.titleSmall)
            Text(
              if (hasVaultPin) "Prompt for Vault PIN before launching"
              else "Set a Vault PIN in Profiles tab to enforce lock",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
        Switch(
          checked = pinLocked,
          onCheckedChange = { pinLocked = it },
          modifier = Modifier.testTag("clone_pin_switch"),
        )
      }

      Spacer(modifier = Modifier.height(4.dp))

      Button(
        onClick = {
          when (target) {
            is CloneSheetTarget.FromInstalledApp ->
              onSaveNewFromApp(
                target.app,
                displayName.trim(),
                selectedMode,
                selectedTag,
                normalizedUrl,
                selectedColor,
                desktopMode,
                pinLocked,
              )
            is CloneSheetTarget.FromWebPreset ->
              onSaveNewFromPreset(
                target.preset,
                displayName.trim(),
                selectedTag,
                desktopMode,
                pinLocked,
              )
            CloneSheetTarget.CustomWebSandbox ->
              onSaveCustomWeb(
                displayName.trim(),
                normalizedUrl,
                selectedTag,
                selectedColor,
                desktopMode,
                pinLocked,
              )
            is CloneSheetTarget.EditClone ->
              onSaveEditedClone(
                target.clone.copy(
                  displayName = displayName.trim(),
                  engineMode = selectedMode.name,
                  workspaceTag = selectedTag.name,
                  webUrl = normalizedUrl,
                  badgeColorHex = selectedColor,
                  desktopUserAgent = desktopMode,
                  isPinLocked = pinLocked,
                )
              )
          }
          onDismiss()
        },
        enabled = canSave,
        modifier = Modifier.fillMaxWidth().height(52.dp).testTag("save_clone_button"),
      ) {
        Text(
          text = if (target is CloneSheetTarget.EditClone) "Save Changes" else "Create Clone",
          style = MaterialTheme.typography.titleSmall,
        )
      }
    }
  }
}
