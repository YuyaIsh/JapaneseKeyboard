package com.kazumaproject.markdownhelperkeyboard.setting_activity.ui.setting

import android.content.Context
import android.widget.EditText
import androidx.test.core.app.ApplicationProvider
import com.kazumaproject.custom_keyboard.data.KeyAction
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SumirePracticeInputTest {
    private fun editor(value: String) = EditText(ApplicationProvider.getApplicationContext<Context>()).apply {
        setText(value)
        setSelection(text.length)
    }

    @Test fun inputReplacesLocalSelectionAndDeletionPreservesUnicode() {
        val editor = editor("あいう")
        editor.setSelection(1, 2)
        applySumirePracticeAction(editor, KeyAction.InputText("😀"))
        assertEquals("あ😀う", editor.text.toString())
        applySumirePracticeAction(editor, KeyAction.Delete)
        assertEquals("あう", editor.text.toString())
        assertEquals(1, editor.selectionStart)
    }

    @Test fun reversedSelectionAndEmptyDeleteAreSafe() {
        val editor = editor("かな")
        editor.setSelection(2, 0)
        applySumirePracticeAction(editor, KeyAction.Backspace)
        applySumirePracticeAction(editor, KeyAction.Delete)
        assertEquals("", editor.text.toString())
    }

    @Test fun typingSpaceAndEnterOnlyEditsThePracticeBuffer() {
        val editor = editor("")
        applySumirePracticeAction(editor, KeyAction.Text("か"))
        applySumirePracticeAction(editor, KeyAction.Space)
        applySumirePracticeAction(editor, KeyAction.Enter)
        assertEquals("か \n", editor.text.toString())
    }

    @Test fun japanesePracticeSupportsDakutenSmallKanaAndKatakana() {
        val editor = editor("か")
        applySumirePracticeAction(editor, KeyAction.ToggleDakuten)
        assertEquals("が", editor.text.toString())
        applySumirePracticeAction(editor, KeyAction.ToggleDakutenOnly)
        assertEquals("か", editor.text.toString())
        applySumirePracticeAction(editor, KeyAction.Text("つ"))
        applySumirePracticeAction(editor, KeyAction.ToggleDakuten)
        assertEquals("かっ", editor.text.toString())
        applySumirePracticeAction(editor, KeyAction.ToggleKatakana)
        assertEquals("かッ", editor.text.toString())
    }

    @Test fun externalAndClipboardActionsAreNotExecuted() {
        val editor = editor("local")
        listOf(KeyAction.SwitchToNextIme, KeyAction.VoiceInput, KeyAction.Paste,
            KeyAction.Copy, KeyAction.ShowEmojiKeyboard, KeyAction.MoveToCustomKeyboard("other"))
            .forEach { applySumirePracticeAction(editor, it) }
        assertEquals("local", editor.text.toString())
        assertEquals(5, editor.selectionStart)
    }
}
