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

import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import kotlin.math.*

@Composable
fun Waves(modifier: Modifier = Modifier, annual: Boolean = false) {
    val style = C.style
    val phase by animateFloatAsState(if (annual) 1f else 0f, tween(580, easing = FastOutSlowInEasing))
    val glow = lerp(style.end, Color.White, .42f)
    val wave = remember { Path() }
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        if (w == 0f || h == 0f) return@Canvas
        val p = phase
        drawRect(Brush.linearGradient(listOf(style.start, style.middle, style.end), end = Offset(w, h * 1.15f)))
        val center = Offset(w * (.93f - .12f * p), h * (.1f + .66f * p))
        drawCircle(Brush.radialGradient(listOf(glow.copy(.64f), glow.copy(0f)), center, w * .46f),
            radius = w * .51f, center = center)
        val light = Brush.horizontalGradient(listOf(Color.White.copy(0f), glow.copy(.62f),
            Color(0xFFCBFFF7).copy(.80f)), startX = w * .28f)
        repeat(40) {
            val t = it / 39f
            wave.reset()
            wave.moveTo(w * .14f, h * (1.11f - .42f * t))
            wave.cubicTo(w * (.63f + t * .16f), h * (1.42f - t * 1.35f - p * .65f),
                w * (.72f + p * .10f), h * (-.55f + t * 1.88f + p * .62f),
                w * 1.15f, h * (.48f + t * .33f - p * .45f))
            drawPath(wave, light, alpha = .35f + .56f * t, style = Stroke(.67.dp.toPx()))
        }
        drawRect(Brush.horizontalGradient(listOf(style.start.copy(.46f), style.start.copy(0f))))
    }
}

@Composable
fun WelcomeArt() {
    val ink = C.accent
    val panel = C.panel
    val style = C.style
    val intro = remember { Animatable(0f) }
    LaunchedEffect(Unit) { intro.animateTo(1f, spring(.71f, 115f)) }
    Box(Modifier.fillMaxWidth().height(238.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(300.dp, 238.dp).graphicsLayer {
            val amount = intro.value
            scaleX = .86f + .14f * amount
            scaleY = scaleX
            rotationZ = -5f + 5f * amount
        }) {
            val f = size.width / 300f
            scale(f, f, Offset.Zero) {
                val mid = Offset(150f, 119f)
                drawCircle(Brush.radialGradient(listOf(ink.copy(.22f), ink.copy(0f)), mid, 120f), 120f, mid)
                for (radius in listOf(84f, 112f)) drawCircle(ink.copy(.16f), radius, mid, style = Stroke(.9f))
                for ((i, point) in listOf(Offset(38f, 155f), Offset(241f, 43f), Offset(177f, 16f), Offset(101f, 206f)).withIndex()) {
                    val r = if (i % 2 == 0) 7f else 4f
                    drawPath(Path().apply {
                        moveTo(point.x, point.y - r)
                        relativeQuadraticTo(0f, r, r, r)
                        relativeQuadraticTo(-r, 0f, -r, r)
                        relativeQuadraticTo(0f, -r, -r, -r)
                        relativeQuadraticTo(r, 0f, r, -r)
                    }, if (i == 0) Color(0xFF15C599) else style.end)
                }
                rotate(-14f, mid) {
                    drawRoundRect(Brush.linearGradient(listOf(style.end, style.start),
                        Offset(78f, 52f), Offset(208f, 136f)), Offset(78f, 52f), Size(130f, 86f), CornerRadius(19f))
                    drawRoundRect(Color.White.copy(.65f), Offset(93f, 68f), Size(31f, 6f), CornerRadius(3f))
                }
                rotate(10f, mid) {
                    val start = Offset(83f, 81f)
                    drawRoundRect(Brush.linearGradient(listOf(style.end, style.middle),
                        start, Offset(210f, 181f)), start, Size(143f, 98f), CornerRadius(21f))
                    drawRoundRect(Color.White.copy(.52f), start, Size(143f, 98f), CornerRadius(21f), style = Stroke(1.5f))
                    drawRoundRect(Color.White.copy(.91f), Offset(99f, 100f), Size(26f, 19f), CornerRadius(5f))
                    repeat(4) { drawRoundRect(Color.White.copy(.65f), Offset(100f + 29f * it, 148f), Size(22f, 6f), CornerRadius(3f)) }
                }
                drawCircle(panel, 27f, Offset(201f, 168f))
                drawCircle(Color(0xFF42E3B4), 23f, Offset(201f, 168f))
                drawPath(Path().apply { moveTo(191f, 168f); lineTo(198f, 175f); lineTo(211f, 161f) },
                    Color(0xFF064D46), style = Stroke(4f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }
        listOf(Triple("ChatGPT", -95, -45), Triple("Spotify", 94, -38), Triple("YouTube", -68, 64))
            .forEachIndexed { index, (name, x, y) ->
                Box(Modifier.offset(x.dp, y.dp).graphicsLayer {
                    val amount = intro.value
                    translationX = (amount - 1f) * x.dp.toPx() * .6f
                    translationY = (amount - 1f) * y.dp.toPx() * .6f
                    rotationZ = listOf(-12f, 12f, -9f)[index] * amount
                    alpha = amount.coerceIn(0f, 1f)
                }
                    .shadow(8.dp, RoundedCornerShape(17.dp)).background(panel).padding(5.dp)) {
                    Logo(name, if (index == 0) 43 else 35)
                }
            }
    }
}

@Composable
fun Welcome(add: () -> Unit) {
    Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp),
        contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            WelcomeArt()
            Gap(12)
            Txt(W("Все подписки под рукой", "All your subscriptions"), 23, weight = 800, center = true)
            Gap(10)
            Txt(W("Добавь первую подписку, чтобы видеть\nближайшие оплаты и расходы.",
                "Add your first subscription to track\nupcoming payments and spending."), 15, C.subtle, 500, center = true)
            Gap(26)
            Action(W("Добавить подписку", "Add subscription"), "add", tap = add)
            Gap(40)
            Spacer(Modifier.height(dockClearance))
        }
    }
}
