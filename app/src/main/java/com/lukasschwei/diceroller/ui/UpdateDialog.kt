package com.lukasschwei.diceroller.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.lukasschwei.diceroller.BuildConfig
import com.lukasschwei.diceroller.update.UpdateCheckResult

@Composable
fun UpdateDialogHost(
    updateState: UpdateUiState,
    onDismiss: () -> Unit,
    onDownloadAndInstall: (UpdateCheckResult.UpdateAvailable) -> Unit,
    onRetryInstall: () -> Unit
) {
    when (updateState) {
        is UpdateUiState.Available -> {
            if (!updateState.showModal) return
            val info = updateState.info
            val sizeMb = if (info.apkSizeBytes > 0L) {
                String.format("%.1f MB", info.apkSizeBytes / (1024.0 * 1024.0))
            } else {
                ""
            }
            AlertDialog(
                onDismissRequest = onDismiss,
                title = { Text("Update verfügbar: ${info.version}") },
                text = {
                    Column(
                        modifier = Modifier.verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Aktuell: v${BuildConfig.VERSION_NAME} → Neu: ${info.version}" +
                                if (sizeMb.isNotEmpty()) " ($sizeMb)" else "",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        if (info.notes.isNotBlank()) {
                            Text(
                                text = info.notes,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                confirmButton = {
                    Button(onClick = { onDownloadAndInstall(info) }) {
                        Text("Herunterladen & Installieren")
                    }
                },
                dismissButton = {
                    TextButton(onClick = onDismiss) {
                        Text("Später")
                    }
                }
            )
        }
        is UpdateUiState.Downloading -> {
            AlertDialog(
                onDismissRequest = {},
                title = { Text("Update wird heruntergeladen") },
                text = {
                    Column {
                        Text("${updateState.info.version} (${(updateState.progress * 100).toInt()}%)")
                        Spacer(modifier = Modifier.height(10.dp))
                        LinearProgressIndicator(
                            progress = { updateState.progress },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                },
                confirmButton = {}
            )
        }
        is UpdateUiState.ReadyToInstall -> {
            if (updateState.needsPermission) {
                AlertDialog(
                    onDismissRequest = {},
                    title = { Text("Installationsberechtigung nötig") },
                    text = {
                        Text(
                            "Bitte erlaube in den geöffneten Systemeinstellungen die Installation aus dieser Quelle und tippe danach auf „Installieren“."
                        )
                    },
                    confirmButton = {
                        Button(onClick = onRetryInstall) {
                            Text("Installieren")
                        }
                    }
                )
            }
        }
        else -> Unit
    }
}
