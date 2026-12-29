package ru.frezesov.rhythm

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import java.time.YearMonth

@Composable
fun BudgetPanel(currency: Money, cost: MonthCost, budget: Long?, edit: () -> Unit) {
    val over = budget != null && cost.total > budget
    Panel {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Txt(W("По календарю", "Scheduled") + " · " + W.month(YearMonth.from(today)), 12, C.subtle, 700)
                    Gap(4)
                    Txt(W.amount(cost.total, currency), 21, weight = 800, lines = 1, fit = true)
                }
                Space(7)
                Box(Modifier.clip(CircleShape).background(C.soft).clickable(onClick = edit).padding(12.dp, 10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Glyph(if (budget == null) "add" else "edit", 15, C.purple, 2.3f)
                        Space(5)
                        Txt(W("Бюджет", "Budget"), 13, C.purple, 800)
                    }
                }
            }
            if (budget != null) {
                Gap()
                BudgetBar(cost, budget)
                Gap(8)
                val difference = kotlin.math.abs(budget - cost.total)
                val status = when {
                    over -> W("Сверх бюджета", "Over by")
                    difference == 0L -> W("Весь бюджет распределён", "Budget fully allocated")
                    else -> W("В запасе", "Available")
                }
                Txt(W("Лимит", "Limit") + " · " + W.amount(budget, currency) + "   " +
                    status + if (difference > 0) " " + W.amount(difference, currency) else "",
                    13, if (over) C.red else C.ink, 700)
            }
            Gap(10)
            MonthlyTotals(cost, currency)
        }
    }
}

@Composable
fun MonthlyTotals(cost: MonthCost, currency: Money) {
    Row(Modifier.fillMaxWidth()) {
        Column(Modifier.weight(1f)) {
            Txt(W("Оплачено", "Paid"), 12, C.subtle, 600)
            Gap(2)
            Txt(W.amount(cost.paid, currency), 15, C.green, 800, lines = 1, fit = true)
        }
        Space(10)
        Column(Modifier.weight(1f)) {
            Txt(W("К оплате", "Remaining"), 12, C.subtle, 600)
            Gap(2)
            Txt(W.amount(cost.remaining, currency), 15, C.purple, 800, lines = 1, fit = true)
        }
    }
}

@Composable
private fun BudgetBar(cost: MonthCost, budget: Long) {
    val range = maxOf(cost.total, budget).toFloat()
    val paid by animateFloatAsState(cost.paid / range, tween(460))
    val total by animateFloatAsState(cost.total / range, tween(460))
    val limit by animateFloatAsState(budget / range, tween(460))
    val colors = C
    Canvas(Modifier.fillMaxWidth().height(9.dp).clip(CircleShape)) {
        drawRect(colors.line)
        drawRect(colors.purple, size = Size(size.width * total, size.height))
        drawRect(colors.green, size = Size(size.width * paid, size.height))
        if (total > limit) {
            drawRect(colors.red, topLeft = Offset(size.width * limit, 0f), size = Size(size.width * (total - limit), size.height))
        }
    }
}

@Composable
fun BudgetDialog(currency: Money, old: Long?, busy: Boolean, close: () -> Unit, save: (Long?) -> Unit) {
    var price by rememberSaveable { mutableStateOf(old?.let(::priceText).orEmpty()) }
    val amount = parsePrice(price)
    val focus = LocalFocusManager.current
    val hint = W("Лимит на месяц", "Monthly limit")
    Dialog(onDismissRequest = close) {
        Panel(Modifier.verticalScroll(rememberScrollState())) {
            Column(Modifier.padding(18.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Txt(hint, 20, weight = 800, modifier = Modifier.weight(1f))
                    Round("close", W("Закрыть", "Close"), C.bg, onTap = close)
                }
                Gap()
                Row(Modifier.fillMaxWidth().clip(androidx.compose.foundation.shape.RoundedCornerShape(16.dp))
                    .background(C.bg).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    BasicTextField(price, { if (it.length <= 16) price = it }, Modifier.weight(1f)
                        .semantics { contentDescription = hint }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
                        cursorBrush = SolidColor(C.purple), textStyle = type(24, C.ink, 800),
                        decorationBox = { inner ->
                            Box {
                                if (price.isEmpty()) Txt(if (W.en) "0.00" else "0,00", 24, C.subtle, 600)
                                inner()
                            }
                        })
                    Space(8)
                    Txt(currency.name, 14, C.purple, 800)
                }
                Gap()
                if (price.isNotBlank() && amount == null) {
                    Txt(W("Введи сумму больше нуля с точностью до сотых.", "Enter a positive amount with up to two decimals."),
                        13, C.red)
                } else {
                    Txt(W("Лимит действует каждый месяц для ${currency.name}. Сравниваем с ним оплаты и оставшиеся списания по календарю.",
                        "This limit applies every month for ${currency.name}. It includes recorded and remaining payments on the calendar."),
                        13, C.subtle, 500)
                }
                Gap(18)
                Action(W("Сохранить", "Save"), "check", enabled = !busy && amount != null) {
                    if (amount != null) save(amount)
                }
                if (old != null) {
                    Gap(6)
                    TextButton(onClick = { save(null) }, enabled = !busy, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                        Txt(W("Убрать лимит", "Remove limit"), 14, C.red, 700)
                    }
                }
            }
        }
    }
}
