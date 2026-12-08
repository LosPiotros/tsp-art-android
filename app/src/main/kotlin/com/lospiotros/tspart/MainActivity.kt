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
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.BottomSheetScaffold
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import com.lospiotros.tspart.ui.HistoryDialog
import com.lospiotros.tspart.ui.StylePicker
import com.lospiotros.tspart.ui.makeShareCard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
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

  /** Send files to another app: the G-code (one file, or one per colour pen) or the share picture. */
  private fun share(files: List<File>?, type: String) {
    if (files.isNullOrEmpty()) return
    if (files.size > 1) {
      val uris = ArrayList(files.map { FileProvider.getUriForFile(this, "$packageName.files", it) })
      val send = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
        this.type = type
        putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
      }
      startActivity(Intent.createChooser(send, tr("Send") + " " + files.joinToString(", ") { it.name }))
      return
    }
    val file = files[0]
    val uri = FileProvider.getUriForFile(this, "$packageName.files", file)
    val send = Intent(Intent.ACTION_SEND).apply {
      this.type = type
      putExtra(Intent.EXTRA_STREAM, uri)
      putExtra(Intent.EXTRA_TITLE, file.name)
      addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    startActivity(Intent.createChooser(send, tr("Send") + " " + file.name))
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AppScreen(vm: AppViewModel, share: (List<File>?, String) -> Unit, shareText: (String) -> Unit) {
  val scope = rememberCoroutineScope()
  val context = LocalContext.current
  val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
    if (uri != null) vm.open(uri)
  }
  val pickPhoto = { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
  var screen by rememberSaveable { mutableStateOf(Screen.Main) }
  var step by rememberSaveable { mutableStateOf(Step.Photo) }
  var menu by remember { mutableStateOf(false) }
  var presetsOpen by rememberSaveable { mutableStateOf(false) }
  var aboutOpen by rememberSaveable { mutableStateOf(false) }
  var historyOpen by rememberSaveable { mutableStateOf(false) }
  var sendAsk by remember { mutableStateOf(false) }
  if (sendAsk) AlertDialog(
    onDismissRequest = { sendAsk = false },
    title = { Text(tr("Send to plotter?")) },
    text = { Text(tr("The drawing is loaded into CNCjs, only if the plotter is idle. It does not start: check the pen and paper, then press Start in CNCjs.")) },
    confirmButton = { TextButton(onClick = { sendAsk = false; vm.sendToPlotter() }) { Text(tr("Send")) } },
    dismissButton = { TextButton(onClick = { sendAsk = false }) { Text(tr("Cancel")) } },
  )
  if (aboutOpen) AboutDialog { aboutOpen = false }
  if (historyOpen) HistoryDialog(vm) { historyOpen = false }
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
  // a new photo goes on to picking a style; a finished drawing to the Draw step
  var seenOpened by rememberSaveable { mutableStateOf(0) }      // survives turning the phone
  LaunchedEffect(vm.opened) {
    if (vm.opened != seenOpened) { seenOpened = vm.opened; if (vm.info == null) step = Step.Style }
  }
  LaunchedEffect(vm.info) { if (vm.info != null) step = Step.Draw }

  val back = { screen = Screen.Main }
  when (screen) {
    Screen.Main -> Unit
    Screen.Plotter -> { PlotterScreen(vm, back); return }
    Screen.Edit -> if (vm.picture != null) { EditScreen(vm, back); return }
    Screen.Sim -> if (vm.info != null) { SimScreen(vm, back); return }
  }
  val shareCard: () -> Unit = {
    scope.launch {
      val info = vm.info; val drawing = vm.preview
      if (info != null && drawing != null) {
        val card = withContext(Dispatchers.IO) {
          makeShareCard(File(context.cacheDir, "share"), drawing, vm.photoOnPaper ?: vm.picture, info, vm.styleName(vm.styleKey))
        }
        share(listOfNotNull(card), "image/png")
      }
    }
  }
  val panel = @Composable {
    StepPanel(vm, step, pickPhoto, { screen = Screen.Edit }, { screen = Screen.Sim }, { sendAsk = true }, shareCard) {
      scope.launch { share(vm.exportSvg(), "image/svg+xml") }
    }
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
              DropdownMenuItem(text = { Text(tr("History...")) }, onClick = { menu = false; historyOpen = true })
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
    bottomBar = { if (vm.picture != null) ActionBar(vm) { scope.launch { share(vm.export(), "text/plain") } } },
  ) { inner ->
    if (vm.picture == null) {
      EmptyState(Modifier.padding(inner), vm.ready, vm.status, pickPhoto) { historyOpen = true }
      return@Scaffold
    }
    BoxWithConstraints(Modifier.padding(inner).fillMaxSize()) {
      if (maxWidth >= 840.dp) {
        // tablet / unfolded: the drawing on the left, the step's settings beside it
        Row(Modifier.fillMaxSize().padding(horizontal = 24.dp), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
          Column(Modifier.weight(1.1f)) {
            StepBar(step) { step = it }
            Drawing(vm, Modifier.weight(1f).padding(vertical = 8.dp))
          }
          Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(vertical = 12.dp)) {
            panel(); Spacer(Modifier.height(8.dp))
          }
        }
      } else {
        // phone: the drawing as big as it fits, the settings in a sheet that can be pulled up
        val peek = maxHeight * 0.36f
        val full = maxHeight * 0.88f
        BottomSheetScaffold(
          sheetPeekHeight = peek,
          sheetContent = {
            Column(Modifier.fillMaxWidth().heightIn(max = full).verticalScroll(rememberScrollState())
              .padding(horizontal = 16.dp)) { panel(); Spacer(Modifier.height(16.dp)) }
          },
        ) {
          Column(Modifier.fillMaxSize().padding(bottom = peek + 4.dp)) {
            StepBar(step) { step = it }
            Drawing(vm, Modifier.weight(1f).padding(horizontal = 12.dp, vertical = 4.dp))
          }
        }
      }
    }
  }
}

// ---------------------------------------------------------------- steps

/** The four steps from photo to plot; each shows its own settings. */
private enum class Step {
  Photo, Style, Paper, Draw;
  val title get() = when (this) { Photo -> tr("Photo"); Style -> tr("Style"); Paper -> tr("Paper"); Draw -> tr("Draw") }
}

@Composable
private fun StepBar(step: Step, onPick: (Step) -> Unit) {
  Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
    Step.entries.forEachIndexed { i, s ->
      FilterChip(selected = s == step, onClick = { onPick(s) }, modifier = Modifier.weight(1f),
        label = { Text("${i + 1} · ${s.title}", maxLines = 1, overflow = TextOverflow.Ellipsis) })
    }
  }
}

@Composable
private fun StepPanel(
  vm: AppViewModel, step: Step, pickPhoto: () -> Unit, onEdit: () -> Unit, onWatch: () -> Unit,
  onSend: () -> Unit, onShareCard: () -> Unit, onShareSvg: () -> Unit,
) {
  val enabled = !vm.busy
  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    when (step) {
      Step.Photo -> {
        SectionTitle(tr("Photo"))
        Text(vm.pictureName, style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
          OutlinedButton(onClick = pickPhoto, enabled = enabled, modifier = Modifier.weight(1f)) { Text(tr("New photo")) }
          OutlinedButton(onClick = onEdit, enabled = enabled, modifier = Modifier.weight(1f)) { Text(tr("Edit photo")) }
        }
        Hint(tr("Crop, turn, brighten or cut out the background in Edit photo."))
      }
      Step.Style -> {
        SectionTitle(tr("Style"))
        StylePicker(vm)
        Fields(vm, "drawing", skip = "line_style") {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Spacer(Modifier.weight(1f))
            TextButton(onClick = { vm.suggestDots() }, enabled = enabled) { Text(tr("Suggest for paper")) }
          }
        }
      }
      Step.Paper -> {
        SectionTitle(tr("Paper"))
        Fields(vm, "paper")
      }
      Step.Draw -> {
        val info = vm.info
        if (info == null) Hint(tr("Press Generate drawing to turn the photo into one line."))
        else {
          ResultCard(info, vm.link.isSet && !vm.link.busy, onSend, onWatch, onShareCard)
          TextButton(onClick = onShareSvg, enabled = !vm.busy, modifier = Modifier.fillMaxWidth()) {
            Text(tr("Share SVG (for other plotter software)"))
          }
        }
      }
    }
  }
}

@Composable
private fun Fields(vm: AppViewModel, group: String, skip: String = "", top: @Composable () -> Unit = {}) {
  var more by rememberSaveable(group) { mutableStateOf(false) }
  top()
  for (f in vm.fields) {
    if (f.group != group || f.key == skip || (f.advanced && !more) || !visible(f) { vm.value(it) }) continue
    FieldControl(f, vm.value(f.key), !vm.busy) { vm.change(f.key, it) }
  }
  TextButton(onClick = { more = !more }, modifier = Modifier.fillMaxWidth()) {
    Text(if (more) tr("Fewer options") else tr("More options"))
  }
}

// ---------------------------------------------------------------- the drawing

/**
 * The sheet of paper: the preview or the drawing, the photo, or both with a slider between them.
 * While Generate runs the dots appear on it as the engine places them. Pinch or double tap to zoom.
 */
@Composable
private fun Drawing(vm: AppViewModel, modifier: Modifier) {
  var mode by rememberSaveable { mutableStateOf(0) }            // 0 drawing, 1 photo, 2 compare
  var split by rememberSaveable { mutableFloatStateOf(0.5f) }
  val canCompare = vm.info != null && vm.photoOnPaper != null
  val shown = if (mode == 2 && !canCompare) 0 else mode
  val photo = vm.photoOnPaper ?: vm.picture
  val live = vm.liveDots
  val main = if (shown == 1 || vm.preview == null || live != null) photo else vm.preview
  val bmp = rememberBitmap(main)
  val photoBmp = rememberBitmap(if (shown == 2 || live != null) photo else null)
  val ink = Color(0xFF1F2A44)
  val z = remember { ZoomState() }
  Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
    BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
      val ratio = bmp?.let { it.width.toFloat() / it.height } ?: 0.707f
      val w = minOf(maxWidth, maxHeight * ratio)
      Box(
        Modifier.size(w, w / ratio).shadow(10.dp, RoundedCornerShape(6.dp)).clip(RoundedCornerShape(6.dp))
          .background(Color.White)
          .pointerInput(shown, z) {
            if (shown != 2) return@pointerInput
            // one finger on an unzoomed sheet moves the line between photo and drawing
            awaitEachGesture {
              awaitFirstDown(requireUnconsumed = false)
              if (z.zoomed) return@awaitEachGesture
              while (true) {
                val e = awaitPointerEvent()
                val p = e.changes.firstOrNull() ?: break
                if (e.changes.count { it.pressed } != 1) break
                split = ((p.position.x - z.pan.x) / z.zoom / size.width).coerceIn(0f, 1f)
                p.consume()
              }
            }
          }
          .zoomGestures(z),
        contentAlignment = Alignment.Center,
      ) {
        Box(Modifier.fillMaxSize().zoomed(z)) {
          if (live != null) {
            photoBmp?.let { Image(it, null, contentScale = ContentScale.Fit, alpha = 0.18f, modifier = Modifier.fillMaxSize()) }
            Canvas(Modifier.fillMaxSize()) {
              val pts = ArrayList<Offset>(live.size / 2)
              for (i in 0 until live.size / 2) pts.add(Offset(live[2 * i] * size.width, live[2 * i + 1] * size.height))
              drawPoints(pts, PointMode.Points, ink, strokeWidth = 1.6.dp.toPx() / z.zoom, cap = StrokeCap.Round)
            }
          } else {
            if (bmp != null) Image(bmp, tr("Your drawing"), contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
            if (shown == 2 && photoBmp != null) {
              Image(photoBmp, tr("Photo"), contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize()
                .drawWithContent { clipRect(right = size.width * split) { this@drawWithContent.drawContent() } })
              Canvas(Modifier.fillMaxSize()) {
                val x = size.width * split
                drawLine(Color.White, Offset(x, 0f), Offset(x, size.height), strokeWidth = 4.dp.toPx() / z.zoom)
                drawLine(ink, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1.5.dp.toPx() / z.zoom)
              }
            }
          }
        }
        if (vm.previewBusy && shown != 1 && live == null) {
          CircularProgressIndicator(Modifier.align(Alignment.TopEnd).padding(12.dp).size(22.dp), strokeWidth = 2.dp)
        }
      }
    }
    Spacer(Modifier.height(8.dp))
    SingleChoiceSegmentedButtonRow {
      val labels = listOfNotNull(if (vm.info != null) tr("Drawing") else tr("Preview"), tr("Photo"),
        if (canCompare) tr("Compare") else null)
      labels.forEachIndexed { i, label ->
        SegmentedButton(selected = i == shown, onClick = { mode = i },
          shape = SegmentedButtonDefaults.itemShape(i, labels.size), icon = {}) { Text(label, maxLines = 1) }
      }
    }
  }
}


// ---------------------------------------------------------------- empty state

@Composable
private fun EmptyState(modifier: Modifier, ready: Boolean, status: String, pick: () -> Unit, history: () -> Unit) {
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
    if (ready) TextButton(onClick = history) { Text(tr("History...")) }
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

// ---------------------------------------------------------------- results

@Composable
private fun ResultCard(info: JSONObject, canSend: Boolean, onSend: () -> Unit, onWatch: () -> Unit, onShareCard: () -> Unit) {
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
      val pens = info.optString("pens")
      if (pens.isNotEmpty()) {
        Text(tr("Colour layers, one G-code file per pen, in this order: %s. Plot them one after another on the same paper and change the pen between files. Time and line are for all pens.").format(pens),
          style = MaterialTheme.typography.bodyMedium)
      }
      Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        if (pens.isEmpty()) OutlinedButton(onClick = onWatch, modifier = Modifier.weight(1f)) { Text(tr("Watch it plot")) }
        OutlinedButton(onClick = onShareCard, modifier = Modifier.weight(1f)) { Text(tr("Share picture")) }
      }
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

/** Unicode left-to-right isolate: keeps "≈ 32 min" in order inside Arabic text. */
private val LTR_START = Char(0x2066).toString()
private val LTR_END = Char(0x2069).toString()

@Composable
private fun Stat(label: String, value: String, modifier: Modifier) {
  Column(modifier) {
    Text(tr(label), style = MaterialTheme.typography.labelMedium,
      color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f))
    // numbers and units stay left to right, also in Arabic
    Text(LTR_START + value + LTR_END, style = MaterialTheme.typography.titleMedium.merge(Numbers))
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
