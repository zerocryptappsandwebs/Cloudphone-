package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import java.security.MessageDigest
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.twinSpacePrefs: DataStore<Preferences> by
  preferencesDataStore(name = "twinspace_preferences")

enum class ThemeMode(val label: String) {
  SYSTEM("System"),
  DARK("Obsidian Dark"),
  LIGHT("Light"),
}

data class VaultSettings(
  val themeMode: ThemeMode = ThemeMode.DARK,
  val hasVaultPin: Boolean = false,
  val keepBackgroundAlive: Boolean = true,
)

class PreferencesRepository(context: Context) {
  private val appContext = context.applicationContext

  private object Keys {
    val THEME_MODE = stringPreferencesKey("theme_mode")
    val VAULT_PIN_HASH = stringPreferencesKey("vault_pin_hash")
    val KEEP_BACKGROUND_ALIVE = booleanPreferencesKey("keep_background_alive")
  }

  val settingsFlow: Flow<VaultSettings> =
    appContext.twinSpacePrefs.data.map { prefs ->
      val theme =
        ThemeMode.entries.firstOrNull { it.name == prefs[Keys.THEME_MODE] } ?: ThemeMode.DARK
      val pinHash = prefs[Keys.VAULT_PIN_HASH].orEmpty()
      val keepAlive = prefs[Keys.KEEP_BACKGROUND_ALIVE] ?: true
      VaultSettings(
        themeMode = theme,
        hasVaultPin = pinHash.isNotEmpty(),
        keepBackgroundAlive = keepAlive,
      )
    }

  suspend fun setThemeMode(mode: ThemeMode) {
    appContext.twinSpacePrefs.edit { prefs -> prefs[Keys.THEME_MODE] = mode.name }
  }

  suspend fun setKeepBackgroundAlive(enabled: Boolean) {
    appContext.twinSpacePrefs.edit { prefs -> prefs[Keys.KEEP_BACKGROUND_ALIVE] = enabled }
  }

  suspend fun setVaultPin(pin: String) {
    val hash = if (pin.isBlank()) "" else sha256(pin)
    appContext.twinSpacePrefs.edit { prefs -> prefs[Keys.VAULT_PIN_HASH] = hash }
  }

  suspend fun verifyVaultPin(pin: String): Boolean {
    val stored = appContext.twinSpacePrefs.data.first()[Keys.VAULT_PIN_HASH].orEmpty()
    if (stored.isEmpty()) return true
    return stored == sha256(pin)
  }

  private fun sha256(input: String): String {
    val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray())
    return bytes.joinToString("") { "%02x".format(it) }
  }
}
