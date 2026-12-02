package com.kazumaproject.markdownhelperkeyboard.setting_activity.ui.setting

import android.os.Bundle
import android.content.Context
import android.text.InputType
import android.view.inputmethod.InputMethodManager
import androidx.core.widget.doAfterTextChanged
import com.kazumaproject.tenkey.extensions.getDakutenSmallChar
import com.kazumaproject.tenkey.extensions.toggleDakutenWithSeion
import com.kazumaproject.tenkey.extensions.toggleHandakutenWithSeion
import com.kazumaproject.core.domain.extensions.hiraganaToKatakana
import com.kazumaproject.core.domain.extensions.katakanaToHiragana
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.widget.*
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.kazumaproject.core.domain.flick.FlickGestureMath
import com.kazumaproject.core.domain.flick.FlickThresholdShape
import com.kazumaproject.custom_keyboard.data.FlickDirection
import com.kazumaproject.custom_keyboard.data.KeyAction
import com.kazumaproject.custom_keyboard.data.KeyboardInputMode
import com.kazumaproject.custom_keyboard.view.FlickKeyboardView
import com.kazumaproject.custom_keyboard.view.KeyHitTestMode
import com.kazumaproject.markdownhelperkeyboard.R
import com.kazumaproject.markdownhelperkeyboard.setting_activity.AppPreference
import com.kazumaproject.markdownhelperkeyboard.setting_activity.ui.candidate_view_height_setting.configureFlickKeyboardPreview
import com.kazumaproject.markdownhelperkeyboard.setting_activity.ui.candidate_view_height_setting.createPreviewSumireKeyboardLayout
import com.kazumaproject.markdownhelperkeyboard.sumire_special_key.SumireSpecialKeyActionResolver
import com.kazumaproject.markdownhelperkeyboard.sumire_special_key.SumireSpecialKeyRepository
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

/** A detached practice surface: it never obtains an InputConnection or dispatches external actions. */
@AndroidEntryPoint
class SumireInputTuningFragment : Fragment(R.layout.fragment_sumire_input_tuning) {
    @Inject lateinit var appPreference: AppPreference
    @Inject lateinit var specialKeys: SumireSpecialKeyRepository

    private var keyboard: FlickKeyboardView? = null
    private var practice: EditText? = null
    private var sensitivity = 100
    private var delay = 300
    private var width = 160
    private var height = 160
    private var shape = FlickThresholdShape.Radial
    private var mode = KeyboardInputMode.HIRAGANA
    private var threshold: TextView? = null
    private val numericEditors = mutableListOf<EditText>()
    private var practiceMode = KeyboardInputMode.HIRAGANA
    private val sliders = mutableListOf<SeekBar>()
    private var shapeSpinner: Spinner? = null

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        sensitivity = savedInstanceState?.getInt("sensitivity") ?: appPreference.flick_sensitivity_preference ?: 100
        delay = savedInstanceState?.getInt("delay") ?: appPreference.long_press_timeout_preference ?: 300
        width = savedInstanceState?.getInt("width") ?: appPreference.flick_key_width_scale_percent ?: 160
        height = savedInstanceState?.getInt("height") ?: appPreference.flick_key_height_scale_percent ?: 160
        shape = FlickThresholdShape.fromPreferenceValue(savedInstanceState?.getString("shape") ?: appPreference.flick_threshold_shape_preference)
        mode = KeyboardInputMode.entries.firstOrNull { it.name == savedInstanceState?.getString("mode") } ?: KeyboardInputMode.HIRAGANA
        practiceMode = mode
        keyboard = view.findViewById(R.id.practiceKeyboard)
        practice = view.findViewById<EditText>(R.id.practiceText).apply {
            showSoftInputOnFocus = false
            setText(savedInstanceState?.getString("practice").orEmpty())
            setSelection(text.length)
            setOnFocusChangeListener { _, focused ->
                if (focused && mode != practiceMode) { mode = practiceMode; loadLayout() }
            }
        }
        view.post {
            if (isAdded && this.view === view) {
                (requireContext().getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager)
                    .hideSoftInputFromWindow(view.windowToken, 0)
            }
        }
        val controls = view.findViewById<LinearLayout>(R.id.tuningControls)
        controls.addView(TextView(requireContext()).apply { setText(R.string.sumire_tuning_description) })
        addSlider(controls, R.id.tuningSensitivity, R.string.flick_sensitivity_title, 1, 200, sensitivity, "") { sensitivity = it }
        controls.addView(TextView(requireContext()).apply { setText(R.string.flick_threshold_shape_title) })
        shapeSpinner = Spinner(requireContext()).apply {
            id = R.id.tuningShape
            adapter = ArrayAdapter(requireContext(), android.R.layout.simple_spinner_dropdown_item,
                resources.getStringArray(R.array.flick_threshold_shape_entries))
            setSelection(shape.ordinal)
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(parent: AdapterView<*>?, item: View?, position: Int, rowId: Long) {
                    shape = FlickThresholdShape.entries[position]
                    updatePreview()
                }
                override fun onNothingSelected(parent: AdapterView<*>?) = Unit
            }
            controls.addView(this)
        }
        addSlider(controls, R.id.tuningDelay, R.string.long_press_timeout_preference_title, 100, 2000, delay, " ms") { delay = it }
        addSlider(controls, R.id.tuningWidth, R.string.sumire_tuning_width, 40, 220, width, "%") { width = it }
        addSlider(controls, R.id.tuningHeight, R.string.sumire_tuning_height, 40, 220, height, "%") { height = it }
        threshold = TextView(requireContext()).also { controls.addView(it) }
        keyboard?.let {
            configureFlickKeyboardPreview(requireContext(), appPreference, it,
                appPreference.sumire_keymap_guide_japanese, true)
            it.setTfbiPopupPresentationMode(appPreference.flick_tfbi_popup_presentation)
            it.setTfbiFlickStartPositionMode(appPreference.flick_tfbi_flick_start_position)
            it.setOnKeyboardActionListener(object : FlickKeyboardView.OnKeyboardActionListener {
                override fun onPress(action: KeyAction) = Unit
                override fun onAction(action: KeyAction, isFlick: Boolean) = performPracticeAction(action)
                override fun onActionLongPress(action: KeyAction) = Unit
                override fun onActionUpAfterLongPress(action: KeyAction) = performPracticeAction(action)
                override fun onFlickDirectionChanged(direction: FlickDirection) = Unit
                override fun onFlickActionLongPress(action: KeyAction) = Unit
                override fun onFlickActionUpAfterLongPress(action: KeyAction, isFlick: Boolean) = performPracticeAction(action)
            })
        }
        view.findViewById<Button>(R.id.saveTuning).setOnClickListener {
            if (numericEditors.any { it.tag == false }) return@setOnClickListener
            appPreference.flick_sensitivity_preference = sensitivity
            appPreference.flick_threshold_shape_preference = shape.preferenceValue
            appPreference.long_press_timeout_preference = delay
            appPreference.flick_key_width_scale_percent = width
            appPreference.flick_key_height_scale_percent = height
            Toast.makeText(requireContext(), R.string.sumire_tuning_saved, Toast.LENGTH_SHORT).show()
        }
        view.findViewById<Button>(R.id.resetTuning).setOnClickListener {
            listOf(100, 300, 160, 160).forEachIndexed { index, value ->
                sliders[index].progress = value - (sliders[index].tag as Int)
            }
            listOf(100, 300, 160, 160).forEachIndexed { index, value -> numericEditors[index].setText(value.toString()) }
            shapeSpinner?.setSelection(FlickThresholdShape.Radial.ordinal)
        }
        view.findViewById<Button>(R.id.clearPractice).setOnClickListener { practice?.text?.clear() }
        practice?.requestFocus()
        updatePreview()
        loadLayout()
    }

    private fun addSlider(parent: LinearLayout, viewId: Int, titleId: Int, minimum: Int,
                          maximum: Int, value: Int, unit: String, update: (Int) -> Unit) {
        val row = LinearLayout(requireContext())
        val label = TextView(requireContext()).apply { text = "${getString(titleId)} ($minimum–$maximum$unit)" }
        row.addView(label, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val number = EditText(requireContext()).apply {
            id = when (viewId) {
                R.id.tuningSensitivity -> R.id.tuningSensitivityValue
                R.id.tuningDelay -> R.id.tuningDelayValue
                R.id.tuningWidth -> R.id.tuningWidthValue
                else -> R.id.tuningHeightValue
            }
            contentDescription = getString(titleId)
            inputType = InputType.TYPE_CLASS_NUMBER
            setSingleLine(true)
            showSoftInputOnFocus = false
            importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO
            minEms = 4
            setText(value.toString())
            setOnFocusChangeListener { _, focused ->
                if (focused && mode != KeyboardInputMode.SYMBOLS) {
                    practiceMode = mode
                    mode = KeyboardInputMode.SYMBOLS
                    loadLayout()
                }
            }
        }
        row.addView(number)
        parent.addView(row)
        numericEditors.add(number)
        var editingNumber = false
        val slider = SeekBar(requireContext()).apply {
            id = viewId
            tag = minimum
            max = maximum - minimum
            progress = value.coerceIn(minimum, maximum) - minimum
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    val current = progress + minimum
                    update(current)
                    if (!editingNumber && number.text.toString() != current.toString()) number.setText(current.toString())
                    updatePreview()
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
                override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
            })
        }
        number.doAfterTextChanged {
            val current = it?.toString()?.toIntOrNull()
            val valid = current != null && current in minimum..maximum
            number.error = if (valid || it.isNullOrEmpty()) null else "$minimum–$maximum"
            number.tag = valid
            view?.findViewById<Button>(R.id.saveTuning)?.isEnabled = numericEditors.all { editor -> editor.tag != false }
            if (valid) {
                editingNumber = true
                slider.progress = current!! - minimum
                editingNumber = false
            }
        }

        sliders.add(slider)
        parent.addView(slider)
    }

    private fun updatePreview() {
        keyboard?.apply {
            setFlickSensitivityValue(sensitivity)
            setFlickThresholdShape(shape)
            setLongPressTimeout(delay.toLong())
            applyKeySizing(width, height, appPreference.flick_key_icon_scale_percent ?: 80,
                appPreference.flick_key_text_size_sp ?: 16f,
                appPreference.flick_special_key_text_size_sp ?: 12f)
        }
        val slop = ViewConfiguration.get(requireContext()).scaledTouchSlop
        val px = FlickGestureMath.thresholdPxForSensitivity(sensitivity, slop, 1.5f, 3.5f, 4.25f)
        val density = resources.displayMetrics.density
        threshold?.text = getString(R.string.sumire_tuning_threshold, slop, slop / density, px, px / density)
    }

    private fun loadLayout() {
        val inputMode = mode
        viewLifecycleOwner.lifecycleScope.launch {
            val actions = specialKeys.observeAllActionOverrides().first()
            val placements = specialKeys.observeAllPlacementOverrides().first()
            if (mode != inputMode) return@launch
            val type = appPreference.sumire_input_method
            val layout = createPreviewSumireKeyboardLayout(requireContext(), appPreference,
                inputMode, type, actions, placements)
            keyboard?.apply {
                setSumireSpecialKeyActionResolver(SumireSpecialKeyActionResolver(actions)::resolve, type, inputMode.name)
                setKeyboard(layout, KeyHitTestMode.NEAREST_KEY)
            }
        }
    }

    private fun performPracticeAction(action: KeyAction) {
        val numeric = numericEditors.firstOrNull { it.hasFocus() }
        if (numeric != null) {
            when (action) {
                is KeyAction.Text -> if (action.text.all { it in '0'..'9' }) applySumirePracticeAction(numeric, action)
                is KeyAction.InputText -> if (action.text.all { it in '0'..'9' }) applySumirePracticeAction(numeric, action)
                KeyAction.Delete, KeyAction.Backspace, KeyAction.MoveCursorLeft, KeyAction.MoveCursorRight -> applySumirePracticeAction(numeric, action)
                KeyAction.Enter, KeyAction.Confirm -> practice?.requestFocus()
                else -> Unit
            }
            return
        }
        val nextMode = when (action) {
            KeyAction.SwitchToKanaLayout -> KeyboardInputMode.HIRAGANA
            KeyAction.SwitchToEnglishLayout -> KeyboardInputMode.ENGLISH
            KeyAction.SwitchToNumberLayout -> KeyboardInputMode.SYMBOLS
            KeyAction.ChangeInputMode -> KeyboardInputMode.entries[(mode.ordinal + 1) % KeyboardInputMode.entries.size]
            else -> null
        }
        if (nextMode != null) {
            mode = nextMode
            practiceMode = mode
            loadLayout()
        } else {
            practice?.let { applySumirePracticeAction(it, action) }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt("sensitivity", sensitivity)
        outState.putInt("delay", delay)
        outState.putInt("width", width)
        outState.putInt("height", height)
        outState.putString("shape", shape.preferenceValue)
        outState.putString("mode", practiceMode.name)
        outState.putString("practice", practice?.text?.toString())
    }

    override fun onDestroyView() {
        keyboard = null
        practice = null
        threshold = null
        shapeSpinner = null
        sliders.clear()
        numericEditors.clear()
        super.onDestroyView()
    }
}

/** Whitelisted local editing only; unsupported actions cannot escape to the IME or another app. */
internal fun applySumirePracticeAction(editor: EditText, action: KeyAction) {
    val text = editor.text
    val start = minOf(editor.selectionStart, editor.selectionEnd).coerceAtLeast(0)
    val end = maxOf(editor.selectionStart, editor.selectionEnd).coerceAtLeast(start)
    val inserted = when (action) {
        is KeyAction.Text -> action.text
        is KeyAction.InputText -> action.text
        KeyAction.Space, KeyAction.CommitAndInsertSpace, KeyAction.ForceHalfWidthSpace -> " "
        KeyAction.ForceFullWidthSpace -> "　"
        KeyAction.Enter, KeyAction.NewLine, KeyAction.ForceNewLine -> "\n"
        else -> null
    }
    when {
        inserted != null -> { text.replace(start, end, inserted); editor.setSelection(start + inserted.length) }
        action == KeyAction.Delete || action == KeyAction.Backspace -> {
            val deleteStart = if (start != end || start == 0) start else Character.offsetByCodePoints(text, start, -1)
            text.delete(deleteStart, end)
            editor.setSelection(deleteStart)
        }
        action == KeyAction.MoveCursorLeft -> editor.setSelection(if (start == 0) 0 else Character.offsetByCodePoints(text, start, -1))
        action == KeyAction.MoveCursorRight -> editor.setSelection(if (end == text.length) end else Character.offsetByCodePoints(text, end, 1))
        action == KeyAction.SelectAll -> editor.selectAll()
        start == end && start > 0 -> {
            val previous = text[start - 1]
            val transformed: String? = when (action) {
                KeyAction.ToggleDakuten -> previous.getDakutenSmallChar()?.toString()
                KeyAction.ToggleDakutenOnly -> previous.toggleDakutenWithSeion()?.toString()
                KeyAction.ToggleHandakutenOnly -> previous.toggleHandakutenWithSeion()?.toString()
                KeyAction.ToggleCase -> if (previous.isLowerCase()) previous.uppercase() else previous.lowercase()
                KeyAction.ToggleKatakana -> if (previous in 'ぁ'..'ゖ') previous.toString().hiraganaToKatakana()
                    else previous.toString().katakanaToHiragana()
                else -> null
            }
            if (transformed != null) {
                text.replace(start - 1, start, transformed)
                editor.setSelection(start - 1 + transformed.length)
            }
        }
    }
}
