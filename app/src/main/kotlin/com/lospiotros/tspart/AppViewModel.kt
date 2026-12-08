package com.lospiotros.tspart

import android.app.Application
import android.net.Uri
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.lospiotros.tspart.engine.CancelToken
import com.lospiotros.tspart.engine.Engine
import com.lospiotros.tspart.engine.EngineResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val TAG = "TSPApp"

/** Screen state. Settings are the engine's own JSON; only the keys the screen changes are set here. */
/** Where the phone app starts differently from the PC tool (the engine's defaults stay as they are). */
private val APP_DEFAULTS = JSONObject().put("margin", 10.0)   // a 10 mm white edge round the drawing

class AppViewModel(app: Application) : AndroidViewModel(app) {
  private val engine = Engine(app)

  var ready by mutableStateOf(false); private set
  /** How each setting is shown (from tspapp.fields); values and defaults are the engine's. */
  var fields by mutableStateOf(listOf<Field>()); private set
  private var defaults = JSONObject()
  /** Only the settings the user changed; everything else stays at the engine default. Saved. */
  private var overrides by mutableStateOf(JSONObject())
  private val prefs = app.getSharedPreferences("tsp", android.content.Context.MODE_PRIVATE)

  var picture by mutableStateOf<String?>(null); private set     // display PNG path
  var preview by mutableStateOf<String?>(null); private set     // preview PNG path
  var previewBusy by mutableStateOf(false); private set
  var busy by mutableStateOf(false); private set
  var progress by mutableFloatStateOf(0f); private set
  var status by mutableStateOf("Starting the engine..."); private set
  var info by mutableStateOf<JSONObject?>(null); private set
  var exported by mutableStateOf<List<File>>(emptyList()); private set
  var gcodeRefused by mutableStateOf(false); private set
  var pictureName by mutableStateOf("drawing"); private set

  private var previewJob: Job? = null
  private var previewCancel: CancelToken? = null
  private var generateCancel: CancelToken? = null

  init {
    viewModelScope.launch {
      if (I18n.polish) (engine.translations("pl") as? EngineResult.Ok)?.data?.optJSONObject("texts")?.let { t ->
        I18n.setEngineTexts(t.keys().asSequence().associateWith { t.getString(it) })
      }
      when (val r = engine.fields()) {
        is EngineResult.Ok -> {
          defaults = r.data.getJSONObject("defaults").also { d -> for (k in APP_DEFAULTS.keys()) d.put(k, APP_DEFAULTS.get(k)) }
          val fa = r.data.getJSONArray("fields")
          fields = List(fa.length()) { Field.from(fa.getJSONObject(it)).translated() }
          overrides = runCatching { JSONObject(prefs.getString("settings", "{}")!!) }.getOrDefault(JSONObject())
          ready = true
          status = tr("Pick a photo.")
          presets = loadPresets()
          lastProject.takeIf { it.isFile && CrashLog.lastReport == null }?.let { openProjectFile(it, keepPlotter = true, quiet = true) }
        }
        is EngineResult.Error -> status = tr("Engine failed to start:") + " " + r.message
        EngineResult.Cancelled -> Unit
      }
    }
  }

  /** The value shown for a setting: the user's, else the engine default. */
  fun value(key: String): Any? = if (overrides.has(key)) overrides.get(key) else defaults.opt(key)
  fun isChanged(key: String) = overrides.has(key)
  val stipples: Int get() = (value("stipples") as? Number)?.toInt() ?: 30000

  /** What the engine gets: the app's own defaults, then the user's changes. */
  fun settings(): JSONObject = JSONObject(APP_DEFAULTS.toString()).also { o ->
    for (k in overrides.keys()) o.put(k, overrides.get(k))
  }

  /** Change one setting. A value equal to the engine default is stored as "not changed". */
  fun change(key: String, v: Any?, redraw: Boolean = true) {
    val o = JSONObject(overrides.toString())
    if (v == null || v == defaults.opt(key) || (v is Number && (defaults.opt(key) as? Number)?.toDouble() == v.toDouble())) o.remove(key)
    else o.put(key, v)
    overrides = o
    prefs.edit().putString("settings", o.toString()).apply()
    if (redraw) changed()
  }

  /** Back to the engine defaults for these keys (a group), or for everything. */
  fun reset(keys: Collection<String>? = null) {
    val o = JSONObject(overrides.toString())
    (keys ?: o.keys().asSequence().toList()).forEach { o.remove(it) }
    overrides = o
    prefs.edit().putString("settings", o.toString()).apply()
    changed()
  }

  /** Whole settings (e.g. a preset or a project): replaces all changes. With keepPlotter the
   *  machine values stay as they are (a drawing never changes the plotter). */
  fun replaceAll(values: JSONObject, keepPlotter: Boolean = true, redraw: Boolean = true) {
    val plotterKeys = fields.filter { it.group == "plotter" }.map { it.key }.toSet()
    val o = JSONObject()
    for (k in values.keys()) {
      if (keepPlotter && k in plotterKeys) continue
      if (defaults.has(k) && values.get(k) != defaults.get(k)) o.put(k, values.get(k))
    }
    if (keepPlotter) for (k in plotterKeys) if (overrides.has(k)) o.put(k, overrides.get(k))
    overrides = o
    prefs.edit().putString("settings", overrides.toString()).apply()
    if (redraw) changed()
  }

  suspend fun problems(): List<String> = when (val r = engine.check(settings())) {
    is EngineResult.Ok -> r.data.getJSONArray("problems").let { a -> List(a.length()) { a.getString(it) } }
    is EngineResult.Error -> listOf(r.message)
    EngineResult.Cancelled -> emptyList()
  }

  fun changeStipples(v: Int) = change("stipples", v)

  // ---- My plotter screen
  var board by mutableStateOf<JSONObject?>(null); private set
  var settingsProblems by mutableStateOf(listOf<String>()); private set

  /** Redraw the board sketch and re-check the settings with the engine. */
  fun refreshBoard() = viewModelScope.launch {
    settingsProblems = problems()
    board = (engine.board(settings()) as? EngineResult.Ok)?.data
  }

  // ---- Photo editing (crop, turn, mirror, cut-out, tone). Fractions of the turned, uncropped photo.
  var prep by mutableStateOf(JSONObject()); private set
  var editView by mutableStateOf<String?>(null); private set    // png path + "?stamp"
  var editSize by mutableStateOf(1 to 1); private set
  var hasMask by mutableStateOf(false); private set
  var editBusy by mutableStateOf(false); private set

  fun refreshEditView() = viewModelScope.launch {
    editBusy = true
    when (val r = engine.editView()) {
      is EngineResult.Ok -> {
        editView = r.data.getString("png") + "?" + System.nanoTime()
        editSize = r.data.getInt("w") to r.data.getInt("h")
        prep = r.data.getJSONObject("prep").also { p -> for (k in pendingEdits.keys()) p.put(k, pendingEdits.get(k)) }
        hasMask = r.data.getBoolean("has_mask")
      }
      is EngineResult.Error -> status = r.message
      EngineResult.Cancelled -> Unit
    }
    editBusy = false
  }

  private val pendingEdits = JSONObject()
  private var editJob: Job? = null
  private var pendingRedraw = false

  /** Photo edits (PREP keys): shown at once, sent to the engine after a short pause. */
  fun edit(values: JSONObject, redrawPhoto: Boolean = true) {
    val next = JSONObject(prep.toString())
    if (values.has("rotate") || values.has("flip")) {   // the engine drops these on a turn
      for (k in listOf("crop", "box")) next.put(k, JSONObject.NULL)
      next.put("strokes", org.json.JSONArray()); hasMask = false
    }
    for (k in values.keys()) { next.put(k, values.get(k)); pendingEdits.put(k, values.get(k)) }
    prep = next
    pendingRedraw = pendingRedraw || redrawPhoto
    editJob?.cancel()
    editJob = viewModelScope.launch {
      delay(250)
      val send = JSONObject(pendingEdits.toString()); pendingEdits.keys().asSequence().toList().forEach(pendingEdits::remove)
      val redraw = pendingRedraw; pendingRedraw = false
      when (val r = engine.setEdits(send)) {
        is EngineResult.Error -> { status = r.message; return@launch }
        else -> Unit
      }
      if (redraw) refreshEditView()
      changed()
    }
  }

  fun cutOut() = viewModelScope.launch {
    editBusy = true
    status = tr("Finding the subject...")
    if (pendingEdits.length() > 0) {    // the box may still be on its way
      editJob?.cancel()
      val send = JSONObject(pendingEdits.toString()); pendingEdits.keys().asSequence().toList().forEach(pendingEdits::remove)
      engine.setEdits(send)
    }
    when (val r = engine.cutOut()) {
      is EngineResult.Ok -> { status = tr("Background found."); edit(JSONObject().put("cutout", true)) }
      is EngineResult.Error -> { status = r.message; editBusy = false }
      EngineResult.Cancelled -> editBusy = false
    }
  }

  // ---- Send to plotter (CNCjs). Address and secret are typed in by the user and kept only in
  // the app's private storage on the phone, in their own file "cnc", which backups leave out
  // (res/xml/backup_rules.xml, data_extraction_rules.xml).
  private val cncPrefs = app.getSharedPreferences("cnc", android.content.Context.MODE_PRIVATE)
  var cncUrl by mutableStateOf(cncPrefs.getString("cnc_url", "") ?: ""); private set
  var cncSecret by mutableStateOf(cncPrefs.getString("cnc_secret", "") ?: ""); private set
  var linkStatus by mutableStateOf(""); private set
  var linkBusy by mutableStateOf(false); private set
  val canSend get() = cncUrl.isNotBlank() && cncSecret.isNotBlank()

  fun setLink(url: String, secret: String) {
    cncUrl = url.trim(); cncSecret = secret.trim(); linkStatus = ""
    cncPrefs.edit().putString("cnc_url", cncUrl).putString("cnc_secret", cncSecret).apply()
  }

  fun checkPlotter() = viewModelScope.launch {
    linkBusy = true; linkStatus = tr("Connecting...")
    linkStatus = when (val r = engine.plotterStatus(cncUrl, cncSecret)) {
      is EngineResult.Ok -> {
        val d = r.data
        if (!d.optBoolean("connected")) tr("CNCjs answers, but no plotter port is open.")
        else buildString {
          append(tr("Connected:")).append(" ").append(d.optString("port")).append(" · ")
          append(d.optString("machine").ifBlank { "?" })
          if (!d.isNull("m28")) append(" · \$28 ").append(d.optDouble("m28"))
          d.optJSONObject("progress")?.let { p ->
            append("\n").append(tr("Loaded:")).append(" ").append(p.optString("name"))
              .append(" (").append((100 * p.optDouble("fraction")).toInt()).append(" %, ").append(p.optString("state")).append(")")
          }
        }
      }
      is EngineResult.Error -> r.message
      EngineResult.Cancelled -> ""
    }
    linkBusy = false
  }

  fun sendToPlotter() = viewModelScope.launch {
    if (busy || !canSend) return@launch
    linkBusy = true; status = tr("Sending to the plotter...")
    status = when (val r = engine.sendToPlotter(cncUrl, cncSecret, pictureName, settings())) {
      is EngineResult.Ok -> tr("Loaded in CNCjs:") + " " + r.data.optString("name") + ". " + tr("Start it in CNCjs.")
      is EngineResult.Error -> r.message
      EngineResult.Cancelled -> ""
    }
    linkBusy = false
  }

  // ---- Plot simulator
  var sim by mutableStateOf<com.lospiotros.tspart.ui.SimData?>(null); private set

  fun loadSim() = viewModelScope.launch {
    if (sim != null) return@launch
    when (val r = engine.simulate()) {
      is EngineResult.Ok -> {
        val d = r.data; val paper = d.getJSONArray("paper")
        sim = withContext(Dispatchers.Default) {
          com.lospiotros.tspart.ui.SimData.read(d.getString("bin"), paper.getDouble(0).toFloat(),
            paper.getDouble(1).toFloat(), d.getDouble("pen_mm").toFloat())
        }
      }
      is EngineResult.Error -> status = r.message
      EngineResult.Cancelled -> Unit
    }
  }

  // ---- Presets (drawing + paper values, stored by the app) and .tspart projects
  var presets by mutableStateOf(mapOf<String, JSONObject>()); private set
  private val lastProject get() = File(getApplication<Application>().filesDir, "last.tspart")

  private fun loadPresets(): Map<String, JSONObject> = runCatching {
    val o = JSONObject(prefs.getString("presets", "{}")!!)
    o.keys().asSequence().associateWith { o.getJSONObject(it) }.toSortedMap(String.CASE_INSENSITIVE_ORDER)
  }.getOrDefault(emptyMap())

  private fun storePresets(m: Map<String, JSONObject>) {
    presets = m.toSortedMap(String.CASE_INSENSITIVE_ORDER)
    prefs.edit().putString("presets", JSONObject(m as Map<*, *>).toString()).apply()
  }

  fun savePreset(name: String) {
    val plotterKeys = fields.filter { it.group == "plotter" }.map { it.key }.toSet()
    val o = JSONObject(); for (k in overrides.keys()) if (k !in plotterKeys) o.put(k, overrides.get(k))
    storePresets(presets + (name.trim() to o)); status = tr("Preset saved:") + " " + name.trim()
  }
  fun applyPreset(name: String) { presets[name]?.let { replaceAll(it); status = tr("Preset:") + " " + name } }
  fun deletePreset(name: String) = storePresets(presets - name)
  fun resetDrawing() = reset(fields.filter { it.group != "plotter" }.map { it.key })

  /** Save the whole drawing to a document the user picked. */
  fun saveProject(uri: Uri) = viewModelScope.launch {
    val tmp = File(getApplication<Application>().cacheDir, "save.tspart")
    when (val r = engine.saveProject(tmp.absolutePath, settings())) {
      is EngineResult.Ok -> {
        withContext(Dispatchers.IO) {
          getApplication<Application>().contentResolver.openOutputStream(uri, "wt")!!.use { o -> tmp.inputStream().use { it.copyTo(o) } }
        }
        status = tr("Project saved.")
      }
      is EngineResult.Error -> status = r.message
      EngineResult.Cancelled -> Unit
    }
  }

  fun openProject(uri: Uri) = viewModelScope.launch {
    val f = withContext(Dispatchers.IO) {
      File(getApplication<Application>().cacheDir, "open.tspart").also { f ->
        getApplication<Application>().contentResolver.openInputStream(uri)!!.use { i -> f.outputStream().use { i.copyTo(it) } }
      }
    }
    openProjectFile(f, keepPlotter = true, quiet = false)
  }

  private suspend fun openProjectFile(f: File, keepPlotter: Boolean, quiet: Boolean) {
    when (val r = engine.openProject(f.absolutePath)) {
      is EngineResult.Ok -> {
        val d = r.data
        pictureName = d.getString("name").takeUnless { it.isBlank() || it.all(Char::isDigit) } ?: "drawing"
        picture = d.getString("display_png"); preview = null; exported = emptyList(); sim = null
        prep = JSONObject(); editView = null; hasMask = false
        replaceAll(d.getJSONObject("settings"), keepPlotter, redraw = !d.has("info"))
        if (d.has("info")) { info = d.getJSONObject("info"); preview = d.getString("png") + "?" + System.nanoTime() }
        status = if (quiet) tr("Your last drawing.") else tr("Project open.")
      }
      is EngineResult.Error -> if (!quiet) status = r.message
      EngineResult.Cancelled -> Unit
    }
  }

  /** Keep the current drawing for the next start (called when the app goes to the background). */
  fun autosave() {
    if (picture == null || busy) return
    viewModelScope.launch { engine.saveProject(lastProject.absolutePath, settings()) }
  }

  /** Copy the picked picture into the app (Python can't read content:// addresses) and open it. */
  fun open(uri: Uri) = viewModelScope.launch {
    status = tr("Opening the picture...")
    pictureName = withContext(Dispatchers.IO) { displayName(uri) } ?: "drawing"
    val file = withContext(Dispatchers.IO) {
      // named after the picture, so a saved project (and its G-code) keeps that name
      val dir = File(getApplication<Application>().cacheDir, "picked").apply { deleteRecursively(); mkdirs() }
      val f = File(dir, pictureName.replace(Regex("[^A-Za-z0-9 ._-]"), "_").take(60).ifBlank { "drawing" })
      getApplication<Application>().contentResolver.openInputStream(uri)!!.use { i ->
        f.outputStream().use { i.copyTo(it) }
      }
      f
    }
    openFile(file)
  }

  private fun displayName(uri: Uri): String? =
    getApplication<Application>().contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)
      ?.use { c -> if (c.moveToFirst()) c.getString(0)?.substringBeforeLast('.') else null }
      // the photo picker hides real file names and reports only a number
      ?.takeUnless { it.isBlank() || it.all(Char::isDigit) }

  suspend fun openFile(file: File) {
    when (val r = engine.openPicture(file.absolutePath)) {
      is EngineResult.Ok -> {
        picture = r.data.getString("display_png"); preview = null; info = null; exported = emptyList(); sim = null
        prep = JSONObject(); editView = null; hasMask = false
        status = tr("Picture open:") + " ${r.data.getInt("w")} x ${r.data.getInt("h")} px."
        changed(delayMs = 0)
      }
      is EngineResult.Error -> status = r.message
      EngineResult.Cancelled -> Unit
    }
  }

  fun suggestDots() = viewModelScope.launch {
    when (val r = engine.suggest(settings())) {
      is EngineResult.Ok -> changeStipples(r.data.getInt("stipples"))
      is EngineResult.Error -> status = r.message
      EngineResult.Cancelled -> Unit
    }
  }

  /** A setting moved: drop the old result and redraw the rough preview after a short pause. */
  private fun changed(delayMs: Long = 400) {
    info = null; exported = emptyList(); sim = null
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
          is EngineResult.Ok -> preview = r.data.getString("png") + "?" + System.nanoTime()
          is EngineResult.Error -> { status = r.message; break }
          EngineResult.Cancelled -> break
        }
      }
      if (previewCancel === token) previewBusy = false
    }
  }

  fun generate() = viewModelScope.launch {
    if (busy || picture == null) return@launch
    previewCancel?.cancel()
    busy = true; progress = 0f; info = null; exported = emptyList(); sim = null
    val token = CancelToken().also { generateCancel = it }
    val t = System.currentTimeMillis()
    GenerateService.start(getApplication(), "%,d dots".format(stipples))
    val r = engine.generate(settings(), { f, text -> progress = f.toFloat(); status = text }, token)
    GenerateService.stop(getApplication())
    busy = false
    when (r) {
      is EngineResult.Ok -> {
        info = r.data.getJSONObject("info")
        r.data.optString("png").takeIf { it.isNotEmpty() }?.let { preview = it + "?" + System.nanoTime() }
        status = tr("Done in %.0f s.").format((System.currentTimeMillis() - t) / 1000.0)
      }
      is EngineResult.Error -> status = r.message
      EngineResult.Cancelled -> status = tr("Cancelled.")
    }
  }

  fun cancel() { generateCancel?.cancel(); status = tr("Cancelling...") }

  /** Write G-code, SVG, preview and settings into the app's exports folder. */
  suspend fun export(): List<File> {
    val dir = File(getApplication<Application>().filesDir,
      "exports/" + SimpleDateFormat("yyyyMMdd-HHmmss", Locale.ROOT).format(Date()))
    dir.mkdirs()
    return when (val r = engine.export(dir.absolutePath, pictureName)) {
      is EngineResult.Ok -> {
        gcodeRefused = r.data.getBoolean("gcode_refused")
        val f = r.data.getJSONObject("files")
        exported = f.keys().asSequence().map { File(f.getString(it)) }.filter { it.isFile }.toList()
        status = tr("G-code saved:") + " ${exported.firstOrNull()?.name}"
        exported
      }
      is EngineResult.Error -> { status = r.message; emptyList() }
      EngineResult.Cancelled -> emptyList()
    }
  }

  /** Debug run without taps: adb shell am start -n com.lospiotros.tspart/.MainActivity --ei smoke 2000 */
  fun smoke(dots: Int, cancelAfterMs: Long = 0) = viewModelScope.launch {
    while (!ready) delay(100)
    val f = File(getApplication<Application>().cacheDir, "smoke.png")
    withContext(Dispatchers.IO) {
      val b = android.graphics.Bitmap.createBitmap(300, 400, android.graphics.Bitmap.Config.ARGB_8888)
      val c = android.graphics.Canvas(b)
      c.drawColor(android.graphics.Color.WHITE)
      c.drawCircle(150f, 200f, 110f, android.graphics.Paint().apply { color = android.graphics.Color.DKGRAY })
      f.outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
    }
    openFile(f)
    changeStipples(dots)
    while (previewBusy || previewJob?.isActive == true) delay(100)
    Log.i(TAG, "SMOKE preview=${preview != null}")
    val job = generate()
    if (cancelAfterMs > 0) {
      delay(cancelAfterMs)
      val t = System.currentTimeMillis()
      cancel()
      job.join()
      Log.i(TAG, "SMOKE cancel took ${System.currentTimeMillis() - t} ms")
    }
    job.join()
    Log.i(TAG, "SMOKE generate status='$status' info=$info")
    val files = export()
    Log.i(TAG, "SMOKE export refused=$gcodeRefused files=${files.map { it.name }} status='$status'")
  }
}
