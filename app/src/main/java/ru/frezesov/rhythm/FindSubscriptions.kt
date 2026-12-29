package ru.frezesov.rhythm

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

private fun Words.dueFilter(value: DueFilter) = when (value) {
    DueFilter.ALL -> this("Активные", "Active")
    DueFilter.OVERDUE -> this("Просрочены", "Overdue")
    DueFilter.TODAY -> this("Сегодня", "Today")
    DueFilter.WEEK -> this("Ближайшие 7 дней", "Next 7 days")
    DueFilter.ARCHIVE -> this("Архив", "Archive")
}

@Composable
fun FindSubscriptions(ledger: Ledger, back: () -> Unit, open: (Subscription) -> Unit, pay: (Subscription) -> Unit) {
    var search by rememberSaveable { mutableStateOf("") }
    var group by rememberSaveable { mutableStateOf<Category?>(null) }
    var filter by rememberSaveable { mutableStateOf(DueFilter.ALL) }
    var choose by remember { mutableStateOf(false) }
    val state = rememberLazyListState()
    val now = today
    val groups = remember(ledger) { ledger.all.map { it.group }.distinct().sorted() }
    val rows = remember(ledger, search, group, filter, now) {
        val source = if (filter == DueFilter.ARCHIVE) ledger.all else ledger.active
        subscriptionsMatching(source.filter { filter.accepts(it, now) }, search, group)
    }
    Column(Modifier.fillMaxSize()) {
        Bar(W("Найти подписку", "Find a subscription"), back)
        Box(Modifier.padding(16.dp, 4.dp)) {
            SearchField(search, W("Сервис, тариф или заметка", "Service, plan or note")) {
                search = it
                state.requestScrollToItem(0)
            }
        }
        if (groups.size > 1 || group != null) {
            Gap(8)
            CategoryRail((groups + listOfNotNull(group)).distinct(), group) {
                group = it
                state.requestScrollToItem(0)
            }
        }
        Row(Modifier.fillMaxWidth().padding(20.dp, 3.dp, 12.dp, 0.dp), verticalAlignment = Alignment.CenterVertically) {
            Txt(W.count(rows.size), 15, C.subtle, 700, Modifier.weight(1f), lines = 1, fit = true)
            Box {
                TextButton(onClick = { choose = true }) {
                    Txt(W.dueFilter(filter), 14, C.purple, 700)
                    Space(5)
                    Glyph("down", 16, C.purple)
                }
                DropdownMenu(choose, { choose = false }, containerColor = C.panel) {
                    for (value in DueFilter.entries) {
                        DropdownMenuItem(text = { Txt(W.dueFilter(value), color = if (filter == value) C.purple else C.ink) },
                            onClick = {
                                filter = value
                                choose = false
                                state.requestScrollToItem(0)
                            })
                    }
                }
            }
        }
        LazyColumn(Modifier.fillMaxWidth(), state = state, contentPadding = PaddingValues(16.dp, 0.dp, 16.dp, 22.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (rows.isEmpty()) item {
                EmptyNote("search", W("Нет совпадений", "No matches"),
                    W("Попробуй другое название или измени фильтры.", "Try another name or change the filters."))
                Gap()
                Action(W("Сбросить фильтры", "Reset filters"), secondary = true) {
                    search = ""
                    group = null
                    filter = DueFilter.ALL
                }
            }
            items(rows, key = { it.id }) { s ->
                Box(Modifier.animateItem()) {
                    SubRow(s, { open(s) }, if (s.archived) null else { { pay(s) } })
                }
            }
        }
    }
}
