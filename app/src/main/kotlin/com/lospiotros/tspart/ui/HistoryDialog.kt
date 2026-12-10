package com.lospiotros.tspart.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lospiotros.tspart.AppViewModel
import com.lospiotros.tspart.tr
import java.text.DateFormat
import java.util.Date
import com.lospiotros.tspart.data.HistoryEntry

/** The last drawings made, as thumbnails: tap one to get it back (photo, settings and all). */
@Composable
fun HistoryDialog(vm: AppViewModel, onClose: () -> Unit) {
  var forget by remember { mutableStateOf<HistoryEntry?>(null) }
  forget?.let { e ->
    AlertDialog(
      onDismissRequest = { forget = null },
      title = { Text(tr("Remove from history?")) },
      text = { Text(e.name) },
      confirmButton = { TextButton(onClick = { vm.deleteHistory(e); forget = null }) { Text(tr("Remove")) } },
      dismissButton = { TextButton(onClick = { forget = null }) { Text(tr("Cancel")) } },
    )
  }
  AlertDialog(
    onDismissRequest = onClose,
    title = { Text(tr("History")) },
    text = {
      if (vm.history.isEmpty()) Text(tr("Drawings you generate show up here."))
      else LazyVerticalGrid(GridCells.Adaptive(130.dp), Modifier.heightIn(max = 520.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items(vm.history, key = { it.dir.name }) { e ->
          OutlinedCard(onClick = { vm.openHistory(e); onClose() }) {
            Box(Modifier.fillMaxWidth().aspectRatio(0.8f).padding(6.dp).background(Color.White),
              contentAlignment = Alignment.Center) {
              rememberBitmap(e.thumb.absolutePath, 400)?.let {
                Image(it, e.name, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
              }
            }
            Column(Modifier.padding(horizontal = 8.dp)) {
              Text(e.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
              Text(tr(e.style) + " · " + "%,d".format(e.dots), style = MaterialTheme.typography.bodySmall,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
              Text(DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(e.time)),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            TextButton(onClick = { forget = e }) { Text(tr("Remove")) }
          }
        }
      }
    },
    confirmButton = { TextButton(onClick = onClose) { Text(tr("Close")) } },
  )
}
