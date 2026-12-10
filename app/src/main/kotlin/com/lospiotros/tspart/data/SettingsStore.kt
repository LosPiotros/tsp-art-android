package com.lospiotros.tspart.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONObject

/**
 * The drawing, paper and plotter settings, and the saved presets.
 *
 * Defaults and field descriptions are the engine's. Only the values the user changed
 * ("overrides") are kept and saved, so a new engine default reaches the user unless they
 * changed that setting. Storage is passed in (read/write of a text by name), so this class has
 * no Android parts and is tested on the PC. It never calls the engine and never redraws.
 */
class SettingsStore(private val read: (String) -> String?, private val write: (String, String) -> Unit) {
  /** How each setting is shown (from tspapp.fields). */
  var fields by mutableStateOf(listOf<Field>()); private set
  private var defaults = JSONObject()
  private var overrides by mutableStateOf(JSONObject())
  var presets by mutableStateOf(mapOf<String, JSONObject>()); private set

  /** Called once the engine has answered: its defaults and fields, then what was saved. */
  fun load(engineDefaults: JSONObject, engineFields: List<Field>) {
    defaults = engineDefaults
    fields = engineFields
    overrides = parse(read(SETTINGS)) ?: JSONObject()
    presets = parse(read(PRESETS))?.let { o -> o.keys().asSequence().associateWith { o.getJSONObject(it) } }
      ?.toSortedMap(String.CASE_INSENSITIVE_ORDER) ?: emptyMap()
  }

  val plotterKeys: Set<String> get() = fields.filter { it.group == "plotter" }.map { it.key }.toSet()

  /** The value shown for a setting: the user's, else the engine default. */
  fun value(key: String): Any? = if (overrides.has(key)) overrides.get(key) else defaults.opt(key)
  fun isChanged(key: String) = overrides.has(key)

  /** What the engine gets: only the user's changes (it fills in its own defaults). */
  fun settings(): JSONObject = JSONObject(overrides.toString())

  /** Change one setting. A value equal to the engine default is stored as "not changed". */
  fun change(key: String, v: Any?) = save(JSONObject(overrides.toString()).apply {
    if (v == null || isDefault(key, v)) remove(key) else put(key, v)
  })

  /** Back to the engine defaults for these keys, or for everything. */
  fun reset(keys: Collection<String>? = null) = save(JSONObject(overrides.toString()).apply {
    (keys ?: keys().asSequence().toList()).forEach { remove(it) }
  })

  /** Whole settings (a preset or a project) replace all changes. With keepPlotter the machine
   *  values stay as they are: a drawing never changes the plotter. Unknown keys are dropped. */
  fun replaceAll(values: JSONObject, keepPlotter: Boolean = true) {
    val plotter = plotterKeys
    val o = JSONObject()
    for (k in values.keys()) {
      if (keepPlotter && k in plotter) continue
      if (defaults.has(k) && !isDefault(k, values.get(k))) o.put(k, values.get(k))
    }
    if (keepPlotter) for (k in plotter) if (overrides.has(k)) o.put(k, overrides.get(k))
    save(o)
  }

  /** Save the current drawing and paper changes (never the plotter values) under a name. */
  fun savePreset(name: String) {
    val plotter = plotterKeys
    val o = JSONObject()
    for (k in overrides.keys()) if (k !in plotter) o.put(k, overrides.get(k))
    storePresets(presets + (name.trim() to o))
  }

  fun deletePreset(name: String) = storePresets(presets - name)

  private fun storePresets(m: Map<String, JSONObject>) {
    presets = m.toSortedMap(String.CASE_INSENSITIVE_ORDER)
    write(PRESETS, JSONObject(m as Map<*, *>).toString())
  }

  /** 3 and 3.0 count as the same number. */
  private fun isDefault(key: String, v: Any): Boolean {
    val d = defaults.opt(key) ?: return false
    return v == d || (v is Number && d is Number && v.toDouble() == d.toDouble())
  }

  private fun save(o: JSONObject) {
    overrides = o
    write(SETTINGS, o.toString())
  }

  private fun parse(s: String?): JSONObject? = s?.let { runCatching { JSONObject(it) }.getOrNull() }

  private companion object {
    const val SETTINGS = "settings"
    const val PRESETS = "presets"
  }
}
