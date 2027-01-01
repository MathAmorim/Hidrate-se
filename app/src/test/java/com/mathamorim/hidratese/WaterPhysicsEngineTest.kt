package com.mathamorim.hidratese

import com.mathamorim.hidratese.view.WaterPhysicsEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class WaterPhysicsEngineTest {

    @Test
    fun gravityTilt_convergesSmoothlyAndStaysBounded() {
        val engine = WaterPhysicsEngine()

        // Simulate tilting the phone to the right (gx > 0, gy > 0)
        repeat(120) {
            engine.onGravitySample(gx = 6.5f, gy = 7.3f, gz = 0f)
            engine.step(0.016f)
        }

        assertTrue("Expected positive tilt angle when tilted right", engine.tiltAngleRad > 0.35f)
        assertTrue(
            "Expected tilt angle to remain bounded within MAX_TILT_RAD",
            abs(engine.tiltAngleRad) <= WaterPhysicsEngine.MAX_TILT_RAD * 1.15f
        )
    }

    @Test
    fun flatDeviceOnTable_staysLevelNearZero() {
        val engine = WaterPhysicsEngine()

        repeat(60) {
            engine.onGravitySample(gx = 0.2f, gy = 0.1f, gz = 9.81f)
            engine.step(0.016f)
        }

        assertEquals(0f, engine.tiltAngleRad, 0.01f)
    }

    @Test
    fun gyroscopeAndLinearShake_raiseSloshEnergyAndDecayToZero() {
        val engine = WaterPhysicsEngine()

        engine.onGyroscopeZ(2.2f)
        engine.onLinearAcceleration(ax = 4.5f, ay = 1.2f, az = 0f)

        assertTrue("Expected slosh energy to increase after movement", engine.sloshEnergy > 0.15f)
        assertTrue("Expected slosh energy to stay <= 1.0", engine.sloshEnergy <= 1f)

        // Let the water settle over 4 seconds
        repeat(250) {
            engine.step(0.016f)
        }

        assertEquals(0f, engine.sloshEnergy, 0.005f)
        assertEquals(0f, engine.tiltAngleRad, 0.01f)
    }

    @Test
    fun disablingPhysics_smoothlyReturnsToHorizontalAndIgnoresSensors() {
        val engine = WaterPhysicsEngine()

        repeat(60) {
            engine.onGravitySample(gx = 7.0f, gy = 6.8f, gz = 0f)
            engine.onGyroscopeZ(1.5f)
            engine.step(0.016f)
        }
        assertTrue(engine.tiltAngleRad > 0.2f)

        engine.setEnabled(false)

        // Feed more sensor events while disabled; they must be ignored
        repeat(180) {
            engine.onGravitySample(gx = -8.0f, gy = 5.5f, gz = 0f)
            engine.onGyroscopeZ(-3.0f)
            engine.onLinearAcceleration(ax = 6.0f, ay = 3.0f, az = 0f)
            engine.step(0.016f)
        }

        assertEquals(0f, engine.tiltAngleRad, 0.005f)
        assertEquals(0f, engine.sloshEnergy, 0.005f)
    }
}
