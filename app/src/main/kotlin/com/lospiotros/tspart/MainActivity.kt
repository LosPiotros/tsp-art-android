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
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import com.lospiotros.tspart.ui.FeaturesDialog
import com.lospiotros.tspart.ui.FitText
import com.lospiotros.tspart.ui.LocalShowHints
import com.lospiotros.tspart.ui.LongJobDialog
import com.lospiotros.tspart.ui.Note
import com.lospiotros.tspart.ui.TourDialog
import com.lospiotros.tspart.ui.UndoSnackbar
import com.lospiotros.tspart.ui.WithHelp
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
        TspTheme(highContrast = vm.ui.highContrast) {
          CompositionLocalProvider(LocalShowHints provides vm.ui.shown(Feature.HelpTexts)) { AppScreen(vm, ::share, ::shareText) }
        }
      }
    }
    if (android.os.Build.VERSION.SDK_INT >= 33 &&
      checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
      requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 1)
    }
    if (savedInstanceState == null) DebugTools.onStart(vm, intent)
  }

  override fun onStart() { super.onStart(); vm.onScreen = true }
  override fun onStop() { super.onStop(); vm.onScreen = false; vm.autosave() }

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
  // the step that was open last time (also after the app was closed)
  var step by rememberSaveable { mutableStateOf(runCatching { Step.valueOf(vm.ui.lastStep) }.getOrDefault(Step.Photo)) }
  LaunchedEffect(step) { vm.ui.setLastStep(step.name) }
  var visited by rememberSaveable { mutableStateOf(setOf(Step.Photo.name)) }
  LaunchedEffect(step) { visited = visited + step.name }
  var menu by remember { mutableStateOf(false) }
  var featuresOpen by rememberSaveable { mutableStateOf(false) }
  if (featuresOpen) FeaturesDialog(vm.ui) { featuresOpen = false }
  var tourOpen by rememberSaveable { mutableStateOf(false) }
  LaunchedEffect(vm.ready) { if (vm.ready && !vm.ui.tourSeen) tourOpen = true }
  if (tourOpen) TourDialog { tourOpen = false; vm.ui.markTourSeen(true) }
  var bigView by rememberSaveable { mutableStateOf(false) }
  if (bigView) FullScreenDrawing(vm) { bigView = false }
  var editTool by rememberSaveable { mutableStateOf<String?>(null) }
  // Generate asks first when the drawing takes long to make or to plot
  var longJob by remember { mutableStateOf<String?>(null) }
  longJob?.let { LongJobDialog(it, onGo = { longJob = null; vm.generate() }, onCancel = { longJob = null }) }
  val generate: () -> Unit = { val w = vm.longJobWarning(); if (w != null) longJob = w else vm.generate() }
  val snack = remember { SnackbarHostState() }
  UndoSnackbar(vm, snack)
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
    Screen.Edit -> if (vm.picture != null) { EditScreen(vm, editTool) { editTool = null; back() }; return }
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
    StepPanel(vm, step, { step = it }, pickPhoto, { screen = Screen.Edit }, { editTool = "Subject"; screen = Screen.Edit },
      { screen = Screen.Sim }, { sendAsk = true }, shareCard, generate) {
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
              // hold an item to see what it does
              @Composable fun Item(label: String, help: String, enabled: Boolean = true, trailing: (@Composable () -> Unit)? = null, onClick: () -> Unit) =
                WithHelp(tr(help)) { DropdownMenuItem(text = { Text(tr(label)) }, enabled = enabled, trailingIcon = trailing, onClick = { menu = false; onClick() }) }
              if (vm.ui.shown(Feature.Projects)) {
                Item("History...", "Drawings you made before. Tap one to open it again.") { historyOpen = true }
                Item("Open project...", "Open a .tspart file: the photo, its edits and all settings.") { openDoc.launch(arrayOf("*/*")) }
                Item("Save project...", "Save the photo, its edits and all settings in one .tspart file.", enabled = vm.picture != null) {
                  saveDoc.launch("${vm.pictureName}.tspart")
                }
              }
              if (vm.ui.shown(Feature.Presets)) Item("Presets...", "Save the current settings under a name, or use saved ones.") { presetsOpen = true }
              HorizontalDivider()
              Item("Features...", "Switch off parts of the app you do not use, so the screens stay simple.") { featuresOpen = true }
              Item("High contrast", "Black and white colours with strong outlines, easier to read.",
                trailing = { Checkbox(checked = vm.ui.highContrast, onCheckedChange = null) }) { vm.ui.useHighContrast(!vm.ui.highContrast) }
              Item("Language", "The language of the app.") { languageOpen = true }
              Item("How it works", "The short tour from the first start.") { tourOpen = true }
              Item("About", "Version, licence and the parts the app is built from.") { aboutOpen = true }
            }
          }
        },
      )
    },
    snackbarHost = { SnackbarHost(snack) },
    bottomBar = { if (vm.picture != null) ActionBar(vm, generate) { scope.launch { share(vm.export(), "text/plain") } } },
  ) { inner ->
    if (vm.picture == null) {
      EmptyState(Modifier.padding(inner), vm.ready, vm.status, pickPhoto,
        if (vm.ui.shown(Feature.Projects)) ({ historyOpen = true }) else null)
      return@Scaffold
    }
    BoxWithConstraints(Modifier.padding(inner).fillMaxSize()) {
      if (maxWidth >= 840.dp) {
        // tablet / unfolded: the drawing on the left, the step's settings beside it
        Row(Modifier.fillMaxSize().padding(horizontal = 24.dp), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
          Column(Modifier.weight(1.1f)) {
            StepBar(vm, step, visited) { step = it }
            Drawing(vm, Modifier.weight(1f).padding(vertical = 8.dp)) { bigView = true }
          }
          Column(Modifier.weight(1f).verticalScroll(stepScroll(vm, step)).padding(vertical = 12.dp)) {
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
            Column(Modifier.fillMaxWidth().heightIn(max = full).verticalScroll(stepScroll(vm, step))
              .padding(horizontal = 16.dp)) { panel(); Spacer(Modifier.height(16.dp)) }
          },
        ) {
          Column(Modifier.fillMaxSize().padding(bottom = peek + 4.dp)) {
            StepBar(vm, step, visited) { step = it }
            Drawing(vm, Modifier.weight(1f).padding(horizontal = 12.dp, vertical = 4.dp)) { bigView = true }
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
private fun stepScroll(vm: AppViewModel, step: Step): ScrollState {
  val sc = remember(step) { ScrollState(vm.ui.scrollOf(step.name)) }
  LaunchedEffect(sc) {
    snapshotFlow { sc.value }.collectLatest { delay(600); vm.ui.setScroll(step.name, it) }
  }
  return sc
}

/** Steps with a mark: ✓ done, ! needs a look (paper outside the safe area), • not yet. */
@Composable
private fun StepBar(vm: AppViewModel, step: Step, visited: Set<String>, onPick: (Step) -> Unit) {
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
private fun StepPanel(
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

// ---------------------------------------------------------------- the drawing

/**
 * The sheet of paper: the preview or the drawing, the photo, or both with a slider between them.
 * While Generate runs the dots appear on it as the engine places them. Pinch or double tap to zoom.
 */
@Composable
private fun Drawing(vm: AppViewModel, modifier: Modifier, onExpand: () -> Unit) {
  var mode by rememberSaveable { mutableStateOf(0) }            // 0 drawing, 1 photo, 2 compare
  var split by rememberSaveable { mutableFloatStateOf(0.5f) }
  val canCompare = vm.info != null && vm.photoOnPaper != null && vm.ui.shown(Feature.SharePicture)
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
            // long straight moves drawn in red, so they can be seen before plotting (preview only)
            val jl = vm.jumps
            if (shown == 0 && jl != null && jl.isNotEmpty() && vm.ui.showJumps && bmp != null) {
              val red = Color(0xFFD32F2F)
              Canvas(Modifier.fillMaxSize()) {
                // the picture is fitted into the box keeping its shape
                val r = bmp.width.toFloat() / bmp.height
                val w = minOf(size.width, size.height * r); val h = w / r
                val ox = (size.width - w) / 2; val oy = (size.height - h) / 2
                for (i in 0 until jl.size / 4) {
                  drawLine(red, Offset(ox + jl[4 * i] * w, oy + jl[4 * i + 1] * h), Offset(ox + jl[4 * i + 2] * w, oy + jl[4 * i + 3] * h),
                    strokeWidth = 2.dp.toPx() / z.zoom, cap = StrokeCap.Round)
                }
              }
            }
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
        if (live == null) Box(Modifier.align(Alignment.TopStart).padding(4.dp)) {
          WithHelp(tr("Show the drawing on the whole screen, with pinch to zoom.")) {
            FilledTonalIconButton(onClick = onExpand, modifier = Modifier.size(48.dp)
              .semantics { contentDescription = tr("Full screen") }) { Text("⤢", style = MaterialTheme.typography.titleLarge) }
          }
        }
      }
    }
    Spacer(Modifier.height(8.dp))
    SingleChoiceSegmentedButtonRow {
      val labels = listOfNotNull(if (vm.info != null) tr("Drawing") else tr("Preview"), tr("Photo"),
        if (canCompare) tr("Compare") else null)
      labels.forEachIndexed { i, label ->
        SegmentedButton(selected = i == shown, onClick = { mode = i },
          shape = SegmentedButtonDefaults.itemShape(i, labels.size), icon = {}) { FitText(label) }
      }
    }
  }
}


/** The drawing (or photo) on the whole screen, pinch and double-tap to zoom. */
@Composable
private fun FullScreenDrawing(vm: AppViewModel, onClose: () -> Unit) {
  Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
    val bmp = rememberBitmap(vm.preview ?: vm.photoOnPaper ?: vm.picture, maxSide = 4096)
    val z = remember { ZoomState(maxZoom = 12f) }
    Box(Modifier.fillMaxSize().background(Color.White).zoomGestures(z)) {
      Box(Modifier.fillMaxSize().zoomed(z)) {
        if (bmp != null) Image(bmp, tr("Your drawing"), contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
      }
      Button(onClick = onClose, modifier = Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(12.dp)) { Text(tr("Close")) }
      Text(tr("Pinch to zoom, double-tap to see the whole sheet."), color = Color.DarkGray,
        style = MaterialTheme.typography.bodySmall, modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(12.dp))
    }
  }
}

// ---------------------------------------------------------------- empty state

@Composable
private fun EmptyState(modifier: Modifier, ready: Boolean, status: String, pick: () -> Unit, history: (() -> Unit)?) {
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
    if (ready && history != null) TextButton(onClick = history) { Text(tr("History...")) }
    if (!ready) {
      Spacer(Modifier.height(12.dp))
      // the very first start unpacks the engine, which takes a few seconds longer
      Text(tr("Getting the drawing engine ready. The first start after installing takes longer (about 10 s)."),
        style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
      Spacer(Modifier.height(6.dp))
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

/**
 * The finished drawing: the two numbers that matter, the rest behind Details, the plotter button
 * and every other action in one "More" menu (hold an item to see what it does).
 */
@Composable
private fun ResultCard(vm: AppViewModel, info: JSONObject, onSend: () -> Unit, onWatch: () -> Unit, onShareCard: () -> Unit, onShareSvg: () -> Unit) {
  val errors = info.optJSONArray("area_errors")
  val ok = errors == null || errors.length() == 0
  val colour = info.optString("pens").isNotEmpty()
  var details by rememberSaveable { mutableStateOf(false) }
  var actions by remember { mutableStateOf(false) }
  Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
    Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
      Text(tr("Ready to plot"), style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
      Row(Modifier.fillMaxWidth()) {
        Stat("Plot time", "≈ ${info.optInt("estimated_plot_min")} min", Modifier.weight(1f))
        Stat("Line", "${info.optDouble("line_length_m")} m", Modifier.weight(1f))
      }
      if (details) {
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
      }
      TextButton(onClick = { details = !details }) { Text((if (details) tr("Fewer details") else tr("Details")) + if (details) " ▴" else " ▾") }
      if (colour) {
        Text(tr("Colour layers, one G-code file per pen, in this order: %s. Plot them one after another on the same paper and change the pen between files. Time and line are for all pens.").format(info.optString("pens")),
          style = MaterialTheme.typography.bodyMedium)
      }
      // CNCjs takes one file: with colour pens the button is there but greyed, with the reason
      if (vm.ui.shown(Feature.Cncjs) && vm.link.isSet && ok) {
        WithHelp(tr("Loads the drawing into CNCjs on the plotter's computer. It does not start: you press Start there.")) {
          Button(onClick = onSend, enabled = !colour && !vm.link.busy && !vm.busy, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
            FitText(tr("Send to plotter"))
          }
        }
        if (colour) Note(tr("Colour layers: share the files and load them into CNCjs one pen at a time."))
      }
      Box {
        OutlinedButton(onClick = { actions = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
          FitText(tr("More actions") + " ▾")
        }
        DropdownMenu(expanded = actions, onDismissRequest = { actions = false }) {
          @Composable fun Item(label: String, help: String, onClick: () -> Unit) = WithHelp(tr(help)) {
            DropdownMenuItem(text = { Text(tr(label)) }, onClick = { actions = false; onClick() })
          }
          if (!colour && vm.ui.shown(Feature.Watch)) Item("Watch it plot", "See the pen draw the line, faster than the real plotter, with the time it takes.", onWatch)
          if (vm.ui.shown(Feature.SharePicture)) Item("Share picture", "A picture of the drawing beside the photo, with the plot time, to show others.", onShareCard)
          if (vm.ui.shown(Feature.Svg)) Item("Share SVG (for other plotter software)", "The line as an SVG file, for Inkscape, AxiDraw and other plotter software.", onShareSvg)
          val n = (vm.jumps?.size ?: 0) / 4
          if (n > 0) WithHelp(tr("Long straight moves the pen draws across the drawing, marked in red. Only the preview changes, not the G-code.")) {
            DropdownMenuItem(text = { Text(tr("Show long jumps in red") + " ($n)") },
              trailingIcon = { Checkbox(checked = vm.ui.showJumps, onCheckedChange = null) },
              onClick = { vm.ui.useShowJumps(!vm.ui.showJumps) })
          }
        }
      }
      if (!ok) {
        Surface(color = MaterialTheme.colorScheme.errorContainer, shape = RoundedCornerShape(12.dp)) {
          Text(
            tr("Outside the plotter's safe area, so no G-code can be saved.") + " " +
              List(errors!!.length()) { errors.getString(it) }.joinToString(" "),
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
  Column(modifier.semantics(mergeDescendants = true) {}) {
    Text(tr(label), style = MaterialTheme.typography.labelMedium,
      color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f))
    // numbers and units stay left to right, also in Arabic
    Text(LTR_START + value + LTR_END, style = MaterialTheme.typography.titleMedium.merge(Numbers))
  }
}

// ---------------------------------------------------------------- bottom action bar

@Composable
private fun ActionBar(vm: AppViewModel, onGenerate: () -> Unit, onShare: () -> Unit) {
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
            FitText(tr("Cancel"))
          }
          vm.info != null -> {
            Box(Modifier.weight(1f)) {
              WithHelp(tr("Make the drawing again, for example after changing a setting.")) {
                OutlinedButton(onClick = onGenerate, modifier = Modifier.fillMaxWidth().height(52.dp)) { FitText(tr("Generate again")) }
              }
            }
            Box(Modifier.weight(1.4f)) {
              WithHelp(tr("Send the G-code file to another app: files, e-mail, or the plotter's software.")) {
                Button(onClick = onShare, modifier = Modifier.fillMaxWidth().height(52.dp),
                  enabled = (vm.info?.optJSONArray("area_errors")?.length() ?: 0) == 0) { FitText(tr("Share G-code")) }
              }
            }
          }
          else -> Box(Modifier.weight(1f)) {
            WithHelp(tr("Turn the photo into one continuous line. This takes a minute or so.")) {
              Button(onClick = onGenerate, modifier = Modifier.fillMaxWidth().height(52.dp)) { FitText(tr("Generate drawing")) }
            }
          }
        }
      }
    }
  }
}

/** The screens of the app (the main screen holds everything else). */
private enum class Screen { Main, Plotter, Edit, Sim }
