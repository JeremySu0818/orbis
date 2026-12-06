package com.jeremysu0818.orbis.ui.charts

import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow

/**
 * "Nice" value-axis maths for the hand-drawn charts. Kept pure so the tick
 * selection is unit-testable and independent of the Compose canvas.
 */
object ChartAxis {

    /** Axis ticks in the same unit as the input (minor currency units). */
    data class Ticks(
        /** Top of the axis; always at or above the largest value. */
        val max: Double,
        /** Ascending tick values, starting at zero. */
        val values: List<Double>,
    ) {
        val hasData: Boolean get() = max > 0.0
    }

    /**
     * Builds at most [targetIntervals] + 1 evenly spaced ticks ending on a
     * round maximum (1, 2 or 5 times a power of ten). Values are integer
     * minor units, so the step never drops below 1.
     */
    fun ticks(maxValue: Double, targetIntervals: Int = 3): Ticks {
        if (!maxValue.isFinite() || maxValue <= 0.0) {
            return Ticks(max = 0.0, values = listOf(0.0))
        }
        val step = niceStep(maxValue / targetIntervals.coerceAtLeast(1))
            .coerceAtLeast(1.0)
        val intervals = ceil(maxValue / step).toInt().coerceAtLeast(1)
        val max = step * intervals
        return Ticks(max = max, values = List(intervals + 1) { step * it })
    }

    private fun niceStep(value: Double): Double {
        val exponent = floor(log10(value))
        val base = 10.0.pow(exponent)
        val fraction = value / base
        val nice = when {
            fraction <= 1.0 -> 1.0
            fraction <= 2.0 -> 2.0
            fraction <= 5.0 -> 5.0
            else -> 10.0
        }
        return nice * base
    }
}
