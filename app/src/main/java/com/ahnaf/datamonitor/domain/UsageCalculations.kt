package com.ahnaf.datamonitor.domain

fun calculateUsedBytes(currentCumulativeBytes: Long, startingUsageBytes: Long): Long =
    if (currentCumulativeBytes <= startingUsageBytes) 0 else currentCumulativeBytes - startingUsageBytes

fun calculateRemainingBytes(
    allowanceBytes: Long,
    bonusBytes: Long,
    usedBytes: Long,
): Long {
    val allowance = allowanceBytes.coerceAtLeast(0)
    val bonus = bonusBytes.coerceAtLeast(0)
    val used = usedBytes.coerceAtLeast(0)
    val totalAllowance = if (Long.MAX_VALUE - allowance < bonus) {
        Long.MAX_VALUE
    } else {
        allowance + bonus
    }
    return if (used >= totalAllowance) 0 else totalAllowance - used
}
