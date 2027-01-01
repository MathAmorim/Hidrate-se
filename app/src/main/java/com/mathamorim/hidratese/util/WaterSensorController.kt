package com.mathamorim.hidratese.util

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager

/**
 * Lifecycle-aware controller that listens to gravity/accelerometer, linear acceleration,
 * and gyroscope sensors while the Home screen is visible, forwarding samples to callbacks.
 */
class WaterSensorController(
    context: Context,
    private val onGravity: (gx: Float, gy: Float, gz: Float) -> Unit,
    private val onLinearAcceleration: (ax: Float, ay: Float, az: Float) -> Unit,
    private val onGyroscopeZ: (omegaZ: Float) -> Unit
) : SensorEventListener {

    private val sensorManager =
        context.applicationContext.getSystemService(Context.SENSOR_SERVICE) as? SensorManager

    private val gravitySensor: Sensor? = sensorManager?.getDefaultSensor(Sensor.TYPE_GRAVITY)
    private val accelerometerSensor: Sensor? = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private val linearAccelSensor: Sensor? = sensorManager?.getDefaultSensor(Sensor.TYPE_LINEAR_ACCELERATION)
    private val gyroscopeSensor: Sensor? = sensorManager?.getDefaultSensor(Sensor.TYPE_GYROSCOPE)

    private var isListening = false
    private var hasGravityEstimate = false
    private val gravityEstimate = FloatArray(3)

    fun start() {
        if (isListening || sensorManager == null) return
        hasGravityEstimate = false

        var registeredAny = false
        if (gravitySensor != null) {
            registeredAny = sensorManager.registerListener(
                this,
                gravitySensor,
                SensorManager.SENSOR_DELAY_GAME
            ) || registeredAny
            if (linearAccelSensor != null) {
                sensorManager.registerListener(
                    this,
                    linearAccelSensor,
                    SensorManager.SENSOR_DELAY_GAME
                )
            }
        } else if (accelerometerSensor != null) {
            registeredAny = sensorManager.registerListener(
                this,
                accelerometerSensor,
                SensorManager.SENSOR_DELAY_GAME
            ) || registeredAny
        }

        if (gyroscopeSensor != null) {
            registeredAny = sensorManager.registerListener(
                this,
                gyroscopeSensor,
                SensorManager.SENSOR_DELAY_GAME
            ) || registeredAny
        }

        isListening = registeredAny
    }

    fun stop() {
        if (!isListening) return
        sensorManager?.unregisterListener(this)
        isListening = false
        hasGravityEstimate = false
    }

    override fun onSensorChanged(event: SensorEvent) {
        when (event.sensor.type) {
            Sensor.TYPE_GRAVITY -> {
                if (event.values.size >= 3) {
                    onGravity(event.values[0], event.values[1], event.values[2])
                }
            }
            Sensor.TYPE_ACCELEROMETER -> {
                if (event.values.size >= 3) {
                    val ax = event.values[0]
                    val ay = event.values[1]
                    val az = event.values[2]
                    if (!hasGravityEstimate) {
                        gravityEstimate[0] = ax
                        gravityEstimate[1] = ay
                        gravityEstimate[2] = az
                        hasGravityEstimate = true
                    } else {
                        gravityEstimate[0] = LOW_PASS_ALPHA * gravityEstimate[0] + (1f - LOW_PASS_ALPHA) * ax
                        gravityEstimate[1] = LOW_PASS_ALPHA * gravityEstimate[1] + (1f - LOW_PASS_ALPHA) * ay
                        gravityEstimate[2] = LOW_PASS_ALPHA * gravityEstimate[2] + (1f - LOW_PASS_ALPHA) * az
                    }
                    onGravity(gravityEstimate[0], gravityEstimate[1], gravityEstimate[2])
                    onLinearAcceleration(
                        ax - gravityEstimate[0],
                        ay - gravityEstimate[1],
                        az - gravityEstimate[2]
                    )
                }
            }
            Sensor.TYPE_LINEAR_ACCELERATION -> {
                if (event.values.size >= 3) {
                    onLinearAcceleration(event.values[0], event.values[1], event.values[2])
                }
            }
            Sensor.TYPE_GYROSCOPE -> {
                if (event.values.size >= 3) {
                    onGyroscopeZ(event.values[2])
                }
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    companion object {
        private const val LOW_PASS_ALPHA = 0.8f
    }
}
