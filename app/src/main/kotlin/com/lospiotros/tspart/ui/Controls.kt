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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.lospiotros.tspart.Field
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/** Shows one engine setting with the right control. `value` is the engine's or the user's. */
@Composable
fun FieldControl(f: Field, value: Any?, enabled: Boolean, onChange: (Any) -> Unit) {
  when (f.kind) {
    "int", "float" -> SliderField(f, (value as? Number)?.toDouble() ?: f.min ?: 0.0, enabled, onChange)
    "number" -> NumberField(f, (value as? Number)?.toDouble() ?: 0.0, enabled, onChange)
    "bool" -> SwitchField(f, value == true, enabled, onChange)
    "choice" -> ChoiceField(f, value?.toString(), enabled, onChange)
    "text" -> TextSetting(f, value?.toString() ?: "", enabled, onChange)
  }
}

/** Free text (the signature). Applied on Done or when the field is left, like typed numbers. */
@Composable
private fun TextSetting(f: Field, v: String, enabled: Boolean, onChange: (Any) -> Unit) {
  var text by remember(f.key, v) { mutableStateOf(v) }
  val apply = { if (text.trim() != v) onChange(text.trim()) }
  var focused by remember { mutableStateOf(false) }
  OutlinedTextField(
    value = text, enabled = enabled, singleLine = true,
    onValueChange = { text = it.take(40) },
    label = { Text(f.label) },
    supportingText = { Text(if (text.trim() != v) tr("Press Done to use it.") else f.help) },
    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
    keyboardActions = KeyboardActions(onDone = { apply() }),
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
private fun SliderField(f: Field, v: Double, enabled: Boolean, onChange: (Any) -> Unit) {
  val lo = f.min ?: 0.0
  val hi = f.max ?: 1.0
  val step = f.step ?: ((hi - lo) / 100)
  Column(Modifier.padding(vertical = 4.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      Text(f.label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
      Text(formatValue(f, v), style = MaterialTheme.typography.titleSmall.merge(Numbers))
    }
    Slider(
      value = v.toFloat().coerceIn(lo.toFloat(), hi.toFloat()),
      onValueChange = { x ->
        val snapped = lo + ((x - lo) / step).roundToInt() * step
        onChange(if (f.kind == "int") snapped.roundToInt() else (snapped * 1e6).roundToLong() / 1e6)
      },
      valueRange = lo.toFloat()..hi.toFloat(), enabled = enabled,
      modifier = Modifier.semantics { contentDescription = "${f.label}: ${formatValue(f, v)}" },
    )
    if (f.help.isNotEmpty()) Hint(f.help)
  }
}

@Composable
private fun NumberField(f: Field, v: Double, enabled: Boolean, onChange: (Any) -> Unit) {
  // Typed numbers are applied on Done or when the field is left, not on every key: typing 1500
  // must not pass through 1, 15 and 150. A number out of range is never applied.
  var text by remember(f.key, v) { mutableStateOf(trimNumber(v)) }
  val parsed = text.replace(',', '.').toDoubleOrNull()
  val bad = parsed == null || (f.min != null && parsed < f.min) || (f.max != null && parsed > f.max)
  val apply = { if (!bad && parsed != v) onChange(parsed!!) }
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
          else -> f.help
        })
      },
      keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
      keyboardActions = KeyboardActions(onDone = { apply() }),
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
      Text(f.label, style = MaterialTheme.typography.bodyLarge)
      if (f.help.isNotEmpty()) Hint(f.help)
    }
    Switch(checked = v, onCheckedChange = { onChange(it) }, enabled = enabled)
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChoiceField(f: Field, v: String?, enabled: Boolean, onChange: (Any) -> Unit) {
  Column(Modifier.padding(vertical = 4.dp)) {
    Text(f.label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(bottom = 6.dp))
    val short = f.choices.size <= 5 && f.choices.all { it.second.length <= 10 }
    if (short) {
      SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        f.choices.forEachIndexed { i, (key, label) ->
          SegmentedButton(selected = key == v, onClick = { onChange(key) }, enabled = enabled,
            shape = SegmentedButtonDefaults.itemShape(i, f.choices.size), icon = {}) { Text(label, maxLines = 1) }
        }
      }
    } else {
      FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for ((key, label) in f.choices) {
          FilterChip(selected = key == v, onClick = { onChange(key) }, label = { Text(label) }, enabled = enabled)
        }
      }
    }
    if (f.help.isNotEmpty()) Hint(f.help)
  }
}

@Composable
fun Hint(text: String) =
  Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

/** Some settings only matter when another one is set (custom paper size, frame gap; the engine's
 *  show_if, e.g. the motor values only on a polargraph). */
fun visible(f: Field, value: (String) -> Any?): Boolean =
  f.showIf.all { (k, vs) -> value(k)?.toString() in vs } && when (f.key) {
    "custom_w", "custom_h" -> value("paper") == "Custom"
    "border_gap" -> value("border") != "off"
    "signature_size", "signature_font", "signature_at" -> value("signature")?.toString().orEmpty().isNotBlank()
    else -> true
  }
