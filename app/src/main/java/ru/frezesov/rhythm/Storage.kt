package ru.frezesov.rhythm

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.time.LocalDate
import java.time.ZonedDateTime

class Storage(context: Context, name: String = "rhythm.db") : SQLiteOpenHelper(context, name, null, 3) {
    override fun onConfigure(db: SQLiteDatabase) = db.setForeignKeyConstraintsEnabled(true)

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("""CREATE TABLE subscriptions (
            id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL, plan TEXT NOT NULL,
            price INTEGER NOT NULL CHECK(price>0), money TEXT NOT NULL, cycle TEXT NOT NULL,
            due INTEGER NOT NULL, anchor INTEGER NOT NULL, archived INTEGER NOT NULL,
            reminder INTEGER)""")
        db.execSQL("""CREATE TABLE payments (
            id INTEGER PRIMARY KEY AUTOINCREMENT, sub INTEGER NOT NULL REFERENCES subscriptions(id) ON DELETE CASCADE,
            date INTEGER NOT NULL, due INTEGER NOT NULL, next INTEGER NOT NULL,
            price INTEGER NOT NULL, money TEXT NOT NULL, cycle TEXT NOT NULL, anchor INTEGER NOT NULL)""")
        db.execSQL("CREATE INDEX payment_subscription ON payments(sub)")
        createReminderHistory(db)
    }

    private fun createReminderHistory(db: SQLiteDatabase) {
        // При отмене оплаты можно вернуться к любой из уже показанных дат.
        db.execSQL("""CREATE TABLE reminder_history (
            sub INTEGER NOT NULL REFERENCES subscriptions(id) ON DELETE CASCADE,
            due INTEGER NOT NULL,
            PRIMARY KEY (sub, due)) WITHOUT ROWID""")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE subscriptions ADD COLUMN reminder INTEGER")
        }
        if (oldVersion < 3) {
            createReminderHistory(db)
            if (oldVersion == 2) {
                // Сохранённая дата может отличаться от текущей после оплаты или её отмены.
                db.execSQL("""INSERT INTO reminder_history(sub, due)
                    SELECT id, reminded_due FROM subscriptions WHERE reminded_due IS NOT NULL""")
            }
        }
    }

    fun subscriptions(): List<Subscription> {
        val db = readableDatabase
        val rows = mutableListOf<Subscription>()
        db.rawQuery("SELECT id,name,plan,price,money,cycle,due,anchor,archived,reminder FROM subscriptions ORDER BY id", null).use {
            while (it.moveToNext()) rows += Subscription(
                it.getLong(0), it.getString(1), it.getString(2), it.getLong(3),
                Money.valueOf(it.getString(4)), Cycle.valueOf(it.getString(5)),
                LocalDate.ofEpochDay(it.getLong(6)), it.getInt(7), it.getInt(8) == 1,
                if (it.isNull(9)) null else it.getInt(9)
            )
        }
        return rows
    }

    // Оплата или её отмена не должна менять дату между чтением подписок и проверкой отметок.
    fun planReminders(settings: ReminderSettings, now: ZonedDateTime) = transaction {
        reminderPlan(subscriptions(), reminded(), settings, now)
    }

    private fun reminded(): Set<Long> = buildSet {
        readableDatabase.rawQuery("""SELECT s.id FROM subscriptions AS s
            JOIN reminder_history AS h ON h.sub=s.id AND h.due=s.due""", null).use {
            while (it.moveToNext()) add(it.getLong(0))
        }
    }

    fun markReminded(s: Subscription) {
        writableDatabase.execSQL("""INSERT OR IGNORE INTO reminder_history(sub, due)
            SELECT id, due FROM subscriptions WHERE id=? AND due=?""",
            arrayOf(s.id, s.due.toEpochDay()))
    }

    fun read(): Ledger {
        val db = readableDatabase
        val rows = subscriptions()
        val payments = mutableListOf<Payment>()
        db.rawQuery("SELECT id,sub,date,due,next,price,money,cycle,anchor FROM payments ORDER BY id DESC", null).use {
            while (it.moveToNext()) payments += Payment(
                it.getLong(0), it.getLong(1), LocalDate.ofEpochDay(it.getLong(2)),
                LocalDate.ofEpochDay(it.getLong(3)), LocalDate.ofEpochDay(it.getLong(4)),
                it.getLong(5), Money.valueOf(it.getString(6)), Cycle.valueOf(it.getString(7)), it.getInt(8)
            )
        }
        return Ledger(rows, payments)
    }

    fun save(s: Subscription) {
        val values = ContentValues().apply {
            put("name", s.name)
            put("plan", s.plan)
            put("price", s.price)
            put("money", s.money.name)
            put("cycle", s.cycle.name)
            put("due", s.due.toEpochDay())
            put("anchor", s.anchor)
            put("archived", s.archived)
            put("reminder", s.reminder)
        }
        if (s.id == 0L) writableDatabase.insertOrThrow("subscriptions", null, values)
        else check(writableDatabase.update("subscriptions", values, "id=?", arrayOf(s.id.toString())) == 1)
    }

    fun remove(s: Subscription) {
        check(writableDatabase.delete("subscriptions", "id=?", arrayOf(s.id.toString())) == 1)
    }

    fun pay(s: Subscription, today: LocalDate) = transaction {
        check(!s.archived)
        val next = s.next()
        val updated = update("subscriptions", ContentValues().apply { put("due", next.toEpochDay()) },
            "id=? AND due=? AND archived=0", arrayOf(s.id.toString(), s.due.toEpochDay().toString()))
        check(updated == 1)
        insertOrThrow("payments", null, ContentValues().apply {
            put("sub", s.id)
            put("date", today.toEpochDay())
            put("due", s.due.toEpochDay())
            put("next", next.toEpochDay())
            put("price", s.price)
            put("money", s.money.name)
            put("cycle", s.cycle.name)
            put("anchor", s.anchor)
        })
    }

    fun undo(p: Payment) = transaction {
        val deleted = delete("payments",
            "id=? AND id=(SELECT MAX(id) FROM payments WHERE sub=?)", arrayOf(p.id.toString(), p.sub.toString()))
        check(deleted == 1)
        val updated = update("subscriptions", ContentValues().apply { put("due", p.due.toEpochDay()) },
            "id=? AND due=? AND cycle=? AND anchor=?",
            arrayOf(p.sub.toString(), p.next.toEpochDay().toString(), p.cycle.name, p.anchor.toString()))
        check(updated == 1)
    }

    private fun <T> transaction(action: SQLiteDatabase.() -> T): T {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val result = db.action()
            db.setTransactionSuccessful()
            return result
        } finally {
            db.endTransaction()
        }
    }
}
