package ru.frezesov.rhythm

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class LedgerTest {
    private val jan = Subscription(1, "Plus", price = 9999, due = LocalDate.of(2028, 1, 31))

    @Test fun shortFebruaryPreservesDay() {
        val feb = jan.copy(due = jan.next())
        assertEquals("2028-02-29", feb.due.toString())
        assertEquals("2028-03-31", feb.next().toString())
    }

    @Test fun yearlyLeapDayReturns() {
        var item = jan.copy(cycle = Cycle.YEAR, due = jan.next(), anchor = 29)
        assertEquals("2029-02-28", item.next().toString())
        repeat(4) { item = item.copy(due = item.next()) }
        assertEquals("2032-02-29", item.due.toString())
    }

    @Test fun quarter() {
        val q = jan.copy(cycle = Cycle.QUARTER)
        assertEquals("2028-04-30", q.next().toString())
        assertTrue(q.datesIn(YearMonth.of(2028, 2)).isEmpty())
        assertEquals(31, q.datesIn(YearMonth.of(2028, 7)).single().dayOfMonth)
    }

    @Test fun weeklyCalendar() {
        val w = jan.copy(cycle = Cycle.WEEK)
        assertEquals(listOf(31), w.datesIn(YearMonth.of(2028, 1)).map { it.dayOfMonth })
        assertEquals(listOf(7,14,21,28), w.datesIn(YearMonth.of(2028, 2)).map { it.dayOfMonth })
        assertEquals(5, w.datesIn(YearMonth.of(2028, 5)).size)
    }

    @Test fun calendarExcludesPastAndArchive() {
        assertTrue(jan.datesIn(YearMonth.of(2027, 12)).isEmpty())
        assertTrue(jan.copy(archived = true).datesIn(YearMonth.of(2028, 1)).isEmpty())
    }

    @Test fun budgetPerCurrency() {
        val l = Ledger(listOf(jan, jan.copy(id = 2, price = 100, cycle = Cycle.YEAR),
            jan.copy(id = 3, money = Money.USD, price = 100, cycle = Cycle.WEEK), jan.copy(id = 4, archived = true)))
        assertEquals(mapOf(Money.RUB to 120088L, Money.USD to 5200L), l.budget(true))
        assertEquals(mapOf(Money.RUB to 10007L, Money.USD to 433L), l.budget(false))
    }

    @Test fun amountInput() {
        for (price in listOf("1 234,5","1234.50","1 234,50")) assertEquals(123450L, parsePrice(price))
        for (price in listOf("", "0", "0.00", "-10", "0.001", "4..3", "1e10", "1000000000")) assertNull(parsePrice(price))
        assertEquals(1L, parsePrice("0,01"))
        assertEquals("12.05", priceText(1205))
    }

    @Test fun paidMonthFollowsPaymentDate() {
        val p = Payment(1, 1, jan.due.minusMonths(1), jan.due, jan.next(), jan.price, jan.money, jan.cycle, jan.anchor)
        val after = jan.copy(due = jan.next(), price = 100)
        val l = Ledger(listOf(after), listOf(p))
        assertEquals(9999L, l.paid(YearMonth.of(2027,12)).single().price)
        assertTrue(l.paid(YearMonth.of(2028,1)).isEmpty())
        assertTrue(p.canUndo(after))
        assertFalse(p.canUndo(after.copy(anchor = 29)))
        assertFalse(p.canUndo(after.copy(cycle = Cycle.YEAR)))
    }
}
