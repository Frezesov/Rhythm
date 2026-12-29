package ru.frezesov.rhythm

import android.Manifest
import android.app.TimePickerDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.core.content.edit
import androidx.core.net.toUri

class ReminderControls(
    val settings: ReminderSettings, val allowed: Boolean,
    val request: () -> Unit, val openSystem: () -> Unit
)

@Composable
fun reminderControls(store: Store): ReminderControls {
    val context = LocalContext.current
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        store.refreshReminders()
    }
    val request = {
        if (Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED && !store.prefs.getBoolean("asked_notifications", false)) {
            store.prefs.edit { putBoolean("asked_notifications", true) }
            permission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    return ReminderControls(store.reminderSettings, store.notificationsAllowed, request) {
        context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
    }
}

@Composable
private fun Blocked(alerts: ReminderControls) {
    if (alerts.allowed) return
    Row(Modifier.fillMaxWidth().padding(10.dp, 3.dp, 10.dp, 10.dp).clip(RoundedCornerShape(14.dp))
        .background(C.orange.copy(.10f)).clickable(onClick = alerts.openSystem).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Txt(W("Уведомления отключены в Android. Нажми, чтобы разрешить.",
            "Notifications are off in Android. Tap to allow them."), 13, C.orange, 700, Modifier.weight(1f))
        Glyph("go", 16, C.orange)
    }
}

@Composable
fun ReminderRow(lead: Int?, alerts: ReminderControls, change: (Int?) -> Unit) {
    var show by rememberSaveable { mutableStateOf(false) }
    val effective = lead ?: alerts.settings.days
    MenuRow("bell", W("Напомнить", "Remind me"), W.reminder(effective)) { show = true }
    if (effective >= 0) Blocked(alerts)
    if (show) LeadDialog(lead, alerts.settings, true, { show = false }) {
        show = false
        change(it)
        if ((it ?: alerts.settings.days) >= 0) alerts.request()
    }
}

@Composable
private fun LeadDialog(initial: Int?, settings: ReminderSettings, individual: Boolean,
                       close: () -> Unit, choose: (Int?) -> Unit) {
    var input by rememberSaveable { mutableStateOf((initial ?: settings.days).takeIf { it >= 0 }?.toString() ?: "1") }
    val n = input.toIntOrNull()?.takeIf { it in 0..MAX_LEAD }
    val focus = LocalFocusManager.current
    Dialog(onDismissRequest = close) {
        Panel(Modifier.verticalScroll(rememberScrollState())) {
            Column(Modifier.padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Txt(W("Когда напомнить?", "When to remind?"), 19, weight = 800, modifier = Modifier.weight(1f))
                    Round("close", W("Закрыть", "Close"), C.bg, onTap = close)
                }
                Gap(16)
                val hint = W("Дней до оплаты", "Days before payment")
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(C.bg).padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Round("minus", W("На день меньше", "One day less"), C.panel, C.accent) {
                        input = ((n ?: 1) - 1).coerceAtLeast(0).toString()
                    }
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        BasicTextField(input, { text ->
                            if (text.length <= 3 && text.all { it in '0'..'9' }) input = text
                        }, Modifier.fillMaxWidth().semantics { contentDescription = hint }, singleLine = true,
                            textStyle = type(28, C.ink, 800).copy(textAlign = TextAlign.Center),
                            cursorBrush = SolidColor(C.accent),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }))
                        Txt(if (n == null) W("От 0 до 365", "0 to 365") else W.reminder(n),
                            12, if (n == null) C.red else C.subtle, 700, lines = 1, fit = true)
                    }
                    Round("add", W("На день больше", "One day more"), C.panel, C.accent) {
                        input = ((n ?: 0) + 1).coerceAtMost(MAX_LEAD).toString()
                    }
                }
                Gap()
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(0, 1, 3, 7, 14).forEach { day ->
                        Box(Modifier.weight(1f).height(42.dp).clip(RoundedCornerShape(14.dp))
                            .background(if (day == n) C.soft else C.bg).clickable {
                                input = day.toString()
                                focus.clearFocus()
                            }, contentAlignment = Alignment.Center) {
                            Txt(day.toString(), 15, if (day == n) C.accent else C.ink, 800)
                        }
                    }
                }
                Gap()
                Txt(W("Введи любое число от 0 до 365. Ноль — в день оплаты.",
                    "Enter 0 to 365 days. Choose 0 for the due date."), 13, C.subtle, 500, center = true)
                Gap(16)
                Action(W("Применить", "Apply"), enabled = n != null) { if (n != null) choose(n) }
                if (individual) {
                    Gap(6)
                    TextButton(onClick = { choose(null) }) {
                        Txt(W("Как в настройках", "Use default") + " · " + W.reminder(settings.days),
                            13, C.accent, 700, lines = 1, fit = true)
                    }
                }
                TextButton(onClick = { choose(SILENT) }) {
                    Txt(W("Не напоминать", "No reminder"), 14, C.subtle, 700)
                }
            }
        }
    }
}

@Composable
fun ReminderScreen(alerts: ReminderControls, ledger: Ledger, save: (ReminderSettings) -> Unit, back: () -> Unit) {
    val settings = alerts.settings
    var picker by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    val time = settings.time
    val count = ledger.active.count { (it.reminder ?: settings.days) >= 0 }
    val w = W
    val clockStyle = if (C.dark) R.style.RhythmClockDark else R.style.RhythmClockLight
    Column(Modifier.fillMaxSize()) {
        Bar(W("Напоминания", "Reminders"), back)
        Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp, 6.dp)) {
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).clickable { picker = true }) {
                Waves(Modifier.matchParentSize())
                Column(Modifier.fillMaxWidth().padding(20.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Glyph("bell", 20, Color.White)
                        Space(8)
                        Txt(W("По умолчанию", "Default reminder"), 14, Color.White, 700)
                    }
                    Gap(12)
                    Txt(if (settings.days == SILENT) W("Отключено", "Off") else W.reminder(settings.days),
                        28, Color.White, 800, lines = 1, fit = true)
                    Gap(6)
                    Txt(W("Изменить срок", "Change timing") + "  ›", 14, Color.White, 700)
                }
            }
            Gap(16)
            Panel {
                MenuRow("bell", W("Напомнить", "Remind me"), W.reminder(settings.days)) { picker = true }
                Line()
                MenuRow("clock", W("Время", "Time"), time.toString()) {
                    val dialog = TimePickerDialog(context, clockStyle, { _, h, m ->
                        save(settings.copy(minutes = h * 60 + m))
                    }, time.hour, time.minute, true)
                    dialog.setButton(TimePickerDialog.BUTTON_NEGATIVE, w("Отмена", "Cancel"), dialog)
                    dialog.show()
                }
                if (settings.days >= 0 || count > 0) Blocked(alerts)
            }
            Gap()
            Txt(W("Общий срок действует и для уже добавленных подписок. В карточке любой подписки можно выбрать другой срок или отключить напоминание.",
                "The default also applies to existing subscriptions. Open any subscription to change or disable its reminder."),
                14, C.subtle, 500, Modifier.padding(horizontal = 4.dp))
            Gap(18)
            Panel {
                Column(Modifier.padding(16.dp)) {
                    Txt(W("С напоминаниями", "Reminders set") + " · " + W.count(count), 15, weight = 800)
                    Gap(6)
                    Txt(W("Одно напоминание на каждый платёж по местному времени. Android может задержать доставку.",
                        "One notification per payment, in local time. Android may delay delivery."), 13, C.subtle, 500)
                }
            }
            if (Build.MANUFACTURER.equals("vivo", true) || Build.BRAND.equals("iQOO", true)) {
                Gap(14)
                Panel {
                    MenuRow("settings", W("Работа в фоне на vivo", "Background activity on vivo")) {
                        context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            ("package:" + context.packageName).toUri()))
                    }
                    Txt(W("Если уведомления приходят только при открытии приложения, открой «Батарея» → «Контроль фонового энергопотребления» и разреши работу в фоне.",
                        "If reminders only arrive when you open Rhythm, select Battery usage → Background power control → Allow background power usage."),
                        13, C.subtle, 500, Modifier.padding(16.dp, 0.dp, 16.dp, 16.dp))
                }
            }
            Gap(22)
        }
    }
    if (picker) LeadDialog(settings.days, settings, false, { picker = false }) { lead ->
        picker = false
        save(settings.copy(days = lead ?: SILENT))
        if (lead != null && lead >= 0) alerts.request()
    }
}
