package ru.frezesov.rhythm

import java.text.NumberFormat
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

class Words(val en: Boolean) {
    val locale: Locale = if (en) Locale.US else Locale.forLanguageTag("ru-RU")

    operator fun invoke(ru: String, english: String) = if (en) english else ru

    fun amount(cents: Long, currency: Money): String {
        val number = NumberFormat.getNumberInstance(locale).apply {
            minimumFractionDigits = if (cents % 100 == 0L) 0 else 2
            maximumFractionDigits = 2
        }.format(cents.toBigDecimal().movePointLeft(2))
        return if (en && currency in setOf(Money.USD, Money.EUR, Money.GBP, Money.INR, Money.CNY))
            currency.symbol + number else "$number ${currency.symbol}"
    }

    fun date(day: LocalDate, year: Boolean = false): String {
        val fmt = if (year) this("d MMMM yyyy", "MMM d, yyyy") else this("d MMM", "MMM d")
        return day.format(DateTimeFormatter.ofPattern(fmt, locale)).removeSuffix(".")
    }

    fun month(month: YearMonth): String =
        month.format(DateTimeFormatter.ofPattern("LLLL yyyy", locale)).replaceFirstChar { it.titlecase(locale) }

    fun cycle(cycle: Cycle) = when (cycle) {
        Cycle.WEEK -> this("Раз в неделю", "Weekly")
        Cycle.MONTH -> this("Раз в месяц", "Monthly")
        Cycle.QUARTER -> this("Раз в 3 месяца", "Every 3 months")
        Cycle.HALF -> this("Раз в полгода", "Every 6 months")
        Cycle.YEAR -> this("Раз в год", "Yearly")
    }

    fun short(cycle: Cycle) = when (cycle) {
        Cycle.WEEK -> this("неделя", "week")
        Cycle.MONTH -> this("месяц", "month")
        Cycle.QUARTER -> this("3 месяца", "3 months")
        Cycle.HALF -> this("полгода", "6 months")
        Cycle.YEAR -> this("год", "year")
    }

    private fun plural(n: Int, one: String, few: String, many: String) = when {
        n % 100 in 11..14 -> many
        n % 10 == 1 -> one
        n % 10 in 2..4 -> few
        else -> many
    }

    fun count(n: Int) = if (en) "$n " + if (n == 1) "subscription" else "subscriptions"
        else "$n " + plural(n, "подписка", "подписки", "подписок")

    fun payments(n: Int) = if (en) "$n " + if (n == 1) "payment" else "payments"
        else "$n " + plural(n, "платёж", "платежа", "платежей")

    fun reminder(days: Int?): String = when (days) {
        null -> this("Как в настройках", "Use default")
        SILENT -> this("Выкл.", "Off")
        0 -> this("В день оплаты", "On the due date")
        else -> if (en) "$days " + (if (days == 1) "day" else "days") + " before"
            else "За $days " + plural(days, "день", "дня", "дней")
    }

    fun countdown(day: LocalDate, today: LocalDate): String {
        val days = ChronoUnit.DAYS.between(today, day).toInt()
        val n = kotlin.math.abs(days)
        val span = if (en) "$n " + if (n == 1) "day" else "days" else "$n " + plural(n, "день", "дня", "дней")
        return when {
            days < 0 -> this("Просрочено на $span", "$span overdue")
            days == 0 -> this("Сегодня", "Today")
            days == 1 -> this("Завтра", "Tomorrow")
            else -> this("Через $span", "In $span")
        }
    }
}
