package com.lospiotros.tspart

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.material3.AlertDialog
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.material3.IconButton
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenu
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.compose.foundation.clickable
import androidx.compose.ui.text.style.TextOverflow
import org.json.JSONObject
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import com.lospiotros.tspart.ui.AboutDialog
import com.lospiotros.tspart.ui.LanguageDialog
import com.lospiotros.tspart.ui.EditScreen
import com.lospiotros.tspart.ui.FieldControl
import com.lospiotros.tspart.ui.Hint
import com.lospiotros.tspart.ui.Numbers
import com.lospiotros.tspart.ui.PlotterScreen
import com.lospiotros.tspart.ui.PresetsDialog
import com.lospiotros.tspart.ui.SectionTitle
import com.lospiotros.tspart.ui.SimScreen
import com.lospiotros.tspart.ui.ZoomState
import com.lospiotros.tspart.ui.rememberBitmap
import com.lospiotros.tspart.ui.zoomGestures
import com.lospiotros.tspart.ui.zoomed
import com.lospiotros.tspart.ui.visible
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
    CrashLog.install(applicationContext)
    enableEdgeToEdge()
    I18n.init(this)
    setContent {
      // Arabic reads right to left, also when the phone itself is set to another language
      CompositionLocalProvider(LocalLayoutDirection provides if (I18n.rtl) LayoutDirection.Rtl else LayoutDirection.Ltr) {
        TspTheme { AppScreen(vm, ::share, ::shareText) }
      }
    }
    if (android.os.Build.VERSION.SDK_INT >= 33 &&
      checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
      requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 1)
    }
    if (savedInstanceState == null) DebugTools.onStart(vm, intent)
  }

  override fun onStop() { super.onStop(); vm.autosave() }

  private fun shareText(text: String) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
      .putExtra(Intent.EXTRA_SUBJECT, tr("TSP Unbroken error report"))
    startActivity(Intent.createChooser(send, tr("Share report")))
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
    startActivity(Intent.createChooser(send, tr("Send") + " " + file.name))
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AppScreen(vm: AppViewModel, share: (File?) -> Unit, shareText: (String) -> Unit) {
  val scope = rememberCoroutineScope()
  val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
    if (uri != null) vm.open(uri)
  }
  val pickPhoto = { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
  var screen by rememberSaveable { mutableStateOf(Screen.Main) }
  var menu by remember { mutableStateOf(false) }
  var presetsOpen by rememberSaveable { mutableStateOf(false) }
  var aboutOpen by rememberSaveable { mutableStateOf(false) }
  var sendAsk by remember { mutableStateOf(false) }
  if (sendAsk) AlertDialog(
    onDismissRequest = { sendAsk = false },
    title = { Text(tr("Send to plotter?")) },
    text = { Text(tr("The drawing is loaded into CNCjs, only if the plotter is idle. It does not start: check the pen and paper, then press Start in CNCjs.")) },
    confirmButton = { TextButton(onClick = { sendAsk = false; vm.sendToPlotter() }) { Text(tr("Send")) } },
    dismissButton = { TextButton(onClick = { sendAsk = false }) { Text(tr("Cancel")) } },
  )
  if (aboutOpen) AboutDialog { aboutOpen = false }
  var languageOpen by rememberSaveable { mutableStateOf(false) }
  if (languageOpen) LanguageDialog(vm::setLanguage) { languageOpen = false }
  val saveDoc = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
    if (uri != null) vm.saveProject(uri)
  }
  val openDoc = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
    if (uri != null) vm.openProject(uri)
  }
  if (presetsOpen) PresetsDialog(vm) { presetsOpen = false }
  var crash by remember { mutableStateOf(CrashLog.lastReport) }
  crash?.let { report ->
    AlertDialog(
      onDismissRequest = { CrashLog.dismiss(); crash = null },
      title = { Text(tr("TSP Unbroken closed unexpectedly")) },
      text = { Text(tr("Sorry about that. Your settings are kept. You can share the error report, for example with the developer, to help fix it.")) },
      confirmButton = { TextButton(onClick = { CrashLog.dismiss(); crash = null; shareText(report) }) { Text(tr("Share report")) } },
      dismissButton = { TextButton(onClick = { CrashLog.dismiss(); crash = null }) { Text(tr("Close")) } },
    )
  }
  val back = { screen = Screen.Main }
  when (screen) {
    Screen.Main -> Unit
    Screen.Plotter -> { PlotterScreen(vm, back); return }
    Screen.Edit -> if (vm.picture != null) { EditScreen(vm, back); return }
    Screen.Sim -> if (vm.info != null) { SimScreen(vm, back); return }
  }

  Scaffold(
    topBar = {
      CenterAlignedTopAppBar(
        title = { Text("TSP Unbroken", style = MaterialTheme.typography.titleLarge, maxLines = 1) },
        navigationIcon = { TextButton(onClick = { screen = Screen.Plotter }) { Text(tr("My plotter")) } },
        actions = {
          Box {
            IconButton(onClick = { menu = true }, enabled = vm.ready && !vm.busy,
              modifier = Modifier.semantics { contentDescription = tr("More") }) { Text(tr("⋮"), style = MaterialTheme.typography.titleLarge) }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
              DropdownMenuItem(text = { Text(tr("Open project...")) }, onClick = { menu = false; openDoc.launch(arrayOf("*/*")) })
              DropdownMenuItem(text = { Text(tr("Save project...")) }, enabled = vm.picture != null,
                onClick = { menu = false; saveDoc.launch("${vm.pictureName}.tspart") })
              DropdownMenuItem(text = { Text(tr("Presets...")) }, onClick = { menu = false; presetsOpen = true })
              DropdownMenuItem(text = { Text(tr("Language")) }, onClick = { menu = false; languageOpen = true })
              DropdownMenuItem(text = { Text(tr("About")) }, onClick = { menu = false; aboutOpen = true })
            }
          }
        },
      )
    },
    bottomBar = { if (vm.picture != null) ActionBar(vm) { scope.launch { share(vm.export()) } } },
  ) { inner ->
    if (vm.picture == null) {
      EmptyState(Modifier.padding(inner), vm.ready, vm.status, pickPhoto)
    } else {
      val photoButtons = @Composable {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
          OutlinedButton(onClick = pickPhoto, enabled = !vm.busy, modifier = Modifier.weight(1f)) { Text(tr("New photo")) }
          OutlinedButton(onClick = { screen = Screen.Edit }, enabled = !vm.busy, modifier = Modifier.weight(1f)) { Text(tr("Edit photo")) }
        }
      }
      BoxWithConstraints(Modifier.padding(inner).fillMaxSize()) {
        if (maxWidth >= 840.dp) {
          // tablet / unfolded: the sheet on the left, the settings beside it
          Row(Modifier.fillMaxSize().padding(horizontal = 24.dp), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            Column(Modifier.weight(1.1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(16.dp)) {
              Sheet(vm); photoButtons()
              vm.info?.let { ResultCard(it, vm.link.isSet && !vm.link.busy, { sendAsk = true }) { screen = Screen.Sim } }
              Spacer(Modifier.height(8.dp))
            }
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
              SettingsCard(vm); Spacer(Modifier.height(8.dp))
            }
          }
        } else {
          Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
          ) {
            Sheet(vm); photoButtons()
            vm.info?.let { ResultCard(it, vm.link.isSet && !vm.link.busy, { sendAsk = true }) { screen = Screen.Sim } }
            SettingsCard(vm)
            Spacer(Modifier.height(8.dp))
          }
        }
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
    Text(tr("One photo.\nOne continuous line."), style = MaterialTheme.typography.headlineMedium,
      textAlign = TextAlign.Center)
    Spacer(Modifier.height(12.dp))
    Text(
      tr("Pick a picture and TSP Unbroken turns it into a single unbroken line your pen plotter can draw."),
      style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(Modifier.height(28.dp))
    Button(onClick = pick, enabled = ready, modifier = Modifier.fillMaxWidth().height(52.dp)) {
      Text(if (ready) tr("Choose a photo") else tr("Getting ready..."))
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
    run {
      val bmp = rememberBitmap(path)
      val ratio = bmp?.let { it.width.toFloat() / it.height } ?: 0.707f
      val z = remember { ZoomState() }
      Box(
        Modifier.fillMaxWidth(0.92f).aspectRatio(ratio)
          .shadow(10.dp, RoundedCornerShape(6.dp)).clip(RoundedCornerShape(6.dp)).background(Color.White)
          .zoomGestures(z),
        contentAlignment = Alignment.Center,
      ) {
        if (bmp != null) Image(bmp, tr("Your drawing"), contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize().zoomed(z))
        if (vm.previewBusy && !showPhoto) {
          CircularProgressIndicator(Modifier.align(Alignment.TopEnd).padding(12.dp).size(22.dp), strokeWidth = 2.dp)
        }
      }
    }
    Spacer(Modifier.height(12.dp))
    SingleChoiceSegmentedButtonRow {
      val labels = listOf(if (vm.info != null) tr("Drawing") else tr("Preview"), tr("Photo"))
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
private fun ResultCard(info: JSONObject, canSend: Boolean, onSend: () -> Unit, onWatch: () -> Unit) {
  val errors = info.optJSONArray("area_errors")
  Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
    Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
      Text(tr("Ready to plot"), style = MaterialTheme.typography.titleLarge)
      Row(Modifier.fillMaxWidth()) {
        Stat("Plot time", "≈ ${info.optInt("estimated_plot_min")} min", Modifier.weight(1f))
        Stat("Line", "${info.optDouble("line_length_m")} m", Modifier.weight(1f))
      }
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
      OutlinedButton(onClick = onWatch, modifier = Modifier.fillMaxWidth()) { Text(tr("Watch it plot · zoom in")) }
      if (canSend && (errors == null || errors.length() == 0)) {
        Button(onClick = onSend, modifier = Modifier.fillMaxWidth()) { Text(tr("Send to plotter")) }
      }
      if (errors != null && errors.length() > 0) {
        Surface(color = MaterialTheme.colorScheme.errorContainer, shape = RoundedCornerShape(12.dp)) {
          Text(
            tr("Outside the plotter's safe area, so no G-code can be saved.") + " " +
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
    Text(tr(label), style = MaterialTheme.typography.labelMedium,
      color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f))
    Text(value, style = MaterialTheme.typography.titleMedium.merge(Numbers))
  }
}

// ---------------------------------------------------------------- settings

@Composable
private fun SettingsCard(vm: AppViewModel) {
  val enabled = !vm.busy
  var more by rememberSaveable { mutableStateOf(false) }
  Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    elevation = CardDefaults.cardElevation(1.dp)) {
    Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
      for ((group, title) in listOf("drawing" to tr("Drawing"), "paper" to tr("Paper"))) {
        Section(title) {
          if (group == "drawing") {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Spacer(Modifier.weight(1f))
              TextButton(onClick = { vm.suggestDots() }, enabled = enabled) { Text(tr("Suggest for paper")) }
            }
          }
          for (f in vm.fields) {
            if (f.group != group || (f.advanced && !more) || !visible(f) { vm.value(it) }) continue
            FieldControl(f, vm.value(f.key), enabled) { vm.change(f.key, it) }
          }
        }
      }
      TextButton(onClick = { more = !more }, modifier = Modifier.fillMaxWidth()) {
        Text(if (more) tr("Fewer options") else tr("More options"))
      }
    }
  }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
  Column(Modifier.padding(vertical = 8.dp)) {
    SectionTitle(title)
    content()
  }
}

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
        var whole by remember(vm.status) { mutableStateOf(false) }
        Text(vm.status, style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = if (whole) Int.MAX_VALUE else 2,
          overflow = TextOverflow.Ellipsis, modifier = Modifier.clickable { whole = !whole })
        Spacer(Modifier.height(10.dp))
      }
      Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        when {
          vm.busy -> OutlinedButton(onClick = { vm.cancel() }, modifier = Modifier.weight(1f).height(52.dp)) {
            Text(tr("Cancel"))
          }
          vm.info != null -> {
            OutlinedButton(onClick = { vm.generate() }, modifier = Modifier.weight(1f).height(52.dp)) { Text(tr("Generate again")) }
            Button(onClick = onShare, modifier = Modifier.weight(1.4f).height(52.dp),
              enabled = (vm.info?.optJSONArray("area_errors")?.length() ?: 0) == 0) { Text(tr("Share G-code")) }
          }
          else -> Button(onClick = { vm.generate() }, modifier = Modifier.weight(1f).height(52.dp)) {
            Text(tr("Generate drawing"))
          }
        }
      }
    }
  }
}

/** The screens of the app (the main screen holds everything else). */
private enum class Screen { Main, Plotter, Edit, Sim }
