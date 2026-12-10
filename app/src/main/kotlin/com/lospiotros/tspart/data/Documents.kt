package com.lospiotros.tspart.data

import android.content.ContentResolver
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

private const val TAG = "TSPApp"

/** Pictures and projects the user picks or saves through Android's document screens. Python
 *  cannot read content:// addresses, so documents are copied into the app and out again. */
class Documents(private val resolver: ContentResolver) {
  /** The document's name without extension, or null: the photo picker hides real file names
   *  and reports only a number. */
  fun displayName(uri: Uri): String? =
    resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
      ?.use { c -> if (c.moveToFirst()) c.getString(0)?.substringBeforeLast('.') else null }
      ?.takeUnless { it.isBlank() || it.all(Char::isDigit) }

  /** Copy a picked document into the app. False when it can't be read (not downloaded, no access...). */
  suspend fun copyIn(uri: Uri, to: File): Boolean = withContext(Dispatchers.IO) {
    runCatching {
      val input = resolver.openInputStream(uri) ?: error("no stream")
      input.use { i -> to.outputStream().use { i.copyTo(it) } }
    }.onFailure { Log.w(TAG, "copy in failed: $uri", it) }.isSuccess
  }

  suspend fun copyOut(from: File, uri: Uri): Boolean = withContext(Dispatchers.IO) {
    runCatching {
      val out = resolver.openOutputStream(uri, "wt") ?: error("no stream")
      out.use { o -> from.inputStream().use { it.copyTo(o) } }
    }.onFailure { Log.w(TAG, "copy out failed: $uri", it) }.isSuccess
  }
}
