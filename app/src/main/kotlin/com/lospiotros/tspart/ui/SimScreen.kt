package com.lospiotros.tspart.ui

import com.lospiotros.tspart.tr
import android.graphics.Paint
import android.graphics.Path
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.lospiotros.tspart.AppViewModel
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.max
import kotlin.math.min
import com.lospiotros.tspart.data.Feature

/** The exported line: x, y (paper mm), t (s) per point, plus the chunked paths for drawing. */
class SimData(val x: FloatArray, val y: FloatArray, val t: FloatArray, val paperW: Float, val paperH: Float,
              val penMm: Float) {
  val n get() = t.size
  val seconds get() = if (n == 0) 0f else t[n - 1]
  /** Whole chunks are drawn from cached paths; only the chunk at the pen is rebuilt each frame. */
  val chunk = max(500, n / 200)
  val paths: List<Path> = (0 until n - 1 step chunk).map { s ->
    Path().apply { moveTo(x[s], y[s]); for (i in s + 1..min(s + chunk, n - 1)) lineTo(x[i], y[i]) }
  }
  /** Index of the last point the pen has reached at time [sec]. */
  fun indexAt(sec: Float): Int {
    var lo = 0; var hi = n - 1
    while (lo < hi) { val m = (lo + hi + 1) / 2; if (t[m] <= sec) lo = m else hi = m - 1 }
    return lo
  }

  companion object {
    fun read(path: String, paperW: Float, paperH: Float, penMm: Float): SimData {
      val b = ByteBuffer.wrap(File(path).readBytes()).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer()
      val n = b.remaining() / 3
      val x = FloatArray(n); val y = FloatArray(n); val t = FloatArray(n)
      for (i in 0 until n) { x[i] = b.get(); y[i] = b.get(); t[i] = b.get() }
      return SimData(x, y, t, paperW, paperH, penMm)
    }
  }
}

fun clock(sec: Float): String {
  val s = sec.toInt()
  return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
}

private val SPEEDS = listOf(10, 60, 300, 1000)
private const val FOLLOW_MS = 3000L        // how often "Follow the plotter" asks CNCjs, as on the PC

/** "Watch it plot": replays the exported line at the plotter's own pace; pinch to zoom. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SimScreen(vm: AppViewModel, onClose: () -> Unit) {
  BackHandler(onBack = onClose)
  LaunchedEffect(Unit) { vm.loadSim() }
  val d = vm.sim
  var t by remember(d) { mutableFloatStateOf(d?.seconds ?: 0f) }    // start on the finished drawing
  var playing by remember { mutableStateOf(false) }
  var speed by remember { mutableIntStateOf(300) }
  val z = remember { ZoomState(maxZoom = 40f) }
  LaunchedEffect(playing, speed, d) {
    if (!playing || d == null) return@LaunchedEffect
    if (t >= d.seconds) t = 0f
    var last = withFrameNanos { it }
    while (playing) {
      val now = withFrameNanos { it }
      t = min(d.seconds, t + (now - last) / 1e9f * speed); last = now
      if (t >= d.seconds) playing = false
    }
  }
  // Follow the plotter (read only): ask CNCjs every few seconds while this screen is open
  var follow by remember { mutableStateOf(false) }
  var followText by remember { mutableStateOf("") }
  LaunchedEffect(follow, d) {
    if (!follow || d == null) { followText = ""; return@LaunchedEffect }
    while (true) {
      val (text, sec) = vm.followPlotter()
      followText = text
      if (sec != null) { playing = false; t = min(sec, d.seconds) }
      delay(FOLLOW_MS)
    }
  }
  val ink = MaterialTheme.colorScheme.primary
  val pen = MaterialTheme.colorScheme.error
  Scaffold(topBar = {
    CenterAlignedTopAppBar(
      title = { Text(tr("Watch it plot"), style = MaterialTheme.typography.titleLarge) },
      navigationIcon = { TextButton(onClick = onClose) { Text(tr("Done")) } },
    )
  }) { inner ->
    Column(Modifier.padding(inner).fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Surface(Modifier.fillMaxWidth().weight(1f), shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow) {
        if (d == null) {
          Row(horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator()
          }
        } else {
          val inkPaint = remember(ink) { Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = ink.toArgb(); strokeJoin = Paint.Join.ROUND; strokeCap = Paint.Cap.ROUND } }
          val penPaint = remember(pen) { Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pen.toArgb() } }
          val part = remember { Path() }
          Canvas(Modifier.fillMaxSize()
            .semantics { contentDescription = tr("Drawing, %d percent plotted. Pinch to zoom.").format((100 * t / max(d.seconds, 1f)).toInt()) }
            .zoomGestures(z)) {
            // screen = (paper * fit + centre) * zoom + pan
            val zoom = z.zoom; val pan = z.pan
            val fit = min(size.width / d.paperW, size.height / d.paperH) * 0.96f
            val k = fit * zoom
            val ox = (size.width - d.paperW * fit) / 2 * zoom + pan.x
            val oy = (size.height - d.paperH * fit) / 2 * zoom + pan.y
            drawIntoCanvas { c ->
              val nc = c.nativeCanvas
              nc.save(); nc.translate(ox, oy); nc.scale(k, k)
              nc.drawRect(0f, 0f, d.paperW, d.paperH, Paint().apply { color = Color.White.toArgb() })
              inkPaint.strokeWidth = max(d.penMm, 1.2f / k)
              val idx = d.indexAt(t)
              val full = idx / d.chunk
              for (i in 0 until min(full, d.paths.size)) nc.drawPath(d.paths[i], inkPaint)
              val s = full * d.chunk
              if (s < idx) {
                part.rewind(); part.moveTo(d.x[s], d.y[s])
                for (i in s + 1..idx) part.lineTo(d.x[i], d.y[i])
                nc.drawPath(part, inkPaint)
              }
              if (t < d.seconds) nc.drawCircle(d.x[idx], d.y[idx], max(2f, 5f / k), penPaint)
              nc.restore()
            }
          }
        }
      }
      if (d != null) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Text("${clock(t)} / ${clock(d.seconds)}", style = MaterialTheme.typography.titleMedium.merge(Numbers),
            modifier = Modifier.weight(1f))
          Text("${(100 * t / max(d.seconds, 1f)).toInt()} %", style = MaterialTheme.typography.titleMedium.merge(Numbers))
        }
        Slider(value = t, onValueChange = { t = it; playing = false }, valueRange = 0f..max(d.seconds, 1f),
          modifier = Modifier.semantics { contentDescription = tr("Plot time") })
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
          Button(onClick = { playing = !playing }) { FitText(if (playing) tr("Pause") else tr("Play")) }
          SingleChoiceSegmentedButtonRow(Modifier.weight(1f)) {
            SPEEDS.forEachIndexed { i, sp ->
              SegmentedButton(selected = sp == speed, onClick = { speed = sp }, icon = {},
                shape = SegmentedButtonDefaults.itemShape(i, SPEEDS.size)) { FitText("${sp}×") }
            }
          }
        }
        if (vm.link.isSet && vm.ui.shown(Feature.Cncjs)) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            WithHelp(tr("Reads how far the plotter is from CNCjs every few seconds and moves the pen here to the same place. It never controls the plotter.")) {
              Text(tr("Follow the plotter"), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
            }
            Switch(checked = follow, onCheckedChange = { follow = it })
          }
          if (followText.isNotEmpty()) Hint(followText)
        }
        Hint(tr("Pinch to zoom, double-tap to see the whole sheet. The time is the plotter's own estimate."))
      }
    }
  }
}
