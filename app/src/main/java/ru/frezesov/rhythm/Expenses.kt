package ru.frezesov.rhythm

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import java.time.YearMonth
import java.time.format.TextStyle
import kotlin.math.roundToInt

private data class Cost(val sub: Subscription, val value: Long, val detail: String)
private data class Slice(val color: Color, val amount: Long, val rows: List<Cost>)

@Composable
fun Expenses(ledger: Ledger, open: (Subscription) -> Unit, store: Store, annual: Boolean, initialCurrency: Money?) {
    var mode by rememberSaveable { mutableIntStateOf(if (annual) 1 else 0) }
    val current = YearMonth.from(today)
    var month by rememberSaveable { mutableStateOf(current) }
    var currency by rememberSaveable { mutableStateOf(initialCurrency) }
    var byCategory by rememberSaveable { mutableStateOf(false) }
    var edit by rememberSaveable { mutableStateOf<Money?>(null) }
    val words = W
    val paid = mode == 2
    val totals = remember(ledger, current) { ledger.schedule(current).totals() }
    val currencies = remember(ledger, mode, current) {
        when (mode) {
            0 -> (ledger.active.map { it.money } + totals.keys + ledger.budgets.keys)
            1 -> ledger.active.map { it.money }
            else -> ledger.history.map { it.money }
        }.distinct().sorted()
    }
    val selected = currency?.takeIf { it in currencies } ?: currencies.firstOrNull()
    val costs = remember(ledger, selected, mode, month, words) {
        if (paid) ledger.paid(month).filter { it.money == selected }.map {
            Cost(ledger.byId.getValue(it.sub), it.price, words.date(it.date, true))
        } else ledger.active.filter { it.money == selected }.map {
            Cost(it, it.yearly, it.plan.ifEmpty { words.cycle(it.cycle) })
        }.sortedByDescending { it.value }
    }
    val scroll = rememberScrollState()
    Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(16.dp, 6.dp)) {
        Segments(listOf(W("Месяц", "Month"), W("Год", "Year"), W("Оплачено", "Paid")), mode) { mode = it }
        Gap()
        if (currencies.size > 1) {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (unit in currencies) {
                    val active = unit == selected
                    val bg by animateColorAsState(if (active) C.accent else C.panel)
                    Box(Modifier.clip(CircleShape).background(bg).semantics { this.selected = active }
                        .clickable { currency = unit }.padding(horizontal = 17.dp, vertical = 10.dp)) {
                        Txt(unit.name, 14, if (active) C.panel else C.ink, 800)
                    }
                }
            }
            Gap()
        }
        if (selected != null && mode == 0) {
            BudgetPanel(selected, totals[selected] ?: MonthCost(), ledger.budgets[selected]) { edit = selected }
            Gap(14)
        }
        if (paid) {
            MonthBar(month) { month = it }
            Gap(8)
            if (selected != null) {
                val end = when {
                    month > current -> month
                    month < current.minusMonths(5) -> month.plusMonths(5)
                    else -> current
                }
                val points = remember(ledger, end, selected) { ledger.spendingTrend(selected, end) }
                Trend(points, selected, month) { month = it }
                Gap(14)
            }
        }
        if (costs.isEmpty() || selected == null) {
            EmptyNote("chart", if (paid) W("Пока нет оплат", "No payments yet") else W("Нет активных подписок", "No active subscriptions"),
                if (paid) W("Здесь появятся платежи, которые ты отметишь галочкой.", "Mark a payment as paid to see it here.")
                else W("Добавь подписку, чтобы увидеть расчёт.", "Add a subscription to see your breakdown."))
        } else {
            Row(Modifier.fillMaxWidth().padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Txt(W("Структура расходов", "Breakdown"), 18, weight = 800, modifier = Modifier.weight(1f), lines = 1, fit = true)
                TextButton(onClick = { byCategory = !byCategory }) {
                    Glyph(if (byCategory) "cards" else "grid", 16, C.accent)
                    Space(5)
                    Txt(if (byCategory) W("По сервисам", "By service") else W("По категориям", "By category"), 13, C.accent, 700)
                }
            }
            val total = costs.sumOf { it.value }
            val slices = remember(costs, byCategory) {
                if (byCategory) costs.groupBy { it.sub.group }.map { (group, rows) ->
                    Slice(group.tint, rows.sumOf { it.value }, rows)
                }.sortedByDescending { it.amount }
                else costs.groupBy { it.sub.id }.map { (_, rows) ->
                    Slice(brand(rows.first().sub.name).accent, rows.sumOf { it.value }, rows)
                }
            }
            Panel {
                Box(Modifier.fillMaxWidth().padding(18.dp), contentAlignment = Alignment.Center) {
                    Ring(slices, total)
                    Column(Modifier.width(151.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        val label = when (mode) {
                            0 -> W("В среднем за месяц", "Monthly average")
                            1 -> W("За год", "Annual cost")
                            else -> W("Оплачено", "Paid")
                        }
                        Txt(label, 12, C.subtle, 700, lines = 1, fit = true)
                        Txt(W.amount(if (mode == 0) monthly(total) else total, selected), 25, weight = 800, lines = 1, fit = true)
                    }
                }
                if (byCategory) {
                    for (slice in slices) {
                        val group = slice.rows.first().sub.group
                        key(group) {
                            var expanded by rememberSaveable { mutableStateOf(false) }
                            Line()
                            Row(Modifier.fillMaxWidth().clickable { expanded = !expanded }.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(39.dp).clip(CircleShape).background(slice.color.copy(.13f)),
                                    contentAlignment = Alignment.Center) { Glyph(group.icon, 21, slice.color, 2.2f) }
                                Space()
                                Column(Modifier.weight(1f)) {
                                    Txt(W.category(group), 15, weight = 800)
                                    Txt(percent(slice.amount, total), 12, C.subtle, 700)
                                }
                                Space(6)
                                Txt(W.amount(if (mode == 0) monthly(slice.amount) else slice.amount, selected), 15, weight = 800,
                                    modifier = Modifier.widthIn(max = 110.dp), lines = 1, fit = true)
                                Space(6)
                                Glyph(if (expanded) "down" else "go", 16, C.subtle)
                            }
                            AnimatedVisibility(expanded) {
                                Column(Modifier.padding(start = 12.dp)) {
                                    slice.rows.forEach { RowCost(it, mode, selected, open) }
                                }
                            }
                        }
                    }
                } else for (row in costs) RowCost(row, mode, selected, open)
            }
            if (!paid) {
                Gap()
                Txt(W("Для среднего за месяц делим стоимость года на 12. В году считаем 52 недели. По календарю суммы зависят от дат списаний.",
                    "Monthly averages use the annual cost divided by 12, with 52 weeks per year. Calendar totals depend on actual billing dates."),
                    12, C.subtle, 500, Modifier.padding(4.dp))
            }
        }
        Spacer(Modifier.height(dockClearance))
    }
    edit?.let { money ->
        BudgetDialog(money, ledger.budgets[money], store.busy, { edit = null }) { amount ->
            store.change({ setBudget(money, amount) }) { edit = null }
        }
    }
}

private fun percent(amount: Long, total: Long): String {
    val part = (amount * 100.0 / total).roundToInt()
    return if (part == 0) "<1%" else "$part%"
}

@Composable
private fun RowCost(row: Cost, mode: Int, currency: Money, open: (Subscription) -> Unit) {
    Line()
    Entry(row.sub, row.detail, if (mode == 0) monthly(row.value) else row.value, currency, mode == 2) { open(row.sub) }
}

@Composable
private fun Trend(points: List<MonthPoint>, currency: Money, selected: YearMonth, pick: (YearMonth) -> Unit) {
    val max = points.maxOf { it.amount }.coerceAtLeast(1)
    val amount = points.first { it.month == selected }.amount
    val current = YearMonth.from(today)
    Panel {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Txt(W("Оплачено за месяц", "Paid this month"), 13, C.subtle, 700)
                    Gap(3)
                    Txt(W.amount(amount, currency), 24, weight = 800, lines = 1, fit = true)
                }
                if (selected != current) TextButton(onClick = { pick(current) }) {
                    Txt(W("Текущий", "Current"), 13, C.accent, 700)
                }
            }
            Gap(16)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (p in points) {
                    val active = p.month == selected
                    val fraction by animateFloatAsState(p.amount.toFloat() / max, tween(460))
                    val tint by animateColorAsState(if (active) C.accent else C.accent.copy(.30f))
                    val label = W.month(p.month) + " · " + W.amount(p.amount, currency)
                    Column(Modifier.weight(1f).clip(RoundedCornerShape(8.dp))
                        .semantics { contentDescription = label; this.selected = active }
                        .clickable { pick(p.month) }, horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.height(88.dp).fillMaxWidth(.7f), contentAlignment = Alignment.BottomCenter) {
                            Box(Modifier.fillMaxWidth().height(4.dp + 84.dp * fraction)
                                .background(if (p.amount == 0L && !active) C.line else tint, RoundedCornerShape(8.dp)))
                        }
                        Gap(6)
                        Txt(p.month.month.getDisplayName(TextStyle.SHORT_STANDALONE, W.locale).removeSuffix("."),
                            12, if (active) C.accent else C.subtle, if (active) 800 else 600, lines = 1, fit = true)
                    }
                }
            }
        }
    }
}

@Composable
private fun Ring(slices: List<Slice>, total: Long) {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(slices) { progress.snapTo(0f); progress.animateTo(1f, tween(510)) }
    val track = C.line
    Canvas(Modifier.size(206.dp).padding(10.dp)) {
        val stroke = Stroke(width = 15.dp.toPx())
        drawCircle(track, style = stroke)
        var a = -90f
        for (slice in slices) {
            val sweep = 360f * (slice.amount.toFloat() / total) * progress.value
            val space = if (slices.size == 1) 0f else minOf(2.4f, sweep / 5)
            drawArc(slice.color, a + space / 2, sweep - space, false, style = stroke)
            a += sweep
        }
    }
}
