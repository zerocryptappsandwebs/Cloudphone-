package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp

@Composable
fun UnlockClonePinDialog(
  cloneName: String,
  onConfirmPin: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  var pin by remember { mutableStateOf("") }

  AlertDialog(
    onDismissRequest = onDismiss,
    icon = {
      Icon(
        imageVector = Icons.Default.Lock,
        contentDescription = "Locked clone",
        tint = MaterialTheme.colorScheme.primary,
      )
    },
    title = { Text("Unlock $cloneName") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
          text = "Enter your 4-digit Vault PIN to launch this isolated clone.",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedTextField(
          value = pin,
          onValueChange = { input -> if (input.length <= 6 && input.all { it.isDigit() }) pin = input },
          label = { Text("Vault PIN") },
          singleLine = true,
          visualTransformation = PasswordVisualTransformation(),
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
          modifier = Modifier.fillMaxWidth().testTag("unlock_pin_input"),
        )
      }
    },
    confirmButton = {
      Button(
        onClick = { onConfirmPin(pin) },
        enabled = pin.length >= 4,
        modifier = Modifier.testTag("unlock_pin_confirm_button"),
      ) {
        Text("Unlock & Run")
      }
    },
    dismissButton = {
      TextButton(
        onClick = onDismiss,
        modifier = Modifier.testTag("unlock_pin_cancel_button"),
      ) {
        Text("Cancel")
      }
    },
  )
}

@Composable
fun ConfigureVaultPinDialog(
  hasExistingPin: Boolean,
  onSavePin: (String) -> Unit,
  onRemovePin: () -> Unit,
  onDismiss: () -> Unit,
) {
  var pin by remember { mutableStateOf("") }

  AlertDialog(
    onDismissRequest = onDismiss,
    icon = {
      Icon(
        imageVector = Icons.Default.Security,
        contentDescription = "Vault PIN settings",
        tint = MaterialTheme.colorScheme.primary,
      )
    },
    title = { Text(if (hasExistingPin) "Update Vault PIN" else "Set Vault PIN") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
          text = "Protect locked clones with a 4–6 digit passcode stored as a SHA-256 hash on this device.",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedTextField(
          value = pin,
          onValueChange = { input -> if (input.length <= 6 && input.all { it.isDigit() }) pin = input },
          label = { Text("New 4–6 digit PIN") },
          singleLine = true,
          visualTransformation = PasswordVisualTransformation(),
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
          modifier = Modifier.fillMaxWidth().testTag("configure_pin_input"),
        )
      }
    },
    confirmButton = {
      Button(
        onClick = {
          onSavePin(pin)
          onDismiss()
        },
        enabled = pin.length >= 4,
        modifier = Modifier.testTag("configure_pin_save_button"),
      ) {
        Text("Save PIN")
      }
    },
    dismissButton = {
      if (hasExistingPin) {
        TextButton(
          onClick = {
            onRemovePin()
            onDismiss()
          },
          modifier = Modifier.testTag("configure_pin_remove_button"),
        ) {
          Text("Disable PIN", color = MaterialTheme.colorScheme.error)
        }
      } else {
        TextButton(onClick = onDismiss) { Text("Cancel") }
      }
    },
  )
}
