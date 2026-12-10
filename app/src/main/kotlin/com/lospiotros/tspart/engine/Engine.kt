package com.lospiotros.tspart.engine

import android.content.Context
import com.chaquo.python.PyObject
import com.chaquo.python.Python
import com.chaquo.python.android.AndroidPlatform
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExecutorCoroutineDispatcher
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import com.lospiotros.tspart.system.CrashLog

/** Cancel flag the engine reads with cancel.is_set() (Python name, so no Kotlin style). */
class CancelToken {
  private val flag = AtomicBoolean(false)
  fun cancel() = flag.set(true)
  @Suppress("FunctionName", "unused")
  fun is_set(): Boolean = flag.get()
}

/** Progress the engine reports (already throttled by tspapp.py). onDots: a float32 file of
 *  (x, y) paper fractions of the dots being placed, a few times a second. */
interface ProgressSink {
  fun onProgress(fraction: Double, text: String)
  fun onDots(path: String, count: Int)
}

/** Result of one engine call: Ok(data), Cancelled, or Error(message in the engine's words). */
sealed interface EngineResult {
  data class Ok(val data: JSONObject) : EngineResult
  data object Cancelled : EngineResult
  data class Error(val message: String) : EngineResult
}

/**
 * The app's only way into the Python engine (app/src/main/python/tspapp.py).
 * Calls run one at a time on a single thread, because the engine keeps the open picture and
 * the last drawing between calls (the network calls to CNCjs are the exception, see below). Settings travel as the engine's own JSON;
 * Kotlin never holds a default or a machine value.
 */
class Engine(private val context: Context) {
  private val thread: ExecutorCoroutineDispatcher =
    Executors.newSingleThreadExecutor { r -> Thread(r, "engine") }.asCoroutineDispatcher()
  private var module: PyObject? = null

  suspend fun fields() = call("fields")
  suspend fun translations(lang: String) = call("translations", lang)
  suspend fun board(settings: JSONObject) = call("board", settings.toString())
  suspend fun check(settings: JSONObject) = call("check", settings.toString())
  suspend fun machineProfiles() = call("machine_profiles")
  suspend fun applyProfile(key: String, settings: JSONObject) = call("apply_profile", key, settings.toString())
  suspend fun openPicture(path: String) = call("open_picture", path, cacheDir())
  suspend fun setEdits(edits: JSONObject) = call("set_edits", edits.toString())
  suspend fun cutOut() = call("cut_out")
  suspend fun editView() = call("edit_view", cacheDir())
  // Network calls: they never touch the open drawing, so they run beside the engine thread
  // and a slow CNCjs does not hold up previews.
  suspend fun plotterStatus(url: String, secret: String) = call("plotter_status", url, secret, on = Dispatchers.IO)
  suspend fun simTime(received: Int, loadedName: String, name: String) = call("sim_time", received, loadedName, name)
  suspend fun sendToPlotter(url: String, secret: String, gcodePath: String, settings: JSONObject) =
    call("send_to_plotter", url, secret, gcodePath, settings.toString(), on = Dispatchers.IO)
  suspend fun simulate() = call("simulate", cacheDir())
  suspend fun longJumps() = call("long_jumps")
  suspend fun prepState() = call("prep_state")
  suspend fun saveProject(path: String, settings: JSONObject) = call("save_project", path, settings.toString())
  suspend fun openProject(path: String) = call("open_project", path, cacheDir())
  suspend fun suggest(settings: JSONObject) = call("suggest", settings.toString())
  suspend fun preview(settings: JSONObject, quick: Boolean, cancel: CancelToken?) =
    call("preview", settings.toString(), cacheDir(), if (quick) "quick" else "draft", cancel)
  suspend fun generate(settings: JSONObject, progress: ProgressSink?, cancel: CancelToken?) =
    call("generate", settings.toString(), progress, cancel, cacheDir())
  suspend fun styles() = call("styles")
  suspend fun advise() = call("advise")
  suspend fun stylePreview(key: String, settings: JSONObject, cancel: CancelToken?) =
    call("style_preview", key, settings.toString(), cacheDir(), cancel)
  suspend fun photoOnPaper(settings: JSONObject) = call("photo_on_paper", settings.toString(), cacheDir())
  suspend fun export(outDir: String, name: String = "", settings: JSONObject? = null) =
    call("export", outDir, name, settings?.toString())

  suspend fun exportSvg(outDir: String, name: String = "") = call("export_svg", outDir, name, null)
  /** Free the placed dot sets the engine keeps for speed (Android is short of memory). */
  suspend fun clearCaches() = call("clear_caches")
  /** The dots of the last drawing, kept next to its project so a restyle skips placing them. */
  suspend fun saveDots(path: String) = call("save_dots", path)
  suspend fun loadDots(path: String) = call("load_dots", path)

  private fun cacheDir() = context.cacheDir.absolutePath

  @Synchronized private fun mod(): PyObject = module ?: run {
    if (!Python.isStarted()) Python.start(AndroidPlatform(context.applicationContext))
    Python.getInstance().getModule("tspapp").also { module = it }
  }

  private suspend fun call(name: String, vararg args: Any?, on: CoroutineDispatcher = thread): EngineResult = withContext(on) {
    val json = try {
      JSONObject(mod().callAttr(name, *args).toString())
    } catch (e: Throwable) {     // only if the facade itself breaks; it normally answers in JSON
      return@withContext EngineResult.Error("${e.javaClass.simpleName}: ${e.message}")
    }
    when (json.optString("status")) {
      "ok" -> EngineResult.Ok(json)
      "cancelled" -> EngineResult.Cancelled
      else -> {
        json.optString("trace").takeIf { it.isNotEmpty() }?.let(CrashLog::noteEngineError)
        EngineResult.Error(json.optString("message", "Unknown engine error"))
      }
    }
  }
}
