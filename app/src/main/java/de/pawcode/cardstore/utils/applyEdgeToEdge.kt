package de.pawcode.cardstore.utils

import android.app.Activity
import android.content.res.Configuration
import android.os.Build
import androidx.core.view.WindowCompat

/**
 * Draws the activity behind the system bars on every supported Android version.
 *
 * Android 15+ enforces edge-to-edge and ignores the deprecated decor-fits setter, so it is only
 * called on older versions. Bar transparency and display cutout handling are defined by the
 * activity themes.
 */
fun Activity.applyEdgeToEdge() {
  if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) {
    WindowCompat.setDecorFitsSystemWindows(window, false)
  }

  val isDarkMode =
    (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
      Configuration.UI_MODE_NIGHT_YES

  WindowCompat.getInsetsController(window, window.decorView).apply {
    isAppearanceLightStatusBars = !isDarkMode
    isAppearanceLightNavigationBars = !isDarkMode
  }
}
