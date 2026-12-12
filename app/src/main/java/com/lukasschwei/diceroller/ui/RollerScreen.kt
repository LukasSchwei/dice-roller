package com.lukasschwei.diceroller.ui

import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.lukasschwei.diceroller.engine.DiceGLSurfaceView
import com.lukasschwei.diceroller.model.DieRollDetail
import com.lukasschwei.diceroller.model.DieType
import com.lukasschwei.diceroller.model.RollEvaluator
import com.lukasschwei.diceroller.model.RollLogEntry
import com.lukasschwei.diceroller.model.RollMode

private val Nat20Green = Color(0xFF22C55E)
private val Nat1Red = Color(0xFFEF4444)

/**
 * Full-screen minimalist Mighty Dice-inspired roller canvas with floating top icons,
 * clean typographic result display, Nat 1/20 screen edge glow, and compact bottom dice selector.
 */
@Composable
fun MinimalistRollerCanvas(
    glSurfaceView: DiceGLSurfaceView,
    diceCounts: Map<DieType, Int>,
    modifierValue: Int,
    rollMode: RollMode,
    activePresetName: String?,
    isRolling: Boolean,
    lastResult: RollLogEntry?,
    hasAvailableUpdate: Boolean,
    onOpenPresets: () -> Unit,
    onOpenLog: () -> Unit,
    onOpenSettings: () -> Unit,
    onAddDie: (DieType) -> Unit,
    onSetDieCount: (DieType, Int) -> Unit,
    onRemoveDieType: (DieType) -> Unit,
    onClearPool: () -> Unit,
    onAdjustModifier: (Int) -> Unit,
    onSetModifier: (Int) -> Unit,
    onSetRollMode: (RollMode) -> Unit,
    onSaveAsPreset: (String) -> Unit
) {
    var showSaveDialog by remember { mutableStateOf(false) }
    var showModifierDialog by remember { mutableStateOf(false) }
    var countDialogDie by remember { mutableStateOf<DieType?>(null) }
    val expression = RollEvaluator.formatExpression(diceCounts, modifierValue)
    val totalDice = diceCounts.values.sum()

    val natD20Value = remember(lastResult?.id, isRolling) {
        if (isRolling) null
        else singleD20Value(lastResult)?.takeIf { it == 1 || it == 20 }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // Layer 0: Seamless full-screen 3D boardless canvas
        AndroidView(
            factory = { glSurfaceView },
            modifier = Modifier.fillMaxSize()
        )

        // Layer 0.5: Non-touch-blocking Nat 1 / Nat 20 screen edge glow
        NatCritEdgeGlow(
            resultId = lastResult?.id,
            natValue = natD20Value
        )

        // Layer 1: Minimalist floating HUD
        Column(modifier = Modifier.fillMaxSize()) {
            // Top bar: Presets (left), Log & Settings (right)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onOpenPresets) {
                    Icon(
                        imageVector = Icons.Default.Bookmarks,
                        contentDescription = "Presets",
                        tint = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.85f)
                    )
                }

                Spacer(modifier = Modifier.weight(1f))

                IconButton(onClick = onOpenLog) {
                    Icon(
                        imageVector = Icons.Default.History,
                        contentDescription = "Log",
                        tint = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.85f)
                    )
                }

                IconButton(onClick = onOpenSettings) {
                    BadgedBox(
                        badge = {
                            if (hasAvailableUpdate) {
                                Badge()
                            }
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = "Einstellungen",
                            tint = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.85f)
                        )
                    }
                }
            }

            // Center-top floating typographic result (no heavy box)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                androidx.compose.animation.AnimatedVisibility(
                    visible = lastResult != null && !isRolling,
                    enter = fadeIn(),
                    exit = fadeOut()
                ) {
                    lastResult?.let { result ->
                        MinimalistResultHeader(result = result)
                    }
                }

                if (lastResult == null && !isRolling) {
                    Text(
                        text = "Tippen oder wischen zum Würfeln",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.45f)
                    )
                }
            }

            // Middle open space: touches pass directly through to DiceGLSurfaceView
            Spacer(modifier = Modifier.weight(1f))

            // Bottom floating minimalist control bar
            MinimalistBottomControls(
                diceCounts = diceCounts,
                modifierValue = modifierValue,
                rollMode = rollMode,
                isRolling = isRolling,
                onAddDie = onAddDie,
                onDoubleClickDie = { die -> countDialogDie = die },
                onRemoveDieType = onRemoveDieType,
                onClearPool = onClearPool,
                onAdjustModifier = onAdjustModifier,
                onClickModifier = { showModifierDialog = true },
                onSetRollMode = onSetRollMode,
                onOpenSavePreset = { showSaveDialog = true }
            )
        }
    }

    if (showSaveDialog) {
        SavePresetQuickDialog(
            expression = expression,
            onDismiss = { showSaveDialog = false },
            onConfirm = { name ->
                onSaveAsPreset(name)
                showSaveDialog = false
            }
        )
    }

    if (showModifierDialog) {
        ModifierInputDialog(
            currentModifier = modifierValue,
            onDismiss = { showModifierDialog = false },
            onConfirm = { newMod ->
                onSetModifier(newMod)
                showModifierDialog = false
            }
        )
    }

    countDialogDie?.let { die ->
        val currentForDie = diceCounts[die] ?: 0
        DieCountInputDialog(
            dieType = die,
            currentCount = currentForDie,
            maxForDie = RollEvaluator.MAX_DICE_PER_TYPE,
            onDismiss = { countDialogDie = null },
            onConfirm = { newCount ->
                onSetDieCount(die, newCount)
                countDialogDie = null
            }
        )
    }
}

private fun singleD20Value(result: RollLogEntry?): Int? {
    val keptGroup = result?.groups?.getOrNull(result.keptGroupIndex) ?: return null
    if (keptGroup.dice.size != 1) return null
    val onlyDie = keptGroup.dice.first()
    return if (onlyDie.dieType == DieType.D20) onlyDie.value else null
}

@Composable
private fun NatCritEdgeGlow(
    resultId: String?,
    natValue: Int?
) {
    val alpha = remember { Animatable(0f) }
    val glowColor = when (natValue) {
        20 -> Nat20Green
        1 -> Nat1Red
        else -> Color.Transparent
    }

    LaunchedEffect(resultId, natValue) {
        if (natValue == 20 || natValue == 1) {
            alpha.snapTo(0f)
            alpha.animateTo(0.78f, animationSpec = tween(durationMillis = 220))
            alpha.animateTo(0.55f, animationSpec = tween(durationMillis = 350))
            alpha.animateTo(0f, animationSpec = tween(durationMillis = 1300))
        } else {
            alpha.snapTo(0f)
        }
    }

    val currentAlpha = alpha.value
    if (currentAlpha > 0.005f && glowColor != Color.Transparent) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val edgeThick = minOf(w, h) * 0.24f
            val c = glowColor.copy(alpha = currentAlpha * 0.65f)
            val clear = glowColor.copy(alpha = 0f)

            // Top edge
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(c, clear),
                    startY = 0f,
                    endY = edgeThick
                ),
                topLeft = Offset.Zero,
                size = Size(w, edgeThick)
            )
            // Bottom edge
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(clear, c),
                    startY = h - edgeThick,
                    endY = h
                ),
                topLeft = Offset(0f, h - edgeThick),
                size = Size(w, edgeThick)
            )
            // Left edge
            drawRect(
                brush = Brush.horizontalGradient(
                    colors = listOf(c, clear),
                    startX = 0f,
                    endX = edgeThick
                ),
                topLeft = Offset.Zero,
                size = Size(edgeThick, h)
            )
            // Right edge
            drawRect(
                brush = Brush.horizontalGradient(
                    colors = listOf(clear, c),
                    startX = w - edgeThick,
                    endX = w
                ),
                topLeft = Offset(w - edgeThick, 0f),
                size = Size(edgeThick, h)
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MinimalistResultHeader(result: RollLogEntry) {
    val keptD20Val = singleD20Value(result)

    Column(
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "${result.total}",
                fontSize = 58.sp,
                fontWeight = FontWeight.Light,
                color = when (keptD20Val) {
                    20 -> Nat20Green
                    1 -> Nat1Red
                    else -> MaterialTheme.colorScheme.onBackground
                }
            )
            if (keptD20Val == 20) {
                BadgePill(text = "NAT 20", color = Nat20Green)
            } else if (keptD20Val == 1) {
                BadgePill(text = "NAT 1", color = Nat1Red)
            } else if (result.rollMode != RollMode.NORMAL) {
                BadgePill(
                    text = result.rollMode.shortLabel,
                    color = if (result.rollMode == RollMode.ADVANTAGE) {
                        MaterialTheme.colorScheme.secondary
                    } else {
                        MaterialTheme.colorScheme.error
                    }
                )
            }
        }

        val breakdownText = buildAnnotatedString {
            var first = true
            result.groups.forEachIndexed { idx, group ->
                val isDropped = result.groups.size > 1 && idx != result.keptGroupIndex
                group.dice.forEach { die ->
                    if (!first) append("  ·  ")
                    first = false
                    val valText = if (die.subValues != null && die.subValues.size == 2) {
                        val tStr = if (die.subValues[0] == 0) "00" else die.subValues[0].toString()
                        "${die.dieType.label}: $tStr+${die.subValues[1]}=${die.value}"
                    } else {
                        "${die.dieType.label}: ${die.value}"
                    }
                    if (isDropped) {
                        withStyle(
                            SpanStyle(
                                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.4f),
                                textDecoration = TextDecoration.LineThrough
                            )
                        ) {
                            append(valText)
                        }
                    } else {
                        withStyle(
                            SpanStyle(
                                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.78f),
                                fontWeight = FontWeight.Medium
                            )
                        ) {
                            append(valText)
                        }
                    }
                }
            }
            if (result.modifier != 0) {
                val modText = if (result.modifier > 0) "+${result.modifier}" else "${result.modifier}"
                append("  ·  ")
                if (result.modifierIgnoredForNatCrit) {
                    withStyle(
                        SpanStyle(
                            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.4f),
                            textDecoration = TextDecoration.LineThrough
                        )
                    ) {
                        append(modText)
                    }
                } else {
                    withStyle(
                        SpanStyle(
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold
                        )
                    ) {
                        append(modText)
                    }
                }
            }
        }

        FlowRow(
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = breakdownText,
                style = MaterialTheme.typography.bodySmall,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MinimalistBottomControls(
    diceCounts: Map<DieType, Int>,
    modifierValue: Int,
    rollMode: RollMode,
    isRolling: Boolean,
    onAddDie: (DieType) -> Unit,
    onDoubleClickDie: (DieType) -> Unit,
    onRemoveDieType: (DieType) -> Unit,
    onClearPool: () -> Unit,
    onAdjustModifier: (Int) -> Unit,
    onClickModifier: () -> Unit,
    onSetRollMode: (RollMode) -> Unit,
    onOpenSavePreset: () -> Unit
) {
    val totalDice = diceCounts.values.sum()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Compact utility row: DIS / Normal / ADV toggle + Fixwert chip + Save & Clear
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.78f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
            ) {
                Row(
                    modifier = Modifier.padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    listOf(
                        RollMode.DISADVANTAGE to "DIS",
                        RollMode.NORMAL to "Normal",
                        RollMode.ADVANTAGE to "ADV"
                    ).forEach { (mode, label) ->
                        val selected = rollMode == mode
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(16.dp))
                                .background(
                                    if (selected) MaterialTheme.colorScheme.primaryContainer
                                    else Color.Transparent
                                )
                                .clickable(enabled = !isRolling) { onSetRollMode(mode) }
                                .padding(horizontal = 9.dp, vertical = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.78f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .clickable { onAdjustModifier(-1) },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Default.Remove,
                            contentDescription = "Fixwert minus",
                            modifier = Modifier.size(14.dp),
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    val modStr = if (modifierValue >= 0) "+$modifierValue" else "$modifierValue"
                    Text(
                        text = modStr,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (modifierValue != 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onClickModifier() }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .clickable { onAdjustModifier(1) },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Default.Add,
                            contentDescription = "Fixwert plus",
                            modifier = Modifier.size(14.dp),
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.weight(1f))

            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.78f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
            ) {
                IconButton(
                    onClick = onOpenSavePreset,
                    enabled = totalDice > 0 && !isRolling,
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        Icons.Default.BookmarkAdd,
                        contentDescription = "Als Preset speichern",
                        modifier = Modifier.size(17.dp),
                        tint = if (totalDice > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                    )
                }
            }

            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.78f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
            ) {
                IconButton(
                    onClick = onClearPool,
                    enabled = (totalDice > 0 || modifierValue != 0) && !isRolling,
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        Icons.Default.Close,
                        contentDescription = "Auswahl leeren",
                        modifier = Modifier.size(17.dp),
                        tint = if (totalDice > 0 || modifierValue != 0) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                        }
                    )
                }
            }
        }

        // Single clean row of minimalist die pills (tap +1, double-tap count input, long-press clear)
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.80f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.22f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                for (die in DieType.entries) {
                    val count = diceCounts[die] ?: 0
                    val selected = count > 0
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(
                                if (selected) MaterialTheme.colorScheme.primaryContainer
                                else Color.Transparent
                            )
                            .border(
                                width = if (selected) 1.dp else 0.dp,
                                color = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.6f) else Color.Transparent,
                                shape = RoundedCornerShape(16.dp)
                            )
                            .combinedClickable(
                                enabled = !isRolling,
                                onClick = { onAddDie(die) },
                                onDoubleClick = { onDoubleClickDie(die) },
                                onLongClick = { onRemoveDieType(die) }
                            )
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            if (count > 0) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .defaultMinSize(minWidth = 20.dp, minHeight = 14.dp)
                                        .clip(RoundedCornerShape(50))
                                        .background(MaterialTheme.colorScheme.primary)
                                        .padding(horizontal = 5.dp, vertical = 1.dp)
                                ) {
                                    Text(
                                        text = "$count",
                                        style = TextStyle(
                                            fontSize = 10.sp,
                                            lineHeight = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            textAlign = TextAlign.Center,
                                            platformStyle = PlatformTextStyle(includeFontPadding = false)
                                        ),
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        maxLines = 1
                                    )
                                }
                                Spacer(modifier = Modifier.height(2.dp))
                            }
                            Text(
                                text = die.label,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DieCountInputDialog(
    dieType: DieType,
    currentCount: Int,
    maxForDie: Int,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit
) {
    val initialVal = if (currentCount > 0) currentCount else 1.coerceAtMost(maxForDie)
    var countInt by remember { mutableIntStateOf(initialVal) }
    var countText by remember { mutableStateOf(initialVal.toString()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Anzahl ${dieType.label}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Maximal $maxForDie (0 zum Entfernen)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    FilledTonalIconButton(
                        onClick = {
                            countInt = (countInt - 1).coerceIn(0, maxForDie)
                            countText = countInt.toString()
                        },
                        enabled = countInt > 0
                    ) {
                        Icon(Icons.Default.Remove, contentDescription = "Weniger")
                    }

                    OutlinedTextField(
                        value = countText,
                        onValueChange = { raw ->
                            val digits = raw.filter { it.isDigit() }
                            countText = digits
                            countInt = (digits.toIntOrNull() ?: 0).coerceIn(0, maxForDie)
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )

                    FilledTonalIconButton(
                        onClick = {
                            countInt = (countInt + 1).coerceIn(0, maxForDie)
                            countText = countInt.toString()
                        },
                        enabled = countInt < maxForDie
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "Mehr")
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(countInt) }) {
                Text("Übernehmen")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Abbrechen")
            }
        }
    )
}

@Composable
private fun ModifierInputDialog(
    currentModifier: Int,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit
) {
    var modInt by remember { mutableIntStateOf(currentModifier.coerceIn(-999, 999)) }
    var modText by remember { mutableStateOf(modInt.toString()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Fixwert eingeben") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    FilledTonalIconButton(
                        onClick = {
                            modInt = (modInt - 1).coerceIn(-999, 999)
                            modText = modInt.toString()
                        },
                        enabled = modInt > -999
                    ) {
                        Icon(Icons.Default.Remove, contentDescription = "Minus")
                    }

                    OutlinedTextField(
                        value = modText,
                        onValueChange = { raw ->
                            val filtered = raw.filterIndexed { idx, ch ->
                                ch.isDigit() || (idx == 0 && (ch == '-' || ch == '+'))
                            }
                            modText = filtered
                            modInt = filtered.toIntOrNull()?.coerceIn(-999, 999) ?: 0
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )

                    FilledTonalIconButton(
                        onClick = {
                            modInt = (modInt + 1).coerceIn(-999, 999)
                            modText = modInt.toString()
                        },
                        enabled = modInt < 999
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "Plus")
                    }
                }
                if (modInt != 0) {
                    TextButton(
                        onClick = {
                            modInt = 0
                            modText = "0"
                        }
                    ) {
                        Text("Auf 0 zurücksetzen")
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(modInt) }) {
                Text("Übernehmen")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Abbrechen")
            }
        }
    )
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
        color = color.copy(alpha = 0.18f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.6f))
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
