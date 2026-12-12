package com.lukasschwei.diceroller.data

import android.content.Context
import com.lukasschwei.diceroller.model.AppSettings
import com.lukasschwei.diceroller.model.DicePreset
import com.lukasschwei.diceroller.model.DieType
import com.lukasschwei.diceroller.model.RollLogEntry
import com.lukasschwei.diceroller.model.RollMode
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

/**
 * Local JSON persistence for app settings, user presets, and roll history log.
 */
class AppStorage(context: Context) {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = false
    }

    private val filesDir: File = context.filesDir
    private val settingsFile = File(filesDir, "settings.json")
    private val presetsFile = File(filesDir, "presets.json")
    private val logFile = File(filesDir, "roll_log.json")

    fun loadSettings(): AppSettings {
        return readJsonOrNull<AppSettings>(settingsFile) ?: AppSettings()
    }

    fun saveSettings(settings: AppSettings) {
        writeJson(settingsFile, settings)
    }

    fun loadPresets(): List<DicePreset> {
        val existing = readJsonOrNull<List<DicePreset>>(presetsFile)
        if (existing != null) return existing
        val defaults = defaultPresets()
        savePresets(defaults)
        return defaults
    }

    fun savePresets(presets: List<DicePreset>) {
        writeJson(presetsFile, presets)
    }

    fun loadRollLog(): List<RollLogEntry> {
        return readJsonOrNull<List<RollLogEntry>>(logFile).orEmpty()
    }

    fun saveRollLog(entries: List<RollLogEntry>) {
        writeJson(logFile, entries.take(MAX_LOG_ENTRIES))
    }

    private inline fun <reified T> readJsonOrNull(file: File): T? {
        if (!file.exists()) return null
        return runCatching {
            json.decodeFromString<T>(file.readText())
        }.getOrNull()
    }

    private inline fun <reified T> writeJson(file: File, value: T) {
        runCatching {
            val tmp = File(file.parentFile, "${file.name}.tmp")
            tmp.writeText(json.encodeToString(value))
            if (!tmp.renameTo(file)) {
                file.writeText(json.encodeToString(value))
                tmp.delete()
            }
        }
    }

    companion object {
        const val MAX_LOG_ENTRIES = 500

        fun defaultPresets(): List<DicePreset> = listOf(
            DicePreset(
                id = "preset-d20",
                name = "D20 Wurf",
                diceCounts = mapOf(DieType.D20 to 1),
                modifier = 0,
                rollMode = RollMode.NORMAL
            ),
            DicePreset(
                id = "preset-attack-5",
                name = "Angriff +5",
                diceCounts = mapOf(DieType.D20 to 1),
                modifier = 5,
                rollMode = RollMode.NORMAL
            ),
            DicePreset(
                id = "preset-fireball",
                name = "Feuerball",
                diceCounts = mapOf(DieType.D6 to 8),
                modifier = 0,
                rollMode = RollMode.NORMAL
            ),
            DicePreset(
                id = "preset-sword-4",
                name = "Schwert +4",
                diceCounts = mapOf(DieType.D6 to 2),
                modifier = 4,
                rollMode = RollMode.NORMAL
            ),
            DicePreset(
                id = "preset-percent",
                name = "Prozentwurf",
                diceCounts = mapOf(DieType.D100 to 1),
                modifier = 0,
                rollMode = RollMode.NORMAL
            )
        )
    }
}
