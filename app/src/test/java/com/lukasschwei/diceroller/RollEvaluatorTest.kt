package com.lukasschwei.diceroller

import com.lukasschwei.diceroller.model.D100Mode
import com.lukasschwei.diceroller.model.DieType
import com.lukasschwei.diceroller.model.PhysicalDieKind
import com.lukasschwei.diceroller.model.RollEvaluator
import com.lukasschwei.diceroller.model.RollMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RollEvaluatorTest {

    @Test
    fun combinePercentileDiceHandlesAllCases() {
        assertEquals(100, RollEvaluator.combinePercentileDice(0, 0))
        assertEquals(5, RollEvaluator.combinePercentileDice(0, 5))
        assertEquals(30, RollEvaluator.combinePercentileDice(30, 0))
        assertEquals(47, RollEvaluator.combinePercentileDice(40, 7))
        assertEquals(99, RollEvaluator.combinePercentileDice(90, 9))
    }

    @Test
    fun d100ExpansionRespectsSettingsMode() {
        val pool = mapOf(DieType.D100 to 1, DieType.D6 to 1)
        val singleSpecs = RollEvaluator.buildPhysicalDieSpecs(pool, RollMode.NORMAL, D100Mode.SINGLE_D100)
        assertEquals(2, singleSpecs.size)
        assertEquals(1, singleSpecs.count { it.physicalKind == PhysicalDieKind.D100 })

        val twoD10Specs = RollEvaluator.buildPhysicalDieSpecs(pool, RollMode.NORMAL, D100Mode.TWO_D10)
        assertEquals(3, twoD10Specs.size)
        assertEquals(1, twoD10Specs.count { it.physicalKind == PhysicalDieKind.D10_TENS })
        assertEquals(1, twoD10Specs.count { it.physicalKind == PhysicalDieKind.D10_UNITS })
    }

    @Test
    fun advantageAndDisadvantageWithModifierEvaluateCorrectly() {
        val pool = mapOf(DieType.D20 to 1, DieType.D6 to 1)
        val advSpecs = RollEvaluator.buildPhysicalDieSpecs(pool, RollMode.ADVANTAGE, D100Mode.SINGLE_D100)
        assertEquals(4, advSpecs.size)

        // Group 0: d20=8, d6=3 (sum 11). Group 1: d20=17, d6=5 (sum 22).
        val rolled = mapOf(
            advSpecs[0].physicalId to 8,
            advSpecs[1].physicalId to 3,
            advSpecs[2].physicalId to 17,
            advSpecs[3].physicalId to 5
        )

        val advResult = RollEvaluator.evaluateSettledDice(
            specs = advSpecs,
            rolledValues = rolled,
            diceCounts = pool,
            modifier = 4,
            rollMode = RollMode.ADVANTAGE,
            presetName = "Test"
        )
        assertEquals(1, advResult.keptGroupIndex)
        assertEquals(26, advResult.total)

        val disResult = RollEvaluator.evaluateSettledDice(
            specs = advSpecs,
            rolledValues = rolled,
            diceCounts = pool,
            modifier = -2,
            rollMode = RollMode.DISADVANTAGE,
            presetName = null
        )
        assertEquals(0, disResult.keptGroupIndex)
        assertEquals(9, disResult.total)
    }

    @Test
    fun twoD10EvaluationStoresSubValuesAndTotal() {
        val pool = mapOf(DieType.D100 to 1)
        val specs = RollEvaluator.buildPhysicalDieSpecs(pool, RollMode.NORMAL, D100Mode.TWO_D10)
        val tensSpec = specs.first { it.physicalKind == PhysicalDieKind.D10_TENS }
        val unitsSpec = specs.first { it.physicalKind == PhysicalDieKind.D10_UNITS }

        val res = RollEvaluator.evaluateSettledDice(
            specs = specs,
            rolledValues = mapOf(tensSpec.physicalId to 0, unitsSpec.physicalId to 0),
            diceCounts = pool,
            modifier = 5,
            rollMode = RollMode.NORMAL,
            presetName = "Prozent"
        )
        assertEquals(105, res.total)
        assertEquals(listOf(0, 0), res.groups.first().dice.first().subValues)
        assertEquals(100, res.groups.first().dice.first().value)
    }

    @Test
    fun formatExpressionHandlesPositiveNegativeAndZeroModifiers() {
        assertEquals(
            "2d6 + 1d8 + 4",
            RollEvaluator.formatExpression(mapOf(DieType.D6 to 2, DieType.D8 to 1), 4)
        )
        assertEquals(
            "1d20 - 2",
            RollEvaluator.formatExpression(mapOf(DieType.D20 to 1), -2)
        )
        assertEquals(
            "1d100",
            RollEvaluator.formatExpression(mapOf(DieType.D100 to 1), 0)
        )
    }

    @Test
    fun singleD20Nat1AndNat20IgnoreFixedModifierAcrossModes() {
        val singleD20 = mapOf(DieType.D20 to 1)

        // Normal: Nat 20 ignores +5 -> total = 20
        val normalSpecs = RollEvaluator.buildPhysicalDieSpecs(singleD20, RollMode.NORMAL, D100Mode.SINGLE_D100)
        val normal20 = RollEvaluator.evaluateSettledDice(
            specs = normalSpecs,
            rolledValues = mapOf(normalSpecs[0].physicalId to 20),
            diceCounts = singleD20,
            modifier = 5,
            rollMode = RollMode.NORMAL,
            presetName = null
        )
        assertEquals(20, normal20.total)
        assertTrue(normal20.modifierIgnoredForNatCrit)

        // Normal: Nat 1 ignores +5 -> total = 1
        val normal1 = RollEvaluator.evaluateSettledDice(
            specs = normalSpecs,
            rolledValues = mapOf(normalSpecs[0].physicalId to 1),
            diceCounts = singleD20,
            modifier = 5,
            rollMode = RollMode.NORMAL,
            presetName = null
        )
        assertEquals(1, normal1.total)
        assertTrue(normal1.modifierIgnoredForNatCrit)

        // Normal: 15 keeps +5 -> total = 20, modifier NOT ignored
        val normal15 = RollEvaluator.evaluateSettledDice(
            specs = normalSpecs,
            rolledValues = mapOf(normalSpecs[0].physicalId to 15),
            diceCounts = singleD20,
            modifier = 5,
            rollMode = RollMode.NORMAL,
            presetName = null
        )
        assertEquals(20, normal15.total)
        assertFalse(normal15.modifierIgnoredForNatCrit)

        // Advantage: (7, 20) + 5 -> total = 20
        val advSpecs = RollEvaluator.buildPhysicalDieSpecs(singleD20, RollMode.ADVANTAGE, D100Mode.SINGLE_D100)
        val adv20 = RollEvaluator.evaluateSettledDice(
            specs = advSpecs,
            rolledValues = mapOf(advSpecs[0].physicalId to 7, advSpecs[1].physicalId to 20),
            diceCounts = singleD20,
            modifier = 5,
            rollMode = RollMode.ADVANTAGE,
            presetName = null
        )
        assertEquals(20, adv20.total)
        assertTrue(adv20.modifierIgnoredForNatCrit)

        // Disadvantage: (14, 1) + 5 -> total = 1
        val dis1 = RollEvaluator.evaluateSettledDice(
            specs = advSpecs,
            rolledValues = mapOf(advSpecs[0].physicalId to 14, advSpecs[1].physicalId to 1),
            diceCounts = singleD20,
            modifier = 5,
            rollMode = RollMode.DISADVANTAGE,
            presetName = null
        )
        assertEquals(1, dis1.total)
        assertTrue(dis1.modifierIgnoredForNatCrit)

        // Multi-dice (1d20 + 1d4 + 5) with d20=20, d4=3 still adds modifier -> 28
        val multiPool = mapOf(DieType.D20 to 1, DieType.D4 to 1)
        val multiSpecs = RollEvaluator.buildPhysicalDieSpecs(multiPool, RollMode.NORMAL, D100Mode.SINGLE_D100)
        val multiRes = RollEvaluator.evaluateSettledDice(
            specs = multiSpecs,
            rolledValues = mapOf(multiSpecs[0].physicalId to 3, multiSpecs[1].physicalId to 20),
            diceCounts = multiPool,
            modifier = 5,
            rollMode = RollMode.NORMAL,
            presetName = null
        )
        assertEquals(28, multiRes.total)
        assertFalse(multiRes.modifierIgnoredForNatCrit)
    }

    @Test
    fun clampDiceCountsAllows100PerDieTypeIndependently() {
        val clamped = RollEvaluator.clampDiceCounts(
            mapOf(
                DieType.D6 to 100,
                DieType.D20 to 120,
                DieType.D4 to 0,
                DieType.D100 to 50
            )
        )
        assertEquals(100, clamped[DieType.D6])
        assertEquals(100, clamped[DieType.D20])
        assertEquals(null, clamped[DieType.D4])
        assertEquals(50, clamped[DieType.D100])
    }
}
