package com.lospiotros.tspart.system

import android.content.Context
import android.os.Build
import com.lospiotros.tspart.BuildConfig
import java.io.File

/** Keeps the last crash in a file so the next start can say what happened, together with the
 *  last unexpected engine (Python) error, which never reaches the crash handler. Nothing is
 *  sent anywhere: the user can share the report themselves. */
object CrashLog {
  /** The report from the last run, taken once at start (null when the app did not crash). */
  var lastReport: String? = null; private set
  private var engineErrors: File? = null

  /** "TSP Unbroken 0.6 (engine 1a2b3c4) on Android 15 (model)", the first line of every report. */
  val versionLine get() =
    "TSP Unbroken ${BuildConfig.VERSION_NAME} (engine ${BuildConfig.ENGINE_COMMIT.take(7)}) " +
      "on Android ${Build.VERSION.RELEASE} (${Build.MODEL})"

  fun install(context: Context) {
    val file = File(context.filesDir, "crash.txt")
    val engine = File(context.filesDir, "engine-error.txt").also { engineErrors = it }
    if (lastReport == null && file.isFile) {
      lastReport = runCatching {
        file.readText() + engine.takeIf { it.isFile }?.let { "\n\nLast engine error:\n" + it.readText() }.orEmpty()
      }.getOrNull()
      file.delete()
    }
    val previous = Thread.getDefaultUncaughtExceptionHandler()
    if (previous is Handler) return
    Thread.setDefaultUncaughtExceptionHandler(Handler(file, previous))
  }

  /** Keep the traceback of an unexpected engine error (only the last one) for the next report. */
  fun noteEngineError(trace: String) {
    val f = engineErrors ?: return
    runCatching { f.writeText(versionLine + "\n\n" + trace.take(8000)) }
  }

  fun dismiss() { lastReport = null }

  private class Handler(val file: File, val previous: Thread.UncaughtExceptionHandler?) : Thread.UncaughtExceptionHandler {
    override fun uncaughtException(t: Thread, e: Throwable) {
      runCatching {
        file.writeText(versionLine + "\nThread: ${t.name}\n\n" + e.stackTraceToString().take(20000))
      }
      previous?.uncaughtException(t, e)
    }
  }
}
