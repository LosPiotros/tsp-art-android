package com.lospiotros.tspart.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.lospiotros.tspart.BuildConfig
import com.lospiotros.tspart.tr

private val NOTICES = listOf(
  "Python 3.10" to "Python Software Foundation License",
  "Chaquopy 17.2.0" to "MIT",
  "NumPy 1.23.3 (with OpenBLAS, LAPACK)" to "BSD 3-Clause",
  "SciPy 1.8.1" to "BSD 3-Clause",
  "OpenCV 4.5.1" to "Apache 2.0",
  "Pillow 11.0.0" to "MIT-CMU (HPND)",
  "Kotlin, AndroidX, Jetpack Compose, Material 3" to "Apache 2.0",
  "Hershey fonts (signature)" to "Hershey font licence. The Hershey Fonts were originally created by " +
    "Dr. A. V. Hershey while working at the U. S. National Bureau of Standards. The format of the Font " +
    "data was originally created by James Hurt, Cognition, Inc., 900 Technology Park Drive, Billerica, MA 01821",
)

@Composable
fun AboutDialog(onClose: () -> Unit) {
  AlertDialog(
    onDismissRequest = onClose,
    confirmButton = { TextButton(onClick = onClose) { Text(tr("Close")) } },
    title = { Text("TSP Unbroken ${BuildConfig.VERSION_NAME}") },
    text = {
      Column(Modifier.verticalScroll(rememberScrollState())) {
        Text(tr("One photo, one continuous line, for your pen plotter."), style = MaterialTheme.typography.bodyMedium)
        Text(tr("Drawing engine:") + " " + BuildConfig.ENGINE_COMMIT.take(7), style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(12.dp))
        Text(tr("Privacy"), style = MaterialTheme.typography.titleSmall)
        Text(tr("Nothing leaves your phone unless you send it: no account, no ads, no tracking. The app only goes online to reach your own plotter (CNCjs) when you use Send to plotter or Follow the plotter. Photos, drawings and settings stay in the app."),
          style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(12.dp))
        Text(tr("Open-source software"), style = MaterialTheme.typography.titleSmall)
        for ((name, licence) in NOTICES) {
          Text("$name — $licence", style = MaterialTheme.typography.bodySmall)
        }
      }
    },
  )
}
