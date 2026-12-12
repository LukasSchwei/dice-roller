package com.lukasschwei.diceroller

import com.lukasschwei.diceroller.engine.DicePhysicsEngine
import com.lukasschwei.diceroller.model.D100Mode
import com.lukasschwei.diceroller.model.DieType
import com.lukasschwei.diceroller.model.RollEvaluator
import com.lukasschwei.diceroller.model.RollMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class DicePhysicsEngineTest {

    @Test
    fun multiDiceRollSettlesWithinTrayAndProducesValidValues() {
        val engine = DicePhysicsEngine(Random(2026))
        engine.setTrayBounds(halfWidth = 3.2f, halfDepth = 4.0f)

        val pool = mapOf(
            DieType.D4 to 1,
            DieType.D6 to 2,
            DieType.D8 to 1,
            DieType.D10 to 1,
            DieType.D12 to 1,
            DieType.D20 to 1,
            DieType.D100 to 1
        )
        val specs = RollEvaluator.buildPhysicalDieSpecs(pool, RollMode.NORMAL, D100Mode.SINGLE_D100)

        var settledMap: Map<Int, Int>? = null
        engine.onAllSettled = { settledMap = it }
        engine.throwDice(specs, flickX = 1.2f, flickZ = -0.8f)

        // Simulate up to 4.5 seconds at 60 FPS
        repeat(270) {
            if (engine.isRolling) {
                engine.step(1f / 60f)
            }
        }

        assertFalse("Dice did not settle in time", engine.isRolling)
        val results = settledMap ?: error("onAllSettled callback did not fire")
        assertEquals(specs.size, results.size)

        for (body in engine.bodies) {
            assertTrue(body.position.x.isFinite() && body.position.y.isFinite() && body.position.z.isFinite())
            assertTrue(body.orientation.w.isFinite() && body.orientation.x.isFinite())
            assertTrue(body.position.x in -3.25f..3.25f)
            assertTrue(body.position.z in -4.05f..4.05f)
            val v = results[body.spec.physicalId]!!
            assertTrue("Value $v out of range for ${body.spec.logicalDieType}", v in 1..body.spec.logicalDieType.sides)
        }
    }

    @Test
    fun twoD10PercentileRollSettlesWithValidTensAndUnits() {
        val engine = DicePhysicsEngine(Random(99))
        engine.setTrayBounds(halfWidth = 3.0f, halfDepth = 3.8f)
        val specs = RollEvaluator.buildPhysicalDieSpecs(
            mapOf(DieType.D100 to 1),
            RollMode.ADVANTAGE,
            D100Mode.TWO_D10
        )
        assertEquals(4, specs.size)

        var settledMap: Map<Int, Int>? = null
        engine.onAllSettled = { settledMap = it }
        engine.throwDice(specs)

        repeat(270) {
            if (engine.isRolling) engine.step(1f / 60f)
        }

        assertFalse(engine.isRolling)
        val results = settledMap!!
        val entry = RollEvaluator.evaluateSettledDice(
            specs = specs,
            rolledValues = results,
            diceCounts = mapOf(DieType.D100 to 1),
            modifier = 0,
            rollMode = RollMode.ADVANTAGE,
            presetName = null
        )
        assertEquals(2, entry.groups.size)
        assertTrue(entry.total in 1..100)
    }

    @Test
    fun hundredDiceScaleDownSettleCleanlyAndStayInBounds() {
        val engine = DicePhysicsEngine(Random(777))
        engine.setTrayBounds(halfWidth = 3.1f, halfDepth = 3.8f)

        val specs = RollEvaluator.buildPhysicalDieSpecs(
            mapOf(DieType.D6 to 100),
            RollMode.NORMAL,
            D100Mode.SINGLE_D100
        )
        assertEquals(100, specs.size)

        var settledMap: Map<Int, Int>? = null
        engine.onAllSettled = { settledMap = it }
        engine.throwDice(specs)

        assertTrue("Expected dice to scale down for 100 dice", engine.bodies.first().scale < 0.5f)

        repeat(300) {
            if (engine.isRolling) engine.step(1f / 60f)
        }

        assertFalse("100 dice did not settle in time", engine.isRolling)
        val results = settledMap ?: error("onAllSettled callback did not fire")
        assertEquals(100, results.size)

        for (body in engine.bodies) {
            assertTrue(body.position.x.isFinite() && body.position.y.isFinite() && body.position.z.isFinite())
            assertTrue(body.orientation.w.isFinite() && body.orientation.x.isFinite())
            assertTrue(body.position.x in -3.15f..3.15f)
            assertTrue(body.position.z in -3.85f..3.85f)
            assertTrue(results[body.spec.physicalId]!! in 1..6)
        }
    }
}
