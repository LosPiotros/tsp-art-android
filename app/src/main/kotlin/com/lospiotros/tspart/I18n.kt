package com.lospiotros.tspart

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONObject
import java.util.Locale

/**
 * Interface language. The app is written in English; every text goes through tr(), which looks
 * the English text up in assets/i18n/<code>.json ({English: translated}). For Polish the PC
 * tool's own table (gui/i18n.py, when the build has it) fills any gap. A missing translation shows the English text, so
 * nothing ever breaks. Settings, keys, file names and G-code are never translated.
 *
 * The choice ("auto" = the phone's language) is kept in prefs and can change while the app
 * runs: [code] is Compose state, so every screen that called tr() redraws in the new language.
 */
object I18n {
  /** code to the language's own name, in menu order. */
  val LANGUAGES = linkedMapOf(
    "en" to "English", "zh" to "中文", "hi" to "हिन्दी", "es" to "Español",
    "fr" to "Français", "ar" to "العربية", "pt" to "Português", "pl" to "Polski",
  )

  /** The language in use (a key of LANGUAGES). */
  var code by mutableStateOf("en"); private set
  /** What the user picked: "auto" or a code. */
  var choice by mutableStateOf("auto"); private set
  val rtl get() = code == "ar"

  @Volatile private var table: Map<String, String> = emptyMap()
  @Volatile private var engine: Map<String, String> = emptyMap()
  private var context: Context? = null

  /** Called once at start: reads the saved choice and loads that language. */
  fun init(context: Context) {
    this.context = context.applicationContext
    val prefs = context.getSharedPreferences("tsp", Context.MODE_PRIVATE)
    select(prefs.getString("language", "auto") ?: "auto", save = false)
  }

  fun select(choice: String, save: Boolean = true) {
    val c = context ?: return
    val phone = Locale.getDefault().language
    val use = if (choice == "auto") phone.takeIf { it in LANGUAGES } ?: "en" else choice
    table = if (use == "en") emptyMap() else load(c, use)
    if (use != "pl") engine = emptyMap()
    this.choice = choice
    code = use
    if (save) c.getSharedPreferences("tsp", Context.MODE_PRIVATE).edit().putString("language", choice).apply()
  }

  /** The PC tool's Polish texts (only used while the language is Polish). */
  fun setEngineTexts(m: Map<String, String>) { if (code == "pl") engine = m }

  /**
   * Everyday words for a few engine terms (the engine keeps its own names; this only changes
   * what is shown). The technical name stays in the long-press help.
   */
  private val PLAIN = mapOf(
    "Brings out local detail (CLAHE)." to "Brings out small details in flat or dark areas.",
    "Tone curve" to "Grey to dots",
    "Gamma (set by hand)" to "By hand (Contrast slider)",
    "Ink-aware (pen width and dots)" to "Automatic (from pen width)",
    "White cutoff" to "Paper-white limit",
  )

  fun tr(s: String): String {
    if (s.isEmpty()) return s
    val plain = PLAIN[s]
    if (code == "en") return plain ?: s
    return plain?.let { table[it] } ?: table[s] ?: engine[s] ?: plain ?: s
  }

  private fun load(c: Context, lang: String): Map<String, String> = runCatching {
    val o = JSONObject(c.assets.open("i18n/$lang.json").bufferedReader().use { it.readText() })
    o.keys().asSequence().associateWith { o.getString(it) }
  }.getOrDefault(emptyMap())
}

fun tr(s: String) = I18n.tr(s)
