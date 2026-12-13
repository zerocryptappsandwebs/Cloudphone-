package com.example.ui.screens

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.WorkOutline
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.ThemeMode
import com.example.profile.DeviceProfileInfo
import com.example.profile.ProfileAppEntry
import com.example.ui.components.AppIconImage
import com.example.ui.components.ConfigureVaultPinDialog
import com.example.ui.viewmodel.TwinSpaceUiState

@Composable
fun ProfilesVaultScreen(
  uiState: TwinSpaceUiState,
  onRefreshProfiles: () -> Unit,
  onProvisionWorkProfile: () -> Unit,
  onLaunchSecondaryApp: (ProfileAppEntry) -> Unit,
  onSaveVaultPin: (String) -> Unit,
  onRemoveVaultPin: () -> Unit,
  onSelectThemeMode: (ThemeMode) -> Unit,
  onToggleKeepBackgroundAlive: (Boolean) -> Unit,
  modifier: Modifier = Modifier,
) {
  var showPinDialog by remember { mutableStateOf(false) }

  if (showPinDialog) {
    ConfigureVaultPinDialog(
      hasExistingPin = uiState.vaultSettings.hasVaultPin,
      onSavePin = onSaveVaultPin,
      onRemovePin = onRemoveVaultPin,
      onDismiss = { showPinDialog = false },
    )
  }

  Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    LazyColumn(
      modifier = Modifier.fillMaxSize().widthIn(max = 720.dp),
      contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      item {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "Profiles & Vault",
              style = MaterialTheme.typography.headlineSmall,
              fontWeight = FontWeight.Bold,
            )
            Text(
              text = "Background runtime, OS profiles & security",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          IconButton(
            onClick = onRefreshProfiles,
            modifier = Modifier.testTag("refresh_profiles_button"),
          ) {
            Icon(
              imageVector = Icons.Default.Refresh,
              contentDescription = "Refresh OS profiles",
              tint = MaterialTheme.colorScheme.primary,
            )
          }
        }
      }

      item {
        Card(
          shape = RoundedCornerShape(18.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          modifier =
            Modifier.fillMaxWidth()
              .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
                shape = RoundedCornerShape(18.dp),
              ),
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Icon(
                imageVector = Icons.Default.AdminPanelSettings,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
              )
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = "Android Work Profile Engine",
                  style = MaterialTheme.typography.titleMedium,
                  fontWeight = FontWeight.SemiBold,
                )
                Text(
                  text =
                    if (uiState.isProfileOwner) {
                      "Zerocrypt Cloud Twin is managing an isolated OS Work Profile"
                    } else {
                      "Provision a native Android Work Profile to run full duplicate native apps with separate OS storage"
                    },
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }

            uiState.deviceProfiles.forEach { profile ->
              ProfileRowCard(profile = profile)
            }

            Button(
              onClick = onProvisionWorkProfile,
              modifier =
                Modifier.fillMaxWidth().height(48.dp).testTag("provision_work_profile_button"),
            ) {
              Icon(
                imageVector = Icons.Default.WorkOutline,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
              )
              Spacer(modifier = Modifier.width(8.dp))
              Text(
                if (uiState.deviceProfiles.size > 1) "Configure Work Profile"
                else "Create Isolated Work Profile"
              )
            }
          }
        }
      }

      if (uiState.secondaryProfileApps.isNotEmpty()) {
        item {
          Text(
            text = "Apps in Secondary Profile (${uiState.secondaryProfileApps.size})",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
          )
        }
        items(uiState.secondaryProfileApps, key = { "${it.userHandle}_${it.packageName}" }) { entry ->
          SecondaryProfileAppRow(
            entry = entry,
            onLaunch = { onLaunchSecondaryApp(entry) },
          )
        }
      }

      item {
        Card(
          shape = RoundedCornerShape(18.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          modifier =
            Modifier.fillMaxWidth()
              .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
                shape = RoundedCornerShape(18.dp),
              ),
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Icon(
                imageVector = Icons.Default.Language,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.tertiary,
              )
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = "WebView Multi-Profile Sandbox",
                  style = MaterialTheme.typography.titleMedium,
                  fontWeight = FontWeight.SemiBold,
                )
                Text(
                  text =
                    if (uiState.multiProfileWebSupported) {
                      "Hardware-backed ProfileStore active (${uiState.activeWebSandboxCount} profiles)"
                    } else {
                      "Standard WebView container mode active"
                    },
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          }
        }
      }

      item {
        Card(
          shape = RoundedCornerShape(18.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          modifier =
            Modifier.fillMaxWidth()
              .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
                shape = RoundedCornerShape(18.dp),
              ),
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
          ) {
            Row(
              modifier =
                Modifier.fillMaxWidth()
                  .clickable { showPinDialog = true }
                  .testTag("vault_pin_row"),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f),
              ) {
                Icon(
                  imageVector =
                    if (uiState.vaultSettings.hasVaultPin) Icons.Default.Lock
                    else Icons.Default.Security,
                  contentDescription = "Vault PIN security",
                  tint = MaterialTheme.colorScheme.secondary,
                )
                Column {
                  Text(
                    text = "Vault Passcode Lock",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                  )
                  Text(
                    text =
                      if (uiState.vaultSettings.hasVaultPin) "PIN enabled for locked clones"
                      else "Tap to set a 4–6 digit PIN",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }
              OutlinedButton(
                onClick = { showPinDialog = true },
                modifier = Modifier.height(48.dp).testTag("configure_pin_button"),
              ) {
                Text(if (uiState.vaultSettings.hasVaultPin) "Manage" else "Set PIN")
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
                  imageVector = Icons.Default.Bolt,
                  contentDescription = "Keep clones alive in background",
                  tint = MaterialTheme.colorScheme.tertiary,
                )
                Column {
                  Text(
                    text = "Background Persistent Runtime",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                  )
                  Text(
                    text =
                      if (uiState.vaultSettings.keepBackgroundAlive) {
                        "Cloned & APKed apps keep running in background when you quit (${uiState.activeSessions.size} active)"
                      } else {
                        "Sessions close when exiting clone windows"
                      },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }
              Switch(
                checked = uiState.vaultSettings.keepBackgroundAlive,
                onCheckedChange = onToggleKeepBackgroundAlive,
                modifier = Modifier.testTag("keep_background_alive_switch"),
              )
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Icon(
                  imageVector = Icons.Default.Palette,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.primary,
                )
                Text(
                  text = "Appearance",
                  style = MaterialTheme.typography.titleSmall,
                  fontWeight = FontWeight.SemiBold,
                )
              }
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ThemeMode.entries.forEach { mode ->
                  FilterChip(
                    selected = uiState.vaultSettings.themeMode == mode,
                    onClick = { onSelectThemeMode(mode) },
                    label = { Text(mode.label) },
                    modifier = Modifier.testTag("theme_chip_${mode.name.lowercase()}"),
                  )
                }
              }
            }
          }
        }
      }

      item { Spacer(modifier = Modifier.height(72.dp)) }
    }
  }
}

@Composable
private fun ProfileRowCard(profile: DeviceProfileInfo) {
  Surface(
    shape = RoundedCornerShape(12.dp),
    color = MaterialTheme.colorScheme.surfaceVariant,
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier.padding(12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Icon(
        imageVector = if (profile.isPrimary) Icons.Default.Person else Icons.Default.WorkOutline,
        contentDescription = profile.label,
        tint =
          if (profile.isPrimary) MaterialTheme.colorScheme.primary
          else MaterialTheme.colorScheme.tertiary,
      )
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = profile.label,
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.SemiBold,
        )
        Text(
          text =
            "${profile.appCount} launchable apps" +
              if (profile.isQuietModeEnabled) " • Paused" else " • Active",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surface,
      ) {
        Text(
          text = if (profile.isPrimary) "HOST" else "ISOLATED",
          style = MaterialTheme.typography.labelSmall,
          color =
            if (profile.isPrimary) MaterialTheme.colorScheme.onSurfaceVariant
            else MaterialTheme.colorScheme.tertiary,
          modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        )
      }
    }
  }
}

@Composable
private fun SecondaryProfileAppRow(
  entry: ProfileAppEntry,
  onLaunch: () -> Unit,
) {
  Card(
    shape = RoundedCornerShape(14.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(12.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      AppIconImage(
        drawable = entry.icon,
        fallbackLabel = entry.label,
        accentColor = MaterialTheme.colorScheme.tertiary,
        size = 44.dp,
        showCloneBadge = true,
      )
      Spacer(modifier = Modifier.width(12.dp))
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = entry.label,
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.SemiBold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = entry.packageName,
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      IconButton(
        onClick = onLaunch,
        modifier = Modifier.size(48.dp),
      ) {
        Icon(
          imageVector = Icons.Default.PlayArrow,
          contentDescription = "Run ${entry.label} in Work Profile",
          tint = MaterialTheme.colorScheme.tertiary,
        )
      }
    }
  }
}
