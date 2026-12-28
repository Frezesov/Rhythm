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

import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback

@Composable
private fun Overview(ledger: Ledger, annual: Boolean, change: (Boolean) -> Unit, expenses: () -> Unit) {
    val amounts = ledger.budget(annual)
    val subs = ledger.active
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).clickable(onClick = expenses)) {
        Waves(Modifier.matchParentSize())
        Column(Modifier.fillMaxWidth().padding(20.dp, 17.dp, 18.dp, 19.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Txt(W("В среднем", "Average cost"), 14, Color.White.copy(.91f), 700, Modifier.weight(1f))
                Row(Modifier.clip(CircleShape).background(Color.Black.copy(.14f)).padding(3.dp)) {
                    listOf(W("Месяц","Month"), W("Год","Year")).forEachIndexed { index, text ->
                        val sel = annual == (index == 1)
                        Box(Modifier.clip(CircleShape).background(if (sel) Color.White else Color.Transparent)
                            .clickable { change(index == 1) }.padding(horizontal = 12.dp, vertical = 6.dp)) {
                            Txt(text, 12, if (sel) Color(0xFF5532CA) else Color.White, 800)
                        }
                    }
                }
            }
            Gap(6)
            amounts.entries.forEachIndexed { i, (money, value) ->
                Txt(W.amount(value, money), if (i == 0) 38 else 21, Color.White, 800,
                    Modifier.fillMaxWidth(), lines = 1, fit = true)
            }
            Gap(21)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Row(horizontalArrangement = Arrangement.spacedBy((-6).dp)) {
                    subs.take(4).forEach {
                        Box(Modifier.clip(RoundedCornerShape(10.dp)).background(Color.White).padding(1.5.dp)) {
                            Logo(it.name, 24)
                        }
                    }
                }
                Space()
                Txt(W.count(subs.size), 13, Color.White, 700)
                Space(2)
                Glyph("go", 14, Color.White, 2.4f)
            }
        }
    }
}

@Composable
fun DueTag(s: Subscription, detail: Boolean = false) {
    val tint = when {
        s.due < today -> C.red
        s.due == today -> C.orange
        s.due <= today.plusDays(3) -> C.purple
        else -> if (detail) C.purple else C.subtle
    }
    Txt(W.countdown(s.due, today), if (detail) 14 else 12, tint, 700, lines = if (s.due < today) 2 else 1, fit = true)
}

@Composable
fun SubRow(s: Subscription, onOpen: () -> Unit, onPaid: (() -> Unit)? = null) {
    val haptic = LocalHapticFeedback.current
    val payLabel = W("Отметить оплату", "Mark as paid") + " • " + s.name
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(C.panel).clickable(onClick = onOpen)
        .padding(start = 13.dp, end = if (onPaid == null) 14.dp else 3.dp, top = 14.dp, bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Logo(s.name, 43)
        Space(11)
        Column(Modifier.weight(1f)) {
            Txt(s.name, 16, weight = 800, lines = 1)
            Gap(3)
            Txt(s.plan.ifBlank { W.cycle(s.cycle) }, 12, C.subtle, 600, lines = 1)
        }
        Space(5)
        Column(Modifier.widthIn(max = 107.dp), horizontalAlignment = Alignment.End) {
            Txt(W.amount(s.price, s.money), 16, weight = 800, lines = 1, fit = true)
            Gap(3)
            if (s.archived) Txt(W.short(s.cycle), 12, C.subtle)
            else DueTag(s)
        }
        if (onPaid != null) {
            Box(Modifier.size(48.dp).clip(CircleShape).semantics { contentDescription = payLabel }
                .clickable(role = Role.Button) {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onPaid()
                }, contentAlignment = Alignment.Center) {
                Box(Modifier.size(29.dp).clip(CircleShape).background(C.soft), contentAlignment = Alignment.Center) {
                    Glyph("check", 17, C.purple, 2.6f)
                }
            }
        }
    }
}

@Composable
fun Home(ledger: Ledger, state: LazyListState, add: () -> Unit, open: (Subscription) -> Unit,
         pay: (Subscription) -> Unit, expenses: () -> Unit) {
    if (ledger.active.isEmpty()) return Welcome(add)
    var annual by rememberSaveable { mutableStateOf(false) }
    var sort by rememberSaveable { mutableIntStateOf(0) }
    var menu by remember { mutableStateOf(false) }
    val opts = listOf(W("По дате", "Due date"), W("По имени","Name"), W("По сумме","Price"))
    val items = when (sort) {
        1 -> ledger.active.sortedBy { it.name.lowercase() }
        2 -> ledger.active.sortedWith(compareBy<Subscription> { it.money }.thenByDescending { it.price })
        else -> ledger.active
    }
    LazyColumn(Modifier.fillMaxSize(), state = state, contentPadding = PaddingValues(16.dp, 6.dp, 16.dp, dockClearance)) {
        item("total") { Overview(ledger, annual, { annual = it }, expenses) }
        item("title") {
            Row(Modifier.fillMaxWidth().padding(start = 3.dp, top = 14.dp, bottom = 5.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Txt(W("Активные", "Active"), 19, weight = 800, modifier = Modifier.weight(1f))
                Box {
                    Row(Modifier.clip(CircleShape).clickable { menu = true }.padding(9.dp, 12.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Glyph("sort", 15, C.subtle)
                        Space(5)
                        Txt(opts[sort], 13, C.subtle, 700)
                    }
                    DropdownMenu(menu, { menu = false }, containerColor = C.panel) {
                        opts.forEachIndexed { i, text ->
                            DropdownMenuItem(text = { Txt(text, color = if (sort == i) C.purple else C.ink) },
                                onClick = { sort = i; menu = false })
                        }
                    }
                }
            }
        }
        items(items, key = { it.id }) { s ->
            Box(Modifier.animateItem().padding(bottom = 10.dp)) { SubRow(s, { open(s) }, { pay(s) }) }
        }
    }
}
