package com.noop.ui

/**
 * Shows a message from the Bluetooth, backup or fusion layers under the product name.
 *
 * Those layers keep their own wording: their strings are diagnostics as well, and are pinned against the
 * Apple app by tests. Only what reaches the screen is renamed.
 */
internal fun brandText(text: String): String = BRAND.replace(text, "REX")

private val BRAND = Regex("(?<![A-Za-z_.])NOOP(?![A-Za-z_])")
