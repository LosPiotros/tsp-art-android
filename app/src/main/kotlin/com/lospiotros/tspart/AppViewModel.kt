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
class AppViewModel(app: Application) : AndroidViewModel(app) {
  private val engine = Engine(app)

  var ready by mutableStateOf(false); private set
  var papers by mutableStateOf(listOf<String>()); private set
  var styles by mutableStateOf(listOf<Pair<String, String>>()); private set   // key, label

  // the settings the screen edits (everything else stays at the engine's default)
  var stipples by mutableStateOf(30000); private set
  var paper by mutableStateOf("A4"); private set
  var landscape by mutableStateOf(false); private set
  var style by mutableStateOf("flowing"); private set
  var gamma by mutableFloatStateOf(2.5f); private set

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
      when (val r = engine.defaults()) {
        is EngineResult.Ok -> {
          val s = r.data.getJSONObject("settings")
          val c = r.data.getJSONObject("choices")
          stipples = s.getInt("stipples"); paper = s.getString("paper")
          landscape = s.getString("orientation") == "landscape"
          style = s.getString("line_style"); gamma = s.getDouble("gamma").toFloat()
          papers = List(c.getJSONArray("paper").length()) { c.getJSONArray("paper").getString(it) }
          val ls = c.getJSONArray("line_style")
          styles = List(ls.length()) { ls.getJSONArray(it).let { p -> p.getString(0) to p.getString(1) } }
          ready = true
          status = "Pick a photo."
        }
        is EngineResult.Error -> status = "Engine failed to start: ${r.message}"
        EngineResult.Cancelled -> Unit
      }
    }
  }

  fun settings(): JSONObject = JSONObject()
    .put("stipples", stipples).put("paper", paper)
    .put("orientation", if (landscape) "landscape" else "portrait")
    .put("line_style", style).put("gamma", gamma.toDouble())

  fun changeStipples(v: Int) { stipples = v; changed() }
  fun changePaper(v: String) { paper = v; changed() }
  fun changeLandscape(v: Boolean) { landscape = v; changed() }
  fun changeStyle(v: String) { style = v; changed() }
  fun changeGamma(v: Float) { gamma = v; changed() }

  /** Copy the picked picture into the app (Python can't read content:// addresses) and open it. */
  fun open(uri: Uri) = viewModelScope.launch {
    status = "Opening the picture..."
    pictureName = withContext(Dispatchers.IO) { displayName(uri) } ?: "drawing"
    val file = withContext(Dispatchers.IO) {
      val f = File(getApplication<Application>().cacheDir, "input")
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
        picture = r.data.getString("display_png"); preview = null; info = null; exported = emptyList()
        status = "Picture open: ${r.data.getInt("w")} x ${r.data.getInt("h")} px."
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
    info = null; exported = emptyList()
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
    busy = true; progress = 0f; info = null; exported = emptyList()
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
        status = "Done in %.0f s.".format((System.currentTimeMillis() - t) / 1000.0)
      }
      is EngineResult.Error -> status = r.message
      EngineResult.Cancelled -> status = "Cancelled."
    }
  }

  fun cancel() { generateCancel?.cancel(); status = "Cancelling..." }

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
        status = "G-code saved: ${exported.firstOrNull()?.name}"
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
