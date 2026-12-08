package com.lospiotros.tspart

import android.content.Context
import android.os.Build
import java.io.File

/** Keeps the last crash in a file so the next start can say what happened. Nothing is sent
 *  anywhere: the user can share the report themselves. */
object CrashLog {
  /** The report from the last run, taken once at start (null when the app did not crash). */
  var lastReport: String? = null; private set

  fun install(context: Context) {
    val file = File(context.filesDir, "crash.txt")
    if (lastReport == null && file.isFile) {
      lastReport = runCatching { file.readText() }.getOrNull()
      file.delete()
    }
    val previous = Thread.getDefaultUncaughtExceptionHandler()
    if (previous is Handler) return
    Thread.setDefaultUncaughtExceptionHandler(Handler(file, previous))
  }

  fun dismiss() { lastReport = null }

  private class Handler(val file: File, val previous: Thread.UncaughtExceptionHandler?) : Thread.UncaughtExceptionHandler {
    override fun uncaughtException(t: Thread, e: Throwable) {
      runCatching {
        file.writeText("TSP Unbroken ${BuildConfig.VERSION_NAME} on Android ${Build.VERSION.RELEASE} (${Build.MODEL})\n" +
          "Thread: ${t.name}\n\n" + e.stackTraceToString().take(20000))
      }
      previous?.uncaughtException(t, e)
    }
  }
}
