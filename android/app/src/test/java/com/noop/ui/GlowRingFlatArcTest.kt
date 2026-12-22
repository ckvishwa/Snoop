package com.noop.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pins [GlowRing] to a flat scale, with no bloom pass (#2407).
 *
 * The ring once drew a wider, faded copy of its arc as a stand-in for a glow. It spilled past the track and
 * read as a misaligned double edge. The ring is now a scale of tick marks, and the same rule holds: one
 * pass, at full strength.
 *
 * A Canvas draw has no JVM-testable surface, so the invariant is pinned against the source the way
 * `StalledLinkDiagnosticsTest` pins the client's.
 */
class GlowRingFlatArcTest {

    private fun glowRingSource(): String {
        var root = java.io.File(System.getProperty("user.dir") ?: ".").canonicalFile
        repeat(4) {
            val f = java.io.File(root, "android/app/src/main/java/com/noop/ui/Components.kt")
            if (f.isFile) {
                val src = f.readText()
                val body = src.substringAfter("fun GlowRing(", "")
                    .substringBefore("\n@Composable\nfun RecoveryRing(", "")
                check(body.isNotBlank()) { "GlowRing body not found — the anchors moved, fix this test" }
                return body
            }
            root = root.parentFile ?: root
        }
        error("Components.kt not found — this test must not pass by default")
    }

    /** Strip comments, so prose describing the removed bloom can't fail the test (or hide a real one). */
    private fun code(): String =
        glowRingSource().lineSequence()
            .map { it.substringBefore("//") }
            .joinToString("\n")

    @Test
    fun `GlowRing draws one tick scale and nothing else`() {
        assertEquals("a second scale would be a halo", 1, Regex("drawTickDial\\(").findAll(code()).count())
        assertEquals("GlowRing draws marks, not arcs", 0, Regex("drawArc\\(").findAll(code()).count())
    }

    @Test
    fun `GlowRing never fades the domain colour`() {
        assertFalse("a faded copy of the ring colour is a bloom pass", code().contains("color.copy(alpha"))
    }

    @Test
    fun `the marks are exactly as deep as the ring stroke`() {
        assertTrue("the band must be the caller's lineWidth", code().contains("band = lineWidth.toPx()"))
    }
}
