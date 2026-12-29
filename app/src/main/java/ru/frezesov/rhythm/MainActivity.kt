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

import android.app.Application
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.platform.LocalConfiguration
import androidx.core.content.edit
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class Store(app: Application) : AndroidViewModel(app) {
    private val storage = Storage(app)
    val prefs = app.getSharedPreferences("preferences", Context.MODE_PRIVATE)
    var accent by mutableStateOf(Accent.entries.firstOrNull { it.name == prefs.getString("accent", null) } ?: Accent.IRIS)
        private set
    fun chooseAccent(value: Accent) {
        accent = value
        prefs.edit { putString("accent", value.name) }
    }
    var data by mutableStateOf<Ledger?>(null)
        private set
    var error by mutableStateOf(false)
    var busy by mutableStateOf(false)
        private set
    var today by mutableStateOf(LocalDate.now())
    var undo by mutableStateOf<Payment?>(null)
    var feedback by mutableStateOf("")
    val reminderSettings get() = data?.reminders ?: ReminderSettings()
    var notificationsAllowed by mutableStateOf(false)
        private set
    var openFromReminder by mutableLongStateOf(0L)
    val transfer = BackupTransfer(app, storage, viewModelScope) {
        data = it
        feedback = ""
        undo = null
        openFromReminder = 0
    }

    fun configure(value: ReminderSettings) {
        change({ setReminders(value) })
    }

    fun refreshReminders() {
        val app = getApplication<Application>()
        notificationsAllowed = Reminders.allowed(app)
        viewModelScope.launch(Dispatchers.IO) { Reminders.refresh(app) }
    }

    init { change() }

    fun change(action: Storage.() -> Unit = {}, done: (Ledger) -> Unit = {}) {
        if (busy || transfer.busy) return
        busy = true
        viewModelScope.launch {
            try {
                val updated = withContext(Dispatchers.IO) {
                    action(storage)
                    Reminders.refresh(getApplication())
                    storage.read()
                }
                data = updated
                feedback = ""
                undo = null
                done(updated)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                android.util.Log.e("Rhythm", "Database operation failed", e)
                error = true
            } finally {
                busy = false
            }
        }
    }

    override fun onCleared() = storage.close()
}

class MainActivity : ComponentActivity() {
    private val store by lazy { ViewModelProvider(this)[Store::class.java] }

    override fun onResume() {
        super.onResume()
        store.today = LocalDate.now()
        store.refreshReminders()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        store.openFromReminder = intent.getLongExtra(Reminders.OPEN, 0)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) store.openFromReminder = intent.getLongExtra(Reminders.OPEN, 0)
        enableEdgeToEdge()
        setContent {
            val prefs = store.prefs
            var lang by remember { mutableIntStateOf(prefs.getInt("language", 0)) }
            var theme by remember { mutableIntStateOf(prefs.getInt("theme", 0)) }
            val dark = theme == 2 || theme == 0 && isSystemInDarkTheme()
            val en = lang == 2 || lang == 0 && LocalConfiguration.current.locales[0].language != "ru"
            LaunchedEffect(dark) {
                val style = if (dark) SystemBarStyle.dark(0) else SystemBarStyle.light(0, 0)
                enableEdgeToEdge(style, style)
            }
            LaunchedEffect(Unit) {
                lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                    while (true) {
                        store.today = LocalDate.now()
                        delay(30_000)
                    }
                }
            }
            CompositionLocalProvider(LocalColors provides remember(dark, store.accent) { Palette(dark, store.accent) },
                LocalWords provides remember(en) { Words(en) }, LocalToday provides store.today) {
                MaterialTheme(colorScheme = if (dark) darkColorScheme(primary = C.accent) else lightColorScheme(primary = C.accent)) {
                    Box(Modifier.fillMaxSize().background(C.bg).safeDrawingPadding().imePadding()) {
                        val ledger = store.data
                        if (ledger != null) {
                            Rhythm(store, ledger, lang, theme, {
                                lang = it
                                prefs.edit { putInt("language", it) }
                                store.refreshReminders()
                            }, {
                                theme = it
                                prefs.edit { putInt("theme", it) }
                            })
                        }
                        if (store.error) {
                            AlertDialog(onDismissRequest = { if (ledger != null) store.error = false },
                                containerColor = C.panel, title = { Txt(W("Ошибка данных", "Storage error"), 19) },
                                text = { Txt(W("Не удалось прочитать или сохранить данные. Проверь свободное место.",
                                    "Could not read or save your data. Check free space on the device.")) },
                                confirmButton = { TextButton(onClick = {
                                    store.error = false
                                    if (ledger == null) store.change()
                                }) { Txt(if (ledger == null) W("Повторить", "Retry") else "OK") } })
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Rhythm(store: Store, ledger: Ledger, language: Int, theme: Int, lang: (Int) -> Unit, appearance: (Int) -> Unit) {
    var page by rememberSaveable { mutableStateOf("main") }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var annual by rememberSaveable { mutableStateOf(false) }
    var currency by rememberSaveable { mutableStateOf<Money?>(null) }
    var breakdown by rememberSaveable { mutableIntStateOf(0) }
    var subId by rememberSaveable { mutableLongStateOf(0) }
    var origin by rememberSaveable { mutableStateOf("main") }
    val selected = ledger.byId[subId]
    val state = rememberSaveableStateHolder()
    val list = rememberLazyListState()
    val archive = ledger.all.filter { it.archived }
    val scope = rememberCoroutineScope()
    val w = W
    val alerts = reminderControls(store)
    val closeDetail = { page = origin }
    val back: () -> Unit = {
        when (page) {
            "archive", "reminders", "backup" -> page = "settings"
            "details" -> closeDetail()
            "edit" -> page = "details"
            "main" -> tab = 0
            else -> page = "main"
        }
    }
    val details: (Subscription) -> Unit = {
        subId = it.id
        origin = page
        page = "details"
    }
    val add = { page = "add" }
    LaunchedEffect(store.openFromReminder) {
        val target = store.openFromReminder
        if (target > 0) {
            store.openFromReminder = 0
            ledger.byId[target]?.takeUnless { it.archived }?.let {
                origin = "main"
                subId = it.id
                page = "details"
            }
        }
    }
    val pay: (Subscription) -> Unit = { s ->
        store.change({ pay(s, LocalDate.now()) }) {
            store.undo = it.history.first()
            store.feedback = w("Оплачено", "Paid") + " · " + s.name
        }
    }
    val undo: (Payment) -> Unit = { p ->
        store.change({ undo(p) }) { store.feedback = w("Оплата отменена", "Payment undone") }
    }
    BackHandler(enabled = page != "main" || tab != 0, onBack = back)
    val titles = listOf(W("Подписки", "Subscriptions"), W("Календарь", "Calendar"), W("Расходы", "Spending"))
    Box(Modifier.fillMaxSize()) {
        val reveal = remember(page) { Animatable(if (page == "main") 1f else 0f) }
        LaunchedEffect(page) { reveal.animateTo(1f, tween(220)) }
        Box(Modifier.fillMaxSize().graphicsLayer {
            alpha = .58f + .42f * reveal.value
            translationY = 16.dp.toPx() * (1f - reveal.value)
        }) {
            when (page) {
                "main" -> Column(Modifier.fillMaxSize()) {
                    Bar(titles[tab]) {
                        if (tab == 0 && ledger.all.isNotEmpty()) {
                            Round("search", W("Найти подписку", "Find a subscription")) {
                                state.removeState("find")
                                page = "find"
                            }
                            Space(7)
                        }
                        Round("settings", W("Настройки", "Settings")) { page = "settings" }
                        if (ledger.active.isNotEmpty() || tab != 0) {
                            Space(8)
                            Round("add", W("Добавить", "Add"), C.style.middle, Color.White, add)
                        }
                    }
                    FloatingNavigation(titles, tab, { next ->
                        if (tab == next && tab == 0) scope.launch { list.animateScrollToItem(0) }
                        tab = next
                    }) {
                        AnimatedContent(tab, transitionSpec = {
                            val direction = if (targetState > initialState) 1 else -1
                            (fadeIn(tween(190, 25)) + slideInHorizontally(tween(230)) { direction * it / 12 }) togetherWith
                                (fadeOut(tween(115)) + slideOutHorizontally(tween(155)) { -direction * it / 16 })
                        }) { current ->
                            state.SaveableStateProvider(if (current == 2) "expenses-$breakdown" else current) {
                                when (current) {
                                    0 -> Home(ledger, list, add, details, pay) { year, unit ->
                                        annual = year
                                        currency = unit
                                        state.removeState("expenses-$breakdown")
                                        breakdown++
                                        tab = 2
                                    }
                                    1 -> CalendarPage(ledger, details)
                                    else -> Expenses(ledger, details, store, annual, currency)
                                }
                            }
                        }
                    }
                }
                "settings" -> Settings(language, theme, archive.size, lang, appearance, { page = "archive" },
                    store.reminderSettings, { page = "reminders" }, { page = "backup" }, store::chooseAccent, back)
                "backup" -> BackupScreen(ledger, store.transfer, alerts, back)
                "find" -> state.SaveableStateProvider("find") { FindSubscriptions(ledger, back, details, pay) }
                "reminders" -> ReminderScreen(alerts, ledger, store::configure, back)
                "archive" -> Column(Modifier.fillMaxSize()) {
                    Bar(W("Архив", "Archive"), back)
                    Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp, 6.dp)) {
                        if (archive.isEmpty()) EmptyNote("archive", W("В архиве пусто", "Nothing archived"))
                        archive.forEach { s -> SubRow(s, { details(s) }); Gap() }
                    }
                }
                "edit", "add" -> Editor(if (page == "edit") selected else null,
                    Money.valueOf(store.prefs.getString("currency", "RUB")!!), store.busy, back, alerts) { s ->
                    store.change({ save(s) }) {
                        store.prefs.edit { putString("currency", s.money.name) }
                        if (page == "add") {
                            tab = 0
                            page = "main"
                            scope.launch { list.scrollToItem(0) }
                        } else page = "details"
                    }
                }
                "details" -> if (selected != null) key(selected.id) {
                    Details(selected, ledger, back, { page = "edit" }, { pay(selected) }, undo, {
                        store.change({ save(selected.copy(archived = !selected.archived)) }) {
                            store.feedback = if (selected.archived) w("Подписка восстановлена", "Subscription restored")
                                else w("Перенесено в архив", "Subscription archived")
                            closeDetail()
                        }
                    }, {
                        store.change({ remove(selected) }) { closeDetail() }
                    }, alerts) { lead -> store.change({ save(selected.copy(reminder = lead)) }) }
                }
            }
        }
        PaymentFeedback(store, page == "main", undo)
    }
}

@Composable
private fun BoxScope.PaymentFeedback(store: Store, main: Boolean, undo: (Payment) -> Unit) {
    val current = store.feedback.takeIf { it.isNotBlank() }?.let { it to store.undo }
    LaunchedEffect(current) {
        if (current != null) {
            delay(if (current.second == null) 2300 else 5200)
            store.feedback = ""
            store.undo = null
        }
    }
    AnimatedContent(current, Modifier.align(Alignment.BottomCenter)
        .padding(start = 16.dp, end = 16.dp, bottom = if (main) dockClearance else 14.dp),
        transitionSpec = {
            (slideInVertically(spring(.78f, 520f)) { it / 2 } + fadeIn(tween(160))) togetherWith
                (slideOutVertically(tween(160)) { it / 3 } + fadeOut(tween(130))) using SizeTransform(clip = false)
        }) { value ->
        if (value != null) {
            val (message, payment) = value
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color(0xFF28253F))
                .semantics { liveRegion = LiveRegionMode.Polite }
                .clickable {
                    if (value == current) { store.feedback = ""; store.undo = null }
                }.padding(14.dp, 10.dp), verticalAlignment = Alignment.CenterVertically) {
                val tick = remember { Animatable(0f) }
                LaunchedEffect(Unit) { tick.animateTo(1f, spring(.52f, 290f)) }
                Box(Modifier.size(29.dp).graphicsLayer {
                    scaleX = tick.value; scaleY = tick.value; rotationZ = (tick.value - 1f) * 28f
                }.background(Color(0xFF61E6B7), CircleShape), contentAlignment = Alignment.Center) {
                    Glyph("check", 18, Color(0xFF164232), 2.8f)
                }
                Space()
                Column(Modifier.weight(1f)) {
                    Txt(message, 14, Color.White, 700, lines = 1)
                    if (payment != null) Txt(W("Следующая", "Next") + " · " + W.date(payment.next, true), 12,
                        Color(0xFFD8D6EA), 500, lines = 1, fit = true)
                }
                if (payment != null) {
                    Txt(W("Отменить", "Undo"), 14, C.style.darkInk, 800,
                        Modifier.clickable(enabled = value == current) { undo(payment) }.padding(6.dp, 10.dp))
                }
            }
        }
    }
}
