package com.lospiotros.tspart.ui

import com.lospiotros.tspart.tr
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.lospiotros.tspart.AppViewModel

/** Saved drawing + paper settings. The plotter values are never part of a preset. */
@Composable
fun PresetsDialog(vm: AppViewModel, onClose: () -> Unit) {
  var name by rememberSaveable { mutableStateOf("") }
  AlertDialog(
    onDismissRequest = onClose,
    confirmButton = { TextButton(onClick = onClose) { Text(tr("Close")) } },
    title = { Text(tr("Presets")) },
    text = {
      Column {
        if (vm.presets.isEmpty()) Hint(tr("No presets yet. Save the current drawing settings under a name."))
        for (p in vm.presets.keys) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Text(p, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            TextButton(onClick = { vm.applyPreset(p); onClose() }) { Text(tr("Use")) }
            TextButton(onClick = { vm.deletePreset(p) }) { Text(tr("Delete")) }
          }
        }
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(name, { name = it.take(40) }, label = { Text(tr("Name")) }, singleLine = true,
          modifier = Modifier.fillMaxWidth())
        TextButton(onClick = { vm.savePreset(name); name = "" }, enabled = name.isNotBlank()) {
          Text(tr("Save current settings"))
        }
        TextButton(onClick = { vm.resetDrawing(); onClose() }) { Text(tr("Back to the default settings")) }
      }
    },
  )
}
