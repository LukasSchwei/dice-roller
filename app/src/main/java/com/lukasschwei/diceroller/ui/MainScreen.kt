package com.lukasschwei.diceroller.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.lukasschwei.diceroller.engine.DiceGLSurfaceView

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
            onFlickRoll = { fx, fz -> viewModel.rollCurrentPool(fx, fz) },
            onDiceSettled = { results -> viewModel.onDiceSettled(results) }
        )
    }

    LaunchedEffect(glSurfaceView) {
        viewModel.attachGlView(glSurfaceView)
    }

    // Pause GL rendering when on another tab or lifecycle paused, keeping GL context intact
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

    val hasAvailableUpdate = updateState is UpdateUiState.Available

    Scaffold(
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = activeTab == AppTab.ROLLER,
                    onClick = { viewModel.selectTab(AppTab.ROLLER) },
                    icon = { Icon(Icons.Default.Casino, contentDescription = null) },
                    label = { Text("Würfeln") }
                )
                NavigationBarItem(
                    selected = activeTab == AppTab.PRESETS,
                    onClick = { viewModel.selectTab(AppTab.PRESETS) },
                    icon = { Icon(Icons.Default.Bookmarks, contentDescription = null) },
                    label = { Text("Presets") }
                )
                NavigationBarItem(
                    selected = activeTab == AppTab.LOG,
                    onClick = { viewModel.selectTab(AppTab.LOG) },
                    icon = { Icon(Icons.Default.History, contentDescription = null) },
                    label = { Text("Log") }
                )
                NavigationBarItem(
                    selected = activeTab == AppTab.SETTINGS,
                    onClick = { viewModel.selectTab(AppTab.SETTINGS) },
                    icon = {
                        BadgedBox(
                            badge = {
                                if (hasAvailableUpdate) {
                                    Badge()
                                }
                            }
                        ) {
                            Icon(Icons.Default.Settings, contentDescription = null)
                        }
                    },
                    label = { Text("Settings") }
                )
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // Keep Roller + GLSurfaceView mounted so OpenGL textures/context stay alive
            RollerTrayAndControls(
                glSurfaceView = glSurfaceView,
                diceCounts = diceCounts,
                modifierValue = modifierValue,
                rollMode = rollMode,
                activePresetName = activePresetName,
                isRolling = isRolling,
                lastResult = lastResult,
                onAddDie = viewModel::addDie,
                onDecrementDie = viewModel::decrementDie,
                onRemoveDieType = viewModel::removeDieType,
                onClearPool = viewModel::clearPool,
                onAdjustModifier = viewModel::adjustModifier,
                onSetRollMode = viewModel::setRollMode,
                onRoll = { viewModel.rollCurrentPool() },
                onSaveAsPreset = viewModel::saveCurrentPoolAsPreset
            )

            if (activeTab != AppTab.ROLLER) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    when (activeTab) {
                        AppTab.PRESETS -> PresetsScreen(
                            presets = presets,
                            onRollPreset = viewModel::rollPreset,
                            onSavePreset = viewModel::upsertPreset,
                            onDeletePreset = viewModel::deletePreset
                        )
                        AppTab.LOG -> LogScreen(
                            entries = rollLog,
                            onReroll = viewModel::rerollLogEntry,
                            onClearLog = viewModel::clearRollLog
                        )
                        AppTab.SETTINGS -> SettingsScreen(
                            settings = settings,
                            updateState = updateState,
                            onD100ModeChange = viewModel::updateD100Mode,
                            onDiceThemeChange = viewModel::updateDiceTheme,
                            onTraySurfaceChange = viewModel::updateTraySurface,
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
    }

    UpdateDialogHost(
        updateState = updateState,
        onDismiss = viewModel::dismissUpdateModal,
        onDownloadAndInstall = { info -> viewModel.downloadAndInstallUpdate(context, info) },
        onRetryInstall = { viewModel.retryInstall(context) }
    )
}
