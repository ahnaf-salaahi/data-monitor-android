package com.ahnaf.datamonitor.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class UsageCalculationsTest {
    @Test
    fun usedBytesAreMeasuredFromStartingSnapshot() {
        assertEquals(750L, calculateUsedBytes(1_750, 1_000))
        assertEquals(0L, calculateUsedBytes(900, 1_000))
    }

    @Test
    fun remainingBytesIncludeBonusAndNeverBecomeNegative() {
        assertEquals(1_250L, calculateRemainingBytes(2_000, 500, 1_250))
        assertEquals(0L, calculateRemainingBytes(2_000, 0, 3_000))
    }

    @Test
    fun allowanceAdditionDoesNotOverflow() {
        assertEquals(Long.MAX_VALUE - 10, calculateRemainingBytes(Long.MAX_VALUE, 50, 10))
    }
}
