package com.example.recordexpenses.domain

import kotlin.math.abs

/** Only a drag starting at an edge may change the month. Fling frames never enter this policy. */
internal class MonthDrag(private val top: Boolean, private val bottom: Boolean, private val limit: Float) {
    private var direction = 0
    private var cancelled = false

    fun update(x: Float, y: Float): Int {
        if (cancelled || maxOf(abs(x), abs(y)) < limit / 5) return 0
        val sign = if (y > 0) 1 else -1
        if (abs(x) >= abs(y) || (sign > 0 && !top) || (sign < 0 && !bottom) ||
            (direction != 0 && sign != direction)) {
            cancelled = true
            return 0
        }
        direction = sign
        return if (abs(y) >= limit) sign * 2 else sign
    }
}
