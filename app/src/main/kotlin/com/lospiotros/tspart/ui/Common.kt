package com.lospiotros.tspart.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import com.lospiotros.tspart.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The small capital heading above a group of settings. */
@Composable
fun SectionTitle(title: String) {
  Text(tr(title).uppercase(), style = MaterialTheme.typography.labelMedium,
    color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(bottom = 6.dp))
}

/**
 * A PNG the engine wrote, decoded off the UI thread and at most [maxSide] pixels on its long
 * side. `path` may end in "?stamp" (a new stamp means a new picture at the same path). While a
 * new picture loads, the previous one stays on screen.
 */
@Composable
fun rememberBitmap(path: String?, maxSide: Int = 2048): ImageBitmap? =
  produceState<ImageBitmap?>(null, path) {
    val file = path?.substringBefore('?') ?: run { value = null; return@produceState }
    value = withContext(Dispatchers.IO) { decode(file, maxSide) }
  }.value

private fun decode(file: String, maxSide: Int): ImageBitmap? {
  val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
  BitmapFactory.decodeFile(file, bounds)
  if (bounds.outWidth <= 0) return null
  var sample = 1
  while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
  return BitmapFactory.decodeFile(file, BitmapFactory.Options().apply { inSampleSize = sample })?.asImageBitmap()
}
