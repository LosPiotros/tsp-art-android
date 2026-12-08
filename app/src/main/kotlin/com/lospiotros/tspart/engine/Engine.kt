package com.lospiotros.tspart.engine

import android.content.Context
import com.chaquo.python.PyObject
import com.chaquo.python.Python
import com.chaquo.python.android.AndroidPlatform
import kotlinx.coroutines.ExecutorCoroutineDispatcher
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/** Cancel flag the engine reads with cancel.is_set() (Python name, so no Kotlin style). */
class CancelToken {
  private val flag = AtomicBoolean(false)
  fun cancel() = flag.set(true)
  @Suppress("FunctionName", "unused")
  fun is_set(): Boolean = flag.get()
}

/** Progress the engine reports (already throttled to 10/s by tspapp.py). */
fun interface ProgressSink {
  fun onProgress(fraction: Double, text: String)
}

/** Result of one engine call: Ok(data), Cancelled, or Error(message in the engine's words). */
sealed interface EngineResult {
  data class Ok(val data: JSONObject) : EngineResult
  data object Cancelled : EngineResult
  data class Error(val message: String) : EngineResult
}

/**
 * The app's only way into the Python engine (app/src/main/python/tspapp.py).
 * All calls run one at a time on a single thread, because the engine keeps the open
 * picture and the last drawing between calls. Settings travel as the engine's own JSON;
 * Kotlin never holds a default or a machine value.
 */
class Engine(private val context: Context) {
  private val thread: ExecutorCoroutineDispatcher =
    Executors.newSingleThreadExecutor { r -> Thread(r, "engine") }.asCoroutineDispatcher()
  private var module: PyObject? = null

  /** Call at app start so the first real call does not wait for Python. */
  suspend fun warmUp() = withContext(thread) { mod(); Unit }

  suspend fun defaults() = call("defaults")
  suspend fun fields() = call("fields")
  suspend fun translations(lang: String) = call("translations", lang)
  suspend fun board(settings: JSONObject) = call("board", settings.toString())
  suspend fun check(settings: JSONObject) = call("check", settings.toString())
  suspend fun openPicture(path: String) = call("open_picture", path, cacheDir())
  suspend fun setEdits(edits: JSONObject) = call("set_edits", edits.toString())
  suspend fun cutOut() = call("cut_out")
  suspend fun editView() = call("edit_view", cacheDir())
  suspend fun plotterStatus(url: String, secret: String) = call("plotter_status", url, secret)
  suspend fun sendToPlotter(url: String, secret: String, name: String, settings: JSONObject) =
    call("send_to_plotter", url, secret, name, settings.toString())
  suspend fun simulate() = call("simulate", cacheDir())
  suspend fun saveProject(path: String, settings: JSONObject) = call("save_project", path, settings.toString())
  suspend fun openProject(path: String) = call("open_project", path, cacheDir())
  suspend fun suggest(settings: JSONObject) = call("suggest", settings.toString())
  suspend fun preview(settings: JSONObject, quick: Boolean, cancel: CancelToken?) =
    call("preview", settings.toString(), cacheDir(), if (quick) "quick" else "draft", cancel)
  suspend fun generate(settings: JSONObject, progress: ProgressSink?, cancel: CancelToken?) =
    call("generate", settings.toString(), progress, cancel, cacheDir())
  suspend fun export(outDir: String, name: String = "", settings: JSONObject? = null) =
    call("export", outDir, name, settings?.toString())

  private fun cacheDir() = context.cacheDir.absolutePath

  private fun mod(): PyObject = module ?: run {
    if (!Python.isStarted()) Python.start(AndroidPlatform(context.applicationContext))
    Python.getInstance().getModule("tspapp").also { module = it }
  }

  private suspend fun call(name: String, vararg args: Any?): EngineResult = withContext(thread) {
    val json = try {
      JSONObject(mod().callAttr(name, *args).toString())
    } catch (e: Throwable) {     // only if the facade itself breaks; it normally answers in JSON
      return@withContext EngineResult.Error("${e.javaClass.simpleName}: ${e.message}")
    }
    when (json.optString("status")) {
      "ok" -> EngineResult.Ok(json)
      "cancelled" -> EngineResult.Cancelled
      else -> EngineResult.Error(json.optString("message", "Unknown engine error"))
    }
  }
}
