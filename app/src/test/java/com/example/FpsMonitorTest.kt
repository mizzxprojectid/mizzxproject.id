package com.example

import com.example.overlay.FpsMonitor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class FpsMonitorTest {

    @Test
    fun parseSurfaceFlingerLatency_calculates60FpsAccurately() {
        val frameStepNs = 16_666_667L
        val baseNs = 1_000_000_000_000L
        val lines = buildString {
            appendLine("16666666")
            // Include invalid sentinel rows (0 and Long.MAX_VALUE) that SurfaceFlinger emits
            appendLine("0\t0\t0")
            for (i in 0..60) {
                val present = baseNs + i * frameStepNs
                appendLine("${present - 2_000_000L}\t$present\t${present + 1_000_000L}")
            }
            appendLine("${Long.MAX_VALUE}\t${Long.MAX_VALUE}\t${Long.MAX_VALUE}")
        }

        val result = FpsMonitor.parseSurfaceFlingerLatency(lines)
        assertNotNull(result)
        val (fps, frameTimeMs) = result!!
        assertEquals(60, fps)
        assertEquals(16.67f, frameTimeMs, 0.1f)
    }

    @Test
    fun parseSurfaceFlingerLatency_calculates120FpsAccurately() {
        val frameStepNs = 8_333_333L
        val baseNs = 5_000_000_000_000L
        val lines = buildString {
            appendLine("8333333")
            for (i in 0..120) {
                val present = baseNs + i * frameStepNs
                appendLine("${present - 1_000_000L}\t$present\t${present + 500_000L}")
            }
        }

        val result = FpsMonitor.parseSurfaceFlingerLatency(lines)
        assertNotNull(result)
        val (fps, frameTimeMs) = result!!
        assertEquals(120, fps)
        assertEquals(8.33f, frameTimeMs, 0.1f)
    }

    @Test
    fun parseSurfaceFlingerLatency_returnsNullForInsufficientOrEmptyData() {
        assertNull(FpsMonitor.parseSurfaceFlingerLatency(""))
        assertNull(FpsMonitor.parseSurfaceFlingerLatency("16666666\n0\t0\t0\n"))
        assertNull(FpsMonitor.parseSurfaceFlingerLatency("1000\t2000\t3000\n"))
    }
}
