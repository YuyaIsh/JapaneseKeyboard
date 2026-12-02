package com.kazumaproject.markdownhelperkeyboard.ime_service.shake

import android.content.Context
import android.content.SharedPreferences
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler
import android.os.Looper

internal object ShakeSettings {
    const val ENABLED = "shake_to_hide_enabled"
    const val THRESHOLD = "shake_to_hide_threshold"
    const val DEFAULT_THRESHOLD = 12
    fun threshold(preferences: SharedPreferences) =
        preferences.getInt(THRESHOLD, DEFAULT_THRESHOLD).coerceIn(5, 30)
}

/** Owned by the visible IME or the explicitly opened local test dialog. */
internal class ShakeMonitor(
    context: Context,
    private val threshold: () -> Int,
    private val onShake: () -> Unit
) : SensorEventListener {
    private val manager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val sensor = manager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private val detector = ShakeDetector()
    private var listening = false
    val supported: Boolean get() = sensor != null

    fun start(): Boolean {
        if (listening) return true
        detector.reset()
        listening = sensor != null && manager?.registerListener(
            this, sensor, SensorManager.SENSOR_DELAY_GAME, Handler(Looper.getMainLooper())
        ) == true
        return listening
    }

    fun stop() {
        listening = false
        manager?.unregisterListener(this)
        detector.reset()
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (listening && detector.sample(
                event.values[0], event.values[1], event.values[2], event.timestamp, threshold()
            )) onShake()
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}

internal class ShakeToHideController(context: Context, private val hide: () -> Unit) {
    private val preferences = androidx.preference.PreferenceManager.getDefaultSharedPreferences(context)
    private val mainHandler = Handler(Looper.getMainLooper())
    private var visible = false
    private val monitor = ShakeMonitor(context, { ShakeSettings.threshold(preferences) }) {
        // Sensor callbacks are delivered on main; recheck ownership before hiding.
        if (visible && preferences.getBoolean(ShakeSettings.ENABLED, false)) hide()
    }
    private val preferenceListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == ShakeSettings.ENABLED || key == ShakeSettings.THRESHOLD || key == null) {
            mainHandler.post { update() }
        }
    }

    fun show() {
        if (!visible) {
            visible = true
            preferences.registerOnSharedPreferenceChangeListener(preferenceListener)
        }
        update()
    }

    private fun update() {
        if (visible && preferences.getBoolean(ShakeSettings.ENABLED, false)) monitor.start()
        else monitor.stop()
    }

    fun stop() {
        visible = false
        preferences.unregisterOnSharedPreferenceChangeListener(preferenceListener)
        monitor.stop()
    }
}
