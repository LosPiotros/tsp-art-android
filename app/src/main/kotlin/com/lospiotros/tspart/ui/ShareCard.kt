package com.lospiotros.tspart.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import com.lospiotros.tspart.tr
import org.json.JSONObject
import java.io.File

/**
 * A picture to show off a drawing: the drawing big, below it the photo it came from and a few
 * numbers. 1080 x 1350 (4:5, fits most feeds). Written to [dir]/card.png.
 */
fun makeShareCard(dir: File, drawing: String, photo: String?, info: JSONObject, style: String): File {
  val w = 1080; val h = 1350; val pad = 48f
  val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
  val c = Canvas(bmp)
  c.drawColor(0xFFF4F1EA.toInt())
  val ink = 0xFF1F2A44.toInt()
  val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

  // the drawing on its white sheet
  val bottom = 330f
  load(drawing, 1600)?.let { d -> fit(c, d, RectF(pad, pad, w - pad, h - bottom), paint, sheet = true) }

  // the photo, small, bottom left
  val box = RectF(pad, h - bottom + 36f, pad + 230f, h - pad)
  photo?.let { load(it, 500) }?.let { p -> fit(c, p, box, paint, sheet = false) }

  // the numbers
  val x = box.right + 40f
  var y = box.top + 46f
  paint.color = ink
  paint.typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD); paint.textSize = 46f
  c.drawText("TSP Unbroken", x, y, paint)
  paint.typeface = Typeface.DEFAULT; paint.textSize = 32f
  val lines = listOf(
    style,
    "%,d ".format(info.optInt("stipples")) + tr("dots") + " · " + info.optDouble("line_length_m") + " m",
    tr("Plot time") + " ≈ " + info.optInt("estimated_plot_min") + " min",
    info.optString("drawing_size_mm") + " mm",
  )
  for (line in lines) { y += 52f; c.drawText(line, x, y, paint) }

  dir.mkdirs()
  val out = File(dir, "card.png")
  out.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
  bmp.recycle()
  return out
}

private fun load(path: String, maxSide: Int): Bitmap? {
  val file = path.substringBefore('?')
  val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
  BitmapFactory.decodeFile(file, o)
  if (o.outWidth <= 0) return null
  var s = 1
  while (maxOf(o.outWidth, o.outHeight) / (s * 2) >= maxSide) s *= 2
  return BitmapFactory.decodeFile(file, BitmapFactory.Options().apply { inSampleSize = s })
}

/** Draws [b] as large as fits in [box], centred; a sheet gets a white card with a soft edge. */
private fun fit(c: Canvas, b: Bitmap, box: RectF, paint: Paint, sheet: Boolean) {
  val k = minOf(box.width() / b.width, box.height() / b.height)
  val dw = b.width * k; val dh = b.height * k
  val r = RectF(box.centerX() - dw / 2, box.centerY() - dh / 2, box.centerX() + dw / 2, box.centerY() + dh / 2)
  if (sheet) {
    paint.color = 0x22000000; c.drawRoundRect(RectF(r.left + 4, r.top + 8, r.right + 4, r.bottom + 8), 10f, 10f, paint)
    paint.color = 0xFFFFFFFF.toInt(); c.drawRoundRect(r, 10f, 10f, paint)
  }
  c.drawBitmap(b, Rect(0, 0, b.width, b.height), r, paint)
  b.recycle()
}
