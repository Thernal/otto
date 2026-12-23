package io.thernal.otto.desktop.home

import com.sun.management.OperatingSystemMXBean
import java.io.File
import java.lang.management.ManagementFactory

/**
 * This computer's CPU and storage, read here: as they are now, the daemon sends them when they moved enough. The CPU is the whole system's load
 * since the last read; the storage is the disk the home folder is on.
 */
object HereMeters {
    private val system = ManagementFactory.getOperatingSystemMXBean() as? OperatingSystemMXBean

    fun cpu(): Int? = system?.cpuLoad?.takeIf { it >= 0 }?.let { (it * PERCENT).toInt() }

    /** Used and total, in GB. */
    fun storage(): Pair<Double, Double>? {
        val disk = File(System.getProperty("user.home"))
        val total = disk.totalSpace.takeIf { it > 0 } ?: return null
        return (total - disk.usableSpace) / GIGABYTE to total / GIGABYTE
    }

    private const val PERCENT = 100
    private const val GIGABYTE = 1_000_000_000.0
}
