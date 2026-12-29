package ru.frezesov.rhythm

import android.util.Base64
import android.util.JsonReader
import android.util.JsonToken
import android.util.JsonWriter
import java.io.ByteArrayOutputStream
import java.io.FilterInputStream
import java.io.InputStream
import java.io.OutputStream
import java.io.OutputStreamWriter
import java.security.DigestOutputStream
import java.security.MessageDigest
import java.time.Instant
import java.time.LocalDate

/** Файл читается только как данные. Схему и запросы SQLite всегда задаёт приложение. */
object BackupFile {
    private const val VERSION = 1
    private const val MAX_BYTES = 16 * 1024 * 1024

    class UnsupportedVersion : Exception()
    class TooLarge : Exception()

    fun encode(backup: Backup): ByteArray {
        backup.validate()
        val out = ByteArrayOutputStream()
        write(out, backup, checksum(backup))
        if (out.size() > MAX_BYTES) throw TooLarge()
        return out.toByteArray()
    }

    private fun checksum(backup: Backup): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val sink = object : OutputStream() {
            override fun write(b: Int) = Unit
            override fun write(b: ByteArray, off: Int, len: Int) = Unit
        }
        write(DigestOutputStream(sink, digest), backup, null)
        return Base64.encodeToString(digest.digest(), Base64.NO_WRAP)
    }

    private fun write(out: OutputStream, backup: Backup, checksum: String?) {
        val data = backup.ledger
        JsonWriter(OutputStreamWriter(out, Charsets.UTF_8).buffered()).use { writer ->
            with(writer) {
                beginObject()
                name("format").value("Rhythm")
                name("version").value(VERSION.toLong())
                name("created").value(backup.created.toString())
                name("reminderDays").value(data.reminders.days.toLong())
                name("reminderMinutes").value(data.reminders.minutes.toLong())
                name("budgets").beginArray()
                for ((currency, amount) in data.budgets.toSortedMap()) {
                    beginObject()
                    name("currency").value(currency.name)
                    name("amount").value(amount)
                    endObject()
                }
                endArray()
                name("subscriptions").beginArray()
                for (s in data.all) {
                    beginObject()
                    name("id").value(s.id)
                    name("name").value(s.name)
                    name("plan").value(s.plan)
                    name("price").value(s.price)
                    name("currency").value(s.money.name)
                    name("cycle").value(s.cycle.name)
                    name("due").value(s.due.toString())
                    name("anchor").value(s.anchor.toLong())
                    name("archived").value(s.archived)
                    name("reminder").value(s.reminder as Number?)
                    name("category").value(s.category?.name)
                    name("note").value(s.note)
                    endObject()
                }
                endArray()
                name("payments").beginArray()
                for (p in data.history) {
                    beginObject()
                    name("id").value(p.id)
                    name("subscription").value(p.sub)
                    name("date").value(p.date.toString())
                    name("due").value(p.due.toString())
                    name("next").value(p.next.toString())
                    name("price").value(p.price)
                    name("currency").value(p.money.name)
                    name("cycle").value(p.cycle.name)
                    name("anchor").value(p.anchor.toLong())
                    endObject()
                }
                endArray()
                name("notified").beginArray()
                for (mark in backup.marks) {
                    beginObject()
                    name("subscription").value(mark.sub)
                    name("due").value(mark.due.toString())
                    endObject()
                }
                endArray()
                if (checksum != null) name("sha256").value(checksum)
                endObject()
            }
        }
    }

    fun read(input: InputStream): Backup {
        val limited = object : FilterInputStream(input) {
            var count = 0

            override fun read(b: ByteArray, off: Int, len: Int): Int {
                val n = super.read(b, off, len)
                if (n > 0) count += n
                if (count > MAX_BYTES) throw TooLarge()
                return n
            }

            override fun read(): Int {
                val value = super.read()
                if (value >= 0 && ++count > MAX_BYTES) throw TooLarge()
                return value
            }
        }
        // Фиксированный порядок полей позволяет читать большие файлы без дерева JSON.
        return JsonReader(limited.reader(Charsets.UTF_8)).use { reader ->
            with(reader) {
                beginObject()
                require(text("format") == "Rhythm")
                if (int("version") != VERSION) throw UnsupportedVersion()
                val created = Instant.parse(text("created"))
                val settings = ReminderSettings(int("reminderDays"), int("reminderMinutes"))
                val budgets = rows("budgets", Money.entries.size) {
                    Money.valueOf(text("currency")) to number("amount")
                }
                require(budgets.toMap().size == budgets.size)
                val subscriptions = rows("subscriptions", Backup.MAX_SUBSCRIPTIONS) {
                    Subscription(
                        number("id"), text("name"), text("plan"), number("price"),
                        Money.valueOf(text("currency")), Cycle.valueOf(text("cycle")), date("due"),
                        int("anchor"), field("archived").nextBoolean(),
                        field("reminder").optional { integer() },
                        field("category").optional { Category.valueOf(stringValue()) }, text("note")
                    )
                }
                val payments = rows("payments", Backup.MAX_EVENTS) {
                    Payment(
                        number("id"), number("subscription"), date("date"), date("due"), date("next"),
                        number("price"), Money.valueOf(text("currency")), Cycle.valueOf(text("cycle")), int("anchor")
                    )
                }
                val marks = rows("notified", Backup.MAX_EVENTS) {
                    ReminderMark(number("subscription"), date("due"))
                }
                val expected = text("sha256")
                endObject()
                require(peek() == JsonToken.END_DOCUMENT)
                val backup = Backup(created, Ledger(subscriptions, payments, budgets.toMap(), settings), marks)
                backup.validate()
                require(checksum(backup) == expected)
                backup
            }
        }
    }

    private fun JsonReader.field(name: String) = apply { require(nextName() == name) }
    private fun JsonReader.stringValue(): String {
        require(peek() == JsonToken.STRING)
        return nextString()
    }

    private fun JsonReader.digits(): String {
        require(peek() == JsonToken.NUMBER)
        return nextString()
    }

    private fun JsonReader.text(name: String) = field(name).stringValue()
    private fun JsonReader.date(name: String) = LocalDate.parse(text(name))
    private fun JsonReader.number(name: String) = field(name).digits().toLong()
    private fun JsonReader.int(name: String) = field(name).integer()
    private fun JsonReader.integer() = digits().toInt()

    private inline fun <T> JsonReader.optional(value: () -> T): T? {
        if (peek() != JsonToken.NULL) return value()
        nextNull()
        return null
    }

    private inline fun <T> JsonReader.rows(name: String, limit: Int, read: () -> T): List<T> {
        field(name).beginArray()
        val rows = mutableListOf<T>()
        while (hasNext()) {
            if (rows.size >= limit) throw TooLarge()
            beginObject()
            rows += read()
            endObject()
        }
        endArray()
        return rows
    }
}
