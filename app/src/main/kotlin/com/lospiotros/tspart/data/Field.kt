package com.lospiotros.tspart.data

import org.json.JSONObject
import com.lospiotros.tspart.tr

/** How one engine setting is shown. Comes from tspapp.fields(); never holds a value or default. */
data class Field(
  val key: String,
  val label: String,
  val group: String,          // drawing, paper, plotter
  val kind: String,           // int, float (slider), number (typed), bool, choice
  val min: Double?,
  val max: Double?,
  val step: Double?,
  val unit: String,
  val help: String,
  val choices: List<Pair<String, String>>,   // value, label
  val advanced: Boolean,
  val showIf: Map<String, List<String>> = emptyMap(),   // shown only while that setting has one of these values
) {
  /** Label, help and choice names in the phone's language (values and keys stay as they are). */
  fun translated() = copy(label = tr(label), help = tr(help), choices = choices.map { it.first to tr(it.second) })

  companion object {
    fun from(o: JSONObject) = Field(
      key = o.getString("key"), label = o.getString("label"), group = o.getString("group"),
      kind = o.getString("kind"),
      min = o.optDouble("min").takeUnless { it.isNaN() }, max = o.optDouble("max").takeUnless { it.isNaN() },
      step = o.optDouble("step").takeUnless { it.isNaN() },
      unit = o.optString("unit"), help = o.optString("help"),
      choices = o.optJSONArray("choices")?.let { a ->
        List(a.length()) { a.getJSONArray(it).let { p -> p.get(0).toString() to p.getString(1) } }
      } ?: emptyList(),
      advanced = o.optBoolean("advanced"),
      showIf = o.optJSONObject("show_if")?.let { m ->
        m.keys().asSequence().associateWith { k -> m.getJSONArray(k).let { a -> List(a.length()) { a.get(it).toString() } } }
      } ?: emptyMap(),
    )
  }
}
