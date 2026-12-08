package com.lospiotros.tspart

import android.content.ClipData
import android.content.Intent
import android.graphics.BitmapFactory
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.horizontalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.roundToInt

class MainActivity : ComponentActivity() {
  private val vm: AppViewModel by viewModels()

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    setContent {
      MaterialTheme(colorScheme = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()) {
        Scaffold { inner -> AppScreen(vm, Modifier.padding(inner).padding(16.dp), ::share) }
      }
    }
    if (android.os.Build.VERSION.SDK_INT >= 33 &&
      checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
      requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 1)
    }
    val smoke = intent.getIntExtra("smoke", 0)
    if (smoke > 0 && savedInstanceState == null) vm.smoke(smoke, intent.getIntExtra("cancel_ms", 0).toLong())
  }

  private fun share(files: List<File>) {
    if (files.isEmpty()) return
    val uris = files.map { FileProvider.getUriForFile(this, "$packageName.files", it) }
    val send = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
      type = "*/*"
      putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
      clipData = ClipData.newRawUri(null, uris[0]).also { c -> uris.drop(1).forEach { c.addItem(ClipData.Item(it)) } }
      addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    startActivity(Intent.createChooser(send, "Send the drawing"))
  }
}

@Composable
private fun AppScreen(vm: AppViewModel, modifier: Modifier, share: (List<File>) -> Unit) {
  val scope = rememberCoroutineScope()
  val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
    if (uri != null) vm.open(uri)
  }
  Column(
    modifier.fillMaxSize().verticalScroll(rememberScrollState()),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Text("TSP Art", style = MaterialTheme.typography.headlineSmall)
    Button(
      onClick = { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
      enabled = vm.ready && !vm.busy,
    ) { Text(if (vm.picture == null) "Pick a photo" else "Pick another photo") }

    PictureView(vm.preview ?: vm.picture, vm.previewBusy)

    if (vm.picture != null) {
      Text("Dots: %,d".format(vm.stipples))
      Row(verticalAlignment = Alignment.CenterVertically) {
        Slider(
          value = vm.stipples.toFloat(), onValueChange = { vm.changeStipples((it / 1000).roundToInt() * 1000) },
          valueRange = 1000f..100000f, enabled = !vm.busy, modifier = Modifier.weight(1f),
        )
        TextButton(onClick = { vm.suggestDots() }, enabled = !vm.busy) { Text("Suggest") }
      }
      Text("Contrast (gamma): %.1f".format(vm.gamma))
      Slider(value = vm.gamma, onValueChange = { vm.changeGamma((it * 10).roundToInt() / 10f) },
        valueRange = 0.5f..5f, enabled = !vm.busy)
      Chips(vm.papers.map { it to it }, vm.paper, vm::changePaper, !vm.busy)
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Landscape")
        Switch(checked = vm.landscape, onCheckedChange = vm::changeLandscape, enabled = !vm.busy)
      }
      Chips(vm.styles, vm.style, vm::changeStyle, !vm.busy)

      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = { vm.generate() }, enabled = !vm.busy) { Text("Generate") }
        if (vm.busy) OutlinedButton(onClick = { vm.cancel() }) { Text("Cancel") }
      }
      if (vm.busy) LinearProgressIndicator(progress = { vm.progress }, modifier = Modifier.fillMaxWidth())
    }
    Text(vm.status)

    vm.info?.let { info ->
      val errors = info.optJSONArray("area_errors")
      Text(
        "Drawing ${info.optString("drawing_size_mm")} mm on ${info.optString("paper_mm")}\n" +
          "Line ${info.optDouble("line_length_m")} m, about ${info.optInt("estimated_plot_min")} min to plot\n" +
          "Longest jump ${info.optDouble("longest_jump_mm")} mm",
      )
      if (errors != null && errors.length() > 0) {
        Text("Outside the safe area: " + List(errors.length()) { errors.getString(it) }.joinToString(" "),
          color = MaterialTheme.colorScheme.error)
      }
      Button(onClick = { scope.launch { share(vm.export()) } }) { Text("Save and share") }
    }
  }
}

@Composable
private fun Chips(items: List<Pair<String, String>>, selected: String, onPick: (String) -> Unit, enabled: Boolean) {
  Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
    for ((key, label) in items) {
      FilterChip(selected = key == selected, onClick = { onPick(key) }, label = { Text(label) }, enabled = enabled)
    }
  }
}

@Composable
private fun PictureView(path: String?, busy: Boolean) {
  val file = path?.substringBefore('?')
  val bmp = remember(path) { file?.let { BitmapFactory.decodeFile(it)?.asImageBitmap() } }
  Box(Modifier.fillMaxWidth().aspectRatio(0.75f), contentAlignment = Alignment.Center) {
    if (bmp != null) {
      Image(bmp, contentDescription = "Picture or preview", contentScale = ContentScale.Fit,
        modifier = Modifier.fillMaxSize())
    } else {
      Text("No picture yet")
    }
    if (busy) CircularProgressIndicator()
  }
}
