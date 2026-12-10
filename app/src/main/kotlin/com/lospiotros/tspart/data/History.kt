package com.lospiotros.tspart.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import org.json.JSONObject
import java.io.File

/** One line style as the style picker shows it (from tspapp.styles / engine.fields.styles). */
data class StyleInfo(val key: String, val name: String, val description: String, val group: String, val groupTitle: String) {
  companion object {
    fun from(o: JSONObject) = StyleInfo(o.getString("key"), o.getString("name"), o.optString("description"),
      o.getString("group"), o.getString("group_title"))
  }
}

/** One past drawing: its project file, a thumbnail and a few facts for the list. */
data class HistoryEntry(val dir: File, val name: String, val style: String, val dots: Int, val minutes: Int, val time: Long) {
  val project get() = File(dir, "drawing.tspart")
  val thumb get() = File(dir, "thumb.png")
}

/**
 * Past drawings, newest first, in filesDir/history/<time>/ (project, thumbnail, meta.json).
 * Each is a full .tspart project, so opening one brings back the photo, its edits, the
 * settings and the line. At most [LIMIT] are kept; the oldest go first.
 */
class History(private val root: File) {
  fun entries(): List<HistoryEntry> = (root.listFiles() ?: emptyArray())
    .filter { it.isDirectory && File(it, "drawing.tspart").isFile }
    .mapNotNull { d ->
      runCatching {
        val m = JSONObject(File(d, "meta.json").readText())
        HistoryEntry(d, m.optString("name"), m.optString("style"), m.optInt("dots"), m.optInt("minutes"), m.optLong("time"))
      }.getOrNull()
    }
    .sortedByDescending { it.time }

  /** A new folder for an entry; the caller writes drawing.tspart into it, then calls [finish]. */
  fun newDir(): File = File(root, System.currentTimeMillis().toString()).apply { mkdirs() }

  fun finish(dir: File, drawingPng: File?, name: String, style: String, dots: Int, minutes: Int) {
    drawingPng?.let { thumbnail(it, File(dir, "thumb.png")) }
    File(dir, "meta.json").writeText(JSONObject().put("name", name).put("style", style).put("dots", dots)
      .put("minutes", minutes).put("time", System.currentTimeMillis()).toString())
    entries().drop(LIMIT).forEach { it.dir.deleteRecursively() }
  }

  fun delete(e: HistoryEntry) { e.dir.deleteRecursively() }

  private fun thumbnail(from: File, to: File) {
    val b = BitmapFactory.decodeFile(from.absolutePath, BitmapFactory.Options().apply { inSampleSize = 4 }) ?: return
    val k = THUMB.toFloat() / maxOf(b.width, b.height)
    val t = if (k < 1) Bitmap.createScaledBitmap(b, (b.width * k).toInt().coerceAtLeast(1), (b.height * k).toInt().coerceAtLeast(1), true) else b
    to.outputStream().use { t.compress(Bitmap.CompressFormat.PNG, 90, it) }
  }

  companion object {
    const val LIMIT = 15
    const val THUMB = 320
  }
}
