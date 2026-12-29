package ru.frezesov.rhythm

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class ScheduleTest {
    private val last = LocalDate.of(2028, 12, 31)
    private val current = YearMonth.from(last)
    private val s = Subscription(1, "Plus", price = 99990, due = last)
    private val paid = Payment(1, 1, last.minusDays(1), last, s.next(), 1999, Money.USD, Cycle.MONTH, 31)

    @Test fun sevenDatesAcrossYearEndExcludePastAndPaid() {
        val records = listOf(s, s.copy(id = 2, due = last.plusDays(6), anchor = 6),
            s.copy(id = 3, due = last.plusDays(7), anchor = 7), s.copy(id = 4, archived = true),
            s.copy(id = 5, due = last.minusDays(1), anchor = 30))
        val data = Ledger(records, listOf(paid.copy(date = last)))
        val week = data.nextWeek(last)
        assertEquals(listOf(last, last.plusDays(6)), week.map { it.day })
        assertEquals(mapOf(Money.RUB to MonthCost(0, 199980)), week.totals())
        assertTrue(DueFilter.WEEK.accepts(records[1], last))
        assertFalse(DueFilter.WEEK.accepts(records[2], last))
        assertTrue(DueFilter.OVERDUE.accepts(records.last(), last))
        assertTrue(DueFilter.ARCHIVE.accepts(records[3], last))
        assertFalse(DueFilter.TODAY.accepts(records[3], last))
    }

    @Test fun forecastsCountEveryOccurrenceInCalendarMonth() {
        val weekly = s.copy(cycle = Cycle.WEEK, due = LocalDate.of(2028, 12, 1), price = 10000)
        val data = Ledger(listOf(weekly))
        val month = data.schedule(current)
        assertEquals(5, month.size)
        assertEquals(4, month.count { it.estimated })
        assertEquals(MonthCost(0, 50000), month.totals()[Money.RUB])
        assertEquals(listOf(LocalDate.of(2029, 1, 5)), data.nextWeek(last).map { it.day })
    }

    @Test fun paidIsHistoricalEvenAfterArchiveOrCurrencyChange() {
        val data = Ledger(listOf(s.copy(archived = true), s.copy(id = 2)), listOf(paid))
        val sums = data.schedule(current).totals()
        assertEquals(MonthCost(1999, 0), sums[Money.USD])
        assertEquals(MonthCost(0, 99990), sums[Money.RUB])
        assertTrue(data.schedule(current.plusMonths(1)).all { it.estimated && it.sub.id == 2L })
    }

    @Test fun trendsPreserveEmptyMonthsAndUseDateOfPayment() {
        val data = Ledger(listOf(s), listOf(paid, paid.copy(id = 2, date = last.minusMonths(2)),
            paid.copy(id = 3, date = last.minusMonths(2)), paid.copy(id = 4, money = Money.EUR)))
        val points = data.spendingTrend(Money.USD, current.plusMonths(2))
        assertEquals(6, points.size)
        assertEquals(listOf(0L, 3998L, 0L, 1999L, 0L, 0L), points.map { it.amount })
        assertEquals(current.minusMonths(3), points.first().month)
        assertEquals(current.plusMonths(2), points.last().month)
    }

    @Test fun advancePaymentDoesNotCountTheSameChargeTwice() {
        val data = Ledger(listOf(s.copy(due = s.next())), listOf(paid))
        assertTrue(data.nextWeek(last.minusDays(3)).isEmpty())
        assertEquals(mapOf(Money.USD to MonthCost(1999, 0)), data.schedule(current).totals())
    }
}
