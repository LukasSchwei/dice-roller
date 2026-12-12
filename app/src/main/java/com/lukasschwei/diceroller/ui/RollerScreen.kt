package com.lukasschwei.diceroller.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.lukasschwei.diceroller.engine.DiceGLSurfaceView
import com.lukasschwei.diceroller.model.DieRollDetail
import com.lukasschwei.diceroller.model.DieType
import com.lukasschwei.diceroller.model.RollEvaluator
import com.lukasschwei.diceroller.model.RollLogEntry
import com.lukasschwei.diceroller.model.RollMode

@Composable
fun RollerTrayAndControls(
    glSurfaceView: DiceGLSurfaceView,
    diceCounts: Map<DieType, Int>,
    modifierValue: Int,
    rollMode: RollMode,
    activePresetName: String?,
    isRolling: Boolean,
    lastResult: RollLogEntry?,
    onAddDie: (DieType) -> Unit,
    onDecrementDie: (DieType) -> Unit,
    onRemoveDieType: (DieType) -> Unit,
    onClearPool: () -> Unit,
    onAdjustModifier: (Int) -> Unit,
    onSetRollMode: (RollMode) -> Unit,
    onRoll: () -> Unit,
    onSaveAsPreset: (String) -> Unit
) {
    var showSaveDialog by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize()) {
        // 3D OpenGL ES Tray viewport with floating result HUD
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            AndroidView(
                factory = { glSurfaceView },
                modifier = Modifier.fillMaxSize()
            )

            // Floating HUD at top of tray
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                AnimatedVisibility(
                    visible = lastResult != null && !isRolling,
                    enter = fadeIn(),
                    exit = fadeOut()
                ) {
                    lastResult?.let { result ->
                        RollResultHud(result = result)
                    }
                }

                if (isRolling) {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                        tonalElevation = 4.dp
                    ) {
                        Text(
                            text = "Würfelt…",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                        )
                    }
                } else if (lastResult == null) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f)
                    ) {
                        Text(
                            text = if (activePresetName != null) {
                                "Preset: $activePresetName · Wischen oder Würfeln tippen"
                            } else {
                                "Wischen zum Werfen oder Würfeln tippen"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }

        // Bottom Compact Control Dock
        RollerControlDock(
            diceCounts = diceCounts,
            modifierValue = modifierValue,
            rollMode = rollMode,
            isRolling = isRolling,
            onAddDie = onAddDie,
            onDecrementDie = onDecrementDie,
            onRemoveDieType = onRemoveDieType,
            onClearPool = onClearPool,
            onAdjustModifier = onAdjustModifier,
            onSetRollMode = onSetRollMode,
            onRoll = onRoll,
            onOpenSavePreset = { showSaveDialog = true }
        )
    }

    if (showSaveDialog) {
        SavePresetQuickDialog(
            expression = RollEvaluator.formatExpression(diceCounts, modifierValue),
            onDismiss = { showSaveDialog = false },
            onConfirm = { name ->
                onSaveAsPreset(name)
                showSaveDialog = false
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RollResultHud(result: RollLogEntry) {
    val isSingleD20 = result.groups.getOrNull(result.keptGroupIndex)?.dice?.let {
        it.size == 1 && it.first().dieType == DieType.D20
    } == true
    val keptD20Val = if (isSingleD20) {
        result.groups[result.keptGroupIndex].dice.first().value
    } else null

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.90f),
        border = BorderStroke(
            1.dp,
            when (keptD20Val) {
                20 -> Color(0xFFE5B94E)
                1 -> MaterialTheme.colorScheme.error
                else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)
            }
        ),
        tonalElevation = 6.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "${result.total}",
                    fontSize = 32.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.primary
                )

                Column {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = result.presetName ?: result.expression,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (result.rollMode != RollMode.NORMAL) {
                            BadgePill(
                                text = result.rollMode.shortLabel,
                                color = if (result.rollMode == RollMode.ADVANTAGE) {
                                    MaterialTheme.colorScheme.secondary
                                } else {
                                    MaterialTheme.colorScheme.error
                                }
                            )
                        }
                        if (keptD20Val == 20) {
                            BadgePill(text = "NAT 20!", color = Color(0xFFD4A024))
                        } else if (keptD20Val == 1) {
                            BadgePill(text = "NAT 1", color = MaterialTheme.colorScheme.error)
                        }
                    }

                    if (result.presetName != null) {
                        Text(
                            text = result.expression,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                result.groups.forEachIndexed { idx, group ->
                    val isDropped = result.groups.size > 1 && idx != result.keptGroupIndex
                    group.dice.forEach { die ->
                        DieValueChip(die = die, isDropped = isDropped)
                    }
                }
                if (result.modifier != 0) {
                    val modText = if (result.modifier > 0) "+${result.modifier}" else "${result.modifier}"
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Text(
                            text = modText,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun DieValueChip(die: DieRollDetail, isDropped: Boolean) {
    val label = if (die.subValues != null && die.subValues.size == 2) {
        val tStr = if (die.subValues[0] == 0) "00" else die.subValues[0].toString()
        "${die.dieType.label}: $tStr+${die.subValues[1]}=${die.value}"
    } else {
        "${die.dieType.label}: ${die.value}"
    }
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (isDropped) {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant
        }
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (isDropped) {
                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
            } else {
                MaterialTheme.colorScheme.onSurface
            },
            textDecoration = if (isDropped) TextDecoration.LineThrough else TextDecoration.None,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

@Composable
fun BadgePill(text: String, color: Color) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = color.copy(alpha = 0.22f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.7f))
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = color,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RollerControlDock(
    diceCounts: Map<DieType, Int>,
    modifierValue: Int,
    rollMode: RollMode,
    isRolling: Boolean,
    onAddDie: (DieType) -> Unit,
    onDecrementDie: (DieType) -> Unit,
    onRemoveDieType: (DieType) -> Unit,
    onClearPool: () -> Unit,
    onAdjustModifier: (Int) -> Unit,
    onSetRollMode: (RollMode) -> Unit,
    onRoll: () -> Unit,
    onOpenSavePreset: () -> Unit
) {
    val totalDice = diceCounts.values.sum()
    val expression = RollEvaluator.formatExpression(diceCounts, modifierValue)

    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 4.dp,
        shadowElevation = 8.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // 1. Die selector row (d4 .. d100)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                for (die in DieType.entries) {
                    val count = diceCounts[die] ?: 0
                    BadgedBox(
                        badge = {
                            if (count > 0) {
                                Badge(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                ) {
                                    Text("$count", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(width = 50.dp, height = 42.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(
                                        if (count > 0) {
                                            MaterialTheme.colorScheme.primaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.surfaceVariant
                                        }
                                    )
                                    .border(
                                        width = if (count > 0) 1.5.dp else 1.dp,
                                        color = if (count > 0) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                                        },
                                        shape = RoundedCornerShape(12.dp)
                                    )
                                    .combinedClickable(
                                        enabled = !isRolling,
                                        onClick = { onAddDie(die) },
                                        onLongClick = { onRemoveDieType(die) }
                                    )
                            ) {
                                Text(
                                    text = die.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = if (count > 0) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    }
                                )
                            }
                            if (count > 0) {
                                TextButton(
                                    onClick = { onDecrementDie(die) },
                                    enabled = !isRolling,
                                    contentPadding = PaddingValues(0.dp),
                                    modifier = Modifier.height(20.dp)
                                ) {
                                    Text("-1", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }
            }

            // 2. Fixed modifier + Quick preset save + Clear
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "Fixwert:",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FilledTonalIconButton(
                        onClick = { onAdjustModifier(-1) },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(Icons.Default.Remove, contentDescription = "Minus", modifier = Modifier.size(16.dp))
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        val modStr = if (modifierValue >= 0) "+$modifierValue" else "$modifierValue"
                        Text(
                            text = modStr,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                    FilledTonalIconButton(
                        onClick = { onAdjustModifier(1) },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "Plus", modifier = Modifier.size(16.dp))
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    IconButton(
                        onClick = onOpenSavePreset,
                        enabled = totalDice > 0 && !isRolling
                    ) {
                        Icon(
                            Icons.Default.BookmarkAdd,
                            contentDescription = "Als Preset speichern",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    IconButton(
                        onClick = onClearPool,
                        enabled = (totalDice > 0 || modifierValue != 0) && !isRolling
                    ) {
                        Icon(
                            Icons.Default.DeleteSweep,
                            contentDescription = "Auswahl leeren"
                        )
                    }
                }
            }

            // 3. Advantage / Normal / Disadvantage segmented row
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                val modes = listOf(RollMode.DISADVANTAGE, RollMode.NORMAL, RollMode.ADVANTAGE)
                modes.forEachIndexed { idx, mode ->
                    SegmentedButton(
                        selected = rollMode == mode,
                        onClick = { onSetRollMode(mode) },
                        enabled = !isRolling,
                        shape = SegmentedButtonDefaults.itemShape(index = idx, count = modes.size),
                        label = {
                            Text(
                                text = when (mode) {
                                    RollMode.DISADVANTAGE -> "Disadvantage"
                                    RollMode.NORMAL -> "Normal"
                                    RollMode.ADVANTAGE -> "Advantage"
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    )
                }
            }

            // 4. Primary Roll button
            Button(
                onClick = onRoll,
                enabled = totalDice > 0 && !isRolling,
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(vertical = 12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.Casino, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (totalDice > 0) "Würfeln ($expression)" else "Würfel wählen",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun SavePresetQuickDialog(
    expression: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Als Preset speichern") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Kombination: $expression",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Preset-Name") },
                    placeholder = { Text("z.B. Feuerball oder Angriff +5") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(name) }) {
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
