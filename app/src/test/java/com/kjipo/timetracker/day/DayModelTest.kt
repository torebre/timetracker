package com.kjipo.timetracker.day

import com.kjipo.timetracker.database.TimeEntry
import junit.framework.TestCase.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class DayModelTest {

    private val zone = ZoneId.of("UTC")
    private val testDate = LocalDate.of(2024, 1, 15)
    private val startOfDay = testDate.atStartOfDay(zone).toInstant()
    private val endOfDay = testDate.plusDays(1).atStartOfDay(zone).toInstant()

    private fun entry(startHour: Int, stopHour: Int?): TimeEntry {
        val start = testDate.atStartOfDay(zone).toInstant().plusSeconds(startHour * 3600L)
        val stop = stopHour?.let { testDate.atStartOfDay(zone).toInstant().plusSeconds(it * 3600L) }
        return TimeEntry(taskId = 1, start = start, stop = stop)
    }

    @Test
    fun `empty list returns zero`() {
        assertEquals(0L, DayModel.computeTotalMinutesForDay(emptyList(), startOfDay, endOfDay))
    }

    @Test
    fun `entry fully within the day`() {
        val entries = listOf(entry(10, 11))
        assertEquals(60L, DayModel.computeTotalMinutesForDay(entries, startOfDay, endOfDay))
    }

    @Test
    fun `entry spanning 90 minutes within the day`() {
        val entries = listOf(entry(10, 11).copy(stop = startOfDay.plusSeconds(10 * 3600L + 90 * 60L)))
        assertEquals(90L, DayModel.computeTotalMinutesForDay(entries, startOfDay, endOfDay))
    }

    @Test
    fun `entry crossing start of day is clamped to startOfDay`() {
        // Started 2 hours before midnight, ends 1 hour into the day -> only 60 min counted
        val start = startOfDay.minusSeconds(2 * 3600L)
        val stop = startOfDay.plusSeconds(1 * 3600L)
        val entries = listOf(TimeEntry(taskId = 1, start = start, stop = stop))
        assertEquals(60L, DayModel.computeTotalMinutesForDay(entries, startOfDay, endOfDay))
    }

    @Test
    fun `entry crossing end of day is clamped to endOfDay`() {
        // Started 1 hour before midnight, ends 2 hours into next day -> only 60 min counted
        val start = endOfDay.minusSeconds(1 * 3600L)
        val stop = endOfDay.plusSeconds(2 * 3600L)
        val entries = listOf(TimeEntry(taskId = 1, start = start, stop = stop))
        assertEquals(60L, DayModel.computeTotalMinutesForDay(entries, startOfDay, endOfDay))
    }

    @Test
    fun `entry spanning entire day counts exactly 1440 minutes`() {
        val start = startOfDay.minusSeconds(3600L)
        val stop = endOfDay.plusSeconds(3600L)
        val entries = listOf(TimeEntry(taskId = 1, start = start, stop = stop))
        assertEquals(1440L, DayModel.computeTotalMinutesForDay(entries, startOfDay, endOfDay))
    }

    @Test
    fun `multiple entries are summed correctly`() {
        val entries = listOf(entry(8, 9), entry(10, 11), entry(14, 16))
        assertEquals(240L, DayModel.computeTotalMinutesForDay(entries, startOfDay, endOfDay))
    }

    @Test
    fun `running entry uses now when now is within the day`() {
        val start = startOfDay.plusSeconds(10 * 3600L)
        val now = startOfDay.plusSeconds(11 * 3600L)
        val entries = listOf(TimeEntry(taskId = 1, start = start, stop = null))
        assertEquals(60L, DayModel.computeTotalMinutesForDay(entries, startOfDay, endOfDay, now = now))
    }

    @Test
    fun `running entry is capped at endOfDay when now is after the day`() {
        // Started at 23:00, still running the next day -> only 60 min counted
        val start = endOfDay.minusSeconds(1 * 3600L)
        val now = endOfDay.plusSeconds(5 * 3600L)
        val entries = listOf(TimeEntry(taskId = 1, start = start, stop = null))
        assertEquals(60L, DayModel.computeTotalMinutesForDay(entries, startOfDay, endOfDay, now = now))
    }

    @Test
    fun `running entry that started before day is clamped at both boundaries`() {
        // Started before the day, still running during the day
        val start = startOfDay.minusSeconds(2 * 3600L)
        val now = startOfDay.plusSeconds(1 * 3600L)
        val entries = listOf(TimeEntry(taskId = 1, start = start, stop = null))
        assertEquals(60L, DayModel.computeTotalMinutesForDay(entries, startOfDay, endOfDay, now = now))
    }
}
