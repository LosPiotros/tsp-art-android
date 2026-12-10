package com.lospiotros.tspart.plotter

import android.content.SharedPreferences
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.lospiotros.tspart.engine.Engine
import com.lospiotros.tspart.engine.EngineResult
import org.json.JSONObject
import java.io.File
import com.lospiotros.tspart.tr

/**
 * Send to plotter (CNCjs). The address and secret are typed in by the user and kept only in the
 * app's private storage, in their own prefs file "cnc", which backups leave out
 * (res/xml/backup_rules.xml and data_extraction_rules.xml, switched on in the manifest). The
 * secret is stored encrypted with a key in the Android Keystore ([SecretBox]).
 * Every safety check is the engine's (tspapp.send_to_plotter); this only shows the answers.
 */
class PlotterLink(private val engine: Engine, private val prefs: SharedPreferences) {
  var url by mutableStateOf(prefs.getString(URL, "") ?: ""); private set
  var secret by mutableStateOf(loadSecret()); private set
  var status by mutableStateOf(""); private set
  var busy by mutableStateOf(false); private set
  val isSet get() = url.isNotBlank() && secret.isNotBlank()

  fun set(url: String, secret: String) {
    this.url = url.trim(); this.secret = secret.trim(); status = ""
    prefs.edit().putString(URL, this.url).putString(SEALED, seal(this.secret)).remove(SECRET).apply()
  }

  /** The stored secret. One saved by an older version in plain text is encrypted on first read. */
  private fun loadSecret(): String {
    val plain = prefs.getString(SECRET, null)
    if (plain != null) {
      prefs.edit().putString(SEALED, seal(plain)).remove(SECRET).apply()
      return plain
    }
    return SecretBox.open(prefs.getString(SEALED, "") ?: "")
  }

  /** Encrypted, or "" when the Keystore refuses (the secret is then not kept and asked again). */
  private fun seal(s: String) = runCatching { SecretBox.seal(s) }.getOrDefault("")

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

  /** A message for the status line under the address (for example, the network search found nothing). */
  fun note(text: String) { status = text }

  companion object {
    private const val URL = "cnc_url"
    private const val SECRET = "cnc_secret"          // plain text, versions up to 0.5 (moved to SEALED)
    private const val SEALED = "cnc_secret_sealed"

    /**
     * The address and secret in a setup link, tspart://cncjs?url=<address>&secret=<secret>
     * (made into a QR code on the plotter's computer and scanned with the phone's camera), or
     * null when it is not one. Only http(s) addresses are taken.
     */
    fun parseSetup(uri: Uri): Pair<String, String>? {
      if (uri.scheme != "tspart" || uri.host != "cncjs") return null
      val url = uri.getQueryParameter("url")?.trim().orEmpty()
      val secret = uri.getQueryParameter("secret")?.trim().orEmpty()
      val scheme = url.substringBefore("://", "").lowercase()
      if (scheme !in setOf("http", "https") || url.length > 300 || secret.isEmpty() || secret.length > 300) return null
      return url to secret
    }
  }
}
