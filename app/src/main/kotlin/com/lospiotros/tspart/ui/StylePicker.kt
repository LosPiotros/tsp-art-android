package com.lospiotros.tspart.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.material3.OutlinedButton
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import com.lospiotros.tspart.AppViewModel
import com.lospiotros.tspart.tr
import com.lospiotros.tspart.data.StyleInfo

/**
 * The line styles as cards with a small preview of the user's own photo, grouped by kind,
 * and on top the styles the engine recommends for this photo, with the reason.
 */
@Composable
fun StylePicker(vm: AppViewModel, onCutOut: (() -> Unit)? = null) {
  val current = vm.styleKey
  val enabled = !vm.busy
  // previews are made one by one while this list is on screen, and stop when it goes away
  LaunchedEffect(vm.picture, vm.prep, vm.styles.size, vm.busy) { if (!vm.busy) vm.loadStylePreviews() }
  DisposableEffect(Unit) { onDispose { vm.stopStylePreviews() } }

  Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    vm.advice.firstOrNull()?.let { (key, reason) ->
      Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text(tr("Recommended for this photo"), style = MaterialTheme.typography.labelLarge)
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StyleCard(vm.styles.firstOrNull { it.key == key } ?: return@Row, vm.stylePreviews[key],
              key == current, enabled, Modifier.width(110.dp), showText = false) { vm.pickStyle(key) }
            Column(Modifier.weight(1f)) {
              Text(vm.styleName(key), style = MaterialTheme.typography.titleMedium)
              Text(tr(reason), style = MaterialTheme.typography.bodySmall)
            }
          }
          val others = vm.advice.drop(1)
          if (others.isNotEmpty()) {
            Text(tr("Also good:") + " " + others.joinToString(" · ") { vm.styleName(it.first) },
              style = MaterialTheme.typography.bodySmall)
          }
        }
      }
    }
    // styles that draw the subject's outline need the background removed first
    if (current in NEEDS_CUTOUT && !vm.maskInUse && onCutOut != null) {
      Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text(tr("This style works best with the subject cut out. Without a cut-out it draws the whole photo."),
            style = MaterialTheme.typography.bodyMedium)
          OutlinedButton(onClick = onCutOut, enabled = enabled) { FitText(tr("Cut out the subject")) }
        }
      }
    }
    for ((group, list) in vm.styles.groupBy { it.groupTitle }) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) { SectionTitle(tr(group)) }
        // the row scrolls sideways; say so, since the last card is cut by the screen edge
        if (list.size > 2) Text((if (LocalLayoutDirection.current == LayoutDirection.Rtl) "← " else "") + tr("swipe for more") +
          (if (LocalLayoutDirection.current == LayoutDirection.Rtl) "" else " →"),
          style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
      }
      LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        items(list, key = { it.key }) { st ->
          StyleCard(st, vm.stylePreviews[st.key], st.key == current, enabled, Modifier.width(132.dp)) {
            vm.pickStyle(st.key)
          }
        }
      }
    }
  }
}

@Composable
private fun StyleCard(
  st: StyleInfo, preview: String?, selected: Boolean, enabled: Boolean, modifier: Modifier,
  showText: Boolean = true, onPick: () -> Unit,
) {
  val border = if (selected) BorderStroke(3.dp, MaterialTheme.colorScheme.primary)
  else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
  // hold a card to read the whole description
  WithHelp(tr(st.name) + ": " + tr(st.description)) { OutlinedCard(onClick = onPick, enabled = enabled, border = border, modifier = modifier) {
    Box(Modifier.fillMaxWidth().aspectRatio(1f).padding(6.dp).clip(RoundedCornerShape(6.dp)).background(Color.White),
      contentAlignment = Alignment.Center) {
      val bmp = rememberBitmap(preview, maxSide = 400)
      if (bmp != null) Image(bmp, tr(st.name), contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
      else CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
    }
    if (showText) Column(Modifier.padding(start = 8.dp, end = 8.dp, bottom = 8.dp)) {
      Text(tr(st.name), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
      Text(tr(st.description), style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis,
        color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
  } }
}

/** Styles that outline the subject and so want a background cut-out. */
private val NEEDS_CUTOUT = setOf("silhouette_fill")
