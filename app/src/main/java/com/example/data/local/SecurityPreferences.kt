package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.security.MessageDigest
import java.util.UUID

private val Context.securityDataStore by preferencesDataStore(name = "pocket_ledger_security")

enum class ThemePreference {
    SYSTEM,
    LIGHT,
    DARK
}

data class SecuritySettings(
    val pinEnabled: Boolean = false,
    val pinHash: String = "",
    val pinSalt: String = "",
    val maskBalancesOnStart: Boolean = false,
    val themePreference: ThemePreference = ThemePreference.SYSTEM
)

class SecurityPreferences(private val context: Context) {
    private val keyPinEnabled = booleanPreferencesKey("pin_enabled")
    private val keyPinHash = stringPreferencesKey("pin_hash")
    private val keyPinSalt = stringPreferencesKey("pin_salt")
    private val keyMaskBalances = booleanPreferencesKey("mask_balances")
    private val keyTheme = stringPreferencesKey("theme_preference")

    val settingsFlow: Flow<SecuritySettings> = context.securityDataStore.data.map { prefs ->
        val themeRaw = prefs[keyTheme] ?: ThemePreference.SYSTEM.name
        SecuritySettings(
            pinEnabled = prefs[keyPinEnabled] ?: false,
            pinHash = prefs[keyPinHash] ?: "",
            pinSalt = prefs[keyPinSalt] ?: "",
            maskBalancesOnStart = prefs[keyMaskBalances] ?: false,
            themePreference = runCatching { ThemePreference.valueOf(themeRaw) }
                .getOrDefault(ThemePreference.SYSTEM)
        )
    }

    suspend fun setPin(pin: String) {
        val salt = UUID.randomUUID().toString()
        val hash = hashPin(pin, salt)
        context.securityDataStore.edit { prefs ->
            prefs[keyPinEnabled] = true
            prefs[keyPinSalt] = salt
            prefs[keyPinHash] = hash
        }
    }

    suspend fun disablePin() {
        context.securityDataStore.edit { prefs ->
            prefs[keyPinEnabled] = false
            prefs[keyPinSalt] = ""
            prefs[keyPinHash] = ""
        }
    }

    fun verifyPin(pin: String, settings: SecuritySettings): Boolean {
        if (!settings.pinEnabled || settings.pinHash.isEmpty()) return true
        return hashPin(pin, settings.pinSalt) == settings.pinHash
    }

    suspend fun setMaskBalancesOnStart(mask: Boolean) {
        context.securityDataStore.edit { prefs ->
            prefs[keyMaskBalances] = mask
        }
    }

    suspend fun setThemePreference(theme: ThemePreference) {
        context.securityDataStore.edit { prefs ->
            prefs[keyTheme] = theme.name
        }
    }

    private fun hashPin(pin: String, salt: String): String {
        val bytes = MessageDigest.getInstance("SHA-256")
            .digest("$salt:$pin".toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }
}
