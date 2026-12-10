package com.lospiotros.tspart

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.lospiotros.tspart.engine.CancelToken
import com.lospiotros.tspart.engine.Engine
import com.lospiotros.tspart.engine.EngineResult
import com.lospiotros.tspart.engine.ProgressSink
import com.lospiotros.tspart.ui.SimData
import com.lospiotros.tspart.ui.clock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import com.lospiotros.tspart.data.Documents
import com.lospiotros.tspart.data.Field
import com.lospiotros.tspart.data.History
import com.lospiotros.tspart.data.HistoryEntry
import com.lospiotros.tspart.data.SettingsStore
import com.lospiotros.tspart.data.StyleInfo
import com.lospiotros.tspart.data.UiPrefs
import com.lospiotros.tspart.plotter.PlotterFinder
import com.lospiotros.tspart.plotter.PlotterLink
import com.lospiotros.tspart.system.CrashLog
import com.lospiotros.tspart.system.GenerateService

/**
 * Screen state and the steps of making a drawing: open, edit, preview, generate, export,
 * projects. Settings and presets live in [store], the CNCjs link in [link]; every drawing
 * rule is the engine's.
 */
class AppViewModel(app: Application) : AndroidViewModel(app) {
  private val engine = Engine(app)
  private val prefs = app.getSharedPreferences("tsp", Context.MODE_PRIVATE)
  val store = SettingsStore({ prefs.getString(it, null) }, { k, v -> prefs.edit().putString(k, v).apply() })
  val link = PlotterLink(engine, app.getSharedPreferences("cnc", Context.MODE_PRIVATE))
  private val uiPrefs = app.getSharedPreferences("ui", Context.MODE_PRIVATE)
  /** Feature switches and screen preferences (phone only; they never change a drawing). */
  val ui = UiPrefs({ uiPrefs.getString(it, null) }, { k, v -> uiPrefs.edit().putString(k, v).apply() })

  /** The last change that can be taken back (shown as a snackbar with Undo). */
  data class Undo(val label: String, val id: Long, val restore: () -> Unit)
  var undo by mutableStateOf<Undo?>(null); private set
  private fun offerUndo(label: String, restore: () -> Unit) { undo = Undo(label, System.nanoTime(), restore) }
  fun runUndo(u: Undo) { if (undo?.id == u.id) { undo = null; u.restore() } }
  fun dropUndo(u: Undo) { if (undo?.id == u.id) undo = null }

  /** Change settings with a way back: the settings as they were are restored on Undo. */
  fun withUndo(label: String, block: () -> Unit) {
    val before = store.settings()
    block()
    offerUndo(label) { store.replaceAll(before, keepPlotter = false); changed() }
  }

  /** True while the app is on screen (a finished drawing then needs no notification). */
  var onScreen = true

  var ready by mutableStateOf(false); private set
  var picture by mutableStateOf<String?>(null); private set     // display PNG path
  var preview by mutableStateOf<String?>(null); private set     // preview PNG path + "?stamp"
  var previewBusy by mutableStateOf(false); private set
  var busy by mutableStateOf(false); private set
  var progress by mutableFloatStateOf(0f); private set
  var status by mutableStateOf("Starting the engine..."); private set
  var info by mutableStateOf<JSONObject?>(null); private set
  var pictureName by mutableStateOf("drawing"); private set
  /** Goes up by one for every photo or project opened (the picture path itself stays the same). */
  var opened by mutableStateOf(0); private set

  private var previewJob: Job? = null
  private var previewCancel: CancelToken? = null
  private var generateCancel: CancelToken? = null
  private val app get() = getApplication<Application>()

  init {
    viewModelScope.launch {
      loadEngineTexts()
      when (val r = engine.fields()) {
        is EngineResult.Ok -> {
          val fa = r.data.getJSONArray("fields")
          store.load(r.data.getJSONObject("defaults"), List(fa.length()) { Field.from(fa.getJSONObject(it)) })
          (engine.styles() as? EngineResult.Ok)?.data?.getJSONArray("styles")?.let { a ->
            styles = List(a.length()) { StyleInfo.from(a.getJSONObject(it)) }
          }
          history = withContext(Dispatchers.IO) { historyStore.entries() }
          ready = true
          status = tr("Pick a photo.")
          lastProject.takeIf { it.isFile && CrashLog.lastReport == null }?.let { openProjectFile(it, quiet = true) }
        }
        is EngineResult.Error -> status = tr("Engine failed to start:") + " " + r.message
        EngineResult.Cancelled -> Unit
      }
    }
  }

  /** Switch the interface language ("auto" = the phone's). Screens redraw by themselves. */
  fun setLanguage(choice: String) = viewModelScope.launch {
    I18n.select(choice)
    loadEngineTexts()
    status = tr("Language:") + " " + (I18n.LANGUAGES[I18n.code] ?: I18n.code)
  }

  /** Polish also uses the PC tool's own translations (gui/i18n.py) for the settings' names. */
  private suspend fun loadEngineTexts() {
    if (I18n.code != "pl") return
    (engine.translations("pl") as? EngineResult.Ok)?.data?.optJSONObject("texts")?.let { t ->
      I18n.setEngineTexts(t.keys().asSequence().associateWith { t.getString(it) })
    }
  }

  // ---- Settings (kept in the store; every change redraws the preview)
  /** The settings' descriptions in the current language (read again when it changes). */
  val fields get() = store.fields.map { it.translated() }
  fun value(key: String) = store.value(key)
  fun settings() = store.settings()
  val stipples: Int get() = (value("stipples") as? Number)?.toInt() ?: 0
  /** The colour pens set (empty = one pen). */
  val pens: List<String> get() = value("pens")?.toString().orEmpty().split(',', ';').map { it.trim() }.filter { it.isNotEmpty() }

  /** Rough plot time for a dot count, from the last drawing (for the dot slider). */
  fun plotEstimate(dots: Int): String {
    val m = ui.plotMinutes(dots)
    return tr("≈ %s to plot").format(if (m < 90) tr("%d min").format(m) else tr("%.1f h").format(m / 60.0))
  }

  /** A warning when this drawing takes long to make or to plot, else null (Generate asks first). */
  fun longJobWarning(): String? {
    val n = maxOf(1, pens.size)
    val make = ui.makeSeconds(stipples) * n
    val plot = ui.plotMinutes(stipples)
    if (make < UiPrefs.LONG_MAKE_S && plot < UiPrefs.LONG_PLOT_MIN) return null
    return tr("This drawing takes about %d min to make on this phone and about %.1f h to plot. Fewer dots make both shorter.")
      .format(maxOf(1, make / 60), plot / 60.0)
  }

  fun change(key: String, v: Any?, redraw: Boolean = true) { store.change(key, v); if (redraw) changed() }
  fun reset(keys: Collection<String>? = null) { store.reset(keys); changed() }
  /** Pick a line style; Undo goes back to the one before. */
  fun pickStyle(key: String) {
    if (key == styleKey) return
    val old = styleName(styleKey)
    withUndo(tr("Style changed from %s.").format(old)) { change("line_style", key) }
  }
  fun resetDrawing() = reset(fields.filter { it.group != "plotter" }.map { it.key })

  val presets get() = store.presets
  fun savePreset(name: String) { store.savePreset(name); status = tr("Preset saved:") + " " + name.trim() }
  fun applyPreset(name: String) {
    presets[name]?.let { p -> withUndo(tr("Preset used:") + " " + name) { store.replaceAll(p); changed() }; status = tr("Preset:") + " " + name }
  }
  fun deletePreset(name: String) = store.deletePreset(name)

  suspend fun problems(): List<String> = when (val r = engine.check(settings())) {
    is EngineResult.Ok -> r.data.getJSONArray("problems").let { a -> List(a.length()) { a.getString(it) } }
    is EngineResult.Error -> listOf(r.message)
    EngineResult.Cancelled -> emptyList()
  }

  // ---- My plotter screen
  var board by mutableStateOf<JSONObject?>(null); private set
  var settingsProblems by mutableStateOf(listOf<String>()); private set

  /** Redraw the board sketch and re-check the settings with the engine. */
  fun refreshBoard() = viewModelScope.launch {
    settingsProblems = problems()
    board = (engine.board(settings()) as? EngineResult.Ok)?.data
  }

  fun checkPlotter() = viewModelScope.launch { link.check() }

  /** A setup link from a QR code (tspart://cncjs?url=...&secret=...), waiting for the user to
   *  say yes: any app can open such a link, so it is never saved without asking. */
  var plotterSetup by mutableStateOf<Pair<String, String>?>(null); private set
  fun offerPlotterSetup(uri: Uri) { plotterSetup = PlotterLink.parseSetup(uri) }
  fun dropPlotterSetup() { plotterSetup = null }
  fun acceptPlotterSetup() {
    val (url, secret) = plotterSetup ?: return
    plotterSetup = null
    link.set(url, secret)
    checkPlotter()
  }

  /** CNCjs addresses found on this network (empty until a search found some). */
  var foundPlotters by mutableStateOf(listOf<String>()); private set
  var findingPlotters by mutableStateOf(false); private set
  fun findPlotters() = viewModelScope.launch {
    if (findingPlotters) return@launch
    findingPlotters = true
    foundPlotters = try { PlotterFinder.find(app) } finally { findingPlotters = false }
    if (foundPlotters.isEmpty()) link.note(tr("No CNCjs found on this network. Type its address instead."))
  }

  /** Machine profiles for "My plotter" (key, name, description), from the engine. */
  var profiles by mutableStateOf(listOf<Triple<String, String, String>>()); private set
  fun loadProfiles() = viewModelScope.launch {
    if (profiles.isNotEmpty()) return@launch
    val a = (engine.machineProfiles() as? EngineResult.Ok)?.data?.optJSONArray("profiles") ?: return@launch
    profiles = List(a.length()) { a.getJSONObject(it).let { o -> Triple(o.getString("key"), o.getString("name"), o.getString("description")) } }
  }

  /** Start "My plotter" from a profile: the engine says which values change (machine values and
   *  where the paper goes so it fits that machine). */
  fun applyProfile(key: String) = viewModelScope.launch {
    val v = (engine.applyProfile(key, settings()) as? EngineResult.Ok)?.data?.optJSONObject("values") ?: return@launch
    for (k in v.keys()) store.change(k, v.get(k))
    changed()
    refreshBoard()
  }

  /** Write the G-code (the engine refuses when it leaves the safe area), then load it into CNCjs. */
  fun sendToPlotter() = viewModelScope.launch {
    if (busy || link.busy || !link.isSet) return@launch
    status = tr("Sending to the plotter...")
    val files = export("send") ?: return@launch
    if (files.size != 1) {     // CNCjs holds one file; each pen is loaded by hand after a pen change
      status = tr("Colour layers: share the files and load them into CNCjs one pen at a time.")
      return@launch
    }
    status = link.send(files[0], settings())
  }

  // ---- Photo editing (crop, turn, mirror, cut-out, tone). Fractions of the turned, uncropped photo.
  var prep by mutableStateOf(JSONObject()); private set
  var editView by mutableStateOf<String?>(null); private set    // png path + "?stamp"
  var editSize by mutableStateOf(1 to 1); private set
  var hasMask by mutableStateOf(false); private set
  var editBusy by mutableStateOf(false); private set

  private val pendingEdits = JSONObject()
  private var editJob: Job? = null
  private var pendingRedraw = false

  fun refreshEditView() = viewModelScope.launch {
    editBusy = true
    when (val r = engine.editView()) {
      is EngineResult.Ok -> {
        editView = stamped(r.data.getString("png"))
        editSize = r.data.getInt("w") to r.data.getInt("h")
        prep = r.data.getJSONObject("prep").also { p -> for (k in pendingEdits.keys()) p.put(k, pendingEdits.get(k)) }
        hasMask = r.data.getBoolean("has_mask")
      }
      is EngineResult.Error -> status = r.message
      EngineResult.Cancelled -> Unit
    }
    editBusy = false
  }

  /** Photo edits (PREP keys): shown at once, sent to the engine after a short pause. */
  fun edit(values: JSONObject, redrawPhoto: Boolean = true) {
    val next = JSONObject(prep.toString())
    if (values.has("rotate") || values.has("flip")) {   // the engine drops these on a turn
      for (k in listOf("crop", "box")) next.put(k, JSONObject.NULL)
      next.put("strokes", JSONArray()); hasMask = false
    }
    for (k in values.keys()) { next.put(k, values.get(k)); pendingEdits.put(k, values.get(k)) }
    prep = next
    pendingRedraw = pendingRedraw || redrawPhoto
    editJob?.cancel()
    editJob = viewModelScope.launch {
      delay(250)
      if (!flushEdits()) return@launch
      val redraw = pendingRedraw; pendingRedraw = false
      if (redraw) refreshEditView()
      refreshPrepState()
      changed()
    }
  }

  /** Send the edits that are still waiting. False when the engine refused them. */
  private suspend fun flushEdits(): Boolean {
    if (pendingEdits.length() == 0) return true
    val send = JSONObject(pendingEdits.toString())
    pendingEdits.keys().asSequence().toList().forEach(pendingEdits::remove)
    val r = engine.setEdits(send)
    if (r is EngineResult.Error) { status = r.message; return false }
    return true
  }

  /** A photo edit that can be taken back (Reset tone, Clear brush strokes). */
  fun editWithUndo(label: String, values: JSONObject) {
    val before = JSONObject()
    for (k in values.keys()) before.put(k, if (prep.has(k)) prep.get(k) else JSONObject.NULL)
    edit(values, redrawPhoto = values.has("strokes").not())
    offerUndo(label) { edit(before, redrawPhoto = before.has("strokes").not()) }
  }

  /** Is there a background cut-out (for the hint on styles that need one). */
  var maskInUse by mutableStateOf(false); private set
  private suspend fun refreshPrepState() {
    (engine.prepState() as? EngineResult.Ok)?.data?.let { maskInUse = it.optBoolean("has_mask") && it.optBoolean("cutout") }
  }

  fun cutOut() = viewModelScope.launch {
    editBusy = true
    status = tr("Finding the subject...")
    editJob?.cancel()
    flushEdits()     // the box may still be on its way
    when (val r = engine.cutOut()) {
      is EngineResult.Ok -> { status = tr("Background found."); edit(JSONObject().put("cutout", true)) }
      is EngineResult.Error -> { status = r.message; editBusy = false }
      EngineResult.Cancelled -> editBusy = false
    }
  }

  // ---- Line styles: the list, advice for this photo, and a small preview of each
  var styles by mutableStateOf(listOf<StyleInfo>()); private set
  /** Styles that suit the open photo, best first: (key, reason). */
  var advice by mutableStateOf(listOf<Pair<String, String>>()); private set
  /** key -> preview PNG (with "?stamp") of the open photo in that style. */
  var stylePreviews by mutableStateOf(mapOf<String, String>()); private set
  private var previewsFor = ""
  private var previewsJob: Job? = null
  private var previewsCancel: CancelToken? = null
  private var adviceFor = ""

  val styleKey get() = value("line_style")?.toString() ?: ""
  fun styleName(key: String) = tr(styles.firstOrNull { it.key == key }?.name ?: key)

  private suspend fun refreshAdvice() {
    val key = picture + prep.toString()
    if (key == adviceFor) return
    when (val r = engine.advise()) {
      is EngineResult.Ok -> {
        val a = r.data.getJSONArray("styles")
        advice = List(a.length()) { a.getJSONObject(it).let { o -> o.getString("key") to o.getString("reason") } }
        adviceFor = key
      }
      else -> Unit
    }
  }

  /** Make the missing style previews one by one (the style step calls this when it opens). */
  fun loadStylePreviews() {
    if (picture == null) return
    val s = settings().apply { remove("line_style"); remove("stipples") }
    val key = picture + prep.toString() + s.toString()
    if (key != previewsFor) { stylePreviews = emptyMap(); previewsFor = key }
    if (previewsJob?.isActive == true || stylePreviews.size >= styles.size) return
    val token = CancelToken().also { previewsCancel = it }
    previewsJob = viewModelScope.launch {
      for (st in styles) {
        if (st.key in stylePreviews || token.is_set() || busy) continue
        val r = engine.stylePreview(st.key, s, token)
        if (previewsFor != key) return@launch
        if (r is EngineResult.Ok) stylePreviews = stylePreviews + (st.key to stamped(r.data.getString("png")))
      }
    }
  }

  fun stopStylePreviews() { previewsCancel?.cancel() }

  // ---- The photo on its paper, for the before/after slider
  var photoOnPaper by mutableStateOf<String?>(null); private set

  /** Dots while Generate places them: x, y pairs as fractions of the paper (null otherwise). */
  var liveDots by mutableStateOf<FloatArray?>(null); private set

  // ---- History of finished drawings
  private val historyStore = History(File(app.filesDir, "history"))
  var history by mutableStateOf(listOf<HistoryEntry>()); private set

  private suspend fun remember(info: JSONObject) {
    val dir = withContext(Dispatchers.IO) { historyStore.newDir() }
    val project = File(dir, "drawing.tspart")
    if (engine.saveProject(project.absolutePath, settings()) !is EngineResult.Ok) {
      withContext(Dispatchers.IO) { dir.deleteRecursively() }
      return
    }
    engine.saveDots(dotsOf(project).absolutePath)
    val png = preview?.substringBefore('?')?.let(::File)
    withContext(Dispatchers.IO) {
      historyStore.finish(dir, png, pictureName, styles.firstOrNull { it.key == styleKey }?.name ?: styleKey, info.optInt("stipples"), info.optInt("estimated_plot_min"))
    }
    history = withContext(Dispatchers.IO) { historyStore.entries() }
  }

  fun openHistory(e: HistoryEntry) = viewModelScope.launch { if (!busy) openProjectFile(e.project, quiet = false) }

  fun deleteHistory(e: HistoryEntry) = viewModelScope.launch {
    history = withContext(Dispatchers.IO) { historyStore.delete(e); historyStore.entries() }
  }

  // ---- Long jumps: straight moves the pen draws across the drawing, marked red in the preview
  /** x0, y0, x1, y1 as fractions of the paper, four numbers per jump. */
  var jumps by mutableStateOf<FloatArray?>(null); private set
  private suspend fun loadJumps() {
    jumps = (engine.longJumps() as? EngineResult.Ok)?.data?.optJSONArray("lines")?.let { a ->
      FloatArray(a.length() * 4) { a.getJSONArray(it / 4).getDouble(it % 4).toFloat() }
    }
  }

  // ---- Plot simulator
  var sim by mutableStateOf<SimData?>(null); private set

  fun loadSim() = viewModelScope.launch {
    if (sim != null) return@launch
    when (val r = engine.simulate()) {
      is EngineResult.Ok -> {
        val d = r.data; val paper = d.getJSONArray("paper")
        sim = withContext(Dispatchers.Default) {
          SimData.read(d.getString("bin"), paper.getDouble(0).toFloat(), paper.getDouble(1).toFloat(),
            d.getDouble("pen_mm").toFloat())
        }
      }
      is EngineResult.Error -> status = r.message
      EngineResult.Cancelled -> Unit
    }
  }

  /** Following the plotter in the simulator (read only): a status line, and the simulator time
   *  the plotter has reached when the file CNCjs has loaded is this drawing's G-code. */
  suspend fun followPlotter(): Pair<String, Float?> {
    val st = link.state() ?: return tr("CNCjs cannot be reached.") to null
    if (!st.optBoolean("connected")) return tr("CNCjs answers, but no plotter port is open.") to null
    val p = st.optJSONObject("progress") ?: return tr("No G-code loaded in CNCjs.") to null
    val name = p.optString("name")
    val line = tr("Plotter:") + " " + name + " · " + (100 * p.optDouble("fraction")).toInt() + " % · " +
      p.optString("state") + " · " + tr("left") + " " + clock(p.optDouble("remaining_s").toFloat())
    val r = engine.simTime(p.optInt("received"), name, pictureName) as? EngineResult.Ok
    val sec = r?.data?.takeIf { it.optBoolean("match") }?.optDouble("seconds")?.toFloat()
    return (if (sec == null) line + Char(10) + tr("That is another file: the simulator does not follow it.") else line) to sec
  }

  // ---- Pictures and .tspart projects
  private val docs = Documents(app.contentResolver)
  private val lastProject get() = File(app.filesDir, "last.tspart")

  /** Copy the picked picture into the app (Python can't read content:// addresses) and open it. */
  fun open(uri: Uri) = viewModelScope.launch {
    status = tr("Opening the picture...")
    pictureName = withContext(Dispatchers.IO) { runCatching { docs.displayName(uri) }.getOrNull() } ?: "drawing"
    // named after the picture, so a saved project (and its G-code) keeps that name
    val dir = File(app.cacheDir, "picked")
    val file = File(dir, pictureName.replace(Regex("[^A-Za-z0-9 ._-]"), "_").take(60).ifBlank { "drawing" })
    withContext(Dispatchers.IO) { dir.deleteRecursively(); dir.mkdirs() }
    if (!docs.copyIn(uri, file)) { status = tr("Could not open the file."); return@launch }
    openFile(file)
  }

  suspend fun openFile(file: File) {
    when (val r = engine.openPicture(file.absolutePath)) {
      is EngineResult.Ok -> {
        picture = r.data.getString("display_png")
        opened++
        clearDrawing()
        maskInUse = false
        status = tr("Picture open:") + " ${r.data.getInt("w")} x ${r.data.getInt("h")} px."
        changed(delayMs = 0)
      }
      is EngineResult.Error -> status = r.message
      EngineResult.Cancelled -> Unit
    }
  }

  /** Save the whole drawing to a document the user picked. */
  fun saveProject(uri: Uri) = viewModelScope.launch {
    val tmp = File(app.cacheDir, "save.tspart")
    when (val r = engine.saveProject(tmp.absolutePath, settings())) {
      is EngineResult.Ok -> status = if (docs.copyOut(tmp, uri)) tr("Project saved.") else tr("Could not save the file there.")
      is EngineResult.Error -> status = r.message
      EngineResult.Cancelled -> Unit
    }
  }

  fun openProject(uri: Uri) = viewModelScope.launch {
    val f = File(app.cacheDir, "open.tspart")
    if (!docs.copyIn(uri, f)) { status = tr("Could not open the file."); return@launch }
    openProjectFile(f, quiet = false)
  }

  /** A project keeps the plotter values the phone already has: a drawing never changes the plotter. */
  private suspend fun openProjectFile(f: File, quiet: Boolean) {
    when (val r = engine.openProject(f.absolutePath)) {
      is EngineResult.Ok -> {
        val dots = dotsOf(f)
        if (withContext(Dispatchers.IO) { dots.isFile }) engine.loadDots(dots.absolutePath)
        val d = r.data
        pictureName = d.getString("name").takeUnless { it.isBlank() || it.all(Char::isDigit) } ?: "drawing"
        picture = d.getString("display_png")
        opened++
        clearDrawing()
        store.replaceAll(d.getJSONObject("settings"), keepPlotter = true)
        if (d.has("info")) {
          info = d.getJSONObject("info"); preview = stamped(d.getString("png"))
          (engine.photoOnPaper(settings()) as? EngineResult.Ok)?.let { photoOnPaper = stamped(it.data.getString("png")) }
          refreshAdvice()
          loadJumps()
        } else changed()
        refreshPrepState()
        status = if (quiet) tr("Your last drawing.") else tr("Project open.")
      }
      is EngineResult.Error -> if (!quiet) status = r.message
      EngineResult.Cancelled -> Unit
    }
  }

  /** Keep the current drawing for the next start (called when the app goes to the background). */
  fun autosave() {
    if (picture == null || busy) return
    viewModelScope.launch {
      if (engine.saveProject(lastProject.absolutePath, settings()) is EngineResult.Ok)
        engine.saveDots(dotsOf(lastProject).absolutePath)
    }
  }

  /** The placed dots kept beside a saved project (drawing.tspart -> drawing.dots.npz). */
  private fun dotsOf(project: File) = File(project.parentFile, project.nameWithoutExtension + ".dots.npz")

  /** Android is short of memory: drop the dot sets the engine keeps for a faster restyle. */
  fun trimMemory() { viewModelScope.launch { engine.clearCaches() } }

  private fun clearDrawing() {
    preview = null; info = null; sim = null; jumps = null; photoOnPaper = null; advice = emptyList(); adviceFor = ""
    prep = JSONObject(); editView = null; hasMask = false
  }

  // ---- Preview and the full drawing
  fun suggestDots() = viewModelScope.launch {
    when (val r = engine.suggest(settings())) {
      is EngineResult.Ok -> change("stipples", r.data.getInt("stipples"))
      is EngineResult.Error -> status = r.message
      EngineResult.Cancelled -> Unit
    }
  }

  /** True while a preview is waiting or being drawn. */
  val previewing get() = previewBusy || previewJob?.isActive == true

  /** A setting moved: drop the old result and redraw the rough preview after a short pause. */
  private fun changed(delayMs: Long = 400) {
    info = null; sim = null; jumps = null
    if (picture == null) return
    previewCancel?.cancel()
    previewJob?.cancel()
    val token = CancelToken().also { previewCancel = it }
    previewJob = viewModelScope.launch {
      delay(delayMs)
      previewBusy = true
      // rough first (a fraction of a second), then a sharper one (a few seconds), as on the PC
      for (quick in listOf(false, true)) {
        val r = engine.preview(settings(), quick = quick, cancel = token)
        if (previewCancel !== token) return@launch
        when (r) {
          is EngineResult.Ok -> preview = stamped(r.data.getString("png"))
          is EngineResult.Error -> { status = r.message; break }
          EngineResult.Cancelled -> break
        }
      }
      if (previewCancel === token) {
        (engine.photoOnPaper(settings()) as? EngineResult.Ok)?.let { photoOnPaper = stamped(it.data.getString("png")) }
        refreshAdvice()
        previewBusy = false
      }
    }
  }

  fun generate() = viewModelScope.launch {
    if (busy || picture == null) return@launch
    previewCancel?.cancel(); previewsCancel?.cancel()
    busy = true; progress = 0f; info = null; sim = null; jumps = null; liveDots = null
    val token = CancelToken().also { generateCancel = it }
    val t = System.currentTimeMillis()
    GenerateService.start(app, tr("Generating the drawing"), tr("%,d dots").format(stipples))
    val r = try {
      engine.generate(settings(), object : ProgressSink {
        override fun onProgress(fraction: Double, text: String) { progress = fraction.toFloat(); status = text }
        override fun onDots(path: String, count: Int) {   // on the engine thread; the file is small
          liveDots = runCatching { readFloats(File(path), count * 2) }.getOrNull()
        }
      }, token)
    } finally {   // also when the screen goes away mid-run: stop Python and the notification
      token.cancel()
      liveDots = null
      GenerateService.stop(app)
      busy = false
    }
    when (r) {
      is EngineResult.Ok -> {
        val i = r.data.getJSONObject("info")
        info = i
        r.data.optString("png").takeIf { it.isNotEmpty() }?.let { preview = stamped(it) }
        val secs = (System.currentTimeMillis() - t) / 1000.0
        status = tr("Done in %.0f s.").format(secs)
        ui.learn(i.optInt("stipples"), i.optInt("estimated_plot_min"), secs / maxOf(1, pens.size))
        GenerateService.finished(app, tr("Your drawing is ready"),
          tr("About %d min to plot.").format(i.optInt("estimated_plot_min")), notify = !onScreen)
        remember(i)
        loadJumps()
      }
      is EngineResult.Error -> status = r.message
      EngineResult.Cancelled -> status = tr("Cancelled.")
    }
  }

  fun cancel() { generateCancel?.cancel(); status = tr("Cancelling...") }

  override fun onCleared() {
    generateCancel?.cancel(); previewCancel?.cancel()
    GenerateService.stop(app)
  }

  /** Write the one G-code file into cache/<folder>, emptied first so old files never pile up.
   *  Null (with the engine's reason in the status line) when it is refused. */
  suspend fun export(folder: String = "exports"): List<File>? {
    val dir = File(app.cacheDir, folder)
    withContext(Dispatchers.IO) { dir.deleteRecursively(); dir.mkdirs() }
    return when (val r = engine.export(dir.absolutePath, pictureName)) {
      is EngineResult.Ok -> filesOf(r.data, "gcode").also {
        status = tr("G-code saved:") + " " + it.joinToString(", ") { f -> f.name }
      }
      is EngineResult.Error -> { status = r.message; null }
      EngineResult.Cancelled -> null
    }
  }

  /** "gcode", "gcode_2", ... (one per colour pen) in plotting order. */
  private fun filesOf(data: JSONObject, kind: String): List<File> {
    val f = data.getJSONObject("files")
    return generateSequence(1) { it + 1 }.map { if (it == 1) kind else "${kind}_$it" }
      .takeWhile { f.has(it) }.map { File(f.getString(it)) }.toList()
  }

  /** The drawing as an SVG for other plotter software, in cacheDir/exports (emptied first). */
  suspend fun exportSvg(): List<File>? {
    val dir = File(app.cacheDir, "exports")
    withContext(Dispatchers.IO) { dir.deleteRecursively(); dir.mkdirs() }
    return when (val r = engine.exportSvg(dir.absolutePath, pictureName)) {
      is EngineResult.Ok -> filesOf(r.data, "svg")
      is EngineResult.Error -> { status = r.message; null }
      EngineResult.Cancelled -> null
    }
  }

  private fun readFloats(f: File, n: Int): FloatArray {
    val b = java.nio.ByteBuffer.wrap(f.readBytes()).order(java.nio.ByteOrder.LITTLE_ENDIAN).asFloatBuffer()
    return FloatArray(minOf(n, b.remaining())).also { b.get(it) }
  }

  private fun stamped(path: String) = path + "?" + System.nanoTime()   // a new name redraws the image
}
