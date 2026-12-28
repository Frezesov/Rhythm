package ru.frezesov.rhythm

import java.time.LocalTime
import java.time.ZonedDateTime

const val SILENT = -1
const val MAX_LEAD = 365
const val DEFAULT_TIME = 10 * 60

data class ReminderSettings(val days: Int = SILENT, val minutes: Int = DEFAULT_TIME) {
    val time: LocalTime get() = LocalTime.of(minutes / 60, minutes % 60)
}

data class ReminderPlan(
    val ready: List<Subscription>,
    val next: ZonedDateTime?,
    val relevant: List<Subscription>
)

fun reminderPlan(
    subscriptions: List<Subscription>,
    reminded: Set<Long>,
    settings: ReminderSettings,
    now: ZonedDateTime
): ReminderPlan {
    val ready = mutableListOf<Subscription>()
    val relevant = mutableListOf<Subscription>()
    var next: ZonedDateTime? = null
    val today = now.toLocalDate()
    for (s in subscriptions) {
        val lead = s.reminder ?: settings.days
        if (s.archived || lead !in 0..MAX_LEAD || s.due < today) continue
        // Считаем календарные дни в местном времени, в том числе при смене часового пояса.
        val date = s.due.minusDays(lead.toLong())
        val at = date.atTime(settings.time).atZone(now.zone)
        if (at <= now) {
            relevant += s
            if (s.id !in reminded) ready += s
        } else if (s.id !in reminded && (next == null || at < next)) {
            next = at
        }
    }
    return ReminderPlan(ready, next, relevant)
}
