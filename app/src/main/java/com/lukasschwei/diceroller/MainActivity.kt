package com.lukasschwei.diceroller

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.lukasschwei.diceroller.ui.AppTab
import com.lukasschwei.diceroller.ui.DiceViewModel
import com.lukasschwei.diceroller.ui.MainScreen
import com.lukasschwei.diceroller.ui.ShakeDetector
import com.lukasschwei.diceroller.ui.theme.DiceRollerTheme
import com.lukasschwei.diceroller.ui.theme.isThemeDark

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
            val darkTheme = isThemeDark(settings.appThemeMode)
            shakeDetector.setEnabled(settings.shakeToRoll)

            LaunchedEffect(darkTheme) {
                val barStyle = if (darkTheme) {
                    SystemBarStyle.dark(Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                }
                enableEdgeToEdge(statusBarStyle = barStyle, navigationBarStyle = barStyle)
            }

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
