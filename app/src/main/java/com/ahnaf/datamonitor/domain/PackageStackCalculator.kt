package com.ahnaf.datamonitor.domain

data class StackPackageInput(
    val allowanceBytes: Long,
    val bonusBytes: Long,
    val startingUsageBytes: Long,
    val consuming: Boolean,
)

data class PackageStackCalculation(
    val totalAllowanceBytes: Long,
    val usedBytes: Long?,
    val remainingBytes: Long?,
    val usedPercent: Double?,
)

object PackageStackCalculator {
    fun calculate(
        packages: List<StackPackageInput>,
        currentCumulativeUsageBytes: Long?,
    ): PackageStackCalculation {
        val total = packages.fold(0L) { sum, plan ->
            safeAdd(sum, safeAdd(plan.allowanceBytes.coerceAtLeast(0), plan.bonusBytes.coerceAtLeast(0)))
        }
        val consuming = packages.firstOrNull { it.consuming }
        if (consuming == null || currentCumulativeUsageBytes == null) {
            return PackageStackCalculation(total, null, null, null)
        }
        val consumingTotal = safeAdd(
            consuming.allowanceBytes.coerceAtLeast(0),
            consuming.bonusBytes.coerceAtLeast(0),
        )
        val consumingUsed = calculateUsedBytes(
            currentCumulativeUsageBytes,
            consuming.startingUsageBytes,
        )
        val consumingRemaining = (consumingTotal - consumingUsed).coerceAtLeast(0)
        val queuedRemaining = packages.filterNot { it.consuming }.fold(0L) { sum, plan ->
            safeAdd(sum, safeAdd(plan.allowanceBytes.coerceAtLeast(0), plan.bonusBytes.coerceAtLeast(0)))
        }
        val remaining = safeAdd(consumingRemaining, queuedRemaining)
        val used = (total - remaining).coerceAtLeast(0)
        val percent = if (total == 0L) 0.0 else used.toDouble() / total * 100.0
        return PackageStackCalculation(total, used, remaining, percent)
    }

    private fun safeAdd(first: Long, second: Long): Long =
        if (Long.MAX_VALUE - first < second) Long.MAX_VALUE else first + second
}
