package com.lukasschwei.diceroller.model

import kotlinx.serialization.Serializable

/**
 * Supported polyhedral dice types from d4 up to d100.
 */
@Serializable
enum class DieType(val sides: Int, val label: String) {
    D4(4, "d4"),
    D6(6, "d6"),
    D8(8, "d8"),
    D10(10, "d10"),
    D12(12, "d12"),
    D20(20, "d20"),
    D100(100, "d100")
}

/**
 * Concrete 3D polyhedron geometry spawned in the physics tray.
 * A logical [DieType.D100] expands to either [D100] or the pair ([D10_TENS], [D10_UNITS]).
 */
enum class PhysicalDieKind(val sides: Int, val baseType: DieType) {
    D4(4, DieType.D4),
    D6(6, DieType.D6),
    D8(8, DieType.D8),
    D10(10, DieType.D10),
    D12(12, DieType.D12),
    D20(20, DieType.D20),
    D100(100, DieType.D100),
    D10_TENS(10, DieType.D100),
    D10_UNITS(10, DieType.D100)
}

/**
 * How a d100 is physically represented and rolled.
 */
@Serializable
enum class D100Mode(val displayName: String, val description: String) {
    SINGLE_D100("1× d100 (Standard)", "Ein echter 100-seitiger Würfel (1–100)"),
    TWO_D10("2× d10 (Zehner + Einer)", "Klassisches Prozent-Paar: Zehnerwürfel (00–90) + Einerwürfel (0–9)")
}

/**
 * Roll rule mode for Advantage / Disadvantage.
 */
@Serializable
enum class RollMode(val label: String, val shortLabel: String) {
    NORMAL("Normal", "Normal"),
    ADVANTAGE("Advantage", "ADV"),
    DISADVANTAGE("Disadvantage", "DIS")
}

/**
 * Visual material theme for the 3D dice.
 */
@Serializable
enum class DiceTheme(val displayName: String) {
    OBSIDIAN_GOLD("Obsidian Gold"),
    CRIMSON_VELVET("Crimson Velvet"),
    EMERALD_JADE("Emerald Jade"),
    ARCANE_INDIGO("Arcane Indigo"),
    CLASSIC_IVORY("Classic Ivory"),
    PER_DIE_COLOR("Farbcodiert")
}

/**
 * Visual surface material for the 3D dice tray.
 */
@Serializable
enum class TraySurface(val displayName: String) {
    DARK_FELT("Dunkler Filz"),
    WALNUT_WOOD("Nussbaumholz"),
    SLATE_STONE("Schiefer")
}

/**
 * Physics simulation speed multiplier.
 */
@Serializable
enum class RollSpeed(val displayName: String, val timeScale: Float) {
    NORMAL("Normal", 1.0f),
    FAST("Schnell", 1.55f)
}

/**
 * UI theme preference.
 */
@Serializable
enum class AppThemeMode(val displayName: String) {
    DARK("Dunkel"),
    LIGHT("Hell"),
    SYSTEM("System")
}

/**
 * Persisted user settings.
 */
@Serializable
data class AppSettings(
    val d100Mode: D100Mode = D100Mode.SINGLE_D100,
    val diceTheme: DiceTheme = DiceTheme.OBSIDIAN_GOLD,
    val traySurface: TraySurface = TraySurface.DARK_FELT,
    val rollSpeed: RollSpeed = RollSpeed.NORMAL,
    val shakeToRoll: Boolean = true,
    val soundEnabled: Boolean = true,
    val hapticsEnabled: Boolean = true,
    val autoCheckUpdates: Boolean = true,
    val appThemeMode: AppThemeMode = AppThemeMode.DARK
)

/**
 * Saved roll preset containing dice counts, a fixed modifier, and a roll mode.
 */
@Serializable
data class DicePreset(
    val id: String,
    val name: String,
    val diceCounts: Map<DieType, Int>,
    val modifier: Int = 0,
    val rollMode: RollMode = RollMode.NORMAL
)

/**
 * Result of a single logical die in a roll group.
 * For 2×d10 d100 rolls, [subValues] holds [tens, units] (e.g. [40, 7] or [0, 0]).
 */
@Serializable
data class DieRollDetail(
    val dieType: DieType,
    val value: Int,
    val subValues: List<Int>? = null
)

/**
 * One rolled set of dice (two groups are rolled for Advantage/Disadvantage).
 */
@Serializable
data class RollGroupResult(
    val groupIndex: Int,
    val dice: List<DieRollDetail>,
    val diceSum: Int
)

/**
 * Persisted entry in the roll history log.
 */
@Serializable
data class RollLogEntry(
    val id: String,
    val timestampMillis: Long,
    val expression: String,
    val presetName: String?,
    val rollMode: RollMode,
    val modifier: Int,
    val groups: List<RollGroupResult>,
    val keptGroupIndex: Int,
    val total: Int,
    val diceCounts: Map<DieType, Int> = emptyMap(),
    val modifierIgnoredForNatCrit: Boolean = false
)

/**
 * Descriptor for a single physical 3D die instance spawned in the tray.
 */
data class PhysicalDieSpec(
    val physicalId: Int,
    val groupIndex: Int,
    val logicalIndex: Int,
    val logicalDieType: DieType,
    val physicalKind: PhysicalDieKind,
    val pairPartnerId: Int? = null
)
