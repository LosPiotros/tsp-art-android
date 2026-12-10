package com.lospiotros.tspart.data

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsStoreTest {
  private val saved = mutableMapOf<String, String>()
  private fun num(v: Any?) = (v as Number).toDouble()   // org.json on the PC keeps numbers as BigDecimal
  private fun field(key: String, group: String) =
    Field(key, key, group, "number", null, null, null, "", "", emptyList(), false)

  private fun store() = SettingsStore({ saved[it] }, { k, v -> saved[k] = v }).apply {
    load(JSONObject("""{"stipples": 30000, "margin": 10.0, "paper": "A4", "m28": 1000.0}"""),
      listOf(field("stipples", "drawing"), field("margin", "paper"), field("paper", "paper"), field("m28", "plotter")))
  }

  @Test fun onlyChangesAreKeptAndSaved() {
    val s = store()
    s.change("stipples", 20000)
    assertEquals(20000, s.value("stipples"))
    assertEquals("""{"stipples":20000}""", s.settings().toString())
    assertEquals(s.settings().toString(), saved["settings"])
    assertEquals(10.0, num(s.value("margin")), 0.0) // the engine default
  }

  @Test fun aValueEqualToTheDefaultIsNotAChange() {
    val s = store()
    s.change("margin", 12)
    s.change("margin", 10)                          // 10 and 10.0 are the same number
    assertFalse(s.isChanged("margin"))
    s.change("stipples", 5); s.change("stipples", null)
    assertEquals("{}", s.settings().toString())
  }

  @Test fun changesSurviveARestart() {
    store().change("paper", "A3")
    assertEquals("A3", store().value("paper"))
  }

  @Test fun brokenSavedTextStartsClean() {
    saved["settings"] = "{not json"; saved["presets"] = "]"
    val s = store()
    assertEquals("{}", s.settings().toString())
    assertTrue(s.presets.isEmpty())
  }

  @Test fun replaceAllKeepsThePlotterAndDropsUnknownKeys() {
    val s = store()
    s.change("m28", 1200.0); s.change("margin", 5.0)
    s.replaceAll(JSONObject("""{"stipples": 8000, "m28": 50.0, "margin": 10, "made_up": 1}"""))
    assertEquals(8000, s.value("stipples"))
    assertEquals(1200.0, num(s.value("m28")), 0.0)  // a project never changes the plotter
    assertFalse(s.isChanged("margin"))              // 10 is the default
    assertFalse(s.isChanged("made_up"))
  }

  @Test fun presetsNeverHoldPlotterValues() {
    val s = store()
    s.change("m28", 1200.0); s.change("paper", "A3")
    s.savePreset("  big ")
    assertEquals(setOf("big"), s.presets.keys)
    assertEquals("""{"paper":"A3"}""", s.presets.getValue("big").toString())
    assertEquals(setOf("big"), store().presets.keys)  // saved
    s.deletePreset("big")
    assertTrue(s.presets.isEmpty())
  }

  @Test fun resetSomeOrAll() {
    val s = store()
    s.change("paper", "A3"); s.change("m28", 1200.0)
    s.reset(listOf("paper"))
    assertEquals("""{"m28":1200}""", s.settings().toString())
    s.reset()
    assertEquals("{}", s.settings().toString())
  }

  @Test fun fieldFromEngineJson() {
    val f = Field.from(JSONObject("""{"key": "paper", "label": "Paper", "group": "paper", "kind": "choice",
      "min": null, "max": null, "step": null, "unit": "", "help": "", "advanced": false,
      "choices": [["A4", "A4"], ["Custom", "Custom"]]}"""))
    assertEquals(listOf("A4" to "A4", "Custom" to "Custom"), f.choices)
    assertEquals(null, f.min)
  }
}
