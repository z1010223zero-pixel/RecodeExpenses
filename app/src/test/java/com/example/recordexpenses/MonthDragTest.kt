package com.example.recordexpenses

import com.example.recordexpenses.domain.MonthDrag
import org.junit.Assert.assertEquals
import org.junit.Test

class MonthDragTest {
    @Test fun bothDirectionsWorkOnEmptyAndShortLists() {
        for (sign in listOf(-1, 1)) {
            val drag = MonthDrag(true, true, 100f)
            assertEquals(sign, drag.update(0f, sign * 65f))
            assertEquals(2 * sign, drag.update(0f, sign * 300f))
            assertEquals(0, drag.update(0f, 0f))
        }
    }

    @Test fun edgeIsCapturedAtTouchDown() {
        assertEquals(0, MonthDrag(false, false, 100f).update(0f, 500f))
        assertEquals(0, MonthDrag(true, false, 100f).update(0f, -500f))
        assertEquals(0, MonthDrag(false, true, 100f).update(0f, 500f))
    }

    @Test fun diagonalAndReversedDragsCancel() {
        val drag = MonthDrag(true, true, 100f)
        assertEquals(0, drag.update(300f, 110f))
        assertEquals(0, drag.update(0f, 120f))
        val reversed = MonthDrag(true, true, 100f)
        assertEquals(2, reversed.update(0f, 110f))
        assertEquals(0, reversed.update(0f, -110f))
    }
}
