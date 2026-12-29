package ru.frezesov.rhythm

import java.time.LocalDate
import java.time.YearMonth

data class Event(val day: LocalDate, val sub: Subscription, val paid: Payment? = null) {
    val amount get() = paid?.price ?: sub.price
    val currency get() = paid?.money ?: sub.money
    val estimated get() = paid == null && day > sub.due
}

fun Ledger.schedule(month: YearMonth): List<Event> {
    val due = active.flatMap { s -> s.datesIn(month).map { Event(it, s) } }
    val recorded = paid(month).map { Event(it.date, byId.getValue(it.sub), it) }
    return (due + recorded).sortedBy { it.day }
}

fun Ledger.nextWeek(start: LocalDate): List<Event> {
    val end = start.plusDays(6)
    val months = listOf(YearMonth.from(start), YearMonth.from(end)).distinct()
    return months.flatMap { month -> schedule(month) }.filter { it.paid == null && it.day in start..end }
}

data class MonthCost(val paid: Long = 0, val remaining: Long = 0) {
    val total get() = paid + remaining
}

fun List<Event>.totals(): Map<Money, MonthCost> = groupBy { it.currency }.mapValues { (_, rows) ->
    MonthCost(
        paid = rows.sumOf { if (it.paid != null) it.amount else 0L },
        remaining = rows.sumOf { if (it.paid == null) it.amount else 0L }
    )
}.toSortedMap()

data class MonthPoint(val month: YearMonth, val amount: Long)

fun Ledger.spendingTrend(currency: Money, end: YearMonth): List<MonthPoint> {
    val sums = history.asSequence().filter { it.money == currency }
        .groupBy { YearMonth.from(it.date) }.mapValues { (_, rows) -> rows.sumOf { it.price } }
    return (5 downTo 0).map { n ->
        val month = end.minusMonths(n.toLong())
        MonthPoint(month, sums[month] ?: 0L)
    }
}

enum class DueFilter {
    ALL, OVERDUE, TODAY, WEEK, ARCHIVE;

    fun accepts(s: Subscription, today: LocalDate): Boolean = when (this) {
        ALL -> !s.archived
        OVERDUE -> !s.archived && s.due < today
        TODAY -> !s.archived && s.due == today
        WEEK -> !s.archived && s.due in today..today.plusDays(6)
        ARCHIVE -> s.archived
    }
}
