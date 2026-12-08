package com.lospiotros.tspart

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.Log
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Debug builds only (release has an empty twin in src/release). A run without taps:
 *   adb shell am start -n com.lospiotros.tspart/.MainActivity --ei smoke 2000 [--ei cancel_ms 3000]
 * draws a test circle with that many dots, optionally cancels, exports, and logs each step (tag TSPApp).
 */
object DebugTools {
  private const val TAG = "TSPApp"

  fun onStart(vm: AppViewModel, intent: Intent) {
    val dots = intent.getIntExtra("smoke", 0)
    if (dots > 0) smoke(vm, dots, intent.getIntExtra("cancel_ms", 0).toLong())
  }

  private fun smoke(vm: AppViewModel, dots: Int, cancelAfterMs: Long) = vm.viewModelScope.launch {
    while (!vm.ready) delay(100)
    val f = File(vm.getApplication<android.app.Application>().cacheDir, "smoke.png")
    withContext(Dispatchers.IO) {
      val b = Bitmap.createBitmap(300, 400, Bitmap.Config.ARGB_8888)
      Canvas(b).apply {
        drawColor(Color.WHITE)
        drawCircle(150f, 200f, 110f, Paint().apply { color = Color.DKGRAY })
      }
      f.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
    vm.openFile(f)
    vm.change("stipples", dots)
    while (vm.previewing) delay(100)
    Log.i(TAG, "SMOKE preview=${vm.preview != null}")
    val job = vm.generate()
    if (cancelAfterMs > 0) {
      delay(cancelAfterMs)
      val t = System.currentTimeMillis()
      vm.cancel()
      job.join()
      Log.i(TAG, "SMOKE cancel took ${System.currentTimeMillis() - t} ms")
    }
    job.join()
    Log.i(TAG, "SMOKE generate status='${vm.status}' info=${vm.info}")
    val files = vm.export()
    Log.i(TAG, "SMOKE export files=${files?.joinToString { it.name }} status='${vm.status}'")
  }
}
