package com.lukasschwei.diceroller.model

import java.util.UUID

/**
 * Pure domain logic for expanding dice pools into physical 3D dice,
 * combining 2×d10 percentile pairs, evaluating Advantage/Disadvantage,
 * and formatting dice expressions.
 */
object RollEvaluator {

    const val MAX_LOGICAL_DICE_PER_GROUP = 20

    /**
     * Expands a logical dice pool into physical 3D die specs.
     * In Advantage/Disadvantage mode, the pool is duplicated across group 0 and group 1.
     */
    fun buildPhysicalDieSpecs(
        diceCounts: Map<DieType, Int>,
        rollMode: RollMode,
        d100Mode: D100Mode
    ): List<PhysicalDieSpec> {
        val clampedCounts = clampDiceCounts(diceCounts)
        if (clampedCounts.values.sum() == 0) return emptyList()

        val groupCount = if (rollMode == RollMode.NORMAL) 1 else 2
        val specs = mutableListOf<PhysicalDieSpec>()
        var nextPhysicalId = 0

        for (groupIndex in 0 until groupCount) {
            var logicalIndex = 0
            for (dieType in DieType.entries) {
                val count = clampedCounts[dieType] ?: 0
                repeat(count) {
                    if (dieType == DieType.D100 && d100Mode == D100Mode.TWO_D10) {
                        val tensId = nextPhysicalId++
                        val unitsId = nextPhysicalId++
                        specs.add(
                            PhysicalDieSpec(
                                physicalId = tensId,
                                groupIndex = groupIndex,
                                logicalIndex = logicalIndex,
                                logicalDieType = DieType.D100,
                                physicalKind = PhysicalDieKind.D10_TENS,
                                pairPartnerId = unitsId
                            )
                        )
                        specs.add(
                            PhysicalDieSpec(
                                physicalId = unitsId,
                                groupIndex = groupIndex,
                                logicalIndex = logicalIndex,
                                logicalDieType = DieType.D100,
                                physicalKind = PhysicalDieKind.D10_UNITS,
                                pairPartnerId = tensId
                            )
                        )
                    } else {
                        val kind = when (dieType) {
                            DieType.D4 -> PhysicalDieKind.D4
                            DieType.D6 -> PhysicalDieKind.D6
                            DieType.D8 -> PhysicalDieKind.D8
                            DieType.D10 -> PhysicalDieKind.D10
                            DieType.D12 -> PhysicalDieKind.D12
                            DieType.D20 -> PhysicalDieKind.D20
                            DieType.D100 -> PhysicalDieKind.D100
                        }
                        specs.add(
                            PhysicalDieSpec(
                                physicalId = nextPhysicalId++,
                                groupIndex = groupIndex,
                                logicalIndex = logicalIndex,
                                logicalDieType = dieType,
                                physicalKind = kind
                            )
                        )
                    }
                    logicalIndex++
                }
            }
        }
        return specs
    }

    /**
     * Clamps total logical dice per group to [MAX_LOGICAL_DICE_PER_GROUP] so 3D physics stays responsive.
     */
    fun clampDiceCounts(diceCounts: Map<DieType, Int>): Map<DieType, Int> {
        var remaining = MAX_LOGICAL_DICE_PER_GROUP
        val result = linkedMapOf<DieType, Int>()
        for (dieType in DieType.entries) {
            val requested = (diceCounts[dieType] ?: 0).coerceAtLeast(0)
            val accepted = requested.coerceAtMost(remaining)
            if (accepted > 0) {
                result[dieType] = accepted
                remaining -= accepted
            }
        }
        return result
    }

    /**
     * Combines a tens d10 (0, 10, ..., 90) and units d10 (0..9) into 1..100.
     * Standard tabletop rule: 00 + 0 = 100.
     */
    fun combinePercentileDice(tensValue: Int, unitsValue: Int): Int {
        val normalizedTens = ((tensValue / 10) % 10) * 10
        val normalizedUnits = unitsValue.mod(10)
        val sum = normalizedTens + normalizedUnits
        return if (sum == 0) 100 else sum
    }

    /**
     * Evaluates settled physical die results into a full [RollLogEntry].
     */
    fun evaluateSettledDice(
        specs: List<PhysicalDieSpec>,
        rolledValues: Map<Int, Int>,
        diceCounts: Map<DieType, Int>,
        modifier: Int,
        rollMode: RollMode,
        presetName: String?,
        timestampMillis: Long = System.currentTimeMillis(),
        id: String = UUID.randomUUID().toString()
    ): RollLogEntry {
        val specsByGroup = specs.groupBy { it.groupIndex }
        val groups = specsByGroup.keys.sorted().map { groupIdx ->
            val groupSpecs = specsByGroup[groupIdx].orEmpty()
            val byLogical = groupSpecs.groupBy { it.logicalIndex }
            val details = byLogical.keys.sorted().map { logicalIdx ->
                val parts = byLogical[logicalIdx].orEmpty()
                if (parts.size == 2) {
                    val tensSpec = parts.first { it.physicalKind == PhysicalDieKind.D10_TENS }
                    val unitsSpec = parts.first { it.physicalKind == PhysicalDieKind.D10_UNITS }
                    val tensVal = rolledValues[tensSpec.physicalId] ?: 0
                    val unitsVal = rolledValues[unitsSpec.physicalId] ?: 0
                    val combined = combinePercentileDice(tensVal, unitsVal)
                    DieRollDetail(
                        dieType = DieType.D100,
                        value = combined,
                        subValues = listOf(tensVal, unitsVal)
                    )
                } else {
                    val single = parts.first()
                    DieRollDetail(
                        dieType = single.logicalDieType,
                        value = rolledValues[single.physicalId] ?: 1
                    )
                }
            }
            RollGroupResult(
                groupIndex = groupIdx,
                dice = details,
                diceSum = details.sumOf { it.value }
            )
        }

        val keptGroupIndex = when {
            groups.isEmpty() -> 0
            rollMode == RollMode.ADVANTAGE && groups.size >= 2 -> {
                if (groups[1].diceSum > groups[0].diceSum) 1 else 0
            }
            rollMode == RollMode.DISADVANTAGE && groups.size >= 2 -> {
                if (groups[1].diceSum < groups[0].diceSum) 1 else 0
            }
            else -> 0
        }

        val keptGroup = groups.getOrNull(keptGroupIndex)
        val keptSum = keptGroup?.diceSum ?: 0
        val isSingleD20 = keptGroup != null &&
            keptGroup.dice.size == 1 &&
            keptGroup.dice.first().dieType == DieType.D20
        val keptD20Val = if (isSingleD20) keptGroup!!.dice.first().value else null
        val isNatCrit = keptD20Val == 1 || keptD20Val == 20
        val total = if (isNatCrit) keptD20Val!! else keptSum + modifier
        val expression = formatExpression(clampDiceCounts(diceCounts), modifier)

        return RollLogEntry(
            id = id,
            timestampMillis = timestampMillis,
            expression = expression,
            presetName = presetName,
            rollMode = rollMode,
            modifier = modifier,
            groups = groups,
            keptGroupIndex = keptGroupIndex,
            total = total,
            diceCounts = clampDiceCounts(diceCounts),
            modifierIgnoredForNatCrit = isNatCrit && modifier != 0
        )
    }

    /**
     * Formats dice counts and a fixed modifier into a compact expression like "2d6 + 1d8 + 4".
     */
    fun formatExpression(diceCounts: Map<DieType, Int>, modifier: Int): String {
        val parts = DieType.entries.mapNotNull { type ->
            val count = diceCounts[type] ?: 0
            if (count > 0) "${count}${type.label}" else null
        }
        val base = if (parts.isEmpty()) "0" else parts.joinToString(" + ")
        return when {
            modifier > 0 -> "$base + $modifier"
            modifier < 0 -> "$base - ${-modifier}"
            else -> base
        }
    }
}
