package com.lospiotros.tspart.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.unit.dp
import com.lospiotros.tspart.tr
import com.lospiotros.tspart.data.Feature
import com.lospiotros.tspart.data.UiPrefs

/**
 * Features...: switch parts of the app off so the screens stay simple. Only hides things;
 * the drawing, the G-code and the safe area never change.
 */
@Composable
fun FeaturesDialog(ui: UiPrefs, onClose: () -> Unit) {
  AlertDialog(
    onDismissRequest = onClose,
    title = { Text(tr("Features")) },
    text = {
      Column(Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Note(tr("Switch off what you do not use. This only hides it: your drawings, the G-code and the safe area stay the same, and a hidden setting keeps its value."))
        for (f in Feature.entries) {
          val on = ui.shown(f)
          Row(
            Modifier.fillMaxWidth().heightIn(min = 56.dp)
              .toggleable(value = on, role = Role.Switch) { ui.setShown(f, it) }
              .semantics { stateDescription = if (on) tr("Shown") else tr("Hidden") }
              .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(Modifier.weight(1f)) {
              Text(tr(f.title), style = MaterialTheme.typography.bodyLarge)
              Text(tr(f.help), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(checked = on, onCheckedChange = null)
          }
        }
      }
    },
    confirmButton = { TextButton(onClick = onClose) { Text(tr("Done")) } },
    dismissButton = { TextButton(onClick = { ui.showAll() }) { Text(tr("Show everything")) } },
  )
}

/** Three short pages the first time the app opens (and again from the menu). */
@Composable
fun TourDialog(onClose: () -> Unit) {
  var page by rememberSaveable { mutableIntStateOf(0) }
  val pages = listOf(
    tr("1 · Photo") to tr("Pick a photo. In Edit photo you can crop it, turn it, make it lighter or remove the background."),
    tr("2 · Style and 3 · Paper") to tr("Choose how the line is drawn, then the paper size. The picture above shows a quick preview after every change."),
    tr("4 · Draw") to tr("Press Generate drawing. When it is ready, share the G-code with your plotter. Hold any button to see what it does."),
  )
  val (title, body) = pages[page]
  AlertDialog(
    onDismissRequest = onClose,
    title = { Text(title) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(body, style = MaterialTheme.typography.bodyLarge)
        Text(tr("Page %d of %d").format(page + 1, pages.size), style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant)
      }
    },
    confirmButton = {
      TextButton(onClick = { if (page < pages.lastIndex) page++ else onClose() }) {
        Text(if (page < pages.lastIndex) tr("Next") else tr("Start"))
      }
    },
    dismissButton = { TextButton(onClick = onClose) { Text(tr("Skip")) } },
  )
}

/** Before a long Generate: how long it takes, with a way out. */
@Composable
fun LongJobDialog(text: String, onGo: () -> Unit, onCancel: () -> Unit) {
  AlertDialog(
    onDismissRequest = onCancel,
    title = { Text(tr("This takes a while")) },
    text = { Text(text) },
    confirmButton = { TextButton(onClick = onGo) { Text(tr("Generate drawing")) } },
    dismissButton = { TextButton(onClick = onCancel) { Text(tr("Cancel")) } },
  )
}
