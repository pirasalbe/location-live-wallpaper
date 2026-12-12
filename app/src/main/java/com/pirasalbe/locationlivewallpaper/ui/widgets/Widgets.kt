package com.pirasalbe.locationlivewallpaper.ui.widgets

import android.content.Context
import android.graphics.Typeface
import android.text.InputType
import android.view.Gravity
import android.view.inputmethod.EditorInfo
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.widget.doAfterTextChanged
import com.google.android.material.card.MaterialCardView
import com.google.android.material.materialswitch.MaterialSwitch
import com.google.android.material.slider.Slider
import com.google.android.material.textfield.MaterialAutoCompleteTextView
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import com.pirasalbe.locationlivewallpaper.R
import kotlin.math.roundToInt
import com.google.android.material.R as M

fun Context.dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

/**
 * Outlined dropdown. Pass [unchangedLabel] to prepend an "Unchanged" entry; choosing it reports null.
 */
fun <T> dropdownField(
    context: Context,
    hint: String,
    items: List<T>,
    label: (T) -> String,
    initial: T?,
    unchangedLabel: String? = null,
    onSelected: (T?) -> Unit,
): TextInputLayout {
    val box =
        TextInputLayout(context).apply {
            this.hint = hint
            boxBackgroundMode = TextInputLayout.BOX_BACKGROUND_OUTLINE
            endIconMode = TextInputLayout.END_ICON_DROPDOWN_MENU
        }
    val labels = (if (unchangedLabel != null) listOf(unchangedLabel) else emptyList()) + items.map(label)
    val auto =
        MaterialAutoCompleteTextView(context).apply {
            inputType = InputType.TYPE_NULL
            setSimpleItems(labels.toTypedArray())
            setText(initial?.let(label) ?: unchangedLabel ?: labels.firstOrNull() ?: "", false)
        }
    box.addView(auto)
    auto.setOnItemClickListener { _, _, position, _ ->
        val offset = if (unchangedLabel != null) 1 else 0
        if (unchangedLabel != null && position == 0) {
            onSelected(null)
        } else {
            items.getOrNull(position - offset)?.let(onSelected)
        }
    }
    return box
}

/**
 * Slider with an optional numeric field and an optional on/off switch.
 *
 * - [optional] adds a switch; when it is off, [value] returns null ("leave unchanged") and
 *   [onChanged] receives null.
 * - [showInput] hides the numeric field for compact forms.
 */
class SliderRow(
    context: Context,
    label: String,
    from: Float,
    to: Float,
    step: Float,
    initial: Float?,
    unit: String,
    private val optional: Boolean = false,
    showInput: Boolean = true,
    default: Float = initial ?: from,
    private val format: (Float) -> String = { it.toString() },
    private val onChanged: (Float?) -> Unit = {},
) : LinearLayout(context) {
    private val slider = Slider(context)
    private val input = TextInputEditText(context)
    private val toggle = MaterialSwitch(context)
    private val valueText = TextView(context)
    private var syncing = false

    init {
        orientation = VERTICAL

        addView(
            LinearLayout(context).apply {
                orientation = HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, context.dp(20), 0, context.dp(4))
                addView(
                    TextView(context).apply {
                        text = label
                        setTextAppearance(M.style.TextAppearance_Material3_TitleMedium)
                    },
                    LinearLayout.LayoutParams(0, -2, 1f),
                )
                if (!showInput) {
                    valueText.setTextAppearance(M.style.TextAppearance_Material3_BodyMedium)
                    addView(valueText, LinearLayout.LayoutParams(-2, -2))
                }
                if (optional) {
                    toggle.isChecked = initial != null
                    addView(toggle, LinearLayout.LayoutParams(-2, -2))
                }
            },
        )

        slider.valueFrom = from
        slider.valueTo = to
        slider.stepSize = step
        slider.value = snap(initial ?: default)

        val inputBox =
            TextInputLayout(context).apply {
                hint = unit
                boxBackgroundMode = TextInputLayout.BOX_BACKGROUND_OUTLINE
            }
        input.inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
        input.imeOptions = EditorInfo.IME_ACTION_DONE
        input.gravity = Gravity.END or Gravity.CENTER_VERTICAL
        input.setTextAppearance(M.style.TextAppearance_Material3_BodyLarge)
        input.setText(format(slider.value))
        inputBox.addView(input)

        addView(
            LinearLayout(context).apply {
                orientation = HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                addView(slider, LinearLayout.LayoutParams(0, -2, 1f))
                if (showInput) addView(inputBox, LinearLayout.LayoutParams(context.dp(96), -2).apply { marginStart = context.dp(12) })
            },
        )

        slider.isEnabled = enabled()
        input.isEnabled = enabled()
        updateText()

        if (optional) {
            toggle.setOnCheckedChangeListener { _, _ ->
                slider.isEnabled = enabled()
                input.isEnabled = enabled()
                updateText()
                onChanged(value())
            }
        }
        slider.addOnChangeListener { _, value, _ ->
            if (syncing) return@addOnChangeListener
            syncing = true
            input.setText(format(value))
            input.setSelection(input.text?.length ?: 0)
            syncing = false
            updateText()
            onChanged(value())
        }
        input.doAfterTextChanged {
            if (syncing) return@doAfterTextChanged
            val typed = input.text?.toString()?.toFloatOrNull() ?: return@doAfterTextChanged
            val snapped = snap(typed)
            if (snapped != slider.value) {
                syncing = true
                slider.value = snapped
                syncing = false
            }
            updateText()
            onChanged(snapped)
        }
        input.setOnFocusChangeListener { _, hasFocus ->
            if (!hasFocus) {
                syncing = true
                input.setText(format(slider.value))
                input.setSelection(input.text?.length ?: 0)
                syncing = false
            }
        }
    }

    /** Current value, or null when this row is optional and switched off. */
    fun value(): Float? = if (optional && !toggle.isChecked) null else slider.value

    private fun enabled() = !optional || toggle.isChecked

    private fun updateText() {
        valueText.text = if (optional && !toggle.isChecked) context.getString(R.string.unchanged) else format(slider.value)
    }

    private fun snap(value: Float): Float {
        val steps = ((value - slider.valueFrom) / slider.stepSize).roundToInt()
        return (slider.valueFrom + steps * slider.stepSize).coerceIn(slider.valueFrom, slider.valueTo)
    }
}

/** Monospace, selectable card used for intent snippets. */
fun codeBlock(
    context: Context,
    text: String,
) = com.google.android.material.card.MaterialCardView(context).apply {
    radius = context.dp(12).toFloat()
    cardElevation = 0f
    setContentPadding(context.dp(12), context.dp(10), context.dp(12), context.dp(10))
    addView(
        TextView(context).apply {
            this.text = text
            typeface = Typeface.MONOSPACE
            setTextAppearance(M.style.TextAppearance_Material3_BodySmall)
            setTextIsSelectable(true)
        },
    )
}
