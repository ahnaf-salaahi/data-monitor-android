package com.ahnaf.datamonitor.util

import java.util.Locale
import kotlin.math.roundToLong

private const val BYTES_PER_KB = 1_000L
private const val BYTES_PER_MB = 1_000_000L
private const val BYTES_PER_GB = 1_000_000_000L

fun bytesToGB(bytes: Long): Double = bytes / BYTES_PER_GB.toDouble()

fun gbToBytes(gigabytes: Double): Long {
    require(gigabytes.isFinite() && gigabytes >= 0.0) {
        "Gigabytes must be a finite, non-negative value"
    }
    val bytes = gigabytes * BYTES_PER_GB
    require(bytes <= Long.MAX_VALUE.toDouble()) { "Gigabyte value is too large" }
    return bytes.roundToLong()
}

fun formatBytes(bytes: Long): String {
    val safeBytes = bytes.coerceAtLeast(0)
    return when {
        safeBytes < BYTES_PER_KB -> "$safeBytes B"
        safeBytes < BYTES_PER_MB -> formatUnit(safeBytes / BYTES_PER_KB.toDouble(), "KB")
        safeBytes < BYTES_PER_GB -> formatUnit(safeBytes / BYTES_PER_MB.toDouble(), "MB")
        else -> formatUnit(safeBytes / BYTES_PER_GB.toDouble(), "GB")
    }
}

private fun formatUnit(value: Double, unit: String): String =
    String.format(Locale.US, "%.2f %s", value, unit)
