package com.lospiotros.tspart.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UiPrefsTest {
  private val saved = mutableMapOf<String, String>()
  private fun prefs() = UiPrefs({ saved[it] }, { k, v -> saved[k] = v })

  @Test fun everythingIsShownAtFirst() {
    val p = prefs()
    assertTrue(Feature.entries.all { p.shown(it) })
    assertFalse(p.hiddenKey("pens"))
  }

  @Test fun aSwitchHidesItsSettingsAndIsKept() {
    prefs().setShown(Feature.Pens, false)
    val p = prefs()                       // read back from storage
    assertFalse(p.shown(Feature.Pens))
    assertTrue(p.hiddenKey("pens"))
    assertFalse(p.hiddenKey("signature"))
    p.showAll()
    assertTrue(prefs().shown(Feature.Pens))
  }

  @Test fun estimatesLearnFromTheLastDrawing() {
    val p = prefs()
    p.learn(dots = 10000, plotMinutes = 50, makeSeconds = 20.0)
    assertEquals(100, prefs().plotMinutes(20000))
    assertEquals(40, prefs().makeSeconds(20000))
  }

  @Test fun featureIdsAreUnique() {
    assertEquals(Feature.entries.size, Feature.entries.map { it.id }.toSet().size)
  }
}
