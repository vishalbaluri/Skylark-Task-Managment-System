package com.skylark.tasks.core.common.time

import org.junit.Assert.assertEquals
import org.junit.Test

class OrgClockTest {
    @Test
    fun shiftDateKey_handlesForwardAndBackward() {
        assertEquals("2026-12-13", OrgClock.shiftDateKey("2026-12-12", 1))
        assertEquals("2026-12-11", OrgClock.shiftDateKey("2026-12-12", -1))
        assertEquals("2027-01-01", OrgClock.shiftDateKey("2026-12-31", 1))
    }
}
