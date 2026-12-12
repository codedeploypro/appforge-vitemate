package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.FolderCopy
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.BuildConfig
import com.example.R
import com.example.ui.theme.CrimsonPink
import com.example.ui.theme.ElectricSky
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.viewmodel.MediaVaultViewModel
import com.example.util.FormatUtils

import androidx.compose.foundation.clickable
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.example.ui.components.VaultPinDialog
import com.example.util.LocalUiStrings

@Composable
fun SettingsScreen(
    viewModel: MediaVaultViewModel,
    modifier: Modifier = Modifier
) {
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val storageUsedBytes by viewModel.storageUsedBytes.collectAsStateWithLifecycle()
    val completedDownloads by viewModel.completedDownloads.collectAsStateWithLifecycle()
    val uiStrings = LocalUiStrings.current

    var showVaultPinSetup by remember { mutableStateOf(false) }
    var showPrivacyPolicyDialog by remember { mutableStateOf(false) }

    val videoCount = completedDownloads.count { it.parsedMediaType == com.example.data.model.MediaType.VIDEO }
    val audioCount = completedDownloads.count { it.parsedMediaType == com.example.data.model.MediaType.AUDIO }

    LaunchedEffect(Unit) {
        viewModel.refreshStorageUsed()
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
            .testTag("settings_list"),
        contentPadding = PaddingValues(top = 14.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Text(
                text = uiStrings.settingsTitle,
                style = MaterialTheme.typography.headlineMedium
            )
        }

        // VidMate-style Profile & Media Summary Banner
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(com.example.ui.theme.MediaVaultGradients.HorizontalAccent)
                    .padding(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "MediaVault v${BuildConfig.VERSION_NAME}",
                            style = MaterialTheme.typography.titleLarge,
                            color = Color.White
                        )
                        Text(
                            text = "$videoCount Videos • $audioCount Music Tracks",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.88f)
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = FormatUtils.formatBytes(storageUsedBytes),
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White
                        )
                        Text(
                            text = "${prefs.blockedAdsCount} Ads Blocked",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.85f)
                        )
                    }
                }
            }
        }

        // Download Engine Section
        item {
            SettingsSection(title = stringResource(R.string.settings_engine_section)) {
                SettingsToggleRow(
                    icon = Icons.Rounded.RocketLaunch,
                    iconTint = CrimsonPink,
                    title = stringResource(R.string.settings_fast_mode),
                    subtitle = stringResource(R.string.settings_fast_mode_desc),
                    checked = prefs.fastModeEnabled,
                    onCheckedChange = viewModel::toggleFastMode,
                    testTag = "settings_fast_mode_switch"
                )
                SettingsToggleRow(
                    icon = Icons.Rounded.FolderCopy,
                    iconTint = ElectricSky,
                    title = stringResource(R.string.settings_save_gallery),
                    subtitle = stringResource(R.string.settings_save_gallery_desc),
                    checked = prefs.saveToGalleryEnabled,
                    onCheckedChange = viewModel::toggleSaveToGallery,
                    testTag = "settings_gallery_switch"
                )
                SettingsToggleRow(
                    icon = Icons.Rounded.Wifi,
                    iconTint = EmeraldSuccess,
                    title = stringResource(R.string.settings_wifi_only),
                    subtitle = stringResource(R.string.settings_wifi_only_desc),
                    checked = prefs.wifiOnlyEnabled,
                    onCheckedChange = viewModel::toggleWifiOnly,
                    testTag = "settings_wifi_switch"
                )
            }
        }

        // Privacy & Ad Blocker Section
        item {
            SettingsSection(title = stringResource(R.string.settings_privacy_section)) {
                SettingsToggleRow(
                    icon = Icons.Rounded.Shield,
                    iconTint = EmeraldSuccess,
                    title = stringResource(R.string.settings_ad_block),
                    subtitle = stringResource(R.string.settings_ad_block_desc),
                    checked = prefs.adBlockEnabled,
                    onCheckedChange = viewModel::toggleAdBlock,
                    testTag = "settings_adblock_switch"
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Total Ads & Trackers Blocked",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = "${prefs.blockedAdsCount} requests filtered",
                            style = MaterialTheme.typography.bodySmall,
                            color = EmeraldSuccess
                        )
                    }
                    TextButton(
                        onClick = viewModel::resetBlockedAdsCount,
                        enabled = prefs.blockedAdsCount > 0L
                    ) {
                        Text("Reset")
                    }
                }
            }
        }

        // Appearance & Language Section
        item {
            SettingsSection(title = stringResource(R.string.settings_appearance_section)) {
                SettingsToggleRow(
                    icon = Icons.Rounded.DarkMode,
                    iconTint = ElectricSky,
                    title = stringResource(R.string.settings_dark_theme),
                    subtitle = stringResource(R.string.settings_dark_theme_desc),
                    checked = prefs.darkThemeEnabled,
                    onCheckedChange = viewModel::toggleDarkTheme,
                    testTag = "settings_dark_theme_switch"
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(CrimsonPink.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.Translate, contentDescription = null, tint = CrimsonPink, modifier = Modifier.size(20.dp))
                    }
                    Text(
                        text = uiStrings.languageLabel,
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.weight(1f)
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = prefs.appLanguage != "bn",
                            onClick = { viewModel.setAppLanguage("en") },
                            label = { Text("English") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = CrimsonPink.copy(alpha = 0.2f),
                                selectedLabelColor = CrimsonPink
                            )
                        )
                        FilterChip(
                            selected = prefs.appLanguage == "bn",
                            onClick = { viewModel.setAppLanguage("bn") },
                            label = { Text("বাংলা") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = CrimsonPink.copy(alpha = 0.2f),
                                selectedLabelColor = CrimsonPink
                            )
                        )
                    }
                }
            }
        }

        // Security, Vault & Legal Section
        item {
            SettingsSection(title = "Vault & Legal") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFFA855F7).copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.Lock, contentDescription = null, tint = Color(0xFFA855F7), modifier = Modifier.size(20.dp))
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = uiStrings.vaultTitle, style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = if (prefs.vaultPinHash.isNotBlank()) "PIN configured & protected" else "Set a 4-digit PIN to hide private media",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    OutlinedButton(onClick = { showVaultPinSetup = true }) {
                        Text(if (prefs.vaultPinHash.isNotBlank()) "Change" else "Set PIN")
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showPrivacyPolicyDialog = true }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(EmeraldSuccess.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.Gavel, contentDescription = null, tint = EmeraldSuccess, modifier = Modifier.size(20.dp))
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = uiStrings.privacyPolicyTitle, style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = "Local-only storage, ad-blocker policy & copyright notice",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Storage Section
        item {
            SettingsSection(title = stringResource(R.string.settings_storage_section)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(CrimsonPink.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.Storage, contentDescription = null, tint = CrimsonPink)
                        }
                        Column {
                            Text(
                                text = "MediaVault Storage",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = FormatUtils.formatBytes(storageUsedBytes),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    OutlinedButton(onClick = viewModel::clearTempCache) {
                        Icon(Icons.Rounded.CleaningServices, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Clear Cache")
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                horizontalArrangement = Arrangement.Center
            ) {
                Text(
                    text = "MediaVault v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    if (showVaultPinSetup) {
        VaultPinDialog(
            isSetupMode = true,
            onDismiss = { showVaultPinSetup = false },
            onSubmitPin = { newPin ->
                viewModel.setVaultPin(newPin)
                showVaultPinSetup = false
                true
            }
        )
    }

    if (showPrivacyPolicyDialog) {
        AlertDialog(
            onDismissRequest = { showPrivacyPolicyDialog = false },
            title = { Text(uiStrings.privacyPolicyTitle) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "• Privacy: All downloads, bookmarks, browser tabs, and Vault PIN hashes stay strictly on your device. No personal browsing data is uploaded to third-party servers.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        text = "• Private Vault: Vaulted items are excluded from public Android gallery indexing and guarded locally by a SHA-256 hashed PIN.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        text = "• Copyright Notice: Users are solely responsible for respecting content ownership and downloading only media they own or have permission to save offline.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = { showPrivacyPolicyDialog = false },
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonPink)
                ) {
                    Text("Got It")
                }
            }
        )
    }
}

@Composable
private fun SettingsSection(
    title: String,
    content: @Composable () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 4.dp)
        )
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                content()
            }
        }
    }
}

@Composable
private fun SettingsToggleRow(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(iconTint.copy(alpha = 0.15f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(20.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.titleSmall)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = CrimsonPink
            ),
            modifier = Modifier.testTag(testTag)
        )
    }
}
