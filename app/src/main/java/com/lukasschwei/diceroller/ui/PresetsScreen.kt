package com.lukasschwei.diceroller.ui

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lukasschwei.diceroller.model.DicePreset
import com.lukasschwei.diceroller.model.DieType
import com.lukasschwei.diceroller.model.RollEvaluator
import com.lukasschwei.diceroller.model.RollMode
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PresetsScreen(
    presets: List<DicePreset>,
    onBack: () -> Unit,
    onRollPreset: (DicePreset) -> Unit,
    onSavePreset: (DicePreset) -> Unit,
    onDeletePreset: (String) -> Unit
) {
    var editingPreset by remember { mutableStateOf<DicePreset?>(null) }
    var showEditor by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Presets") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Zurück")
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    editingPreset = null
                    showEditor = true
                },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            ) {
                Icon(Icons.Default.Add, contentDescription = "Neues Preset")
            }
        }
    ) { padding ->
        if (presets.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Noch keine Presets. Tippe auf + um eines anzulegen.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(presets, key = { it.id }) { preset ->
                    PresetCard(
                        preset = preset,
                        onRoll = { onRollPreset(preset) },
                        onEdit = {
                            editingPreset = preset
                            showEditor = true
                        },
                        onDelete = { onDeletePreset(preset.id) }
                    )
                }
            }
        }
    }

    if (showEditor) {
        PresetEditorDialog(
            initial = editingPreset,
            onDismiss = { showEditor = false },
            onSave = { saved ->
                onSavePreset(saved)
                showEditor = false
            }
        )
    }
}

@Composable
private fun PresetCard(
    preset: DicePreset,
    onRoll: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val expr = RollEvaluator.formatExpression(preset.diceCounts, preset.modifier)
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = preset.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (preset.rollMode != RollMode.NORMAL) {
                        BadgePill(
                            text = preset.rollMode.shortLabel,
                            color = if (preset.rollMode == RollMode.ADVANTAGE) {
                                MaterialTheme.colorScheme.secondary
                            } else {
                                MaterialTheme.colorScheme.error
                            }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = expr,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Medium
                )
            }

            IconButton(onClick = onEdit) {
                Icon(Icons.Default.Edit, contentDescription = "Bearbeiten")
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Default.Delete, contentDescription = "Löschen")
            }
            Spacer(modifier = Modifier.width(4.dp))
            FilledTonalIconButton(onClick = onRoll) {
                Icon(
                    Icons.Default.PlayArrow,
                    contentDescription = "Preset würfeln",
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
private fun PresetEditorDialog(
    initial: DicePreset?,
    onDismiss: () -> Unit,
    onSave: (DicePreset) -> Unit
) {
    var name by remember { mutableStateOf(initial?.name ?: "") }
    val counts = remember {
        mutableStateMapOf<DieType, Int>().apply {
            DieType.entries.forEach { put(it, initial?.diceCounts?.get(it) ?: 0) }
            if (initial == null) put(DieType.D20, 1)
        }
    }
    var modifierText by remember { mutableStateOf((initial?.modifier ?: 0).toString()) }
    var modifierInt by remember { mutableIntStateOf(initial?.modifier ?: 0) }
    var rollMode by remember { mutableStateOf(initial?.rollMode ?: RollMode.NORMAL) }

    val totalDice = counts.values.sum()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Neues Preset" else "Preset bearbeiten") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Name") },
                    placeholder = { Text("z.B. Sneak Attack +4") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text(
                    text = "Würfel ($totalDice gesamt · max. ${RollEvaluator.MAX_DICE_PER_TYPE} pro Typ)",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )

                for (die in DieType.entries) {
                    val c = counts[die] ?: 0
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = die.label,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilledTonalIconButton(
                                onClick = { if (c > 0) counts[die] = c - 1 },
                                enabled = c > 0,
                                modifier = Modifier.size(30.dp)
                            ) {
                                Icon(Icons.Default.Remove, contentDescription = null, modifier = Modifier.size(16.dp))
                            }
                            Text(
                                text = "$c",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.width(36.dp)
                            )
                            FilledTonalIconButton(
                                onClick = {
                                    if (c < RollEvaluator.MAX_DICE_PER_TYPE) {
                                        counts[die] = c + 1
                                    }
                                },
                                enabled = c < RollEvaluator.MAX_DICE_PER_TYPE,
                                modifier = Modifier.size(30.dp)
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }

                // Fixed Modifier (supports negative & positive)
                Text(
                    text = "Fixwert (+/-)",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilledTonalIconButton(
                        onClick = {
                            modifierInt = (modifierInt - 1).coerceIn(-999, 999)
                            modifierText = modifierInt.toString()
                        },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(Icons.Default.Remove, contentDescription = null)
                    }
                    OutlinedTextField(
                        value = modifierText,
                        onValueChange = { raw ->
                            val filtered = raw.filterIndexed { idx, ch ->
                                ch.isDigit() || (idx == 0 && (ch == '-' || ch == '+'))
                            }
                            modifierText = filtered
                            modifierInt = filtered.toIntOrNull()?.coerceIn(-999, 999) ?: 0
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                    FilledTonalIconButton(
                        onClick = {
                            modifierInt = (modifierInt + 1).coerceIn(-999, 999)
                            modifierText = modifierInt.toString()
                        },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null)
                    }
                }

                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    val modes = listOf(RollMode.DISADVANTAGE, RollMode.NORMAL, RollMode.ADVANTAGE)
                    modes.forEachIndexed { idx, mode ->
                        SegmentedButton(
                            selected = rollMode == mode,
                            onClick = { rollMode = mode },
                            shape = SegmentedButtonDefaults.itemShape(index = idx, count = modes.size),
                            label = {
                                Text(
                                    text = when (mode) {
                                        RollMode.DISADVANTAGE -> "Disadv"
                                        RollMode.NORMAL -> "Normal"
                                        RollMode.ADVANTAGE -> "Adv"
                                    },
                                    maxLines = 1,
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = totalDice > 0,
                onClick = {
                    val cleanCounts = counts.filterValues { it > 0 }
                    val finalName = name.trim().ifBlank {
                        RollEvaluator.formatExpression(cleanCounts, modifierInt)
                    }
                    onSave(
                        DicePreset(
                            id = initial?.id ?: UUID.randomUUID().toString(),
                            name = finalName,
                            diceCounts = cleanCounts,
                            modifier = modifierInt,
                            rollMode = rollMode
                        )
                    )
                }
            ) {
                Text("Speichern")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Abbrechen")
            }
        }
    )
}
