package com.lukasschwei.diceroller.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.lukasschwei.diceroller.BuildConfig
import com.lukasschwei.diceroller.model.AppSettings
import com.lukasschwei.diceroller.model.AppThemeMode
import com.lukasschwei.diceroller.model.D100Mode
import com.lukasschwei.diceroller.model.DiceTheme
import com.lukasschwei.diceroller.model.RollSpeed
import com.lukasschwei.diceroller.model.TraySurface
import com.lukasschwei.diceroller.update.UpdateCheckResult

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    settings: AppSettings,
    updateState: UpdateUiState,
    onD100ModeChange: (D100Mode) -> Unit,
    onDiceThemeChange: (DiceTheme) -> Unit,
    onTraySurfaceChange: (TraySurface) -> Unit,
    onRollSpeedChange: (RollSpeed) -> Unit,
    onShakeChange: (Boolean) -> Unit,
    onSoundChange: (Boolean) -> Unit,
    onHapticsChange: (Boolean) -> Unit,
    onAppThemeChange: (AppThemeMode) -> Unit,
    onAutoUpdateChange: (Boolean) -> Unit,
    onCheckUpdatesNow: () -> Unit,
    onDownloadUpdate: (UpdateCheckResult.UpdateAvailable) -> Unit,
    onRetryInstall: () -> Unit
) {
    Scaffold(
        topBar = {
            TopAppBar(title = { Text("Einstellungen") })
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Card 1: Würfel & Regeln
            item {
                SettingsSectionCard(title = "Würfel & Regeln") {
                    Text(
                        text = "d100 Modus",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    D100Mode.entries.forEach { mode ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onD100ModeChange(mode) }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = settings.d100Mode == mode,
                                onClick = { onD100ModeChange(mode) }
                            )
                            Column(modifier = Modifier.padding(start = 6.dp)) {
                                Text(
                                    text = mode.displayName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = mode.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Würfel-Stil",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        DiceTheme.entries.forEach { theme ->
                            FilterChip(
                                selected = settings.diceTheme == theme,
                                onClick = { onDiceThemeChange(theme) },
                                label = { Text(theme.displayName) }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Würfelbrett",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        TraySurface.entries.forEachIndexed { idx, surface ->
                            SegmentedButton(
                                selected = settings.traySurface == surface,
                                onClick = { onTraySurfaceChange(surface) },
                                shape = SegmentedButtonDefaults.itemShape(
                                    index = idx,
                                    count = TraySurface.entries.size
                                ),
                                label = {
                                    Text(
                                        text = surface.displayName,
                                        maxLines = 1,
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Wurfgeschwindigkeit",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        RollSpeed.entries.forEachIndexed { idx, speed ->
                            SegmentedButton(
                                selected = settings.rollSpeed == speed,
                                onClick = { onRollSpeedChange(speed) },
                                shape = SegmentedButtonDefaults.itemShape(
                                    index = idx,
                                    count = RollSpeed.entries.size
                                ),
                                label = { Text(speed.displayName) }
                            )
                        }
                    }
                }
            }

            // Card 2: Bedienung & Feedback
            item {
                SettingsSectionCard(title = "Bedienung & Feedback") {
                    SettingsSwitchRow(
                        title = "Schütteln zum Würfeln",
                        subtitle = "Handy schütteln wirft die gewählten Würfel",
                        checked = settings.shakeToRoll,
                        onCheckedChange = onShakeChange
                    )
                    SettingsSwitchRow(
                        title = "Soundeffekte",
                        subtitle = "Würfel-Klack-Geräusche beim Aufprall",
                        checked = settings.soundEnabled,
                        onCheckedChange = onSoundChange
                    )
                    SettingsSwitchRow(
                        title = "Haptisches Feedback",
                        subtitle = "Kurze Vibration bei Kollisionen",
                        checked = settings.hapticsEnabled,
                        onCheckedChange = onHapticsChange
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "App-Design",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        AppThemeMode.entries.forEachIndexed { idx, mode ->
                            SegmentedButton(
                                selected = settings.appThemeMode == mode,
                                onClick = { onAppThemeChange(mode) },
                                shape = SegmentedButtonDefaults.itemShape(
                                    index = idx,
                                    count = AppThemeMode.entries.size
                                ),
                                label = { Text(mode.displayName) }
                            )
                        }
                    }
                }
            }

            // Card 3: Auto-Update & Info
            item {
                SettingsSectionCard(title = "Auto-Update & Info") {
                    SettingsSwitchRow(
                        title = "Automatisch nach Updates suchen",
                        subtitle = "Prüft beim App-Start GitHub Releases auf neue Versionen",
                        checked = settings.autoCheckUpdates,
                        onCheckedChange = onAutoUpdateChange
                    )

                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Installierte Version: v${BuildConfig.VERSION_NAME} · ${BuildConfig.GITHUB_REPO}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    when (updateState) {
                        UpdateUiState.Idle -> Unit
                        UpdateUiState.Checking -> {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Suche nach Updates…",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        UpdateUiState.UpToDate -> {
                            Text(
                                text = "Du nutzt bereits die neueste Version (v${BuildConfig.VERSION_NAME}).",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                        is UpdateUiState.Available -> {
                            Text(
                                text = "Neue Version ${updateState.info.version} verfügbar!",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Button(onClick = { onDownloadUpdate(updateState.info) }) {
                                Text("Update ${updateState.info.version} herunterladen & installieren")
                            }
                        }
                        is UpdateUiState.Downloading -> {
                            LinearProgressIndicator(
                                progress = { updateState.progress },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Lade ${updateState.info.version}… ${(updateState.progress * 100).toInt()}%",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        is UpdateUiState.ReadyToInstall -> {
                            Text(
                                text = if (updateState.needsPermission) {
                                    "Bitte erlaube \"Apps aus unbekannten Quellen installieren\" für Dice Roller 3D und tippe erneut."
                                } else {
                                    "Download abgeschlossen (${updateState.info.version})."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Button(onClick = onRetryInstall) {
                                Text("Jetzt installieren")
                            }
                        }
                        is UpdateUiState.Error -> {
                            Text(
                                text = updateState.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = onCheckUpdatesNow,
                        enabled = updateState !is UpdateUiState.Checking && updateState !is UpdateUiState.Downloading,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.SystemUpdate, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Jetzt nach Updates suchen")
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.height(10.dp))
            content()
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
