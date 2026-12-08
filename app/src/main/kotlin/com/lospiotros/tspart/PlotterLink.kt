package com.lospiotros.tspart

import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.lospiotros.tspart.engine.Engine
import com.lospiotros.tspart.engine.EngineResult
import org.json.JSONObject
import java.io.File

/**
 * Send to plotter (CNCjs). The address and secret are typed in by the user and kept only in the
 * app's private storage, in their own prefs file "cnc", which backups leave out
 * (res/xml/backup_rules.xml and data_extraction_rules.xml, switched on in the manifest).
 * Every safety check is the engine's (tspapp.send_to_plotter); this only shows the answers.
 */
class PlotterLink(private val engine: Engine, private val prefs: SharedPreferences) {
  var url by mutableStateOf(prefs.getString(URL, "") ?: ""); private set
  var secret by mutableStateOf(prefs.getString(SECRET, "") ?: ""); private set
  var status by mutableStateOf(""); private set
  var busy by mutableStateOf(false); private set
  val isSet get() = url.isNotBlank() && secret.isNotBlank()

  fun set(url: String, secret: String) {
    this.url = url.trim(); this.secret = secret.trim(); status = ""
    prefs.edit().putString(URL, this.url).putString(SECRET, this.secret).apply()
  }

  /** Ask CNCjs what the plotter is doing (read only). */
  suspend fun check() {
    busy = true; status = tr("Connecting...")
    status = try {
      when (val r = engine.plotterStatus(url, secret)) {
        is EngineResult.Ok -> describe(r.data)
        is EngineResult.Error -> r.message
        EngineResult.Cancelled -> ""
      }
    } finally { busy = false }
  }

  /** What CNCjs says right now (read only, one GET), or null when it cannot be reached. */
  suspend fun state(): JSONObject? = (engine.plotterStatus(url, secret) as? EngineResult.Ok)?.data

  /** Load a G-code file into CNCjs. Returns the message for the status line. */
  suspend fun send(gcode: File, settings: JSONObject): String {
    busy = true
    return try {
      when (val r = engine.sendToPlotter(url, secret, gcode.absolutePath, settings)) {
        is EngineResult.Ok -> tr("Loaded in CNCjs:") + " " + r.data.optString("name") + ". " + tr("Start it in CNCjs.")
        is EngineResult.Error -> r.message
        EngineResult.Cancelled -> ""
      }
    } finally { busy = false }
  }

  private fun describe(d: JSONObject): String {
    if (!d.optBoolean("connected")) return tr("CNCjs answers, but no plotter port is open.")
    return buildString {
      append(tr("Connected:")).append(" ").append(d.optString("port")).append(" · ")
      append(d.optString("machine").ifBlank { "?" })
      if (!d.isNull("m28")) append(" · \$28 ").append(d.optDouble("m28"))
      d.optJSONObject("progress")?.let { p ->
        append("\n").append(tr("Loaded:")).append(" ").append(p.optString("name"))
          .append(" (").append((100 * p.optDouble("fraction")).toInt()).append(" %, ").append(p.optString("state")).append(")")
      }
    }
  }

  private companion object {
    const val URL = "cnc_url"
    const val SECRET = "cnc_secret"
  }
}
