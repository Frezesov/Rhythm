package ru.frezesov.rhythm

import android.content.ContextWrapper
import android.database.sqlite.SQLiteException
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.time.LocalDate
import java.time.ZoneId

@RunWith(AndroidJUnit4::class)
class BackupTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val name = "backup-test.db"
    private val day = LocalDate.of(2028, 1, 31)

    @Before
    @After
    fun clear() {
        context.deleteDatabase(name)
        context.deleteSharedPreferences("test-legacy-preferences")
        RecoveryFile(File(context.cacheDir, "test-recovery.json")).delete()
    }

    private fun example(): Backup = Storage(context, name).use { db ->
        db.setReminders(ReminderSettings(14, 8 * 60 + 15))
        db.setBudget(Money.RUB, 345600)
        db.setBudget(Money.USD, 1799)
        db.save(Subscription(name = "Телеграм", plan = "Семейный", price = 99990, due = day,
            note = "Для семьи\nСкидка \"10%\" 🎶", category = Category.SOCIAL))
        db.save(Subscription(name = "Archived", price = 599, money = Money.USD, due = day,
            archived = true, reminder = SILENT))
        val first = db.subscriptions().first()
        db.markReminded(first)
        db.pay(first, day.minusDays(1))
        db.markReminded(db.subscriptions().first())
        db.snapshot()
    }

    @Test fun transferAndUndoKeepPriceHistoryAnchorAndNotificationDates() {
        val original = example()
        val snapshot = BackupFile.read(BackupFile.encode(original).inputStream())
        assertEquals(original, snapshot)
        clear()
        Storage(context, name).use { db ->
            db.restore(snapshot)
            db.restore(snapshot)
            assertEquals(original.ledger, db.read())
            assertEquals(original.marks, db.snapshot().marks)
            assertEquals(day.plusMonths(2), db.read().active.single().next())
            db.undo(db.read().history.first())
            val noon = day.atTime(12, 0).atZone(ZoneId.of("Europe/Moscow"))
            assertTrue(db.planReminders(db.reminderSettings(), noon).ready.isEmpty())
            db.save(Subscription(name = "Next", price = 1, due = day))
            assertTrue(db.subscriptions().last().id > original.ledger.all.last().id)
        }
    }

    @Test fun malformedNewerAndModifiedCopiesAreRejected() {
        val original = example()
        val text = BackupFile.encode(original).decodeToString()
        for (invalid in listOf(
            "", "[]", "{}", text.dropLast(5), text + "{}", text.replace("99990", "99991"),
            text.replace("\"Rhythm\"", "\"other\""), text.replace("2028-01-31", "2028-02-31"),
            text.replace("\"version\":1", "\"version\":2"), text.replace("\"reminderDays\":14", "\"reminderDays\":4294967310"),
            text.replace("\"amount\":1799", "\"amount\":1.799e3"), text.replace("Телеграм", "Telegram")
        )) {
            assertNotEquals(text, invalid)
            assertTrue(runCatching { BackupFile.read(invalid.byteInputStream()) }.isFailure)
        }
        Storage(context, name).use { db -> assertEquals(original.ledger, db.read()) }
    }

    @Test fun emptyFileWithNoSubscriptionsCanTransferBudgets() {
        Storage(context, name).use { db ->
            db.setBudget(Money.EUR, 123)
            val snapshot = db.snapshot()
            assertEquals(snapshot, BackupFile.read(BackupFile.encode(snapshot).inputStream()))
        }
    }

    @Test fun failedInsertRollsBackIncludingTheDeletes() {
        val original = example()
        Storage(context, name).use { db ->
            db.setBudget(Money.EUR, 123)
            db.save(Subscription(name = "Keep me", price = 100, due = day))
            val before = db.snapshot()
            db.writableDatabase.execSQL("""CREATE TRIGGER test_fail BEFORE INSERT ON payments
                BEGIN SELECT RAISE(ABORT, 'test'); END""")
            var writes = 0
            assertTrue(runCatching { db.restore(original) { writes++ } }.exceptionOrNull() is SQLiteException)
            assertEquals(0, writes)
            assertEquals(before.ledger, db.read())
            assertEquals(before.marks, db.snapshot().marks)
        }
    }

    @Test fun failedRecoveryWriteDoesNotReplaceCurrentData() {
        val source = example()
        Storage(context, name).use { db ->
            db.save(Subscription(name = "Later", price = 100, due = day))
            val current = db.snapshot()
            val error = runCatching {
                db.restore(source) { previous ->
                    assertEquals(current.ledger, previous.ledger)
                    throw java.io.IOException("No space")
                }
            }.exceptionOrNull()
            assertTrue(error is java.io.IOException)
            assertEquals(current.ledger, db.read())
            assertEquals(current.marks, db.snapshot().marks)
            db.restore(source) { assertEquals(current.ledger, it.ledger) }
            assertEquals(source.ledger, db.read())
        }
    }

    @Test fun recoverySurvivesRestartAndCanBeReplacedAndDeleted() {
        val original = example()
        val file = File(context.cacheDir, "test-recovery.json")
        RecoveryFile(file).save(original)
        val afterRestart = RecoveryFile(file)
        assertTrue(afterRestart.exists())
        assertEquals(original, afterRestart.read())
        val newer = original.copy(ledger = original.ledger.copy(budgets = emptyMap()))
        afterRestart.save(newer)
        assertEquals(newer, RecoveryFile(file).read())
        afterRestart.delete()
        assertFalse(afterRestart.exists())
    }

    @Test fun versionThreeUpgradeCopiesPreferencesOnceAndPreservesNotificationMarks() {
        val legacy = object : ContextWrapper(context) {
            override fun getSharedPreferences(name: String, mode: Int) =
                context.getSharedPreferences("test-legacy-preferences", mode)
        }
        val prefs = legacy.getSharedPreferences("preferences", 0)
        prefs.edit().putInt("lead_days", 4).putInt("remind_at", 487).commit()
        context.openOrCreateDatabase(name, 0, null).use { db ->
            db.execSQL("""CREATE TABLE subscriptions (
                id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL, plan TEXT NOT NULL,
                price INTEGER NOT NULL, money TEXT NOT NULL, cycle TEXT NOT NULL,
                due INTEGER NOT NULL, anchor INTEGER NOT NULL, archived INTEGER NOT NULL, reminder INTEGER)""")
            db.execSQL("""CREATE TABLE payments (
                id INTEGER PRIMARY KEY AUTOINCREMENT, sub INTEGER NOT NULL REFERENCES subscriptions(id) ON DELETE CASCADE,
                date INTEGER NOT NULL, due INTEGER NOT NULL, next INTEGER NOT NULL,
                price INTEGER NOT NULL, money TEXT NOT NULL, cycle TEXT NOT NULL, anchor INTEGER NOT NULL)""")
            db.execSQL("""CREATE TABLE reminder_history (sub INTEGER NOT NULL REFERENCES subscriptions(id)
                ON DELETE CASCADE, due INTEGER NOT NULL, PRIMARY KEY (sub, due)) WITHOUT ROWID""")
            db.execSQL("INSERT INTO subscriptions VALUES (1,'Plus','',10000,'RUB','MONTH',${day.toEpochDay()},31,0,NULL)")
            db.execSQL("INSERT INTO reminder_history VALUES (1,${day.toEpochDay()})")
            db.version = 3
        }
        Storage(legacy, name).use { db ->
            assertEquals(ReminderSettings(4, 487), db.read().reminders)
            assertEquals("", db.read().active.single().note)
            assertEquals(listOf(ReminderMark(1, day)), db.snapshot().marks)
            db.setReminders(ReminderSettings(2, 600))
        }
        Storage(legacy, name).use { assertEquals(ReminderSettings(2, 600), it.reminderSettings()) }
    }
}
