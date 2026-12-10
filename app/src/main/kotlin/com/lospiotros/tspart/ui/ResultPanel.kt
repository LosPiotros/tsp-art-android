package com.lospiotros.tspart.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lospiotros.tspart.AppViewModel
import com.lospiotros.tspart.data.Feature
import com.lospiotros.tspart.tr
import kotlin.math.roundToInt
import org.json.JSONObject

// ---------------------------------------------------------------- results

/**
 * The finished drawing: the two numbers that matter, the rest behind Details, the plotter button
 * and every other action in one "More" menu (hold an item to see what it does).
 */
@Composable
internal fun ResultCard(vm: AppViewModel, info: JSONObject, onSend: () -> Unit, onWatch: () -> Unit, onShareCard: () -> Unit, onShareSvg: () -> Unit) {
  val errors = info.optJSONArray("area_errors")
  val ok = errors == null || errors.length() == 0
  val colour = info.optString("pens").isNotEmpty()
  var details by rememberSaveable { mutableStateOf(false) }
  var actions by remember { mutableStateOf(false) }
  Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
    Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
      Text(tr("Ready to plot"), style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
      Row(Modifier.fillMaxWidth()) {
        Stat("Plot time", "≈ ${info.optInt("estimated_plot_min")} min", Modifier.weight(1f))
        Stat("Line", "${info.optDouble("line_length_m")} m", Modifier.weight(1f))
      }
      if (details) {
        Row(Modifier.fillMaxWidth()) {
          Stat("Size", "${info.optString("drawing_size_mm")} mm", Modifier.weight(1f))
          Stat("Longest jump", "${info.optDouble("longest_jump_mm")} mm", Modifier.weight(1f))
        }
        Row(Modifier.fillMaxWidth()) {
          Stat("Dots", "%,d".format(info.optInt("stipples")), Modifier.weight(1f))
          Stat("Long jumps", "${info.optInt("long_jumps")} (${info.optDouble("long_jumps_m")} m)", Modifier.weight(1f))
        }
        Row(Modifier.fillMaxWidth()) {
          Stat("Starts at", info.optString("start_point"), Modifier.weight(1f))
          Stat("Ends at", info.optString("end_point"), Modifier.weight(1f))
        }
      }
      TextButton(onClick = { details = !details }) { Text((if (details) tr("Fewer details") else tr("Details")) + if (details) " ▴" else " ▾") }
      if (colour) {
        Text(tr("Colour layers, one G-code file per pen, in this order: %s. Plot them one after another on the same paper and change the pen between files. Time and line are for all pens.").format(info.optString("pens")),
          style = MaterialTheme.typography.bodyMedium)
      }
      // CNCjs takes one file: with colour pens the button is there but greyed, with the reason
      if (vm.ui.shown(Feature.Cncjs) && vm.link.isSet && ok) {
        WithHelp(tr("Loads the drawing into CNCjs on the plotter's computer. It does not start: you press Start there.")) {
          Button(onClick = onSend, enabled = !colour && !vm.link.busy && !vm.busy, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
            FitText(tr("Send to plotter"))
          }
        }
        if (colour) Note(tr("Colour layers: share the files and load them into CNCjs one pen at a time."))
      }
      Box {
        OutlinedButton(onClick = { actions = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
          FitText(tr("More actions") + " ▾")
        }
        DropdownMenu(expanded = actions, onDismissRequest = { actions = false }) {
          @Composable fun Item(label: String, help: String, onClick: () -> Unit) = WithHelp(tr(help)) {
            DropdownMenuItem(text = { Text(tr(label)) }, onClick = { actions = false; onClick() })
          }
          if (!colour && vm.ui.shown(Feature.Watch)) Item("Watch it plot", "See the pen draw the line, faster than the real plotter, with the time it takes.", onWatch)
          if (vm.ui.shown(Feature.SharePicture)) Item("Share picture", "A picture of the drawing beside the photo, with the plot time, to show others.", onShareCard)
          if (vm.ui.shown(Feature.Svg)) Item("Share SVG (for other plotter software)", "The line as an SVG file, for Inkscape, AxiDraw and other plotter software.", onShareSvg)
          val n = (vm.jumps?.size ?: 0) / 4
          if (n > 0) WithHelp(tr("Long straight moves the pen draws across the drawing, marked in red. Only the preview changes, not the G-code.")) {
            DropdownMenuItem(text = { Text(tr("Show long jumps in red") + " ($n)") },
              trailingIcon = { Checkbox(checked = vm.ui.showJumps, onCheckedChange = null) },
              onClick = { vm.ui.useShowJumps(!vm.ui.showJumps) })
          }
        }
      }
      if (!ok) {
        Surface(color = MaterialTheme.colorScheme.errorContainer, shape = RoundedCornerShape(12.dp)) {
          Text(
            tr("Outside the plotter's safe area, so no G-code can be saved.") + " " +
              errors?.let { e -> List(e.length()) { e.getString(it) } }.orEmpty().joinToString(" "),
            Modifier.padding(12.dp), color = MaterialTheme.colorScheme.onErrorContainer,
            style = MaterialTheme.typography.bodyMedium,
          )
        }
      }
    }
  }
}

/** Unicode left-to-right isolate: keeps "≈ 32 min" in order inside Arabic text. */
private val LTR_START = Char(0x2066).toString()
private val LTR_END = Char(0x2069).toString()

@Composable
private fun Stat(label: String, value: String, modifier: Modifier) {
  Column(modifier.semantics(mergeDescendants = true) {}) {
    Text(tr(label), style = MaterialTheme.typography.labelMedium,
      color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f))
    // numbers and units stay left to right, also in Arabic
    Text(LTR_START + value + LTR_END, style = MaterialTheme.typography.titleMedium.merge(Numbers))
  }
}

// ---------------------------------------------------------------- bottom action bar

@Composable
internal fun ActionBar(vm: AppViewModel, onGenerate: () -> Unit, onShare: () -> Unit) {
  Surface(tonalElevation = 3.dp, shadowElevation = 8.dp) {
    Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp)) {
      AnimatedVisibility(vm.busy) {
        Column {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Text(vm.status, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f), maxLines = 1)
            Text("${(vm.progress * 100).roundToInt()}%", style = MaterialTheme.typography.labelLarge.merge(Numbers))
          }
          Spacer(Modifier.height(6.dp))
          LinearProgressIndicator(progress = { vm.progress }, modifier = Modifier.fillMaxWidth())
          Spacer(Modifier.height(12.dp))
        }
      }
      if (!vm.busy && vm.status.isNotBlank()) {
        var whole by remember(vm.status) { mutableStateOf(false) }
        Text(vm.status, style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = if (whole) Int.MAX_VALUE else 2,
          overflow = TextOverflow.Ellipsis, modifier = Modifier.clickable { whole = !whole })
        Spacer(Modifier.height(10.dp))
      }
      Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        when {
          vm.busy -> OutlinedButton(onClick = { vm.cancel() }, modifier = Modifier.weight(1f).height(52.dp)) {
            FitText(tr("Cancel"))
          }
          vm.info != null -> {
            Box(Modifier.weight(1f)) {
              WithHelp(tr("Make the drawing again, for example after changing a setting.")) {
                OutlinedButton(onClick = onGenerate, modifier = Modifier.fillMaxWidth().height(52.dp)) { FitText(tr("Generate again")) }
              }
            }
            Box(Modifier.weight(1.4f)) {
              WithHelp(tr("Send the G-code file to another app: files, e-mail, or the plotter's software.")) {
                Button(onClick = onShare, modifier = Modifier.fillMaxWidth().height(52.dp),
                  enabled = (vm.info?.optJSONArray("area_errors")?.length() ?: 0) == 0) { FitText(tr("Share G-code")) }
              }
            }
          }
          else -> Box(Modifier.weight(1f)) {
            WithHelp(tr("Turn the photo into one continuous line. This takes a minute or so.")) {
              Button(onClick = onGenerate, modifier = Modifier.fillMaxWidth().height(52.dp)) { FitText(tr("Generate drawing")) }
            }
          }
        }
      }
    }
  }
}

/** The screens of the app (the main screen holds everything else). */
