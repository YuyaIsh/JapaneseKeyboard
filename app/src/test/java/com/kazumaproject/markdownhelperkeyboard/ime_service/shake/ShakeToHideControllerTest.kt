package com.kazumaproject.markdownhelperkeyboard.ime_service.shake

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorManager
import android.os.Looper
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSensor
import org.robolectric.shadows.ShadowSensorManager

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ShakeToHideControllerTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val preferences = PreferenceManager.getDefaultSharedPreferences(context)
    private val manager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val shadowManager = shadowOf(manager)
    private var hides = 0

    @Before fun setup() {
        preferences.edit().clear().commit()
        shadowManager.addSensor(ShadowSensor.newInstance(Sensor.TYPE_ACCELEROMETER))
        hides = 0
    }

    private fun enabled(value: Boolean) {
        preferences.edit().putBoolean(ShakeSettings.ENABLED, value).commit()
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun impulse(start: Long = 0) {
        listOf(0L, 20_000_000L, 60_000_000L).forEach { offset ->
            val event = ShadowSensorManager.createSensorEvent(3)
            event.timestamp = start + offset
            event.values[0] = 30f
            shadowManager.sendSensorEventToListeners(event)
        }
    }

    @Test fun defaultOffAndToggleWhileVisible() {
        val controller = ShakeToHideController(context) { hides++ }
        controller.show()
        assertTrue(shadowManager.listeners.isEmpty())
        enabled(true)
        assertEquals(1, shadowManager.listeners.size)
        impulse()
        assertEquals(1, hides)
        enabled(false)
        assertTrue(shadowManager.listeners.isEmpty())
        impulse(2_000_000_000L)
        assertEquals(1, hides)
        controller.stop()
    }

    @Test fun hideDestroyAndRepeatedConfigurationWindowRestartsReleaseListeners() {
        enabled(true)
        val controller = ShakeToHideController(context) { hides++ }
        controller.show()
        controller.show() // retained window across a configuration/fold change
        assertEquals(1, shadowManager.listeners.size)
        repeat(3) {
            controller.stop() // window hidden, including fold's early-return path
            assertTrue(shadowManager.listeners.isEmpty())
            impulse()
            assertEquals(0, hides)
            controller.show()
            assertEquals(1, shadowManager.listeners.size)
        }
        controller.stop() // destruction, even with a pending preference notification
        enabled(false)
        enabled(true)
        assertTrue(shadowManager.listeners.isEmpty())
    }

    @Test fun currentThresholdAndUnavailableSensorAreHandled() {
        enabled(true)
        preferences.edit().putInt(ShakeSettings.THRESHOLD, 30).commit()
        val controller = ShakeToHideController(context) { hides++ }
        controller.show()
        impulse()
        assertEquals(0, hides)
        preferences.edit().putInt(ShakeSettings.THRESHOLD, 5).commit()
        impulse(100_000_000)
        assertEquals(1, hides)
        controller.stop()
        shadowManager.removeSensor(manager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)!!)
        val unsupported = ShakeMonitor(context, { 12 }) { hides++ }
        assertFalse(unsupported.supported)
        assertFalse(unsupported.start())
        unsupported.stop()
        assertTrue(shadowManager.listeners.isEmpty())
    }
}
