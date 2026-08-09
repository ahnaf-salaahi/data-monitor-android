package com.ahnaf.datamonitor.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class PackageStackCalculatorTest {
    @Test
    fun consumingRemainingAndQueuedAllowancesAreCombined() {
        val result = PackageStackCalculator.calculate(
            listOf(
                StackPackageInput(10_000, 2_000, 1_000, consuming = true),
                StackPackageInput(5_000, 1_000, -1, consuming = false),
            ),
            currentCumulativeUsageBytes = 4_000,
        )
        assertEquals(18_000L, result.totalAllowanceBytes)
        assertEquals(3_000L, result.usedBytes)
        assertEquals(15_000L, result.remainingBytes)
    }
}
