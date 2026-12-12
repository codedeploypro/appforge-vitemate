package com.example.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.UserPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.security.MessageDigest

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "mediavault_prefs")

class PreferencesRepository(private val context: Context) {

    private object Keys {
        val FAST_MODE = booleanPreferencesKey("fast_mode")
        val AD_BLOCK = booleanPreferencesKey("ad_block")
        val DARK_THEME = booleanPreferencesKey("dark_theme")
        val WIFI_ONLY = booleanPreferencesKey("wifi_only")
        val SAVE_TO_GALLERY = booleanPreferencesKey("save_to_gallery")
        val BLOCKED_ADS_COUNT = longPreferencesKey("blocked_ads_count")
        val APP_LANGUAGE = stringPreferencesKey("app_language")
        val VAULT_PIN_HASH = stringPreferencesKey("vault_pin_hash")
        val SOCIAL_SITES_VERSION = intPreferencesKey("social_sites_version")
    }

    val preferences: Flow<UserPreferences> = context.dataStore.data.map { prefs ->
        UserPreferences(
            fastModeEnabled = prefs[Keys.FAST_MODE] ?: true,
            adBlockEnabled = prefs[Keys.AD_BLOCK] ?: true,
            darkThemeEnabled = prefs[Keys.DARK_THEME] ?: true,
            wifiOnlyEnabled = prefs[Keys.WIFI_ONLY] ?: false,
            saveToGalleryEnabled = prefs[Keys.SAVE_TO_GALLERY] ?: true,
            blockedAdsCount = prefs[Keys.BLOCKED_ADS_COUNT] ?: 0L,
            appLanguage = prefs[Keys.APP_LANGUAGE] ?: "en",
            vaultPinHash = prefs[Keys.VAULT_PIN_HASH] ?: ""
        )
    }

    suspend fun setFastMode(enabled: Boolean) {
        context.dataStore.edit { it[Keys.FAST_MODE] = enabled }
    }

    suspend fun setAdBlock(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AD_BLOCK] = enabled }
    }

    suspend fun setDarkTheme(enabled: Boolean) {
        context.dataStore.edit { it[Keys.DARK_THEME] = enabled }
    }

    suspend fun setWifiOnly(enabled: Boolean) {
        context.dataStore.edit { it[Keys.WIFI_ONLY] = enabled }
    }

    suspend fun setSaveToGallery(enabled: Boolean) {
        context.dataStore.edit { it[Keys.SAVE_TO_GALLERY] = enabled }
    }

    suspend fun setAppLanguage(lang: String) {
        context.dataStore.edit { it[Keys.APP_LANGUAGE] = lang }
    }

    suspend fun setVaultPin(rawPin: String) {
        val hash = if (rawPin.isBlank()) "" else hashPin(rawPin.trim())
        context.dataStore.edit { it[Keys.VAULT_PIN_HASH] = hash }
    }

    fun verifyVaultPin(rawPin: String, storedHash: String): Boolean {
        if (storedHash.isBlank()) return false
        return hashPin(rawPin.trim()) == storedHash
    }

    suspend fun incrementBlockedAds(delta: Long = 1L) {
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.BLOCKED_ADS_COUNT] ?: 0L
            prefs[Keys.BLOCKED_ADS_COUNT] = current + delta
        }
    }

    suspend fun resetBlockedAdsCount() {
        context.dataStore.edit { it[Keys.BLOCKED_ADS_COUNT] = 0L }
    }

    suspend fun getSocialSitesVersion(): Int {
        return context.dataStore.data.first()[Keys.SOCIAL_SITES_VERSION] ?: 0
    }

    suspend fun setSocialSitesVersion(version: Int) {
        context.dataStore.edit { it[Keys.SOCIAL_SITES_VERSION] = version }
    }

    companion object {
        fun hashPin(pin: String): String {
            val digest = MessageDigest.getInstance("SHA-256").digest("mv_vault_$pin".toByteArray())
            return digest.joinToString("") { "%02x".format(it) }
        }
    }
}
