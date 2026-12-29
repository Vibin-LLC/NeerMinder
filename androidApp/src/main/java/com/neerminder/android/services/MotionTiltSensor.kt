package com.neerminder.android.services

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.max

data class MotionFluidState(
    val tiltAngle: Float = 0f,
    val gravityX: Float = 0f,
    val gravityY: Float = 1f,
    val accelX: Float = 0f,
    val accelY: Float = 0f
)

/**
 * Provides a smooth, normalized 360° 2D screen-space gravity unit vector `(gravityX, gravityY)`
 * plus deadzoned linear slosh acceleration `(accelX, accelY)` so liquid shifts smoothly sideways,
 * diagonally, and completely upside down with zero vibration.
 *
 * Upright = (0, +1), Upside down = (0, -1), Tilted right = (+1, 0), Tilted left = (-1, 0).
 */
@Composable
fun rememberMotionFluidState(enabled: Boolean): State<MotionFluidState> {
    val context = LocalContext.current
    val state = remember { mutableStateOf(MotionFluidState()) }

    DisposableEffect(enabled) {
        if (!enabled) {
            state.value = MotionFluidState()
            return@DisposableEffect onDispose {}
        }

        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val gravitySensor = sensorManager?.getDefaultSensor(Sensor.TYPE_GRAVITY)
            ?: sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val linearSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_LINEAR_ACCELERATION)

        if (sensorManager == null || gravitySensor == null) {
            return@DisposableEffect onDispose {}
        }

        val listener = object : SensorEventListener {
            private var gx = 0f
            private var gy = 1f
            private var ax = 0f
            private var ay = 0f
            private var tilt = 0f

            override fun onSensorChanged(event: SensorEvent) {
                when (event.sensor.type) {
                    Sensor.TYPE_GRAVITY, Sensor.TYPE_ACCELEROMETER -> {
                        // Android portrait: reaction force +Y = +9.81 when upright, -X when right edge lowered
                        val screenGx = -event.values[0] / 9.81f
                        val screenGy = event.values[1] / 9.81f
                        val planarMag = hypot(screenGx, screenGy)

                        if (planarMag >= 0.14f) {
                            val unitGx = screenGx / planarMag
                            val unitGy = screenGy / planarMag
                            val blend = 0.24f
                            val fx = gx * (1f - blend) + unitGx * blend
                            val fy = gy * (1f - blend) + unitGy * blend
                            val fMag = hypot(fx, fy)
                            if (fMag > 0.001f) {
                                gx = fx / fMag
                                gy = fy / fMag
                            } else {
                                gx = unitGx
                                gy = unitGy
                            }
                        } else if (planarMag < 0.05f) {
                            val fx = gx * 0.96f
                            val fy = gy * 0.96f + 0.04f
                            val fMag = hypot(fx, fy)
                            if (fMag > 0.001f) {
                                gx = fx / fMag
                                gy = fy / fMag
                            }
                        }

                        val targetTilt = atan2(gx, max(0.2f, gy)).coerceIn(-0.85f, 0.85f)
                        tilt = tilt * 0.82f + targetTilt * 0.18f
                    }
                    Sensor.TYPE_LINEAR_ACCELERATION -> {
                        val rawAx = -event.values[0] / 9.81f
                        val rawAy = event.values[1] / 9.81f
                        val mag = hypot(rawAx, rawAy)
                        val deadzone = 0.08f
                        val targetAx: Float
                        val targetAy: Float
                        if (mag > deadzone) {
                            val scaled = (mag - deadzone).coerceAtMost(1.6f) / mag
                            targetAx = rawAx * scaled
                            targetAy = rawAy * scaled
                        } else {
                            targetAx = 0f
                            targetAy = 0f
                        }
                        ax = ax * 0.70f + targetAx * 0.30f
                        ay = ay * 0.70f + targetAy * 0.30f
                    }
                }
                state.value = MotionFluidState(
                    tiltAngle = tilt,
                    gravityX = gx,
                    gravityY = gy,
                    accelX = ax,
                    accelY = ay
                )
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }

        sensorManager.registerListener(listener, gravitySensor, SensorManager.SENSOR_DELAY_GAME)
        if (linearSensor != null) {
            sensorManager.registerListener(listener, linearSensor, SensorManager.SENSOR_DELAY_GAME)
        }
        onDispose {
            sensorManager.unregisterListener(listener)
        }
    }

    return state
}

@Composable
fun rememberTiltAngle(enabled: Boolean): State<Float> {
    val fluid = rememberMotionFluidState(enabled)
    return remember { derivedStateOf { fluid.value.tiltAngle } }
}
