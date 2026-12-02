package com.kazumaproject.markdownhelperkeyboard.setting_activity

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
                scenario.onActivity { activity ->
                    val keyboard = activity.findViewById<FlickKeyboardView>(R.id.practiceKeyboard)
                    assertTrue(keyboard.isShown)
                    val practice = activity.findViewById<TextView>(R.id.practiceText)
                    val key = descendants(keyboard).filterIsInstance<TextView>().first { it.text.toString() == "あ" && it.isShown }
                    val keyLocation = IntArray(2).also(key::getLocationOnScreen)
                    val keyboardLocation = IntArray(2).also(keyboard::getLocationOnScreen)
                    val x = (keyLocation[0] - keyboardLocation[0] + key.width / 2).toFloat()
                    val y = (keyLocation[1] - keyboardLocation[1] + key.height / 2).toFloat()
                    val downTime = SystemClock.uptimeMillis()
                    for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
                        MotionEvent.obtain(downTime, SystemClock.uptimeMillis(), action, x, y, 0).also {
                            keyboard.dispatchTouchEvent(it)
                            it.recycle()
                        }
                    }
                    assertTrue("Real Sumire tap must enter local text", practice.text.isNotEmpty())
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
                    number.setText("150")
                    assertTrue(save.isEnabled)
                    assertEquals(149, slider.progress)
                    assertEquals(100, prefs.getInt("flick_sensitivity_preference", -1))
                }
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

    private fun descendants(view: View): Sequence<View> = sequence {
        yield(view)
        if (view is ViewGroup) for (index in 0 until view.childCount) yieldAll(descendants(view.getChildAt(index)))
    }
}
