package com.lospiotros.tspart

import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.chaquo.python.Python
import com.chaquo.python.android.AndroidPlatform
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File

private const val TAG = "TSPSpeedTest"

/** Called from Python (speedtest.run) while the engine works. */
class Progress(private val onUpdate: (Float, String) -> Unit) {
  @Suppress("unused")
  fun onProgress(fraction: Double, text: String) = onUpdate(fraction.toFloat(), text)
}

class SpeedTestActivity : ComponentActivity() {
  private var status by mutableStateOf("Ready.")
  private var fraction by mutableFloatStateOf(0f)
  private var result by mutableStateOf("")
  private var busy by mutableStateOf(false)

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    setContent {
      MaterialTheme {
        Scaffold { inner ->
          Screen(Modifier.padding(inner).padding(16.dp))
        }
      }
    }
    // adb shell am start -n com.lospiotros.tspart/.SpeedTestActivity --ei autorun 30000
    val auto = intent.getIntExtra("autorun", 0)
    if (auto > 0 && savedInstanceState == null) start(auto, CoroutineScope(Dispatchers.Main))
    // adb shell am start -n com.lospiotros.tspart/.SpeedTestActivity --ei dump 30000
    // Saves files/stages.npz (tone map, dots, line) for comparing with the PC.
    val dump = intent.getIntExtra("dump", 0)
    if (dump > 0 && savedInstanceState == null) {
      CoroutineScope(Dispatchers.Default).launch {
        try {
          if (!Python.isStarted()) Python.start(AndroidPlatform(applicationContext))
          val out = File(filesDir, "stages.npz").absolutePath
          Python.getInstance().getModule("speedtest").callAttr("dump", dump, out)
          Log.i(TAG, "DUMPED $out")
        } catch (e: Throwable) {
          Log.e(TAG, "dump failed", e)
        }
      }
    }
  }

  @Composable
  private fun Screen(modifier: Modifier) {
    val scope = rememberCoroutineScope()
    Column(
      modifier.fillMaxSize().verticalScroll(rememberScrollState()),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text("TSP Art speed test", style = MaterialTheme.typography.headlineSmall)
      Text("Runs the desktop engine on a fixed test picture: dots, then the line. Nothing is saved.")
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (n in listOf(10_000, 30_000, 48_000)) {
          Button(onClick = { start(n, scope) }, enabled = !busy) { Text("%,d dots".format(n)) }
        }
      }
      if (busy) LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth())
      Text(status)
      if (result.isNotEmpty()) Text(result, fontFamily = FontFamily.Monospace)
    }
  }

  private fun start(dots: Int, scope: CoroutineScope) {
    if (busy) return
    busy = true
    fraction = 0f
    result = ""
    status = "Starting Python..."
    scope.launch {
      val text = withContext(Dispatchers.Default) {
        try {
          val t = SystemClock.elapsedRealtime()
          if (!Python.isStarted()) Python.start(AndroidPlatform(applicationContext))
          val startS = (SystemClock.elapsedRealtime() - t) / 1000.0
          val progress = Progress { f, s ->
            runOnUiThread { fraction = f; status = s }
          }
          val json = JSONObject(
            Python.getInstance().getModule("speedtest").callAttr("run", dots, progress).toString()
          )
          json.put("python_start_s", "%.1f".format(startS).toDouble())
          json.put("apk_mb", File(applicationInfo.sourceDir).length() / 1_048_576)
          json.put("device", "${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}")
          json.put("android", android.os.Build.VERSION.RELEASE)
          json.toString(2)
        } catch (e: Throwable) {
          Log.e(TAG, "speed test failed", e)
          "FAILED: $e"
        }
      }
      // One line in logcat so a run on the emulator can be read with adb.
      Log.i(TAG, "RESULT " + text.replace("\n", " "))
      result = text
      status = if (text.startsWith("FAILED")) "Failed." else "Done."
      busy = false
    }
  }
}
