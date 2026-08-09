package com.ahnaf.datamonitor.domain

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit
import kotlin.math.ceil

enum class DataPlanStatus {
    ON_TRACK,
    HIGH_USAGE,
    LOW_DATA,
    EXHAUSTED,
    EXPIRED,
    UNLIMITED,
}

data class PlanCalculationInput(
    val allowanceBytes: Long,
    val bonusBytes: Long = 0,
    val startingUsageBytes: Long,
    val currentUsageBytes: Long?,
    val startTime: Long,
    val expiryTime: Long? = null,
    val unlimited: Boolean = false,
    val recentUsageBytes: Long? = null,
    val recentUsageStartTime: Long? = null,
)

data class PlanCalculation(
    val totalAllowanceBytes: Long?,
    val usedBytes: Long?,
    val remainingBytes: Long?,
    val usedPercent: Double?,
    val remainingPercent: Double?,
    val daysRemaining: Int?,
    val averageDailyUsageBytes: Long?,
    val recommendedDailyUsageBytes: Long?,
    val expectedDepletionTime: Long?,
    val status: DataPlanStatus,
)

data class BillingPeriod(val startTime: Long, val endTime: Long)

object DataPlanCalculator {
    private const val MILLIS_PER_DAY = 86_400_000L
    private const val LOW_DATA_PERCENT = 10.0
    private const val HIGH_USAGE_TOLERANCE_PERCENT = 10.0
    private const val MIN_RECENT_DAYS_FOR_PROJECTION = 2.0

    fun calculate(input: PlanCalculationInput, now: Long = System.currentTimeMillis()): PlanCalculation {
        val daysRemaining = input.expiryTime?.let { remainingDays(now, it) }
        val expired = input.expiryTime?.let { now >= it } == true
        val recentAverage = recentDailyAverage(input, now)

        if (input.unlimited) {
            val used = input.currentUsageBytes?.let {
                calculateUsedBytes(it, input.startingUsageBytes)
            }
            return PlanCalculation(
                totalAllowanceBytes = null,
                usedBytes = used,
                remainingBytes = null,
                usedPercent = null,
                remainingPercent = null,
                daysRemaining = daysRemaining,
                averageDailyUsageBytes = recentAverage,
                recommendedDailyUsageBytes = null,
                expectedDepletionTime = null,
                status = if (expired) DataPlanStatus.EXPIRED else DataPlanStatus.UNLIMITED,
            )
        }

        val allowance = safeAdd(
            input.allowanceBytes.coerceAtLeast(0),
            input.bonusBytes.coerceAtLeast(0),
        )
        val used = input.currentUsageBytes?.let {
            calculateUsedBytes(it, input.startingUsageBytes)
        }
        val remaining = used?.let { if (it >= allowance) 0 else allowance - it }
        val usedPercent = if (used == null) null else percent(used, allowance)
        val remainingPercent = if (remaining == null) null else percent(remaining, allowance)
        val recommended = if (remaining != null && daysRemaining != null && daysRemaining > 0) {
            remaining / daysRemaining
        } else {
            null
        }
        val depletion = if (
            remaining != null && recentAverage != null && recentAverage > 0 && remaining > 0
        ) {
            safeAdd(now, ceil(remaining / recentAverage.toDouble()).toLong() * MILLIS_PER_DAY)
        } else {
            null
        }

        val status = when {
            expired -> DataPlanStatus.EXPIRED
            remaining == 0L -> DataPlanStatus.EXHAUSTED
            remainingPercent != null && remainingPercent <= LOW_DATA_PERCENT -> DataPlanStatus.LOW_DATA
            isHighUsage(input, now, usedPercent) -> DataPlanStatus.HIGH_USAGE
            else -> DataPlanStatus.ON_TRACK
        }

        return PlanCalculation(
            totalAllowanceBytes = allowance,
            usedBytes = used,
            remainingBytes = remaining,
            usedPercent = usedPercent,
            remainingPercent = remainingPercent,
            daysRemaining = daysRemaining,
            averageDailyUsageBytes = recentAverage,
            recommendedDailyUsageBytes = recommended,
            expectedDepletionTime = depletion,
            status = status,
        )
    }

    fun recurringWifiPeriod(
        resetDay: Int,
        now: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): BillingPeriod {
        val safeResetDay = resetDay.coerceIn(1, 31)
        val current = Instant.ofEpochMilli(now).atZone(zoneId)
        val thisMonthReset = resetDate(current.year, current.monthValue, safeResetDay, zoneId)
        val start = if (current.isBefore(thisMonthReset)) {
            val previous = current.minusMonths(1)
            resetDate(previous.year, previous.monthValue, safeResetDay, zoneId)
        } else {
            thisMonthReset
        }
        val next = start.plusMonths(1).let {
            resetDate(it.year, it.monthValue, safeResetDay, zoneId)
        }
        return BillingPeriod(start.toInstant().toEpochMilli(), next.toInstant().toEpochMilli())
    }

    private fun recentDailyAverage(input: PlanCalculationInput, now: Long): Long? {
        val bytes = input.recentUsageBytes ?: return null
        val start = input.recentUsageStartTime ?: return null
        val days = (now - start).coerceAtLeast(0) / MILLIS_PER_DAY.toDouble()
        if (days < MIN_RECENT_DAYS_FOR_PROJECTION) return null
        return (bytes.coerceAtLeast(0) / days).toLong()
    }

    private fun isHighUsage(
        input: PlanCalculationInput,
        now: Long,
        usedPercent: Double?,
    ): Boolean {
        val expiry = input.expiryTime ?: return false
        if (usedPercent == null || expiry <= input.startTime) return false
        val elapsed = (now - input.startTime).coerceAtLeast(0)
        val duration = expiry - input.startTime
        val elapsedPercent = elapsed.toDouble() / duration * 100.0
        return usedPercent > elapsedPercent + HIGH_USAGE_TOLERANCE_PERCENT
    }

    private fun remainingDays(now: Long, expiry: Long): Int =
        if (expiry <= now) 0 else ceil((expiry - now) / MILLIS_PER_DAY.toDouble()).toInt()

    private fun percent(value: Long, total: Long): Double =
        if (total <= 0) {
            if (value > 0) 100.0 else 0.0
        } else {
            (value.toDouble() / total * 100.0).coerceAtLeast(0.0)
        }

    private fun safeAdd(first: Long, second: Long): Long =
        if (Long.MAX_VALUE - first < second) Long.MAX_VALUE else first + second

    private fun resetDate(year: Int, month: Int, resetDay: Int, zoneId: ZoneId): ZonedDateTime {
        val first = LocalDate.of(year, month, 1)
        return first.withDayOfMonth(resetDay.coerceAtMost(first.lengthOfMonth())).atStartOfDay(zoneId)
    }
}
