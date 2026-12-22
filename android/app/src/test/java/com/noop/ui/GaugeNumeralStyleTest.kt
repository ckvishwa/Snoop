package com.noop.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The gauge numeral weight preference (#2346).
 *
 * A reporter found the Today gauges "too much in your face". Bold display numerals are the deliberate
 * house style on BOTH platforms, so this is a preference rather than a defect: `BOLD` stays the default
 * and nothing moves for anyone who does not ask.
 *
 * Only the WEIGHT is offered. The size belongs to the layout, not to the preference.
 */
class GaugeNumeralStyleTest {

    @Test fun theDefaultIsBoldSoNothingMovesWithoutAsking() {
        assertEquals(GaugeNumeralStyle.BOLD, GaugeNumeralStyle.fromStorage(null))
        assertEquals(GaugeNumeralStyle.BOLD, GaugeNumeralStyle.fromStorage("nonsense"))
    }

    /** Storage values are persisted, so they are a contract and cannot be renamed casually. */
    @Test fun storageValuesRoundTrip() {
        for (style in GaugeNumeralStyle.entries) {
            assertEquals(style, GaugeNumeralStyle.fromStorage(style.storageValue))
        }
        assertEquals("bold", GaugeNumeralStyle.BOLD.storageValue)
        assertEquals("soft", GaugeNumeralStyle.SOFT.storageValue)
    }

    /**
     * The hero numerals must read the preference, and only the weight may depend on it.
     *
     * Source-asserted because the call site is a Composable with no unit seam. Every hero number goes
     * through the one function, so the three scores cannot follow different rules.
     */
    @Test fun theGaugeNumeralFollowsThePreferenceButItsSizeDoesNot() {
        val src = heroSource()
        val body = src.substringAfter("private fun heroNumeral(", "").substringBefore("\n\n")
        assertTrue(
            "the numeral weight must follow AppearancePrefs:\n$body",
            body.contains("AppearancePrefs.gaugeNumerals == GaugeNumeralStyle.SOFT"),
        )
        assertTrue("SOFT must be a lighter weight", body.contains("style.copy(fontWeight = FontWeight.Medium)"))
        assertFalse("the SIZE must not depend on the preference", body.contains("fontSize"))
        assertEquals(
            "every display numeral in the hero goes through heroNumeral",
            Regex("NoopType\\.display\\(").findAll(src).count(),
            Regex("heroNumeral\\(NoopType\\.display\\(").findAll(src).count(),
        )
    }

    /**
     * The preference stays OUT of the backup whitelist, like the theme mode it sits beside.
     *
     * `.noopbak` is a byte-identical cross-platform contract carrying profile, units and anything that
     * changes a NUMBER. A display choice is device-local and means nothing restored onto another device,
     * so adding it would widen that contract for no gain.
     */
    @Test fun thePreferenceIsNotInTheBackupWhitelist() {
        val backup = backupSource()
        assertFalse(
            "appearance.gaugeNumerals must not join the .noopbak contract",
            backup.contains("appearance.gaugeNumerals"),
        )
        assertFalse(
            "and its sibling theme preference is not in it either, which is the precedent",
            backup.contains("theme.appearance"),
        )
    }

    private fun heroSource(): String = read("android/app/src/main/java/com/noop/ui/TodayHero.kt")
    private fun backupSource(): String = read("android/app/src/main/java/com/noop/data/BackupSettings.kt")

    private fun read(relative: String): String {
        var root = java.io.File(System.getProperty("user.dir") ?: ".").canonicalFile
        repeat(4) {
            val f = java.io.File(root, relative)
            if (f.isFile) return f.readText()
            root = root.parentFile ?: root
        }
        throw IllegalStateException("$relative not found from ${System.getProperty("user.dir")}")
    }
}
