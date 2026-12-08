package com.lospiotros.tspart.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.lospiotros.tspart.I18n
import com.lospiotros.tspart.tr

/** Pick the interface language. Each language is shown in its own name, so anyone finds theirs. */
@Composable
fun LanguageDialog(onPick: (String) -> Unit, onClose: () -> Unit) {
  AlertDialog(
    onDismissRequest = onClose,
    confirmButton = { TextButton(onClick = onClose) { Text(tr("Close")) } },
    title = { Text(tr("Language")) },
    text = {
      Column(Modifier.verticalScroll(rememberScrollState())) {
        val options = listOf("auto" to tr("Same as the phone")) + I18n.LANGUAGES.toList()
        for ((code, name) in options) {
          Row(
            Modifier.fillMaxWidth().clickable { onPick(code); onClose() }.padding(vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            RadioButton(selected = I18n.choice == code, onClick = { onPick(code); onClose() })
            Text(name, style = MaterialTheme.typography.bodyLarge)
          }
        }
      }
    },
  )
}
