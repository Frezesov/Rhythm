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
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.ui.input.pointer.pointerInput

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
                            val background by animateColorAsState(when {
                                active -> C.style.middle
                                date == today -> C.soft
                                else -> Color.Transparent
                            }, tween(160))
                            Box(Modifier.size(31.dp).background(background, CircleShape), contentAlignment = Alignment.Center) {
                                Txt(day.toString(), 14, when {
                                    active -> Color.White
                                    date == today -> C.accent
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
                    TextButton(onClick = { pick(LocalDate.now()) }) { Txt(W("Сегодня", "Today"), 14, C.accent, 800) }
                    TextButton(onClick = close) { Txt(W("Отмена", "Cancel"), 14, C.subtle) }
                }
            }
        }
    }
}

@Composable
fun CalendarPage(ledger: Ledger, open: (Subscription) -> Unit) {
    val now = YearMonth.from(today)
    var month by rememberSaveable { mutableStateOf(now) }
    var selected by rememberSaveable { mutableStateOf<LocalDate?>(null) }
    val events = remember(ledger, month) { ledger.schedule(month) }
    val displayed = remember(events, selected) { events.filter { selected == null || it.day == selected } }
    val colors = events.groupBy({ it.day }, { if (it.paid != null) C.green else brand(it.sub.name).accent })
    val totals = remember(displayed) { displayed.totals() }
    val go: (YearMonth) -> Unit = { month = it; selected = null }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp, 6.dp, 16.dp, dockClearance)) {
        item("calendar") {
            Panel(Modifier.pointerInput(month) {
                var shift = 0f
                detectHorizontalDragGestures(
                    onDragStart = { shift = 0f },
                    onDragEnd = {
                        if (shift > 54.dp.toPx()) go(month.minusMonths(1))
                        else if (shift < -54.dp.toPx()) go(month.plusMonths(1))
                    },
                    onHorizontalDrag = { _, amount -> shift += amount }
                )
            }) {
                Column(Modifier.padding(12.dp, 10.dp)) {
                    MonthBar(month, go)
                    AnimatedContent(month, transitionSpec = {
                        val direction = if (targetState > initialState) 1 else -1
                        (slideInHorizontally(tween(190)) { it / 6 * direction } + fadeIn(tween(180))) togetherWith
                            (slideOutHorizontally(tween(160)) { -it / 6 * direction } + fadeOut(tween(140)))
                    }) { displayedMonth ->
                        Column { Grid(displayedMonth, selected, colors) { selected = if (selected == it) null else it } }
                    }
                    if (totals.isNotEmpty()) {
                        Gap(6)
                        HorizontalDivider(color = C.line)
                        for ((currency, cost) in totals) {
                            Gap(10)
                            MonthlyTotals(cost, currency)
                        }
                        Gap(4)
                    }
                }
            }
            Gap(15)
            Row(Modifier.fillMaxWidth().padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Txt(selected?.let { W.date(it, true) } ?: W("Платежи за месяц", "Monthly schedule"), 18, weight = 800,
                    modifier = Modifier.weight(1f))
                if (selected != null || month != now) {
                    TextButton(onClick = {
                        if (selected != null) selected = null else go(now)
                    }) { Txt(if (selected != null) W("Весь месяц", "Full month") else W("Сегодня", "Today"), 13, C.accent, 700) }
                }
            }
            Gap()
        }
        if (displayed.isEmpty()) item { EmptyNote("calendar", W("Нет платежей", "No payments")) }
        itemsIndexed(displayed, key = { _, event -> event.paid?.let { "p${it.id}" } ?: "${event.sub.id}-${event.day}" }) { i, e ->
            val top = if (i == 0) 20.dp else 0.dp
            val bottom = if (i == displayed.lastIndex) 20.dp else 0.dp
            Column(Modifier.animateItem().clip(RoundedCornerShape(top, top, bottom, bottom)).background(C.panel)) {
                if (i > 0) Line()
                val status = when {
                    e.paid != null -> W("Оплачено", "Paid")
                    e.estimated -> W("Прогноз", "Estimated")
                    else -> W.countdown(e.day, today)
                }
                Entry(e.sub, W.date(e.day) + "  ·  " + status, e.amount, e.currency, e.paid != null) { open(e.sub) }
            }
        }
    }
}

@Composable
fun Entry(s: Subscription, subtitle: String, value: Long, currency: Money, green: Boolean = false, tap: () -> Unit) {
    val amount = W.amount(value, currency)
    val stacked = compactRows || amount.length > 14
    Row(Modifier.fillMaxWidth().clickable(onClick = tap).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
        Logo(s.name, 39)
        Space()
        Column(Modifier.weight(1f)) {
            Txt(s.name, 15, weight = 800, lines = if (stacked) 2 else 1)
            Txt(subtitle, 12, if (green) C.green else C.subtle, 600)
            if (stacked) Txt(amount, 15, weight = 800, lines = 1, fit = true)
        }
        Space(5)
        if (!stacked) Txt(amount, 15, weight = 800, modifier = Modifier.widthIn(max = 110.dp), lines = 1, fit = true)
    }
}

@Composable
fun EmptyNote(icon: String, title: String, detail: String? = null) {
    Panel {
        Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Glyph(icon, 31, C.accent)
            Gap()
            Txt(title, 16, weight = 800, center = true)
            if (detail != null) {
                Gap(6)
                Txt(detail, 14, C.subtle, 500, center = true)
            }
        }
    }
}
