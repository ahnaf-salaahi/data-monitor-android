package com.ahnaf.datamonitor.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneOffset

class DataPlanCalculatorTest {
    private val day = 86_400_000L

    @Test
    fun limitedPlanCalculatesAllowanceUsageAndRemaining() {
        val result = DataPlanCalculator.calculate(
            PlanCalculationInput(
                allowanceBytes = 10_000,
                bonusBytes = 2_000,
                startingUsageBytes = 1_000,
                currentUsageBytes = 4_000,
                startTime = 0,
                expiryTime = 10 * day,
            ),
            now = 5 * day,
        )
        assertEquals(12_000L, result.totalAllowanceBytes)
        assertEquals(3_000L, result.usedBytes)
        assertEquals(9_000L, result.remainingBytes)
        assertEquals(25.0, result.usedPercent!!, 0.001)
        assertEquals(75.0, result.remainingPercent!!, 0.001)
        assertEquals(5, result.daysRemaining)
        assertEquals(1_800L, result.recommendedDailyUsageBytes)
        assertEquals(DataPlanStatus.ON_TRACK, result.status)
    }

    @Test
    fun overUsageIsExhaustedAndClamped() {
        val result = DataPlanCalculator.calculate(
            PlanCalculationInput(1_000, 0, 100, 2_000, 0, 10 * day),
            now = day,
        )
        assertEquals(1_900L, result.usedBytes)
        assertEquals(0L, result.remainingBytes)
        assertEquals(DataPlanStatus.EXHAUSTED, result.status)
    }

    @Test
    fun expiredWinsOverExhausted() {
        val result = DataPlanCalculator.calculate(
            PlanCalculationInput(1_000, 0, 0, 2_000, 0, day),
            now = 2 * day,
        )
        assertEquals(DataPlanStatus.EXPIRED, result.status)
    }

    @Test
    fun unlimitedOnlyReportsUsage() {
        val result = DataPlanCalculator.calculate(
            PlanCalculationInput(0, 0, 500, 1_500, 0, null, unlimited = true),
            now = day,
        )
        assertEquals(DataPlanStatus.UNLIMITED, result.status)
        assertEquals(1_000L, result.usedBytes)
        assertNull(result.remainingBytes)
        assertNull(result.usedPercent)
    }

    @Test
    fun missingUsageDoesNotInventValues() {
        val result = DataPlanCalculator.calculate(
            PlanCalculationInput(1_000, 0, 0, null, 0, null),
            now = day,
        )
        assertNull(result.usedBytes)
        assertNull(result.remainingBytes)
        assertEquals(DataPlanStatus.ON_TRACK, result.status)
    }

    @Test
    fun recentAverageProducesDepletionEstimateAfterTwoDays() {
        val result = DataPlanCalculator.calculate(
            PlanCalculationInput(
                allowanceBytes = 10_000,
                startingUsageBytes = 0,
                currentUsageBytes = 4_000,
                startTime = 0,
                expiryTime = 20 * day,
                recentUsageBytes = 3_000,
                recentUsageStartTime = 2 * day,
            ),
            now = 5 * day,
        )
        assertEquals(1_000L, result.averageDailyUsageBytes)
        assertEquals(11 * day, result.expectedDepletionTime)
    }

    @Test
    fun recurringPeriodClampsResetDayToMonthLength() {
        val now = LocalDateTime.of(2026, 2, 20, 12, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
        val period = DataPlanCalculator.recurringWifiPeriod(31, now, ZoneOffset.UTC)
        val start = java.time.Instant.ofEpochMilli(period.startTime).atZone(ZoneOffset.UTC).toLocalDate()
        val end = java.time.Instant.ofEpochMilli(period.endTime).atZone(ZoneOffset.UTC).toLocalDate()
        assertEquals("2026-01-31", start.toString())
        assertEquals("2026-02-28", end.toString())
    }
}
