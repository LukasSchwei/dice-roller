package com.lukasschwei.diceroller.engine

import android.annotation.SuppressLint
import android.content.Context
import android.opengl.GLSurfaceView
import android.view.GestureDetector
import android.view.MotionEvent
import com.lukasschwei.diceroller.model.DiceTheme
import com.lukasschwei.diceroller.model.PhysicalDieSpec
import com.lukasschwei.diceroller.model.RollSpeed
import com.lukasschwei.diceroller.model.TraySurface

/**
 * Interactive OpenGL ES 3.0 view hosting the 3D dice tray and physics renderer.
 * Supports flick/swipe gestures to throw dice in the flick direction.
 */
@SuppressLint("ViewConstructor")
class DiceGLSurfaceView(
    context: Context,
    private val soundAndHaptics: DiceSoundAndHaptics,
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

    fun updateSettings(diceTheme: DiceTheme, traySurface: TraySurface, rollSpeed: RollSpeed) {
        renderer.updateVisualSettings(diceTheme, traySurface, rollSpeed)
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
