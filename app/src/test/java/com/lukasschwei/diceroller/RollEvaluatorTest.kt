package com.lukasschwei.diceroller

import com.lukasschwei.diceroller.model.D100Mode
import com.lukasschwei.diceroller.model.DieType
import com.lukasschwei.diceroller.model.PhysicalDieKind
import com.lukasschwei.diceroller.model.RollEvaluator
import com.lukasschwei.diceroller.model.RollMode
import org.junit.Assert.assertEquals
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
}
