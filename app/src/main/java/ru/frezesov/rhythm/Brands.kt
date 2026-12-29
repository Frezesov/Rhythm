package ru.frezesov.rhythm

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp

data class Brand(
    val name: String,
    val plan: String,
    val category: Category,
    val bg: Color,
    val logo: Int = 0,
    val fg: Color = Color.White,
    val accent: Color = bg,
    val glyph: String = "",
    val aliases: List<String> = emptyList(),
    val englishName: String = name,
    val englishPlan: String = plan
) {
    fun title(words: Words) = words(name, englishName)
    fun tariff(words: Words) = words(plan, englishPlan)
}

private val swatches = listOf(0xFF7962EE, 0xFF068D8E, 0xFFDD568C, 0xFF4876E7, 0xFFB05ACB, 0xFFDA6A2F, 0xFF329674)
private val separators = Regex("""[^\p{L}\p{N}]+""")

private fun normalize(input: String) = input.lowercase().replace('ё', 'е').replace(separators, " ").trim()
private fun key(input: String) = normalize(input).replace(" ", "")

private class ServiceIndex(val service: Brand) {
    val names = (listOf(service.name, service.englishName, service.name + " " + service.plan,
        service.englishName + " " + service.englishPlan) + service.aliases).map(::normalize).filter { it.isNotBlank() }.distinct()
    val compact = names.map { it.replace(" ", "") }
    val plans = listOf(service.plan, service.englishPlan).map(::key)
    val groups = listOf(service.category.ru, service.category.en).map(::key)
    fun score(query: String, byGroup: Boolean = true): Int = when {
        query in compact -> 0
        compact.any { it.startsWith(query) } -> 1
        compact.any { query in it } -> 2
        plans.any { query in it } || byGroup && groups.any { query in it } -> 3
        else -> -1
    }
}

private val index = brands.map(::ServiceIndex)
private val exact = buildMap {
    for (item in index) for (value in item.compact) putIfAbsent(value, item.service)
}
// Сначала проверяем составные названия, чтобы Apple Music не превращался в Apple.
private val prefixes = index.flatMap { item ->
    item.names.filter { it.length >= 2 }.map { "$it " to item.service }
}.sortedByDescending { it.first.length }

fun knownBrand(name: String): Brand? {
    val value = normalize(name)
    return exact[value.replace(" ", "")] ?: prefixes.firstOrNull { value.startsWith(it.first) }?.second
}

fun brand(name: String): Brand = knownBrand(name) ?: Brand(name, "", Category.OTHER,
    Color(swatches[Math.floorMod(name.trim().lowercase().hashCode(), swatches.size)]))

fun catalogMatches(input: String, category: Category? = null): List<Brand> {
    val query = key(input)
    val options = index.filter { category == null || it.service.category == category }
    if (query.isBlank()) return options.map { it.service }
    return options.mapNotNull { item -> item.score(query).takeIf { it >= 0 }?.let { it to item.service } }
        .sortedBy { it.first }.map { it.second }
}

val Subscription.group get() = category ?: knownBrand(name)?.category ?: Category.OTHER
fun Words.category(group: Category) = this(group.ru, group.en)

fun subscriptionsMatching(subs: List<Subscription>, input: String, filter: Category? = null): List<Subscription> {
    val query = key(input)
    val found = if (query.isBlank()) emptySet() else index.filter { it.score(query, byGroup = false) >= 0 }.map { it.service }.toSet()
    return subs.filter { s ->
        (filter == null || s.group == filter) && (query.isBlank() ||
            query in key(s.name + " " + s.plan) || query in key(s.note) ||
            query in key(s.group.ru) || query in key(s.group.en) || knownBrand(s.name) in found)
    }
}

fun String.limited(max: Int): String {
    val cut = take(max)
    return if (cut.lastOrNull()?.isHighSurrogate() == true) cut.dropLast(1) else cut
}

@Composable
fun Logo(name: String, size: Int = 44, modifier: Modifier = Modifier) {
    val b = remember(name) { brand(name) }
    val color = if (name.isBlank()) C.accent else b.bg
    Box(modifier.size(size.dp).background(Brush.linearGradient(listOf(
        lerp(color, Color.White, .12f), color
    )), RoundedCornerShape((size * .30f).dp)), contentAlignment = Alignment.Center) {
        when {
            b.logo != 0 -> Icon(painterResource(b.logo), null, Modifier.size((size * .62f).dp), tint = b.fg)
            name.isBlank() -> Glyph("cards", size / 2, Color.White)
            else -> {
                val glyph = b.glyph.ifEmpty { String(Character.toChars(name.trim().codePointAt(0))).uppercase() }
                val long = glyph.codePointCount(0, glyph.length) > 1
                Txt(glyph, if (long) size * 2 / 5 else size / 2, b.fg, 800, lines = 1, fit = true)
            }
        }
    }
}
