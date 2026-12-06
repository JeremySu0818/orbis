package com.jeremysu0818.orbis.ui.charts

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChartAxisTest {

    @Test
    fun zeroOrInvalidDataHasNoAxisTicks() {
        for (value in listOf(0.0, -5.0, Double.NaN)) {
            val ticks = ChartAxis.ticks(value)
            assertEquals(0.0, ticks.max, 0.0)
            assertEquals(listOf(0.0), ticks.values)
            assertTrue(!ticks.hasData)
        }
    }

    @Test
    fun ticksRoundUpToNiceValues() {
        // 1,600,000 minor units (NT$16,000) -> 0 / 1M / 2M.
        val big = ChartAxis.ticks(1_600_000.0)
        assertEquals(2_000_000.0, big.max, 0.0)
        assertEquals(listOf(0.0, 1_000_000.0, 2_000_000.0), big.values)

        // 100 -> 0 / 50 / 100.
        val small = ChartAxis.ticks(100.0)
        assertEquals(100.0, small.max, 0.0)
        assertEquals(listOf(0.0, 50.0, 100.0), small.values)
    }

    @Test
    fun axisMaxIsNeverBelowDataMax() {
        var value = 1.0
        while (value < 1e12) {
            val ticks = ChartAxis.ticks(value)
            assertTrue("max $value -> ${ticks.max}", ticks.max >= value)
            assertTrue("ticks $value -> ${ticks.values}", ticks.values.size in 2..4)
            assertEquals(0.0, ticks.values.first(), 0.0)
            assertEquals(ticks.max, ticks.values.last(), 0.0)
            value *= 3.7
        }
    }

    @Test
    fun stepsStayWholeMinorUnits() {
        for (value in listOf(1.0, 2.0, 3.0, 7.0)) {
            for (tick in ChartAxis.ticks(value).values) {
                assertEquals(tick, Math.rint(tick), 0.0)
            }
        }
    }
}
