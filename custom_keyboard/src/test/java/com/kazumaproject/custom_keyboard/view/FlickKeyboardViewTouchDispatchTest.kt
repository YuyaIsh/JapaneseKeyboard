package com.kazumaproject.custom_keyboard.view

import android.app.Activity
import android.content.Context
import android.graphics.Rect
import android.os.Looper
import android.view.ContextThemeWrapper
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import androidx.test.core.app.ApplicationProvider
import com.kazumaproject.custom_keyboard.data.FlickAction
import com.kazumaproject.custom_keyboard.data.FlickDirection
import com.kazumaproject.custom_keyboard.data.DoubleTapBinding
import com.kazumaproject.custom_keyboard.data.DoubleTapPolicy
import com.kazumaproject.custom_keyboard.data.KeyAction
import com.kazumaproject.custom_keyboard.data.KeyCharacterCase
import com.kazumaproject.custom_keyboard.data.KeyData
import com.kazumaproject.custom_keyboard.data.KeyType
import com.kazumaproject.custom_keyboard.data.KeyboardLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class FlickKeyboardViewTouchDispatchTest {

    @Test
    fun setKeyboard_clearsActiveMotionTarget_doesNotDispatchStaleActionUp() {
        val listener = RecordingKeyboardActionListener()
        val keyboardView = keyboardView(listener)
        keyboardView.setKeyboard(pasteKeyLayout())
        layoutKeyboard(keyboardView)

        val pasteKey = keyboardView.getChildAt(0)
        val x = pasteKey.centerX()
        val y = pasteKey.centerY()
        keyboardView.dispatchTouch(MotionEvent.ACTION_DOWN, x, y, downTime = 100L, eventTime = 100L)

        keyboardView.setKeyboard(pasteKeyLayout())
        layoutKeyboard(keyboardView)
        keyboardView.dispatchTouch(MotionEvent.ACTION_UP, x, y, downTime = 100L, eventTime = 120L)

        assertFalse(listener.actions.contains(KeyAction.Paste))
    }

    @Test
    fun touchOutsideKeyHitRect_doesNotFallbackToNearestPasteKey() {
        val listener = RecordingKeyboardActionListener()
        val keyboardView = keyboardView(listener)
        keyboardView.setKeyboard(pasteKeyLayout())
        layoutKeyboard(keyboardView)

        val pasteKey = keyboardView.getChildAt(0)
        val pasteHitRect = Rect().also(pasteKey::getHitRect)
        val x = pasteKey.right + ((keyboardView.width - pasteKey.right) / 2f)
        val y = pasteKey.centerY()

        assertFalse(pasteHitRect.contains(x.toInt(), y.toInt()))

        keyboardView.dispatchTouch(MotionEvent.ACTION_DOWN, x, y, downTime = 200L, eventTime = 200L)
        keyboardView.dispatchTouch(MotionEvent.ACTION_UP, x, y, downTime = 200L, eventTime = 220L)

        assertFalse(listener.actions.contains(KeyAction.Paste))
    }

    @Test
    fun normalShiftKey_doubleTap_dispatchesShiftThenCapsLock() {
        val listener = RecordingKeyboardActionListener()
        val keyboardView = keyboardView(listener)
        keyboardView.setKeyboard(shiftKeyLayout())
        layoutKeyboard(keyboardView)
        val shiftKey = keyboardView.getChildAt(0)
        val x = shiftKey.centerX()
        val y = shiftKey.centerY()

        keyboardView.dispatchTouch(MotionEvent.ACTION_DOWN, x, y, 100L, 100L)
        keyboardView.dispatchTouch(MotionEvent.ACTION_UP, x, y, 100L, 120L)
        shadowOf(Looper.getMainLooper()).idleFor(100, TimeUnit.MILLISECONDS)
        keyboardView.dispatchTouch(MotionEvent.ACTION_DOWN, x, y, 220L, 220L)
        keyboardView.dispatchTouch(MotionEvent.ACTION_UP, x, y, 220L, 240L)

        assertTrue(listener.actions == listOf(KeyAction.ShiftKey, KeyAction.CapLockKey))
    }

    @Test
    fun characterCaseRefreshAfterFirstShiftTap_preservesSecondTapRecognition() {
        lateinit var keyboardView: FlickKeyboardView
        val listener = RecordingKeyboardActionListener { action ->
            if (action == KeyAction.ShiftKey) {
                keyboardView.setKeyCharacterCase(KeyCharacterCase.UPPERCASE)
            }
        }
        keyboardView = keyboardView(listener)
        keyboardView.setKeyboard(shiftKeyLayout())
        layoutKeyboard(keyboardView)
        val shiftKey = keyboardView.getChildAt(0)
        val x = shiftKey.centerX()
        val y = shiftKey.centerY()

        keyboardView.dispatchTouch(MotionEvent.ACTION_DOWN, x, y, 300L, 300L)
        keyboardView.dispatchTouch(MotionEvent.ACTION_UP, x, y, 300L, 320L)
        shadowOf(Looper.getMainLooper()).idleFor(100, TimeUnit.MILLISECONDS)
        keyboardView.dispatchTouch(MotionEvent.ACTION_DOWN, x, y, 420L, 420L)
        keyboardView.dispatchTouch(MotionEvent.ACTION_UP, x, y, 420L, 440L)

        assertTrue(listener.actions == listOf(KeyAction.ShiftKey, KeyAction.CapLockKey))
    }

    @Test
    fun normalCharacterKey_ignoresDoubleTapBindingAndDispatchesBothTaps() {
        val listener = RecordingKeyboardActionListener()
        val keyboardView = keyboardView(listener)
        keyboardView.setKeyboard(normalCharacterKeyWithInvalidBindingLayout())
        layoutKeyboard(keyboardView)
        val characterKey = keyboardView.getChildAt(0)
        val x = characterKey.centerX()
        val y = characterKey.centerY()

        keyboardView.dispatchTouch(MotionEvent.ACTION_DOWN, x, y, 500L, 500L)
        keyboardView.dispatchTouch(MotionEvent.ACTION_UP, x, y, 500L, 520L)
        keyboardView.dispatchTouch(MotionEvent.ACTION_DOWN, x, y, 620L, 620L)
        keyboardView.dispatchTouch(MotionEvent.ACTION_UP, x, y, 620L, 640L)

        assertTrue(
            listener.actions == listOf(
                KeyAction.Text("a"),
                KeyAction.Text("a")
            )
        )
    }

    @Test
    fun scaledKeyboardRejectsTouchesPastVisibleKeyAndAcceptsItsCenter() {
        val listener = RecordingKeyboardActionListener()
        val keyboard = keyboardView(listener)
        keyboard.setKeyboard(pasteKeyLayout())
        layoutKeyboard(keyboard)
        keyboard.pivotX = 0f; keyboard.pivotY = 0f
        keyboard.scaleX = .5f; keyboard.scaleY = .4f
        val key = keyboard.getChildAt(0)
        val location = IntArray(2).also(key::getLocationOnScreen)
        val y = location[1] + key.height * .2f
        val outsideX = location[0] + key.width * .75f
        keyboard.dispatchTouch(MotionEvent.ACTION_DOWN, outsideX, y, 100L, 100L)
        keyboard.dispatchTouch(MotionEvent.ACTION_UP, outsideX, y, 100L, 120L)
        assertTrue(listener.actions.isEmpty())
        val insideX = location[0] + key.width * .25f
        keyboard.dispatchTouch(MotionEvent.ACTION_DOWN, insideX, y, 200L, 200L)
        keyboard.dispatchTouch(MotionEvent.ACTION_UP, insideX, y, 200L, 220L)
        assertTrue(listener.actions == listOf(KeyAction.Paste))
    }

    @Test
    fun cursorModeAfterLongPress_usesTouchPositionInsteadOfViewOrigin() {
        val listener = RecordingKeyboardActionListener()
        val keyboard = keyboardView(listener)
        keyboard.setKeyboard(pasteKeyLayout())
        layoutKeyboard(keyboard)
        keyboard.dispatchTouch(MotionEvent.ACTION_DOWN, 110f, 60f, 100L, 100L)
        keyboard.dispatchTouch(MotionEvent.ACTION_MOVE, 100f, 60f, 100L, 200L)
        // IMEService enters cursor mode from the long-press callback, without another DOWN.
        keyboard.setCursorMode(true)
        keyboard.dispatchTouch(MotionEvent.ACTION_MOVE, 98f, 60f, 100L, 700L)
        assertTrue(listener.actions.isEmpty())
        keyboard.dispatchTouch(MotionEvent.ACTION_MOVE, 60f, 60f, 100L, 720L)
        assertTrue(listener.actions == listOf(KeyAction.MoveCursorLeft))
        keyboard.dispatchTouch(MotionEvent.ACTION_MOVE, 100f, 60f, 100L, 740L)
        assertTrue(listener.actions == listOf(KeyAction.MoveCursorLeft, KeyAction.MoveCursorRight))
        keyboard.dispatchTouch(MotionEvent.ACTION_CANCEL, 100f, 60f, 100L, 750L)
    }

    @Test
    fun cursorModeAfterLongPress_consumesSpaceWhenTrackedFingerLiftsFirst() {
        verifySpaceCursorRelease(spaceFingerLiftsFirst = true)
    }

    @Test
    fun cursorModeAfterLongPress_consumesSpaceWhenOtherFingerLiftsFirst() {
        verifySpaceCursorRelease(spaceFingerLiftsFirst = false)
    }

    private fun verifySpaceCursorRelease(spaceFingerLiftsFirst: Boolean) {
        lateinit var keyboard: FlickKeyboardView
        val longPresses = mutableListOf<KeyAction>()
        val longPressReleases = mutableListOf<KeyAction>()
        val listener = object : RecordingKeyboardActionListener() {
            override fun onFlickActionLongPress(action: KeyAction) {
                longPresses += action
                keyboard.setCursorMode(true)
            }

            override fun onFlickActionUpAfterLongPress(action: KeyAction, isFlick: Boolean) {
                longPressReleases += action
            }
        }
        keyboard = keyboardView(listener)
        keyboard.setKeyboard(
            KeyboardLayout(
                keys = listOf(
                    KeyData(
                        label = "Space",
                        row = 0,
                        column = 0,
                        isFlickable = true,
                        action = KeyAction.Space,
                        keyType = KeyType.CROSS_FLICK,
                        isSpecialKey = true,
                        keyId = "space_convert_key"
                    )
                ),
                flickKeyMaps = mapOf(
                    "space_convert_key" to listOf(
                        mapOf(FlickDirection.TAP to FlickAction.Action(KeyAction.Space))
                    )
                ),
                columnCount = 2,
                rowCount = 1
            )
        )
        Robolectric.buildActivity(Activity::class.java).setup().use { activity ->
            activity.get().setContentView(keyboard, ViewGroup.LayoutParams(240, 120))
            layoutKeyboard(keyboard)
            keyboard.dispatchTouch(MotionEvent.ACTION_DOWN, 300f, 60f, 100L, 100L)
            val secondPointer = 1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT
            keyboard.dispatchTwoFingerTouch(MotionEvent.ACTION_POINTER_DOWN or secondPointer, 110f, 200L)
            keyboard.dispatchTwoFingerTouch(MotionEvent.ACTION_MOVE, 105f, 250L)
            shadowOf(Looper.getMainLooper()).idleFor(1, TimeUnit.SECONDS)
            assertEquals(listOf(KeyAction.Space), longPresses)
            keyboard.dispatchTwoFingerTouch(MotionEvent.ACTION_MOVE, 103f, 1300L)
            assertEquals(emptyList<KeyAction>(), listener.actions)
            keyboard.dispatchTwoFingerTouch(MotionEvent.ACTION_MOVE, 65f, 1320L)
            val liftedPointer = if (spaceFingerLiftsFirst) secondPointer else 0
            keyboard.dispatchTwoFingerTouch(MotionEvent.ACTION_POINTER_UP or liftedPointer, 65f, 1340L)
            val expected = if (spaceFingerLiftsFirst) {
                keyboard.dispatchTouch(MotionEvent.ACTION_MOVE, 300f, 60f, 100L, 1360L)
                keyboard.dispatchTouch(MotionEvent.ACTION_UP, 300f, 60f, 100L, 1380L)
                listOf(KeyAction.MoveCursorLeft)
            } else {
                keyboard.dispatchTouch(MotionEvent.ACTION_MOVE, 105f, 60f, 200L, 1360L, pointerId = 1)
                keyboard.dispatchTouch(MotionEvent.ACTION_UP, 105f, 60f, 200L, 1380L, pointerId = 1)
                listOf(KeyAction.MoveCursorLeft, KeyAction.MoveCursorRight)
            }
            assertEquals(expected, listener.actions)
            assertTrue(longPressReleases.isEmpty())

            keyboard.dispatchTouch(MotionEvent.ACTION_DOWN, 100f, 60f, 1400L, 1400L)
            keyboard.dispatchTouch(MotionEvent.ACTION_UP, 100f, 60f, 1400L, 1420L)
            assertEquals(expected + KeyAction.Space, listener.actions)
        }
    }

    private fun FlickKeyboardView.dispatchTwoFingerTouch(action: Int, secondX: Float, time: Long) {
        val pointers = Array(2) { index ->
            MotionEvent.PointerProperties().apply {
                id = index
                toolType = MotionEvent.TOOL_TYPE_FINGER
            }
        }
        val positions = arrayOf(300f, secondX).map { position ->
            MotionEvent.PointerCoords().apply {
                x = position
                y = 60f
            }
        }.toTypedArray()
        val event = MotionEvent.obtain(
            100L, time, action, 2, pointers, positions, 0, 0, 1f, 1f, 0, 0, 0, 0
        )
        onTouchEvent(event)
        event.recycle()
    }

    private fun keyboardView(
        listener: FlickKeyboardView.OnKeyboardActionListener
    ): FlickKeyboardView {
        val context = ContextThemeWrapper(
            ApplicationProvider.getApplicationContext<Context>(),
            com.google.android.material.R.style.Theme_Material3_DayNight_NoActionBar
        )
        return FlickKeyboardView(context).apply {
            setOnKeyboardActionListener(listener)
        }
    }

    private fun pasteKeyLayout(): KeyboardLayout {
        val pasteKey = KeyData(
            label = PASTE_KEY_LABEL,
            row = 0,
            column = 0,
            isFlickable = false,
            action = KeyAction.Paste,
            isSpecialKey = true,
            keyId = PASTE_KEY_ID,
            keyType = KeyType.CROSS_FLICK
        )
        return KeyboardLayout(
            keys = listOf(pasteKey),
            flickKeyMaps = mapOf(
                PASTE_KEY_ID to listOf(
                    mapOf(FlickDirection.TAP to FlickAction.Action(KeyAction.Paste))
                )
            ),
            columnCount = 2,
            rowCount = 1
        )
    }

    private fun shiftKeyLayout(): KeyboardLayout {
        val shiftKey = KeyData(
            label = "",
            row = 0,
            column = 0,
            isFlickable = false,
            action = KeyAction.ShiftKey,
            isSpecialKey = true,
            keyId = "shift",
            keyType = KeyType.NORMAL,
            doubleTapBinding = DoubleTapBinding(
                KeyAction.CapLockKey,
                DoubleTapPolicy.PROMOTE
            )
        )
        return KeyboardLayout(
            keys = listOf(shiftKey),
            flickKeyMaps = emptyMap(),
            columnCount = 1,
            rowCount = 1
        )
    }

    private fun normalCharacterKeyWithInvalidBindingLayout(): KeyboardLayout {
        val characterKey = KeyData(
            label = "a",
            row = 0,
            column = 0,
            isFlickable = false,
            action = KeyAction.Text("a"),
            isSpecialKey = false,
            keyId = "a",
            keyType = KeyType.NORMAL,
            doubleTapBinding = DoubleTapBinding(
                KeyAction.Copy,
                DoubleTapPolicy.PROMOTE
            )
        )
        return KeyboardLayout(
            keys = listOf(characterKey),
            flickKeyMaps = emptyMap(),
            columnCount = 1,
            rowCount = 1
        )
    }

    private fun layoutKeyboard(keyboardView: FlickKeyboardView) {
        val widthSpec = View.MeasureSpec.makeMeasureSpec(240, View.MeasureSpec.EXACTLY)
        val heightSpec = View.MeasureSpec.makeMeasureSpec(120, View.MeasureSpec.EXACTLY)
        keyboardView.measure(widthSpec, heightSpec)
        keyboardView.layout(0, 0, 240, 120)
    }

    private fun FlickKeyboardView.dispatchTouch(
        action: Int,
        x: Float,
        y: Float,
        downTime: Long,
        eventTime: Long,
        pointerId: Int = 0
    ) {
        val pointer = MotionEvent.PointerProperties().apply {
            id = pointerId
            toolType = MotionEvent.TOOL_TYPE_FINGER
        }
        val position = MotionEvent.PointerCoords().apply {
            this.x = x
            this.y = y
        }
        val event = MotionEvent.obtain(
            downTime, eventTime, action, 1, arrayOf(pointer), arrayOf(position),
            0, 0, 1f, 1f, 0, 0, 0, 0
        )
        onTouchEvent(event)
        event.recycle()
    }

    private fun View.centerX(): Float = left + width / 2f

    private fun View.centerY(): Float = top + height / 2f

    private open class RecordingKeyboardActionListener(
        private val afterAction: (KeyAction) -> Unit = {}
    ) : FlickKeyboardView.OnKeyboardActionListener {
        val actions = mutableListOf<KeyAction>()

        override fun onPress(action: KeyAction) = Unit

        override fun onAction(action: KeyAction, isFlick: Boolean) {
            actions += action
            afterAction(action)
        }

        override fun onActionLongPress(action: KeyAction) = Unit

        override fun onActionUpAfterLongPress(action: KeyAction) = Unit

        override fun onFlickDirectionChanged(direction: FlickDirection) = Unit

        override fun onFlickActionLongPress(action: KeyAction) = Unit

        override fun onFlickActionUpAfterLongPress(action: KeyAction, isFlick: Boolean) = Unit
    }

    private companion object {
        private const val PASTE_KEY_ID = "paste_action_key"
        private const val PASTE_KEY_LABEL = "PasteActionKey"
    }
}
