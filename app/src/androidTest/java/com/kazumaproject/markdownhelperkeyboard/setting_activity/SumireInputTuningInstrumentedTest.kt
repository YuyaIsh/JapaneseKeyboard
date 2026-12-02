package com.kazumaproject.markdownhelperkeyboard.setting_activity

import android.graphics.Bitmap
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.SeekBar
import android.widget.TextView
import androidx.navigation.fragment.NavHostFragment
import androidx.preference.PreferenceManager
import androidx.preference.Preference
import androidx.preference.PreferenceFragmentCompat
import java.io.File
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.kazumaproject.custom_keyboard.view.FlickKeyboardView
import com.kazumaproject.markdownhelperkeyboard.R
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SumireInputTuningInstrumentedTest {
    @Test
    fun realKeyboardDraftSaveResetAndRecreationStayLocal() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        val keys = listOf("flick_sensitivity_preference", "flick_threshold_shape_preference",
            "long_press_timeout_preference", "flick_key_width_scale_percent_preference", "flick_key_height_scale_percent_preference")
        val original = prefs.all.filterKeys { it in keys }
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        try {
            prefs.edit().putInt("flick_sensitivity_preference", 100).commit()
            ActivityScenario.launch<MainActivity>(Intent(context, MainActivity::class.java)).use { scenario ->
                scenario.onActivity { activity ->
                    val host = activity.supportFragmentManager.findFragmentById(R.id.nav_host_fragment_activity_main) as NavHostFragment
                    host.navController.navigate(R.id.sumireInputTuningFragment)
                }
                instrumentation.waitForIdleSync()
                val deadline = SystemClock.uptimeMillis() + 10_000
                var ready = false
                while (!ready && SystemClock.uptimeMillis() < deadline) {
                    scenario.onActivity { activity ->
                        val keyboard = activity.findViewById<FlickKeyboardView>(R.id.practiceKeyboard)
                        ready = keyboard != null && descendants(keyboard).filterIsInstance<TextView>()
                            .any { it.text.toString() == "あ" && it.isShown }
                    }
                    if (!ready) SystemClock.sleep(20)
                }
                assertTrue("Saved Sumire layout must finish loading", ready)
                screenshot("sumire-tuning-initial")
                tapKey(scenario, "あ")
                scenario.onActivity { activity ->
                    val keyboard = activity.findViewById<FlickKeyboardView>(R.id.practiceKeyboard)
                    assertTrue(keyboard.isShown)
                    val practice = activity.findViewById<TextView>(R.id.practiceText)
                    assertEquals("Real screen tap must enter local text", "あ", practice.text.toString())
                }
                tapKey(scenario, "あ", flick = true)
                var thresholdBefore = ""
                scenario.onActivity { activity ->
                    val practice = activity.findViewById<TextView>(R.id.practiceText)
                    assertTrue("Real flick must append local text", practice.text.length > 1)
                    thresholdBefore = descendants(activity.findViewById(R.id.tuningControls))
                        .filterIsInstance<TextView>().first { it.text.contains("scaledTouchSlop") }.text.toString()
                    val number = activity.findViewById<EditText>(R.id.tuningSensitivityValue)
                    val slider = activity.findViewById<SeekBar>(R.id.tuningSensitivity)
                    val save = activity.findViewById<View>(R.id.saveTuning)
                    assertFalse(practice is EditText && practice.showSoftInputOnFocus)
                    assertFalse(number.showSoftInputOnFocus)
                    number.setText("")
                    assertFalse(save.isEnabled)
                    assertEquals(99, slider.progress)
                    number.setText("201")
                    assertFalse(save.isEnabled)
                    assertEquals(99, slider.progress)
                    number.setText("")
                    number.requestFocus()
                }
                waitForKey(scenario, "1")
                tapKey(scenario, "1")
                tapKey(scenario, "5")
                tapKey(scenario, "0")
                scenario.onActivity { activity ->
                    assertEquals("150", activity.findViewById<EditText>(R.id.tuningSensitivityValue).text.toString())
                    assertEquals(149, activity.findViewById<SeekBar>(R.id.tuningSensitivity).progress)
                    assertTrue(activity.findViewById<View>(R.id.saveTuning).isEnabled)
                    assertEquals(100, prefs.getInt("flick_sensitivity_preference", -1))
                    val thresholdAfter = descendants(activity.findViewById(R.id.tuningControls))
                        .filterIsInstance<TextView>().first { it.text.contains("scaledTouchSlop") }.text.toString()
                    assertNotEquals("Numeric entry must live-update the effective threshold", thresholdBefore, thresholdAfter)
                    assertFalse(activity.window.decorView.rootWindowInsets.isVisible(android.view.WindowInsets.Type.ime()))
                    activity.findViewById<View>(R.id.practiceText).requestFocus()
                }
                waitForKey(scenario, "あ")
                screenshot("sumire-tuning-live")
                scenario.recreate()
                instrumentation.waitForIdleSync()
                scenario.onActivity { activity ->
                    assertEquals(149, activity.findViewById<SeekBar>(R.id.tuningSensitivity).progress)
                    assertTrue(activity.findViewById<TextView>(R.id.practiceText).text.isNotEmpty())
                    activity.findViewById<View>(R.id.saveTuning).performClick()
                    assertEquals(150, prefs.getInt("flick_sensitivity_preference", -1))
                    activity.findViewById<View>(R.id.resetTuning).performClick()
                    assertEquals("Reset is a draft until Save", 150, prefs.getInt("flick_sensitivity_preference", -1))
                    activity.findViewById<View>(R.id.clearPractice).performClick()
                    assertEquals("", activity.findViewById<TextView>(R.id.practiceText).text.toString())
                }
            }
        } finally {
            val editor = prefs.edit()
            keys.forEach { key ->
                when (val value = original[key]) {
                    null -> editor.remove(key)
                    is Int -> editor.putInt(key, value)
                    is String -> editor.putString(key, value)
                    is Long -> editor.putLong(key, value)
                }
            }
            editor.commit()
            AppPreference.init(context)
        }
    }

    @Test
    fun shakeSettingsAndLocalIndicator() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        ActivityScenario.launch<MainActivity>(Intent(context, MainActivity::class.java)).use { scenario ->
            scenario.onActivity { activity ->
                val host = activity.supportFragmentManager.findFragmentById(R.id.nav_host_fragment_activity_main) as NavHostFragment
                host.navController.navigate(R.id.commonPreferenceFragment)
            }
            InstrumentationRegistry.getInstrumentation().waitForIdleSync()
            scenario.onActivity { activity ->
                val host = activity.supportFragmentManager.findFragmentById(R.id.nav_host_fragment_activity_main) as NavHostFragment
                val fragment = host.childFragmentManager.primaryNavigationFragment as PreferenceFragmentCompat
                val recycler = fragment.listView
                recycler.scrollToPosition(recycler.adapter!!.itemCount - 1)
            }
            InstrumentationRegistry.getInstrumentation().waitForIdleSync()
            screenshot("shake-settings")
            scenario.onActivity { activity ->
                val host = activity.supportFragmentManager.findFragmentById(R.id.nav_host_fragment_activity_main) as NavHostFragment
                val fragment = host.childFragmentManager.primaryNavigationFragment as PreferenceFragmentCompat
                val preference = fragment.findPreference<Preference>("shake_to_hide_test")!!
                assertTrue("Emulator accelerometer must support the local test", preference.isEnabled)
                preference.onPreferenceClickListener!!.onPreferenceClick(preference)
            }
            InstrumentationRegistry.getInstrumentation().waitForIdleSync()
            screenshot("shake-test-waiting")
            if (InstrumentationRegistry.getArguments().getString("shakeEvidence") == "true") {
                val deadline = SystemClock.uptimeMillis() + 20_000
                var detected = false
                while (!detected && SystemClock.uptimeMillis() < deadline) {
                    // Read the displayed dialog with UiAutomation so this checks the real sensor callback.
                    val root = InstrumentationRegistry.getInstrumentation().uiAutomation.rootInActiveWindow
                    detected = root?.findAccessibilityNodeInfosByText(context.getString(R.string.shake_to_hide_detected))?.isNotEmpty() == true
                    if (!detected) SystemClock.sleep(100)
                }
                assertTrue("Emulator acceleration must update only the local indicator", detected)
                screenshot("shake-test-detected")
            }
        }
    }

    private fun waitForKey(scenario: ActivityScenario<MainActivity>, label: String) {
        val deadline = SystemClock.uptimeMillis() + 10_000
        var ready = false
        while (!ready && SystemClock.uptimeMillis() < deadline) {
            scenario.onActivity { activity ->
                val keyboard = activity.findViewById<FlickKeyboardView>(R.id.practiceKeyboard)
                ready = descendants(keyboard).filterIsInstance<TextView>().any { it.text.toString().lineSequence().first() == label && it.isShown }
            }
            if (!ready) SystemClock.sleep(20)
        }
        assertTrue("Keyboard key must be available: $label", ready)
    }

    private fun tapKey(scenario: ActivityScenario<MainActivity>, label: String, flick: Boolean = false) {
        var x = 0f
        var y = 0f
        scenario.onActivity { activity ->
            val keyboard = activity.findViewById<FlickKeyboardView>(R.id.practiceKeyboard)
            val key = descendants(keyboard).filterIsInstance<TextView>().first { it.text.toString().lineSequence().first() == label && it.isShown }
            val location = IntArray(2).also(key::getLocationOnScreen)
            x = location[0] + key.width / 2f
            y = location[1] + key.height / 2f
        }
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val down = SystemClock.uptimeMillis()
        fun send(action: Int, dx: Float) {
            MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, x + dx, y, 0).also {
                instrumentation.sendPointerSync(it)
                it.recycle()
            }
        }
        send(MotionEvent.ACTION_DOWN, 0f)
        SystemClock.sleep(60)
        if (flick) { send(MotionEvent.ACTION_MOVE, 150f); SystemClock.sleep(60) }
        send(MotionEvent.ACTION_UP, if (flick) 150f else 0f)
        instrumentation.waitForIdleSync()
    }

    private fun screenshot(name: String) {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val directory = File(context.getExternalFilesDir(null), "sumire-evidence").apply { mkdirs() }
        val bitmap = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()!!
        File(directory, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
    }

    private fun descendants(view: View): Sequence<View> = sequence {
        yield(view)
        if (view is ViewGroup) for (index in 0 until view.childCount) yieldAll(descendants(view.getChildAt(index)))
    }
}
