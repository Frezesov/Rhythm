package ru.frezesov.rhythm

import java.time.Instant
import java.time.LocalDate

data class ReminderMark(val sub: Long, val due: LocalDate)

data class Backup(val created: Instant, val ledger: Ledger, val marks: List<ReminderMark>) {
    fun validate() {
        val records = ledger.all
        val ids = ledger.byId.keys
        require(created.epochSecond in 0..253402300799L)
        require(records.zipWithNext().all { (a, b) -> a.id < b.id })
        require(ledger.history.zipWithNext().all { (a, b) -> a.id > b.id })
        require(records.size <= MAX_SUBSCRIPTIONS && records.size == ids.size)
        require(ledger.history.size <= MAX_EVENTS && marks.size <= MAX_EVENTS)
        require(ledger.reminders.days in SILENT..MAX_LEAD && ledger.reminders.minutes in 0..1439)
        require(ledger.budgets.values.all { it in 1..MAX_PRICE })
        for (s in records) {
            require(s.id in 1..MAX_ID && s.name.isNotBlank() && s.price in 1..MAX_PRICE)
            require(s.name.length <= 60 && s.plan.length <= 60 && s.note.length <= 500)
            require(s.reminder == null || s.reminder in SILENT..MAX_LEAD)
            require(validDate(s.due, s.cycle, s.anchor))
        }
        val payments = mutableSetOf<Long>()
        for (p in ledger.history) {
            require(p.id in 1..MAX_ID && payments.add(p.id) && p.sub in ids && p.price in 1..MAX_PRICE)
            require(p.date.year in 1..9999 && validDate(p.due, p.cycle, p.anchor))
            val schedule = ledger.byId.getValue(p.sub).copy(due = p.due, cycle = p.cycle, anchor = p.anchor)
            require(schedule.next() == p.next)
        }
        require(marks.toSet().size == marks.size && marks.all { it.sub in ids && it.due.year in 1..9999 })
    }

    private fun validDate(date: LocalDate, cycle: Cycle, anchor: Int): Boolean =
        date.year in 1..9999 && anchor in 1..31 &&
            (cycle == Cycle.WEEK || date.dayOfMonth == minOf(anchor, date.lengthOfMonth()))

    companion object {
        const val MAX_SUBSCRIPTIONS = 10_000
        const val MAX_EVENTS = 50_000
        private const val MAX_PRICE = 99_999_999_999L
        // Оставляем запас для новых записей в таблицах с AUTOINCREMENT.
        private const val MAX_ID = Long.MAX_VALUE / 2
    }
}
