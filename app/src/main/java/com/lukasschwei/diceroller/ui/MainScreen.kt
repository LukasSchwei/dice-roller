package com.lukasschwei.diceroller.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.lukasschwei.diceroller.engine.DiceGLSurfaceView
import com.lukasschwei.diceroller.ui.theme.isThemeDark

@Composable
fun MainScreen(viewModel: DiceViewModel) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val activeTab by viewModel.activeTab.collectAsState()
    val diceCounts by viewModel.diceCounts.collectAsState()
    val modifierValue by viewModel.modifier.collectAsState()
    val rollMode by viewModel.rollMode.collectAsState()
    val activePresetName by viewModel.activePresetName.collectAsState()
    val isRolling by viewModel.isRolling.collectAsState()
    val lastResult by viewModel.lastResult.collectAsState()
    val settings by viewModel.settings.collectAsState()
    val presets by viewModel.presets.collectAsState()
    val rollLog by viewModel.rollLog.collectAsState()
    val updateState by viewModel.updateState.collectAsState()

    val glSurfaceView = remember {
        DiceGLSurfaceView(
            context = context,
            soundAndHaptics = viewModel.soundAndHaptics,
            onTapRoll = { viewModel.rollCurrentPool() },
            onFlickRoll = { fx, fz -> viewModel.rollCurrentPool(fx, fz) },
            onDiceSettled = { results -> viewModel.onDiceSettled(results) }
        )
    }

    val bgArgb = MaterialTheme.colorScheme.background.toArgb()
    val darkTheme = isThemeDark(settings.appThemeMode)

    LaunchedEffect(glSurfaceView) {
        viewModel.attachGlView(glSurfaceView)
    }

    LaunchedEffect(bgArgb, darkTheme) {
        glSurfaceView.setCanvasBackground(bgArgb, darkTheme)
    }

    // Pause GL rendering when on overlay screen or lifecycle paused, keeping GL context intact
    LaunchedEffect(activeTab) {
        if (activeTab == AppTab.ROLLER) {
            glSurfaceView.onResume()
        } else {
            glSurfaceView.onPause()
        }
    }

    DisposableEffect(lifecycleOwner, activeTab) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    if (activeTab == AppTab.ROLLER) {
                        glSurfaceView.onResume()
                    }
                }
                Lifecycle.Event.ON_PAUSE -> glSurfaceView.onPause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    BackHandler(enabled = activeTab != AppTab.ROLLER) {
        viewModel.selectTab(AppTab.ROLLER)
    }

    val hasAvailableUpdate = updateState is UpdateUiState.Available

    Box(modifier = Modifier.fillMaxSize()) {
        // Layer 0 & 1: Full-screen boardless 3D roller & floating HUD
        MinimalistRollerCanvas(
            glSurfaceView = glSurfaceView,
            diceCounts = diceCounts,
            modifierValue = modifierValue,
            rollMode = rollMode,
            activePresetName = activePresetName,
            isRolling = isRolling,
            lastResult = lastResult,
            hasAvailableUpdate = hasAvailableUpdate,
            onOpenPresets = { viewModel.selectTab(AppTab.PRESETS) },
            onOpenLog = { viewModel.selectTab(AppTab.LOG) },
            onOpenSettings = { viewModel.selectTab(AppTab.SETTINGS) },
            onAddDie = viewModel::addDie,
            onSetDieCount = viewModel::setDieCount,
            onRemoveDieType = viewModel::removeDieType,
            onClearPool = viewModel::clearPool,
            onAdjustModifier = viewModel::adjustModifier,
            onSetRollMode = viewModel::setRollMode,
            onSaveAsPreset = viewModel::saveCurrentPoolAsPreset
        )

        // Layer 2: Clean opaque overlay for Presets / Log / Settings
        if (activeTab != AppTab.ROLLER) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = MaterialTheme.colorScheme.background
            ) {
                when (activeTab) {
                    AppTab.PRESETS -> PresetsScreen(
                        presets = presets,
                        onBack = { viewModel.selectTab(AppTab.ROLLER) },
                        onRollPreset = viewModel::rollPreset,
                        onSavePreset = viewModel::upsertPreset,
                        onDeletePreset = viewModel::deletePreset
                    )
                    AppTab.LOG -> LogScreen(
                        entries = rollLog,
                        onBack = { viewModel.selectTab(AppTab.ROLLER) },
                        onReroll = viewModel::rerollLogEntry,
                        onClearLog = viewModel::clearRollLog
                    )
                    AppTab.SETTINGS -> SettingsScreen(
                        settings = settings,
                        updateState = updateState,
                        onBack = { viewModel.selectTab(AppTab.ROLLER) },
                        onD100ModeChange = viewModel::updateD100Mode,
                        onDiceThemeChange = viewModel::updateDiceTheme,
                        onRollSpeedChange = viewModel::updateRollSpeed,
                        onShakeChange = viewModel::updateShakeToRoll,
                        onSoundChange = viewModel::updateSoundEnabled,
                        onHapticsChange = viewModel::updateHapticsEnabled,
                        onAppThemeChange = viewModel::updateAppThemeMode,
                        onAutoUpdateChange = viewModel::updateAutoCheckUpdates,
                        onCheckUpdatesNow = { viewModel.checkForUpdates(manual = true) },
                        onDownloadUpdate = { info -> viewModel.downloadAndInstallUpdate(context, info) },
                        onRetryInstall = { viewModel.retryInstall(context) }
                    )
                    AppTab.ROLLER -> Unit
                }
            }
        }
    }

    UpdateDialogHost(
        updateState = updateState,
        onDismiss = viewModel::dismissUpdateModal,
        onDownloadAndInstall = { info -> viewModel.downloadAndInstallUpdate(context, info) },
        onRetryInstall = { viewModel.retryInstall(context) }
    )
}
