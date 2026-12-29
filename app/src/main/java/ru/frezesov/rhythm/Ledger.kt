package ru.frezesov.rhythm

import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

enum class Cycle(val months: Int, val timesPerYear: Int) {
    WEEK(0, 52), MONTH(1, 12), QUARTER(3, 4), HALF(6, 2), YEAR(12, 1)
}

enum class Money(val symbol: String) {
    RUB("₽"), USD("$"), EUR("€"), KZT("₸"), BYN("Br"), UAH("₴"), GBP("£"), TRY("₺"),
    CNY("¥"), INR("₹"), GEL("₾"), AMD("֏"), UZS("soʻm"), AED("AED"),
    AZN("₼"), KGS("сом"), MDL("MDL"), TJS("с."), PLN("zł"), CZK("Kč"), RSD("RSD"), CHF("CHF"),
    CAD("C$"), AUD("A$"), BRL("R$"), MXN("MX$"), JPY("JP¥"), KRW("₩"), THB("฿"), VND("₫"), IDR("Rp")
}

enum class Category(val ru: String, val en: String) {
    VIDEO("Кино и видео", "Video"),
    MUSIC("Музыка", "Music"),
    AI("Нейросети", "AI"),
    WORK("Работа", "Productivity"),
    CLOUD("Облако", "Cloud"),
    SOCIAL("Общение", "Social"),
    GAMES("Игры", "Games"),
    SHOPPING("Покупки", "Shopping"),
    SECURITY("Безопасность", "Security"),
    LEARNING("Учёба и книги", "Learning"),
    HEALTH("Здоровье", "Health"),
    OTHER("Другое", "Other")
}

data class Subscription(
    val id: Long = 0,
    val name: String,
    val plan: String = "",
    val price: Long,
    val money: Money = Money.RUB,
    val cycle: Cycle = Cycle.MONTH,
    val due: LocalDate,
    val anchor: Int = due.dayOfMonth,
    val archived: Boolean = false,
    // null — общий срок, -1 — отключено, 0 — в день оплаты.
    val reminder: Int? = null,
    val category: Category? = null,
    val note: String = ""
) {
    val yearly get() = price * cycle.timesPerYear

    private fun occurrence(n: Long): LocalDate {
        if (cycle == Cycle.WEEK) return due.plusWeeks(n)
        // После короткого месяца возвращаемся к исходному дню списания.
        val month = YearMonth.from(due).plusMonths(cycle.months * n)
        return month.atDay(minOf(anchor, month.lengthOfMonth()))
    }

    fun next() = occurrence(1)

    fun datesIn(month: YearMonth): List<LocalDate> {
        if (archived || due > month.atEndOfMonth()) return emptyList()
        if (cycle != Cycle.WEEK) {
            val offset = ChronoUnit.MONTHS.between(YearMonth.from(due), month)
            return if (offset % cycle.months == 0L) listOf(occurrence(offset / cycle.months)) else emptyList()
        }
        val n = (ChronoUnit.DAYS.between(due, month.atDay(1)).coerceAtLeast(0) + 6) / 7
        return generateSequence(occurrence(n)) { it.plusWeeks(1) }.takeWhile { it <= month.atEndOfMonth() }.toList()
    }
}

data class Payment(
    val id: Long, val sub: Long, val date: LocalDate, val due: LocalDate,
    val next: LocalDate, val price: Long, val money: Money, val cycle: Cycle, val anchor: Int
) {
    fun canUndo(s: Subscription) = s.id == sub && next == s.due && cycle == s.cycle && anchor == s.anchor
}

data class Ledger(
    val all: List<Subscription> = emptyList(),
    val history: List<Payment> = emptyList(),
    val budgets: Map<Money, Long> = emptyMap(),
    val reminders: ReminderSettings = ReminderSettings()
) {
    val active = all.filterNot { it.archived }.sortedWith(compareBy({ it.due }, { it.name.lowercase() }))
    val byId = all.associateBy { it.id }

    fun budget(annual: Boolean): Map<Money, Long> =
        active.groupBy { it.money }.mapValues { (_, rows) ->
            val total = rows.sumOf { it.yearly }
            if (annual) total else monthly(total)
        }.toSortedMap()

    fun paid(month: YearMonth) = history.filter { YearMonth.from(it.date) == month }
}

fun monthly(yearly: Long) = (yearly + 6) / 12

private val amountPattern = Regex("""[0-9]{1,9}([.,][0-9]{0,2})?""")
fun parsePrice(text: String): Long? {
    val clean = text.filterNot { it.isWhitespace() }
    if (!amountPattern.matches(clean)) return null
    val parts = clean.split('.', ',')
    return (parts[0].toLong() * 100 + parts.getOrElse(1) { "" }.padEnd(2, '0').toLong()).takeIf { it > 0 }
}

fun priceText(value: Long) = (value / 100).toString() +
    if (value % 100 == 0L) "" else "." + (value % 100).toString().padStart(2, '0')
