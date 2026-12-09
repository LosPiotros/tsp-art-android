package com.lospiotros.tspart.ui

import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.unit.sp
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.LaunchedEffect
import com.lospiotros.tspart.AppViewModel
import com.lospiotros.tspart.tr

/** False when the user switched the grey help lines off (Features...). Holding a control
 *  still shows what it does. */
val LocalShowHints = compositionLocalOf { true }

/**
 * One line of text that shrinks (down to 10 sp) instead of being cut off or wrapping:
 * long translations and large phone font sizes (Settings > Display > Font size).
 */
@Composable
fun FitText(text: String, modifier: Modifier = Modifier, textAlign: TextAlign? = null) {
  val size = LocalTextStyle.current.fontSize.let { if (it.isSpecified) it else 14.sp }
  Text(text, modifier = modifier, maxLines = 1, softWrap = false, textAlign = textAlign,
    autoSize = TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = size, stepSize = 0.5.sp))
}

/**
 * Hold a control (long press, or hover with a mouse) to see what it does. [help] is already
 * translated. Screen readers get the same text as the long-press action's label.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WithHelp(help: String, content: @Composable () -> Unit) {
  if (help.isBlank()) { content(); return }
  TooltipBox(
    positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Above),
    tooltip = { PlainTooltip { Text(help) } },
    state = rememberTooltipState(isPersistent = true),
    modifier = Modifier.semantics { onLongClick(label = help) { false } },
  ) { content() }
}

/**
 * What each engine setting does, for settings whose engine text is short or missing. Shown on
 * a long press, and as the grey line when the engine has none. English; translated by tr().
 */
val FIELD_HELP = mapOf(
  "stipples" to "How many dots the line passes through. More dots: a finer drawing and a longer plot.",
  "gamma" to "Higher keeps light areas lighter. (Technical name: gamma.)",
  "line_style" to "How the one line is laid out: dots joined up, spirals, curves and more.",
  "tone_model" to "How the grey of the photo becomes dots. Automatic uses your pen width; by hand uses the Contrast slider.",
  "white_cutoff" to "Parts of the photo lighter than this stay white paper with no dots.",
  "max_dark" to "How dark the darkest parts get. Lower keeps some texture in black areas.",
  "detail" to "Brings out small details in flat or dark areas. (Technical name: CLAHE.)",
  "pen_mm" to "How wide your pen draws. Used to space the dots so dark areas do not turn into a blot.",
  "pens" to "Colour layers: tap your pens in the order you will plot them. One line and one G-code file per pen.",
  "smooth" to "Rounds the sharp corners of the line, so the plotter draws more smoothly.",
  "start_at" to "Where the pen starts drawing.",
  "end_at" to "Where the pen stops at the end.",
  "generations" to "How many rounds the dots are moved to spread evenly. More rounds: evener, but slower.",
  "paper" to "The sheet size you put on the plotter.",
  "orientation" to "Upright (portrait) or sideways (landscape) paper.",
  "custom_w" to "Width of your own paper size.",
  "custom_h" to "Height of your own paper size.",
  "margin" to "Empty space between the drawing and the paper edge.",
  "border" to "A frame drawn round the drawing, in the same line.",
  "border_gap" to "Space between the drawing and its frame.",
  "signature" to "Your name or initials, written under the drawing in the same line. Empty = none.",
  "signature_size" to "How tall the signature letters are.",
  "signature_font" to "The letter shapes of the signature.",
  "signature_at" to "Which corner the signature goes in.",
)

/** The help for a setting: the engine's text, else the app's, in the current language. */
fun fieldHelp(key: String, engineHelp: String): String =
  engineHelp.ifBlank { FIELD_HELP[key]?.let { tr(it) } ?: "" }

/** The long-press help: the app's fuller text when there is one, else the engine's. */
fun fieldLongHelp(key: String, engineHelp: String): String =
  FIELD_HELP[key]?.let { tr(it) } ?: engineHelp

/** Shows the view model's last undoable change as a snackbar with Undo. */
@Composable
fun UndoSnackbar(vm: AppViewModel, host: SnackbarHostState) {
  val u = vm.undo
  LaunchedEffect(u?.id) {
    if (u == null) return@LaunchedEffect
    val r = host.showSnackbar(u.label, actionLabel = tr("Undo"), withDismissAction = true, duration = SnackbarDuration.Long)
    if (r == SnackbarResult.ActionPerformed) vm.runUndo(u) else vm.dropUndo(u)
  }
}
