package com.lospiotros.tspart.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.lospiotros.tspart.AppViewModel
import com.lospiotros.tspart.data.Feature
import com.lospiotros.tspart.tr
import kotlin.math.cos
import kotlin.math.sin

// ---------------------------------------------------------------- the drawing

/**
 * The sheet of paper: the preview or the drawing, the photo, or both with a slider between them.
 * While Generate runs the dots appear on it as the engine places them. Pinch or double tap to zoom.
 */
@Composable
internal fun Drawing(vm: AppViewModel, modifier: Modifier, onExpand: () -> Unit) {
  var mode by rememberSaveable { mutableStateOf(0) }            // 0 drawing, 1 photo, 2 compare
  var split by rememberSaveable { mutableFloatStateOf(0.5f) }
  val canCompare = vm.info != null && vm.photoOnPaper != null && vm.ui.shown(Feature.SharePicture)
  val shown = if (mode == 2 && !canCompare) 0 else mode
  val photo = vm.photoOnPaper ?: vm.picture
  val live = vm.liveDots
  val main = if (shown == 1 || vm.preview == null || live != null) photo else vm.preview
  val bmp = rememberBitmap(main)
  val photoBmp = rememberBitmap(if (shown == 2 || live != null) photo else null)
  val ink = Color(0xFF1F2A44)
  val z = remember { ZoomState() }
  Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
    BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
      val ratio = bmp?.let { it.width.toFloat() / it.height } ?: 0.707f
      val w = minOf(maxWidth, maxHeight * ratio)
      Box(
        Modifier.size(w, w / ratio).shadow(10.dp, RoundedCornerShape(6.dp)).clip(RoundedCornerShape(6.dp))
          .background(Color.White)
          .pointerInput(shown, z) {
            if (shown != 2) return@pointerInput
            // one finger on an unzoomed sheet moves the line between photo and drawing
            awaitEachGesture {
              awaitFirstDown(requireUnconsumed = false)
              if (z.zoomed) return@awaitEachGesture
              while (true) {
                val e = awaitPointerEvent()
                val p = e.changes.firstOrNull() ?: break
                if (e.changes.count { it.pressed } != 1) break
                split = ((p.position.x - z.pan.x) / z.zoom / size.width).coerceIn(0f, 1f)
                p.consume()
              }
            }
          }
          .zoomGestures(z),
        contentAlignment = Alignment.Center,
      ) {
        Box(Modifier.fillMaxSize().zoomed(z)) {
          if (live != null) {
            photoBmp?.let { Image(it, null, contentScale = ContentScale.Fit, alpha = 0.18f, modifier = Modifier.fillMaxSize()) }
            Canvas(Modifier.fillMaxSize()) {
              val pts = ArrayList<Offset>(live.size / 2)
              for (i in 0 until live.size / 2) pts.add(Offset(live[2 * i] * size.width, live[2 * i + 1] * size.height))
              drawPoints(pts, PointMode.Points, ink, strokeWidth = 1.6.dp.toPx() / z.zoom, cap = StrokeCap.Round)
            }
          } else {
            if (bmp != null) Image(bmp, tr("Your drawing"), contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
            // long straight moves drawn in red, so they can be seen before plotting (preview only)
            val jl = vm.jumps
            if (shown == 0 && jl != null && jl.isNotEmpty() && vm.ui.showJumps && bmp != null) {
              val red = Color(0xFFD32F2F)
              Canvas(Modifier.fillMaxSize()) {
                // the picture is fitted into the box keeping its shape
                val r = bmp.width.toFloat() / bmp.height
                val w = minOf(size.width, size.height * r); val h = w / r
                val ox = (size.width - w) / 2; val oy = (size.height - h) / 2
                for (i in 0 until jl.size / 4) {
                  drawLine(red, Offset(ox + jl[4 * i] * w, oy + jl[4 * i + 1] * h), Offset(ox + jl[4 * i + 2] * w, oy + jl[4 * i + 3] * h),
                    strokeWidth = 2.dp.toPx() / z.zoom, cap = StrokeCap.Round)
                }
              }
            }
            if (shown == 2 && photoBmp != null) {
              Image(photoBmp, tr("Photo"), contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize()
                .drawWithContent { clipRect(right = size.width * split) { this@drawWithContent.drawContent() } })
              Canvas(Modifier.fillMaxSize()) {
                val x = size.width * split
                drawLine(Color.White, Offset(x, 0f), Offset(x, size.height), strokeWidth = 4.dp.toPx() / z.zoom)
                drawLine(ink, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1.5.dp.toPx() / z.zoom)
              }
            }
          }
        }
        if (vm.previewBusy && shown != 1 && live == null) {
          CircularProgressIndicator(Modifier.align(Alignment.TopEnd).padding(12.dp).size(22.dp), strokeWidth = 2.dp)
        }
        if (live == null) Box(Modifier.align(Alignment.TopStart).padding(4.dp)) {
          WithHelp(tr("Show the drawing on the whole screen, with pinch to zoom.")) {
            FilledTonalIconButton(onClick = onExpand, modifier = Modifier.size(48.dp)
              .semantics { contentDescription = tr("Full screen") }) { Text("⤢", style = MaterialTheme.typography.titleLarge) }
          }
        }
      }
    }
    Spacer(Modifier.height(8.dp))
    SingleChoiceSegmentedButtonRow {
      val labels = listOfNotNull(if (vm.info != null) tr("Drawing") else tr("Preview"), tr("Photo"),
        if (canCompare) tr("Compare") else null)
      labels.forEachIndexed { i, label ->
        SegmentedButton(selected = i == shown, onClick = { mode = i },
          shape = SegmentedButtonDefaults.itemShape(i, labels.size), icon = {}) { FitText(label) }
      }
    }
  }
}


/** The drawing (or photo) on the whole screen, pinch and double-tap to zoom. */
@Composable
internal fun FullScreenDrawing(vm: AppViewModel, onClose: () -> Unit) {
  Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
    val bmp = rememberBitmap(vm.preview ?: vm.photoOnPaper ?: vm.picture, maxSide = 4096)
    val z = remember { ZoomState(maxZoom = 12f) }
    Box(Modifier.fillMaxSize().background(Color.White).zoomGestures(z)) {
      Box(Modifier.fillMaxSize().zoomed(z)) {
        if (bmp != null) Image(bmp, tr("Your drawing"), contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
      }
      Button(onClick = onClose, modifier = Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(12.dp)) { Text(tr("Close")) }
      Text(tr("Pinch to zoom, double-tap to see the whole sheet."), color = Color.DarkGray,
        style = MaterialTheme.typography.bodySmall, modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(12.dp))
    }
  }
}

// ---------------------------------------------------------------- empty state

@Composable
internal fun EmptyState(modifier: Modifier, ready: Boolean, status: String, pick: () -> Unit, history: (() -> Unit)?) {
  Column(
    modifier.fillMaxSize().padding(28.dp),
    verticalArrangement = Arrangement.Center,
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Surface(shape = RoundedCornerShape(20.dp), color = Color.White, shadowElevation = 6.dp,
      modifier = Modifier.size(220.dp)) { Squiggle(Modifier.padding(22.dp)) }
    Spacer(Modifier.height(32.dp))
    Text(tr("One photo.\nOne continuous line."), style = MaterialTheme.typography.headlineMedium,
      textAlign = TextAlign.Center)
    Spacer(Modifier.height(12.dp))
    Text(
      tr("Pick a picture and TSP Unbroken turns it into a single unbroken line your pen plotter can draw."),
      style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(Modifier.height(28.dp))
    Button(onClick = pick, enabled = ready, modifier = Modifier.fillMaxWidth().height(52.dp)) {
      Text(if (ready) tr("Choose a photo") else tr("Getting ready..."))
    }
    if (ready && history != null) TextButton(onClick = history) { Text(tr("History...")) }
    if (!ready) {
      Spacer(Modifier.height(12.dp))
      // the very first start unpacks the engine, which takes a few seconds longer
      Text(tr("Getting the drawing engine ready. The first start after installing takes longer (about 10 s)."),
        style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
      Spacer(Modifier.height(6.dp))
      Text(status, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
  }
}

/** The app's mark: a wobbly spiral, drawn in ink on its white card. */
@Composable
private fun Squiggle(modifier: Modifier) {
  val ink = Color(0xFF1F2A44)
  Canvas(modifier.fillMaxSize()) {
    val c = Offset(size.width / 2, size.height / 2)
    val p = Path()
    var a = 0.0
    p.moveTo(c.x, c.y)
    while (a < 26 * Math.PI) {
      val r = (size.minDimension / 2) * (a / (26 * Math.PI)) * (1 + 0.08 * sin(a * 7))
      p.lineTo(c.x + (r * cos(a)).toFloat(), c.y + (r * sin(a)).toFloat())
      a += 0.09
    }
    drawPath(p, ink, style = Stroke(width = 2.2f, cap = StrokeCap.Round, join = StrokeJoin.Round))
  }
}
