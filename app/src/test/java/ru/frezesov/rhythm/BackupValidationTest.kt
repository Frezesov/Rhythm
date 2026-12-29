package ru.frezesov.rhythm

import org.junit.Assert.*
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class BackupValidationTest {
    private val day = LocalDate.of(2028, 1, 31)
    private val s = Subscription(1, "Plus", price = 9900, due = day)
    private val p = Payment(1, s.id, day, day, s.next(), s.price, s.money, s.cycle, s.anchor)
    private val ledger = Ledger(listOf(s.copy(due = s.next())), listOf(p))
    private val mark = ReminderMark(1, day)
    private val copy = Backup(Instant.now(), ledger, listOf(mark))

    private fun rejected(backup: Backup) {
        assertTrue(runCatching { backup.validate() }.exceptionOrNull() is IllegalArgumentException)
    }

    @Test fun rejectsMissingLinksDuplicatesAndImpossibleSchedules() {
        copy.validate()
        for (bad in listOf(
            ledger.copy(all = listOf(s, s)), ledger.copy(history = listOf(p, p)),
            ledger.copy(history = listOf(p.copy(sub = 2))), ledger.copy(history = listOf(p.copy(next = day))),
            ledger.copy(all = listOf(s.copy(anchor = 30))), ledger.copy(all = listOf(s.copy(price = 0))),
            ledger.copy(all = listOf(s.copy(reminder = -2))), ledger.copy(all = listOf(s.copy(reminder = 366))),
            ledger.copy(all = listOf(s.copy(id = Long.MAX_VALUE))),
            ledger.copy(reminders = ReminderSettings(1, 1440)), ledger.copy(budgets = mapOf(Money.RUB to -1))
        )) rejected(copy.copy(ledger = bad))
        rejected(copy.copy(marks = listOf(mark, mark)))
        rejected(copy.copy(marks = listOf(mark.copy(sub = 2))))
    }

    @Test fun historicalTermsAreIndependentOfCurrentPriceCurrencyAndCycle() {
        val changed = s.copy(price = 555, money = Money.GBP, cycle = Cycle.YEAR)
        copy.copy(ledger = ledger.copy(all = listOf(changed))).validate()
    }
}
