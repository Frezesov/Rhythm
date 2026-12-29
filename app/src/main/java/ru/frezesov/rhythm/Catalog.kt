package ru.frezesov.rhythm

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.edit
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog

val Category.icon get() = when (this) {
    Category.VIDEO -> "video"
    Category.MUSIC -> "music"
    Category.AI -> "spark"
    Category.WORK -> "work"
    Category.CLOUD -> "cloud"
    Category.SOCIAL -> "chat"
    Category.GAMES -> "games"
    Category.SHOPPING -> "bag"
    Category.SECURITY -> "shield"
    Category.LEARNING -> "book"
    Category.HEALTH -> "heart"
    Category.OTHER -> "grid"
}

val Category.tint get() = when (this) {
    Category.VIDEO -> Color(0xFFEB5072)
    Category.MUSIC -> Color(0xFF14AF87)
    Category.AI -> Color(0xFF835BF5)
    Category.WORK -> Color(0xFF4A79EB)
    Category.CLOUD -> Color(0xFF2FAAD8)
    Category.SOCIAL -> Color(0xFFBB55DA)
    Category.GAMES -> Color(0xFFEE893B)
    Category.SHOPPING -> Color(0xFFDBA42A)
    Category.SECURITY -> Color(0xFF119D99)
    Category.LEARNING -> Color(0xFF8A9F2D)
    Category.HEALTH -> Color(0xFFF06459)
    Category.OTHER -> Color(0xFF8C8BA7)
}

@Composable
fun SearchField(query: String, hint: String, change: (String) -> Unit) {
    Field(query, hint, { change(it.limited(60)) }, search = true,
        leading = { Glyph("search", color = C.subtle) },
        trailing = if (query.isBlank()) null else {
            { Round("close", W("Очистить", "Clear"), C.panel, C.subtle) { change("") } }
        })
}

@Composable
fun CategoryRail(groups: List<Category>, value: Category?, select: (Category?) -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        for (group in listOf(null) + groups) {
            val active = value == group
            val background by animateColorAsState(if (active) C.accent else C.panel)
            val color = if (active) C.panel else C.ink
            Row(Modifier.clip(CircleShape).background(background).semantics { selected = active }
                .clickable { select(if (active) null else group) }.padding(14.dp, 11.dp),
                verticalAlignment = Alignment.CenterVertically) {
                if (group != null) {
                    Glyph(group.icon, 17, if (active) color else group.tint, 2.2f)
                    Space(6)
                }
                Txt(group?.let { W.category(it) } ?: W("Все", "All"), 13, color, 800)
            }
        }
    }
}

@Composable
fun Catalog(cancel: () -> Unit, use: (Brand) -> Unit, custom: (String, Category?) -> Unit) {
    var search by rememberSaveable { mutableStateOf("") }
    var group by rememberSaveable { mutableStateOf<Category?>(null) }
    val prefs = LocalContext.current.getSharedPreferences("preferences", android.content.Context.MODE_PRIVATE)
    var grid by rememberSaveable { mutableStateOf(prefs.getBoolean("catalog_grid", true)) }
    val results = remember(search, group) { catalogMatches(search, group) }
    val state = rememberLazyGridState()
    val words = W
    BackHandler(onBack = cancel)
    Column(Modifier.fillMaxSize()) {
        Bar(W("Выбрать сервис", "Choose a service"), cancel) {
            Round(if (grid) "list" else "grid", if (grid) W("Список", "List") else W("Сетка", "Grid")) {
                grid = !grid
                prefs.edit { putBoolean("catalog_grid", grid) }
            }
        }
        Box(Modifier.padding(16.dp, 4.dp)) {
            SearchField(search, W("Сервис или тариф", "Service or plan")) {
                search = it
                state.requestScrollToItem(0)
            }
        }
        Gap(8)
        CategoryRail(Category.entries, group) {
            group = it
            state.requestScrollToItem(0)
        }
        // Отступ внутри сетки уезжает вместе с карточками, поэтому оставляем зазор под фильтрами снаружи.
        Gap(10)
        val background = C.bg
        LazyVerticalGrid(if (grid) GridCells.Adaptive(144.dp) else GridCells.Fixed(1), state = state,
            modifier = Modifier.drawWithCache {
                val edge = 12.dp.toPx()
                val fade = Brush.verticalGradient(listOf(background, background.copy(alpha = 0f)), endY = edge)
                onDrawWithContent {
                    drawContent()
                    val alpha = if (state.firstVisibleItemIndex > 0) 1f
                        else (state.firstVisibleItemScrollOffset / edge).coerceIn(0f, 1f)
                    if (alpha > 0f) drawRect(fade, size = Size(size.width, edge), alpha = alpha)
                }
            },
            contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, 22.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Txt(if (results.isEmpty()) words("Ничего не найдено", "No matches")
                    else words("Сервисы", "Services") + " · " + results.size,
                    14, C.subtle, 700, Modifier.padding(start = 4.dp, bottom = 1.dp))
            }
            items(results, key = { it.name }) { service ->
                val select = { use(service) }
                if (grid) {
                    Column(Modifier.clip(RoundedCornerShape(20.dp)).background(C.panel).clickable(onClick = select)
                        .padding(14.dp)) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Logo(service.name, 40)
                            Spacer(Modifier.weight(1f))
                            Glyph(service.category.icon, 17, C.subtle.copy(.65f))
                        }
                        Gap(12)
                        Txt(service.title(words), 15, weight = 800, lines = 1, fit = true)
                        Gap(2)
                        Txt(service.tariff(words).ifBlank { words.category(service.category) }, 12, C.subtle, 600, lines = 1)
                    }
                } else {
                    Row(Modifier.clip(RoundedCornerShape(18.dp)).background(C.panel).clickable(onClick = select)
                        .padding(13.dp), verticalAlignment = Alignment.CenterVertically) {
                        Logo(service.name, 39)
                        Space(12)
                        Column(Modifier.weight(1f)) {
                            Txt(service.title(words), 15, weight = 800, lines = 1)
                            Txt(service.tariff(words).ifBlank { words.category(service.category) }, 13, C.subtle)
                        }
                        Glyph("go", 16, C.subtle)
                    }
                }
            }
            val query = search.trim()
            if (query.isNotBlank()) item(span = { GridItemSpan(maxLineSpan) }) {
                Panel {
                    MenuRow("add", words("Создать «$query»", "Add “$query”")) {
                        custom(query, group)
                    }
                }
            }
        }
    }
}

@Composable
fun CategoryPicker(name: String, value: Category?, close: () -> Unit, select: (Category?) -> Unit) {
    val auto = knownBrand(name)?.category ?: Category.OTHER
    Dialog(onDismissRequest = close) {
        Panel {
            Row(Modifier.padding(start = 18.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Txt(W("Категория", "Category"), 19, weight = 800, modifier = Modifier.weight(1f))
                Round("close", W("Закрыть", "Close"), onTap = close)
            }
            Line()
            val options = listOf(null) + Category.entries
            LazyColumn(Modifier.heightIn(max = 440.dp)) {
                items(options.size) { i ->
                    val group = options[i]
                    val picked = group == value
                    Row(Modifier.fillMaxWidth().semantics { selected = picked }.clickable { select(group) }
                        .padding(18.dp, 14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Glyph(group?.icon ?: "spark", 20, group?.tint ?: C.accent)
                        Space(11)
                        Txt(if (group == null) W("Авто", "Auto") + " · " + W.category(auto) else W.category(group),
                            15, if (picked) C.accent else C.ink, 700, Modifier.weight(1f))
                        if (picked) Glyph("check", 20, C.accent, 2.5f)
                    }
                }
            }
        }
    }
}

@Composable
fun NoteField(note: String, change: (String) -> Unit) {
    val hint = W("Заметка", "Note")
    Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.Top) {
        Glyph("note", 20, C.accent)
        Space()
        Column(Modifier.weight(1f)) {
            BasicTextField(note, change, Modifier.fillMaxWidth().semantics { contentDescription = hint },
                textStyle = type(15, C.ink, 600), maxLines = 5, cursorBrush = SolidColor(C.accent),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                decorationBox = { inner ->
                    Box {
                        if (note.isEmpty()) Txt(W("Заметка (необязательно)", "Note (optional)"), 15, C.subtle, 500)
                        inner()
                    }
                })
            if (note.length > 420) Txt("${note.length}/500", 12, C.subtle, modifier = Modifier.align(Alignment.End))
        }
    }
}
