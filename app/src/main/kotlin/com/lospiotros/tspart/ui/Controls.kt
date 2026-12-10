package com.lospiotros.tspart.ui

import com.lospiotros.tspart.tr
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.InputChip
import androidx.compose.material3.TextButton
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import com.lospiotros.tspart.data.Field

/**
 * Shows one engine setting with the right control. `value` is the engine's or the user's.
 * [extra]: a line shown under the value (e.g. the rough plot time next to the dot count).
 * Holding the setting's name shows what it does.
 */
@Composable
fun FieldControl(f: Field, value: Any?, enabled: Boolean, extra: ((Double) -> String?)? = null, onChange: (Any) -> Unit) {
  if (f.key == "pens") { PensField(f, value?.toString() ?: "", enabled, onChange); return }
  when (f.kind) {
    "int", "float" -> SliderField(f, (value as? Number)?.toDouble() ?: f.min ?: 0.0, enabled, extra, onChange)
    "number" -> NumberField(f, (value as? Number)?.toDouble() ?: 0.0, enabled, onChange)
    "bool" -> SwitchField(f, value == true, enabled, onChange)
    "choice" -> ChoiceField(f, value?.toString(), enabled, onChange)
    "text" -> TextSetting(f, value?.toString() ?: "", enabled, onChange)
  }
}

/** The setting's name; hold it to read what the setting does. */
@Composable
private fun Label(f: Field, modifier: Modifier = Modifier) = WithHelp(fieldLongHelp(f.key, f.help)) {
  Text(f.label, style = MaterialTheme.typography.bodyLarge, modifier = modifier)
}

/** The grey line under a setting, unless help lines are switched off. */
@Composable
private fun FieldHint(f: Field) {
  val h = fieldHelp(f.key, f.help)
  if (h.isNotEmpty()) Hint(h)
}

/** Free text (the signature). Applied on Done or when the field is left, like typed numbers.
 *  Done also closes the keyboard, so it never stays over the buttons below. */
@Composable
private fun TextSetting(f: Field, v: String, enabled: Boolean, onChange: (Any) -> Unit) {
  var text by remember(f.key, v) { mutableStateOf(v) }
  val apply = { if (text.trim() != v) onChange(text.trim()) }
  val focus = LocalFocusManager.current
  var focused by remember { mutableStateOf(false) }
  OutlinedTextField(
    value = text, enabled = enabled, singleLine = true,
    onValueChange = { text = it.take(40) },
    label = { Text(f.label) },
    supportingText = { Text(if (text.trim() != v) tr("Press Done to use it.") else fieldHelp(f.key, f.help)) },
    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
    // leaving the field applies the text (onFocusChanged below)
    keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp).onFocusChanged { s ->
      if (focused && !s.isFocused) apply()
      focused = s.isFocused
    },
  )
}

fun formatValue(f: Field, v: Double): String {
  val step = f.step ?: 1.0
  return when {
    f.kind == "int" -> "%,d".format(v.roundToLong())
    step >= 1 -> "%.0f".format(v)
    step >= 0.1 -> "%.1f".format(v)
    else -> "%.2f".format(v)
  } + if (f.unit.isNotEmpty()) " ${f.unit}" else ""
}

@Composable
private fun SliderField(f: Field, v: Double, enabled: Boolean, extra: ((Double) -> String?)?, onChange: (Any) -> Unit) {
  val lo = f.min ?: 0.0
  val hi = f.max ?: 1.0
  val step = f.step ?: ((hi - lo) / 100)
  Column(Modifier.padding(vertical = 4.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      Label(f, Modifier.weight(1f))
      Text(formatValue(f, v), style = MaterialTheme.typography.titleSmall.merge(Numbers))
    }
    extra?.invoke(v)?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary) }
    Slider(
      value = v.toFloat().coerceIn(lo.toFloat(), hi.toFloat()),
      onValueChange = { x ->
        val snapped = lo + ((x - lo) / step).roundToInt() * step
        onChange(if (f.kind == "int") snapped.roundToInt() else (snapped * 1e6).roundToLong() / 1e6)
      },
      valueRange = lo.toFloat()..hi.toFloat(), enabled = enabled,
      modifier = Modifier.semantics {
        contentDescription = f.label
        stateDescription = formatValue(f, v) + (extra?.invoke(v)?.let { ", $it" } ?: "")
      },
    )
    FieldHint(f)
  }
}

@Composable
private fun NumberField(f: Field, v: Double, enabled: Boolean, onChange: (Any) -> Unit) {
  // Typed numbers are applied on Done or when the field is left, not on every key: typing 1500
  // must not pass through 1, 15 and 150. A number out of range is never applied.
  var text by remember(f.key, v) { mutableStateOf(trimNumber(v)) }
  val parsed = text.replace(',', '.').toDoubleOrNull()
  val bad = parsed == null || (f.min != null && parsed < f.min) || (f.max != null && parsed > f.max)
  val apply = { if (!bad && parsed != null && parsed != v) onChange(parsed) }
  val focus = LocalFocusManager.current
  var focused by remember { mutableStateOf(false) }
  Column(Modifier.padding(vertical = 4.dp)) {
    OutlinedTextField(
      value = text, enabled = enabled, singleLine = true,
      onValueChange = { text = it },
      label = { Text(f.label) },
      suffix = { if (f.unit.isNotEmpty()) Text(f.unit) },
      isError = bad,
      supportingText = {
        Text(when {
          bad -> tr("Use a number from %s to %s").format(trimNumber(f.min ?: 0.0), trimNumber(f.max ?: 0.0)) +
            " " + tr("In use:") + " " + trimNumber(v)
          parsed != v -> tr("Press Done to use it.")
          else -> fieldHelp(f.key, f.help)
        })
      },
      keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
      // Done closes the keyboard and applies (on leaving the field); a bad number keeps the
      // keyboard open so the message above stays readable
      keyboardActions = KeyboardActions(onDone = { if (!bad) focus.clearFocus() }),
      modifier = Modifier.fillMaxWidth().onFocusChanged { s ->
        if (focused && !s.isFocused) { apply(); if (bad) text = trimNumber(v) }
        focused = s.isFocused
      },
    )
  }
}

private fun trimNumber(v: Double): String =
  if (v == v.roundToLong().toDouble()) v.roundToLong().toString() else "%s".format(v)

@Composable
private fun SwitchField(f: Field, v: Boolean, enabled: Boolean, onChange: (Any) -> Unit) {
  Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
    Column(Modifier.weight(1f)) {
      Label(f)
      FieldHint(f)
    }
    Switch(checked = v, onCheckedChange = { onChange(it) }, enabled = enabled)
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChoiceField(f: Field, v: String?, enabled: Boolean, onChange: (Any) -> Unit) {
  Column(Modifier.padding(vertical = 4.dp)) {
    Label(f, Modifier.padding(bottom = 6.dp))
    val short = f.choices.size <= 5 && f.choices.all { it.second.length <= 10 }
    if (short) {
      SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        f.choices.forEachIndexed { i, (key, label) ->
          SegmentedButton(selected = key == v, onClick = { onChange(key) }, enabled = enabled,
            shape = SegmentedButtonDefaults.itemShape(i, f.choices.size), icon = {}) { FitText(label) }
        }
      }
    } else {
      FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for ((key, label) in f.choices) {
          FilterChip(selected = key == v, onClick = { onChange(key) }, label = { Text(label) }, enabled = enabled)
        }
      }
    }
    FieldHint(f)
  }
}

/** A grey explanation line. Hidden when help lines are switched off (Features...). */
@Composable
fun Hint(text: String) {
  if (LocalShowHints.current) Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** A line that must always show (warnings, results), whatever the help-lines switch says. */
@Composable
fun Note(text: String, modifier: Modifier = Modifier) =
  Text(text, modifier = modifier, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

/** Pen names the engine knows (colour.PENS), with a swatch colour for the chip. */
private val PEN_COLOURS = listOf(
  "black" to 0xFF19191E, "grey" to 0xFF78787D, "brown" to 0xFF6E4628, "red" to 0xFFCD232D,
  "orange" to 0xFFEB7D1E, "yellow" to 0xFFF0C81E, "green" to 0xFF238741, "blue" to 0xFF2346AF,
  "cyan" to 0xFF009BCD, "magenta" to 0xFFCD238C, "purple" to 0xFF6E2D96, "pink" to 0xFFEB78A5,
)
private const val MAX_PENS = 4

/**
 * Colour pens as chips: tap colours in plotting order, tap a chosen one to take it out. No typing,
 * so no typos. "Type instead" still allows #rrggbb. The engine checks the list as always.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PensField(f: Field, v: String, enabled: Boolean, onChange: (Any) -> Unit) {
  var typing by remember { mutableStateOf(false) }
  val chosen = v.split(',', ';').map { it.trim().lowercase() }.filter { it.isNotEmpty() }
  val known = PEN_COLOURS.toMap()
  if (typing || chosen.any { it !in known }) {
    TextSetting(f, v, enabled, onChange)
    if (chosen.all { it in known }) TextButton(onClick = { typing = false }) { Text(tr("Pick colours instead")) }
    return
  }
  Column(Modifier.padding(vertical = 4.dp)) {
    Label(f)
    Text(if (chosen.isEmpty()) tr("One pen (no colour layers).")
      else tr("Plotting order:") + " " + chosen.mapIndexed { i, c -> "${i + 1}. ${tr(c)}" }.joinToString("  "),
      style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(vertical = 4.dp))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      for ((name, argb) in PEN_COLOURS) {
        val i = chosen.indexOf(name)
        InputChip(
          selected = i >= 0, enabled = enabled && (i >= 0 || chosen.size < MAX_PENS),
          onClick = { onChange((if (i >= 0) chosen - name else chosen + name).joinToString(",")) },
          label = { Text(if (i >= 0) "${i + 1}. ${tr(name)}" else tr(name)) },
          leadingIcon = { androidx.compose.foundation.layout.Spacer(Modifier.size(14.dp).background(Color(argb), CircleShape)) },
        )
      }
    }
    Row {
      if (chosen.isNotEmpty()) TextButton(onClick = { onChange("") }, enabled = enabled) { Text(tr("One pen")) }
      TextButton(onClick = { typing = true }, enabled = enabled) { Text(tr("Type instead")) }
    }
    FieldHint(f)
  }
}

/** Some settings only matter when another one is set (custom paper size, frame gap; the engine's
 *  show_if, e.g. the motor values only on a polargraph). */
fun visible(f: Field, value: (String) -> Any?): Boolean =
  f.showIf.all { (k, vs) -> value(k)?.toString() in vs } && when (f.key) {
    "custom_w", "custom_h" -> value("paper") == "Custom"
    "border_gap" -> value("border") != "off"
    "signature_size", "signature_font", "signature_at" -> value("signature")?.toString().orEmpty().isNotBlank()
    else -> true
  }
