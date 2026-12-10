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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomSheetScaffold
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.lospiotros.tspart.data.Feature
import com.lospiotros.tspart.system.CrashLog
import com.lospiotros.tspart.ui.AboutDialog
import com.lospiotros.tspart.ui.ActionBar
import com.lospiotros.tspart.ui.Drawing
import com.lospiotros.tspart.ui.EditScreen
import com.lospiotros.tspart.ui.EmptyState
import com.lospiotros.tspart.ui.FeaturesDialog
import com.lospiotros.tspart.ui.FullScreenDrawing
import com.lospiotros.tspart.ui.HistoryDialog
import com.lospiotros.tspart.ui.LanguageDialog
import com.lospiotros.tspart.ui.LocalShowHints
import com.lospiotros.tspart.ui.LongJobDialog
import com.lospiotros.tspart.ui.PlotterScreen
import com.lospiotros.tspart.ui.PresetsDialog
import com.lospiotros.tspart.ui.SimScreen
import com.lospiotros.tspart.ui.Step
import com.lospiotros.tspart.ui.StepBar
import com.lospiotros.tspart.ui.StepPanel
import com.lospiotros.tspart.ui.TourDialog
import com.lospiotros.tspart.ui.TspTheme
import com.lospiotros.tspart.ui.UndoSnackbar
import com.lospiotros.tspart.ui.WithHelp
import com.lospiotros.tspart.ui.makeShareCard
import com.lospiotros.tspart.ui.stepScroll
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
    if (savedInstanceState == null) {
      DebugTools.onStart(vm, intent)
      intent?.data?.let(vm::offerPlotterSetup)
    }
  }

  override fun onStart() { super.onStart(); vm.onScreen = true }
  override fun onStop() { super.onStop(); vm.onScreen = false; vm.autosave() }

  /** A plotter setup link (tspart://cncjs?...) opened while the app is already running. */
  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    intent.data?.let(vm::offerPlotterSetup)
  }

  /** In the background and Android is short of memory: let the engine drop what it keeps only
   *  for speed, so Android is less likely to stop the whole app. */
  override fun onTrimMemory(level: Int) {
    super.onTrimMemory(level)
    if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_BACKGROUND) vm.trimMemory()
  }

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
  vm.plotterSetup?.let { (url, _) ->
    AlertDialog(
      onDismissRequest = vm::dropPlotterSetup,
      title = { Text(tr("Use this plotter?")) },
      text = { Text(tr("Save this CNCjs address and secret for Send to plotter? The secret is kept encrypted on this phone.") + "\n\n" + url) },
      confirmButton = { TextButton(onClick = vm::acceptPlotterSetup) { Text(tr("Save")) } },
      dismissButton = { TextButton(onClick = vm::dropPlotterSetup) { Text(tr("Cancel")) } },
    )
  }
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

private enum class Screen { Main, Plotter, Edit, Sim }
