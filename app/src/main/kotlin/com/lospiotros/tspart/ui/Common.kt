package com.lospiotros.tspart.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import com.lospiotros.tspart.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The small capital heading above a group of settings. */
@Composable
fun SectionTitle(title: String) {
  Text(tr(title).uppercase(), style = MaterialTheme.typography.labelMedium,
    color = MaterialTheme.colorScheme.primary,
    modifier = Modifier.padding(bottom = 6.dp).semantics { heading() })   // screen readers can jump between sections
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

/**
 * Zoom and pan of a picture: screen = content * zoom + pan (content origin at the box's top
 * left). Pan is kept so the content always covers the box. [size] is the box in pixels.
 */
class ZoomState(private val maxZoom: Float = 8f) {
  var zoom by mutableFloatStateOf(1f); private set
  var pan by mutableStateOf(Offset.Zero); private set
  var size = IntSize.Zero

  val zoomed get() = zoom > 1.01f

  /** Zoom by [factor] keeping [centre] (box pixels) still, then move by [move]. */
  fun change(factor: Float, centre: Offset, move: Offset = Offset.Zero) {
    val nz = (zoom * factor).coerceIn(1f, maxZoom)
    val p = centre - (centre - pan) * (nz / zoom) + move
    zoom = nz
    pan = Offset(p.x.coerceIn(size.width * (1 - nz), 0f), p.y.coerceIn(size.height * (1 - nz), 0f))
  }

  fun reset() { zoom = 1f; pan = Offset.Zero }

  /** Double tap: zoom in 3x at that point, or back to the whole picture. */
  fun toggle(at: Offset) = if (zoomed) reset() else change(3f / zoom, at)
}

/**
 * Pinch to zoom, two-finger or (once zoomed) one-finger pan, double tap to zoom in or out.
 * One finger on an unzoomed picture is left alone, so a scrolling screen still scrolls.
 */
fun Modifier.zoomGestures(z: ZoomState): Modifier = this
  .onSizeChanged { z.size = it }
  .pointerInput(z) {
    awaitEachGesture {
      awaitFirstDown(requireUnconsumed = false)
      do {
        val event = awaitPointerEvent()
        val fingers = event.changes.count { it.pressed }
        if (fingers >= 2 || (z.zoomed && fingers == 1)) {
          val factor = event.calculateZoom()
          val move = event.calculatePan()
          if (factor != 1f || move != Offset.Zero) {
            z.change(factor, event.calculateCentroid(useCurrent = true), move)
            event.changes.forEach { if (it.positionChanged()) it.consume() }
          }
        }
      } while (event.changes.any { it.pressed })
    }
  }
  .pointerInput(z) { detectTapGestures(onDoubleTap = { z.toggle(it) }) }

/** Shows the content zoomed and panned by [z] (use together with [zoomGestures]). */
fun Modifier.zoomed(z: ZoomState): Modifier = this.clipToBounds().graphicsLayer {
  transformOrigin = TransformOrigin(0f, 0f)
  scaleX = z.zoom; scaleY = z.zoom
  translationX = z.pan.x; translationY = z.pan.y
}
