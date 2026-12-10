package com.lospiotros.tspart.ui

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.lospiotros.tspart.AppViewModel
import com.lospiotros.tspart.data.Feature
import com.lospiotros.tspart.tr
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

// ---------------------------------------------------------------- steps

/** The four steps from photo to plot; each shows its own settings. */
internal enum class Step {
  Photo, Style, Paper, Draw;
  val title get() = when (this) { Photo -> tr("Photo"); Style -> tr("Style"); Paper -> tr("Paper"); Draw -> tr("Draw") }
  /** What the step is for (long press on its tab). */
  val help get() = when (this) {
    Photo -> tr("Pick and edit the photo.")
    Style -> tr("Choose how the line is drawn.")
    Paper -> tr("Paper size, margin, frame and signature.")
    Draw -> tr("Make the drawing and send it to the plotter.")
  }
}

/** The sheet's scroll position for each step, kept when the app closes. */
@Composable
internal fun stepScroll(vm: AppViewModel, step: Step): ScrollState {
  val sc = remember(step) { ScrollState(vm.ui.scrollOf(step.name)) }
  LaunchedEffect(sc) {
    snapshotFlow { sc.value }.collectLatest { delay(600); vm.ui.setScroll(step.name, it) }
  }
  return sc
}

/** Steps with a mark: ✓ done, ! needs a look (paper outside the safe area), • not yet. */
@Composable
internal fun StepBar(vm: AppViewModel, step: Step, visited: Set<String>, onPick: (Step) -> Unit) {
  val areaProblem = (vm.info?.optJSONArray("area_errors")?.length() ?: 0) > 0
  Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
    Step.entries.forEachIndexed { i, s ->
      val (mark, state) = when {
        s == Step.Paper && areaProblem -> "!" to tr("needs a look")
        s == Step.Draw -> if (vm.info != null) "✓" to tr("done") else "•" to tr("not yet")
        s == Step.Photo -> if (vm.picture != null) "✓" to tr("done") else "•" to tr("not yet")
        s.name in visited -> "✓" to tr("done")
        else -> "•" to tr("not yet")
      }
      Box(Modifier.weight(1f)) {
        WithHelp(s.help) {
          FilterChip(selected = s == step, onClick = { onPick(s) }, modifier = Modifier.fillMaxWidth()
            .semantics { stateDescription = state },
            label = { FitText("${i + 1} · ${s.title} $mark") })
        }
      }
    }
  }
}

/** One plain sentence: what to do here, and a button to the next step. */
@Composable
private fun NextStep(text: String, next: Step?, onNext: (Step) -> Unit) {
  Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = RoundedCornerShape(12.dp)) {
    Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
      Text(text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f).padding(vertical = 10.dp))
      if (next != null) TextButton(onClick = { onNext(next) }) {
        FitText(tr("Next:") + " " + next.title + if (LocalLayoutDirection.current == LayoutDirection.Rtl) " ←" else " →")
      }
    }
  }
}

@Composable
internal fun StepPanel(
  vm: AppViewModel, step: Step, onStep: (Step) -> Unit, pickPhoto: () -> Unit, onEdit: () -> Unit, onCutOut: () -> Unit,
  onWatch: () -> Unit, onSend: () -> Unit, onShareCard: () -> Unit, onGenerate: () -> Unit, onShareSvg: () -> Unit,
) {
  val enabled = !vm.busy
  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    when (step) {
      Step.Photo -> {
        NextStep(tr("Happy with the photo? Then choose a style."), Step.Style, onStep)
        SectionTitle(tr("Photo"))
        Text(vm.pictureName, style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
          WithHelp(tr("Pick another photo from your phone.")) {
            OutlinedButton(onClick = pickPhoto, enabled = enabled, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) { FitText(tr("New photo")) }
          }
          WithHelp(tr("Crop, turn, mirror, brighten, or remove the background.")) {
            OutlinedButton(onClick = onEdit, enabled = enabled, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) { FitText(tr("Edit photo")) }
          }
        }
        Hint(tr("Crop, turn, brighten or cut out the background in Edit photo."))
      }
      Step.Style -> {
        NextStep(tr("Tap a style. The picture above shows a quick preview."), Step.Paper, onStep)
        SectionTitle(tr("Style"))
        StylePicker(vm, if (vm.ui.shown(Feature.Cutout)) onCutOut else null)
        Fields(vm, "drawing", skip = "line_style") {
          if (vm.ui.shown(Feature.Suggest)) Row(verticalAlignment = Alignment.CenterVertically) {
            Spacer(Modifier.weight(1f))
            WithHelp(tr("Sets the dot count that suits this paper size and photo.")) {
              TextButton(onClick = { vm.withUndo(tr("Dot count suggested.")) { vm.suggestDots() } }, enabled = enabled) { Text(tr("Suggest for paper")) }
            }
          }
        }
      }
      Step.Paper -> {
        NextStep(tr("Check the paper size. Then go to Draw."), Step.Draw, onStep)
        SectionTitle(tr("Paper"))
        Fields(vm, "paper")
      }
      Step.Draw -> {
        val info = vm.info
        if (info == null) {
          NextStep(tr("Press Generate drawing below to turn the photo into one line."), null, onStep)
          if (!vm.busy) Text(tr("Takes about %d s on this phone.").format(maxOf(5, vm.ui.makeSeconds(vm.stipples) * maxOf(1, vm.pens.size))) + " " +
            vm.plotEstimate(vm.stipples) + ".", style = MaterialTheme.typography.bodyMedium)
        } else {
          NextStep(tr(if (vm.ui.shown(Feature.Cncjs)) "Share the G-code with your plotter, or send it straight to CNCjs." else "Share the G-code with your plotter."), null, onStep)
          ResultCard(vm, info, onSend, onWatch, onShareCard, onShareSvg)
        }
      }
    }
  }
}

@Composable
private fun Fields(vm: AppViewModel, group: String, skip: String = "", top: @Composable () -> Unit = {}) {
  var more by rememberSaveable(group) { mutableStateOf(false) }
  top()
  val inGroup = vm.fields.filter { it.group == group && it.key != skip }
  for (f in inGroup) {
    if (vm.ui.hiddenKey(f.key) || (f.advanced && !more) || !visible(f) { vm.value(it) }) continue
    val extra: ((Double) -> String?)? = if (f.key == "stipples") ({ d -> vm.plotEstimate(d.toInt()) }) else null
    FieldControl(f, vm.value(f.key), !vm.busy, extra) { vm.change(f.key, it) }
  }
  // a switched-off feature never changes the drawing silently: say what it still sets
  val hiddenInUse = inGroup.filter { vm.ui.hiddenKey(it.key) && vm.store.isChanged(it.key) && visible(it) { k -> vm.value(k) } }
  if (hiddenInUse.isNotEmpty()) {
    Surface(color = MaterialTheme.colorScheme.tertiaryContainer, shape = RoundedCornerShape(12.dp)) {
      Note(tr("Hidden in Features..., still in use:") + " " + hiddenInUse.joinToString("; ") { "${it.label} = ${vm.value(it.key)}" },
        Modifier.padding(10.dp))
    }
  }
  if (inGroup.any { it.advanced }) TextButton(onClick = { more = !more }, modifier = Modifier.fillMaxWidth()) {
    Text((if (more) tr("Fewer options") else tr("More options")) + if (more) " ▴" else " ▾")
  }
}
