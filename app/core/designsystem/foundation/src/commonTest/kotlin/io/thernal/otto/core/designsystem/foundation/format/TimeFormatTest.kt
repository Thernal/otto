package io.thernal.otto.core.designsystem.foundation.format

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.datetime.TimeZone

class TimeFormatTest {
    private val now = Instant.parse("2026-11-20T10:00:00Z")
    private val zone = TimeZone.UTC

    private fun ago(duration: Duration): String {
        return age(at = now - duration, now = now, timeZone = zone)
    }

    private fun ahead(duration: Duration): String {
        return age(at = now + duration, now = now, timeZone = zone)
    }

    @Test
    fun `under a minute is now`() {
        assertEquals("now", ago(0.seconds))
        assertEquals("now", ago(59.seconds))
    }

    @Test
    fun `a minute to under an hour is in minutes`() {
        assertEquals("1m", ago(60.seconds))
        assertEquals("59m", ago(59.minutes))
    }

    @Test
    fun `an hour to under a day is in hours`() {
        assertEquals("1h", ago(60.minutes))
        assertEquals("23h", ago(23.hours))
    }

    @Test
    fun `a day to under a hundred days is in days`() {
        assertEquals("1d", ago(24.hours))
        assertEquals("12d", ago(12.days))
        assertEquals("99d", ago(99.days))
    }

    @Test
    fun `a hundred days or more is the date`() {
        assertEquals("12 Aug", ago(100.days))
    }

    @Test
    fun `another year adds the year`() {
        val at = Instant.parse("2025-11-12T08:00:00Z")
        assertEquals("12 Nov 2025", age(at = at, now = now, timeZone = zone))
    }

    @Test
    fun `the future reads the same by the absolute difference`() {
        assertEquals("now", ahead(30.seconds))
        assertEquals("47m", ahead(47.minutes))
        assertEquals("2h", ahead(2.hours))
        assertEquals("6d", ahead(6.days))
        assertEquals("28 Feb 2027", ahead(100.days))
    }

    @Test
    fun `the date follows the time zone`() {
        val at = Instant.parse("2026-08-01T23:30:00Z")
        assertEquals("2 Aug", age(at = at, now = now, timeZone = TimeZone.of("Asia/Baku")))
    }

    @Test
    fun `the clock is 24 hours with two digits`() {
        assertEquals("09:50", clock(Instant.parse("2026-11-20T09:50:00Z"), zone))
        assertEquals("00:05", clock(Instant.parse("2026-11-20T00:05:00Z"), zone))
        assertEquals("23:59", clock(Instant.parse("2026-11-20T23:59:30Z"), zone))
        assertEquals("13:50", clock(Instant.parse("2026-11-20T09:50:00Z"), TimeZone.of("Asia/Baku")))
    }
}
