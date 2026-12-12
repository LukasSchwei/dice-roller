package com.lukasschwei.diceroller.ui

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.lukasschwei.diceroller.BuildConfig
import com.lukasschwei.diceroller.data.AppStorage
import com.lukasschwei.diceroller.engine.DiceGLSurfaceView
import com.lukasschwei.diceroller.engine.DiceSoundAndHaptics
import com.lukasschwei.diceroller.model.AppSettings
import com.lukasschwei.diceroller.model.AppThemeMode
import com.lukasschwei.diceroller.model.D100Mode
import com.lukasschwei.diceroller.model.DicePreset
import com.lukasschwei.diceroller.model.DiceTheme
import com.lukasschwei.diceroller.model.DieType
import com.lukasschwei.diceroller.model.PhysicalDieSpec
import com.lukasschwei.diceroller.model.RollEvaluator
import com.lukasschwei.diceroller.model.RollLogEntry
import com.lukasschwei.diceroller.model.RollMode
import com.lukasschwei.diceroller.model.RollSpeed
import com.lukasschwei.diceroller.model.TraySurface
import com.lukasschwei.diceroller.update.InstallLaunchResult
import com.lukasschwei.diceroller.update.UpdateCheckResult
import com.lukasschwei.diceroller.update.UpdateManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

enum class AppTab {
    ROLLER,
    PRESETS,
    LOG,
    SETTINGS
}

sealed interface UpdateUiState {
    data object Idle : UpdateUiState
    data object Checking : UpdateUiState
    data object UpToDate : UpdateUiState
    data class Available(
        val info: UpdateCheckResult.UpdateAvailable,
        val showModal: Boolean = true
    ) : UpdateUiState
    data class Downloading(
        val info: UpdateCheckResult.UpdateAvailable,
        val progress: Float
    ) : UpdateUiState
    data class ReadyToInstall(
        val info: UpdateCheckResult.UpdateAvailable,
        val apkFile: File,
        val needsPermission: Boolean = false
    ) : UpdateUiState
    data class Error(val message: String) : UpdateUiState
}

/**
 * Central state holder connecting the 3D OpenGL dice engine, presets, roll log, settings, and auto-updater.
 */
class DiceViewModel(application: Application) : AndroidViewModel(application) {

    private val storage = AppStorage(application)
    val soundAndHaptics = DiceSoundAndHaptics(application)

    private val _activeTab = MutableStateFlow(AppTab.ROLLER)
    val activeTab: StateFlow<AppTab> = _activeTab.asStateFlow()

    private val _diceCounts = MutableStateFlow<Map<DieType, Int>>(mapOf(DieType.D20 to 1))
    val diceCounts: StateFlow<Map<DieType, Int>> = _diceCounts.asStateFlow()

    private val _modifier = MutableStateFlow(0)
    val modifier: StateFlow<Int> = _modifier.asStateFlow()

    private val _rollMode = MutableStateFlow(RollMode.NORMAL)
    val rollMode: StateFlow<RollMode> = _rollMode.asStateFlow()

    private val _activePresetName = MutableStateFlow<String?>(null)
    val activePresetName: StateFlow<String?> = _activePresetName.asStateFlow()

    private val _isRolling = MutableStateFlow(false)
    val isRolling: StateFlow<Boolean> = _isRolling.asStateFlow()

    private val _lastResult = MutableStateFlow<RollLogEntry?>(null)
    val lastResult: StateFlow<RollLogEntry?> = _lastResult.asStateFlow()

    private val _settings = MutableStateFlow(storage.loadSettings())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    private val _presets = MutableStateFlow(storage.loadPresets())
    val presets: StateFlow<List<DicePreset>> = _presets.asStateFlow()

    private val _rollLog = MutableStateFlow(storage.loadRollLog())
    val rollLog: StateFlow<List<RollLogEntry>> = _rollLog.asStateFlow()

    private val _updateState = MutableStateFlow<UpdateUiState>(UpdateUiState.Idle)
    val updateState: StateFlow<UpdateUiState> = _updateState.asStateFlow()

    private var glView: DiceGLSurfaceView? = null
    private var activeRollSpecs: List<PhysicalDieSpec> = emptyList()
    private var activeRollCounts: Map<DieType, Int> = emptyMap()
    private var activeRollModifier: Int = 0
    private var activeRollMode: RollMode = RollMode.NORMAL
    private var activeRollPresetName: String? = null

    init {
        applyAudioHaptics(_settings.value)
        if (_settings.value.autoCheckUpdates) {
            checkForUpdates(manual = false)
        }
    }

    fun attachGlView(view: DiceGLSurfaceView) {
        if (glView === view) return
        glView = view
        val s = _settings.value
        view.updateSettings(s.diceTheme, s.rollSpeed)
        if (!_isRolling.value && _lastResult.value == null) {
            val specs = RollEvaluator.buildPhysicalDieSpecs(
                _diceCounts.value,
                _rollMode.value,
                s.d100Mode
            )
            view.showShowcase(specs)
        }
    }

    fun selectTab(tab: AppTab) {
        _activeTab.value = tab
    }

    fun addDie(type: DieType) {
        if (_isRolling.value) return
        val current = _diceCounts.value.toMutableMap()
        val total = current.values.sum()
        if (total >= RollEvaluator.MAX_LOGICAL_DICE_PER_GROUP) return
        current[type] = (current[type] ?: 0) + 1
        _diceCounts.value = current
        _activePresetName.value = null
        showCurrentPoolOnTable()
    }

    fun decrementDie(type: DieType) {
        if (_isRolling.value) return
        val current = _diceCounts.value.toMutableMap()
        val count = current[type] ?: 0
        if (count <= 1) {
            current.remove(type)
        } else {
            current[type] = count - 1
        }
        _diceCounts.value = current
        _activePresetName.value = null
        showCurrentPoolOnTable()
    }

    fun setDieCount(type: DieType, count: Int) {
        if (_isRolling.value) return
        val current = _diceCounts.value.toMutableMap()
        val otherSum = current.filterKeys { it != type }.values.sum()
        val maxForDie = (RollEvaluator.MAX_LOGICAL_DICE_PER_GROUP - otherSum).coerceAtLeast(0)
        val clamped = count.coerceIn(0, maxForDie)
        if (clamped == 0) {
            current.remove(type)
        } else {
            current[type] = clamped
        }
        _diceCounts.value = current
        _activePresetName.value = null
        showCurrentPoolOnTable()
    }

    fun removeDieType(type: DieType) {
        if (_isRolling.value) return
        val current = _diceCounts.value.toMutableMap()
        current.remove(type)
        _diceCounts.value = current
        _activePresetName.value = null
        showCurrentPoolOnTable()
    }

    fun clearPool() {
        if (_isRolling.value) return
        _diceCounts.value = emptyMap()
        _modifier.value = 0
        _activePresetName.value = null
        showCurrentPoolOnTable()
    }

    fun adjustModifier(delta: Int) {
        _modifier.value = (_modifier.value + delta).coerceIn(-999, 999)
        _activePresetName.value = null
    }

    fun setRollMode(mode: RollMode) {
        if (_isRolling.value) return
        _rollMode.value = mode
        _activePresetName.value = null
        showCurrentPoolOnTable()
    }

    fun rollCurrentPool(flickX: Float = 0f, flickZ: Float = 0f) {
        if (_isRolling.value) return
        if (_diceCounts.value.values.sum() == 0) {
            _diceCounts.value = mapOf(DieType.D20 to 1)
        }
        val counts = _diceCounts.value

        val s = _settings.value
        val mode = _rollMode.value
        val specs = RollEvaluator.buildPhysicalDieSpecs(counts, mode, s.d100Mode)
        if (specs.isEmpty()) return

        activeRollSpecs = specs
        activeRollCounts = counts
        activeRollModifier = _modifier.value
        activeRollMode = mode
        activeRollPresetName = _activePresetName.value

        _isRolling.value = true
        _lastResult.value = null
        glView?.throwDice(specs, flickX, flickZ)
    }

    fun onDiceSettled(results: Map<Int, Int>) {
        if (activeRollSpecs.isEmpty()) {
            _isRolling.value = false
            return
        }
        val entry = RollEvaluator.evaluateSettledDice(
            specs = activeRollSpecs,
            rolledValues = results,
            diceCounts = activeRollCounts,
            modifier = activeRollModifier,
            rollMode = activeRollMode,
            presetName = activeRollPresetName
        )
        _lastResult.value = entry
        _isRolling.value = false

        // Highlight kept group vs dropped group on 3D tray for Advantage/Disadvantage
        if (entry.rollMode != RollMode.NORMAL && entry.groups.size >= 2) {
            glView?.setKeptGroupHighlight(entry.keptGroupIndex)
        } else {
            glView?.setKeptGroupHighlight(null)
        }

        val updatedLog = (listOf(entry) + _rollLog.value).take(AppStorage.MAX_LOG_ENTRIES)
        _rollLog.value = updatedLog
        storage.saveRollLog(updatedLog)
    }

    fun rollPreset(preset: DicePreset) {
        _diceCounts.value = RollEvaluator.clampDiceCounts(preset.diceCounts)
        _modifier.value = preset.modifier
        _rollMode.value = preset.rollMode
        _activePresetName.value = preset.name
        _activeTab.value = AppTab.ROLLER
        rollCurrentPool()
    }

    fun rerollLogEntry(entry: RollLogEntry) {
        if (entry.diceCounts.isEmpty()) return
        _diceCounts.value = RollEvaluator.clampDiceCounts(entry.diceCounts)
        _modifier.value = entry.modifier
        _rollMode.value = entry.rollMode
        _activePresetName.value = entry.presetName
        _activeTab.value = AppTab.ROLLER
        rollCurrentPool()
    }

    fun saveCurrentPoolAsPreset(name: String) {
        val counts = RollEvaluator.clampDiceCounts(_diceCounts.value)
        if (counts.values.sum() == 0) return
        val cleanName = name.trim().ifBlank {
            RollEvaluator.formatExpression(counts, _modifier.value)
        }
        val newPreset = DicePreset(
            id = UUID.randomUUID().toString(),
            name = cleanName,
            diceCounts = counts,
            modifier = _modifier.value,
            rollMode = _rollMode.value
        )
        val updated = listOf(newPreset) + _presets.value
        _presets.value = updated
        _activePresetName.value = cleanName
        storage.savePresets(updated)
    }

    fun upsertPreset(preset: DicePreset) {
        val cleaned = preset.copy(
            name = preset.name.trim().ifBlank { "Preset" },
            diceCounts = RollEvaluator.clampDiceCounts(preset.diceCounts)
        )
        val existingIdx = _presets.value.indexOfFirst { it.id == cleaned.id }
        val updated = if (existingIdx >= 0) {
            _presets.value.toMutableList().apply { set(existingIdx, cleaned) }
        } else {
            listOf(cleaned) + _presets.value
        }
        _presets.value = updated
        storage.savePresets(updated)
    }

    fun deletePreset(id: String) {
        val updated = _presets.value.filterNot { it.id == id }
        _presets.value = updated
        storage.savePresets(updated)
    }

    fun clearRollLog() {
        _rollLog.value = emptyList()
        storage.saveRollLog(emptyList())
    }

    fun updateD100Mode(mode: D100Mode) {
        updateSettings { it.copy(d100Mode = mode) }
        showCurrentPoolOnTable()
    }

    fun updateDiceTheme(theme: DiceTheme) {
        updateSettings { it.copy(diceTheme = theme) }
    }

    fun updateTraySurface(surface: TraySurface) {
        updateSettings { it.copy(traySurface = surface) }
    }

    fun updateRollSpeed(speed: RollSpeed) {
        updateSettings { it.copy(rollSpeed = speed) }
    }

    fun updateShakeToRoll(enabled: Boolean) {
        updateSettings { it.copy(shakeToRoll = enabled) }
    }

    fun updateSoundEnabled(enabled: Boolean) {
        updateSettings { it.copy(soundEnabled = enabled) }
    }

    fun updateHapticsEnabled(enabled: Boolean) {
        updateSettings { it.copy(hapticsEnabled = enabled) }
    }

    fun updateAutoCheckUpdates(enabled: Boolean) {
        updateSettings { it.copy(autoCheckUpdates = enabled) }
    }

    fun updateAppThemeMode(mode: AppThemeMode) {
        updateSettings { it.copy(appThemeMode = mode) }
    }

    private fun updateSettings(transform: (AppSettings) -> AppSettings) {
        val next = transform(_settings.value)
        _settings.value = next
        storage.saveSettings(next)
        applyAudioHaptics(next)
        glView?.updateSettings(next.diceTheme, next.rollSpeed)
    }

    private fun applyAudioHaptics(s: AppSettings) {
        soundAndHaptics.soundEnabled = s.soundEnabled
        soundAndHaptics.hapticsEnabled = s.hapticsEnabled
    }

    private fun showCurrentPoolOnTable() {
        if (_isRolling.value) return
        _lastResult.value = null
        val specs = RollEvaluator.buildPhysicalDieSpecs(
            _diceCounts.value,
            _rollMode.value,
            _settings.value.d100Mode
        )
        glView?.showShowcase(specs)
    }

    fun checkForUpdates(manual: Boolean) {
        if (_updateState.value is UpdateUiState.Checking || _updateState.value is UpdateUiState.Downloading) {
            return
        }
        viewModelScope.launch {
            if (manual) {
                _updateState.value = UpdateUiState.Checking
            }
            when (val res = UpdateManager.checkForUpdate(BuildConfig.GITHUB_REPO, BuildConfig.VERSION_NAME)) {
                is UpdateCheckResult.UpdateAvailable -> {
                    _updateState.value = UpdateUiState.Available(res, showModal = true)
                }
                UpdateCheckResult.UpToDate -> {
                    _updateState.value = if (manual) UpdateUiState.UpToDate else UpdateUiState.Idle
                }
                is UpdateCheckResult.Error -> {
                    _updateState.value = if (manual) UpdateUiState.Error(res.message) else UpdateUiState.Idle
                }
            }
        }
    }

    fun dismissUpdateModal() {
        val curr = _updateState.value
        if (curr is UpdateUiState.Available) {
            _updateState.value = curr.copy(showModal = false)
        }
    }

    fun openUpdateModal() {
        val curr = _updateState.value
        if (curr is UpdateUiState.Available) {
            _updateState.value = curr.copy(showModal = true)
        }
    }

    fun downloadAndInstallUpdate(context: Context, info: UpdateCheckResult.UpdateAvailable) {
        viewModelScope.launch {
            _updateState.value = UpdateUiState.Downloading(info, 0f)
            val dest = UpdateManager.updateApkFile(context, info.version)
            val downloadResult = UpdateManager.downloadApk(info.apkUrl, dest) { progress ->
                _updateState.value = UpdateUiState.Downloading(info, progress)
            }
            downloadResult.fold(
                onSuccess = { apk ->
                    val launch = UpdateManager.installApk(context, apk)
                    _updateState.value = UpdateUiState.ReadyToInstall(
                        info = info,
                        apkFile = apk,
                        needsPermission = launch == InstallLaunchResult.NeedsUnknownSourcesPermission
                    )
                },
                onFailure = { err ->
                    _updateState.value = UpdateUiState.Error(
                        err.localizedMessage ?: "Download fehlgeschlagen"
                    )
                }
            )
        }
    }

    fun retryInstall(context: Context) {
        val state = _updateState.value as? UpdateUiState.ReadyToInstall ?: return
        val launch = UpdateManager.installApk(context, state.apkFile)
        _updateState.value = state.copy(
            needsPermission = launch == InstallLaunchResult.NeedsUnknownSourcesPermission
        )
    }

    override fun onCleared() {
        super.onCleared()
        soundAndHaptics.release()
    }
}
