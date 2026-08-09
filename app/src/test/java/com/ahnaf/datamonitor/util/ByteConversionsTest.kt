package com.ahnaf.datamonitor.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class ByteConversionsTest {
    @Test
    fun decimalGigabytesConvertToBytesAndBack() {
        assertEquals(2_500_000_000L, gbToBytes(2.5))
        assertEquals(2.5, bytesToGB(2_500_000_000L), 0.0)
    }

    @Test
    fun formatBytesUsesReadableDecimalUnits() {
        assertEquals("999 B", formatBytes(999))
        assertEquals("1.50 KB", formatBytes(1_500))
        assertEquals("2.00 GB", formatBytes(2_000_000_000))
    }

    @Test
    fun negativeGigabytesAreRejected() {
        assertThrows(IllegalArgumentException::class.java) { gbToBytes(-1.0) }
    }
}
