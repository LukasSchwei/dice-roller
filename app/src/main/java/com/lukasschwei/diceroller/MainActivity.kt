package com.lukasschwei.diceroller

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.lukasschwei.diceroller.ui.AppTab
import com.lukasschwei.diceroller.ui.DiceViewModel
import com.lukasschwei.diceroller.ui.MainScreen
import com.lukasschwei.diceroller.ui.ShakeDetector
import com.lukasschwei.diceroller.ui.theme.DiceRollerTheme

class MainActivity : ComponentActivity() {

    private val viewModel: DiceViewModel by viewModels()
    private lateinit var shakeDetector: ShakeDetector

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        shakeDetector = ShakeDetector(this) {
            if (viewModel.activeTab.value == AppTab.ROLLER && !viewModel.isRolling.value) {
                viewModel.rollCurrentPool()
            }
        }

        setContent {
            val settings by viewModel.settings.collectAsState()
            shakeDetector.setEnabled(settings.shakeToRoll)

            DiceRollerTheme(themeMode = settings.appThemeMode) {
                MainScreen(viewModel = viewModel)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        shakeDetector.setEnabled(viewModel.settings.value.shakeToRoll)
    }

    override fun onPause() {
        shakeDetector.setEnabled(false)
        super.onPause()
    }
}
