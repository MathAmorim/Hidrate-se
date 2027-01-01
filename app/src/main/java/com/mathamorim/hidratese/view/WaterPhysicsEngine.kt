package com.mathamorim.hidratese.view

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.exp
import kotlin.math.hypot

/**
 * Pure-Kotlin damped-spring fluid physics model for [WaterWaveView].
 *
 * Converts device gravity, linear acceleration, and gyroscope Z-axis rotation into:
 * - [tiltAngleRad]: smooth water surface tilt (bounded to ±[MAX_TILT_RAD])
 * - [sloshEnergy]: normalized wave agitation boost in [0f..1f]
 *
 * Designed for zero per-frame allocations and deterministic unit testing.
 */
class WaterPhysicsEngine {

    var isEnabled: Boolean = true
        private set

    var tiltAngleRad: Float = 0f
        private set

    var sloshEnergy: Float = 0f
        private set

    val tiltAngleDegrees: Float
        get() = tiltAngleRad * RAD_TO_DEG

    private var targetTiltRad: Float = 0f
    private var tiltVelocity: Float = 0f

    fun setEnabled(enabled: Boolean) {
        if (isEnabled == enabled) return
        isEnabled = enabled
        if (!enabled) {
            targetTiltRad = 0f
        }
    }

    /**
     * Feeds a gravity vector (in m/s², Android sensor coordinates where +X is right, +Y is up,
     * +Z points out of the screen).
     *
     * When the phone tilts right, gravity has a positive +X component (pulling water right),
     * so the water surface rotates counter-clockwise in screen coordinates (positive tilt).
     */
    fun onGravitySample(gx: Float, gy: Float, gz: Float) {
        if (!isEnabled) return

        val planarMag = hypot(gx.toDouble(), gy.toDouble()).toFloat()
        val totalMag = hypot(planarMag.toDouble(), gz.toDouble()).toFloat()
        if (totalMag < 1f) return

        // Smoothly attenuate tilt when the device lies nearly flat on a table (|gz| ≈ g)
        val uprightFactor = ((planarMag - FLAT_DEADZONE_MS2) / (UPRIGHT_FULL_MS2 - FLAT_DEADZONE_MS2))
            .coerceIn(0f, 1f)

        // Screen-space angle of gravity relative to upright portrait (+Y = 9.81)
        val rawAngle = atan2(gx.toDouble(), gy.toDouble()).toFloat()
        val clampedAngle = rawAngle.coerceIn(-MAX_TILT_RAD, MAX_TILT_RAD)
        val nextTarget = clampedAngle * uprightFactor

        // Low-pass filter target tilt so sensor jitter never causes abrupt jumps
        targetTiltRad += (nextTarget - targetTiltRad) * GRAVITY_SMOOTHING
    }

    /**
     * Feeds linear acceleration (gravity removed, in m/s²) to induce gentle sloshing when the user
     * shakes or moves the device sideways/vertically.
     */
    fun onLinearAcceleration(ax: Float, ay: Float, az: Float) {
        if (!isEnabled) return

        val lateral = if (abs(ax) > LINEAR_DEADZONE_MS2) ax else 0f
        val vertical = if (abs(ay) > LINEAR_DEADZONE_MS2) ay else 0f
        val depth = if (abs(az) > LINEAR_DEADZONE_MS2) az else 0f

        if (lateral != 0f) {
            // Lateral shake pushes water opposite to acceleration
            val impulse = (-lateral * LINEAR_TILT_IMPULSE_SCALE).coerceIn(-MAX_VELOCITY_IMPULSE, MAX_VELOCITY_IMPULSE)
            tiltVelocity = (tiltVelocity + impulse).coerceIn(-MAX_TILT_VELOCITY, MAX_TILT_VELOCITY)
        }

        val shakeMag = hypot(lateral.toDouble(), hypot(vertical.toDouble(), depth.toDouble())).toFloat()
        if (shakeMag > LINEAR_DEADZONE_MS2) {
            val energyBump = ((shakeMag - LINEAR_DEADZONE_MS2) * LINEAR_SLOSH_SCALE).coerceIn(0f, 0.35f)
            sloshEnergy = (sloshEnergy + energyBump).coerceIn(0f, 1f)
        }
    }

    /**
     * Feeds gyroscope angular velocity around the screen Z-axis (rad/s) to make the liquid lag
     * naturally behind quick twists and settle back with inertia.
     */
    fun onGyroscopeZ(omegaZRadPerSec: Float) {
        if (!isEnabled) return
        if (abs(omegaZRadPerSec) <= GYRO_DEADZONE_RAD_S) return

        val impulse = (omegaZRadPerSec * GYRO_IMPULSE_SCALE).coerceIn(-MAX_VELOCITY_IMPULSE, MAX_VELOCITY_IMPULSE)
        tiltVelocity = (tiltVelocity + impulse).coerceIn(-MAX_TILT_VELOCITY, MAX_TILT_VELOCITY)

        val energyBump = ((abs(omegaZRadPerSec) - GYRO_DEADZONE_RAD_S) * GYRO_SLOSH_SCALE).coerceIn(0f, 0.28f)
        sloshEnergy = (sloshEnergy + energyBump).coerceIn(0f, 1f)
    }

    /**
     * Advances the spring-damper simulation by [dtSec] seconds.
     */
    fun step(dtSec: Float) {
        val dt = dtSec.coerceIn(0f, MAX_STEP_DT_SEC)
        if (dt <= 0f) return

        val desiredTarget = if (isEnabled) targetTiltRad else 0f
        val displacement = desiredTarget - tiltAngleRad
        val springAccel = (SPRING_STIFFNESS * displacement) - (SPRING_DAMPING * tiltVelocity)

        tiltVelocity = (tiltVelocity + springAccel * dt).coerceIn(-MAX_TILT_VELOCITY, MAX_TILT_VELOCITY)
        tiltAngleRad = (tiltAngleRad + tiltVelocity * dt).coerceIn(-MAX_TILT_RAD * 1.15f, MAX_TILT_RAD * 1.15f)

        // Snap microscopic residual motion to exact zero when calm
        if (abs(desiredTarget - tiltAngleRad) < 0.0005f && abs(tiltVelocity) < 0.001f) {
            tiltAngleRad = desiredTarget
            tiltVelocity = 0f
        }

        // Exponential slosh energy decay
        val decayRate = if (isEnabled) SLOSH_DECAY_RATE else SLOSH_DISABLED_DECAY_RATE
        sloshEnergy *= exp((-decayRate * dt).toDouble()).toFloat()
        if (sloshEnergy < 0.002f) {
            sloshEnergy = 0f
        }
    }

    fun resetImmediate() {
        targetTiltRad = 0f
        tiltAngleRad = 0f
        tiltVelocity = 0f
        sloshEnergy = 0f
    }

    companion object {
        private const val RAD_TO_DEG = (180.0 / PI).toFloat()

        // Cap visual tilt at ~36° so the water always stays readable and balanced inside the circle
        const val MAX_TILT_RAD = 0.63f

        private const val FLAT_DEADZONE_MS2 = 1.2f
        private const val UPRIGHT_FULL_MS2 = 4.2f
        private const val GRAVITY_SMOOTHING = 0.22f

        private const val LINEAR_DEADZONE_MS2 = 0.85f
        private const val LINEAR_TILT_IMPULSE_SCALE = 0.055f
        private const val LINEAR_SLOSH_SCALE = 0.065f

        private const val GYRO_DEADZONE_RAD_S = 0.15f
        private const val GYRO_IMPULSE_SCALE = 0.14f
        private const val GYRO_SLOSH_SCALE = 0.08f

        // Lightly underdamped spring: smooth natural slosh that settles in ~1.2s without jitter
        private const val SPRING_STIFFNESS = 24f
        private const val SPRING_DAMPING = 5.4f
        private const val MAX_VELOCITY_IMPULSE = 1.1f
        private const val MAX_TILT_VELOCITY = 3.2f

        private const val SLOSH_DECAY_RATE = 2.0f
        private const val SLOSH_DISABLED_DECAY_RATE = 5.5f
        private const val MAX_STEP_DT_SEC = 0.05f
    }
}
