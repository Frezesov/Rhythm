package ru.frezesov.rhythm

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import java.time.LocalDate
import java.time.YearMonth

import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo

data class Palette(val dark: Boolean, val style: Accent = Accent.IRIS) {
    val bg = if (dark) Color(0xFF101016) else Color(0xFFF5F5FB)
    val panel = if (dark) Color(0xFF1E1E29) else Color.White
    val ink = if (dark) Color(0xFFF6F5FF) else Color(0xFF17162A)
    val subtle = if (dark) Color(0xFFA6A6BC) else Color(0xFF72738A)
    val line = if (dark) Color(0xFF31313F) else Color(0xFFE9E9F2)
    val accent = if (dark) style.darkInk else style.ink
    val soft = lerp(panel, accent, if (dark) .19f else .105f)
    val red = if (dark) Color(0xFFFF8892) else Color(0xFFCF364F)
    val green = if (dark) Color(0xFF4BE1B0) else Color(0xFF058563)
    val orange = if (dark) Color(0xFFFFBE75) else Color(0xFFBA580D)
}

val LocalColors = staticCompositionLocalOf { Palette(false) }
val LocalWords = staticCompositionLocalOf { Words(false) }
val LocalToday = compositionLocalOf { LocalDate.now() }
val C @Composable get() = LocalColors.current
val W @Composable get() = LocalWords.current
val today @Composable get() = LocalToday.current
val compactRows @Composable get() = with(LocalDensity.current) {
    LocalWindowInfo.current.containerSize.width.toDp() < 360.dp || fontScale > 1.17f
}

@OptIn(ExperimentalTextApi::class)
val manrope = FontFamily(*(4..8).map {
    Font(R.font.manrope, FontWeight(it * 100), variationSettings = FontVariation.Settings(FontVariation.weight(it * 100)))
}.toTypedArray())

fun type(size: Int, color: Color, weight: Int) = TextStyle(
    color = color, fontSize = size.sp, fontWeight = FontWeight(weight), fontFamily = manrope,
    letterSpacing = (if (size >= 24) -.035 else if (size >= 16) -.018 else 0.0).em,
    lineHeight = (size * if (size > 21) 1.22f else 1.38f).sp
)

@Composable
fun Txt(text: String, size: Int = 15, color: Color = C.ink, weight: Int = 600, modifier: Modifier = Modifier,
        lines: Int = Int.MAX_VALUE, center: Boolean = false, fit: Boolean = false, minSize: Int = 10) {
    BasicText(text, modifier, type(size, color, weight).copy(textAlign = if (center) TextAlign.Center else TextAlign.Start),
        overflow = TextOverflow.Ellipsis, maxLines = lines,
        autoSize = if (fit && size > minSize) TextAutoSize.StepBased(minSize.sp, size.sp, 1.sp) else null)
}

private val outlines = mapOf(
    "video" to "M3 7Q3 4 6 4H18Q21 4 21 7V17Q21 20 18 20H6Q3 20 3 17ZM10 8L16 12L10 16Z",
    "music" to "M9 17V6L20 3V15M9 17C9 21 3 22 3 18C3 15 9 14 9 17M20 15C20 19 14 20 14 16C14 13 20 12 20 15",
    "spark" to "M10 3C10 9 13 12 19 12C13 12 10 15 10 21C10 15 7 12 1 12C7 12 10 9 10 3ZM18 2V8M15 5H21M19 17V21M17 19H21",
    "work" to "M4 7H20Q22 7 22 9V18Q22 20 20 20H4Q2 20 2 18V9Q2 7 4 7ZM8 7V5Q8 3 10 3H14Q16 3 16 5V7M2 12Q12 16 22 12M12 12V16",
    "cloud" to "M7 19C0 19 0 9 6 9C8 1 19 3 19 10C24 10 24 19 18 19Z",
    "chat" to "M4 16A9 8 0 1 1 9 19L3 21ZM8 11H8.2M12 11H12.2M16 11H16.2",
    "games" to "M7 5H17C20 5 21 9 22 17C22 21 19 21 16 16H8C5 21 2 21 2 17C3 9 4 5 7 5ZM8 9V13M6 11H10M15 12H15.2M18 10H18.2",
    "bag" to "M5 8H19L21 21H3ZM8 10V6A4 4 0 1 1 16 6V10",
    "shield" to "M12 2L20 5V11Q20 18 12 22Q4 18 4 11V5ZM8 12L11 15L16 9",
    "book" to "M12 6Q7 3 2 5V19Q7 17 12 20Q17 17 22 19V5Q17 3 12 6V20",
    "heart" to "M12 21C8 17 2 13 2 8C2 2 9 1 12 6C15 1 22 2 22 8C22 13 16 17 12 21Z",
    "note" to "M4 5Q4 3 6 3H18Q20 3 20 5V15L14 21H6Q4 21 4 19ZM14 21V15H20M8 8H16M8 12H12",
    "list" to "M3 6H5M3 12H5M3 18H5M9 6H21M9 12H21M9 18H21",
    "export" to "M12 16V3L7 8M12 3L17 8M4 14V19Q4 21 6 21H18Q20 21 20 19V14",
    "import" to "M12 3V16L7 11M12 16L17 11M4 14V19Q4 21 6 21H18Q20 21 20 19V14",
    "backup" to "M6 18C0 18 0 8 6.5 8C8 1 19 2 19 10C24 10 24 18 18 18M12 21V10L8 14M12 10L16 14",
    "minus" to "M5 12H19",
    "clock" to "M22 12A10 10 0 1 1 2 12A10 10 0 1 1 22 12M12 6V12L16 14",
    "bell" to "M5 10C5 1 19 1 19 10C19 14 21 14 21 17H3C3 14 5 14 5 10ZM10 20Q12 23 14 20M12 2V3",
    "add" to "M12 5V19M5 12H19",
    "close" to "M6 6L18 18M6 18L18 6",
    "back" to "M15 5L8 12L15 19",
    "go" to "M9 5L16 12L9 19",
    "down" to "M6 9L12 15L18 9",
    "check" to "M4 12.5L9.2 17.5L20 6.5",
    "undo" to "M9 5L4 10L9 15M4 10H14C22 10 22 20 14 20H11",
    "edit" to "M4 16L16 4Q18 2 20 4Q22 6 20 8L8 20L3 21ZM14 6L18 10",
    "calendar" to "M6 5H18Q21 5 21 8V18Q21 21 18 21H6Q3 21 3 18V8Q3 5 6 5ZM8 3V7M16 3V7M3 10H21M8 14H9M12 14H13M8 17.5H9",
    "cards" to "M6 8H18Q21 8 21 11V17Q21 20 18 20H6Q3 20 3 17V11Q3 8 6 8ZM6 4H18M7 16H11",
    "chart" to "M10 3A9 9 0 1 0 21 14H10ZM14 2.5A8.5 8.5 0 0 1 21.5 10H14Z",
    "settings" to "M3 7H6M12 7H21M3 17H12M18 17H21M12 7A3 3 0 1 1 6 7A3 3 0 1 1 12 7M18 17A3 3 0 1 1 12 17A3 3 0 1 1 18 17",
    "repeat" to "M3 10V9Q3 5 7 5H20L17 2M21 14V15Q21 19 17 19H4L7 22M20 5L17 8M4 19L7 16",
    "archive" to "M3 4H21V9H3ZM5 9V20H19V9M10 13H14",
    "trash" to "M3 6H21M9 6V3H15V6M5 6L6 19Q6 21 8 21H16Q18 21 18 19L19 6M10 10V17M14 10V17",
    "sort" to "M7 20V4L3 8M7 4L11 8M17 4V20L13 16M17 20L21 16",
    "history" to "M3 10A9 9 0 1 1 3.5 16M3 4V10H9M12 7V12L15 14",
    "grid" to "M4 4H10V10H4ZM14 4H20V10H14ZM4 14H10V20H4ZM14 14H20V20H14Z",
    "search" to "M18 10.5A7.5 7.5 0 1 1 3 10.5A7.5 7.5 0 1 1 18 10.5M16 16L21 21",
    "wallet" to "M4 8L16 3Q18 2.5 18 5V8M6 8H18Q21 8 21 11V18Q21 21 18 21H6Q3 21 3 18V10Q3 8 6 8M21 13H17Q15 13 15 14.5Q15 16 17 16H21",
    "globe" to "M22 12A10 10 0 1 1 2 12A10 10 0 1 1 22 12M2 12H22M12 2C6 6 6 18 12 22C18 18 18 6 12 2",
    "moon" to "M21 14A9 9 0 0 1 10 3A9.2 9.2 0 1 0 21 14Z"
).mapValues { PathParser().parsePathString(it.value).toPath() }

@Composable
fun Glyph(icon: String, size: Int = 22, color: Color = C.ink, thickness: Float = 1.9f) {
    Canvas(Modifier.size(size.dp)) {
        val scale = this.size.width / 24
        val path = outlines.getValue(icon)
        withTransform(
            transformBlock = { scale(scale, scale, Offset.Zero) }
        ) { drawPath(path, color, style = Stroke(thickness, cap = StrokeCap.Round, join = StrokeJoin.Round)) }
    }
}

@Composable
fun Round(icon: String, label: String, bg: Color = C.panel, tint: Color = C.ink, onTap: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    Box(Modifier.size(44.dp).pressScale(interaction, .88f).clip(CircleShape).background(bg)
        .semantics { contentDescription = label }
        .clickable(interactionSource = interaction, indication = LocalIndication.current, role = Role.Button, onClick = onTap), contentAlignment = Alignment.Center) {
        Glyph(icon, if (icon == "add") 26 else 21, tint, if (icon == "add") 2.4f else 2f)
    }
}

@Composable
fun Gap(h: Int = 12) = Spacer(Modifier.height(h.dp))

@Composable
fun Space(w: Int = 10) = Spacer(Modifier.width(w.dp))

@Composable
fun Panel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(C.panel), content = content)
}

@Composable
fun Action(label: String, icon: String? = null, secondary: Boolean = false, enabled: Boolean = true, tap: () -> Unit) {
    val tint = if (secondary) C.accent else Color.White
    val interaction = remember { MutableInteractionSource() }
    Box(Modifier.fillMaxWidth().heightIn(min = 54.dp).pressScale(interaction, .972f).clip(RoundedCornerShape(18.dp))
        .alpha(if (enabled) 1f else .5f)
        .background(if (secondary) Brush.linearGradient(listOf(C.soft, C.soft)) else
            Brush.horizontalGradient(listOf(C.style.middle, C.style.ink)))
        .clickable(interactionSource = interaction, indication = LocalIndication.current,
            enabled = enabled, role = Role.Button, onClick = tap).padding(10.dp), contentAlignment = Alignment.Center) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) { Glyph(icon, 22, tint, 2.5f); Space(8) }
            Txt(label, 16, tint, 800, lines = 1, fit = true)
        }
    }
}

@Composable
fun Segments(options: List<String>, index: Int, choose: (Int) -> Unit) {
    val position by animateFloatAsState(index.toFloat(), spring(.82f, 560f))
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(C.line).padding(4.dp)) {
        Box(Modifier.matchParentSize()) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(1f / options.size)
                .graphicsLayer { translationX = position * size.width }
                .background(C.panel, RoundedCornerShape(13.dp)))
        }
        Row(Modifier.fillMaxWidth()) {
            options.forEachIndexed { i, label ->
                val active = i == index
                val ink by animateColorAsState(if (active) C.ink else C.subtle)
                Box(Modifier.weight(1f).clip(RoundedCornerShape(13.dp)).semantics { selected = active }
                    .clickable(role = Role.Tab) { choose(i) }.padding(horizontal = 4.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center) {
                    Txt(label, 14, ink, 700, lines = 1, fit = true)
                }
            }
        }
    }
}

@Composable
fun Bar(title: String, back: (() -> Unit)? = null, actions: @Composable RowScope.() -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        if (back != null) { Round("back", W("Назад", "Back"), onTap = back); Space(12) }
        Txt(title, if (back != null) 21 else 28, weight = 800, modifier = Modifier.weight(1f), lines = 1, fit = true)
        actions()
    }
}

@Composable
fun Label(label: String) {
    Txt(label, 13, C.subtle, 700, Modifier.padding(start = 4.dp, bottom = 7.dp))
}

@Composable
fun MenuRow(icon: String, text: String, detail: String = "", color: Color = C.ink, onTap: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onTap).padding(horizontal = 16.dp, vertical = 17.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Glyph(icon, 20, if (color == C.ink) C.accent else color)
        Space()
        Txt(text, 15, color, 700, Modifier.weight(1f))
        if (detail.isNotEmpty()) { Space(4); Txt(detail, 14, C.subtle, modifier = Modifier.widthIn(max = 160.dp), lines = 2, fit = true) }
        Space(5)
        Glyph("go", 16, C.subtle)
    }
}

@Composable
fun Line() = HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = C.line, thickness = 1.dp)

@Composable
fun Confirm(title: String, body: String, action: String, cancel: () -> Unit, accept: () -> Unit) {
    AlertDialog(onDismissRequest = cancel, containerColor = C.panel, title = { Txt(title, 20, weight = 800) },
        text = { Txt(body, 15, C.subtle) },
        confirmButton = { TextButton(onClick = accept) { Txt(action, 15, C.red, 800) } },
        dismissButton = { TextButton(onClick = cancel) { Txt(W("Отмена", "Cancel"), 15, C.accent, 700) } })
}
