package com.lospiotros.tspart.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Parts of the app the user can switch off in Features... They only hide buttons and fields:
 * a hidden setting keeps its value (and the app says so while it is in use), and nothing here
 * ever changes the G-code or the safe area. [keys] are the engine settings the switch hides.
 */
enum class Feature(val id: String, val title: String, val help: String, val keys: List<String> = emptyList()) {
  Cncjs("cncjs", "CNCjs (Send to plotter, Follow the plotter)",
    "Send to plotter, Follow the plotter and the CNCjs address and secret on My plotter."),
  Watch("watch", "Watch it plot", "The plot simulator that shows the pen drawing the line."),
  Svg("svg", "Share SVG", "Sharing the drawing as an SVG file for other plotter software."),
  Signature("signature", "Signature", "Your name written under the drawing.",
    listOf("signature", "signature_size", "signature_font", "signature_at")),
  Pens("pens", "Colour pens", "Colour layers: one line and one G-code file per pen.", listOf("pens")),
  Border("border", "Frame", "A frame drawn round the drawing, in the same line.", listOf("border", "border_gap")),
  Profiles("profiles", "Plotter types", "The list of plotter types at the top of My plotter."),
  Cutout("cutout", "Background removal", "Remove background, the Keep and Remove brushes and the soft edge in Edit photo."),
  Projects("projects", "History and projects", "History..., Open project... and Save project..."),
  Presets("presets", "Presets", "Saved groups of settings (Presets...)."),
  SharePicture("share_picture", "Share picture and Compare", "The picture to share and the before/after slider."),
  HelpTexts("help_texts", "Help lines", "The grey explanation lines under the settings. Holding a control still explains it."),
  Suggest("suggest", "Suggest for paper", "The button that picks a dot count for the paper size."),
}

/** Screen preferences kept on the phone only (never in a project or a preset). */
class UiPrefs(private val read: (String) -> String?, private val write: (String, String) -> Unit) {
  /** Ids of the features the user switched off. */
  var hidden by mutableStateOf(read(HIDDEN)?.split(',')?.filter { it.isNotBlank() }?.toSet() ?: emptySet()); private set
  var highContrast by mutableStateOf(read(CONTRAST) == "1"); private set
  var tourSeen by mutableStateOf(read(TOUR) == "1"); private set
  var showJumps by mutableStateOf(read(JUMPS) != "0"); private set
  /** The step that was open last time (name of the Step). */
  var lastStep: String = read(STEP) ?: ""; private set
  /** Learned from finished drawings: plot minutes per dot and seconds to make one dot. */
  var minutesPerDot: Double = read(MIN_PER_DOT)?.toDoubleOrNull() ?: DEFAULT_MIN_PER_DOT; private set
  var secondsPerDot: Double = read(SEC_PER_DOT)?.toDoubleOrNull() ?: DEFAULT_SEC_PER_DOT; private set
  private val scroll = mutableMapOf<String, Int>()

  fun shown(f: Feature) = f.id !in hidden

  fun setShown(f: Feature, on: Boolean) {
    hidden = if (on) hidden - f.id else hidden + f.id
    write(HIDDEN, hidden.sorted().joinToString(","))
  }

  fun showAll() { hidden = emptySet(); write(HIDDEN, "") }

  /** Settings a switched-off feature hides. */
  fun hiddenKey(key: String) = Feature.entries.any { it.id in hidden && key in it.keys }

  fun useHighContrast(on: Boolean) { highContrast = on; write(CONTRAST, if (on) "1" else "0") }
  fun markTourSeen(seen: Boolean) { tourSeen = seen; write(TOUR, if (seen) "1" else "0") }
  fun useShowJumps(on: Boolean) { showJumps = on; write(JUMPS, if (on) "1" else "0") }
  fun setLastStep(step: String) { lastStep = step; write(STEP, step) }

  fun scrollOf(step: String) = scroll[step] ?: read("$SCROLL$step")?.toIntOrNull() ?: 0
  fun setScroll(step: String, y: Int) { scroll[step] = y; write("$SCROLL$step", y.toString()) }

  /** Remember how long the last drawing takes to plot and took to make (rough per-dot rates). */
  fun learn(dots: Int, plotMinutes: Int, makeSeconds: Double) {
    if (dots <= 0) return
    if (plotMinutes > 0) { minutesPerDot = plotMinutes.toDouble() / dots; write(MIN_PER_DOT, minutesPerDot.toString()) }
    if (makeSeconds > 0) { secondsPerDot = makeSeconds / dots; write(SEC_PER_DOT, secondsPerDot.toString()) }
  }

  /** Rough plot time in minutes for this many dots (from the last drawing, else a typical one). */
  fun plotMinutes(dots: Int) = (dots * minutesPerDot).toInt()
  fun makeSeconds(dots: Int) = (dots * secondsPerDot).toInt()

  companion object {
    private const val HIDDEN = "hidden"
    private const val CONTRAST = "high_contrast"
    private const val TOUR = "tour_seen"
    private const val JUMPS = "show_jumps"
    private const val STEP = "last_step"
    private const val SCROLL = "scroll_"
    private const val MIN_PER_DOT = "min_per_dot"
    private const val SEC_PER_DOT = "sec_per_dot"
    /** 30,000 dots on A4 plot in about 67 min and take about a minute to make on a phone. */
    const val DEFAULT_MIN_PER_DOT = 67.0 / 30000
    const val DEFAULT_SEC_PER_DOT = 55.0 / 30000
    /** Ask before starting a drawing that takes longer than this to make or to plot. */
    const val LONG_MAKE_S = 120
    const val LONG_PLOT_MIN = 120
  }
}
