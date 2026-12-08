package com.lospiotros.tspart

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
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.lospiotros.tspart.ui.Numbers
import com.lospiotros.tspart.ui.TspTheme
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

class MainActivity : ComponentActivity() {
  private val vm: AppViewModel by viewModels()

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    setContent { TspTheme { AppScreen(vm, ::share) } }
    if (android.os.Build.VERSION.SDK_INT >= 33 &&
      checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
      requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 1)
    }
    val smoke = intent.getIntExtra("smoke", 0)
    if (smoke > 0 && savedInstanceState == null) vm.smoke(smoke, intent.getIntExtra("cancel_ms", 0).toLong())
  }

  /** Send the one G-code file to another app (Drive, mail, a file manager, the plotter's PC...). */
  private fun share(file: File?) {
    if (file == null) return
    val uri = FileProvider.getUriForFile(this, "$packageName.files", file)
    val send = Intent(Intent.ACTION_SEND).apply {
      type = "text/plain"
      putExtra(Intent.EXTRA_STREAM, uri)
      putExtra(Intent.EXTRA_TITLE, file.name)
      addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    startActivity(Intent.createChooser(send, "Send ${file.name}"))
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AppScreen(vm: AppViewModel, share: (File?) -> Unit) {
  val scope = rememberCoroutineScope()
  val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
    if (uri != null) vm.open(uri)
  }
  val pickPhoto = { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }

  Scaffold(
    topBar = {
      CenterAlignedTopAppBar(
        title = { Text("TSP Unbroken", style = MaterialTheme.typography.titleLarge) },
        actions = {
          if (vm.picture != null) TextButton(onClick = pickPhoto, enabled = !vm.busy) { Text("New photo") }
        },
      )
    },
    bottomBar = { if (vm.picture != null) ActionBar(vm) { scope.launch { share(vm.export().firstOrNull()) } } },
  ) { inner ->
    if (vm.picture == null) {
      EmptyState(Modifier.padding(inner), vm.ready, vm.status, pickPhoto)
    } else {
      Column(
        Modifier.padding(inner).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
      ) {
        Sheet(vm)
        vm.info?.let { ResultCard(it) }
        SettingsCard(vm)
        Spacer(Modifier.height(8.dp))
      }
    }
  }
}

// ---------------------------------------------------------------- empty state

@Composable
private fun EmptyState(modifier: Modifier, ready: Boolean, status: String, pick: () -> Unit) {
  Column(
    modifier.fillMaxSize().padding(28.dp),
    verticalArrangement = Arrangement.Center,
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Surface(shape = RoundedCornerShape(20.dp), color = Color.White, shadowElevation = 6.dp,
      modifier = Modifier.size(220.dp)) { Squiggle(Modifier.padding(22.dp)) }
    Spacer(Modifier.height(32.dp))
    Text("One photo.\nOne continuous line.", style = MaterialTheme.typography.headlineMedium,
      textAlign = TextAlign.Center)
    Spacer(Modifier.height(12.dp))
    Text(
      "Pick a picture and TSP Unbroken turns it into a single unbroken line your pen plotter can draw.",
      style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(Modifier.height(28.dp))
    Button(onClick = pick, enabled = ready, modifier = Modifier.fillMaxWidth().height(52.dp)) {
      Text(if (ready) "Choose a photo" else "Getting ready...")
    }
    if (!ready) {
      Spacer(Modifier.height(12.dp))
      Text(status, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
  }
}

/** The app's mark: a wobbly spiral, drawn in ink on its white card. */
@Composable
private fun Squiggle(modifier: Modifier) {
  val ink = Color(0xFF1F2A44)
  Canvas(modifier.fillMaxSize()) {
    val c = Offset(size.width / 2, size.height / 2)
    val p = Path()
    var a = 0.0
    p.moveTo(c.x, c.y)
    while (a < 26 * Math.PI) {
      val r = (size.minDimension / 2) * (a / (26 * Math.PI)) * (1 + 0.08 * sin(a * 7))
      p.lineTo(c.x + (r * cos(a)).toFloat(), c.y + (r * sin(a)).toFloat())
      a += 0.09
    }
    drawPath(p, ink, style = Stroke(width = 2.2f, cap = StrokeCap.Round, join = StrokeJoin.Round))
  }
}

// ---------------------------------------------------------------- the sheet of paper

@Composable
private fun Sheet(vm: AppViewModel) {
  var showPhoto by rememberSaveable { mutableStateOf(false) }
  val path = if (showPhoto || vm.preview == null) vm.picture else vm.preview
  Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
    Crossfade(targetState = path, label = "sheet") { p ->
      val bmp = remember(p) { p?.substringBefore('?')?.let { BitmapFactory.decodeFile(it)?.asImageBitmap() } }
      val ratio = bmp?.let { it.width.toFloat() / it.height } ?: 0.707f
      Box(
        Modifier.fillMaxWidth(0.92f).aspectRatio(ratio)
          .shadow(10.dp, RoundedCornerShape(6.dp)).clip(RoundedCornerShape(6.dp)).background(Color.White),
        contentAlignment = Alignment.Center,
      ) {
        if (bmp != null) Image(bmp, "Your drawing", contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
        if (vm.previewBusy && !showPhoto) {
          CircularProgressIndicator(Modifier.align(Alignment.TopEnd).padding(12.dp).size(22.dp), strokeWidth = 2.dp)
        }
      }
    }
    Spacer(Modifier.height(12.dp))
    SingleChoiceSegmentedButtonRow {
      val labels = listOf(if (vm.info != null) "Drawing" else "Preview", "Photo")
      labels.forEachIndexed { i, label ->
        SegmentedButton(
          selected = (i == 1) == showPhoto, onClick = { showPhoto = i == 1 },
          shape = SegmentedButtonDefaults.itemShape(i, labels.size), icon = {},
        ) { Text(label) }
      }
    }
  }
}

// ---------------------------------------------------------------- results

@Composable
private fun ResultCard(info: org.json.JSONObject) {
  val errors = info.optJSONArray("area_errors")
  Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
    Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
      Text("Ready to plot", style = MaterialTheme.typography.titleLarge)
      Row(Modifier.fillMaxWidth()) {
        Stat("Plot time", "≈ ${info.optInt("estimated_plot_min")} min", Modifier.weight(1f))
        Stat("Line", "${info.optDouble("line_length_m")} m", Modifier.weight(1f))
      }
      Row(Modifier.fillMaxWidth()) {
        Stat("Size", "${info.optString("drawing_size_mm")} mm", Modifier.weight(1f))
        Stat("Longest jump", "${info.optDouble("longest_jump_mm")} mm", Modifier.weight(1f))
      }
      if (errors != null && errors.length() > 0) {
        Surface(color = MaterialTheme.colorScheme.errorContainer, shape = RoundedCornerShape(12.dp)) {
          Text(
            "Outside the plotter's safe area, so no G-code can be saved. " +
              List(errors.length()) { errors.getString(it) }.joinToString(" "),
            Modifier.padding(12.dp), color = MaterialTheme.colorScheme.onErrorContainer,
            style = MaterialTheme.typography.bodyMedium,
          )
        }
      }
    }
  }
}

@Composable
private fun Stat(label: String, value: String, modifier: Modifier) {
  Column(modifier) {
    Text(label, style = MaterialTheme.typography.labelMedium,
      color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f))
    Text(value, style = MaterialTheme.typography.titleMedium.merge(Numbers))
  }
}

// ---------------------------------------------------------------- settings

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SettingsCard(vm: AppViewModel) {
  val enabled = !vm.busy
  Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    elevation = CardDefaults.cardElevation(1.dp)) {
    Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
      Section("Detail") {
        Row(verticalAlignment = Alignment.Bottom) {
          Text("%,d".format(vm.stipples), style = MaterialTheme.typography.headlineSmall.merge(Numbers))
          Text("  dots", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(bottom = 3.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant)
          Spacer(Modifier.weight(1f))
          TextButton(onClick = { vm.suggestDots() }, enabled = enabled) { Text("Suggest for paper") }
        }
        Slider(value = vm.stipples.toFloat(), onValueChange = { vm.changeStipples((it / 1000).roundToInt() * 1000) },
          valueRange = 1000f..100000f, enabled = enabled)
        Hint("More dots: finer drawing, longer plot.")
      }
      Section("Contrast") {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Slider(value = vm.gamma, onValueChange = { vm.changeGamma((it * 10).roundToInt() / 10f) },
            valueRange = 0.5f..5f, enabled = enabled, modifier = Modifier.weight(1f))
          Spacer(Modifier.width(12.dp))
          Text("%.1f".format(vm.gamma), style = MaterialTheme.typography.titleMedium.merge(Numbers))
        }
        Hint("Higher keeps light areas lighter.")
      }
      Section("Paper") {
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
          vm.papers.forEachIndexed { i, p ->
            SegmentedButton(selected = p == vm.paper, onClick = { vm.changePaper(p) }, enabled = enabled,
              shape = SegmentedButtonDefaults.itemShape(i, vm.papers.size), icon = {}) { Text(p) }
          }
        }
        Spacer(Modifier.height(8.dp))
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
          listOf("Portrait" to false, "Landscape" to true).forEachIndexed { i, (label, value) ->
            SegmentedButton(selected = vm.landscape == value, onClick = { vm.changeLandscape(value) },
              enabled = enabled, shape = SegmentedButtonDefaults.itemShape(i, 2), icon = {}) { Text(label) }
          }
        }
      }
      Section("Line style") {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          for ((key, label) in vm.styles) {
            FilterChip(selected = key == vm.style, onClick = { vm.changeStyle(key) }, label = { Text(label) },
              enabled = enabled)
          }
        }
      }
    }
  }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
  Column(Modifier.padding(vertical = 8.dp)) {
    Text(title.uppercase(), style = MaterialTheme.typography.labelMedium,
      color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(bottom = 6.dp))
    content()
  }
}

@Composable
private fun Hint(text: String) =
  Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

// ---------------------------------------------------------------- bottom action bar

@Composable
private fun ActionBar(vm: AppViewModel, onShare: () -> Unit) {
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
        Text(vm.status, style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
        Spacer(Modifier.height(10.dp))
      }
      Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        when {
          vm.busy -> OutlinedButton(onClick = { vm.cancel() }, modifier = Modifier.weight(1f).height(52.dp)) {
            Text("Cancel")
          }
          vm.info != null -> {
            OutlinedButton(onClick = { vm.generate() }, modifier = Modifier.weight(1f).height(52.dp)) { Text("Redraw") }
            Button(onClick = onShare, modifier = Modifier.weight(1.4f).height(52.dp),
              enabled = (vm.info?.optJSONArray("area_errors")?.length() ?: 0) == 0) { Text("Share G-code") }
          }
          else -> Button(onClick = { vm.generate() }, modifier = Modifier.weight(1f).height(52.dp)) {
            Text("Generate drawing")
          }
        }
      }
    }
  }
}
