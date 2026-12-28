package ru.frezesov.rhythm

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import java.time.LocalDate
import java.time.YearMonth

import androidx.compose.ui.window.Dialog

@Composable
fun MonthBar(month: YearMonth, move: (YearMonth) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Round("back", W("Предыдущий месяц", "Previous month"), Color.Transparent) { move(month.minusMonths(1)) }
        Txt(W.month(month), 17, weight = 800, modifier = Modifier.weight(1f), center = true, lines = 1, fit = true)
        Round("go", W("Следующий месяц", "Next month"), Color.Transparent) { move(month.plusMonths(1)) }
    }
}

@Composable
private fun Grid(month: YearMonth, selected: LocalDate?, colors: Map<LocalDate, List<Color>>, choose: (LocalDate) -> Unit) {
    val offset = month.atDay(1).dayOfWeek.value - 1
    val labels = W("Пн Вт Ср Чт Пт Сб Вс", "Mo Tu We Th Fr Sa Su").split(" ")
    Row(Modifier.padding(vertical = 8.dp)) {
        labels.forEach { Txt(it, 12, C.subtle, 700, Modifier.weight(1f), center = true) }
    }
    repeat((month.lengthOfMonth() + offset + 6) / 7) { week ->
        Row {
            repeat(7) { col ->
                val day = week * 7 + col + 1 - offset
                Box(Modifier.weight(1f).height(43.dp), contentAlignment = Alignment.Center) {
                    if (day in 1..month.lengthOfMonth()) {
                        val date = month.atDay(day)
                        val active = date == selected
                        val label = W.date(date, true)
                        Box(Modifier.fillMaxSize().clip(RoundedCornerShape(14.dp)).semantics {
                            contentDescription = label
                            this.selected = active
                        }.clickable { choose(date) }, contentAlignment = Alignment.TopCenter) {
                            Box(Modifier.size(31.dp).background(when {
                                active -> Color(0xFF7051EA)
                                date == today -> C.soft
                                else -> Color.Transparent
                            }, CircleShape), contentAlignment = Alignment.Center) {
                                Txt(day.toString(), 14, when {
                                    active -> Color.White
                                    date == today -> C.purple
                                    else -> C.ink
                                }, 700)
                            }
                            Row(Modifier.align(Alignment.BottomCenter).padding(bottom = 5.dp),
                                horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                colors[date]?.take(3)?.forEach { Box(Modifier.size(5.dp).background(it, CircleShape)) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PickDate(initial: LocalDate, close: () -> Unit, pick: (LocalDate) -> Unit) {
    var month by remember { mutableStateOf(YearMonth.from(initial)) }
    Dialog(onDismissRequest = close) {
        Panel(Modifier.verticalScroll(rememberScrollState())) {
            Column(Modifier.padding(12.dp)) {
                MonthBar(month) { month = it }
                Grid(month, initial, emptyMap(), pick)
                Line()
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton(onClick = { pick(LocalDate.now()) }) { Txt(W("Сегодня", "Today"), 14, C.purple, 800) }
                    TextButton(onClick = close) { Txt(W("Отмена", "Cancel"), 14, C.subtle) }
                }
            }
        }
    }
}

private data class Event(val day: LocalDate, val sub: Subscription, val paid: Payment? = null)

@Composable
fun CalendarPage(ledger: Ledger, open: (Subscription) -> Unit) {
    var month by rememberSaveable { mutableStateOf(YearMonth.now()) }
    var selected by rememberSaveable { mutableStateOf<LocalDate?>(null) }
    val events = remember(ledger, month) {
        val due = ledger.active.flatMap { s -> s.datesIn(month).map { Event(it, s) } }
        val paid = ledger.paid(month).map { Event(it.date, ledger.byId.getValue(it.sub), it) }
        (due + paid).sortedBy { it.day }
    }
    val displayed = events.filter { selected == null || it.day == selected }
    val colors = events.groupBy({ it.day }, { if (it.paid != null) C.green else brand(it.sub.name).accent })
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp, 6.dp)) {
        Panel {
            Column(Modifier.padding(12.dp, 10.dp)) {
                MonthBar(month) { month = it; selected = null }
                Grid(month, selected, colors) { selected = if (selected == it) null else it }
            }
        }
        Gap(15)
        Row(Modifier.fillMaxWidth().padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Txt(selected?.let { W.date(it, true) } ?: W("Платежи за месяц", "Monthly schedule"), 18, weight = 800,
                modifier = Modifier.weight(1f))
            if (selected != null || month != YearMonth.from(today)) {
                val current = YearMonth.from(today)
                TextButton(onClick = {
                    if (selected != null) selected = null else month = current
                }) { Txt(if (selected != null) W("Весь месяц", "Full month") else W("Сегодня", "Today"), 13, C.purple, 700) }
            }
        }
        Gap()
        if (displayed.isEmpty()) EmptyNote("calendar", W("Нет платежей", "No payments"))
        else Panel {
            displayed.forEachIndexed { index, e ->
                if (index > 0) Line()
                val status = when {
                    e.paid != null -> W("Оплачено", "Paid")
                    e.day > e.sub.due -> W("Прогноз", "Estimated")
                    else -> W.countdown(e.day, today)
                }
                Entry(e.sub, W.date(e.day) + "  ·  " + status, e.paid?.price ?: e.sub.price,
                    e.paid?.money ?: e.sub.money, e.paid != null) { open(e.sub) }
            }
        }
        Spacer(Modifier.height(dockClearance))
    }
}

@Composable
fun Entry(s: Subscription, subtitle: String, value: Long, currency: Money, green: Boolean = false, tap: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = tap).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
        Logo(s.name, 39)
        Space()
        Column(Modifier.weight(1f)) {
            Txt(s.name, 15, weight = 800, lines = 1)
            Txt(subtitle, 12, if (green) C.green else C.subtle, 600)
        }
        Space(5)
        Txt(W.amount(value, currency), 15, weight = 800, modifier = Modifier.widthIn(max = 110.dp), lines = 1, fit = true)
    }
}

@Composable
fun EmptyNote(icon: String, title: String, detail: String? = null) {
    Panel {
        Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Glyph(icon, 31, C.purple)
            Gap()
            Txt(title, 16, weight = 800, center = true)
            if (detail != null) {
                Gap(6)
                Txt(detail, 14, C.subtle, 500, center = true)
            }
        }
    }
}
