package com.kazumaproject.markdownhelperkeyboard.ime_service

import android.app.Activity
import android.view.ContextThemeWrapper
import android.view.View
import androidx.test.core.app.ApplicationProvider
import com.kazumaproject.core.domain.state.QWERTYMode
import com.kazumaproject.qwerty_keyboard.R
import com.kazumaproject.qwerty_keyboard.ui.QWERTYKeyboardView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "port")
class QwertyJapaneseSwitchVisibilityTest {
    private fun keyboard() = QWERTYKeyboardView(
        ContextThemeWrapper(ApplicationProvider.getApplicationContext(), androidx.appcompat.R.style.Theme_AppCompat)
    )

    private fun assertHidden(view: QWERTYKeyboardView) {
        assertEquals(View.GONE, view.findViewById<View>(R.id.switch_romaji_english).visibility)
        assertEquals(View.VISIBLE, view.findViewById<View>(R.id.key_123).visibility)
        assertEquals(View.VISIBLE, view.findViewById<View>(R.id.key_q).visibility)
    }

    @Test
    fun englishKeyboardStaysHiddenAcrossFoldVisibilityRequestsAndModeChanges() {
        val view = keyboard()
        assertHidden(view)
        view.resetQWERTYKeyboard()
        for (show in listOf(false, true, false, true)) {
            view.setRomajiEnglishSwitchKeyVisibility(show)
            view.updateSwitchRomajiEnglishState(show)
            assertHidden(view)
        }
        for (mode in listOf(QWERTYMode.Default, QWERTYMode.Number, QWERTYMode.Symbol)) {
            view.renderUiState(view.snapshotUiState().copy(qwertyMode = mode, showRomajiEnglishSwitchKey = true))
            assertEquals(View.GONE, view.findViewById<View>(R.id.switch_romaji_english).visibility)
        }
        view.resetQWERTYKeyboard()
        assertHidden(view)
    }

    @Test
    fun resurfacingKeepsSwitchGoneWithoutReservingBottomLeftSpace() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup()
        val view = keyboard()
        activity.get().setContentView(view)
        view.setRomajiEnglishSwitchKeyVisibility(true)
        activity.pause().stop().start().resume().visible()
        view.visibility = View.GONE
        view.visibility = View.VISIBLE
        view.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(500, View.MeasureSpec.EXACTLY))
        view.layout(0, 0, 1080, 500)
        assertHidden(view)
        val numberKey = view.findViewById<View>(R.id.key_123)
        val hiddenSwitch = view.findViewById<View>(R.id.switch_romaji_english)
        assertEquals(0, hiddenSwitch.width)
        assertTrue("Number/symbol navigation fills the left edge", numberKey.left <= 8 * view.resources.displayMetrics.density)
        assertTrue(numberKey.width > 0)
        activity.pause().stop().destroy()
    }

    @Test
    @Config(qualifiers = "land")
    fun landscapeRecreatedSurfaceIgnoresPreviouslyVisibleSwitch() {
        val original = keyboard()
        val saved = original.snapshotUiState().copy(showRomajiEnglishSwitchKey = true)
        val reopened = keyboard()
        assertHidden(reopened)
        reopened.renderUiState(saved)
        assertHidden(reopened)
        reopened.setRomajiKeyboard("Enter")
        reopened.setRomajiEnglishSwitchKeyVisibility(true)
        assertHidden(reopened)
    }
}
