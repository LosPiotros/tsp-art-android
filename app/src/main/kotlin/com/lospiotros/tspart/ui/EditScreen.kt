package com.lospiotros.tspart.ui

import com.lospiotros.tspart.tr
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.lospiotros.tspart.AppViewModel
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import org.json.JSONArray
import org.json.JSONObject
import com.lospiotros.tspart.data.Feature
import com.lospiotros.tspart.data.Field

private enum class Tool(val label: String) {
  Crop("Crop"), Subject("Subject"), Keep("Keep"), Remove("Remove");

  /** Translated each time it is shown, so a language change reaches it. */
  val help: String get() = when (this) {
    Crop -> tr("Drag across the photo to choose the part to draw.")
    Subject -> tr("Drag a box round the subject, then tap Remove background.")
    Keep -> tr("Paint over parts the cut-out lost.")
    Remove -> tr("Paint over background the cut-out kept.")
  }
}

private const val BRUSH = 0.025   // default brush radius, fraction of the longer side

private fun tone(key: String, label: String, lo: Double, hi: Double, help: String) =
  Field(key, label, "photo", "int", lo, hi, 1.0, "", help, emptyList(), false).translated()

private val TONE get() = listOf(
  tone("brightness", tr("Brightness"), -50.0, 50.0, tr("Lighter or darker before the dots are placed.")),
  tone("contrast", tr("Contrast"), -50.0, 50.0, tr("More or less difference between light and dark.")),
  tone("sharpen", tr("Sharpen"), 0.0, 100.0, tr("Crisper edges, eyes and hair.")),
  tone("black", tr("Black point"), 0.0, 50.0, tr("This much grey and darker becomes full black.")),
  tone("white", tr("White point"), 50.0, 100.0, tr("This much grey and lighter becomes paper white.")),
)
private val SOFT get() = tone("soft", tr("Soft edge"), 0.0, 100.0, tr("Fade the cut-out edge instead of a hard line."))

/** Photo editing: crop, turn, mirror, background removal with brushes, tone. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditScreen(vm: AppViewModel, startTool: String? = null, onClose: () -> Unit) {
  BackHandler(onBack = onClose)
  LaunchedEffect(Unit) { vm.refreshEditView() }
  val cutoutOn = vm.ui.shown(Feature.Cutout)
  var tool by rememberSaveable { mutableStateOf(startTool?.let { runCatching { Tool.valueOf(it) }.getOrNull() } ?: Tool.Crop) }
  if (!cutoutOn && tool != Tool.Crop) tool = Tool.Crop
  val tools = if (cutoutOn) Tool.entries else listOf(Tool.Crop)
  var brush by rememberSaveable { mutableStateOf(BRUSH.toFloat()) }
  val p = vm.prep
  val snack = remember { SnackbarHostState() }
  UndoSnackbar(vm, snack)
  Scaffold(snackbarHost = { SnackbarHost(snack) }, topBar = {
    CenterAlignedTopAppBar(
      title = { Text(tr("Edit photo"), style = MaterialTheme.typography.titleLarge) },
      navigationIcon = { TextButton(onClick = onClose) { Text(tr("Done")) } },
    )
  }) { inner ->
    Column(
      Modifier.padding(inner).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      PhotoCanvas(vm, tool, brush.toDouble())
      if (vm.editBusy) LinearProgressIndicator(Modifier.fillMaxWidth())
      if (tools.size > 1) SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        tools.forEachIndexed { i, t ->
          SegmentedButton(selected = t == tool, onClick = { tool = t }, icon = {},
            modifier = Modifier.heightIn(min = 48.dp),
            shape = SegmentedButtonDefaults.itemShape(i, tools.size)) { WithHelp(t.help) { FitText(tr(t.label)) } }
        }
      }
      Note(tool.help)
      if (tool == Tool.Keep || tool == Tool.Remove) {
        // a bigger brush is easier for less steady hands
        FieldControl(Field("brush", tr("Brush size"), "photo", "float", 1.0, 8.0, 0.5, "%",
          tr("Bigger is easier to paint with; smaller follows edges closely."), emptyList(), false),
          (brush * 100).toDouble(), true) { brush = ((it as Number).toFloat() / 100f) }
      }
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        val rot = p.optInt("rotate", 0)
        OutlinedButton(onClick = { vm.edit(JSONObject().put("rotate", (rot + 90) % 360)) }, Modifier.weight(1f).heightIn(min = 48.dp)) { FitText(tr("Turn left")) }
        OutlinedButton(onClick = { vm.edit(JSONObject().put("rotate", (rot + 270) % 360)) }, Modifier.weight(1f).heightIn(min = 48.dp)) { FitText(tr("Turn right")) }
        OutlinedButton(onClick = { vm.edit(JSONObject().put("flip", !p.optBoolean("flip"))) }, Modifier.weight(1f).heightIn(min = 48.dp)) { FitText(tr("Mirror")) }
      }
      if (!p.isNull("crop") && p.has("crop")) {
        TextButton(onClick = { vm.edit(JSONObject().put("crop", JSONObject.NULL)) }) { Text(tr("Show the whole photo (no crop)")) }
      }
      if (!cutoutOn && vm.maskInUse) Note(tr("A background cut-out is in use. Background removal is switched off in Features..., so it cannot be changed here."))
      if (cutoutOn) Section("Background") {
        Button(onClick = { vm.cutOut() }, enabled = !vm.editBusy && !p.isNull("box") && p.has("box"),
          modifier = Modifier.fillMaxWidth()) { Text(if (vm.hasMask) tr("Find the subject again") else tr("Remove background")) }
        if (vm.hasMask) {
          FieldControl(Field("cutout", tr("Use the cut-out"), "photo", "bool", null, null, null, "",
            tr("Off draws the whole photo again."), emptyList(), false), p.optBoolean("cutout"), true) {
            vm.edit(JSONObject().put("cutout", it))
          }
          FieldControl(SOFT, p.optInt("soft"), true) { vm.edit(JSONObject().put("soft", it)) }
        }
        if (p.optJSONArray("strokes")?.length() ?: 0 > 0) {
          TextButton(onClick = { vm.editWithUndo(tr("Brush strokes cleared."), JSONObject().put("strokes", JSONArray())) }) { Text(tr("Clear brush strokes")) }
        }
      }
      Section("Tone") {
        for (f in TONE) FieldControl(f, p.optInt(f.key, if (f.key == "white") 100 else 0), true) {
          vm.edit(JSONObject().put(f.key, it))
        }
        TextButton(onClick = {
          vm.editWithUndo(tr("Tone reset."), JSONObject().put("brightness", 0).put("contrast", 0).put("sharpen", 0).put("black", 0).put("white", 100))
        }) { Text(tr("Reset tone")) }
      }
      Spacer(Modifier.height(24.dp))
    }
  }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
  Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
    Column(Modifier.padding(16.dp)) {
      SectionTitle(title)
      content()
    }
  }
}

private fun JSONObject.box(key: String): Rect? = optJSONArray(key)?.takeIf { it.length() == 4 }?.let {
  Rect(it.getDouble(0).toFloat(), it.getDouble(1).toFloat(), it.getDouble(2).toFloat(), it.getDouble(3).toFloat())
}

private fun Rect.norm() = Rect(minOf(left, right).coerceIn(0f, 1f), minOf(top, bottom).coerceIn(0f, 1f),
  maxOf(left, right).coerceIn(0f, 1f), maxOf(top, bottom).coerceIn(0f, 1f))

private fun Rect.json() = norm().let { JSONArray(listOf(it.left.toDouble(), it.top.toDouble(), it.right.toDouble(), it.bottom.toDouble())) }

@Composable
private fun PhotoCanvas(vm: AppViewModel, tool: Tool, brush: Double) {
  val path = vm.editView
  val bmp = rememberBitmap(path)
  val (w, h) = vm.editSize
  val ratio = w.toFloat() / h
  // the gesture being drawn, in fractions
  var dragBox by remember { mutableStateOf<Rect?>(null) }
  val dragStroke = remember { mutableStateListOf<Offset>() }
  val crop = vm.prep.box("crop")
  val box = vm.prep.box("box")
  val strokes = vm.prep.optJSONArray("strokes") ?: JSONArray()
  val keepC = Color(0xFF2E7D5B); val removeC = MaterialTheme.colorScheme.error
  val ink = MaterialTheme.colorScheme.primary
  Box(Modifier.fillMaxWidth().heightIn(max = 460.dp), contentAlignment = Alignment.Center) {
    Box(Modifier.aspectRatio(ratio, matchHeightConstraintsFirst = ratio < 1f)
      .semantics { contentDescription = tr("Photo.") + " " + tr(tool.help) }) {
      if (bmp != null) Image(bmp, null, Modifier.matchParentSize())
      Canvas(Modifier.matchParentSize().pointerInput(tool) {
        fun frac(o: Offset) = Offset((o.x / size.width).coerceIn(0f, 1f), (o.y / size.height).coerceIn(0f, 1f))
        detectDragGestures(
          onDragStart = { o ->
            val f = frac(o)
            if (tool == Tool.Crop || tool == Tool.Subject) dragBox = Rect(f, f) else { dragStroke.clear(); dragStroke.add(f) }
          },
          onDrag = { ch, _ ->
            val f = frac(ch.position)
            dragBox?.let { dragBox = Rect(it.left, it.top, f.x, f.y) }
            if (tool == Tool.Keep || tool == Tool.Remove) dragStroke.add(f)
            ch.consume()
          },
          onDragEnd = {
            dragBox?.norm()?.takeIf { it.width > 0.03f && it.height > 0.03f }?.let {
              vm.edit(JSONObject().put(if (tool == Tool.Crop) "crop" else "box", it.json()), redrawPhoto = tool != Tool.Crop)
            }
            dragBox = null
            if (dragStroke.isNotEmpty()) {
              val pts = JSONArray(dragStroke.map { JSONArray(listOf(it.x.toDouble(), it.y.toDouble())) })
              val all = JSONArray((vm.prep.optJSONArray("strokes") ?: JSONArray()).toString()).put(JSONArray(listOf(tool.name.lowercase(), brush, pts)))
              vm.edit(JSONObject().put("strokes", all), redrawPhoto = false)
              dragStroke.clear()
            }
          },
          onDragCancel = { dragBox = null; dragStroke.clear() },
        )
      }) {
        fun px(f: Offset) = Offset(f.x * size.width, f.y * size.height)
        val side = maxOf(size.width, size.height)
        // brush strokes, each with the brush size it was painted with
        fun drawStroke(kind: String, pts: List<Offset>, rad: Double = brush) {
          val r = (rad * side).toFloat()
          val c = (if (kind == "keep") keepC else removeC).copy(alpha = 0.45f)
          pts.zipWithNext { a, b -> drawLine(c, px(a), px(b), 2 * r, StrokeCap.Round) }
          pts.firstOrNull()?.let { drawCircle(c, r, px(it)) }
        }
        for (i in 0 until strokes.length()) {
          val s = strokes.getJSONArray(i); val a = s.getJSONArray(2)
          drawStroke(s.getString(0), List(a.length()) { a.getJSONArray(it).let { q -> Offset(q.getDouble(0).toFloat(), q.getDouble(1).toFloat()) } }, s.optDouble(1, BRUSH))
        }
        if (dragStroke.isNotEmpty()) drawStroke(tool.name.lowercase(), dragStroke.toList())
        // crop: dim what is left out
        val c = (if (tool == Tool.Crop) dragBox else null)?.norm() ?: crop?.norm()
        if (c != null) {
          val dim = Color.Black.copy(alpha = 0.45f)
          val tl = px(Offset(c.left, c.top)); val br = px(Offset(c.right, c.bottom))
          drawRect(dim, Offset.Zero, Size(size.width, tl.y))
          drawRect(dim, Offset(0f, br.y), Size(size.width, size.height - br.y))
          drawRect(dim, Offset(0f, tl.y), Size(tl.x, br.y - tl.y))
          drawRect(dim, Offset(br.x, tl.y), Size(size.width - br.x, br.y - tl.y))
          drawRect(Color.White, tl, Size(br.x - tl.x, br.y - tl.y), style = Stroke(2.5f))
        }
        // subject box
        val b = (if (tool == Tool.Subject) dragBox else null)?.norm() ?: box?.norm()
        if (b != null) {
          val tl = px(Offset(b.left, b.top)); val br = px(Offset(b.right, b.bottom))
          drawRect(ink, tl, Size(br.x - tl.x, br.y - tl.y),
            style = Stroke(3f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f))))
        }
      }
    }
  }
}
