package com.noop.widget

import com.noop.ui.DarkTokens
import com.noop.ui.LightTokens
import com.noop.ui.PaletteTokens

/** The app's own tokens, picked by night mode. Glance composes outside the app theme, so it cannot read `Palette`. */
internal fun widgetTokens(dark: Boolean): PaletteTokens = if (dark) DarkTokens else LightTokens
