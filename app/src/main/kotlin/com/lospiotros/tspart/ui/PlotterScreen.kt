package com.lospiotros.tspart.ui

import com.lospiotros.tspart.tr
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.material3.OutlinedTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.lospiotros.tspart.AppViewModel
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.remember
import org.json.JSONArray
import kotlin.math.max
import kotlin.math.min
import com.lospiotros.tspart.data.Feature

/** "My plotter": the machine values the safety check uses, with a to-scale sketch of the board. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlotterScreen(vm: AppViewModel, onClose: () -> Unit) {
  BackHandler(onBack = onClose)
  val snack = remember { SnackbarHostState() }
  UndoSnackbar(vm, snack)
  val fields = vm.fields.filter { it.group == "plotter" }
  // re-check whenever a value changes (overrides is part of settings())
  LaunchedEffect(vm.settings().toString()) { vm.refreshBoard() }
  LaunchedEffect(Unit) { vm.loadProfiles() }
  Scaffold(snackbarHost = { SnackbarHost(snack) }, topBar = {
    CenterAlignedTopAppBar(
      title = { Text(tr("My plotter"), style = MaterialTheme.typography.titleLarge) },
      navigationIcon = { TextButton(onClick = onClose) { Text(tr("Done")) } },
    )
  }) { inner ->
    Column(
      Modifier.padding(inner).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      Text(
        tr("These numbers describe your pen plotter. The app never saves G-code that leaves the safe area, so set them to match your machine."),
        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      if (vm.profiles.isNotEmpty() && vm.ui.shown(Feature.Profiles)) ProfileCard(vm)
      vm.board?.let { BoardSketch(it) }
      if (vm.settingsProblems.isNotEmpty()) {
        Surface(color = MaterialTheme.colorScheme.errorContainer, shape = RoundedCornerShape(12.dp)) {
          Text(vm.settingsProblems.joinToString("\n"), Modifier.padding(12.dp),
            color = MaterialTheme.colorScheme.onErrorContainer)
        }
      }
      Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Column(Modifier.padding(16.dp)) {
          for (f in fields.filter { f -> visible(f) { vm.value(it) } }) {
            FieldControl(f, vm.value(f.key), enabled = !vm.busy) { vm.change(f.key, it, redraw = false) }
          }
        }
      }
      if (vm.ui.shown(Feature.Cncjs)) LinkCard(vm)
      OutlinedButton(onClick = { vm.withUndo(tr("Plotter values reset.")) { vm.reset(fields.map { it.key }) } },
        modifier = Modifier.fillMaxWidth()) {
        Text(tr("Reset plotter values to the defaults"))
      }
      Spacer(Modifier.height(24.dp))
    }
  }
}

@Composable
private fun BoardSketch(b: org.json.JSONObject) {
  val area = b.getJSONArray("area").toDoubles()
  val paper = b.getJSONArray("paper").toDoubles()
  val home = b.getJSONArray("home").toDoubles()
  val flatbed = b.optString("machine") == "xy"
  val m28 = if (flatbed) area[2] else b.getDouble("m28")
  val tension = b.getDouble("tension_y")
  val inside = paper[0] >= area[0] && paper[2] <= area[2] && paper[1] >= area[1] && paper[3] <= area[3]
  val ink = MaterialTheme.colorScheme.primary
  val warn = MaterialTheme.colorScheme.error
  val faint = MaterialTheme.colorScheme.outline
  val ok = Color(0xFF2E7D5B)
  // everything that must be visible, in machine mm
  val minX = min(0.0, paper[0]) - 20; val maxX = max(m28, paper[2]) + 20
  val minY = if (flatbed) min(0.0, paper[1]) - 20 else -30.0; val maxY = max(area[3], paper[3]) + 20
  Column {
    Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceContainerLow,
      modifier = Modifier.fillMaxWidth().aspectRatio(((maxX - minX) / (maxY - minY)).toFloat().coerceIn(0.6f, 2f))
        .semantics { contentDescription = if (inside) tr("Paper inside the safe area") else tr("Paper outside the safe area") }) {
      Canvas(Modifier.fillMaxSize().padding(8.dp)) {
        val k = min(size.width / (maxX - minX), size.height / (maxY - minY)).toFloat()
        fun p(x: Double, y: Double) = Offset(((x - minX) * k).toFloat(), ((y - minY) * k).toFloat())
        fun r(a: List<Double>) = p(a[0], a[1]) to Size(((a[2] - a[0]) * k).toFloat(), ((a[3] - a[1]) * k).toFloat())
        // safe area
        r(area).let { (o, s) -> drawRect(ok.copy(alpha = 0.08f), o, s); drawRect(ok, o, s, style = Stroke(2f)) }
        // steep-belt line (polargraph only)
        if (!flatbed) drawLine(faint, p(area[0], tension), p(area[2], tension), 1.5f,
          pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)))
        // paper
        r(paper).let { (o, s) ->
          drawRect(Color.White, o, s)
          drawRect(if (inside) ink else warn, o, s, style = Stroke(3f))
        }
        // belts from the motors to home, motors, home
        if (!flatbed) {
          drawLine(faint, p(0.0, 0.0), p(home[0], home[1]), 1.5f)
          drawLine(faint, p(m28, 0.0), p(home[0], home[1]), 1.5f)
          drawCircle(ink, 9f, p(0.0, 0.0)); drawCircle(ink, 9f, p(m28, 0.0))
        }
        drawCircle(warn, 6f, p(home[0], home[1]))
      }
    }
    Spacer(Modifier.height(8.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
      Legend(ok, "Safe area"); Legend(if (inside) ink else warn, tr("Paper")); Legend(warn, "Home")
    }
    if (!inside) {
      Text(tr("The paper is partly outside the safe area: drawings there will be refused."),
        color = warn, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp))
    }
  }
}

@Composable
private fun Legend(c: Color, label: String) = Row(verticalAlignment = Alignment.CenterVertically) {
  Spacer(Modifier.size(10.dp).background(c, CircleShape))
  Text("  " + tr(label), style = MaterialTheme.typography.labelMedium)
}

/** Start from a kind of plotter: fills in its values and moves the paper into its safe area. */
@Composable
private fun ProfileCard(vm: AppViewModel) {
  Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
      SectionTitle("Start from a plotter type")
      for ((key, name, description) in vm.profiles) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Column(Modifier.weight(1f)) {
            Text(tr(name), style = MaterialTheme.typography.bodyLarge)
            Hint(tr(description))
          }
          WithHelp(tr("Fills in this plotter's values and moves the paper into its safe area. Undo takes it back.")) {
            TextButton(onClick = { vm.withUndo(tr("Plotter type used:") + " " + tr(name)) { vm.applyProfile(key) } }, enabled = !vm.busy) { Text(tr("Use")) }
          }
        }
      }
    }
  }
}

private fun JSONArray.toDoubles() = List(length()) { getDouble(it) }

/** Where to send drawings: CNCjs on the plotter's Pi. Typed in by the user, kept on the phone. */
@Composable
private fun LinkCard(vm: AppViewModel) {
  // keyed on the saved values, so a setup scanned from a QR code shows at once
  var url by rememberSaveable(vm.link.url) { mutableStateOf(vm.link.url) }
  // the secret is never put in the saved screen state (Android may write that to disk)
  var secret by remember(vm.link.secret) { mutableStateOf(vm.link.secret) }
  Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      SectionTitle("Send to plotter (CNCjs)")
      Hint(tr("Optional. With these, a finished drawing can be loaded straight into CNCjs on the plotter's computer. You still press Start in CNCjs."))
      Hint(tr("Use it on your own network: an http:// address is not encrypted."))
      OutlinedTextField(url, { url = it }, label = { Text(tr("CNCjs address")) }, singleLine = true,
        placeholder = { Text("http://polargraph:8000") },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri), modifier = Modifier.fillMaxWidth())
      OutlinedTextField(secret, { secret = it }, label = { Text(tr("CNCjs secret")) }, singleLine = true,
        supportingText = { Text(tr("The \"secret\" line in ~/.cncrc on the plotter's computer.")) },
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), modifier = Modifier.fillMaxWidth())
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = { vm.link.set(url, secret); vm.checkPlotter() },
          enabled = !vm.link.busy && url.isNotBlank() && secret.isNotBlank()) { Text(tr("Save and check")) }
        TextButton(onClick = { url = ""; secret = ""; vm.link.set("", "") }) { Text(tr("Forget")) }
      }
      TextButton(onClick = { vm.findPlotters() }, enabled = !vm.findingPlotters) {
        Text(if (vm.findingPlotters) tr("Searching...") else tr("Find CNCjs on my network"))
      }
      for (found in vm.foundPlotters) {
        TextButton(onClick = { url = found }) { Text(tr("Use") + " " + found) }
      }
      Hint(tr("Or scan a QR code with the phone's camera: make one on the plotter's computer from tspart://cncjs?url=ADDRESS&secret=SECRET."))
      if (vm.link.status.isNotEmpty()) Text(vm.link.status, style = MaterialTheme.typography.bodyMedium)
    }
  }
}
