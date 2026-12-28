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

import androidx.compose.ui.graphics.drawscope.rotate

private data class Cost(val sub: Subscription, val value: Long, val detail: String)

@Composable
fun Expenses(ledger: Ledger, open: (Subscription) -> Unit) {
    var mode by rememberSaveable { mutableIntStateOf(0) }
    var month by rememberSaveable { mutableStateOf(YearMonth.now()) }
    val words = W
    val paid = mode == 2
    val groups = if (paid) ledger.paid(month).groupBy({ it.money }) {
        Cost(ledger.byId.getValue(it.sub), it.price, words.date(it.date, true))
    } else ledger.active.groupBy({ it.money }) {
        Cost(it, it.yearly, it.plan.ifEmpty { words.cycle(it.cycle) })
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp, 6.dp)) {
        Segments(listOf(W("Месяц", "Month"), W("Год", "Year"), W("Оплачено", "Paid")), mode) { mode = it }
        Gap()
        if (paid) {
            MonthBar(month) { month = it }
            Gap(8)
        }
        if (groups.isEmpty()) EmptyNote("chart",
            if (paid) W("Пока нет оплат", "No payments yet") else W("Пока нет расходов", "No spending yet"),
            if (paid) W("Здесь появятся платежи, которые ты отметишь галочкой.", "Mark a payment as paid to see it here.")
            else W("Добавь подписку, чтобы увидеть расчёт.", "Add a subscription to see your breakdown."))
        for ((currency, rows) in groups.toSortedMap()) {
            val total = rows.sumOf { it.value }
            val costs = if (paid) rows else rows.sortedByDescending { it.value }
            val label = when (mode) {
                0 -> W("В среднем за месяц", "Monthly average")
                1 -> W("За год", "Annual cost")
                else -> W("Оплачено", "Paid")
            }
            Panel {
                Box(Modifier.fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) {
                    Ring(costs.groupBy { it.sub.id }.map { (_, list) ->
                        brand(list.first().sub.name).accent to list.sumOf { it.value }.toFloat() / total
                    })
                    Column(Modifier.width(151.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Txt(label, 12, C.subtle, 700, lines = 1, fit = true)
                        Txt(W.amount(if (mode == 0) monthly(total) else total, currency), 25, weight = 800, lines = 1, fit = true)
                    }
                }
                costs.forEach { row ->
                    Line()
                    Entry(row.sub, row.detail, if (mode == 0) monthly(row.value) else row.value, currency, paid) { open(row.sub) }
                }
            }
            Gap()
        }
        if (!paid && groups.isNotEmpty()) {
            Txt(W("Расчёт по активным тарифам. В году считаем 52 недели. Месячная сумма — годовая, делённая на 12.",
                "Based on active plans and 52 weeks per year. The monthly average is the annual cost divided by 12."),
                12, C.subtle, 500, Modifier.padding(4.dp))
        }
        Spacer(Modifier.height(dockClearance))
    }
}

@Composable
private fun Ring(slices: List<Pair<Color, Float>>) {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(slices) { progress.snapTo(0f); progress.animateTo(1f, tween(540)) }
    val track = C.line
    Canvas(Modifier.size(206.dp).padding(10.dp)) {
        val stroke = Stroke(width = 15.dp.toPx())
        drawCircle(track, style = stroke)
        var a = -90f
        for ((c, share) in slices) {
            val sweep = 360f * share * progress.value
            val space = if (slices.size == 1) 0f else minOf(2.4f, sweep / 5)
            drawArc(c, a + space / 2, sweep - space, false, style = stroke)
            a += sweep
        }
    }
}
