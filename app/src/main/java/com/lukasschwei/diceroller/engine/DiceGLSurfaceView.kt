package com.lukasschwei.diceroller.engine

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.opengl.GLSurfaceView
import android.view.GestureDetector
import android.view.MotionEvent
import com.lukasschwei.diceroller.model.DiceTheme
import com.lukasschwei.diceroller.model.PhysicalDieSpec
import com.lukasschwei.diceroller.model.RollSpeed

/**
 * Interactive OpenGL ES 3.0 view hosting the boardless 3D dice canvas.
 * Supports both tapping anywhere on the canvas and swiping/flicking to throw dice.
 */
@SuppressLint("ViewConstructor")
class DiceGLSurfaceView(
    context: Context,
    private val soundAndHaptics: DiceSoundAndHaptics,
    private val onTapRoll: () -> Unit,
    private val onFlickRoll: (Float, Float) -> Unit,
    private val onDiceSettled: (Map<Int, Int>) -> Unit
) : GLSurfaceView(context) {

    private val physicsEngine = DicePhysicsEngine().apply {
        onImpact = { intensity ->
            soundAndHaptics.playImpact(intensity)
        }
    }

    private val renderer: DiceGLRenderer = DiceGLRenderer(
        physics = physicsEngine,
        onSettledCallback = { results ->
            soundAndHaptics.playSettleChime()
            post { onDiceSettled(results) }
        }
    )

    private val gestureDetector = GestureDetector(
        context,
        object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent): Boolean = true

            override fun onSingleTapUp(e: MotionEvent): Boolean {
                onTapRoll()
                return true
            }

            override fun onFling(
                e1: MotionEvent?,
                e2: MotionEvent,
                velocityX: Float,
                velocityY: Float
            ): Boolean {
                val fx = (velocityX / 1200f).coerceIn(-2.5f, 2.5f)
                val fz = (velocityY / 1200f).coerceIn(-2.5f, 2.5f)
                onFlickRoll(fx, fz)
                return true
            }
        }
    )

    init {
        setEGLContextClientVersion(3)
        setRenderer(renderer)
        renderMode = RENDERMODE_CONTINUOUSLY
        preserveEGLContextOnPause = true
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        return gestureDetector.onTouchEvent(event) || super.onTouchEvent(event)
    }

    fun setCanvasBackground(argb: Int, isDark: Boolean) {
        renderer.setBackgroundColor(
            Color.red(argb) / 255f,
            Color.green(argb) / 255f,
            Color.blue(argb) / 255f,
            isDark
        )
    }

    fun updateSettings(diceTheme: DiceTheme, rollSpeed: RollSpeed) {
        renderer.updateVisualSettings(diceTheme, rollSpeed)
    }

    fun throwDice(specs: List<PhysicalDieSpec>, flickX: Float = 0f, flickZ: Float = 0f) {
        renderer.startRoll(specs, flickX, flickZ)
    }

    fun showShowcase(specs: List<PhysicalDieSpec>) {
        renderer.showShowcase(specs)
    }

    fun setKeptGroupHighlight(keptGroupIndex: Int?) {
        renderer.setKeptGroupHighlight(keptGroupIndex)
    }
}
