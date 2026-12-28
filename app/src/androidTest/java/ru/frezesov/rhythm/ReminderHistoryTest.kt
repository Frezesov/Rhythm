package ru.frezesov.rhythm

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.ZonedDateTime

@RunWith(AndroidJUnit4::class)
class ReminderHistoryTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val name = "reminder-history-test.db"
    private val now = ZonedDateTime.parse("2026-12-28T12:00+03:00")
    private val today = now.toLocalDate()
    private val weekly = Subscription(name = "Weekly", price = 10000, cycle = Cycle.WEEK,
        due = today.plusDays(3), reminder = 14)

    @Before
    @After
    fun clearTestDb() {
        context.deleteDatabase(name)
    }

    private fun Storage.ready() = planReminders(ReminderSettings(), now).ready

    @Test fun sameDateIsIndependentAcrossSubscriptionsAndLaterDatesStillFire() {
        Storage(context, name).use { db ->
            db.save(weekly)
            db.save(weekly.copy(name = "Other"))
            val (one, other) = db.ready()
            db.markReminded(one)
            db.markReminded(one)
            assertEquals(listOf(other), db.ready())
            db.save(one.copy(archived = true))
            db.save(one.copy(price = 1234))
            assertEquals(listOf(other), db.ready())
            db.remove(other)
            db.save(one.copy(due = one.next()))
            assertEquals(one.next(), db.ready().single().due)
            db.save(one)
            assertTrue(db.ready().isEmpty())
            db.remove(one)
            db.readableDatabase.rawQuery("SELECT count(*) FROM reminder_history", null).use {
                assertTrue(it.moveToFirst())
                assertEquals(0, it.getInt(0))
            }
        }
    }

    @Test fun undoWhenFirstDateWasNeverNotifiedAllowsFirstReminder() {
        Storage(context, name).use { db ->
            db.save(weekly)
            db.pay(db.subscriptions().single(), today)
            db.markReminded(db.ready().single())
            db.undo(db.read().history.single())
            assertEquals(weekly.due, db.ready().single().due)
        }
    }

    private fun legacyDatabase(version: Int) {
        val due = weekly.due.toEpochDay()
        val next = weekly.next().toEpochDay()
        context.openOrCreateDatabase(name, 0, null).use { db ->
            db.execSQL("""CREATE TABLE subscriptions (
                id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL, plan TEXT NOT NULL,
                price INTEGER NOT NULL, money TEXT NOT NULL, cycle TEXT NOT NULL,
                due INTEGER NOT NULL, anchor INTEGER NOT NULL, archived INTEGER NOT NULL)""")
            db.execSQL("""CREATE TABLE payments (
                id INTEGER PRIMARY KEY AUTOINCREMENT, sub INTEGER NOT NULL REFERENCES subscriptions(id) ON DELETE CASCADE,
                date INTEGER NOT NULL, due INTEGER NOT NULL, next INTEGER NOT NULL,
                price INTEGER NOT NULL, money TEXT NOT NULL, cycle TEXT NOT NULL, anchor INTEGER NOT NULL)""")
            db.execSQL("INSERT INTO subscriptions VALUES (1,'Weekly','',10000,'RUB','WEEK',$next,31,0)")
            db.execSQL("INSERT INTO payments VALUES (1,1,${today.toEpochDay()},$due,$next,10000,'RUB','WEEK',31)")
            if (version == 2) {
                db.execSQL("ALTER TABLE subscriptions ADD COLUMN reminder INTEGER")
                db.execSQL("ALTER TABLE subscriptions ADD COLUMN reminded_due INTEGER")
                db.execSQL("UPDATE subscriptions SET reminder=14, reminded_due=$due")
                db.execSQL("INSERT INTO subscriptions VALUES (2,'Two','',15000,'RUB','WEEK',$due,31,0,14,$due)")
                db.execSQL("INSERT INTO subscriptions VALUES (3,'Three','',5000,'RUB','WEEK',$due,31,0,14,NULL)")
            }
            db.version = version
        }
    }

    @Test fun upgradeFromV2PreservesCurrentAndPriorMarksAndNulls() {
        legacyDatabase(2)
        Storage(context, name).use { db ->
            assertEquals(listOf(1L, 3L), db.ready().map { it.id })
            assertEquals(weekly.next(), db.read().history.single().next)
            db.markReminded(db.ready().first())
            db.undo(db.read().history.single())
            assertEquals(listOf(3L), db.ready().map { it.id })
        }
    }

    @Test fun directUpgradeFromV1PreservesHistoryWithoutInventingMarks() {
        legacyDatabase(1)
        Storage(context, name).use { db ->
            val ledger = db.read()
            assertNull(ledger.active.single().reminder)
            assertEquals(weekly.next(), ledger.active.single().due)
            val settings = ReminderSettings(days = 14)
            assertEquals(ledger.active, db.planReminders(settings, now).ready)
            db.undo(ledger.history.single())
            assertEquals(weekly.due, db.subscriptions().single().due)
            db.markReminded(db.subscriptions().single())
            assertTrue(db.planReminders(settings, now).ready.isEmpty())
        }
    }

    @Test fun undoAfterBothNotificationsDoesNotRepeatEitherDate() {
        Storage(context, name).use { db ->
            db.save(weekly)
            val first = db.ready().single()
            db.markReminded(first)
            db.pay(first, today)
            val second = db.ready().single()
            assertEquals(first.due.plusWeeks(1), second.due)
            db.markReminded(second)
            db.undo(db.read().history.single())
        }
        Storage(context, name).use { db ->
            val restored = db.subscriptions().single()
            assertEquals(weekly.due, restored.due)
            assertTrue("Повтор первого напоминания после отмены", db.ready().isEmpty())
            db.pay(restored, today)
            assertTrue("Повтор второго напоминания после новой оплаты", db.ready().isEmpty())
        }
    }
}
