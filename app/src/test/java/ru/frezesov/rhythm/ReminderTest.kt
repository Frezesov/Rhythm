package ru.frezesov.rhythm

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.ZonedDateTime

class ReminderTest {
    private val now = ZonedDateTime.parse("2026-12-29T10:00:00+03:00[Europe/Moscow]")
    private val item = Subscription(1, "Prime", price = 9999, due = LocalDate.of(2027, 1, 1))
    private fun plan(vararg rows: Subscription, days: Int = 3, at: ZonedDateTime = now,
                     sent: Set<Long> = emptySet(), minutes: Int = DEFAULT_TIME) =
        reminderPlan(rows.toList(), sent, ReminderSettings(days, minutes), at)

    @Test fun offByDefaultWithIndependentOverrides() {
        val custom = item.copy(id = 2, reminder = 3)
        assertEquals(listOf(custom), plan(item, custom, days = SILENT).ready)
        assertNull(plan(item.copy(reminder = SILENT), days = 1).next)
    }

    @Test fun chosenTimeAndYearBoundary() {
        assertEquals(now.plusMinutes(25), plan(item, minutes = 625).next)
        assertTrue(plan(item, minutes = 625).ready.isEmpty())
        assertEquals(listOf(item), plan(item).ready)
        assertEquals(now.plusDays(3), plan(item, days = 0).next)
    }

    @Test fun lateButNotOverdue() {
        assertEquals(listOf(item), plan(item, at = now.plusDays(3).plusHours(1)).ready)
        assertTrue(plan(item, at = now.plusDays(4)).ready.isEmpty())
        assertTrue(plan(item.copy(archived = true)).ready.isEmpty())
    }

    @Test fun simultaneousRemindersAndNextAlarm() {
        val tomorrow = item.copy(id = 2, reminder = 2)
        val same = item.copy(id = 3)
        val p = plan(tomorrow, item, item.copy(id = 4, reminder = 0), same)
        assertEquals(listOf(item, same), p.ready)
        assertEquals(now.plusDays(1), p.next)
    }

    @Test fun noDuplicateAndPaidAdvances() {
        val after = item.copy(due = item.next())
        val p = plan(item, sent = setOf(1))
        assertTrue(p.ready.isEmpty())
        assertNull(p.next)
        assertEquals(listOf(item), p.relevant)
        assertEquals(now.plusMonths(1), plan(after).next)
        assertTrue(plan(after).relevant.isEmpty())
        assertNull(plan().next)
    }

    @Test fun springClockChangePreservesLocalHour() {
        val start = ZonedDateTime.parse("2027-03-26T14:00+01:00[Europe/Berlin]")
        val date = item.copy(due = LocalDate.of(2027, 3, 31))
        assertEquals("2027-03-28T10:00+02:00[Europe/Berlin]", plan(date, at = start).next.toString())
    }

    @Test fun leapDayAndCustomLead() {
        val start = ZonedDateTime.parse("2028-02-01T14:00+03:00[Europe/Moscow]")
        val date = item.copy(due = LocalDate.of(2028, 3, 22), reminder = 22)
        assertEquals(LocalDate.of(2028, 2, 29), plan(date, at = start).next?.toLocalDate())
    }
}
