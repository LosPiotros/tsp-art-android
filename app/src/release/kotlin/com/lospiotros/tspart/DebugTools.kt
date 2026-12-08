package com.lospiotros.tspart

import android.content.Intent

/** Release builds: no debug hooks (the debug twin is in src/debug). */
object DebugTools {
  @Suppress("UNUSED_PARAMETER")
  fun onStart(vm: AppViewModel, intent: Intent) = Unit
}
