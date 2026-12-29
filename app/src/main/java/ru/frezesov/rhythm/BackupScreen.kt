package ru.frezesov.rhythm

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private fun Words.stamp(time: Instant): String {
    val local = time.atZone(ZoneId.systemDefault())
    return date(local.toLocalDate(), true) + " · " + local.format(DateTimeFormatter.ofPattern("HH:mm"))
}

@Composable
fun BackupScreen(ledger: Ledger, transfer: BackupTransfer, alerts: ReminderControls, back: () -> Unit) {
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) {
        if (it != null) transfer.export(it)
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) {
        if (it != null) transfer.inspect(it)
    }
    val preview = transfer.preview
    val exit = {
        if (!transfer.busy) {
            transfer.dismiss()
            if (preview == null) back()
        }
    }
    BackHandler(onBack = exit)
    if (transfer.busy) {
        Dialog(onDismissRequest = {}, properties = DialogProperties(false, false)) {
            Panel {
                Row(Modifier.padding(22.dp), verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(24.dp), color = C.accent, strokeWidth = 3.dp)
                    Space(15)
                    Txt(W("Обработка данных…", "Processing data…"), 16, weight = 700)
                }
            }
        }
    }
    if (preview != null) {
        BackupPreview(preview, ledger, exit, transfer::restore)
        return
    }
    var remove by remember { mutableStateOf(false) }
    if (remove) Confirm(W("Удалить локальную копию?", "Delete recovery copy?"),
        W("Текущие подписки и файлы, сохранённые вручную, останутся.",
            "Your current subscriptions and exported files will stay intact."),
        W("Удалить", "Delete"), { remove = false }) { remove = false; transfer.removeRecovery() }

    Column(Modifier.fillMaxSize()) {
        Bar(W("Резервная копия", "Backup & restore"), exit)
        Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp, 6.dp)) {
            val status = transfer.status
            if (status != null) {
                val ok = status == TransferStatus.SAVED || status == TransferStatus.RESTORED || status == TransferStatus.REMOVED
                Panel {
                    Row(Modifier.padding(16.dp, 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Txt(W.transferMessage(status), 14, if (ok) C.green else C.orange, 700, Modifier.weight(1f))
                        Round("close", W("Закрыть", "Dismiss"), tint = C.subtle, onTap = transfer::dismiss)
                    }
                    if (status == TransferStatus.RESTORED && !alerts.allowed &&
                        ledger.active.any { (it.reminder ?: ledger.reminders.days) >= 0 }) {
                        Line()
                        MenuRow("bell", W("Разрешить уведомления", "Allow notifications"), onTap = alerts.openSystem)
                    }
                }
                Gap()
            }
            Panel {
                Column(Modifier.padding(18.dp)) {
                    Glyph("export", 26, C.accent)
                    Gap(12)
                    Txt(W("Сохранить в файл", "Save a backup"), 20, weight = 800)
                    Gap(6)
                    Txt(W("В копию войдут подписки, архив, история оплат, бюджеты и напоминания.",
                        "Includes subscriptions, archive, payments, budgets and reminders."), 14, C.subtle)
                    Gap(14)
                    Action(W("Создать копию", "Create backup"), enabled = !transfer.busy) {
                        val stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd_HHmmss"))
                        export.launch("Rhythm-$stamp.json")
                    }
                    if (transfer.lastExport > 0) {
                        Gap(10)
                        Txt(W("Последнее сохранение", "Last export") + "\n" + W.stamp(Instant.ofEpochMilli(transfer.lastExport)),
                            12, C.subtle)
                    }
                }
            }
            Gap()
            Txt(W("Файл JSON не зашифрован. Храни его там, где только у тебя есть доступ.",
                "The JSON file is not encrypted. Save it somewhere only you can access."), 13, C.subtle, 500,
                Modifier.padding(horizontal = 4.dp))
            Gap(24)
            Label(W("Перенос данных", "Transfer data"))
            Panel {
                MenuRow("import", W("Восстановить из файла", "Restore from file")) {
                    open.launch(arrayOf("application/json", "text/plain", "application/octet-stream"))
                }
            }
            Gap(9)
            Txt(W("Выбери копию «Ритма». Сначала ты увидишь её содержимое. После подтверждения она заменит данные на этом устройстве.",
                "Choose a Rhythm backup to preview it. Your data on this device is replaced only after you confirm."),
                13, C.subtle, 500, Modifier.padding(horizontal = 4.dp))
            if (transfer.hasRecovery) {
                Gap(24)
                Label(W("До последнего восстановления", "Before the last restore"))
                Panel {
                    MenuRow("history", W("Вернуть прежние данные", "Recover previous data"), onTap = transfer::inspectRecovery)
                    Line()
                    MenuRow("trash", W("Удалить локальную копию", "Delete recovery copy"), color = C.red) { remove = true }
                }
                Gap(9)
                Txt(W("Эта копия хранится в приложении до следующего восстановления или удаления.",
                    "This copy stays inside the app until you restore again or delete it."),
                    13, C.subtle, 500, Modifier.padding(horizontal = 4.dp))
            }
            Gap(24)
        }
    }
}

@Composable
private fun BackupPreview(backup: Backup, current: Ledger, back: () -> Unit, restore: () -> Unit) {
    val data = backup.ledger
    var confirm by remember { mutableStateOf(false) }
    if (confirm) Confirm(W("Заменить данные?", "Replace data?"),
        W("После восстановления в приложении останутся записи из файла. Прежний список можно вернуть в разделе «Резервная копия».",
            "The backup will replace your current records. You can recover the previous list in Backup & restore."),
        W("Заменить", "Replace"), { confirm = false }) { confirm = false; restore() }
    Column(Modifier.fillMaxSize()) {
        Bar(W("Проверка копии", "Review backup"), back)
        Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp, 6.dp)) {
            Txt(W.stamp(backup.created), 16, weight = 800, modifier = Modifier.padding(horizontal = 4.dp))
            Gap(16)
            Panel {
                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Spacer(Modifier.weight(1.3f))
                    Txt(W("Сейчас", "Current"), 13, C.subtle, 700, Modifier.weight(1f), center = true)
                    Txt(W("В копии", "Backup"), 13, C.accent, 800, Modifier.weight(1f), center = true)
                }
                Compare(W("Активные", "Active"), current.active.size, data.active.size)
                Compare(W("В архиве", "Archived"), current.all.size - current.active.size, data.all.size - data.active.size)
                Compare(W("Оплаты", "Payments"), current.history.size, data.history.size)
                Compare(W("Бюджеты", "Budgets"), current.budgets.size, data.budgets.size)
            }
            Gap()
            if (data.all.isNotEmpty()) {
                Panel {
                    data.all.take(4).forEach { s ->
                        Row(Modifier.padding(14.dp, 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Logo(s.name, 34)
                            Space()
                            Txt(s.name, 15, weight = 700, modifier = Modifier.weight(1f), lines = 1)
                            Space(6)
                            Txt(W.amount(s.price, s.money), 14, C.subtle, 700, Modifier.widthIn(max = 110.dp), lines = 1, fit = true)
                        }
                    }
                    if (data.all.size > 4) Txt(W("Ещё ", "And ") + W.count(data.all.size - 4),
                        13, C.subtle, 600, Modifier.padding(14.dp, 8.dp))
                }
            } else {
                Txt(W("В копии нет подписок", "This backup contains no subscriptions"), 15, C.orange, 700)
            }
            Gap(14)
            Txt(W("Напоминания по умолчанию", "Default reminder") + " · " + W.reminder(data.reminders.days) +
                " · " + data.reminders.time, 13, C.subtle, 600, Modifier.padding(horizontal = 4.dp))
            Gap(10)
            Txt(W("Копия заменит записи на устройстве. Язык и оформление останутся прежними.",
                "The backup will replace records on this device. Language and appearance will stay the same."),
                14, C.subtle, 500, Modifier.padding(horizontal = 4.dp))
            Gap(18)
            Action(W("Восстановить", "Restore backup"), "import") { confirm = true }
            Gap(10)
            Action(W("Отмена", "Cancel"), secondary = true, tap = back)
            Gap(20)
        }
    }
}

@Composable
private fun Compare(label: String, current: Int, incoming: Int) {
    Line()
    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
        Txt(label, 14, weight = 700, modifier = Modifier.weight(1.3f))
        Txt(current.toString(), 15, C.subtle, 700, Modifier.weight(1f), center = true)
        Txt(incoming.toString(), 15, C.accent, 800, Modifier.weight(1f), center = true)
    }
}

private fun Words.transferMessage(status: TransferStatus): String = when (status) {
    TransferStatus.SAVED -> this("Копия сохранена и проверена", "Backup saved and verified")
    TransferStatus.UNVERIFIED -> this("Файл записан, но проверить его не удалось. Попробуй другую папку.",
        "The file was saved but could not be verified. Try another location.")
    TransferStatus.RESTORED -> this("Данные восстановлены", "Data restored")
    TransferStatus.REMOVED -> this("Локальная копия удалена", "Recovery copy deleted")
    TransferStatus.INVALID -> this("Файл повреждён или создан другим приложением. Данные не изменились.",
        "Invalid or damaged backup. Your data is unchanged.")
    TransferStatus.VERSION -> this("Для этой копии нужна другая версия «Ритма».", "This backup needs a different version of Rhythm.")
    TransferStatus.SIZE -> this("Слишком большой объём данных. Максимум 16 МБ.", "Too much data. File size limit is 16 MB.")
    TransferStatus.READ_ERROR -> this("Не удалось прочитать файл. Проверь доступ к нему.", "Can't read the file. Check access and try again.")
    TransferStatus.WRITE_ERROR -> this("Не удалось сохранить изменения. Проверь свободное место и доступ к файлу.",
        "Couldn't save changes. Check free space and access to the file.")
    TransferStatus.RESTORE_ERROR -> this("Не удалось восстановить копию. Прежние данные сохранены.",
        "Restore failed. Your previous data is intact.")
}
