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

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.*
import androidx.compose.ui.window.Dialog

@Composable
private fun Field(value: String, hint: String, set: (String) -> Unit, modifier: Modifier = Modifier,
                  amount: Boolean = false, leading: (@Composable () -> Unit)? = null, trailing: (@Composable () -> Unit)? = null) {
    val focus = LocalFocusManager.current
    Row(modifier.fillMaxWidth().clip(RoundedCornerShape(17.dp)).background(C.panel).padding(14.dp, 0.dp),
        verticalAlignment = Alignment.CenterVertically) {
        if (leading != null) { leading(); Space() }
        BasicTextField(value, set, Modifier.weight(1f).semantics { contentDescription = hint }
            .padding(vertical = 15.dp), singleLine = true, textStyle = type(if (amount) 20 else 16, C.ink, 700),
            keyboardOptions = KeyboardOptions(
                keyboardType = if (amount) KeyboardType.Decimal else KeyboardType.Text,
                capitalization = if (amount) KeyboardCapitalization.None else KeyboardCapitalization.Words,
                imeAction = if (amount) ImeAction.Done else ImeAction.Next
            ),
            keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
            cursorBrush = SolidColor(C.purple),
            decorationBox = { inner ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (value.isEmpty()) Txt(hint, if (amount) 20 else 15, C.subtle, 500, lines = 1, fit = true)
                    inner()
                }
            })
        if (trailing != null) { Space(6); trailing() }
    }
}

@Composable
private fun Choice(title: String, choices: List<String>, index: Int, close: () -> Unit, choose: (Int) -> Unit) {
    Dialog(onDismissRequest = close) {
        Panel {
            Txt(title, 19, weight = 800, modifier = Modifier.padding(19.dp))
            Line()
            LazyColumn(Modifier.heightIn(max = 410.dp)) {
                items(choices.size) { i ->
                    Row(Modifier.fillMaxWidth().clickable { choose(i) }.padding(20.dp, 15.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Txt(choices[i], 16, if (index == i) C.purple else C.ink, 700, Modifier.weight(1f))
                        if (i == index) Glyph("check", 20, C.purple)
                    }
                }
            }
        }
    }
}

private fun Brand.localized(w: Words) = when {
    w.en && name == "Яндекс" -> copy(name = "Yandex", plan = "Plus")
    w.en && name == "VK" -> copy(plan = "Music")
    else -> this
}

@Composable
private fun Catalog(cancel: () -> Unit, use: (Brand) -> Unit) {
    var search by rememberSaveable { mutableStateOf("") }
    BackHandler(onBack = cancel)
    Column(Modifier.fillMaxSize()) {
        Bar(W("Выбрать сервис", "Choose a service"), cancel)
        Column(Modifier.padding(16.dp, 4.dp)) {
            Field(search, W("Поиск", "Search"), { search = it }, leading = { Glyph("search", color = C.subtle) })
            Gap()
            LazyColumn(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(C.panel)) {
                val query = search.trim()
                items(brands.filter { it.name.contains(query, true) || it.plan.contains(query, true) ||
                    (it.name == "Яндекс" && "Yandex".contains(query, true)) }) {
                    val b = it.localized(W)
                    Row(Modifier.fillMaxWidth().clickable { use(b) }.padding(14.dp, 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Logo(b.name, 37)
                        Space(12)
                        Txt(b.name, 15, weight = 800, modifier = Modifier.weight(1f))
                        Txt(b.plan, 13, C.subtle)
                    }
                }
                if (query.isNotBlank()) item {
                    MenuRow("add", W("Свой вариант", "Use custom name") + " «$query»") { use(Brand(query, "", Color.Transparent)) }
                }
            }
        }
    }
}

@Composable
fun Editor(old: Subscription?, defaultCurrency: Money, busy: Boolean, back: () -> Unit,
           alerts: ReminderControls, save: (Subscription) -> Unit) {
    var name by rememberSaveable { mutableStateOf(old?.name.orEmpty()) }
    var plan by rememberSaveable { mutableStateOf(old?.plan.orEmpty()) }
    var price by rememberSaveable { mutableStateOf(old?.let { priceText(it.price) }.orEmpty()) }
    var money by rememberSaveable { mutableStateOf(old?.money ?: defaultCurrency) }
    var cycle by rememberSaveable { mutableStateOf(old?.cycle ?: Cycle.MONTH) }
    var due by rememberSaveable { mutableStateOf(old?.due ?: LocalDate.now()) }
    var reminder by rememberSaveable { mutableStateOf(old?.reminder) }
    var picker by rememberSaveable { mutableStateOf("") }
    var validate by rememberSaveable { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    val words = W
    val use: (Brand) -> Unit = {
        val b = it.localized(words)
        name = b.name.take(60)
        plan = b.plan
        picker = ""
        focus.clearFocus()
    }
    when (picker) {
        "brands" -> return Catalog({ picker = "" }, use)
        "date" -> PickDate(due, { picker = "" }) { due = it; picker = "" }
        "money" -> Choice(W("Валюта", "Currency"), Money.entries.map { "${it.symbol}   ${it.name}" },
            money.ordinal, { picker = "" }) { money = Money.entries[it]; picker = "" }
        "cycle" -> Choice(W("Период", "Frequency"), Cycle.entries.map { words.cycle(it) },
            cycle.ordinal, { picker = "" }) { cycle = Cycle.entries[it]; picker = "" }
    }
    val amount = parsePrice(price)
    Column(Modifier.fillMaxSize()) {
        Bar(if (old == null) W("Новая подписка", "New subscription") else W("Редактирование", "Edit subscription"), back)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp, 5.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Txt(W("Популярные", "Popular"), 14, C.subtle, 700, Modifier.weight(1f).padding(start = 4.dp))
                Row(Modifier.clip(CircleShape).clickable { picker = "brands" }.padding(7.dp, 9.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Txt(W("Все сервисы", "All services"), 14, C.purple, 700)
                    Space(4)
                    Glyph("go", 14, C.purple, 2.4f)
                }
            }
            Gap(3)
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                brands.take(10).forEach {
                    val b = it.localized(W)
                    Logo(b.name, 45, Modifier.clip(RoundedCornerShape(14.dp)).semantics {
                        contentDescription = b.name + " " + b.plan
                    }.clickable { use(b) })
                }
            }
            Gap(21)
            Label(W("Сервис и тариф", "Service and plan"))
            Field(name, W("Название сервиса", "Service name"), { name = it.take(60) },
                leading = { Logo(name, 29) })
            Gap(9)
            Field(plan, W("Тариф (необязательно)", "Plan (optional)"), { plan = it.take(60) })
            Gap(18)
            Label(W("Сумма платежа", "Payment amount"))
            Field(price, if (W.en) "0.00" else "0,00", {
                if (it.length <= 16) price = it
            }, amount = true, trailing = {
                Row(Modifier.clip(CircleShape).background(C.soft).clickable { picker = "money" }.padding(12.dp, 9.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Txt("${money.symbol}  ${money.name}", 14, C.purple, 800)
                    Space(7)
                    Glyph("down", 15, C.purple)
                }
            })
            Gap(18)
            Label(W("Расписание", "Schedule"))
            Panel {
                MenuRow("calendar", W("Оплата", "Due date"), W.date(due, true)) { picker = "date" }
                Line()
                MenuRow("repeat", W("Повтор", "Repeat"), W.cycle(cycle)) { picker = "cycle" }
                Line()
                ReminderRow(reminder, alerts) { reminder = it }
            }
            Gap()
            if (validate && (amount == null || name.isBlank())) {
                Txt(if (name.isBlank()) W("Введи название сервиса", "Enter a service name")
                    else W("Введи сумму больше нуля с точностью до сотых", "Enter a positive amount with up to two decimals"),
                    13, C.red)
            } else {
                Txt(W("Выбери дату ближайшей оплаты. После отметки она сдвинется на один период.",
                    "Choose the next due date. Marking it paid moves it forward by one billing period."), 13, C.subtle, 500,
                    Modifier.padding(horizontal = 4.dp))
            }
            Gap(12)
        }
        Box(Modifier.padding(16.dp, 10.dp, 16.dp, 16.dp)) {
            Action(if (old == null) W("Добавить подписку", "Add subscription") else W("Сохранить", "Save changes"),
                if (old == null) "add" else "check", enabled = !busy) {
                focus.clearFocus()
                validate = true
                if (name.isNotBlank() && amount != null) {
                    val anchor = if (old != null && due == old.due && cycle == old.cycle) old.anchor else due.dayOfMonth
                    save(Subscription(old?.id ?: 0L, name.trim(), plan.trim(), amount, money, cycle, due, anchor,
                        archived = old?.archived == true, reminder = reminder, category = old?.category, note = old?.note.orEmpty()))
                }
            }
        }
    }
}
