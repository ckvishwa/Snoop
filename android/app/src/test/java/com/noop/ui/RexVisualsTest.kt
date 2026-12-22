package com.noop.ui

import com.noop.analytics.ChargeDriver
import com.noop.analytics.ChargeDriverLabel
import com.noop.analytics.ChargeDriverUnit
import com.noop.analytics.ChargeDriverVerdict
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The Charge field must show the day's stored driver effects and nothing else. */
class RexVisualsTest {

    @Test fun theOutlinePassesThroughEveryDriver() {
        val d = listOf(1f, -0.5f, 0f, 0.25f, -1f)
        d.forEachIndexed { i, v ->
            assertEquals(1f + RexContour.REACH * v, RexContour.radius(i / d.size.toFloat(), d), 1e-3f)
        }
    }

    @Test fun theOutlineNeverBulgesPastItsDrivers() {
        val d = listOf(0.4f, -0.3f, 0.1f, 0f, 0.4f)
        for (s in 0..500) {
            val r = RexContour.radius(s / 500f, d)
            assertTrue("$r at $s", r in (1f - RexContour.REACH * 0.301f)..(1f + RexContour.REACH * 0.401f))
        }
    }

    @Test fun aDriverAtBaselineSitsOnTheBaseline() {
        assertEquals(0f, RexContour.displacement(0), 0f)
        for (s in 0..20) assertEquals(1f, RexContour.radius(s / 20f, listOf(0f, 0f, 0f, 0f, 0f)), 0f)
    }

    @Test fun largeEffectsAreHeldAtTheEdge() {
        assertEquals(1f, RexContour.displacement(90), 0f)
        assertEquals(-1f, RexContour.displacement(-90), 0f)
        assertEquals(0.5f, RexContour.displacement(10), 1e-6f)
    }

    @Test fun noDriversMeansNoShape() {
        assertTrue(chargeContour(emptyList<ChargeDriver>()).isEmpty())
    }

    @Test fun eachDriverKeepsItsOwnSideWhateverOrderItArrivesIn() {
        fun driver(label: ChargeDriverLabel, points: Int) =
            ChargeDriver(label, points, 0.0, null, ChargeDriverUnit.entries.first(), ChargeDriverVerdict.entries.first())
        val drivers = listOf(
            driver(ChargeDriverLabel.SKIN_TEMPERATURE, -5),
            driver(ChargeDriverLabel.HEART_RATE_VARIABILITY, 10),
        )
        val expected = listOf(0.5f, 0f, 0f, 0f, -0.25f)
        assertEquals(expected, chargeContour(drivers))
        assertEquals("a missing driver stays on the baseline", expected, chargeContour(drivers.reversed()))
    }

    @Test fun litTicksFollowTheValue() {
        assertEquals(0, rexLitTicks(0f, 60))
        assertEquals(0, rexLitTicks(Float.NaN, 60))
        assertEquals("any value above zero shows", 1, rexLitTicks(0.001f, 60))
        assertEquals(30, rexLitTicks(0.5f, 60))
        assertEquals(60, rexLitTicks(1f, 60))
        assertEquals(60, rexLitTicks(4f, 60))
    }

    @Test fun theProductNameIsReplacedButIdentifiersAreNot() {
        assertEquals("REX could not reach the strap", brandText("NOOP could not reach the strap"))
        assertEquals("NOOP_LOG com.noop.whoop", brandText("NOOP_LOG com.noop.whoop"))
    }
}
