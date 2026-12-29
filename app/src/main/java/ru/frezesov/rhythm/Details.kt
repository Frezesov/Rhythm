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
import androidx.compose.foundation.lazy.itemsIndexed

@Composable
fun Details(s: Subscription, ledger: Ledger, back: () -> Unit, edit: () -> Unit, pay: () -> Unit,
            undo: (Payment) -> Unit, archive: () -> Unit, remove: () -> Unit,
            alerts: ReminderControls, setReminder: (Int?) -> Unit) {
    var confirm by remember { mutableStateOf("") }
    val history = ledger.history.filter { it.sub == s.id }
    val latest = history.firstOrNull()
    if (confirm == "delete") Confirm(W("Удалить подписку?", "Delete subscription?"),
        W("Вместе с ней удалится вся история платежей. Если хочешь сохранить историю, перенеси подписку в архив.",
            "All payment records for this subscription will also be deleted. Archive it to keep your history."),
        W("Удалить", "Delete"), { confirm = "" }) { confirm = ""; remove() }
    if (confirm == "undo" && latest != null) Confirm(W("Отменить оплату?", "Undo payment?"),
        W("Дата следующей оплаты вернётся на ", "The next payment will be due on ") + W.date(latest.due, true) + ".",
        W("Вернуть дату", "Undo payment"), { confirm = "" }) { confirm = ""; undo(latest) }
    Column(Modifier.fillMaxSize()) {
        Bar(W("Подписка", "Subscription"), back) { Round("edit", W("Изменить", "Edit"), onTap = edit) }
        LazyColumn(contentPadding = PaddingValues(16.dp, 6.dp, 16.dp, 22.dp)) {
            item {
                Panel {
                    Column(Modifier.fillMaxWidth().padding(17.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Logo(s.name, 62)
                        Gap(10)
                        Txt(s.name, 23, weight = 800, center = true)
                        Txt(listOf(s.plan, W.category(s.group)).filter { it.isNotBlank() }.joinToString(" · "),
                            14, C.subtle, 600, center = true)
                        Gap(14)
                        Txt(W.amount(s.price, s.money), 30, weight = 800, lines = 1, fit = true)
                        Txt(W.cycle(s.cycle), 14, C.subtle, 600)
                    }
                    Line()
                    Row(Modifier.fillMaxWidth().padding(17.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Txt(W("Следующая оплата", "Next payment"), 12, C.subtle)
                            Gap(3)
                            Txt(W.date(s.due, true), 15, weight = 800)
                        }
                        if (s.archived) Txt(W("В архиве","Archived"), 14, C.subtle)
                        else Box(Modifier.widthIn(max = 125.dp)) { DueTag(s, true) }
                    }
                    if (!s.archived) {
                        Line()
                        ReminderRow(s.reminder, alerts, setReminder)
                    }
                }
                Gap()
                if (!s.archived) Action(W("Отметить оплату", "Mark as paid"), "check", tap = pay)
                else Action(W("Восстановить", "Restore"), "undo", tap = archive)
                if (s.note.isNotBlank()) {
                    Gap()
                    Panel {
                        Row(Modifier.padding(16.dp)) {
                            Glyph("note", 19, C.accent)
                            Space()
                            Txt(s.note, 14, C.ink, 500)
                        }
                    }
                }
                Gap(22)
                Txt(W("История оплат", "Payment history"), 18, weight = 800, modifier = Modifier.padding(start = 4.dp))
                Gap(9)
                if (history.isEmpty()) Panel {
                    Txt(W("Здесь пока нет оплат", "No payments yet"), 14, C.subtle, 600, Modifier.padding(16.dp))
                }
            }
            itemsIndexed(history, key = { _, p -> p.id }) { i, p ->
                val top = if (i == 0) 20.dp else 0.dp
                val bottom = if (i == history.lastIndex) 20.dp else 0.dp
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(top, top, bottom, bottom))
                    .background(C.panel).padding(14.dp, 11.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Txt(W.date(p.date, true), 14, weight = 700)
                        Txt(W("За ", "Due ") + W.date(p.due, true), 12, C.subtle)
                    }
                    Txt(W.amount(p.price, p.money), 15, C.green, 800, Modifier.widthIn(max = 107.dp), lines = 1, fit = true)
                    if (i == 0 && p.canUndo(s)) {
                        Round("undo", W("Отменить оплату", "Undo payment"), tint = C.accent) { confirm = "undo" }
                    }
                }
            }
            item {
                Gap(18)
                Panel {
                    if (!s.archived) {
                        MenuRow("archive", W("Перенести в архив", "Archive subscription"), onTap = archive)
                        Line()
                    }
                    MenuRow("trash", W("Удалить подписку", "Delete subscription"), color = C.red) { confirm = "delete" }
                }
            }
        }
    }
}

@Composable
fun Settings(lang: Int, theme: Int, count: Int, language: (Int) -> Unit, appearance: (Int) -> Unit,
             archive: () -> Unit, reminders: ReminderSettings, openReminders: () -> Unit,
             backup: () -> Unit, changeAccent: (Accent) -> Unit, back: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Bar(W("Настройки", "Settings"), back)
        Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp)) {
            Label(W("Язык приложения", "App language"))
            Segments(listOf(W("Система", "System"), "Русский", "English"), lang, language)
            Gap(24)
            Label(W("Оформление", "Appearance"))
            Segments(listOf(W("Система", "System"), W("Светлое", "Light"), W("Тёмное", "Dark")), theme, appearance)
            Gap(18)
            Label(W("Цвет", "Accent color") + " · " + W(C.style.ru, C.style.en))
            AccentChooser(C.style, changeAccent)
            Gap(24)
            Panel {
                MenuRow("bell", W("Напоминания", "Reminders"), W.reminder(reminders.days), onTap = openReminders)
                Line()
                MenuRow("archive", W("Архив подписок", "Archive"), count.toString(), onTap = archive)
            }
            Gap(10)
            Txt(W("Подписки в архиве не входят в прогноз расходов. История оплат сохраняется.",
                "Archived subscriptions are excluded from forecasts. Past payments stay in your history."),
                13, C.subtle, 500, Modifier.padding(horizontal = 4.dp))
            Gap(18)
            Panel {
                MenuRow("backup", W("Резервная копия", "Backup & restore"), onTap = backup)
            }
            Gap(22)
            Txt(W("Ритм", "Rhythm") + " · " + BuildConfig.VERSION_NAME, 14, C.subtle, 700)
            Gap(5)
            Txt(W("Автоматической синхронизации нет. Перед удалением приложения сохрани копию в файл.",
                "No automatic sync. Export a backup before uninstalling."), 13, C.subtle, 500)
        }
    }
}
